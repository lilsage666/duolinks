package main

import (
	"fmt"
	"math"
	"time"
)

const rampInterval = 100 * time.Millisecond
const rampRate = 100.0
const rampFresh = 12 * time.Second
const filterTau = .45

func (a *App) clock() time.Time {
	if a.clockFn != nil {
		return a.clockFn()
	}
	return time.Now()
}
func (a *App) advanceFilterLocked(now time.Time) {
	if !a.haveLux || a.filterAt.IsZero() {
		return
	}
	dt := now.Sub(a.filterAt).Seconds()
	if dt <= 0 {
		return
	}
	// Continuous time filtering of logarithmic sensitivity, independent of HTTP cadence.
	f := 1 - math.Exp(-math.Min(dt, 4)/filterTau)
	a.ema = math.Expm1(math.Log1p(math.Max(0, a.ema)) + f*(math.Log1p(a.filterInput)-math.Log1p(math.Max(0, a.ema))))
	a.filterAt = now
}
func (a *App) acceptLuxLocked(x float64, now time.Time) {
	if !a.haveLux || now.Sub(a.lastSeen) > rampFresh || a.filterAt.IsZero() {
		a.ema = x
		a.filterInput = x
		a.filterAt = now
		a.jumpSince = time.Time{}
		return
	}
	a.advanceFilterLocked(now)
	// A single very large outlier must not replace a trustworthy baseline.
	// A second same-direction reading after 120ms confirms a sustained transition.
	d := math.Log1p(x) - math.Log1p(a.filterInput)
	if math.Abs(d) < math.Log(2.5) || math.Abs(x-a.filterInput) < 8 {
		a.filterInput = x
		a.jumpSince = time.Time{}
		return
	}
	if a.jumpSince.IsZero() || now.Sub(a.jumpSince) > 3*time.Second || (x-a.filterInput)*(a.jumpInput-a.filterInput) <= 0 {
		a.jumpInput = x
		a.jumpSince = now
		return
	}
	if now.Sub(a.jumpSince) >= 120*time.Millisecond {
		a.filterInput = x
		a.jumpSince = time.Time{}
	}
}
func supportedTarget(n, lo, hi int, levels []int) int {
	if len(levels) == 0 {
		return n
	}
	best, dist := n, 1000
	for _, v := range levels {
		if v < lo || v > hi {
			continue
		}
		d := absInt(v - n)
		if d < dist || (d == dist && v < best) {
			best, dist = v, d
		}
	}
	return best
}
func absInt(n int) int {
	if n < 0 {
		return -n
	}
	return n
}

