package main

import (
	"errors"
	"fmt"
	"math"
	"net/http"
	"time"
)

type BrightnessOffsets struct {
	Trim      int `json:"trim"`
	MinOffset int `json:"minOffset"`
	MaxOffset int `json:"maxOffset"`
}
type BrightnessProfile struct {
	BrightnessOffsets
	BaseMin int `json:"baseMin"`
	BaseMax int `json:"baseMax"`
}

func (b BrightnessOffsets) bounds(lo, hi int) (int, int, bool) {
	if b.Trim < -30 || b.Trim > 30 || b.MinOffset < -30 || b.MinOffset > 30 || b.MaxOffset < -30 || b.MaxOffset > 30 {
		return 0, 0, false
	}
	l := int(clamp(float64(lo+b.MinOffset+b.Trim), 20, 100))
	h := int(clamp(float64(hi+b.MaxOffset+b.Trim), 20, 100))
	return l, h, l < h
}

// Machine-readable brightness errors; HTTP status 409 alone is not calibration.
var (
	errBrightnessUnauthorized = errors.New("手机调光权限未授予")
	errBrightnessCalibrating  = errors.New("显示器校准进行中")
	errBrightnessRecovering   = errors.New("背光恢复待确认")
	errBrightnessUnsupported  = errors.New("仅支持单台可读写背光的显示器")
	errBrightnessChanged      = errors.New("显示器配置已改变，需重新检测")
	errBrightnessBusy         = errors.New("背光调节处理中")
	errBrightnessHardware     = errors.New("显示驱动写入或读回未确认")
	errBrightnessPersistence  = errors.New("无法保存亮度模式或恢复点")
)

const manualMinInterval = 100 * time.Millisecond

