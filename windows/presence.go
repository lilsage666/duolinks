package main

import (
	"errors"
	"net/http"
	"time"
)

const presenceFresh = 10 * time.Second
const presenceDelay = 60 * time.Second

type PresenceConfig struct {
	Enabled    bool   `json:"enabled"`
	DimPercent int    `json:"dimPercent"`
	Opacity    int    `json:"opacity"`
	Background string `json:"background"`
}
type PresenceStatus struct {
	Enabled       bool   `json:"enabled"`
	OverlayActive bool   `json:"overlayActive"`
	DimPercent    int    `json:"dimPercent"`
	PCIdleSeconds int    `json:"pcIdleSeconds"`
	Opacity       int    `json:"opacity"`
	Background    string `json:"background"`
	Message       string `json:"message,omitempty"`
}
type PresenceRecovery struct {
	ID          string
	Original    int
	LastDim     int
	Auto        bool
	PreviousDim int
}
type Presence struct {
	Config                    PresenceConfig
	Candidate                 bool
	Since, Seen, BlockedUntil time.Time
	Active, DimBlocked        bool
	Idle                      time.Duration
	Recovery                  *PresenceRecovery
	LastDimCheck              time.Time
	Message                   string
}
type presenceInput struct {
	Enabled       *bool   `json:"enabled"`
	AppForeground *bool   `json:"appForeground"`
	Interactive   *bool   `json:"interactive"`
	Motion        *string `json:"motion"`
	AwayCandidate *bool   `json:"awayCandidate"`
}

func validPresenceConfig(c PresenceConfig) bool {
	return c.DimPercent >= 0 && c.DimPercent <= 20 && c.Opacity >= 40 && c.Opacity <= 90 && (c.Background == "moonline" || c.Background == "prism" || c.Background == "dusk" || c.Background == "custom")
}
func opacityByte(n int) byte { return byte((int(clamp(float64(n), 40, 90))*255 + 50) / 100) }
func (a *App) presenceStatusLocked() PresenceStatus {
	p := a.presence
	return PresenceStatus{p.Config.Enabled, p.Active, p.Config.DimPercent, int(p.Idle.Seconds()), p.Config.Opacity, p.Config.Background, p.Message}
}
func (a *App) presenceHTTP(w http.ResponseWriter, r *http.Request, tok string, generation uint64) {
	var p presenceInput
	if !smallJSON(w, r, &p) {
		return
	}
	if p.Enabled == nil || p.AppForeground == nil || p.Interactive == nil || p.Motion == nil || p.AwayCandidate == nil {
		fail(w, 400, "missing presence fields")
		return
	}
	if *p.Motion != "held" && *p.Motion != "placed" && *p.Motion != "unknown" {
		fail(w, 400, "invalid motion")
		return
	}
	// Motion remains an optional-in-meaning legacy field; it is validated but
	// does not participate in the user's background-screen-only away condition.
	valid := *p.Enabled && !*p.AppForeground && *p.Interactive
	if *p.AwayCandidate && !valid {
		fail(w, 400, "inconsistent awayCandidate")
		return
	}
	a.mu.Lock()
	if !a.alive || a.token != tok || a.epoch != generation {
		a.mu.Unlock()
		fail(w, 403, "connection changed")
		return
	}
	if actor, ok := actorOf91(r); ok && !actor.Primary {
		a.mu.Unlock()
		reply(w, 200, map[string]any{"ok": true})
		return
	}
	now := a.clock()
	a.peer.mark(now)
	v := a.presence
	next := valid && *p.AwayCandidate
	if !next {
		v.Since = time.Time{}
	} else if !v.Candidate || now.Sub(v.Seen) >= presenceFresh || v.Since.IsZero() {
		v.Since = now
	}
	v.Candidate = next
	v.Seen = now
	a.presence = v
	a.mu.Unlock()
	a.presencePulse()
	reply(w, 200, map[string]any{"ok": true})
}
func (a *App) presenceCanShowLocked(now time.Time, idle time.Duration, safe bool) bool {
	p := a.presence
	return p.Config.Enabled && a.alive && !a.cal.Active && !a.recovery && safe && p.Candidate && !p.Since.IsZero() && now.Sub(p.Seen) < presenceFresh && now.Sub(p.Since) >= presenceDelay && idle >= presenceDelay && !now.Before(p.BlockedUntil)
}
func (a *App) presencePulse() {
	// Fast independent overlay transitions; no physical I/O or brightness lock.
	a.presenceOp.Lock()
	defer a.presenceOp.Unlock()
	var idle time.Duration
	safe := false
	if a.idleFn != nil && a.sessionFn != nil {
		var ok bool
		idle, ok = a.idleFn()
		safe = ok && a.sessionFn()
	}
	a.mu.Lock()
	now := a.clock()
	a.presence.Idle = idle
	if a.presence.Candidate && now.Sub(a.presence.Seen) >= presenceFresh {
		a.presence.Candidate = false
		a.presence.Since = time.Time{}
	}
	want := a.presenceCanShowLocked(now, idle, safe)
	active := a.presence.Active
	c := a.presence.Config
	a.mu.Unlock()
	if active && !want {
		if a.overlayFn != nil {
			a.overlayFn(false, c)
		}
		a.mu.Lock()
		a.presence.Active = false
		a.presence.Message = ""
		a.mu.Unlock()
	} else if !active && want {
		ok := a.overlayFn != nil && a.overlayFn(true, c)
		a.mu.Lock()
		if ok && a.presenceCanShowLocked(a.clock(), idle, safe) {
			a.presence.Active = true
			a.presence.DimBlocked = false
			a.presence.LastDimCheck = time.Time{}
			a.presence.Message = "离席氛围屏"
		}
		still := a.presence.Active
		if !ok {
			a.presence.BlockedUntil = a.clock().Add(5 * time.Second)
			a.presence.Message = "离席背景窗口不可用"
		}
		a.mu.Unlock()
		if ok && !still && a.overlayFn != nil {
			a.overlayFn(false, c)
		}
	}
}
func (a *App) configurePresence(c PresenceConfig) error {
	if !validPresenceConfig(c) {
		return errors.New("离席氛围屏配置无效")
	}
	a.dismissPresence(true)
	a.mu.Lock()
	defer a.mu.Unlock()
	if a.savePresenceConfig != nil {
		if e := a.savePresenceConfig(c); e != nil {
			return e
		}
	}
	a.presence.Config = c
	a.presence.Since = time.Time{}
	a.presence.Candidate = false
	return nil
}

