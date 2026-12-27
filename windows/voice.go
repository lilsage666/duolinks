package main

import (
	"context"
	"encoding/binary"
	"errors"
	"io"
	"mime"
	"net/http"
	"os"
	"strings"
	"sync/atomic"
	"time"
	"unicode"
)

func (a *App) voice(w http.ResponseWriter, r *http.Request, tok string) {
	// Follow-mode accepts only a single-use ticket captured before recording;
	// legacy explicit binding remains compatible, never fallback to a new target.
	a.mu.Lock()
	target, bind := a.target, a.binding
	follow := a.followForeground
	armed := a.alive && a.remote && a.token == tok && a.voiceActorOK91Locked(r)
	var ticket *VoiceTicket
	var focus uintptr
	if !armed {
		a.mu.Unlock()
		fail(w, 403, "remote disabled")
		return
	}
	if a.cal.Active || a.recovery || (!follow && (a.sessionFn == nil || !a.sessionFn())) {
		a.mu.Unlock()
		fail(w, 409, "target temporarily unavailable")
		return
	}
	if follow {
		t := a.voiceTicket
		if t == nil || t.Device91 != actorID91(r) || t.ID != r.Header.Get("X-Voice-Target") || t.Token != tok || t.consumed || time.Now().After(t.Expiry) || t.Binding != bind {
			a.mu.Unlock()
			fail(w, 409, "voice ticket missing, expired or consumed")
			return
		}
		t.consumed = true
		ticket = t
		target = t.Target.HWND
		focus = t.Target.Focus
	} else {
		if r.Header.Get("X-Voice-Target") != "" {
			a.mu.Unlock()
			fail(w, 409, "voice ticket does not match current mode")
			return
		}
		if target == 0 || a.focusFn == nil {
			a.mu.Unlock()
			fail(w, 403, "remote disabled")
			return
		}
		focus = a.focusFn(target)
		if focus == 0 {
			a.mu.Unlock()
			fail(w, 409, "target not foreground")
			return
		}
	}
	a.mu.Unlock()
	if ticket != nil {
		defer func() {
			close(ticket.done)
			a.mu.Lock()
			if a.voiceTicket == ticket {
				a.voiceTicket = nil
			}
			a.mu.Unlock()
		}()
	}
	if a.voiceFn == nil || a.voiceReady == nil || !a.voiceReady() {
		fail(w, 503, "local speech model unavailable")
		return
	}
	select {
	case a.audioBusy <- struct{}{}:
		defer func() { <-a.audioBusy }()
	default:
		fail(w, 429, "voice busy")
		return
	}
	ct, _, _ := mime.ParseMediaType(r.Header.Get("Content-Type"))
	if ct != "audio/wav" {
		fail(w, 415, "audio/wav required")
		return
	}
	if r.ContentLength > maxAudio {
		fail(w, 413, "30 MiB maximum")
		return
	}
	// Focus is monitored for the entire upload and local recognition operation.
	var changed atomic.Bool
	ctx, cancel := context.WithTimeout(r.Context(), 165*time.Second)
	defer cancel()
	done := make(chan struct{})
	defer close(done)
	if !follow {
		go func() {
			t := time.NewTicker(40 * time.Millisecond)
			defer t.Stop()
			for {
				select {
				case <-done:
					return
				case <-t.C:
					a.mu.Lock()
					ok := a.alive && a.remote && !a.followForeground && a.token == tok && a.binding == bind && a.target == target && !a.cal.Active && !a.recovery && a.sessionFn != nil && a.sessionFn()
					a.mu.Unlock()
					if !ok || a.focusFn(target) != focus {
						changed.Store(true)
					}
				}
			}
		}()
	}
	f, e := os.CreateTemp("", "desklink-voice-*.wav")
	if e != nil {
		fail(w, 500, "cannot prepare voice")
		return
	}
	path := f.Name()
	defer os.Remove(path)
	defer f.Close()
	n, e := io.Copy(f, http.MaxBytesReader(w, r.Body, maxAudio))
	if e != nil {
		var x *http.MaxBytesError
		if errors.As(e, &x) {
			fail(w, 413, "30 MiB maximum")
		} else {
			fail(w, 400, "voice incomplete")
		}
		return
	}
	if n < 44 || f.Close() != nil || !validPCM(path, n) {
		fail(w, 400, "expected 16kHz mono PCM16 WAV")
		return
	}
	a.mu.Lock()
	a.lastAudio = "正在本地识别…"
	a.mu.Unlock()
	defer func() { a.mu.Lock(); a.lastAudio = "本地语音 · 就绪"; a.mu.Unlock() }()
	raw, e := a.voiceFn(ctx, path)
	if e != nil {
		fail(w, 503, "local speech recognition failed or timed out")
		return
	}
	// Never submit input, and normalize line-breaks/control chars to spaces.
	raw = strings.TrimSpace(strings.Map(func(r rune) rune {
		if unicode.IsControl(r) {
			return ' '
		}
		return r
	}, raw))
	rr := []rune(raw)
	if len(rr) > 8000 {
		raw = string(rr[:8000])
	}
	if raw == "" {
		reply(w, 200, map[string]any{"ok": true, "text": "", "inserted": false, "reason": "没有识别到语音"})
		return
	}
	a.mu.Lock()
	defer a.mu.Unlock()
	if !a.voiceActorOK91Locked(r) {
		fail(w, 403, "voice permission changed")
		return
	}
	reason := ""
	if follow {
		if ticket.changed.Load() || !a.ticketStillArmedLocked(ticket) || r.Context().Err() != nil || a.foregroundFn == nil || a.followInsertFn == nil {
			reason = "目标应用或输入焦点已改变；转写文本可手动复制"
		} else {
			f, ok := a.foregroundFn()
			if !ok || !sameForeground(f, ticket.Target) {
				reason = "目标应用或输入焦点已改变；转写文本可手动复制"
			} else if e := a.followInsertFn(ticket.Target, raw); e != nil {
				reason = e.Error()
			}
		}
	} else if changed.Load() || !a.alive || !a.remote || a.followForeground || a.token != tok || a.binding != bind || a.target != target || a.cal.Active || a.recovery || a.sessionFn == nil || !a.sessionFn() || a.focusFn(target) != focus || r.Context().Err() != nil {
		reason = "目标窗口或输入焦点已改变；转写文本可手动复制"
	} else if a.insertFn == nil {
		reason = "文本注入不可用"
	} else if err := a.insertFn(target, focus, raw); err != nil {
		reason = err.Error()
	}
	reply(w, 200, map[string]any{"ok": true, "text": raw, "inserted": reason == "", "reason": reason})
}
func validPCM(path string, n int64) bool {
	f, e := os.Open(path)
	if e != nil {
		return false
	}
	defer f.Close()
	b := make([]byte, 12)
	if _, e = io.ReadFull(f, b); e != nil || string(b[:4]) != "RIFF" || string(b[8:]) != "WAVE" || int64(binary.LittleEndian.Uint32(b[4:8]))+8 != n {
		return false
	}
	var fmtOK, dataOK bool
	for pos := int64(12); pos+8 <= n; {
		h := make([]byte, 8)
		if _, e = io.ReadFull(f, h); e != nil {
			return false
		}
		size := int64(binary.LittleEndian.Uint32(h[4:]))
		pos += 8
		pad := size % 2
		if pos+size+pad > n {
			return false
		}
		switch string(h[:4]) {
		case "fmt ":
			if size < 16 || size > 4096 {
				return false
			}
			buf := make([]byte, size)
			if _, e = io.ReadFull(f, buf); e != nil {
				return false
			}
			fmtOK = binary.LittleEndian.Uint16(buf) == 1 && binary.LittleEndian.Uint16(buf[2:]) == 1 && binary.LittleEndian.Uint32(buf[4:]) == 16000 && binary.LittleEndian.Uint16(buf[14:]) == 16 && binary.LittleEndian.Uint16(buf[12:]) == 2 && binary.LittleEndian.Uint32(buf[8:]) == 32000
			_, e = f.Seek(pad, io.SeekCurrent)
		case "data":
			dataOK = size > 0 && size%2 == 0
			_, e = f.Seek(size+pad, io.SeekCurrent)
		default:
			_, e = f.Seek(size+pad, io.SeekCurrent)
		}
		if e != nil {
			return false
		}
		pos += size + pad
	}
	return fmtOK && dataOK
}
