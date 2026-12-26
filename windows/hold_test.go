package main

import (
	"encoding/json"
	"errors"
	"net/http/httptest"
	"testing"
	"time"
)

func holdReq(action, source, until string, min int, auto bool) HoldRequest {
	p := HoldRequest{Action: action, Source: source, Until: until, ReturnAuto: &auto}
	if min != 0 {
		p.Minutes = &min
	}
	return p
}
func TestV35HoldFreshMeasurementAndExpiry(t *testing.T) {
	r := newFakeRamp(t, 65)
	a := r.a
	a.manualPermission = true
	p := holdReq("preview", "measure", "duration", 15, true)
	if _, code, e := a.applyHold(a.token, p); code != 409 || !errors.Is(e, errNoFreshLight) {
		t.Fatal(code, e)
	}
	r.lux(5)
	v, code, e := a.applyHold(a.token, p)
	if code != 200 || e != nil || v.Active || *v.Target != 20 || len(r.writes) != 0 {
		t.Fatal(v, code, e)
	}
	p.Action = "start"
	v, code, e = a.applyHold(a.token, p)
	if code != 200 || e != nil || !v.Active || *v.Target != 20 || a.auto || r.cur != 20 || len(r.writes) != 1 {
		t.Fatal(v, code, e, r.writes)
	}
	// Other readings must not change or replay the locked target.
	r.lux(500)
	r.step(5 * time.Minute)
	if r.cur != 20 || a.auto || a.hold == nil || len(r.writes) != 1 {
		t.Fatal("hold changed")
	}
	r.step(11 * time.Minute)
	if a.auto || a.hold == nil || !a.holdViewLocked(a.hold, true, r.now).AwaitingAuto {
		t.Fatal("stale input must wait")
	}
	r.lux(500)
	r.step(100 * time.Millisecond)
	if !a.auto || a.hold != nil {
		t.Fatal("fresh expiry did not resume")
	}
	t.Log("fresh preview read-only, fixed actual, elapsed with stale input waits, new fresh sensor resumes")
}
func TestV35HoldCurrentForeverCancellationAndCal(t *testing.T) {
	r := newFakeRamp(t, 62)
	a := r.a
	a.manualPermission = true
	v, c, e := a.applyHold(a.token, holdReq("start", "current", "forever", 0, false))
	if c != 200 || e != nil || v.Deadline != nil || *v.Target != 62 || len(r.writes) != 0 {
		t.Fatal(v, c, e)
	}
	if e := a.calStart("legacy"); e == nil {
		t.Fatal("calibration overlapped")
	}
	r.step(24 * time.Hour)
	if a.hold == nil || a.auto {
		t.Fatal("forever expired")
	}
	if c, e := a.applyManual(a.token, 71); c != 200 || e != nil || a.hold != nil || a.auto || r.cur != 71 {
		t.Fatal(c, e)
	}
	v, c, e = a.applyHold(a.token, holdReq("start", "current", "duration", 1, false))
	if c != 200 || e != nil {
		t.Fatal(v, c, e)
	}
	r.step(2 * time.Minute)
	if a.hold != nil || a.auto || r.cur != 71 {
		t.Fatal("manual expiry")
	}
	if _, c, e := a.applyHold(a.token, holdReq("cancel", "", "", 0, true)); c != 200 || e != nil || !a.auto {
		t.Fatal(c, e)
	}
}
func TestV35HoldClockSolarAndFallback(t *testing.T) {
	r := newFakeRamp(t, 50)
	a := r.a
	z, _ := time.LoadLocation("Europe/Berlin")
	r.now = time.Date(2026, 12, 25, 23, 40, 0, 0, z)
	h := holdReq("preview", "current", "sunrise", 0, true)
	d, src, e := a.holdDeadlineLocked(h, r.now)
	if e != nil || src != "manual" || d.Day() != 26 || d.Hour() != 6 || d.Minute() != 30 {
		t.Fatal(d, src, e)
	}
	a.solar = newSolar()
	p := coordinatePref(52.5, 13.4)
	c := SolarCache{Latitude: p.Latitude, Longitude: p.Longitude, Timezone: "Europe/Berlin", Date: "2026-12-25", Sunrise: "08:16", Sunset: "15:56", LastSuccess: r.now}
	a.solar.load(p, &c)
	r.now = time.Date(2026, 12, 25, 1, 0, 0, 0, z)
	d, src, e = a.holdDeadlineLocked(h, r.now)
	if e != nil || src != "online" || d.Hour() != 8 || d.Minute() != 16 {
		t.Fatal(d, src, e)
	}
	r.now = time.Date(2026, 12, 25, 23, 40, 0, 0, z)
	d, src, e = a.holdDeadlineLocked(h, r.now)
	if e != nil || src != "manual" || d.Day() != 26 || d.Hour() != 6 {
		t.Fatal(d, src, e)
	}
	r.now = time.Date(2027, 3, 27, 23, 0, 0, 0, z)
	d, ok := civilEvent(r.now, z, r.now.AddDate(0, 0, 1), "02:30")
	if !ok || d.Hour() != 3 || d.Minute() != 0 {
		t.Fatal("DST gap", d)
	}
	r.now = time.Date(2027, 10, 30, 23, 0, 0, 0, z)
	d, ok = civilEvent(r.now, z, r.now.AddDate(0, 0, 1), "02:30")
	if !ok || d.Hour() != 2 || d.Minute() != 30 {
		t.Fatal("DST overlap", d)
	}
}
func TestV35HoldRebootAndGuards(t *testing.T) {
	r := newFakeRamp(t, 62)
	a := r.a
	a.manualPermission = true
	var persisted BrightnessModeV35
	a.saveHoldMode = func(m BrightnessModeV35) error { persisted = m; return nil }
	v, c, e := a.applyHold(a.token, holdReq("start", "current", "duration", 1, true))
	if c != 200 || e != nil || v.Target == nil || persisted.Hold == nil || persisted.Auto {
		t.Fatal(v, c, e)
	}
	b, _ := json.Marshal(persisted)
	var restored BrightnessModeV35
	_ = json.Unmarshal(b, &restored)
	if !validStoredHold(restored.Hold) {
		t.Fatal(restored)
	}
	a.hold = restored.Hold
	a.manualPermission = false
	a.alive = false
	r.step(2 * time.Minute)
	if len(r.writes) != 0 || a.auto {
		t.Fatal("offline replay")
	}
	a.alive = true
	r.lux(600)
	r.step(100 * time.Millisecond)
	if a.auto || a.hold == nil {
		t.Fatal("remote permission revoked")
	}
	a.manualPermission = true
	a.recovery = true
	r.step(100 * time.Millisecond)
	if a.auto || a.hold == nil {
		t.Fatal("recovery conflict")
	}
	a.recovery = false
	a.presence.Active = true
	a.expireHoldLocked(r.now)
	if a.auto || a.hold == nil {
		t.Fatal("presence conflict")
	}
	a.presence.Active = false
	r.cur = 75
	a.display, _ = a.queryFn()
	r.step(100 * time.Millisecond)
	if a.auto || a.hold != nil || len(r.writes) != 0 || persisted.Hold != nil {
		t.Fatal("external change shouldn't overwrite")
	}
	a.saveHoldMode = func(m BrightnessModeV35) error { return errors.New("disk failure") }
	if _, c, e := a.applyHold(a.token, holdReq("start", "current", "forever", 0, false)); c != 409 || !errors.Is(e, errBrightnessPersistence) {
		t.Fatal(c, e)
	}
}
func TestV35HoldAuthenticatedWire(t *testing.T) {
	r := newFakeRamp(t, 65)
	a := r.a
	s := httptest.NewServer(a)
	defer s.Close()
	path := "/v9/brightness/hold"
	body := []byte(`{"action":"start","source":"current","until":"duration","minutes":60,"returnAuto":true}`)
	if c, _ := req(t, s, "wrong", "POST", path, "application/json", body); c != 401 {
		t.Fatal(c)
	}
	if c, _ := req(t, s, a.token, "POST", path, "application/json", body); c != 403 {
		t.Fatal(c)
	}
	a.manualPermission = true
	if c, _ := req(t, s, a.token, "POST", path, "application/json", []byte(`{"action":"start","source":"current","until":"duration","minutes":1441,"returnAuto":true}`)); c != 400 {
		t.Fatal(c)
	}
	if c, m := req(t, s, a.token, "POST", path, "application/json", body); c != 200 || m["hold"].(map[string]any)["active"] != true {
		t.Fatal(c, m)
	}
	if c, m := req(t, s, a.token, "GET", "/v1/status", "", nil); c != 200 || m["light"].(map[string]any)["hold"].(map[string]any)["target"] != float64(65) {
		t.Fatal(c, m)
	}
	if c, m := req(t, s, a.token, "POST", path, "application/json", []byte(`{"action":"cancel","returnAuto":false}`)); c != 200 || m["hold"].(map[string]any)["active"] != false {
		t.Fatal(c, m)
	}
}

