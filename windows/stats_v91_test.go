package main

import (
	"context"
	"encoding/json"
	"net/http/httptest"
	"strings"
	"testing"
	"time"
)

const phone91a = "11111111-1111-4111-8111-111111111111"
const phone91b = "22222222-2222-4222-8222-222222222222"

func TestStats91TwoPhonesUnionAndStale(t *testing.T) {
	s := newStats()
	s.save = func(StatsDisk) error { return nil }
	b := time.Date(2026, 12, 27, 12, 0, 0, 0, time.UTC)
	if s.markPhoneDevice(phone91a, "A", b, true, true) == nil {
		t.Fatal("opt-in bypass")
	}
	if e := s.setEnabled(true, b); e != nil {
		t.Fatal(e)
	}
	for _, id := range []string{phone91a, phone91b} {
		if e := s.markPhoneDevice(id, id, b, true, true); e != nil {
			t.Fatal(e)
		}
	}
	s.tick(b, true, true, true, nil, time.Time{})
	for i := 1; i <= 3; i++ {
		n := b.Add(time.Duration(i) * time.Second)
		s.markPhoneDevice(phone91a, "A", n, true, true)
		s.markPhoneDevice(phone91a, "A", n, true, true)
		s.markPhoneDevice(phone91b, "B", n, true, true)
		s.tick(n, true, true, true, nil, time.Time{})
	}
	d, _ := s.snapshot("", b)
	if d.ComputerSeconds != 3 || d.PhoneOverlapSeconds != 3 || d.PhoneObservedSeconds != 3 || len(d.Phones) != 2 || d.Phones[0].PhoneOverlapSeconds != 3 || d.Phones[1].PhoneOverlapSeconds != 3 || !validStatsPhones(d) {
		t.Fatalf("invalid dual stats %+v", d)
	}
	// Duplicate packets cannot double count; one phone's idle/lock must not erase other.
	s.resetPhoneDevice(phone91a)
	n := b.Add(4 * time.Second)
	s.markPhoneDevice(phone91b, "B", n, true, true)
	s.tick(n, true, true, true, nil, time.Time{})
	d, _ = s.snapshot("", b)
	if d.PhoneOverlapSeconds != 4 || d.Phones[0].PhoneOverlapSeconds != 3 || d.Phones[1].PhoneOverlapSeconds != 4 {
		t.Fatal("reset/peer independence")
	}
	// At stale TTL boundary no extrapolation, only surviving observed active intervals.
	for i := 5; i <= 13; i++ {
		s.tick(b.Add(time.Duration(i)*time.Second), true, true, true, nil, time.Time{})
	}
	d, _ = s.snapshot("", b)
	if d.PhoneOverlapSeconds != 11 || d.Phones[1].PhoneOverlapSeconds != 11 || d.ComputerSeconds != 13 {
		t.Fatalf("expired: %+v", d)
	}
	// Locked PC and next interval excluded; old idle calculation preserved.
	s.tickObserved(b.Add(14*time.Second), false, false, true, nil, time.Time{}, false, false, true)
	s.tickObserved(b.Add(15*time.Second), true, false, true, nil, time.Time{}, true, true, true)
	s.tickObserved(b.Add(16*time.Second), true, false, true, nil, time.Time{}, true, true, true)
	d, _ = s.snapshot("", b)
	if d.ComputerSeconds != 13 || intValue(d.PCIdleSeconds) != 1 || intValue(d.EstimatedSlackingSeconds) != 12 {
		t.Fatal("idle union")
	}
	// Round trip and deep snapshot copy.
	raw, _ := json.Marshal(s.disk)
	var disk StatsDisk
	json.Unmarshal(raw, &disk)
	r := newStats()
	r.load(disk, b)
	d, _ = r.snapshot("", b)
	if len(d.Phones) != 2 || d.Phones[1].PhoneOverlapSeconds != 11 {
		t.Fatal("restore")
	}
	d.Phones[0].Hours[12].PhoneOverlapSeconds = 99
	d2, _ := r.snapshot("", b)
	if d2.Phones[0].Hours[12].PhoneOverlapSeconds == 99 {
		t.Fatal("snapshot aliases")
	}
}
func TestStats91LegacyUnknownAndMalformed(t *testing.T) {
	b := time.Date(2026, 12, 27, 12, 0, 0, 0, time.UTC)
	old := blankStatsDay(localDate(b), b)
	old.ComputerSeconds = 3
	old.CoverageSeconds = 3
	old.PhoneObservedSeconds = 3
	old.PhoneOverlapSeconds = 2
	old.Hours[12].ComputerSeconds = 3
	old.Hours[12].PhoneOverlapSeconds = 2
	disk := StatsDisk{true, map[string]StatsDay{old.Date: old}}
	s := newStats()
	s.save = func(StatsDisk) error { return nil }
	s.load(disk, b)
	d, _ := s.snapshot("", b)
	if len(d.Phones) != 0 || d.UnassignedPhoneOverlapSeconds == nil || *d.UnassignedPhoneOverlapSeconds != 2 {
		t.Fatal("legacy unassigned")
	}
	s.markPhoneDevice(phone91a, "A", b, true, true)
	s.tick(b, true, true, true, nil, time.Time{})
	s.tick(b.Add(time.Second), true, true, true, nil, time.Time{})
	d, _ = s.snapshot("", b)
	if d.PhoneOverlapSeconds != 3 || len(d.Phones) != 1 || d.Phones[0].PhoneOverlapSeconds != 1 || *d.UnassignedPhoneOverlapSeconds != 2 {
		t.Fatal("legacy mixed")
	}
	d.Phones[0].PhoneOverlapSeconds = 100
	malformed := StatsDisk{true, map[string]StatsDay{d.Date: d}}
	r := newStats()
	r.load(malformed, b)
	f, _ := r.snapshot("", b)
	if len(f.Phones) != 0 || intValue(f.UnassignedPhoneOverlapSeconds) != 3 || f.PhoneOverlapSeconds != 3 {
		t.Fatal("corrupt phone breakdown fallback")
	}
	if e := s.clear(b); e != nil {
		t.Fatal(e)
	}
	f, _ = s.snapshot("", b)
	if f.PhoneOverlapSeconds != 0 || len(f.Phones) != 0 || f.UnassignedPhoneOverlapSeconds != nil {
		t.Fatal("clear")
	}
}

