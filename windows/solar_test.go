package main

import (
	"context"
	"encoding/json"
	"errors"
	"math"
	"os"
	"strings"
	"testing"
	"time"
)

func forecastExample(t *testing.T, now time.Time, zone, rise, set string) forecastResponse {
	t.Helper()
	z, e := time.LoadLocation(zone)
	if e != nil {
		t.Fatal(e)
	}
	date := now.In(z).Format("2006-01-02")
	raw := `{"timezone":"` + zone + `","daily":{"time":["` + date + `"],"sunrise":["` + date + "T" + rise + `"],"sunset":["` + date + "T" + set + `"]}}`
	var r forecastResponse
	if e = json.Unmarshal([]byte(raw), &r); e != nil {
		t.Fatal(e)
	}
	return r
}
func waitSolar(t *testing.T, s *SolarController) {
	t.Helper()
	until := time.Now().Add(2 * time.Second)
	for time.Now().Before(until) {
		s.mu.Lock()
		busy := s.busy
		s.mu.Unlock()
		if !busy {
			return
		}
		time.Sleep(time.Millisecond)
	}
	t.Fatal("solar refresh stuck")
}
func TestV33ForecastRegionalDateDSTPolarAndFallback(t *testing.T) {
	now := time.Date(2026, 7, 1, 2, 0, 0, 0, time.UTC)
	pref := coordinatePref(40.7, -74.0)
	r := forecastExample(t, now, "America/New_York", "05:28", "20:31")
	c, e := parseForecast(r, pref.Latitude, pref.Longitude, now)
	if e != nil || c.Date != "2026-06-30" {
		t.Fatal(c, e)
	}
	p := defaultWarmth()
	p.Mode = "schedule"
	s := newSolar()
	s.load(pref, &c)
	q, when := s.schedule(p, now)
	if q.Sunrise != "05:28" || q.Sunset != "20:31" || when.Hour() != 22 || when.Location().String() != "America/New_York" {
		t.Fatal(q, when)
	}
	out := s.status(now, p)
	if out.Source != "cache" || out.Date != "2026-06-30" {
		t.Fatal(out)
	}
	winter := time.Date(2026, 12, 25, 2, 0, 0, 0, time.UTC)
	r = forecastExample(t, winter, "America/New_York", "07:15", "16:35")
	cw, e := parseForecast(r, pref.Latitude, pref.Longitude, winter)
	if e != nil || cw.Date != "2026-12-24" {
		t.Fatal(cw, e)
	}
	s.load(pref, &cw)
	q, when = s.schedule(p, winter)
	if when.Hour() != 21 || q.Sunrise != "07:15" {
		t.Fatal(q, when)
	}
	_, when = s.schedule(p, winter.Add(8*time.Hour))
	if when.Location() == nil {
		t.Fatal("nil")
	}
	out = s.status(winter.Add(8*time.Hour), p)
	if out.Source != "fallback" || out.Sunrise != p.Sunrise || out.Sunset != p.Sunset {
		t.Fatal(out)
	}
	r.Daily.Sunrise[0] = nil
	if _, e = parseForecast(r, pref.Latitude, pref.Longitude, winter); e == nil {
		t.Fatal("polar null accepted")
	}
	r = forecastExample(t, winter, "America/New_York", "12:00", "12:00")
	if _, e = parseForecast(r, pref.Latitude, pref.Longitude, winter); e == nil {
		t.Fatal("equal times accepted")
	}
	r = forecastExample(t, winter, "America/New_York", "07:15", "16:35")
	r.Daily.Time[0] = "2020-01-01"
	if _, e = parseForecast(r, pref.Latitude, pref.Longitude, winter); e == nil {
		t.Fatal("stale accepted")
	}
}
func TestV33SolarCacheRefreshCancelAndPermission(t *testing.T) {
	a, server := fixture(t)
	s := newSolar()
	a.solar = s
	w, f := mockWarmth(t)
	a.warmth = w
	w.solar = s
	s.savePrefs = func(SolarPrefs) error { return nil }
	s.saveCache = func(*SolarCache) error { return nil }
	now := time.Date(2026, 12, 25, 10, 0, 0, 0, time.UTC)
	a.clockFn = func() time.Time { return now }
	request := func(path, body string, want int) {
		t.Helper()
		c, m := req(t, server, a.token, "POST", path, "application/json", []byte(body))
		if c != want {
			t.Fatal(path, c, m)
		}
	}
	request("/v8/solar", `{"enabled":true,"latitude":52.5,"longitude":13.4}`, 403)
	a.manualPermission = true
	request("/v8/solar", `{"enabled":true,"latitude":52.51,"longitude":13.4}`, 400)
	request("/v8/solar", `{"enabled":false,"latitude":52.5,"longitude":13.4}`, 400)
	request("/v8/solar", `{"enabled":true}`, 400)
	s.forecast = func(_ context.Context, lat, lon float64, n time.Time) (SolarCache, error) {
		return parseForecast(forecastExample(t, n, "Europe/Berlin", "08:12", "15:58"), lat, lon, n)
	}
	request("/v8/solar", `{"enabled":true,"latitude":52.5,"longitude":13.4}`, 200)
	waitSolar(t, s)
	code, m := req(t, server, a.token, "GET", "/v1/status", "", nil)
	if code != 200 {
		t.Fatal(code, m)
	}
	st := m["solar"].(map[string]any)
	if st["source"] != "online" || st["sunrise"] != "08:12" || st["timezone"] != "Europe/Berlin" || st["configured"] != true {
		t.Fatal(st)
	}
	if _, present := st["latitude"]; present {
		t.Fatal("coords serialized")
	}
	request("/v8/solar/refresh", `{}`, 409)
	now = now.Add(time.Minute)
	s.forecast = func(context.Context, float64, float64, time.Time) (SolarCache, error) {
		return SolarCache{}, errors.New("network offline")
	}
	request("/v8/solar/refresh", `{}`, 200)
	waitSolar(t, s)
	if st := s.status(now, w.profile); st.Source != "cache" || st.Sunrise != "08:12" {
		t.Fatal(st)
	}
	request("/v8/warmth-enhanced", `{"enabled":true}`, 409)
	if !w.status(true).Enhanced || !w.status(true).Continuous || f.writes != 0 {
		t.Fatal("enhance while disabled wrote gamma")
	}
	request("/v8/solar", `{"enabled":false}`, 200)
	if st := s.status(now, w.profile); st.Source != "manual" || st.Sunrise != w.profile.Sunrise || st.Enabled {
		t.Fatal(st)
	}
	a.cal.Active = true
	request("/v8/warmth-enhanced", `{"enabled":false}`, 409)
	a.cal.Active = false
}
func TestV33SolarRejectsLateLocationResponse(t *testing.T) {
	s := newSolar()
	s.savePrefs = func(SolarPrefs) error { return nil }
	s.saveCache = func(*SolarCache) error { return nil }
	now := time.Date(2026, 12, 25, 10, 0, 0, 0, time.UTC)
	first, release, returned := make(chan struct{}), make(chan struct{}), make(chan struct{})
	s.forecast = func(_ context.Context, lat, lon float64, n time.Time) (SolarCache, error) {
		if lat == 52.5 {
			close(first)
			<-release
			defer close(returned)
		}
		return parseForecast(forecastExample(t, n, "Europe/Berlin", "08:00", "16:00"), lat, lon, n)
	}
	if e := s.configure(coordinatePref(52.5, 13.4), now); e != nil {
		t.Fatal(e)
	}
	<-first
	if e := s.configure(coordinatePref(51.5, 0.1), now.Add(4*time.Second)); e != nil {
		t.Fatal(e)
	}
	waitSolar(t, s)
	close(release)
	<-returned
	time.Sleep(15 * time.Millisecond)
	s.mu.Lock()
	c := s.cache
	s.mu.Unlock()
	if c == nil || c.Latitude != 51.5 {
		t.Fatal("late stale response accepted")
	}
	if s.kick(now.AddDate(0, 0, 1), false) != true {
		t.Fatal("next local day not refreshed")
	}
	waitSolar(t, s)
}
func TestV34ContinuousWarmthCurveAndReadback(t *testing.T) {
	g := identityGamma()
	last := g
	for level := 0; level <= 100; level++ {
		r := warmGamma(g, level)
		if !validGamma(r) || r[0] != g[0] {
			t.Fatal("invalid", level)
		}
		if level <= 50 {
			old := g
			for c, k := range []float64{1, 1 - .12*float64(level)/100, 1 - .30*float64(level)/100} {
				for i := range old[c] {
					old[c][i] = uint16(math.Round(float64(g[c][i]) * k))
				}
			}
			if r != old {
				t.Fatal("old lower curve changed", level)
			}
		}
		for c := 1; c < 3; c++ {
			for i := range r[c] {
				if r[c][i] > last[c][i] {
					t.Fatal("nonmonotone", level, c, i)
				}
			}
		}
		last = r
	}
	if warmGamma(g, 0) != g || warmthGain(0) != [3]float64{1, 1, 1} {
		t.Fatal("zero changed")
	}
	if g := warmthGain(1); math.Abs(g[1]-.82) > 1e-9 || math.Abs(g[2]-.58) > 1e-9 {
		t.Fatal(g)
	}
	// Compare finite-difference slopes on either side of the connection.
	eps := 1e-6
	for c := 1; c < 3; c++ {
		left := (warmthGain(.5)[c] - warmthGain(.5 - eps)[c]) / eps
		right := (warmthGain(.5 + eps)[c] - warmthGain(.5)[c]) / eps
		if math.Abs(left-right) > 1e-5 {
			t.Fatal("derivative discontinuity", c, left, right)
		}
	}
	if e := warmGamma(g, 100); e[1][255] != uint16(math.Round(65535*.82)) || e[2][255] != uint16(math.Round(65535*.58)) {
		t.Fatal("maximum")
	}
	w, f := mockWarmth(t)
	p := defaultWarmth()
	p.Enabled = true
	p.Strength = 100
	if e := w.configure(p, time.Now()); e != nil {
		t.Fatal(e)
	}
	if f.state.Ramp != warmGamma(g, 100) || !w.status(true).Continuous {
		t.Fatal("continuous not applied")
	}
	p.Enabled = false
	if e := w.configure(p, time.Now()); e != nil || f.state.Ramp != g {
		t.Fatal("original restore")
	}
}
func TestV33PublicBerlinLive(t *testing.T) {
	if os.Getenv("DUOLINKS_SOLAR_LIVE_TEST") != "1" {
		t.Skip("optional public non-sensitive API probe")
	}
	ctx, cancel := context.WithTimeout(context.Background(), 20*time.Second)
	defer cancel()
	rows, e := searchSolar(ctx, "Berlin")
	if e != nil || len(rows) == 0 {
		t.Fatalf("public city lookup: %v", e)
	}
	found := false
	for _, x := range rows {
		if strings.Contains(strings.ToLower(x.Label), "berlin") || strings.Contains(x.Label, "柏林") {
			found = true
			break
		}
	}
	if !found {
		t.Fatal("public Berlin not found")
	}
	c, e := fetchSolar(ctx, 52.5, 13.4, time.Now())
	if e != nil {
		t.Fatal(e)
	}
	t.Logf("Public Berlin (not user location): %s %s %s/%s", c.Date, c.Timezone, c.Sunrise, c.Sunset)
	if c.Tomorrow == nil {
		t.Fatal("public tomorrow data unavailable")
	}
	t.Logf("Validated actual next-day Berlin: %s %s/%s", c.Tomorrow.Date, c.Tomorrow.Sunrise, c.Tomorrow.Sunset)
}

func TestV34ContinuousDriverRejectRestoresOriginal(t *testing.T) {
	w, f := mockWarmth(t)
	p := defaultWarmth()
	p.Enabled = true
	p.Strength = 50
	if e := w.configure(p, time.Now()); e != nil {
		t.Fatal(e)
	}
	oldWrite := w.write
	enhanced := warmGamma(identityGamma(), 100)
	w.write = func(id string, expected, next GammaRamp) (GammaState, error) {
		if next == enhanced {
			return f.state, nil
		}
		return oldWrite(id, expected, next)
	}
	p.Strength = 100
	if e := w.configure(p, time.Now()); e == nil {
		t.Fatal("silent ignore must not report success")
	}
	if f.state.Ramp != identityGamma() || w.status(true).Enabled || w.status(true).Effective != nil {
		t.Fatal("driver failure did not safely restore and disable")
	}
}
