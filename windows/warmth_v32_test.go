package main

import (
	"encoding/json"
	"testing"
	"time"
)

func TestV32DayNightProfileHTTPTransitionAndRestore(t *testing.T) {
	a, s := fixture(t)
	w, f := mockWarmth(t)
	a.warmth = w
	a.manualPermission = true
	now := wallTime(7, 0)
	a.clockFn = func() time.Time { return now }
	p := WarmthProfile{false, "schedule", 30, 25, 85, "07:00", "19:30", 40, 0, 0, 100}
	post := func(p WarmthProfile, want int) {
		t.Helper()
		body, _ := json.Marshal(p)
		c, m := req(t, s, a.token, "POST", "/v7/warmth", "application/json", body)
		if c != want {
			t.Fatal(c, m)
		}
	}
	post(p, 200)
	if f.writes != 0 || f.profile != p {
		t.Fatal("disabled profile must save without changing gamma")
	}
	p.Enabled = true
	post(p, 200)
	for _, x := range []struct{ h, m, want int }{{7, 0, 85}, {7, 10, 70}, {7, 20, 55}, {7, 40, 25}, {12, 0, 25}, {19, 30, 25}, {19, 50, 55}, {20, 10, 85}, {0, 0, 85}} {
		now = wallTime(x.h, x.m)
		w.tick(now, false)
		status := w.status(true)
		if status.Effective == nil || *status.Effective != x.want || f.state.Ramp != warmGamma(identityGamma(), x.want) {
			t.Fatal(x, status.Effective)
		}
	}
	// Configurations with identical times are rejected without affecting the saved profile.
	bad := p
	bad.Sunset = bad.Sunrise
	post(bad, 400)
	if f.profile != p {
		t.Fatal("invalid profile persisted")
	}
	// Cross-midnight daylight window uses the same time zone and transitions.
	p.Sunrise = "22:00"
	p.Sunset = "05:00"
	now = wallTime(22, 20)
	post(p, 200)
	if eff := w.status(true).Effective; eff == nil || *eff != 55 {
		t.Fatal("cross midnight transition")
	}
	now = wallTime(1, 0)
	w.tick(now, false)
	if eff := w.status(true).Effective; eff == nil || *eff != 25 {
		t.Fatal("cross midnight day")
	}
	p.Mode = "manual"
	p.Strength = 40
	post(p, 200)
	if f.profile.DayStrength != 25 || f.profile.NightStrength != 85 || f.state.Ramp != warmGamma(identityGamma(), 40) {
		t.Fatal("manual mode discarded schedule or incorrect effective")
	}
	p.Enabled = false
	post(p, 200)
	if f.state.Ramp != identityGamma() || w.status(true).Effective != nil {
		t.Fatal("disabled did not restore original")
	}
}
