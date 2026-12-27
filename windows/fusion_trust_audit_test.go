package main

import (
	"errors"
	"testing"
	"time"
)

func TestFusion91AuditHoldAndWarmthTrust(t *testing.T) {
	r := newFakeRamp(t, 62)
	a := r.a
	a.manualPermission = true
	r.lux(0) // A real zero is a valid reading, not missing.
	if !a.freshHoldLightLocked(r.now) {
		t.Fatal("real zero rejected")
	}
	a.fusionLimited = true // feedback guard has detected brightness-induced lux contamination.
	if a.freshHoldLightLocked(r.now) {
		t.Fatal("feedback-tainted sample accepted")
	}
	if _, c, e := a.applyHold(a.token, holdReq("start", "measure", "duration", 5, true)); c != 409 || !errors.Is(e, errNoFreshLight) || len(r.writes) != 0 {
		t.Fatal("measurement wrote untrusted lux", c, e)
	}
	if v, c, e := a.applyHold(a.token, holdReq("start", "current", "forever", 0, true)); c != 200 || e != nil || v.Target == nil || *v.Target != 62 || len(r.writes) != 0 {
		t.Fatal("manual current lock blocked", v, c, e)
	}
	if _, c, e := a.applyHold(a.token, holdReq("cancel", "", "", 0, true)); c != 200 || e != nil {
		t.Fatal(c, e)
	}
	w, f := mockWarmth(t)
	p := defaultWarmth()
	p.Enabled = true
	p.Mode = "ambient"
	if e := w.configure(p, r.now); e != nil {
		t.Fatal(e)
	}
	// Exactly the predicate used by the production Windows warmth runtime.
	w.setLux46(r.now, a.lastLux, a.freshHoldLightLocked(r.now) && a.manualPermission)
	w.tick(r.now, false)
	if f.writes != 0 || w.status(true).AmbientFresh {
		t.Fatal("invalid ambient produced gamma write")
	}
	p.Mode = "manual"
	p.Strength = 40
	if e := w.configure(p, r.now); e != nil || f.writes != 1 {
		t.Fatal("manual warmth blocked", e)
	}
	p.Mode = "ambient"
	if e := w.configure(p, r.now); e != nil {
		t.Fatal(e)
	}
	r.now = r.now.Add(2 * time.Second)
	r.lux(0) // New trusted single sensor sample resets the feedback guard.
	if a.fusionLimited || !a.freshHoldLightLocked(r.now) {
		t.Fatal("trusted recovery blocked")
	}
	w.setLux46(r.now, a.lastLux, a.freshHoldLightLocked(r.now) && a.manualPermission)
	w.tick(r.now, false)
	if f.writes != 2 || !w.status(true).AmbientFresh {
		t.Fatal("ambient warmth failed to resume")
	}
	if _, c, e := a.applyHold(a.token, holdReq("preview", "measure", "duration", 5, true)); c != 200 || e != nil {
		t.Fatal("measurement recovery failed", c, e)
	}
}
