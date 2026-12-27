package main

import (
	"errors"
	"net/http"
	"time"
)

const holdReadingFresh = 3 * time.Second

var errNoFreshLight = errors.New("照度数据无效或已过期；需重新测光并等待稳定")

type HoldRequest struct {
	Revision   *uint64 `json:"revision,omitempty"`
	epoch      *uint64
	Mode       string `json:"mode,omitempty"`
	Start      string `json:"start,omitempty"`
	End        string `json:"end,omitempty"`
	Action     string `json:"action"`
	Source     string `json:"source,omitempty"`
	Until      string `json:"until,omitempty"`
	Minutes    *int   `json:"minutes,omitempty"`
	ReturnAuto *bool  `json:"returnAuto"`
}
type BrightnessHold struct {
	Target                        int
	DisplayID                     string
	Source, Until, DeadlineSource string
	Created, Deadline             time.Time
	ReturnAuto, Remote, Nightly   bool
	// Persisted before the automatic nightly hardware operation; never
	// authorizes replay. Readback alone can settle an interrupted transaction.
	NightlyPending bool `json:",omitempty"`
	PendingTarget  int  `json:",omitempty"`
}
type HoldView struct {
	Version          int         `json:"version"`
	Revision         uint64      `json:"revision"`
	Nightly          NightlyPlan `json:"nightly"`
	Active           bool        `json:"active"`
	Target           *int        `json:"target"`
	Source           string      `json:"source"`
	Until            string      `json:"until"`
	Deadline         *string     `json:"deadline"`
	ReturnAuto       bool        `json:"returnAuto"`
	RemainingSeconds *int64      `json:"remainingSeconds"`
	DeadlineSource   string      `json:"deadlineSource"`
	CanMeasure       bool        `json:"canMeasure"`
	AwaitingAuto     bool        `json:"awaitingAuto"`
}
type BrightnessModeV35 struct {
	Auto bool
	Hold *BrightnessHold
}

func validStoredHold(h *BrightnessHold) bool {
	return h != nil && h.Target >= 0 && h.Target <= 100 && h.DisplayID != "" && !h.Created.IsZero() &&
		(!h.NightlyPending || h.Nightly && h.ReturnAuto && h.PendingTarget >= 20 && h.PendingTarget <= 100) &&
		(h.Source == "current" || h.Source == "measure") && ((h.Until == "forever" && h.Deadline.IsZero()) ||
		((h.Until == "duration" || h.Until == "sunrise" || h.Until == "sunset") && h.Deadline.After(h.Created) && h.Deadline.Sub(h.Created) <= 49*time.Hour))
}
func (a *App) freshHoldLightLocked(now time.Time) bool {
	return a.alive && a.haveLux && !a.fusionLimited && len(a.readings) > 0 && !a.cal.Active && !a.recovery && now.Sub(a.lastSeen) >= 0 && now.Sub(a.lastSeen) <= holdReadingFresh && a.jumpSince.IsZero()
}
func (a *App) holdViewLocked(h *BrightnessHold, active bool, now time.Time) HoldView {
	nplan := a.nightly
	if nplan.Mode == "" {
		nplan.Mode = "solar"
		nplan.Start = "18:00"
		nplan.End = "06:00"
	}
	nplan.Status = "已关闭"
	if nplan.Enabled {
		nplan.Status = "已启用"
		if a.nightly.Status != "" {
			nplan.Status = a.nightly.Status
		}
		if nplan.DisplayID != "" && a.display.ID != nplan.DisplayID {
			nplan.Status = "等待原显示器"
		} else if nplan.Remote && !a.manualPermission {
			nplan.Status = "等待调光授权"
		} else if !a.alive {
			nplan.Status = "等待服务启动"
		} else if nplan.Mode == "solar" && nplan.Status == "已启用" {
			warm := defaultWarmth()
			if a.warmth != nil {
				warm = a.warmth.status(false).WarmthProfile
			}
			sv := a.solar.status(now, warm)
			if sv.Source == "manual" {
				nplan.Status = "本机日出日落备用时间"
			}
		}
	}
	v := HoldView{Version: 45, Revision: a.holdRevisionLocked(), Nightly: nplan, Active: active, CanMeasure: a.freshHoldLightLocked(now), ReturnAuto: true}
	if h == nil {
		return v
	}
	n := h.Target
	v.Target = &n
	v.Source = h.Source
	v.Until = h.Until
	v.ReturnAuto = h.ReturnAuto
	v.DeadlineSource = h.DeadlineSource
	if !h.Deadline.IsZero() {
		d := h.Deadline.UTC().Format(time.RFC3339)
		v.Deadline = &d
		sec := int64(h.Deadline.Sub(now).Seconds())
		if sec < 0 {
			sec = 0
		}
		v.RemainingSeconds = &sec
		v.AwaitingAuto = active && h.ReturnAuto && !now.Before(h.Deadline)
	}
	return v
}