// Monotonic linear ramp toward newest target. Hardware discrete steps are
// selected conservatively so they cannot pass the attainable recommendation.
func nextRampStep(cur, target int, elapsed time.Duration, levels []int) (int, bool) {
	if cur == target {
		return cur, false
	}
	budget := int(math.Floor(rampRate*elapsed.Seconds() + 1e-6))
	if budget < 1 {
		return cur, false
	}
	n := target
	if target > cur {
		if target-cur > budget {
			n = cur + budget
		}
		if cur < 20 && n < 20 {
			n = 20
		}
	} else {
		if cur-target > budget {
			n = cur - budget
		}
	}
	if len(levels) == 0 {
		return n, n != cur
	}
	best := cur
	for _, v := range levels {
		if v < 20 || v > 100 {
			continue
		}
		if target > cur && v > best && v <= n && v <= target {
			best = v
		}
		if target < cur && v < best && v >= n && v >= target {
			best = v
		}
	}
	return best, best != cur
}
func (a *App) clearRampLocked() { a.rampAt = time.Time{}; a.rampDisplay = ""; a.rampTarget = -1 }
func (a *App) canRampLocked(now time.Time) bool {
	return a.alive && !a.presence.Active && !a.fusionLimited && a.auto && !a.cal.Active && !a.recovery && !a.overrideLocked(now) && a.haveLux && now.Sub(a.lastSeen) >= 0 && now.Sub(a.lastSeen) <= rampFresh && (a.queryFn == nil && a.setFn != nil || a.queryFn != nil && a.brightnessCapableLocked())
}
func (a *App) tick() {
	// The single worker owns all brightness I/O through adjust. No frame queue.
	// Manual/calibration operations share the lock and can supersede the target.
	a.adjust.Lock()
	defer a.adjust.Unlock()
	if a.presenceHardwareTick() {
		return
	}
	a.mu.Lock()
	now := a.clock()
	if a.cal.Active {
		a.clearRampLocked()
		expired := now.After(a.cal.Deadline) || now.Sub(a.lastSeen) > rampFresh
		a.mu.Unlock()
		if expired {
			_ = a.finishCalibrationLocked("手机断开或超时，已取消", false)
		}
		return
	}
	if !a.alive {
		a.clearRampLocked()
		a.mu.Unlock()
		return
	}
	q := a.queryFn
	query := q != nil && (now.Sub(a.lastQuery) > 5*time.Second || (a.hold != nil && !a.hold.Deadline.IsZero() && !now.Before(a.hold.Deadline) && a.hold.ReturnAuto && a.freshHoldLightLocked(now) && (!a.hold.Remote || a.manualPermission) && (a.lastQuery.Before(a.hold.Deadline) || now.Sub(a.lastQuery) > time.Second)))
	if query {
		a.lastQuery = now
	}
	a.mu.Unlock()
	if query {
		d, e := q()
		a.mu.Lock()
		if e != nil {
			d = DisplayState{Mode: "不支持 / 未检测"}
		}
		a.display = d
		a.lastQuery = a.clock()
		a.mu.Unlock()
	}
	a.mu.Lock()
	now = a.clock()
	a.expireHoldLocked(now)
	a.nightlyTickLocked(now)
	if !a.canRampLocked(now) {
		a.clearRampLocked()
		a.mu.Unlock()
		return
	}
	if now.Before(a.retryAt) {
		a.mu.Unlock()
		return
	}
	a.advanceFilterLocked(now)
	target := a.recommendLocked()
	lo, hi, validBounds := a.offsets.bounds(a.min, a.max)
	if !validBounds {
		lo, hi, _ = BrightnessOffsets{}.bounds(a.min, a.max)
	}
	levels, reachable := boundedLevels092(a.display.Levels, lo, hi)
	if !reachable {
		a.clearRampLocked()
		a.brightness = "当前范围无可达亮度档位"
		a.mu.Unlock()
		return
	}
	cur := a.applied
	if a.display.Actual != nil {
		cur = *a.display.Actual
	}
	id := a.display.ID
	legacyUnknown := cur < 0
	if legacyUnknown {
		cur = target - 1
	} // test-only backend
	if !legacyUnknown && (cur == target || (absInt(cur-target) < 2 && target != 20 && target != 100 && a.rampAt.IsZero())) {
		a.clearRampLocked()
		a.mu.Unlock()
		return
	}
	// Start or reverse from current observed brightness; never carry an old
	// target or a large idle-time budget across an unrelated ramp.
	if a.rampAt.IsZero() || id != a.rampDisplay || ((target-cur)*(a.rampTarget-cur) < 0) {
		a.rampAt = now.Add(-rampInterval)
		a.rampDisplay = id
	}
	a.rampTarget = target
	if !a.lastApply.IsZero() && now.Sub(a.lastApply) < rampInterval {
		a.mu.Unlock()
		return
	}
	dt := now.Sub(a.rampAt)
	// Slow drivers merge elapsed frames, but never issue a queued burst.
	if dt > 1600*time.Millisecond {
		dt = 1600 * time.Millisecond
	}
	n, ok := nextRampStep(cur, target, dt, levels)
	// For legacy test backend first known write uses target.
	if a.queryFn == nil && a.applied < 0 {
		n = target
		ok = true
	}
	if !ok {
		a.mu.Unlock()
		return
	}
	a.lastApply = now
	a.rampAt = now
	ep := a.epoch
	step, single, set := a.stepFn, a.singleSetFn, a.setFn
	if a.exactStepFn != nil {
		step = a.exactStepFn
	}
	a.mu.Unlock()
	var observed DisplayState
	var e error
	mode := "单屏"
	if step != nil {
		observed, e = step(id, n)
	} else if q != nil {
		e = single(id, n)
		if e == nil {
			observed, e = q()
		}
	} else {
		mode, e = set(n)
	}
	a.mu.Lock()
	defer a.mu.Unlock()
	if e == nil && q != nil {
		a.display = observed
		a.lastQuery = a.clock()
	}
	if ep != a.epoch || !a.canRampLocked(a.clock()) {
		a.clearRampLocked()
		return
	}
	if e != nil {
		a.brightness = e.Error()
		a.retryAt = a.clock().Add(3 * time.Second)
		a.clearRampLocked()
		a.lastQuery = time.Time{}
		return
	}
	a.applied = n
	if observed.Actual != nil {
		a.applied = *observed.Actual
		mode = observed.Mode
	}
	if a.applied == cur && q != nil {
		a.retryAt = a.clock().Add(500 * time.Millisecond)
	}
	a.brightness = fmt.Sprintf("%d%% · %s", a.applied, mode)
}