// Dismiss overlay immediately. Explicit user activity/remote commands restart
// the full PC-idle interval even if a command itself generated no input.
func (a *App) dismissPresence(restore bool) {
	a.presenceOp.Lock()
	a.mu.Lock()
	active := a.presence.Active
	c := a.presence.Config
	a.presence.Active = false
	a.presence.BlockedUntil = a.clock().Add(presenceDelay)
	a.presence.Since = time.Time{}
	a.presence.Candidate = false
	pending := a.presence.Recovery != nil
	if active || pending {
		a.presence.LastDimCheck = time.Time{}
	}
	a.mu.Unlock()
	if active && a.overlayFn != nil {
		a.overlayFn(false, c)
	}
	a.presenceOp.Unlock()
	if restore && (active || pending) {
		a.adjust.Lock()
		a.presenceHardwareTick()
		a.adjust.Unlock()
	}
}

// Requires adjust lock. Only physical monitor with identical known ID can be
// dimmed. Restore solely if current observed value is still our own last dim;
// never overwrite a user's independent change. Persistent record precedes write.
func (a *App) presenceHardwareTick() bool {
	a.mu.Lock()
	activeBefore := a.presence.Active
	a.mu.Unlock()
	if activeBefore {
		a.presencePulse()
	}
	a.mu.Lock()
	p := a.presence
	now := a.clock()
	q, step, single, save := a.queryFn, a.stepFn, a.singleSetFn, a.savePresenceRecovery
	if a.exactStepFn != nil {
		step = a.exactStepFn
	}
	due := now.Sub(p.LastDimCheck) >= rampInterval
	if p.Active && p.DimBlocked {
		a.mu.Unlock()
		return true
	}
	if p.Active && p.Config.DimPercent == 0 && p.Recovery == nil {
		a.mu.Unlock()
		return true
	}
	if a.cal.Active {
		a.mu.Unlock()
		return false
	}
	if !p.Active && p.Recovery == nil {
		a.mu.Unlock()
		return false
	}
	if q == nil || single == nil {
		a.mu.Unlock()
		return p.Active
	}
	if !due && p.Active {
		a.mu.Unlock()
		return true
	}
	if !p.Active && p.Recovery != nil && now.Sub(p.LastDimCheck) < 2*time.Second {
		a.mu.Unlock()
		return true
	}
	if p.Recovery != nil && p.Active && p.Recovery.LastDim <= int(clamp(float64(p.Recovery.Original-p.Config.DimPercent), 20, 100)) && now.Sub(p.LastDimCheck) < time.Second {
		a.mu.Unlock()
		return true
	}
	a.presence.LastDimCheck = now
	a.mu.Unlock()
	d, e := q()
	if e != nil || d.Total != 1 || d.Count != 1 || d.Actual == nil || d.ID == "" {
		a.mu.Lock()
		a.presence.Message = "背光调节不可用；仅显示背景"
		if a.presence.Active {
			a.presence.DimBlocked = true
		}
		a.mu.Unlock()
		return p.Active
	}
	a.mu.Lock()
	active := a.presence.Active
	rec := a.presence.Recovery
	if rec != nil && d.ID != rec.ID {
		a.presence.Message = "原显示器未确认，保留恢复记录"
		a.mu.Unlock()
		return active
	}
	if rec != nil && *d.Actual != rec.LastDim && rec.PreviousDim >= 20 && rec.PreviousDim < rec.Original && *d.Actual == rec.PreviousDim {
		recovered := *rec
		recovered.LastDim = rec.PreviousDim
		recovered.PreviousDim = 0
		rec = &recovered
		a.presence.Recovery = rec
		if save != nil {
			_ = save(rec)
		}
	}
	if rec != nil && *d.Actual != rec.LastDim {
		// External/user adjustment takes precedence, even after overlay exits.
		if save != nil {
			_ = save(nil)
		}
		a.presence.Recovery = nil
		a.presence.DimBlocked = true
		a.presence.Message = "已保留手动亮度"
		a.display = d
		a.mu.Unlock()
		return active
	}
	if !active {
		if rec == nil {
			a.mu.Unlock()
			return false
		}
		if rec.Original == rec.LastDim {
			if save != nil {
				_ = save(nil)
			}
			a.presence.Recovery = nil
			a.mu.Unlock()
			return false
		}
		id, n := rec.ID, rec.Original
		if !exactLevel092(n, d.Levels) {
			a.presence.Message = "原亮度档位不可达，未改变亮度"
			a.mu.Unlock()
			return true
		}
		a.mu.Unlock()
		var obs DisplayState
		if step != nil {
			obs, e = step(id, n)
		} else {
			e = single(id, n)
			if e == nil {
				obs, e = q()
			}
		}
		a.mu.Lock()
		defer a.mu.Unlock()
		if e == nil && obs.ID == id && obs.Actual != nil && *obs.Actual == n {
			if save != nil {
				_ = save(nil)
			}
			a.presence.Recovery = nil
			a.display = obs
			a.lastQuery = a.clock()
			a.clearRampLocked()
			a.lastApply = a.clock()
			a.presence.Message = ""
		} else {
			a.presence.Message = "原亮度恢复待确认"
		}
		return true
	}
	if rec == nil {
		if save == nil {
			a.presence.DimBlocked = true
			a.presence.Message = "亮度恢复点不可用；仅显示背景"
			a.mu.Unlock()
			return true
		}
		if *d.Actual < 20 {
			a.presence.DimBlocked = true
			a.presence.Message = "当前亮度已达降低范围"
			a.mu.Unlock()
			return true
		}
		rec = &PresenceRecovery{ID: d.ID, Original: *d.Actual, LastDim: *d.Actual, Auto: a.auto}
	}
	goal := int(clamp(float64(rec.Original-a.presence.Config.DimPercent), 20, 100))
	levels, reachable := boundedLevels092(d.Levels, 20, rec.Original)
	if !reachable {
		a.presence.DimBlocked = true
		a.presence.Message = "当前显示器无可达降低档位"
		a.mu.Unlock()
		return true
	}
	goal = supportedTarget(goal, 20, rec.Original, levels)
	if *d.Actual <= goal {
		if a.presence.Recovery == nil {
			a.presence.DimBlocked = true
		}
		a.mu.Unlock()
		return true
	}
	n, ok := nextRampStep(*d.Actual, goal, rampInterval/2, levels)
	if !ok {
		n = goal
	} // a coarse supported driver can skip to the unique attainable level
	if n >= *d.Actual || n < 20 {
		a.mu.Unlock()
		return true
	}
	// Save intended device/value before dispatch. If crash before first write
	// actual does not match record, so restart leaves it untouched.
	planned := &PresenceRecovery{ID: rec.ID, Original: rec.Original, LastDim: n, Auto: rec.Auto, PreviousDim: rec.LastDim}
	if e = save(planned); e != nil {
		a.presence.DimBlocked = true
		a.presence.Message = "亮度恢复点保存失败；仅显示背景"
		a.mu.Unlock()
		return true
	}
	a.presence.Recovery = planned
	id := planned.ID
	a.mu.Unlock()
	var obs DisplayState
	if step != nil {
		obs, e = step(id, n)
	} else {
		e = single(id, n)
		if e == nil {
			obs, e = q()
		}
	}
	if e != nil {
		if observed, qe := q(); qe == nil {
			obs = observed
		}
	}
	a.mu.Lock()
	defer a.mu.Unlock()
	if e != nil || obs.ID != id || obs.Actual == nil {
		// Keep the intended persistent record until an observed value proves
		// which step was actually applied. A timed-out setter may have succeeded.
		if obs.ID == id && obs.Actual != nil && *obs.Actual == rec.LastDim {
			if rec.Original == rec.LastDim {
				a.presence.Recovery = nil
				_ = save(nil)
			} else {
				a.presence.Recovery = rec
				_ = save(rec)
			}
		}
		a.presence.Message = "背光调节失败"
		a.presence.DimBlocked = true
		return true
	}
	a.display = obs
	a.lastQuery = a.clock()
	a.lastApply = a.clock()
	if *obs.Actual != n {
		if *obs.Actual == *d.Actual {
			if rec.Original == rec.LastDim {
				_ = save(nil)
				a.presence.Recovery = nil
			} else {
				_ = save(rec)
				a.presence.Recovery = rec
			}
		}
		a.presence.DimBlocked = true
		a.presence.Message = "背光读回未确认"
	}
	return true
}

func (a *App) dropPresenceRecoveryLocked() error {
	if a.presence.Recovery == nil {
		return nil
	}
	if a.savePresenceRecovery != nil {
		if e := a.savePresenceRecovery(nil); e != nil {
			return e
		}
	}
	a.presence.Recovery = nil
	a.presence.DimBlocked = true
	return nil
}
