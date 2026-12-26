package main

import (
	"errors"
	"time"
)

type NightlyPlan struct {
	Enabled   bool   `json:"enabled"`
	Target    *int   `json:"target"`
	Mode      string `json:"mode"`
	Start     string `json:"start"`
	End       string `json:"end"`
	Status    string `json:"status"`
	DisplayID string `json:"-"`
	Last      string `json:"-"`
	Remote    bool   `json:"-"`
}
type NightlyStored struct {
	Plan            NightlyPlan
	DisplayID, Last string
	Remote          bool
}

var holdEpoch45 = uint64(time.Now().UnixMilli()) * 1024

func (a *App) holdRevisionLocked() uint64 { return holdEpoch45 + a.manualSerial + a.epoch }
func (a *App) holdRequestValid(p HoldRequest) bool {
	return (p.Revision == nil || *p.Revision == a.holdRevisionLocked()) && (p.epoch == nil || *p.epoch == a.epoch)
}
func nightTimes(p NightlyPlan, now time.Time) (time.Time, time.Time, string, bool) {
	start, end := p.Start, p.End
	s, ok := clockMinute(start)
	e, ok2 := clockMinute(end)
	if !ok || !ok2 || s <= e {
		return time.Time{}, time.Time{}, "", false
	}
	z := now.Location()
	for _, d := range []time.Time{now.AddDate(0, 0, -1), now} {
		day := d.In(z)
		y, m, dayNum := day.Date()
		b := time.Date(y, m, dayNum, 0, 0, 0, 0, z)
		st, ok := civilEvent(b.Add(-time.Minute), z, b, start)
		ed, ok2 := civilEvent(b, z, b.AddDate(0, 0, 1), end)
		if ok && ok2 && !now.Before(st) && now.Before(ed) {
			return st, ed, b.Format("2006-01-02"), true
		}
	}
	return time.Time{}, time.Time{}, "", false
}
func (a *App) nightlyWindow(now time.Time) (time.Time, time.Time, string, bool) {
	p := a.nightly
	if p.Mode != "solar" {
		return nightTimes(p, now)
	}
	warm := defaultWarmth()
	if a.warmth != nil {
		warm = a.warmth.status(false).WarmthProfile
	}
	p.Start, p.End = warm.Sunset, warm.Sunrise
	z := now.Location()
	days := map[string]SolarDay{}
	if sc := a.solar; sc != nil {
		sc.mu.Lock()
		if sc.pref.Enabled && sc.cache != nil && sc.zone != nil {
			if _, ok := validSolarCache(*sc.cache, sc.pref); ok {
				z = sc.zone
				c := sc.cache
				days[c.Date] = SolarDay{c.Date, c.Sunrise, c.Sunset}
				if c.Tomorrow != nil {
					days[c.Tomorrow.Date] = *c.Tomorrow
				}
			}
		}
		sc.mu.Unlock()
	}
	now = now.In(z)
	for _, date := range []time.Time{now.AddDate(0, 0, -1), now} {
		y, m, d := date.Date()
		day := time.Date(y, m, d, 0, 0, 0, 0, z)
		next := day.AddDate(0, 0, 1)
		start, end := p.Start, p.End
		if a, ok := days[day.Format("2006-01-02")]; ok {
			start = a.Sunset
		}
		if a, ok := days[next.Format("2006-01-02")]; ok {
			end = a.Sunrise
		}
		st, ok := civilEvent(day.Add(-time.Minute), z, day, start)
		en, ok2 := civilEvent(day, z, next, end)
		if ok && ok2 && !now.Before(st) && now.Before(en) && en.Sub(st) <= 25*time.Hour {
			return st, en, day.Format("2006-01-02"), true
		}
	}
	return time.Time{}, time.Time{}, "", false
}
func (a *App) saveNightlyLocked(p NightlyPlan) error {
	if a.saveNightly != nil {
		if e := a.saveNightly(NightlyStored{p, p.DisplayID, p.Last, p.Remote}); e != nil {
			return e
		}
	}
	a.nightly = p
	return nil
}
func (a *App) suppressNightlyLocked(now time.Time) {
	if !a.nightly.Enabled {
		return
	}
	_, _, key, ok := a.nightlyWindow(now)
	if ok && key > a.nightly.Last {
		p := a.nightly
		p.Last = key
		_ = a.saveNightlyLocked(p)
	}
}
func (a *App) applyHold45(token string, p HoldRequest) (HoldView, int, error) {
	var zero HoldView
	a.adjust.Lock()
	defer a.adjust.Unlock()
	a.mu.Lock()
	defer a.mu.Unlock()
	now := a.clock()
	fail := func(s string) (HoldView, int, error) { return zero, 409, errors.New(s) }
	if !a.holdRequestValid(p) {
		return fail("亮度状态已更新，请重试")
	}
	if c, e := a.checkBrightnessLocked(token, now, p.Action != "nightlyDisable" && p.Action != "update"); e != nil {
		return zero, c, e
	}
	if a.presence.Active || a.presence.Recovery != nil {
		return fail("请先恢复显示器")
	}
	if p.Action == "update" {
		if a.hold == nil {
			return fail("未锁定亮度")
		}
		d, src, e := a.holdDeadlineLocked(p, now)
		if e != nil {
			return zero, 400, e
		}
		h := *a.hold
		h.Created = now
		h.Deadline = d
		h.Until = p.Until
		h.DeadlineSource = src
		h.ReturnAuto = *p.ReturnAuto
		h.Nightly = false
		a.suppressNightlyLocked(now)
		if e = a.commitHoldModeLocked(false, &h); e != nil {
			return fail("保存失败")
		}
		return a.holdViewLocked(a.hold, true, now), 200, nil
	}
	n := a.nightly
	switch p.Action {
	case "nightlyDisable":
		n.Enabled = false
	case "nightlyEnable", "nightlyUpdate":
		st, ok := clockMinute(p.Start)
		ed, ok2 := clockMinute(p.End)
		if p.Mode != "solar" && p.Mode != "fixed" || !ok || !ok2 || (p.Mode == "fixed" && st <= ed) {
			return zero, 400, errors.New("夜间时间无效（须跨午夜）")
		}
		n.Mode, n.Start, n.End = p.Mode, p.Start, p.End
		n.Enabled = true
		if p.Action == "nightlyUpdate" && (!a.nightly.Enabled || n.Target == nil) {
			return fail("请先启用每晚锁定")
		}
	case "nightlyCapture":
		if !n.Enabled {
			return fail("请先启用每晚锁定")
		}
	default:
		return zero, 400, errors.New("操作无效")
	}
	if p.Action == "nightlyEnable" || p.Action == "nightlyCapture" {
		id, q, seq := a.display.ID, a.queryFn, a.manualSerial
		a.mu.Unlock()
		o, e := q()
		a.mu.Lock()
		if e != nil || o.ID != id || o.Count != 1 || o.Total != 1 || o.Actual == nil || *o.Actual < 0 || *o.Actual > 100 || seq != a.manualSerial || !a.holdRequestValid(p) {
			return fail("无法读取当前实际亮度")
		}
		if c, e := a.checkBrightnessLocked(token, a.clock(), true); e != nil {
			return zero, c, e
		}
		v := *o.Actual
		n.Target = &v
		n.DisplayID = id
		n.Remote = token != ""
	}
	if e := a.saveNightlyLocked(n); e != nil {
		return fail("保存每晚锁定失败")
	}
	a.manualSerial++
	if p.Action == "nightlyDisable" && a.hold != nil && a.hold.Nightly {
		h := *a.hold
		h.Nightly = false
		h.Deadline = now.Add(time.Second)
		h.Created = now
		h.Until = "duration"
		_ = a.commitHoldModeLocked(false, &h)
	}
	return a.holdViewLocked(a.hold, a.hold != nil, now), 200, nil
}