func brightnessErrorCode(code int, e error) string {
	switch {
	case errors.Is(e, errBrightnessCalibrating):
		return "calibrating"
	case errors.Is(e, errBrightnessRecovering):
		return "recovering"
	case errors.Is(e, errBrightnessUnsupported):
		return "unsupported"
	case errors.Is(e, errBrightnessChanged):
		return "display_changed"
	case errors.Is(e, errBrightnessBusy) || code == 429:
		return "busy"
	case errors.Is(e, errBrightnessUnauthorized) || code == 403:
		return "unauthorized"
	case errors.Is(e, errBrightnessPersistence):
		return "persistence"
	case code == 400:
		return "invalid"
	default:
		return "hardware"
	}
}
func (a *App) brightnessCapableLocked() bool {
	return a.queryFn != nil && a.singleSetFn != nil && a.display.Total == 1 && a.display.Count == 1 && a.display.ID != "" && a.display.Actual != nil
}
func (a *App) overrideLocked(_ time.Time) bool { return a.manualHold }
func (a *App) checkBrightnessLocked(token string, now time.Time, requireSupport bool) (int, error) {
	if token != "" && (!a.alive || token != a.token || !a.manualPermission) {
		return 403, errBrightnessUnauthorized
	}
	if a.cal.Active {
		return 409, errBrightnessCalibrating
	}
	if a.recovery {
		return 409, errBrightnessRecovering
	}
	if requireSupport && !a.brightnessCapableLocked() {
		return 409, errBrightnessUnsupported
	}
	return 200, nil
}
func (a *App) applyManual(token string, n int) (int, error) {
	if n < 0 || n > 100 {
		return 400, errors.New("亮度范围为 0–100%")
	}
	if n < 20 {
		n = 20
	}
	// Register newest authorized intent before waiting on the single hardware
	// owner. Old requests behind an in-flight write are superseded, not queued.
	a.mu.Lock()
	code, e := a.checkBrightnessLocked(token, a.clock(), true)
	if e != nil {
		a.mu.Unlock()
		return code, e
	}
	a.manualSerial++
	seq := a.manualSerial
	a.mu.Unlock()
	a.adjust.Lock()
	defer a.adjust.Unlock()
	a.mu.Lock()
	now := a.clock()
	code, e = a.checkBrightnessLocked(token, now, true)
	if e != nil {
		a.mu.Unlock()
		return code, e
	}
	if seq != a.manualSerial || (!a.lastManual.IsZero() && now.Sub(a.lastManual) < manualMinInterval) {
		a.mu.Unlock()
		return 429, errBrightnessBusy
	}
	id := a.display.ID
	q, set, step := a.queryFn, a.singleSetFn, a.stepFn
	a.lastManual = now
	a.mu.Unlock()
	// Legacy/fake backend retains original identity pre-read. Windows' native
	// step already verifies exact current monitor ID and single-display topology
	// before writing and returns the readback; redundant full surveys are slow.
	if step == nil {
		d, e := q()
		if e != nil || d.ID != id || d.Count != 1 || d.Total != 1 || d.Actual == nil {
			return 409, errBrightnessChanged
		}
	}
	a.mu.Lock()
	code, e = a.checkBrightnessLocked(token, a.clock(), true)
	if e == nil && seq != a.manualSerial {
		code, e = 429, errBrightnessBusy
	}
	if e == nil {
		if x := a.dropPresenceRecoveryLocked(); x != nil {
			code, e = 409, fmt.Errorf("%w: %v", errBrightnessPersistence, x)
		}
		if e == nil {
			// Once manual hold is already persisted, do not rewrite the same file
			// on each drag frame. Explicit recovery/auto toggles still persist.
			if a.auto || !a.manualHold || a.hold != nil {
				if x := a.setAutoModeLocked(false); x != nil {
					code, e = 409, fmt.Errorf("%w: %v", errBrightnessPersistence, x)
				}
			} else {
				a.clearRampLocked()
			}
		}
	}
	a.mu.Unlock()
	if e != nil {
		return code, e
	}
	var observed DisplayState
	if step != nil {
		observed, e = step(id, n)
	} else {
		e = set(id, n)
		if e == nil {
			observed, e = q()
		}
	}
	a.mu.Lock()
	defer a.mu.Unlock()
	a.clearRampLocked()
	a.lastApply = a.clock()
	if e != nil {
		// Do not report target as actual after failed driver/identity check.
		a.lastQuery = time.Time{}
		if errors.Is(e, errBrightnessChanged) {
			return 409, errBrightnessChanged
		}
		return 409, fmt.Errorf("%w: %v", errBrightnessHardware, e)
	}
	if observed.ID != id || observed.Count != 1 || observed.Total != 1 || observed.Actual == nil {
		a.lastQuery = time.Time{}
		return 409, errBrightnessChanged
	}
	a.applied = *observed.Actual
	a.display = observed
	a.lastQuery = a.clock()
	a.brightness = fmt.Sprintf("%d%% · %s", a.applied, observed.Mode)
	return 200, nil
}
func (a *App) resumeManual(token string) (int, error) {
	a.adjust.Lock()
	defer a.adjust.Unlock()
	a.mu.Lock()
	defer a.mu.Unlock()
	code, e := a.checkBrightnessLocked(token, time.Now(), true)
	if e != nil {
		return code, e
	}
	if e = a.setAutoModeLocked(true); e != nil {
		return 409, fmt.Errorf("%w: %v", errBrightnessPersistence, e)
	}
	a.lastApply = a.clock()
	return 200, nil
}
func (a *App) updateOffsets(token string, b BrightnessOffsets) (int, error) {
	a.adjust.Lock()
	defer a.adjust.Unlock()
	a.mu.Lock()
	defer a.mu.Unlock()
	if _, _, ok := b.bounds(a.min, a.max); !ok {
		return 400, errors.New("偏移范围为 ±30 个百分点；最低亮度必须低于最高亮度")
	}
	code, e := a.checkBrightnessLocked(token, time.Now(), token != "")
	if e != nil {
		return code, e
	}
	if a.saveOffsets != nil {
		if e = a.saveOffsets(b); e != nil {
			return 409, fmt.Errorf("%w: 无法保存亮度偏移", errBrightnessPersistence)
		}
	}
	a.offsets = b
	return 200, nil
}
func (a *App) brightnessHTTP(w http.ResponseWriter, r *http.Request, tok string) {
	var code int
	var err error
	var target int
	switch r.URL.Path {
	case "/v4/brightness":
		var p struct {
			Percent *float64 `json:"percent"`
		}
		if !smallJSON(w, r, &p) {
			return
		}
		if p.Percent == nil || math.IsNaN(*p.Percent) || math.IsInf(*p.Percent, 0) || *p.Percent < 0 || *p.Percent > 100 {
			reply(w, 400, map[string]any{"ok": false, "error": "invalid percent", "errorCode": "invalid"})
			return
		}
		target = int(math.Max(20, math.Round(*p.Percent)))
		code, err = a.applyManual(tok, target)
	case "/v4/brightness/resume":
		var p struct{}
		if !smallJSON(w, r, &p) {
			return
		}
		code, err = a.resumeManual(tok)
	case "/v4/brightness/profile":
		var p struct {
			Trim      *int `json:"trim"`
			MinOffset *int `json:"minOffset"`
			MaxOffset *int `json:"maxOffset"`
		}
		if !smallJSON(w, r, &p) {
			return
		}
		if p.Trim == nil || p.MinOffset == nil || p.MaxOffset == nil {
			fail(w, 400, "missing offsets")
			return
		}
		code, err = a.updateOffsets(tok, BrightnessOffsets{*p.Trim, *p.MinOffset, *p.MaxOffset})
	}
	if err != nil {
		reply(w, code, map[string]any{"ok": false, "error": err.Error(), "errorCode": brightnessErrorCode(code, err)})
		return
	}
	if r.URL.Path == "/v4/brightness" {
		a.mu.Lock()
		var actual *int
		if a.display.Actual != nil {
			v := *a.display.Actual
			actual = &v
		}
		hold := a.manualHold
		a.mu.Unlock()
		reply(w, 200, map[string]any{"ok": true, "target": target, "actual": actual, "manualOverride": hold})
		return
	}
	reply(w, 200, map[string]any{"ok": true})
}

