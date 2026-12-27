package main

import (
	"errors"
	"testing"
	"time"
)

func TestStats91RevocationNeverResurrects(t *testing.T) {
	a, s := testMulti91(t)
	ta := reg91(t, a, s, aid91, "A", "")
	tb := reg91(t, a, s, bid91, "B", "")
	var saved Registry91
	a.multi91.save = func(d Registry91) error { saved = d.copy91(); return nil }
	a.stats.save = func(StatsDisk) error { return nil }
	n := time.Now()
	if err := a.stats.setEnabled(true, n); err != nil {
		t.Fatal(err)
	}
	if err := a.grant91(aid91, GrantBits{Stats: true, System: true}); err != nil {
		t.Fatal(err)
	}
	if err := a.grant91(bid91, GrantBits{Stats: true, Remote: true}); err != nil {
		t.Fatal(err)
	}
	if tx91(t, s, "GET", "/v11/stats", aid91, ta, nil).code != 200 || tx91(t, s, "GET", "/v11/stats", bid91, tb, nil).code != 200 {
		t.Fatal("grants absent")
	}
	if err := a.stats.setEnabled(false, n); err != nil {
		t.Fatal(err)
	}
	if tx91(t, s, "GET", "/v11/stats", aid91, ta, nil).code != 403 {
		t.Fatal("disable bypass")
	}
	if err := revokeRegistryStats91(a.multi91); err != nil {
		t.Fatal(err)
	}
	if saved.Devices[0].Grants.Stats || saved.Devices[1].Grants.Stats || !saved.Devices[0].Grants.System || !saved.Devices[1].Grants.Remote {
		t.Fatal("wrong durable grant scope")
	}
	// Reopen using the exact persisted registry and enable collection anew.
	a.multi91.Registry91 = saved
	if err := revokeRegistryStats91(a.multi91); err != nil {
		t.Fatal(err)
	}
	if err := a.stats.setEnabled(true, n); err != nil {
		t.Fatal(err)
	}
	if tx91(t, s, "GET", "/v11/stats", aid91, ta, nil).code != 403 || tx91(t, s, "GET", "/v11/stats", bid91, tb, nil).code != 403 {
		t.Fatal("stale grants resurrected")
	}
	if err := a.grant91(aid91, GrantBits{Stats: true, System: true}); err != nil {
		t.Fatal(err)
	}
	if tx91(t, s, "GET", "/v11/stats", aid91, ta, nil).code != 200 || tx91(t, s, "GET", "/v11/stats", bid91, tb, nil).code != 403 {
		t.Fatal("fresh one-device grant")
	}
}
func TestStats91RevocationSaveFailureRemainsDenied(t *testing.T) {
	d := &devices91{Registry91: Registry91{Version: 91, Primary: legacy91, Devices: []Device91{{ID: legacy91, Name: "Legacy", Grants: GrantBits{Stats: true, System: true}}}}, save: func(Registry91) error { return errors.New("disk") }}
	if revokeRegistryStats91(d) == nil || d.Devices[0].Grants.Stats || !d.Devices[0].Grants.System {
		t.Fatal("failure must deny sharing only")
	}
	calls := 0
	d.save = func(n Registry91) error {
		calls++
		if n.Devices[0].Grants.Stats {
			t.Fatal("stale disk grant")
		}
		return nil
	}
	if revokeRegistryStats91(d) != nil || calls != 1 {
		t.Fatal("fresh enable must retry durable write")
	}
}
