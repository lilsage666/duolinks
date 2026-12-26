package main

import (
	"errors"
	"math"
	"testing"
	"time"
)

func TestMultiLightProtocol(t *testing.T) {
	a, s := fixture(t)
	good := `{"readings":[{"id":"front","name":"Front ALS","lux":400,"role":"front"},{"id":"rear","name":"Rear ALS","lux":40,"role":"rear"}],"roomId":"rear"}`
	c, _ := req(t, s, a.token, "POST", "/v3/light", "application/json", []byte(good))
	if c != 200 {
		t.Fatal(c)
	}
	c, m := req(t, s, a.token, "GET", "/v1/status", "", nil)
	if c != 200 {
		t.Fatal(c, m)
	}
	l := m["light"].(map[string]any)
	if l["lux"].(float64) != 400 || l["sensorCount"].(float64) != 2 || l["actual"] != nil {
		t.Fatal(l)
	}
	for _, bad := range []string{`{"readings":[]}`, `{"readings":[{"id":"a","name":"n","lux":null,"role":"unknown"}]}`, `{"readings":[{"id":"a","name":"n","lux":-1,"role":"rear"}]}`, `{"readings":[{"id":"a","name":"n","lux":5,"role":"other"}]}`, `{"readings":[{"id":"a","name":"n","lux":5,"role":"rear"}],"roomId":"x"}`, `{"readings":[{"id":"a","name":"n","lux":5,"role":"rear"},{"id":"a","name":"n","lux":6,"role":"front"}]}`} {
		c, _ = req(t, s, a.token, "POST", "/v3/light", "application/json", []byte(bad))
		if c != 400 {
			t.Fatal("bad", c, bad)
		}
	}
	c, _ = req(t, s, a.token, "POST", "/v1/lux", "application/json", []byte(`{"lux":27}`))
	if c != 200 {
		t.Fatal(c)
	}
	a.mu.Lock()
	if a.lastLux != 27 || len(a.readings) != 1 {
		t.Fatal(a.lastLux, a.readings)
	}
	a.mu.Unlock()
}
func TestFusionAndCurve(t *testing.T) {
	rs := []Reading{{"room", "Room", 100, "rear"}, {"screen", "Screen", 900, "front"}}
	if fuse(rs, "room") != 900 {
		t.Fatal("max incorrectly limited")
	}
	if fuseWinner(rs, "room", "primary").Lux != 100 {
		t.Fatal("explicit primary not isolated")
	}
	rs[1].Lux = 70
	if fuse(rs, "room") != 100 || fuse(rs, "") != 100 {
		t.Fatal("max selection")
	}
	rs[1].Lux = 0
	if fuse(rs, "room") != 100 {
		t.Fatal("zero suppressed valid sensor")
	}
	if mapAnchors(5, 5, 500, 15, 80) != 15 || mapAnchors(500, 5, 500, 15, 80) != 80 {
		t.Fatal("anchor")
	}
	n, ok := normalized(10, 60, 110)
	if !ok || n != 50 {
		t.Fatal(n, ok)
	}
	if _, ok = normalized(50, 90, 80); ok {
		t.Fatal("invalid bounds accepted")
	}
}
func stableTestSamples(v float64) []calSample {
	now := time.Now()
	return []calSample{{v, now.Add(-4 * time.Second)}, {v, now.Add(-2 * time.Second)}, {v, now}}
}
func TestCalibrationRoundTrip(t *testing.T) {
	a, _ := fixture(t)
	a.sampleLight([]Reading{{"s", "Sensor", 40, "front"}}, "")
	cur := 33
	writes := []int{}
	a.queryFn = func() (DisplayState, error) {
		x := cur
		return DisplayState{ID: "one", Mode: "mock", Count: 1, Total: 1, Actual: &x}, nil
	}
	a.singleSetFn = func(id string, n int) error {
		if id != "one" {
			return errors.New("wrong target")
		}
		cur = n
		writes = append(writes, n)
		return nil
	}
	save := 0
	a.saveProfile = func(p CalProfile) error { save++; return nil }
	if e := a.calStart("s"); e != nil {
		t.Fatal(e)
	}
	if cur < 20 || cur > 100 {
		t.Fatal(cur)
	}
	for i := 0; i < 4; i++ {
		a.mu.Lock()
		a.cal.Samples = stableTestSamples(2)
		a.lastSeen = time.Now()
		a.mu.Unlock()
		if e := a.calNext(); e != nil {
			t.Fatal(e)
		}
		a.mu.Lock()
		a.cal.Samples = stableTestSamples(2 + float64(i+1)*10)
		a.lastSeen = time.Now()
		a.mu.Unlock()
		if e := a.calNext(); e != nil {
			t.Fatal(e)
		}
	}
	if a.cal.Active || cur != 33 || save != 1 || len(a.profile.Points) != 4 || a.profile.Points[0].Setting != 20 || a.profile.Points[3].Setting != 100 {
		t.Fatal(cur, save, a.profile, writes)
	}
	if e := a.calStart("s"); e == nil {
		t.Fatal("stale calibration data accepted")
	}
	a.sampleLight([]Reading{{"s", "Sensor", 40, "front"}}, "")
	if e := a.calStart("s"); e != nil {
		t.Fatal(e)
	}
	if e := a.calCancel("cancel"); e != nil || cur != 33 {
		t.Fatal(e, cur)
	}
}
func TestCalibrationRejectAndTimeout(t *testing.T) {
	if _, e := stableLux([]calSample{{1, time.Now().Add(-5 * time.Second)}, {20, time.Now().Add(-3 * time.Second)}, {1, time.Now()}}); e == nil {
		t.Fatal("unstable")
	}
	if _, e := calibratedProfile("one", []CalPoint{{20, 10}, {40, 3}, {60, 40}}); e == nil {
		t.Fatal("non-monotonic")
	}
	a, _ := fixture(t)
	a.sampleLight([]Reading{{"s", "Sensor", 40, "rear"}}, "")
	cur := 41
	a.queryFn = func() (DisplayState, error) {
		x := cur
		return DisplayState{ID: "one", Count: 1, Total: 1, Actual: &x}, nil
	}
	a.singleSetFn = func(_ string, n int) error { cur = n; return nil }
	if e := a.calStart("s"); e != nil {
		t.Fatal(e)
	}
	a.mu.Lock()
	a.cal.Deadline = time.Now().Add(-time.Second)
	a.mu.Unlock()
	a.tick()
	if a.cal.Active || cur != 41 {
		t.Fatal(cur)
	}
	a.sampleLight([]Reading{{"s", "Sensor", 40, "rear"}}, "")
	a.queryFn = func() (DisplayState, error) { return DisplayState{Count: 2, Total: 2}, nil }
	if e := a.calStart("s"); e == nil {
		t.Fatal("multiple monitors calibrated")
	}
}