// Search real instants for a local event to avoid ambiguous/nonexistent DST civil times.
// If a requested minute doesn't exist on the spring-forward day, use the next valid local minute.
func civilEvent(after time.Time, zone *time.Location, date time.Time, hm string) (time.Time, bool) {
	minute, ok := clockMinute(hm)
	if !ok {
		return time.Time{}, false
	}
	day := date.In(zone)
	y, m, d := day.Date()
	start := time.Date(y, m, d, 0, 0, 0, 0, zone)
	end := start.AddDate(0, 0, 1)
	for t := start; t.Before(end); t = t.Add(time.Minute) {
		local := t.In(zone)
		if local.Hour()*60+local.Minute() >= minute && t.After(after) {
			return t, true
		}
		// Once a valid event has passed, today's event cannot become any later minute.
		if local.Hour()*60+local.Minute() >= minute {
			return time.Time{}, false
		}
	}
	return time.Time{}, false
}
func (a *App) holdDeadlineLocked(p HoldRequest, now time.Time) (time.Time, string, error) {
	switch p.Until {
	case "forever":
		if p.Minutes != nil {
			return time.Time{}, "", errors.New("持续锁定无需设置时长")
		}
		return time.Time{}, "", nil
	case "duration":
		if p.Minutes == nil || *p.Minutes < 1 || *p.Minutes > 1440 {
			return time.Time{}, "", errors.New("锁定时长须为 1–1440 分钟")
		}
		return now.Add(time.Duration(*p.Minutes) * time.Minute), "duration", nil
	case "sunrise", "sunset":
		if p.Minutes != nil {
			return time.Time{}, "", errors.New("日出日落锁定无需设置时长")
		}
		warm := defaultWarmth()
		if a.warmth != nil {
			warm = a.warmth.status(false).WarmthProfile
		}
		hm := warm.Sunrise
		if p.Until == "sunset" {
			hm = warm.Sunset
		}
		if event, ok := a.solar.holdNextEvent(now, p.Until); ok {
			return now.Add(event.Sub(now)), "online", nil
		}
		status := a.solar.status(now, warm)
		if status.Source == "online" || status.Source == "cache" {
			zone, e := time.LoadLocation(status.Timezone)
			if e == nil {
				online := status.Sunrise
				if p.Until == "sunset" {
					online = status.Sunset
				}
				if event, ok := civilEvent(now, zone, now, online); ok {
					return now.Add(event.Sub(now)), "online", nil
				}
				// Today's exact date is already past the selected event. Tomorrow's online
				// event is not cached, so use the selected region's next day & manual time.
				if event, ok := civilEvent(now, zone, now.In(zone).AddDate(0, 0, 1), hm); ok {
					return now.Add(event.Sub(now)), "manual", nil
				}
			}
		}
		zone := now.Location()
		if event, ok := civilEvent(now, zone, now, hm); ok {
			return now.Add(event.Sub(now)), "manual", nil
		}
		if event, ok := civilEvent(now, zone, now.AddDate(0, 0, 1), hm); ok {
			return now.Add(event.Sub(now)), "manual", nil
		}
	}
	return time.Time{}, "", errors.New("无法计算锁定截止时间")
}
func (a *App) commitHoldModeLocked(on bool, h *BrightnessHold) error {
	if a.saveHoldMode != nil {
		if e := a.saveHoldMode(BrightnessModeV35{on, h}); e != nil {
			return e
		}
	} else if a.saveMode != nil {
		if e := a.saveMode(on); e != nil {
			return e
		}
	}
	a.hold = h
	a.auto = on
	a.manualHold = !on
	a.manualSerial++
	a.clearRampLocked()
	return nil
}
func (a *App) applyHold(token string, p HoldRequest) (HoldView, int, error) {
	var zero HoldView
	if p.ReturnAuto == nil {
		return zero, 400, errors.New("未指定到期恢复模式")
	}
	if p.Action == "update" || p.Action == "nightlyEnable" || p.Action == "nightlyUpdate" || p.Action == "nightlyCapture" || p.Action == "nightlyDisable" {
		return a.applyHold45(token, p)
	}
	if p.Action == "cancel" {
		if p.Source != "" || p.Until != "" || p.Minutes != nil {
			return zero, 400, errors.New("解除锁定参数无效")
		}
		a.adjust.Lock()
		defer a.adjust.Unlock()
		a.mu.Lock()
		defer a.mu.Unlock()
		if !a.holdRequestValid(p) {
			return zero, 409, errors.New("亮度状态已更新")
		}
		code, e := a.checkBrightnessLocked(token, a.clock(), *p.ReturnAuto)
		if e != nil {
			return zero, code, e
		}
		a.suppressNightlyLocked(a.clock())
		if e = a.commitHoldModeLocked(*p.ReturnAuto, nil); e != nil {
			return zero, 409, errBrightnessPersistence
		}
		return a.holdViewLocked(nil, false, a.clock()), 200, nil
	}
	if (p.Action != "start" && p.Action != "preview") || (p.Source != "measure" && p.Source != "current") {
		return zero, 400, errors.New("亮度锁定方式无效")
	}
	// Do not allow presence's dimmed temporary value to become a held value.
	a.mu.Lock()
	code, e := a.checkBrightnessLocked(token, a.clock(), true)
	if e == nil && (!a.holdRequestValid(p) || a.presence.Active || a.presence.Recovery != nil) {
		code, e = 409, errBrightnessRecovering
	}
	a.mu.Unlock()
	if e != nil {
		return zero, code, e
	}

	a.adjust.Lock()
	defer a.adjust.Unlock()
	a.mu.Lock()
	now := a.clock()
	if !a.holdRequestValid(p) {
		a.mu.Unlock()
		return zero, 409, errors.New("亮度状态已更新")
	}
	code, e = a.checkBrightnessLocked(token, now, true)
	if e != nil {
		a.mu.Unlock()
		return zero, code, e
	}
	if a.presence.Active || a.presence.Recovery != nil {
		a.mu.Unlock()
		return zero, 409, errBrightnessRecovering
	}
	if p.Source == "measure" && !a.freshHoldLightLocked(now) {
		a.mu.Unlock()
		return zero, 409, errNoFreshLight
	}
	if _, _, e = a.holdDeadlineLocked(p, now); e != nil {
		a.mu.Unlock()
		return zero, 400, e
	}
	q, step, set, id := a.queryFn, a.stepFn, a.singleSetFn, a.display.ID
	if a.exactStepFn != nil {
		step = a.exactStepFn
	}
	serial := a.manualSerial
	a.mu.Unlock()
	observed, e := q()
	if e != nil || observed.ID != id || observed.Count != 1 || observed.Total != 1 || observed.Actual == nil {
		return zero, 409, errBrightnessChanged
	}
	a.mu.Lock()
	now = a.clock()
	code, e = a.checkBrightnessLocked(token, now, true)
	if e != nil || serial != a.manualSerial || !a.holdRequestValid(p) {
		a.mu.Unlock()
		if e != nil {
			return zero, code, e
		}
		return zero, 429, errBrightnessBusy
	}
	deadline, source, e := a.holdDeadlineLocked(p, now)
	if e != nil {
		a.mu.Unlock()
		return zero, 400, e
	}
	a.display = observed
	a.lastQuery = now
	n := *observed.Actual
	if p.Source == "measure" {
		if !a.freshHoldLightLocked(now) {
			a.mu.Unlock()
			return zero, 409, errNoFreshLight
		}
		// Use the current trustworthy fused reading, not the previous EMA tail.
		lo, hi, ok := a.offsets.bounds(a.min, a.max)
		if !ok {
			lo, hi, _ = BrightnessOffsets{}.bounds(a.min, a.max)
		}
		if _, reachable := boundedLevels092(observed.Levels, lo, hi); !reachable {
			a.mu.Unlock()
			return zero, 409, errors.New("当前范围无可达亮度档位")
		}
		n = a.recommendLuxLocked(a.lastLux)
	}
	h := &BrightnessHold{Target: n, DisplayID: id, Source: p.Source, Until: p.Until, DeadlineSource: source, Created: now, Deadline: deadline, ReturnAuto: *p.ReturnAuto, Remote: token != ""}
	if p.Action == "preview" {
		v := a.holdViewLocked(h, false, now)
		a.mu.Unlock()
		return v, 200, nil
	}
	if p.Source == "current" {
		if n < 0 || n > 100 {
			a.mu.Unlock()
			return zero, 409, errBrightnessHardware
		}
		a.suppressNightlyLocked(now)
		a.applied = n
		a.lastApply = now
		if e = a.commitHoldModeLocked(false, h); e != nil {
			a.mu.Unlock()
			return zero, 409, errBrightnessPersistence
		}
		v := a.holdViewLocked(h, true, now)
		a.mu.Unlock()
		return v, 200, nil
	}
	// Save manual mode before changing hardware. A failed or interrupted write
	// never leaves a scheduled command that could be replayed after restart.
	if e = a.commitHoldModeLocked(false, nil); e != nil {
		a.mu.Unlock()
		return zero, 409, errBrightnessPersistence
	}
	serial = a.manualSerial
	a.mu.Unlock()
	if p.Source == "measure" && n != *observed.Actual {
		if step != nil {
			observed, e = step(id, n)
		} else {
			e = set(id, n)
			if e == nil {
				observed, e = q()
			}
		}
		if e != nil || observed.ID != id || observed.Count != 1 || observed.Total != 1 || observed.Actual == nil {
			return zero, 409, errBrightnessHardware
		}
	}
	a.mu.Lock()
	defer a.mu.Unlock()
	a.display = observed
	a.lastQuery = a.clock()
	a.applied = *observed.Actual
	a.lastApply = a.clock()
	code, e = a.checkBrightnessLocked(token, a.clock(), true)
	if e != nil {
		return zero, code, e
	}
	if serial != a.manualSerial {
		return zero, 429, errBrightnessBusy
	}
	if *observed.Actual < 0 || *observed.Actual > 100 {
		return zero, 409, errBrightnessHardware
	}
	h.Target = *observed.Actual
	if e = a.commitHoldModeLocked(false, h); e != nil {
		return zero, 409, errBrightnessPersistence
	}
	return a.holdViewLocked(h, true, a.clock()), 200, nil
}

