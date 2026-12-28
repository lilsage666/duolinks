package main

import (
	"sync/atomic"
	"time"
)

// Non-control metadata is observed in dedicated bounded workers. A filesystem
// or foreground OS query stuck inside a driver never holds app.mu/authority
// and never blocks status or sensor heartbeats. Actual voice and workbench
// commands continue to run the original fresh validation before execution.
type statusVoice091 struct {
	at    time.Time
	ready bool
	issue string
}
type statusForeground091 struct {
	at   time.Time
	name string
}
type statusMetadata091 struct {
	voice      atomic.Pointer[statusVoice091]
	foreground atomic.Pointer[statusForeground091]
}

func (a *App) startStatusMetadata091() func() {
	// Initialized by production before the service starts. It is never replaced
	// during operation, so readers can use atomic immutable observations.
	m := new(statusMetadata091)
	a.statusMetadata = m
	voiceFn, nameFn := a.voiceReady, a.foregroundNameFn
	stop := make(chan struct{})
	run := func(interval time.Duration, fn func()) {
		go func() {
			tick := time.NewTicker(interval)
			defer tick.Stop()
			for {
				select {
				case <-stop:
					return
				default:
				}
				fn()
				select {
				case <-stop:
					return
				case <-tick.C:
				}
			}
		}()
	}
	run(2*time.Second, func() {
		started := time.Now()
		ready, issue := false, ""
		if a.voiceInspect916 != nil {
			ready, issue = a.voiceInspect916()
		} else {
			ready = voiceFn != nil && voiceFn()
		}
		m.voice.Store(&statusVoice091{at: started, ready: ready, issue: issue})
	})
	run(time.Second, func() {
		a.mu.Lock()
		enabled := a.alive && a.followForeground && a.remote
		epoch, binding := a.epoch, a.binding
		a.mu.Unlock()
		started := time.Now()
		name := ""
		if enabled && nameFn != nil {
			name = cleanAppName(nameFn())
		}
		// A late observation must not masquerade as newly verified, and
		// a permission/session change while sampling invalidates it.
		a.mu.Lock()
		still := enabled && a.alive && a.followForeground && a.remote && a.epoch == epoch && a.binding == binding
		a.mu.Unlock()
		if !still || time.Since(started) > 2500*time.Millisecond {
			name = ""
		}
		m.foreground.Store(&statusForeground091{at: started, name: name})
	})
	return func() { close(stop) } // OS observation is read-only and cannot block service shutdown.
}
func (a *App) statusVoiceReady() bool {
	if m := a.statusMetadata; m != nil {
		v := m.voice.Load()
		return v != nil && time.Since(v.at) >= 0 && time.Since(v.at) <= 6*time.Second && v.ready
	}
	// Portable isolated fixtures without an OS metadata loop.
	return a.voiceReady != nil && a.voiceReady()
}
func (a *App) statusForegroundName() string {
	if m := a.statusMetadata; m != nil {
		v := m.foreground.Load()
		if v != nil && time.Since(v.at) >= 0 && time.Since(v.at) <= 2500*time.Millisecond {
			return v.name
		}
		return ""
	}
	if a.foregroundNameFn != nil {
		return cleanAppName(a.foregroundNameFn())
	}
	return ""
}

func (a *App) statusVoiceIssue916() string {
	if m := a.statusMetadata; m != nil {
		v := m.voice.Load()
		if v != nil && time.Since(v.at) >= 0 && time.Since(v.at) <= 6*time.Second {
			return v.issue
		}
	}
	return "正在检测本地语音"
}
