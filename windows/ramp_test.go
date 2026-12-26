package main

import (
	"errors"
	"testing"
	"time"
)

type fakeRamp struct {
	a      *App
	now    time.Time
	cur    int
	writes []int
	times  []time.Time
	fail   bool
	id     string
	levels []int
}

func newFakeRamp(t *testing.T, cur int) *fakeRamp {
	a, _ := fixture(t)
	r := &fakeRamp{a: a, now: time.Now(), cur: cur, id: "screen"}
	a.clockFn = func() time.Time { return r.now }
	a.queryFn = func() (DisplayState, error) {
		v := r.cur
		return DisplayState{ID: r.id, Count: 1, Total: 1, Mode: "mock", Actual: &v, Levels: r.levels}, nil
	}
	a.singleSetFn = func(id string, n int) error { _, e := a.stepFn(id, n); return e }
	a.stepFn = func(id string, n int) (DisplayState, error) {
		if r.fail {
			return DisplayState{}, errors.New("fake driver error")
		}
		if id != r.id {
			t.Fatal("wrong display")
		}
		if n < 20 || n > 100 {
			t.Fatal("unsafe", n)
		}
		r.cur = n
		r.writes = append(r.writes, n)
		r.times = append(r.times, r.now)
		return a.queryFn()
	}
	a.display, _ = a.queryFn()
	return r
}
func (r *fakeRamp) lux(v float64)        { r.a.sample(v) }
func (r *fakeRamp) step(d time.Duration) { r.now = r.now.Add(d); r.a.tick() }
func TestLinearRampBothDirections(t *testing.T) {
	for _, row := range []struct {
		start, end int
		lux        float64
	}{{20, 100, 500}, {100, 20, 5}} {
		r := newFakeRamp(t, row.start)
		r.lux(row.lux)
		began := r.now
		for r.cur != row.end && r.now.Sub(began) < 3*time.Second {
			r.step(rampInterval)
		}
		elapsed := r.now.Sub(began)
		if r.cur != row.end || elapsed > 1000*time.Millisecond {
			t.Fatal(row, elapsed, r.writes)
		}
		prev := row.start
		for i, n := range r.writes {
			if (n-prev)*(row.end-row.start) <= 0 || absInt(n-prev) > 10 {
				t.Fatal("not monotonic linear", r.writes)
			}
			if i > 0 && r.times[i].Sub(r.times[i-1]) < rampInterval {
				t.Fatal("write interval")
			}
			prev = n
		}
		count := len(r.writes)
		r.step(time.Second)
		if len(r.writes) != count {
			t.Fatal("duplicate terminal command")
		}
		t.Logf("%d->%d in %s: %v", row.start, row.end, elapsed, r.writes)
	}
}
func TestDiscreteAndSlowRamp(t *testing.T) {
	r := newFakeRamp(t, 20)
	r.levels = []int{20, 25, 30, 35, 40, 45, 50, 55, 60, 65, 70, 75, 80, 85, 90, 95, 100}
	r.lux(500)
	for i := 0; i < 6 && r.cur < 100; i++ {
		r.step(450 * time.Millisecond)
	}
	if r.cur != 100 {
		t.Fatal(r.writes)
	}
	for _, n := range r.writes {
		if n%5 != 0 {
			t.Fatal("unsupported level", n)
		}
	}
	t.Logf("450ms slow backend: %v", r.writes)
}
func TestRampLatestTargetAndStale(t *testing.T) {
	r := newFakeRamp(t, 20)
	r.lux(500)
	r.step(rampInterval)
	r.step(rampInterval)
	if r.cur <= 20 {
		t.Fatal(r.writes)
	}
	r.lux(5)
	r.step(150 * time.Millisecond) // unconfirmed big change
	if r.a.filterInput != 500 {
		t.Fatal("spike accepted")
	}
	r.lux(5)
	r.step(150 * time.Millisecond)
	if r.a.filterInput != 5 {
		t.Fatal("second stable reading not accepted")
	}
	for i := 0; i < 30; i++ {
		r.step(rampInterval)
	}
	if r.cur != 20 {
		t.Fatal("did not reroute", r.writes, r.a.recommendLocked())
	}
	count := len(r.writes)
	r.step(13 * time.Second)
	if len(r.writes) != count {
		t.Fatal("stale write")
	}
}
func TestRampStopManualCalibrationAndFailure(t *testing.T) {
	r := newFakeRamp(t, 20)
	r.lux(500)
	r.step(rampInterval)
	count := len(r.writes)
	r.a.mu.Lock()
	r.a.auto = false
	r.a.mu.Unlock()
	r.step(rampInterval)
	if len(r.writes) != count {
		t.Fatal("auto disabled")
	}
	r.a.mu.Lock()
	r.a.auto = true
	r.a.manualHold = true
	r.a.mu.Unlock()
	r.step(rampInterval)
	if len(r.writes) != count {
		t.Fatal("manual hold")
	}
	r.a.mu.Lock()
	r.a.manualHold = false
	r.a.cal = Calibration{Active: true, Deadline: r.now.Add(time.Minute)}
	r.a.mu.Unlock()
	r.step(rampInterval)
	if len(r.writes) != count {
		t.Fatal("calibration race")
	}
	r.a.mu.Lock()
	r.a.cal.Active = false
	r.a.alive = false
	r.a.mu.Unlock()
	r.step(rampInterval)
	if len(r.writes) != count {
		t.Fatal("stopped")
	}
	r.a.mu.Lock()
	r.a.alive = true
	r.a.mu.Unlock()
	r.fail = true
	r.step(rampInterval)
	if r.a.retryAt.Before(r.now.Add(2 * time.Second)) {
		t.Fatal("no failure backoff")
	}
	r.fail = false
	r.step(150 * time.Millisecond)
	if len(r.writes) != count {
		t.Fatal("retry storm")
	}
	r.step(3 * time.Second)
	if len(r.writes) != count+1 {
		t.Fatal("recovery failed")
	}
}
func TestModePersistsUntilExplicitResume(t *testing.T) {
	r := newFakeRamp(t, 50)
	r.a.manualPermission = true
	persisted := true
	r.a.saveMode = func(on bool) error { persisted = on; return nil }
	code, e := r.a.applyManual("", 70)
	if code != 200 || e != nil || persisted || r.a.auto || !r.a.manualHold {
		t.Fatal("manual mode", code, e)
	}
	count := len(r.writes)
	r.now = r.now.Add(2 * time.Hour)
	r.lux(500)
	r.step(rampInterval)
	r.a.mu.Lock()
	r.a.alive = false
	r.a.haveLux = false
	r.a.mu.Unlock()
	r.step(rampInterval)
	r.a.mu.Lock()
	r.a.alive = true
	r.a.mu.Unlock()
	r.lux(500)
	r.step(rampInterval)
	if len(r.writes) != count || r.a.auto || !r.a.manualHold {
		t.Fatal("automatic resumed without consent")
	}
	code, e = r.a.resumeManual(r.a.token)
	if code != 200 || e != nil || !persisted || !r.a.auto || r.a.manualHold {
		t.Fatal("resume", code, e)
	}
	r.step(rampInterval)
	if len(r.writes) <= count {
		t.Fatal("didn't restart ramp")
	}
}
func TestLowLightHysteresis(t *testing.T) {
	r := newFakeRamp(t, 50)
	r.lux(70)
	r.now = r.now.Add(5 * time.Second)
	r.lux(74)
	if r.a.lightStatusLocked(r.now).LowLight {
		t.Fatal("too early")
	}
	r.now = r.now.Add(time.Second)
	if !r.a.lightStatusLocked(r.now).LowLight {
		t.Fatal("stable darkness not shown")
	}
	r.lux(90)
	r.now = r.now.Add(time.Second)
	if !r.a.lightStatusLocked(r.now).LowLight {
		t.Fatal("hysteresis flicker")
	}
	r.lux(101)
	r.now = r.now.Add(2 * time.Second)
	if !r.a.lightStatusLocked(r.now).LowLight {
		t.Fatal("cleared too early")
	}
	r.now = r.now.Add(time.Second)
	if r.a.lightStatusLocked(r.now).LowLight {
		t.Fatal("not cleared")
	}
	r.lux(15)
	r.now = r.now.Add(6 * time.Second)
	if !r.a.lightStatusLocked(r.now).LowLight {
		t.Fatal("second low")
	}
	r.now = r.now.Add(13 * time.Second)
	if r.a.lightStatusLocked(r.now).LowLight {
		t.Fatal("stale hint")
	}
}