// Single hardware owner (adjust held) calls this before normal auto ramp.
func (a *App) nightlyTickLocked(now time.Time) {
	p := a.nightly
	if !p.Enabled || p.Target == nil || p.DisplayID == "" || !a.alive || a.cal.Active || a.recovery || a.presence.Active || a.presence.Recovery != nil {
		return
	}
	_, end, key, ok := a.nightlyWindow(now)
	if !ok || key <= p.Last {
		return
	}
	// Manual mode and explicit lock always win. Consume unique local date before any hardware I/O.
	if !a.auto || a.hold != nil {
		a.suppressNightlyLocked(now)
		return
	}
	if !a.brightnessCapableLocked() || a.display.ID != p.DisplayID || p.Remote && !a.manualPermission {
		return
	}
	p.Last = key
	if a.saveNightlyLocked(p) != nil {
		return
	}
	q, step, set, id, seq := a.queryFn, a.stepFn, a.singleSetFn, p.DisplayID, a.manualSerial
	a.mu.Unlock()
	o, e := q()
	a.mu.Lock()
	if e != nil || o.ID != id || o.Total != 1 || o.Count != 1 || o.Actual == nil || seq != a.manualSerial || !a.auto || a.hold != nil || a.recovery || a.cal.Active || !a.alive || p.Remote && !a.manualPermission {
		return
	}
	if a.commitHoldModeLocked(false, nil) != nil {
		return
	}
	seq = a.manualSerial
	a.mu.Unlock()
	if *o.Actual != *p.Target {
		if step != nil {
			o, e = step(id, *p.Target)
		} else {
			e = set(id, *p.Target)
			if e == nil {
				o, e = q()
			}
		}
	}
	a.mu.Lock()
	if e != nil || o.ID != id || o.Total != 1 || o.Count != 1 || o.Actual == nil || seq != a.manualSerial || !a.alive || p.Remote && !a.manualPermission {
		return
	}
	a.display = o
	a.lastQuery = a.clock()
	a.applied = *o.Actual
	a.lastApply = a.lastQuery
	h := &BrightnessHold{Target: *o.Actual, DisplayID: id, Source: "current", Until: "sunrise", DeadlineSource: p.Mode, Created: now, Deadline: end, ReturnAuto: true, Remote: p.Remote, Nightly: true}
	_ = a.commitHoldModeLocked(false, h)
}
