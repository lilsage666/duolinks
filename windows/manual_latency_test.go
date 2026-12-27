package main

import (
	"encoding/json"
	"errors"
	"fmt"
	"net/http/httptest"
	"sync"
	"sync/atomic"
	"testing"
	"time"
)

func manualFixture(t *testing.T) (*App, *httptest.Server) {
	a, s := fixture(t)
	a.mu.Lock()
	a.manualPermission = true
	v := 50
	a.display = DisplayState{ID: "mock-one", Count: 1, Total: 1, Actual: &v}
	a.mu.Unlock()
	return a, s
}
func TestV33ManualFastPathTimingAndReadback(t *testing.T) {
	type measurement struct {
		first, response        time.Duration
		queries, writes, saves int
		beforeWriteQueries     int
	}
	run := func(useStep bool) measurement {
		a, s := manualFixture(t)
		cur := 50
		m := measurement{}
		start := time.Now()
		a.queryFn = func() (DisplayState, error) {
			m.queries++
			time.Sleep(45 * time.Millisecond)
			v := cur
			return DisplayState{ID: "mock-one", Count: 1, Total: 1, Actual: &v}, nil
		}
		step := func(id string, n int) (DisplayState, error) {
			if id != "mock-one" {
				return DisplayState{}, errBrightnessChanged
			}
			// Deterministic fake physical step includes the same identity check,
			// actual first write and readback in both comparisons.
			time.Sleep(15 * time.Millisecond)
			m.beforeWriteQueries = m.queries
			m.first = time.Since(start)
			m.writes++
			cur = n
			time.Sleep(25 * time.Millisecond)
			v := cur
			return DisplayState{ID: id, Count: 1, Total: 1, Actual: &v, Mode: "mock"}, nil
		}
		a.singleSetFn = func(id string, n int) error { _, e := step(id, n); return e }
		if useStep {
			a.stepFn = step
		}
		a.saveMode = func(on bool) error {
			if on {
				t.Error("manual unexpectedly saved as automatic")
			}
			m.saves++
			return nil
		}
		start = time.Now()
		c, r := req(t, s, a.token, "POST", "/v4/brightness", "application/json", []byte(`{"percent":80}`))
		m.response = time.Since(start)
		if c != 200 || r["actual"] != float64(80) || r["target"] != float64(80) || r["manualOverride"] != true {
			t.Fatal(c, r)
		}
		if m.writes != 1 || m.saves != 1 {
			t.Fatal(m)
		}
		return m
	}
	slow, fast := run(false), run(true)
	t.Logf("Simulated 45ms full survey / 15ms identity-before-write / 25ms readback: legacy first=%s response=%s queries=%d; fast first=%s response=%s queries=%d", slow.first, slow.response, slow.queries, fast.first, fast.response, fast.queries)
	// Assert the deterministic work removed from the physical path, rather
	// than comparing wall clocks that include HTTP/TLS/scheduler overhead.
	// Timing is still logged as diagnostics, not a hardware latency guarantee.
	if slow.queries != 2 || fast.queries != 0 || slow.beforeWriteQueries != 1 || fast.beforeWriteQueries != 0 {
		t.Fatal(slow, fast)
	}
}
func TestV33ManualLatestWinsSlowHardware(t *testing.T) {
	a, s := manualFixture(t)
	firstStarted, release := make(chan struct{}), make(chan struct{})
	var writes []int
	var writeMu sync.Mutex
	var inFlight, maxInFlight atomic.Int32
	saves := 0
	a.queryFn = func() (DisplayState, error) {
		t.Error("redundant hardware query")
		return DisplayState{}, errors.New("unexpected")
	}
	a.singleSetFn = func(string, int) error { t.Error("redundant single set"); return errors.New("unexpected") }
	a.saveMode = func(bool) error { saves++; return nil }
	a.stepFn = func(id string, n int) (DisplayState, error) {
		in := inFlight.Add(1)
		defer inFlight.Add(-1)
		if in > maxInFlight.Load() {
			maxInFlight.Store(in)
		}
		writeMu.Lock()
		writes = append(writes, n)
		i := len(writes)
		writeMu.Unlock()
		if i == 1 {
			close(firstStarted)
			<-release
		}
		v := n
		return DisplayState{ID: id, Count: 1, Total: 1, Actual: &v}, nil
	}
	type result struct {
		c int
		r map[string]any
	}
	send := func(n int) <-chan result {
		ch := make(chan result, 1)
		go func() {
			c, r := req(t, s, a.token, "POST", "/v4/brightness", "application/json", []byte(fmt.Sprintf(`{"percent":%d}`, n)))
			ch <- result{c, r}
		}()
		return ch
	}
	waitSeq := func(want uint64) {
		until := time.Now().Add(time.Second)
		for time.Now().Before(until) {
			a.mu.Lock()
			n := a.manualSerial
			a.mu.Unlock()
			if n >= want {
				return
			}
			time.Sleep(time.Millisecond)
		}
		t.Fatal("request not accepted at ingress")
	}
	b1 := send(60)
	<-firstStarted
	b2 := send(65)
	waitSeq(2)
	b3 := send(100)
	waitSeq(3)
	time.Sleep(120 * time.Millisecond)
	close(release)
	r1, r2, r3 := <-b1, <-b2, <-b3
	if r1.c != 200 || r2.c != 429 || r2.r["errorCode"] != "busy" || r3.c != 200 || r3.r["actual"] != float64(100) {
		t.Fatal(r1, r2, r3)
	}
	writeMu.Lock()
	defer writeMu.Unlock()
	if len(writes) != 2 || writes[0] != 60 || writes[1] != 100 || saves != 1 || maxInFlight.Load() != 1 {
		t.Fatal(writes, saves, maxInFlight.Load())
	}
	t.Logf("Slow fake hardware: [%d,%d] writes, old target 65 rejected, single in-flight, one saved manual mode", writes[0], writes[1])
}
func TestV33ManualDistinctErrorsAndStatus(t *testing.T) {
	a, s := manualFixture(t)
	writes := 0
	a.queryFn = func() (DisplayState, error) { return a.display, nil }
	a.singleSetFn = func(string, int) error { return nil }
	a.stepFn = func(id string, n int) (DisplayState, error) {
		writes++
		return DisplayState{}, errors.New("mock driver offline")
	}
	post := func(code int, reason string) {
		t.Helper()
		c, r := req(t, s, a.token, "POST", "/v4/brightness", "application/json", []byte(`{"percent":75}`))
		if c != code || r["errorCode"] != reason {
			t.Fatal(c, r)
		}
	}
	status := func(cal, recovering bool) {
		t.Helper()
		_, r := req(t, s, a.token, "GET", "/v1/status", "", nil)
		l := r["light"].(map[string]any)
		if l["calibrating"] != cal || l["recovering"] != recovering {
			b, _ := json.Marshal(l)
			t.Fatal(string(b))
		}
	}
	a.cal.Active = true
	post(409, "calibrating")
	status(true, false)
	a.cal.Active = false
	a.recovery = true
	post(409, "recovering")
	status(false, true)
	a.recovery = false
	status(false, false)
	a.display.Total = 2
	post(409, "unsupported")
	if writes != 0 {
		t.Fatal("invalid write")
	}
	a.display.Total = 1
	post(409, "hardware")
	status(false, false)
	a.lastManual = time.Time{}
	a.stepFn = func(string, int) (DisplayState, error) { return DisplayState{}, errBrightnessChanged }
	post(409, "display_changed")
	status(false, false)
	a.lastManual = time.Time{}
	a.manualPermission = false
	post(403, "unauthorized")
}