// Called while adjust and mu are both held, after the normal hardware read.
// No saved target is ever physically re-applied; external changes end the lock.
func (a *App) expireHoldLocked(now time.Time) {
	h := a.hold
	if h == nil || a.cal.Active || a.recovery || a.presence.Active || a.presence.Recovery != nil {
		return
	}
	if !h.Deadline.IsZero() && !now.Before(h.Deadline) && !h.ReturnAuto {
		_ = a.commitHoldModeLocked(false, nil)
		return
	}
	if !a.alive || !a.brightnessCapableLocked() {
		return
	}
	if a.display.ID != h.DisplayID {
		if h.NightlyPending {
			a.nightly.Status = "显示器已改变；每晚锁定已安全暂停"
		}
		_ = a.commitHoldModeLocked(false, nil)
		return
	}
	// If the scheduled operation was interrupted, inspect only: never reissue
	// the old target. A confirmed pre-write value can return to the prior auto
	// mode; a confirmed intended value is safely held until the deadline.
	if h.NightlyPending {
		if now.Before(h.Created) {
			a.nightly.Status = "系统时间已改变；每晚锁定已安全暂停"
			_ = a.commitHoldModeLocked(false, nil)
			return
		}
		actual := *a.display.Actual
		if actual < 0 || actual > 100 {
			return
		}
		if actual == h.Target && actual != h.PendingTarget {
			if !a.freshHoldLightLocked(now) || h.Remote && !a.manualPermission {
				return
			}
			if a.commitHoldModeLocked(true, nil) == nil {
				a.nightly.Status = "每晚锁定未成功；已恢复自动"
			}
			return
		}
		if actual != h.PendingTarget {
			// A different value may be an external/manual adjustment. Do not
			// silently overwrite it or later switch it back to automatic.
			a.nightly.Status = "亮度已改变；请手动恢复自动"
			_ = a.commitHoldModeLocked(false, nil)
			return
		}
		next := *h
		next.Target = actual
		next.NightlyPending = false
		next.PendingTarget = 0
		if a.commitHoldModeLocked(false, &next) != nil {
			return
		}
		a.nightly.Status = ""
		h = a.hold
	}
	if *a.display.Actual != h.Target {
		_ = a.commitHoldModeLocked(false, nil)
		return
	}
	// Runtime monotonic deadline survives wall-clock adjustment; after restart, a
	// clock earlier than creation cannot safely authorize a scheduled resumption.
	if now.Before(h.Created) {
		_ = a.commitHoldModeLocked(false, nil)
		return
	}
	if h.Deadline.IsZero() || now.Before(h.Deadline) || !a.freshHoldLightLocked(now) || h.Remote && !a.manualPermission {
		return
	}
	_ = a.commitHoldModeLocked(true, nil)
}
func (a *App) holdHTTP(w http.ResponseWriter, r *http.Request, tok string, gen ...uint64) {
	if r.Method == "GET" {
		a.mu.Lock()
		if !a.alive || a.token != tok {
			a.mu.Unlock()
			fail(w, 403, "connection changed")
			return
		}
		v := a.holdViewLocked(a.hold, a.hold != nil, a.clock())
		a.mu.Unlock()
		reply(w, 200, map[string]any{"ok": true, "hold": v})
		return
	}
	if r.Method != "POST" {
		fail(w, 405, "method not allowed")
		return
	}
	var p HoldRequest
	if !smallJSON(w, r, &p) {
		return
	}
	if len(gen) > 0 {
		p.epoch = &gen[0]
	}
	v, c, e := a.applyHold(tok, p)
	if e != nil {
		code := brightnessErrorCode(c, e)
		if errors.Is(e, errNoFreshLight) {
			code = "no_fresh_light"
		}
		reply(w, c, map[string]any{"ok": false, "error": e.Error(), "errorCode": code})
		return
	}
	reply(w, 200, map[string]any{"ok": true, "hold": v})
}

// Used by the UI timer while LAN service is stopped: an explicitly ordinary
// manual expiry needs no sensor, no device inspection, and no hardware write.
func (a *App) holdOfflineTick() {
	a.mu.Lock()
	h := a.hold
	due := !a.alive && h != nil && !h.ReturnAuto && !h.Deadline.IsZero() && !a.clock().Before(h.Deadline)
	a.mu.Unlock()
	if !due {
		return
	}
	a.adjust.Lock()
	defer a.adjust.Unlock()
	a.mu.Lock()
	defer a.mu.Unlock()
	if !a.alive && a.hold == h {
		a.expireHoldLocked(a.clock())
	}
}
