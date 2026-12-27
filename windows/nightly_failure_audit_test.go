package main

import (
	"errors"
	"testing"
	"time"
)

func TestNightly91AuditDriverFailure(t *testing.T) {
	r := newFakeRamp(t, 62)
	a := r.a
	r.now = time.Date(2026, 12, 27, 17, 0, 0, 0, time.UTC)
	n := holdReq("nightlyEnable", "", "", 0, true)
	n.Mode = "fixed"
	n.Start = "18:00"
	n.End = "06:00"
	if _, c, e := a.applyHold("", n); e != nil || c != 200 {
		t.Fatal(c, e)
	}
	r.cur = 75
	r.fail = true
	r.now = r.now.Add(2 * time.Hour)
	a.adjust.Lock()
	a.mu.Lock()
	a.nightlyTickLocked(r.now)
	a.mu.Unlock()
	a.adjust.Unlock()
	if !a.auto && a.hold == nil {
		t.Fatal("nightly failure orphaned permanent manual mode without a deadline")
	}
	if len(r.writes) != 0 {
		t.Fatal("failed driver write counted")
	}
	r.fail = false
	r.now = time.Date(2026, 12, 28, 6, 1, 0, 0, time.UTC)
	r.lux(200)
	r.step(100 * time.Millisecond)
	if !a.auto || a.hold != nil {
		t.Fatal("sunrise failed to restore automatic mode")
	}
}

func TestNightly91AuditReadbackAndPersistence(t *testing.T) {
	for _, variant := range []string{"readback", "save", "revoked"} {
		t.Run(variant, func(t *testing.T) {
			r := newFakeRamp(t, 62)
			a := r.a
			a.manualPermission = true
			r.now = time.Date(2026, 12, 27, 17, 0, 0, 0, time.UTC)
			n := holdReq("nightlyEnable", "", "", 0, true)
			n.Mode = "fixed"
			n.Start = "18:00"
			n.End = "06:00"
			if _, c, e := a.applyHold(a.token, n); e != nil || c != 200 {
				t.Fatal(c, e)
			}
			r.cur = 75
			baseQuery := a.queryFn
			failedRead := false
			a.queryFn = func() (DisplayState, error) {
				if failedRead {
					return DisplayState{}, errors.New("read failed")
				}
				return baseQuery()
			}
			var stored BrightnessModeV35
			commits := 0
			a.saveHoldMode = func(m BrightnessModeV35) error {
				commits++
				if variant == "save" && commits == 2 {
					return errors.New("disk failed")
				}
				stored = m
				return nil
			}
			baseStep := a.stepFn
			a.stepFn = func(id string, v int) (DisplayState, error) {
				o, e := baseStep(id, v)
				if variant == "readback" {
					failedRead = true
					return DisplayState{}, errors.New("unverified readback")
				}
				if variant == "revoked" {
					a.mu.Lock()
					a.manualPermission = false
					a.manualSerial++
					a.mu.Unlock()
				}
				return o, e
			}
			r.now = r.now.Add(2 * time.Hour)
			a.adjust.Lock()
			a.mu.Lock()
			a.nightlyTickLocked(r.now)
			a.mu.Unlock()
			a.adjust.Unlock()
			if a.auto || a.hold == nil || !a.hold.NightlyPending || stored.Hold == nil || !stored.Hold.NightlyPending || !validStoredHold(stored.Hold) || len(r.writes) != 1 || stored.Hold.Deadline.Hour() != 6 {
				t.Fatalf("missing durable pending deadline %+v %+v writes=%v", a.hold, stored, r.writes)
			}
			// Reopen with exactly the durable hold; never replay old hardware target.
			a.hold = stored.Hold
			a.auto = stored.Auto
			failedRead = false
			r.now = time.Date(2026, 12, 28, 6, 1, 0, 0, time.UTC)
			r.lux(200)
			a.mu.Lock()
			a.display, _ = baseQuery()
			a.expireHoldLocked(r.now)
			a.mu.Unlock()
			if variant == "revoked" {
				if a.auto || a.hold == nil {
					t.Fatal("revoked authority resumed")
				}
				a.manualPermission = true
				a.mu.Lock()
				a.expireHoldLocked(r.now)
				a.mu.Unlock()
			}
			if !a.auto || a.hold != nil || len(r.writes) != 1 {
				t.Fatalf("deadline did not restore without replay: %+v %v", a.hold, r.writes)
			}
		})
	}
}
func TestNightly91AuditUnexpectedExternalBrightness(t *testing.T) {
	r := newFakeRamp(t, 62)
	a := r.a
	r.now = time.Date(2026, 12, 27, 19, 0, 0, 0, time.UTC)
	a.auto = false
	a.hold = &BrightnessHold{Target: 75, DisplayID: r.id, Source: "current", Until: "sunrise", DeadlineSource: "fixed", Created: r.now, Deadline: r.now.Add(11 * time.Hour), ReturnAuto: true, Nightly: true, NightlyPending: true, PendingTarget: 62}
	r.cur = 83
	a.display, _ = a.queryFn()
	a.mu.Lock()
	a.expireHoldLocked(r.now)
	a.mu.Unlock()
	if a.auto || a.hold != nil || len(r.writes) != 0 || a.nightly.Status == "" {
		t.Fatal("external change must remain manual and report")
	}
}
