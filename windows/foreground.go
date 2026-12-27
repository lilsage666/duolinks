package main

import (
	"errors"
	"net/http"
	"strings"
	"sync/atomic"
	"time"
	"unicode"
)

// Only opaque internal identity; neither handles, focus identifiers nor paths
// are serialized to the phone. AppName is the executable basename only.
type ForegroundTarget struct {
	HWND, Focus uintptr
	PID         uint32
	Birth       uint64
	Runtime     string
	Generation  uint64
	AppName     string
}

func (f ForegroundTarget) valid() bool {
	return f.HWND != 0 && f.Focus != 0 && f.PID != 0 && f.Runtime != ""
}
func sameForeground(a, b ForegroundTarget) bool {
	return a.valid() && b.valid() && a.HWND == b.HWND && a.Focus == b.Focus && a.PID == b.PID && a.Birth == b.Birth && a.Runtime == b.Runtime && a.Generation == b.Generation
}
func cleanAppName(s string) string {
	s = strings.TrimSpace(strings.Map(func(r rune) rune {
		if unicode.IsControl(r) || r == '/' || r == '\\' || r == ':' {
			return -1
		}
		return r
	}, s))
	if len([]rune(s)) > 64 {
		s = string([]rune(s)[:64])
	}
	return s
}

type VoiceTicket struct {
	ID, Token, Device91 string
	Binding             uint64
	Target              ForegroundTarget
	Expiry              time.Time
	consumed            bool
	changed             atomic.Bool
	done                chan struct{}
}

func (a *App) cancelVoiceTicketLocked() {
	if a.voiceTicket != nil {
		a.voiceTicket.changed.Store(true)
		a.voiceTicket = nil
	}
}
func (a *App) followDispatchLocked(v Action) error {
	if !a.alive || !a.remote || !a.followForeground || a.cal.Active || a.recovery || a.foregroundFn == nil || a.followActionFn == nil {
		return errors.New("前台遥控未启用")
	}
	probe := a.foregroundFn
	if isArrowAction(v) && a.navForegroundFn != nil {
		probe = a.navForegroundFn
	}
	f, ok := probe()
	if !ok || !f.valid() {
		return errors.New("切换至目标应用并确认输入焦点不在密码控件")
	}
	current, ok := probe()
	if !ok || !sameForeground(f, current) {
		return errors.New("前台或焦点已改变")
	}
	return a.followActionFn(f, v)
}
func (a *App) voiceTargetHTTP(w http.ResponseWriter, r *http.Request, tok string) {
	var p struct{}
	if !smallJSON(w, r, &p) {
		return
	}
	a.mu.Lock()
	if !a.alive || !a.remote || a.token != tok || !a.followForeground {
		a.mu.Unlock()
		fail(w, 403, "foreground remote disabled")
		return
	}
	if a.nativeVoicePending || time.Since(a.nativeVoiceAt) < 3*time.Second {
		a.mu.Unlock()
		fail(w, 409, "应用语音刚启动，请先结束")
		return
	}
	if a.cal.Active || a.recovery || a.foregroundFn == nil {
		a.mu.Unlock()
		fail(w, 409, "foreground unavailable")
		return
	}
	// One microphone/foreground insertion transaction at a time. A second
	// authenticated phone must not silently replace another phone's ticket.
	// Same-device retry can replace an unused ticket (e.g. recording canceled).
	if a.voiceTargetBusy91Locked(actorID91(r), time.Now()) {
		a.mu.Unlock()
		fail(w, 409, "语音输入正在使用，请稍后重试")
		return
	}
	bind := a.binding
	f, ok := a.foregroundFn()
	if !ok || !f.valid() {
		a.mu.Unlock()
		fail(w, 409, "target not foreground or protected")
		return
	}
	if a.voiceReady == nil || !a.voiceReady() {
		a.mu.Unlock()
		fail(w, 503, "local speech model unavailable")
		return
	}
	id, e := newToken()
	if e != nil {
		a.mu.Unlock()
		fail(w, 500, "cannot create ticket")
		return
	}
	a.cancelVoiceTicketLocked()
	t := &VoiceTicket{Device91: actorID91(r), ID: id, Token: tok, Binding: bind, Target: f, Expiry: time.Now().Add(120 * time.Second), done: make(chan struct{})}
	a.voiceTicket = t
	a.mu.Unlock()
	// Watch from recording start, not just upload start; any change is sticky.
	go a.watchVoiceTicket(t)
	reply(w, 200, map[string]any{"ok": true, "ticket": id, "target": cleanAppName(f.AppName)})
}
func (a *App) voiceTargetBusy91Locked(device string, now time.Time) bool {
	if len(a.audioBusy) > 0 {
		return true
	}
	t := a.voiceTicket
	if t == nil {
		return false
	}
	// consumed is set before the upload acquires audioBusy; guard that gap.
	return t.consumed || (t.Device91 != device && !t.changed.Load() && now.Before(t.Expiry))
}
func (a *App) ticketStillArmedLocked(t *VoiceTicket) bool {
	return a.alive && a.remote && a.followForeground && a.token == t.Token && a.binding == t.Binding && a.voiceTicket == t && !a.cal.Active && !a.recovery
}
func (a *App) watchVoiceTicket(t *VoiceTicket) {
	timer := time.NewTicker(85 * time.Millisecond)
	defer timer.Stop()
	for {
		select {
		case <-t.done:
			return
		case <-timer.C:
			a.mu.Lock()
			ok := a.ticketStillArmedLocked(t)
			consumed := t.consumed
			expired := time.Now().After(t.Expiry)
			fn := a.foregroundFn
			a.mu.Unlock()
			if !ok || (!consumed && expired) {
				t.changed.Store(true)
				return
			}
			if fn == nil {
				t.changed.Store(true)
				return
			}
			f, ok := fn()
			if !ok || !sameForeground(f, t.Target) {
				t.changed.Store(true)
				return
			}
		}
	}
}

func isArrowAction(v Action) bool { return v.Kind == "key" && (v.Value == "up" || v.Value == "down") }
