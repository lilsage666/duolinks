package main

import (
	"fmt"
	"net/http/httptest"
	"testing"
	"time"
)

func TestV3501MaxFusionWireAndLock(t *testing.T) {
	r := newFakeRamp(t, 30)
	a := r.a
	a.manualPermission = true
	s := httptest.NewServer(a)
	defer s.Close()
	one := `{"id":"front","name":"Front","lux":226.6,"role":"front"}`
	zero := `{"id":"rear","name":"Rear","lux":0,"role":"rear","estimated":true}`
	send := func(rows, extra string, want int) {
		c, m := req(t, s, a.token, "POST", "/v3/light", "application/json", []byte(`{"readings":[`+rows+`]`+extra+`}`))
		if c != want {
			t.Fatal(c, m)
		}
	}
	for _, row := range []string{one + "," + zero, zero + "," + one} {
		send(row, `,"roomId":"rear","fusionMode":"max"`, 200)
		_, m := req(t, s, a.token, "GET", "/v1/status", "", nil)
		l := m["light"].(map[string]any)
		if l["lux"] != 226.6 || l["fusionSource"] != "front" || l["recommended"] != float64(a.recommendLuxLocked(226.6)) || l["comfort"].(map[string]any)["level"] != "comfortable" || l["fusionEstimated"] != false {
			t.Fatal(l)
		}
	}
	// Preview must use the same published maximum, not the lower sensor or old filter.
	n, c, e := a.applyHold(a.token, holdReq("preview", "measure", "duration", 60, true))
	if c != 200 || e != nil || *n.Target != a.recommendLuxLocked(226.6) || len(r.writes) != 0 {
		t.Fatal(n, c, e)
	}
	send(one+","+zero, `,"roomId":"rear","fusionMode":"primary"`, 200)
	if a.lastLux != 0 || a.fusionSource != "rear" || !a.fusionEstimated {
		t.Fatal(a.lastLux, a.fusionSource, a.fusionEstimated)
	}
	send(one, "", 200)
	if a.lastLux != 226.6 || a.fusionMode != "max" {
		t.Fatal(a.lastLux, a.fusionMode)
	}
	send(zero, "", 200)
	if a.lastLux != 0 || !a.fusionEstimated {
		t.Fatal(a.lastLux, a.fusionEstimated)
	}
	for _, b := range []string{one + "," + one, `{"id":"x","name":"x","lux":-1,"role":"rear"}`, `{"id":"x","name":"x","lux":5,"role":"front","estimated":true}`} {
		send(b, "", 400)
	}
	send(one, `,"fusionMode":"primary"`, 400)
	r.now = r.now.Add(13 * time.Second)
	_, m := req(t, s, a.token, "GET", "/v1/status", "", nil)
	l := m["light"].(map[string]any)
	if l["lux"] != nil || l["recommended"] != nil || l["fusionSource"] != "" {
		t.Fatal("stale included", l)
	}
	t.Logf("226.6 lx + 0 lx => published 226.6 lx, %d%%, comfortable; primary, estimate, single, invalid and stale passed", a.recommendLuxLocked(226.6))
}
func TestV3501FusionFeedbackAndCalibrationIsolation(t *testing.T) {
	r := newFakeRamp(t, 30)
	a := r.a
	rows := func(v float64) []Reading {
		return []Reading{{ID: "screen", Name: "Screen", Lux: v, Role: "front"}, {ID: "room", Name: "Room", Lux: 50, Role: "rear"}}
	}
	a.sampleLightMode(rows(100), "room", "max", nil)
	for i := 1; i <= 2; i++ {
		r.now = r.now.Add(300 * time.Millisecond)
		r.cur += 10
		a.display, _ = a.queryFn()
		a.lastApply = r.now
		a.sampleLightMode(rows(float64(100+i*50)), "room", "max", nil)
	}
	if !a.fusionLimited || a.lastLux != 200 || a.canRampLocked(r.now) {
		t.Fatal(fmt.Sprint(a.fusionLimited, a.lastLux))
	}
	a.sampleLightMode(rows(200), "room", "primary", nil)
	if a.fusionLimited || a.lastLux != 50 {
		t.Fatal("primary should clear guard")
	}
	a.cal = Calibration{Active: true, SensorID: "room", PhaseStart: r.now.Add(-3 * time.Second), Deadline: r.now.Add(time.Minute)}
	a.sampleLightMode(rows(400), "room", "max", nil)
	if len(a.cal.Samples) != 1 || a.cal.Samples[0].Lux != 50 {
		t.Fatal("calibration mixed max", a.cal.Samples)
	}
}
