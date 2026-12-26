package main

import (
	"errors"
	"fmt"
	"strings"
	"testing"
	"time"
)

func identityGamma() GammaRamp {
	var g GammaRamp
	for c := 0; c < 3; c++ {
		for i := 0; i < 256; i++ {
			g[c][i] = uint16(i * 257)
		}
	}
	return g
}
func wallTime(h, m int) time.Time {
	return time.Date(2026, 12, 25, h, m, 0, 0, time.FixedZone("local", 8*3600))
}
func TestV20WarmthScheduleAndRamp(t *testing.T) {
	p := defaultWarmth()
	p.Mode = "schedule"
	for _, c := range []struct{ h, m, want int }{{0, 0, 70}, {6, 30, 70}, {6, 50, 35}, {7, 10, 0}, {12, 0, 0}, {18, 30, 0}, {18, 50, 35}, {19, 10, 70}, {23, 59, 70}} {
		if n := warmthAt(p, wallTime(c.h, c.m)); n != c.want {
			t.Fatal(c, n)
		}
	}
	p.Sunrise = "22:00"
	p.Sunset = "05:00"
	p.TransitionMinutes = 0
	if warmthAt(p, wallTime(23, 0)) != 0 || warmthAt(p, wallTime(2, 0)) != 0 || warmthAt(p, wallTime(12, 0)) != 70 {
		t.Fatal("cross midnight")
	}
	for _, v := range []string{"25:00", "06:60", "6:30", "06.30", "aa:bb"} {
		p.Sunrise = v
		if validWarmth(p) {
			t.Fatal(v)
		}
	}
	base := identityGamma()
	if warmGamma(base, 0) != base {
		t.Fatal("zero must restore")
	}
	half := warmGamma(base, 50)
	full := warmGamma(base, 100)
	if !validGamma(half) || !validGamma(full) || half[0] != base[0] || full[1][255] >= half[1][255] || full[2][255] >= half[2][255] || full[2][255] >= full[1][255] {
		t.Fatal("unsafe or not warm")
	}
}

type fakeGamma struct {
	state                     GammaState
	writes                    int
	ignore, unsupported, fail bool
	saved                     *GammaRecovery
	profile                   WarmthProfile
}

