package main

import (
	"testing"
	"time"
)

const heldJSON = `{"enabled":true,"appForeground":false,"interactive":true,"motion":"held","awayCandidate":true}`
const placedJSON = `{"enabled":true,"appForeground":false,"interactive":true,"motion":"placed","awayCandidate":false}`

func TestPresenceTwoGatesPrivacyAndRevoke(t *testing.T) {
	a, s := fixture(t)
	now := time.Now()
	idle := time.Duration(0)
	safe := true
	shows, hides := 0, 0
	a.clockFn = func() time.Time { return now }
	a.idleFn = func() (time.Duration, bool) { return idle, true }
	a.sessionFn = func() bool { return safe }
	a.overlayFn = func(on bool, c PresenceConfig) bool {
		if on {
			shows++
		} else {
			hides++
		}
		return true
	}
	send := func(body string, want int) {
		t.Helper()
		c, m := req(t, s, a.token, "POST", "/v6/presence", "application/json", []byte(body))
		if c != want {
			t.Fatal(c, m)
		}
	}
	send(`{"enabled":true}`, 400)
	send(`{"enabled":true,"appForeground":true,"interactive":true,"motion":"held","awayCandidate":true}`, 400)
	send(`{"enabled":true,"appForeground":false,"interactive":true,"motion":"held","awayCandidate":true,"appName":"private"}`, 400)
	for i := 0; i < 22; i++ {
		send(heldJSON, 200)
		now = now.Add(3 * time.Second)
	}
	if a.presence.Active || shows != 0 {
		t.Fatal("default enabled")
	}
	c := a.presence.Config
	c.Enabled = true
	if e := a.configurePresence(c); e != nil {
		t.Fatal(e)
	}
	// phone gets continuous candidate while PC remains active, no overlay.
	for i := 0; i < 21; i++ {
		send(heldJSON, 200)
		now = now.Add(3 * time.Second)
	}
	if a.presence.Active {
		t.Fatal("PC idle gate ignored")
	}
	idle = time.Minute
	a.presencePulse()
	if !a.presence.Active || shows != 1 {
		t.Fatal("expected overlay")
	}
	_, m := req(t, s, a.token, "GET", "/v1/status", "", nil)
	p := m["presence"].(map[string]any)
	if p["overlayActive"] != true || p["enabled"] != true || p["dimPercent"] != float64(10) || p["opacity"] != float64(75) {
		t.Fatal(p)
	}
	idle = 0
	a.presencePulse()
	if a.presence.Active || hides != 1 {
		t.Fatal("input did not dismiss")
	}
	idle = time.Minute - time.Millisecond
	send(heldJSON, 200)
	if a.presence.Active {
		t.Fatal("retrigger before PC inactivity")
	}
	idle = time.Minute
	send(heldJSON, 200)
	if !a.presence.Active {
		t.Fatal("should re-enter")
	}
	send(placedJSON, 200)
	if a.presence.Active || hides != 2 {
		t.Fatal("placed not dismiss")
	}
	for i := 0; i < 21; i++ {
		send(heldJSON, 200)
		now = now.Add(3 * time.Second)
	}
	if !a.presence.Active {
		t.Fatal("expected fresh candidate")
	}
	now = now.Add(10 * time.Second)
	a.presencePulse()
	if a.presence.Active {
		t.Fatal("stale overlay")
	}
	// explicit user operation stops it and restarts candidate timer
	for i := 0; i < 21; i++ {
		send(heldJSON, 200)
		now = now.Add(3 * time.Second)
	}
	if !a.presence.Active {
		t.Fatal("again")
	}
	a.dismissPresence(true)
	if a.presence.Active {
		t.Fatal("manual not dismissed")
	}
	send(heldJSON, 200)
	if a.presence.Active {
		t.Fatal("manual instantly retriggered")
	}
	safe = false
	for i := 0; i < 21; i++ {
		send(heldJSON, 200)
		now = now.Add(3 * time.Second)
	}
	if a.presence.Active {
		t.Fatal("locked active")
	}
	safe = true
	a.cal.Active = true
	a.presencePulse()
	if a.presence.Active {
		t.Fatal("calibration active")
	}
}
func TestPresenceDimRestoreAndIndependentChange(t *testing.T) {
	r := newFakeRamp(t, 80)
	a := r.a
	var stored *PresenceRecovery
	a.savePresenceRecovery = func(p *PresenceRecovery) error {
		if p == nil {
			stored = nil
		} else {
			v := *p
			stored = &v
		}
		return nil
	}
	a.presence.Config.Enabled = true
	a.presence.Config.DimPercent = 10
	a.idleFn = func() (time.Duration, bool) { return time.Minute, true }
	a.sessionFn = func() bool { return true }
	a.overlayFn = func(on bool, c PresenceConfig) bool { return true }
	a.presence.Candidate = true
	a.presence.Seen = r.now
	a.presence.Since = r.now.Add(-time.Minute)
	a.presencePulse()
	if !a.presence.Active {
		t.Fatal("not active")
	}
	for i := 0; i < 3; i++ {
		r.step(rampInterval)
	}
	if r.cur != 70 || stored == nil || stored.Original != 80 || stored.LastDim != 70 {
		t.Fatal(r.cur, stored, r.writes)
	}
	a.dismissPresence(true)
	if r.cur != 80 || stored != nil || a.presence.Recovery != nil {
		t.Fatal("restore", r.cur, stored)
	}
	if !a.auto || a.manualHold {
		t.Fatal("mode altered")
	}
	// New eligible activation; the user changed brightness independently.
	r.now = r.now.Add(time.Minute + time.Second)
	a.presence.Candidate = true
	a.presence.Seen = r.now
	a.presence.Since = r.now.Add(-time.Minute)
	a.presencePulse()
	for i := 0; i < 3; i++ {
		r.step(rampInterval)
	}
	if r.cur != 70 {
		t.Fatal(r.cur)
	}
	r.cur = 87
	a.dismissPresence(true)
	if r.cur != 87 || stored != nil {
		t.Fatal("independent user value overwritten")
	}
}
func TestPresenceRecoveryAndSafety(t *testing.T) {
	r := newFakeRamp(t, 30)
	a := r.a
	a.presence.Config.Enabled = true
	a.presence.Config.DimPercent = 20
	a.idleFn = func() (time.Duration, bool) { return time.Minute, true }
	a.sessionFn = func() bool { return true }
	a.overlayFn = func(bool, PresenceConfig) bool { return true }
	var stored *PresenceRecovery
	a.savePresenceRecovery = func(p *PresenceRecovery) error { stored = p; return nil }
	a.presence.Candidate = true
	a.presence.Seen = r.now
	a.presence.Since = r.now.Add(-time.Minute)
	a.presencePulse()
	for i := 0; i < 3; i++ {
		r.step(rampInterval)
	}
	if r.cur != 20 {
		t.Fatal("floor", r.cur)
	}
	// Simulate crash with saved record, same device and exact dim value.
	a.presence.Active = false
	a.alive = false
	a.presence.LastDimCheck = time.Time{}
	a.adjust.Lock()
	a.presenceHardwareTick()
	a.adjust.Unlock()
	if r.cur != 30 || stored != nil {
		t.Fatal("crash restore", r.cur, stored)
	}
	a.presence.Recovery = &PresenceRecovery{ID: "different", Original: 60, LastDim: 40, Auto: true}
	r.cur = 40
	a.presence.LastDimCheck = time.Time{}
	a.adjust.Lock()
	a.presenceHardwareTick()
	a.adjust.Unlock()
	if r.cur != 40 || a.presence.Recovery == nil {
		t.Fatal("different device write")
	}
	if opacityByte(40) != 102 || opacityByte(75) != 191 || opacityByte(90) != 230 || opacityByte(-1) != 102 || opacityByte(99) != 230 {
		t.Fatal("alpha conversion")
	}
}