func TestV35OfflineManualExpiry(t *testing.T) {
	r := newFakeRamp(t, 50)
	a := r.a
	if _, c, e := a.applyHold("", holdReq("start", "current", "duration", 1, false)); c != 200 || e != nil {
		t.Fatal(c, e)
	}
	a.alive = false
	r.now = r.now.Add(2 * time.Minute)
	a.holdOfflineTick()
	if a.hold != nil || a.auto || len(r.writes) != 0 {
		t.Fatal("offline manual expiry")
	}
}

func TestV35TomorrowActualSolarCache(t *testing.T) {
	r := newFakeRamp(t, 50)
	a := r.a
	z, _ := time.LoadLocation("Europe/Berlin")
	r.now = time.Date(2026, 12, 25, 23, 45, 0, 0, z)
	p := coordinatePref(52.5, 13.4)
	raw := `{"timezone":"Europe/Berlin","daily":{"time":["2026-12-25","2026-12-26"],"sunrise":["2026-12-25T08:16","2026-12-26T08:17"],"sunset":["2026-12-25T15:56","2026-12-26T15:57"]}}`
	var f forecastResponse
	_ = json.Unmarshal([]byte(raw), &f)
	c, e := parseForecast(f, p.Latitude, p.Longitude, r.now)
	if e != nil || c.Tomorrow == nil {
		t.Fatal(c, e)
	}
	a.solar = newSolar()
	a.solar.load(p, &c)
	req := holdReq("preview", "current", "sunrise", 0, true)
	d, src, e := a.holdDeadlineLocked(req, r.now)
	if e != nil || src != "online" || d.Day() != 26 || d.Hour() != 8 || d.Minute() != 17 {
		t.Fatal(d, src, e)
	}
	r.now = time.Date(2026, 12, 26, 2, 0, 0, 0, z)
	d, src, e = a.holdDeadlineLocked(req, r.now)
	if e != nil || src != "online" || d.Hour() != 8 || d.Minute() != 17 {
		t.Fatal(d, src, e)
	}
	c.Tomorrow.Date = "2026-12-29"
	a.solar.load(p, &c)
	r.now = time.Date(2026, 12, 25, 23, 45, 0, 0, z)
	d, src, e = a.holdDeadlineLocked(req, r.now)
	if e != nil || src != "manual" || d.Hour() != 6 {
		t.Fatal(d, src, e)
	}
	f.Daily.Sunrise[1] = nil
	c, e = parseForecast(f, p.Latitude, p.Longitude, r.now)
	if e != nil || c.Tomorrow != nil {
		t.Fatal("polar day tomorrow must not invalidate today", c, e)
	}
}
