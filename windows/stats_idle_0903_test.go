package main

import (
	"encoding/json"
	"testing"
	"time"
)

func TestIdle0903Boundaries(t *testing.T) {
	s := newStats()
	s.save = func(StatsDisk) error { return nil }
	b := time.Date(2026, 12, 25, 23, 59, 54, 0, time.UTC)
	tick := func(sec int, safe, active, known, high, awake bool) {
		s.tickObserved(b.Add(time.Duration(sec)*time.Second), safe, active, true, nil, time.Time{}, known, high, awake)
	}
	tick(0, true, false, true, true, true)
	if d, _ := s.snapshot("", b); d.IdleObservedSeconds != nil {
		t.Fatal("opt-in")
	}
	if e := s.setEnabled(true, b); e != nil {
		t.Fatal(e)
	}
	if e := s.markPhone(b, true, true); e != nil {
		t.Fatal(e)
	}
	// At threshold: no backwards attribution to first five minutes.
	tick(0, true, true, true, false, false)
	tick(1, true, true, true, false, true)
	d, _ := s.snapshot("", b.Add(time.Second))
	if intValue(d.PCIdleSeconds) != 0 || d.PCIdleSeconds == nil || intValue(d.EstimatedSlackingSeconds) != 1 || intValue(d.IdleObservedSeconds) != 1 {
		t.Fatalf("known zero %+v", d)
	}
	tick(2, true, false, true, true, true)
	tick(3, true, false, true, true, true)
	tick(4, true, false, true, true, true)
	d, _ = s.snapshot("", b.Add(4*time.Second))
	if *d.EstimatedSlackingSeconds != 3 || *d.PCIdleSeconds != 2 || d.PhoneOverlapSeconds != 1 || d.ComputerSeconds != 1 {
		t.Fatalf("union %+v", d)
	}
	// Locked session, unknown idle, recovery/dead gap; neither extrapolates.
	tick(5, false, false, true, true, true)
	tick(6, true, false, true, true, true)
	tick(7, true, false, false, true, true)
	tick(8, true, false, true, true, true)
	tick(9, true, false, true, true, false)
	tick(100, true, false, true, true, false)
	newDay, _ := s.snapshot("", b.Add(100*time.Second))
	if newDay.PCIdleSeconds != nil {
		t.Fatal("unknown day after invalid samples", newDay)
	}
	tick(101, true, false, true, true, true)
	newDay, _ = s.snapshot("", b.Add(101*time.Second))
	if intValue(newDay.PCIdleSeconds) != 1 || intValue(newDay.Hours[0].EstimatedSlackingSeconds) != 1 {
		t.Fatal("new observed second")
	}
	// Input resumes, then fresh activity and phone overlap.
	tick(102, true, true, true, false, true)
	_ = s.markPhone(b.Add(103*time.Second), true, true)
	tick(103, true, true, true, false, true)
	tick(104, true, true, true, false, true)
	newDay, _ = s.snapshot("", b.Add(104*time.Second))
	if *newDay.PCIdleSeconds != 1 || newDay.PhoneOverlapSeconds != 1 || *newDay.EstimatedSlackingSeconds != 2 || newDay.ComputerSeconds != 2 {
		t.Fatal(newDay)
	}
	_ = s.setEnabled(false, b.Add(104*time.Second))
	tick(105, true, false, true, true, true)
	tick(106, true, false, true, true, true)
	newDay, _ = s.snapshot("", b.Add(106*time.Second))
	if *newDay.PCIdleSeconds != 1 {
		t.Fatal("disabled still recording")
	}
}
func TestIdle0903Migration(t *testing.T) {
	b := time.Date(2026, 12, 25, 10, 0, 0, 0, time.UTC)
	old := blankStatsDay(localDate(b), b)
	old.CoverageSeconds = 40
	old.ComputerSeconds = 20
	old.PhoneObservedSeconds = 15
	old.PhoneOverlapSeconds = 10
	old.Hours[10].ComputerSeconds = 20
	old.Hours[10].PhoneOverlapSeconds = 10
	s := newStats()
	s.save = func(StatsDisk) error { return nil }
	s.load(StatsDisk{true, map[string]StatsDay{old.Date: old}}, b)
	d, _ := s.snapshot("", b)
	encoded, _ := json.Marshal(d)
	m := map[string]any{}
	_ = json.Unmarshal(encoded, &m)
	if _, ok := m["pcIdleSeconds"]; ok {
		t.Fatal("old history fabricated")
	}
	s.tickObserved(b, true, false, true, nil, time.Time{}, true, true, false)
	s.tickObserved(b.Add(time.Second), true, false, true, nil, time.Time{}, true, true, true)
	d, _ = s.snapshot("", b.Add(time.Second))
	if *d.PCIdleSeconds != 1 || *d.EstimatedSlackingSeconds != 11 || *d.IdleObservedSeconds != 1 || d.ComputerSeconds != 20 {
		t.Fatal("partial migration", d)
	}
	// Marshal disk and reload. Atomic pointer replacement prevents alias races.
	data, _ := json.Marshal(s.disk)
	var disk StatsDisk
	_ = json.Unmarshal(data, &disk)
	c := newStats()
	c.load(disk, b.Add(time.Second))
	loaded, _ := c.snapshot("", b.Add(time.Second))
	if loaded.PCIdleSeconds == nil || *loaded.PCIdleSeconds != 1 || *loaded.EstimatedSlackingSeconds != 11 {
		t.Fatal("reload")
	}
	corrupt := disk.Days[old.Date]
	corrupt.PCIdleSeconds = statInt(5000)
	disk.Days[old.Date] = corrupt
	c = newStats()
	c.load(disk, b.Add(time.Second))
	loaded, _ = c.snapshot("", b)
	if loaded.PCIdleSeconds != nil || loaded.ComputerSeconds != 20 || loaded.PhoneOverlapSeconds != 10 {
		t.Fatal("salvage legacy, invalid extension", loaded)
	}
}
func TestIdle0903ClocksAndAPI(t *testing.T) {
	if !statsContinuousAwake(10000000, 10000000) || statsContinuousAwake(1000000, 10000000) || statsContinuousAwake(10000000, 30000000) || statsContinuousAwake(0, 0) {
		t.Fatal("suspend/unknown clock classification")
	}
	a, server := fixture(t)
	b := time.Date(2026, 12, 25, 10, 0, 0, 0, time.UTC)
	a.clockFn = func() time.Time { return b.Add(10 * time.Second) }
	a.stats.save = func(StatsDisk) error { return nil }
	_ = a.stats.setEnabled(true, b)
	a.stats.tickObserved(b, true, true, true, nil, time.Time{}, true, false, false)
	a.stats.tickObserved(b.Add(time.Second), true, true, true, nil, time.Time{}, true, false, true)
	// Wall-clock rollback must not create any extra idle seconds.
	a.stats.tickObserved(b.Add(-time.Second), true, false, true, nil, time.Time{}, true, true, true)
	d, _ := a.stats.snapshot("", b)
	if intValue(d.PCIdleSeconds) != 0 {
		t.Fatal("clock rollback")
	}
	code, _ := req(t, server, a.token, "GET", "/v11/stats", "", nil)
	if code != 403 {
		t.Fatal("remote permission", code)
	}
	_ = a.stats.setRemote(true)
	code, m := req(t, server, a.token, "GET", "/v11/stats", "", nil)
	if code != 200 || m["pcIdleSeconds"] != float64(0) || m["estimatedSlackingSeconds"] != float64(0) || m["idleObservedSeconds"] != float64(1) {
		t.Fatal(code, m)
	}
	hrs := m["hours"].([]any)
	if _, ok := hrs[0].(map[string]any)["pcIdleSeconds"]; ok {
		t.Fatal("hour unknown serialized")
	}
	if hrs[10].(map[string]any)["pcIdleSeconds"] != float64(0) {
		t.Fatal("known hourly zero omitted")
	}
}
