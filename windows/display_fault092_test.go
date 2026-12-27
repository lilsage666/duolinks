package main

import (
	"errors"
	"testing"
)

func TestDelayedWMIReadback0923(t *testing.T) {
	clearDisplayFault092()
	t.Cleanup(clearDisplayFault092)
	actual := 75
	d := DisplayState{ID: "fixture-wmi", Total: 1, Count: 1, Actual: &actual}
	// Acknowledged write with slow readback: no claim that target has been set.
	markDisplayPending092(d.ID, 68)
	p := applyDisplayFault092(d)
	if p.ID != "" || p.Count != 0 || p.Actual == nil || *p.Actual != 75 {
		t.Fatalf("unconfirmed readback should pause without fabricating actual: %+v", p)
	}
	other := d
	other.ID = "other-monitor"
	actual = 68
	if p := applyDisplayFault092(other); p.ID != other.ID || currentDisplayFault092() != d.ID {
		t.Fatal("other target must not clear pending")
	}
	untrusted := d
	untrusted.Total = 2
	if p := applyDisplayFault092(untrusted); p.Count != 0 || currentDisplayFault092() == "" {
		t.Fatal("ambiguous topology must not clear")
	}
	if p := applyDisplayFault092(d); p.ID != d.ID || p.Count != 1 || currentDisplayFault092() != "" {
		t.Fatal("exact verified delayed observation should restore capability")
	}
	markDisplayFault092(d.ID)
	if p := applyDisplayFault092(d); p.Count != 0 || currentDisplayFault092() == "" {
		t.Fatal("true refusal may not clear on a read alone")
	}
	clearDisplayFault092()
	if p := applyDisplayFault092(d); p.Count != 1 {
		t.Fatal("explicit restart did not restore route")
	}
}
func TestWMIFailureClassification0923(t *testing.T) {
	for _, c := range []struct {
		phase  string
		target int
		expect string
	}{
		{"preflight", 20, "preflight"}, {"write", 75, "write"}, {"verify", 1, "verify"}, {"verify", 101, ""}, {"unknown", 50, ""},
	} {
		var f *wmiFailure092
		e := classifyWMIFailure092(c.phase, c.target)
		if errors.As(e, &f) {
			if f.Phase != c.expect {
				t.Fatal(c)
			}
		} else if c.expect != "" {
			t.Fatal("unexpected result class", c)
		}
	}
}