// Approximate outside the calibration span using the nearest measured slope;
// never extrapolate beyond the selected hardware percentage bounds.
func relativeOutput(p CalProfile, n float64) float64 {
	ps := p.Points
	if len(ps) < 2 {
		return n
	}
	i := 1
	for i < len(ps)-1 && n > float64(ps[i].Setting) {
		i++
	}
	x0, x1 := float64(ps[i-1].Setting), float64(ps[i].Setting)
	if x1 <= x0 {
		return n
	}
	return math.Max(0, ps[i-1].Output+(n-x0)/(x1-x0)*(ps[i].Output-ps[i-1].Output))
}
func offsetProfileMap(p CalProfile, nominal, lo, hi int) int {
	if len(p.Points) < 3 || lo >= hi || nominal == lo || nominal == hi {
		return nominal
	}
	y0, y1 := relativeOutput(p, float64(lo)), relativeOutput(p, float64(hi))
	if y1 <= y0 {
		return nominal
	}
	y := y0 + float64(nominal-lo)/float64(hi-lo)*(y1-y0)
	l, h := float64(lo), float64(hi)
	for i := 0; i < 24; i++ {
		m := (l + h) / 2
		if relativeOutput(p, m) < y {
			l = m
		} else {
			h = m
		}
	}
	return int(math.Round(clamp((l+h)/2, float64(lo), float64(hi))))
}

// Both UI and authenticated resume deliberately choose and persist the mode.
// Never expire a manual hold or resume it merely because the network returns.
func (a *App) setAutoModeLocked(on bool) error {
	a.suppressNightlyLocked(a.clock())
	if a.saveHoldMode != nil {
		return a.commitHoldModeLocked(on, nil)
	}
	if a.saveMode != nil {
		if e := a.saveMode(on); e != nil {
			return errors.New("无法保存亮度模式")
		}
	}
	if on {
		a.manualSerial++
	}
	a.hold = nil
	a.auto = on
	a.manualHold = !on
	a.clearRampLocked()
	return nil
}
