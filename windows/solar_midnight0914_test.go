package main

import (
	"context"
	"errors"
	"testing"
	"time"
)

func TestAudit0914TomorrowWarmthWhileOffline(t *testing.T) {
	pref := coordinatePref(40.7, -74.0)
	s := newSolar()
	stamp := time.Date(2026, 3, 7, 20, 0, 0, 0, time.UTC)
	now := time.Date(2026, 3, 8, 13, 0, 0, 0, time.UTC)
	c := SolarCache{Latitude: pref.Latitude, Longitude: pref.Longitude, Timezone: "America/New_York", Date: "2026-03-07", Sunrise: "06:23", Sunset: "17:53", LastSuccess: stamp, FutureChecked: true, Tomorrow: &SolarDay{"2026-03-08", "07:21", "18:55"}}
	s.load(pref, &c)
	s.online = true
	p := defaultWarmth()
	p.Mode = "schedule"
	p.Sunrise = "06:00"
	p.Sunset = "18:00"
	info := s.status(now, p)
	q, when := s.schedule(p, now)
	if info.Source != "cache" || info.Date != c.Tomorrow.Date || info.Sunrise != "07:21" || q.Sunrise != "07:21" || q.Sunset != "18:55" || when.Location().String() != c.Timezone {
		t.Fatalf("status=%s date=%s rise=%s modeRise=%s modeSet=%s zone=%s", info.Source, info.Date, info.Sunrise, q.Sunrise, q.Sunset, when.Location())
	}
	s.forecast = func(context.Context, float64, float64, time.Time) (SolarCache, error) {
		return SolarCache{}, errors.New("offline fixture")
	}
	if !s.kick(now, false) {
		t.Fatal("cache hid next-day refresh")
	}
	waitSolar(t, s)
	if out := s.status(now, p); out.Source != "cache" {
		t.Fatal(out.Source)
	}
	for _, next := range []*SolarDay{nil, {"2026-03-09", "07:21", "18:55"}, {"2026-03-08", "25:00", "18:55"}, {"2026-03-08", "18:55", "18:55"}} {
		c.Tomorrow = next
		s.load(pref, &c)
		if out := s.status(now, p); out.Source != "fallback" {
			t.Fatal("invalid/adjoining date accepted", out)
		}
	}
}