func TestComfortBoundaryAndPosition(t *testing.T) {
	cases := []struct {
		x     float64
		level string
		p     float64
	}{
		{0, "very_dark", 0}, {37.5, "very_dark", .1}, {74.999, "very_dark", .2 * 74.999 / 75},
		{75, "dim", .2}, {137.5, "dim", .3}, {199.999, "dim", .2 + .2*124.999/125},
		{200, "comfortable", .4}, {350, "comfortable", .5}, {500, "comfortable", .6},
		{500.001, "bright", .6 + .2*.001/500}, {750, "bright", .7}, {1000, "bright", .8},
		{1000.001, "very_bright", .8 + .2*.001/1000}, {1500, "very_bright", .9}, {2000, "very_bright", 1}, {1000000, "very_bright", 1},
	}
	for _, v := range cases {
		c := classifyComfort(v.x)
		if c.Level != v.level || c.Position == nil || math.Abs(*c.Position-v.p) > 1e-9 || c.Label == "" || c.Advice == "" {
			t.Fatal(v, c)
		}
	}
	for _, v := range []float64{-1, math.NaN(), math.Inf(1)} {
		c := classifyComfort(v)
		if c.Level != "unknown" || c.Position != nil {
			t.Fatal(v, c)
		}
	}
}
func TestComfortFreshCalibrationAndAPI(t *testing.T) {
	r := newFakeRamp(t, 95)
	if c := r.a.lightStatusLocked(r.now).Comfort; c.Level != "unknown" || c.Position != nil {
		t.Fatal("no sample", c)
	}
	r.lux(200)
	c := r.a.lightStatusLocked(r.now).Comfort
	if c.Level != "comfortable" || c.Position == nil || *c.Position != .4 {
		t.Fatal(c)
	}
	r.a.cal.Active = true
	if c := r.a.lightStatusLocked(r.now).Comfort; c.Level != "unknown" || c.Position != nil {
		t.Fatal("calibrating", c)
	}
	r.a.cal.Active = false
	r.a.recovery = true
	if c := r.a.lightStatusLocked(r.now).Comfort; c.Level != "unknown" || c.Position != nil {
		t.Fatal("recovery", c)
	}
	r.a.recovery = false
	r.now = r.now.Add(13 * time.Second)
	if c := r.a.lightStatusLocked(r.now).Comfort; c.Level != "unknown" || c.Position != nil {
		t.Fatal("stale", c)
	}
	r.lux(1000)
	if c := r.a.lightStatusLocked(r.now).Comfort; c.Level != "bright" || c.Position == nil || *c.Position != .8 {
		t.Fatal("new sample", c)
	}
	r.a.alive = false
	if c := r.a.lightStatusLocked(r.now).Comfort; c.Level != "unknown" || c.Position != nil {
		t.Fatal("offline", c)
	}
	a, s := fixture(t)
	code, m := req(t, s, a.token, "GET", "/v1/status", "", nil)
	if code != 200 {
		t.Fatal(code, m)
	}
	c1 := m["light"].(map[string]any)["comfort"].(map[string]any)
	if c1["level"] != "unknown" || c1["position"] != nil {
		t.Fatal(c1)
	}
	code, _ = req(t, s, a.token, "POST", "/v3/light", "application/json", []byte(`{"readings":[{"id":"room","name":"Room","lux":200,"role":"rear"},{"id":"screen","name":"Screen","lux":800,"role":"front"}],"roomId":"room"}`))
	if code != 200 {
		t.Fatal(code)
	}
	code, m = req(t, s, a.token, "GET", "/v1/status", "", nil)
	if code != 200 {
		t.Fatal(code)
	}
	c1 = m["light"].(map[string]any)["comfort"].(map[string]any)
	if c1["level"] != "bright" || math.Abs(c1["position"].(float64)-.72) > 1e-9 {
		t.Fatal(c1)
	}
}
