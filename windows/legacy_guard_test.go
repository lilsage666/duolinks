package main

import (
	"context"
	"testing"
)

func TestLegacyInputGuardCalibrationRecoveryAndSession(t *testing.T) {
	a, s := fixture(t)
	a.mu.Lock()
	a.remote = true
	a.target = 42
	a.sessionFn = func() bool { return true }
	a.keyFn = func(uintptr, string) error { t.Error("blocked key reached dispatch"); return nil }
	a.focusFn = func(uintptr) uintptr { return 24 }
	a.voiceReady = func() bool { return true }
	a.voiceFn = func(context.Context, string) (string, error) {
		t.Error("blocked recognition called")
		return "draft", nil
	}
	a.insertFn = func(uintptr, uintptr, string) error { t.Error("blocked input inserted"); return nil }
	a.mu.Unlock()
	cases := []string{"calibration", "recovery", "locked", "unknown-session"}
	for _, c := range cases {
		a.mu.Lock()
		a.cal.Active = c == "calibration"
		a.recovery = c == "recovery"
		if c == "unknown-session" {
			a.sessionFn = nil
		} else {
			locked := c == "locked"
			a.sessionFn = func() bool { return !locked }
		}
		a.mu.Unlock()
		if status, _ := req(t, s, a.token, "POST", "/v1/key", "application/json", []byte(`{"key":"up"}`)); status != 409 {
			t.Fatalf("%s key %d", c, status)
		}
		if status, _ := req(t, s, a.token, "POST", "/v2/voice", "audio/wav", wav()); status != 409 {
			t.Fatalf("%s audio %d", c, status)
		}
	}
}
func TestLegacyVoiceNeverInsertsAcrossCalibration(t *testing.T) {
	a, s := fixture(t)
	a.sampleLight([]Reading{{"s", "Sensor", 40, "front"}}, "")
	cur := 33
	a.queryFn = func() (DisplayState, error) {
		x := cur
		return DisplayState{ID: "one", Count: 1, Total: 1, Actual: &x}, nil
	}
	a.singleSetFn = func(_ string, n int) error { cur = n; return nil }
	a.mu.Lock()
	a.remote = true
	a.target = 42
	a.sessionFn = func() bool { return true }
	a.focusFn = func(uintptr) uintptr { return 24 }
	a.voiceReady = func() bool { return true }
	a.voiceFn = func(context.Context, string) (string, error) {
		// Start and cancel inside a single transcription call, with no sleep.
		// Guard generation must catch a whole calibration missed by poll cadence.
		if e := a.calStart("s"); e != nil {
			t.Error(e)
		}
		if e := a.calCancel("cancel"); e != nil {
			t.Error(e)
		}
		if cur != 33 {
			t.Error("calibration did not restore original brightness")
		}
		return "draft only", nil
	}
	a.insertFn = func(uintptr, uintptr, string) error { t.Error("unexpected insert"); return nil }
	a.mu.Unlock()
	c, m := req(t, s, a.token, "POST", "/v2/voice", "audio/wav", wav())
	if c != 200 || m["inserted"] != false || m["text"] != "draft only" {
		t.Fatal(c, m)
	}
}
