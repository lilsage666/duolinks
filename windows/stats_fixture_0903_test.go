package main

import (
	"encoding/json"
	"os"
	"testing"
	"time"
)

func TestIdle0903HTTPFixtures(t *testing.T) {
	a, server := fixture(t)
	b := time.Date(2026, 12, 26, 10, 0, 0, 0, time.UTC)
	a.clockFn = func() time.Time { return b.Add(2 * time.Second) }
	a.stats.save = func(StatsDisk) error { return nil }
	old := blankStatsDay("2026-12-24", b)
	old.CoverageSeconds = 600
	old.ComputerSeconds = 300
	old.PhoneObservedSeconds = 200
	old.PhoneOverlapSeconds = 100
	old.Hours[10].ComputerSeconds = 300
	old.Hours[10].PhoneOverlapSeconds = 100
	mixed := old
	mixed.Date = "2026-12-25"
	mixed.Hours = append([]StatsHour{}, old.Hours...)
	a.stats.load(StatsDisk{Enabled: true, Days: map[string]StatsDay{old.Date: old, mixed.Date: mixed}}, b)
	past := b.Add(-24 * time.Hour)
	a.stats.tickObserved(past, true, false, true, nil, time.Time{}, true, true, false)
	a.stats.tickObserved(past.Add(time.Second), true, false, true, nil, time.Time{}, true, true, true)
	a.stats.tickObserved(b, true, true, true, nil, time.Time{}, true, false, false)
	a.stats.tickObserved(b.Add(time.Second), true, true, true, nil, time.Time{}, true, false, true)
	_ = a.stats.setRemote(true)
	out := map[string]any{}
	for name, date := range map[string]string{"legacy": "2026-12-24", "mixed": "2026-12-25", "trueZero": "2026-12-26", "unknown": "2026-12-23"} {
		c, m := req(t, server, a.token, "GET", "/v11/stats?date="+date, "", nil)
		if c != 200 {
			t.Fatal(name, m)
		}
		out[name] = m
	}
	if dst := os.Getenv("DUOLINKS_STATS_FIXTURE_OUT"); dst != "" {
		data, e := json.MarshalIndent(out, "", "  ")
		if e != nil {
			t.Fatal(e)
		}
		if e = os.WriteFile(dst, data, 0600); e != nil {
			t.Fatal(e)
		}
	}
}
