package main

import (
	"testing"
	"time"
)

func TestStats91AuditShortSleepNotUsage(t *testing.T) {
	s := newStats()
	s.save = func(StatsDisk) error { return nil }
	t0 := time.Date(2026, 12, 27, 10, 0, 0, 0, time.UTC)
	if e := s.setEnabled(true, t0); e != nil {
		t.Fatal(e)
	}
	if e := s.markPhoneDevice(phone91a, "A", t0, true, true); e != nil {
		t.Fatal(e)
	}
	tick := func(n int, continuous bool) {
		s.tickObserved(t0.Add(time.Duration(n)*time.Second), true, true, true, nil, time.Time{}, true, false, continuous)
	}
	tick(0, false)
	tick(2, false) // Inclusive Windows clock advanced through a short suspend; do not count.
	d, _ := s.snapshot("", t0)
	if d.ComputerSeconds != 0 || d.PhoneOverlapSeconds != 0 || d.CoverageSeconds != 0 || len(d.Phones) != 0 {
		t.Fatalf("uncertified sleep miscounted %+v", d)
	}
	tick(3, true)
	d, _ = s.snapshot("", t0)
	if d.ComputerSeconds != 1 || d.PhoneOverlapSeconds != 1 || d.CoverageSeconds != 1 || len(d.Phones) != 1 {
		t.Fatalf("did not resume precisely %+v", d)
	}
	tick(4, false)
	tick(5, true)
	d, _ = s.snapshot("", t0)
	if d.ComputerSeconds != 2 || d.PhoneOverlapSeconds != 2 || d.CoverageSeconds != 2 {
		t.Fatalf("unknown interval backfilled %+v", d)
	}
}
