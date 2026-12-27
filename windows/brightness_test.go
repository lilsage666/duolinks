package main

import (
	"errors"
	"testing"
	"time"
)

func TestManualBrightnessProtocol(t *testing.T) {
	a, s := fixture(t)
	fixed := time.Now()
	a.clockFn = func() time.Time { return fixed } // this HTTP protocol test asserts two requests fall inside the rate window
	cur := 70
	id := "test-screen"
	writes := 0
	a.queryFn = func() (DisplayState, error) {
		v := cur
		return DisplayState{ID: id, Count: 1, Total: 1, Actual: &v}, nil
	}
	a.singleSetFn = func(i string, n int) error {
		if i != id {
			return errors.New("wrong display")
		}
		cur = n
		writes++
		return nil
	}
	a.display, _ = a.queryFn()
	http := func(tok, path, body string, want int) {
		t.Helper()
		c, m := req(t, s, tok, "POST", path, "application/json", []byte(body))
		if c != want {
			t.Fatalf("%s %d want %d: %v", path, c, want, m)
		}
	}
	http("bad", "/v4/brightness", `{"percent":30}`, 401)
	http(a.token, "/v4/brightness", `{"percent":30}`, 403)
	if writes != 0 {
		t.Fatal("unauthorized write")
	}
	a.mu.Lock()
	a.manualPermission = true
	a.mu.Unlock()
	http(a.token, "/v4/brightness", `{"percent":-1}`, 400)
	http(a.token, "/v4/brightness", `{"percent":101}`, 400)
	http(a.token, "/v4/brightness", `{"percent":null}`, 400)
	http(a.token, "/v4/brightness", `{"percent":14,"cmd":"bad"}`, 400)
	http(a.token, "/v4/brightness", `{"percent":0}`, 200)
	if cur != 20 || writes != 1 || !a.overrideLocked(time.Now()) {
		t.Fatal(cur, writes)
	}
	c, m := req(t, s, a.token, "GET", "/v1/status", "", nil)
	l := m["light"].(map[string]any)
	if c != 200 || l["manualEnabled"] != true || l["manualOverride"] != true || l["autoEnabled"] != false || l["manualSupported"] != true || l["actual"] != float64(20) || l["rangeMin"] != float64(20) || l["rangeMax"] != float64(100) {
		t.Fatal(l)
	}
	http(a.token, "/v4/brightness", `{"percent":50}`, 429)
	a.mu.Lock()
	a.lastManual = time.Time{}
	a.mu.Unlock()
	http(a.token, "/v4/brightness", `{"percent":100}`, 200)
	if cur != 100 || writes != 2 {
		t.Fatal("maximum not reached", cur, writes)
	}
	a.sample(500)
	a.mu.Lock()
	a.lastApply = time.Time{}
	a.mu.Unlock()
	a.tick()
	if writes != 2 {
		t.Fatal("override replaced by auto")
	}
	a.mu.Lock()
	a.auto = false
	a.mu.Unlock()
	http(a.token, "/v4/brightness/resume", `{}`, 200)
	if a.overrideLocked(time.Now()) || !a.auto {
		t.Fatal("resume did not restore automatic mode")
	}
	a.mu.Lock()
	a.auto = true
	a.lastSeen = time.Now().Add(-13 * time.Second)
	a.lastApply = time.Time{}
	a.mu.Unlock()
	a.tick()
	if writes != 2 {
		t.Fatal("stale sensor caused write")
	}
	a.mu.Lock()
	a.cal.Active = true
	a.mu.Unlock()
	http(a.token, "/v4/brightness", `{"percent":20}`, 409)
	http(a.token, "/v4/brightness/resume", `{}`, 409)
	http(a.token, "/v4/brightness/profile", `{"trim":0,"minOffset":0,"maxOffset":0}`, 409)
	a.mu.Lock()
	a.cal.Active = false
	a.lastManual = time.Time{}
	a.mu.Unlock()
	id = "different-screen"
	http(a.token, "/v4/brightness", `{"percent":55}`, 409)
	if writes != 2 {
		t.Fatal("display changed, still wrote")
	}
}
func TestBrightnessProfileOffsets(t *testing.T) {
	a, s := fixture(t)
	v := 50
	a.queryFn = func() (DisplayState, error) { return DisplayState{ID: "one", Count: 1, Total: 1, Actual: &v}, nil }
	a.singleSetFn = func(string, int) error { return nil }
	a.display, _ = a.queryFn()
	a.manualPermission = true
	var persisted BrightnessOffsets
	saveCount := 0
	a.saveOffsets = func(p BrightnessOffsets) error { persisted = p; saveCount++; return nil }
	http := func(body string, want int) {
		t.Helper()
		c, m := req(t, s, a.token, "POST", "/v4/brightness/profile", "application/json", []byte(body))
		if c != want {
			t.Fatal(c, m)
		}
	}
	http(`{"trim":31,"minOffset":0,"maxOffset":0}`, 400)
	http(`{"trim":0,"minOffset":0}`, 400)
	http(`{"trim":30,"minOffset":30,"maxOffset":-30}`, 200)
	if lo, hi, ok := persisted.bounds(20, 100); !ok || lo != 80 || hi != 100 {
		t.Fatal(lo, hi, ok)
	}
	a.min = 45
	a.max = 55
	http(`{"trim":0,"minOffset":10,"maxOffset":-10}`, 400)
	a.min = 20
	a.max = 100
	http(`{"trim":-30,"minOffset":0,"maxOffset":30}`, 200)
	if lo, hi, ok := a.offsets.bounds(20, 100); !ok || lo != 20 || hi != 100 {
		t.Fatal(lo, hi)
	}
	a.profile = CalProfile{DisplayID: "one", Points: []CalPoint{{15, 5}, {40, 30}, {60, 110}, {80, 200}}}
	a.ema = 5
	if a.recommendLocked() != 20 {
		t.Fatal(a.recommendLocked())
	}
	a.ema = 500
	if a.recommendLocked() != 100 {
		t.Fatal(a.recommendLocked())
	}
	http(`{"trim":10,"minOffset":2,"maxOffset":-5}`, 200)
	a.ema = 5
	if a.recommendLocked() != 32 {
		t.Fatal(a.recommendLocked())
	}
	a.ema = 500
	if a.recommendLocked() != 100 {
		t.Fatal(a.recommendLocked())
	}
	if saveCount != 3 {
		t.Fatal(saveCount)
	}
	_, m := req(t, s, a.token, "GET", "/v1/status", "", nil)
	p := m["light"].(map[string]any)["profile"].(map[string]any)
	if p["trim"] != float64(10) || p["baseMin"] != float64(20) || p["baseMax"] != float64(100) {
		t.Fatal(p)
	}
}
func TestManualUnsupportedAndExpiry(t *testing.T) {
	a, s := fixture(t)
	a.manualPermission = true
	c, _ := req(t, s, a.token, "POST", "/v4/brightness", "application/json", []byte(`{"percent":55}`))
	if c != 409 {
		t.Fatal(c)
	}
	cur, writes := 50, 0
	a.queryFn = func() (DisplayState, error) {
		v := cur
		return DisplayState{ID: "test", Count: 1, Total: 1, Actual: &v}, nil
	}
	a.singleSetFn = func(_ string, n int) error { cur = n; writes++; return nil }
	a.display, _ = a.queryFn()
	a.sample(500)
	a.mu.Lock()
	a.manualHold = false
	a.mu.Unlock()
	a.tick()
	if writes != 1 || cur != 60 {
		t.Fatal(writes, cur)
	}
	a.mu.Lock()
	a.display.Total = 2
	a.lastApply = time.Time{}
	a.lastQuery = time.Now()
	a.mu.Unlock()
	a.tick()
	if writes != 1 {
		t.Fatal("multiple displays written")
	}
}