func TestStats91RemotePrivacy(t *testing.T) {
	a, _ := fixture(t)
	b := time.Date(2026, 12, 27, 12, 0, 0, 0, time.UTC)
	a.clockFn = func() time.Time { return b }
	a.stats.save = func(StatsDisk) error { return nil }
	a.stats.setEnabled(true, b)
	a.stats.markPhoneDevice(phone91a, "Alpha_private", b, true, true)
	a.stats.markPhoneDevice(phone91b, "Beta_private", b, true, true)
	a.stats.tick(b, true, true, true, nil, time.Time{})
	a.stats.tick(b.Add(time.Second), true, true, true, nil, time.Time{})
	do := func(id string, allowed bool) *httptest.ResponseRecorder {
		r := httptest.NewRequest("GET", "/v11/stats", nil)
		r = r.WithContext(context.WithValue(r.Context(), contextKey91{}, actor91{ID: id, Grants: GrantBits{Stats: allowed}}))
		w := httptest.NewRecorder()
		a.statsHTTP(w, r, a.token, a.epoch)
		return w
	}
	wa := do(phone91a, true)
	if wa.Code != 200 || !strings.Contains(wa.Body.String(), "Alpha_private") || strings.Contains(wa.Body.String(), "Beta_private") || strings.Contains(wa.Body.String(), phone91b) {
		t.Fatalf("A scope: %d %s", wa.Code, wa.Body)
	}
	wb := do(phone91b, false)
	if wb.Code != 403 {
		t.Fatal("separate grant failure")
	}
	wb = do(phone91b, true)
	if wb.Code != 200 || strings.Contains(wb.Body.String(), "Alpha_private") || !strings.Contains(wb.Body.String(), "Beta_private") {
		t.Fatal("B scope")
	}
}