func mockWarmth(t *testing.T) (*WarmthController, *fakeGamma) {
	t.Helper()
	f := &fakeGamma{state: GammaState{"SDR1", identityGamma()}}
	w := newWarmth()
	w.query = func() (GammaState, error) {
		if f.unsupported {
			return GammaState{}, errors.New("HDR or multiple displays")
		}
		return f.state, nil
	}
	w.write = func(id string, expected, next GammaRamp) (GammaState, error) {
		if f.state.ID != id || f.state.Ramp != expected {
			t.Fatal("write without exact identity/current ramp")
		}
		f.writes++
		if f.fail {
			return f.state, errors.New("driver failure")
		}
		if !f.ignore {
			f.state.Ramp = next
		}
		return f.state, nil
	}
	w.saveRecovery = func(r *GammaRecovery) error {
		if r == nil {
			f.saved = nil
		} else {
			c := *r
			f.saved = &c
		}
		return nil
	}
	w.saveProfile = func(p WarmthProfile) error { f.profile = p; return nil }
	return w, f
}
func TestV20WarmthRestorePauseAndNoStacking(t *testing.T) {
	w, f := mockWarmth(t)
	base := f.state.Ramp
	p := defaultWarmth()
	p.Enabled = true
	p.Strength = 40
	if e := w.configure(p, wallTime(12, 0)); e != nil || f.state.Ramp != warmGamma(base, 40) || f.saved == nil || f.writes != 1 {
		t.Fatal(e, f.writes)
	}
	p.Strength = 70
	if e := w.configure(p, wallTime(12, 0)); e != nil || f.state.Ramp != warmGamma(base, 70) || f.writes != 2 {
		t.Fatal("stacking", e)
	}
	w.tick(wallTime(12, 1), false)
	if f.writes != 2 {
		t.Fatal("duplicate write")
	}
	if e := w.pauseForCalibration(); e != nil || f.state.Ramp != base || f.saved != nil || f.writes != 3 {
		t.Fatal("calibration restore", e)
	}
	w.tick(wallTime(12, 2), true)
	if f.writes != 3 {
		t.Fatal("calibration write")
	}
	w.tick(wallTime(12, 3), false)
	if f.writes != 4 || f.state.Ramp != warmGamma(base, 70) {
		t.Fatal("calibration resume")
	}
	w.shutdown()
	if f.writes != 5 || f.state.Ramp != base || w.profile.Enabled || f.saved != nil {
		t.Fatal("shutdown restore")
	}
}
func TestV20WarmthConflictUnsupportedAndSilentFailure(t *testing.T) {
	w, f := mockWarmth(t)
	p := defaultWarmth()
	p.Enabled = true
	f.unsupported = true
	if e := w.configure(p, wallTime(12, 0)); e == nil || f.writes != 0 {
		t.Fatal("HDR write")
	}
	f.unsupported = false
	f.ignore = true
	if e := w.configure(p, wallTime(12, 0)); e == nil || f.writes != 1 || w.profile.Enabled || f.saved != nil {
		t.Fatal("silent driver write", e, f.writes)
	}
	w.tick(wallTime(12, 1), false)
	if f.writes != 1 {
		t.Fatal("retry storm")
	}
	f.ignore = false
	if e := w.configure(p, wallTime(12, 0)); e != nil {
		t.Fatal(e)
	}
	f.state.Ramp = warmGamma(identityGamma(), 15)
	count := f.writes
	w.tick(wallTime(12, 1), false)
	if f.writes != count || w.profile.Enabled || f.saved != nil || !strings.Contains(w.reason, "改变") {
		t.Fatal("conflict")
	}
}
func TestV20WarmthCrashRecoveryIdentity(t *testing.T) {
	w, f := mockWarmth(t)
	base := f.state.Ramp
	p := defaultWarmth()
	p.Enabled = true
	if e := w.configure(p, wallTime(12, 0)); e != nil {
		t.Fatal(e)
	}
	recovered := *f.saved
	w2 := newWarmth()
	w2.query = w.query
	w2.write = w.write
	w2.saveRecovery = w.saveRecovery
	w2.saveProfile = w.saveProfile
	w2.recovery = &recovered
	old := f.state.ID
	f.state.ID = "different"
	w2.mu.Lock()
	e := w2.restoreLocked()
	w2.mu.Unlock()
	if e == nil || f.writes != 1 || f.saved == nil {
		t.Fatal("wrong monitor restoration", e)
	}
	f.state.ID = old
	w2.mu.Lock()
	e = w2.restoreLocked()
	w2.mu.Unlock()
	if e != nil || f.state.Ramp != base || f.writes != 2 || f.saved != nil {
		t.Fatal("restore", e)
	}
}
func TestV20WarmthAuthenticatedProfile(t *testing.T) {
	a, s := fixture(t)
	w, f := mockWarmth(t)
	a.warmth = w
	body := `{"enabled":true,"mode":"manual","strength":50,"dayStrength":0,"nightStrength":70,"sunrise":"06:30","sunset":"18:30","transitionMinutes":40}`
	call := func(tok, body string, want int) {
		t.Helper()
		c, m := req(t, s, tok, "POST", "/v7/warmth", "application/json", []byte(body))
		if c != want {
			t.Fatal(c, want, m)
		}
	}
	call("wrong", body, 401)
	call(a.token, body, 403)
	a.manualPermission = true
	call(a.token, `{"enabled":true}`, 400)
	call(a.token, strings.Replace(body, "50", "101", 1), 400)
	a.cal.Active = true
	call(a.token, body, 409)
	a.cal.Active = false
	f.unsupported = true
	call(a.token, body, 409)
	f.unsupported = false
	call(a.token, body, 200)
	if f.writes != 1 {
		t.Fatal(f.writes)
	}
	code, m := req(t, s, a.token, "GET", "/v1/status", "", nil)
	if code != 200 {
		t.Fatal(code, m)
	}
	status := m["warmth"].(map[string]any)
	if status["enabled"] != true || status["supported"] != true || status["effective"] != float64(50) || status["remoteEnabled"] != true || strings.Contains(fmt.Sprint(status), "SDR1") {
		t.Fatal(status)
	}
	call(a.token, strings.Replace(body, "true", "false", 1), 200)
	if f.state.Ramp != identityGamma() || f.writes != 2 {
		t.Fatal("remote disable restore")
	}
}
func TestV20WarmthPreexistingAndRecoveryBeforeWrite(t *testing.T) {
	w, f := mockWarmth(t)
	p := defaultWarmth()
	p.Enabled = true
	f.state.Ramp = warmGamma(identityGamma(), 80)
	if e := w.configure(p, wallTime(12, 0)); e == nil || f.writes != 0 {
		t.Fatal("compounded strong existing colors", e)
	}
	f.state.Ramp = identityGamma()
	w.saveRecovery = func(*GammaRecovery) error { return errors.New("disk error") }
	if e := w.configure(p, wallTime(12, 0)); e == nil || f.writes != 0 {
		t.Fatal("unsafe write without recovery", e)
	}
}