func TestPresenceMultiMonitorAndDriverFailure(t *testing.T) {
	r := newFakeRamp(t, 70)
	a := r.a
	a.presence.Config.Enabled = true
	a.idleFn = func() (time.Duration, bool) { return time.Minute, true }
	a.sessionFn = func() bool { return true }
	a.overlayFn = func(bool, PresenceConfig) bool { return true }
	a.savePresenceRecovery = func(p *PresenceRecovery) error { return nil }
	a.queryFn = func() (DisplayState, error) {
		v := r.cur
		return DisplayState{ID: "screen", Count: 2, Total: 2, Actual: &v}, nil
	}
	a.presence.Candidate = true
	a.presence.Seen = r.now
	a.presence.Since = r.now.Add(-time.Minute)
	a.presencePulse()
	r.step(rampInterval)
	if !a.presence.Active || r.cur != 70 || len(r.writes) != 0 || !a.presence.DimBlocked {
		t.Fatal("multiple display write")
	}
	a.dismissPresence(true)
	r.now = r.now.Add(time.Minute + time.Second)
	a.queryFn = func() (DisplayState, error) {
		v := r.cur
		return DisplayState{ID: "screen", Count: 1, Total: 1, Actual: &v}, nil
	}
	r.fail = true
	a.presence.Candidate = true
	a.presence.Seen = r.now
	a.presence.Since = r.now.Add(-time.Minute)
	a.presencePulse()
	r.step(rampInterval)
	if !a.presence.DimBlocked || len(r.writes) != 0 {
		t.Fatal("failed driver writes")
	}
	a.dismissPresence(true)
	if r.cur != 70 {
		t.Fatal("failed write recovery changed actual")
	}
}
