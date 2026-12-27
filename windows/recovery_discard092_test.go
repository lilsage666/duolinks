package main

import (
	"errors"
	"testing"
	"time"
)

func TestDiscardLegacyCalRecovery092NoHardware(t *testing.T) {
	a, _ := fixture(t)
	a.recovery = true
	a.recoveryID = "DDC:old display:generic:0"
	a.recoveryLevel = 75
	a.display.ID = "DDC2:new"
	a.haveLux = true
	a.lastSeen = time.Now()
	a.auto = true
	a.queryFn = func() (DisplayState, error) { t.Fatal("hardware read"); return DisplayState{}, nil }
	a.singleSetFn = func(string, int) error { t.Fatal("hardware write"); return nil }
	a.stepFn = func(string, int) (DisplayState, error) { t.Fatal("hardware step"); return DisplayState{}, nil }
	a.setFn = func(int) (string, error) { t.Fatal("legacy hardware writer"); return "", nil }
	var sequence []string
	a.saveHoldMode = func(s BrightnessModeV35) error {
		if s.Auto || s.Hold != nil {
			t.Fatal("not manual")
		}
		sequence = append(sequence, "manual")
		return nil
	}
	if !a.canDiscardLegacyCalRecovery092Locked() {
		t.Fatal("legacy mismatch unavailable")
	}
	err := a.discardLegacyCalRecovery092(func() error { sequence = append(sequence, "delete"); return nil })
	if err != nil || a.recovery || a.recoveryID != "" || a.auto || !a.manualHold || a.haveLux || !a.lastSeen.IsZero() || len(sequence) != 2 || sequence[0] != "manual" || sequence[1] != "delete" {
		t.Fatal("discard did not preserve safety", err, sequence)
	}
	if a.discardLegacyCalRecovery092(func() error { t.Fatal("repeat delete"); return nil }) == nil {
		t.Fatal("duplicate action")
	}
}

func TestDiscardLegacyCalRecovery092Guards(t *testing.T) {
	for _, s := range []struct {
		name, id, display                   string
		recovery, cal, saveFail, removeFail bool
	}{
		{"no-record", "DDC:old", "DDC2:new", false, false, false, false},
		{"calibrating", "DDC:old", "DDC2:new", true, true, false, false},
		{"same-old-id", "DDC:old", "DDC:old", true, false, false, false},
		{"new-id", "DDC2:hash", "DDC2:new", true, false, false, false},
		{"wmi-unmatched", "WMI:instance", "DDC2:new", true, false, false, false},
		{"persist-failed", "DDC:old", "DDC2:new", true, false, true, false},
		{"delete-failed", "DDC:old", "DDC2:new", true, false, false, true},
	} {
		t.Run(s.name, func(t *testing.T) {
			a, _ := fixture(t)
			a.recovery = s.recovery
			a.recoveryID = s.id
			a.display.ID = s.display
			a.cal.Active = s.cal
			a.auto = true
			a.queryFn = func() (DisplayState, error) { t.Fatal("hardware read"); return DisplayState{}, nil }
			a.singleSetFn = func(string, int) error { t.Fatal("hardware write"); return nil }
			saved, removed := false, false
			a.saveHoldMode = func(BrightnessModeV35) error {
				saved = true
				if s.saveFail {
					return errors.New("save failed")
				}
				return nil
			}
			e := a.discardLegacyCalRecovery092(func() error {
				removed = true
				if s.removeFail {
					return errors.New("cannot delete")
				}
				t.Fatal("unexpected delete")
				return nil
			})
			if e == nil || a.recovery != s.recovery || a.recoveryID != s.id || saved != (s.saveFail || s.removeFail) || removed != s.removeFail {
				t.Fatal(e, saved, removed, a.recovery)
			}
			if s.removeFail && (a.auto || !a.manualHold) {
				t.Fatal("delete failure should remain safe manual")
			}
		})
	}
}
