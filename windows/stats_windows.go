//go:build windows && amd64

package main

import (
	"encoding/json"
	"os"
	"path/filepath"
	"time"
	"unsafe"
)

func initStats() {
	if app.stats == nil {
		app.stats = newStats()
	}
	if qaReadOnly {
		return
	}
	app.stats.save = func(d StatsDisk) error { return writeLocalJSON("stats-v39.json", d) }
	file := filepath.Join(lightDir, "stats-v39.json")
	if st, e := os.Stat(file); e == nil && st.Mode().IsRegular() && st.Size() <= 2*1024*1024 {
		if b, e := os.ReadFile(file); e == nil {
			var d StatsDisk
			if json.Unmarshal(b, &d) == nil {
				app.stats.load(d, time.Now())
				app.stats.retain(time.Now())
			}
		}
	}
}

// QueryUnbiasedInterruptTime excludes sleep/hibernation. Compare it with the
// interrupt-inclusive monotonic tick clock, and fail closed if unavailable.
func statsAwakeClocks() (awake, full uint64, ok bool) {
	proc := k32.NewProc("QueryUnbiasedInterruptTime")
	if proc.Find() != nil {
		return 0, 0, false
	}
	r, _, _ := proc.Call(uintptr(unsafe.Pointer(&awake)))
	if r == 0 {
		return 0, 0, false
	}
	ticks, _, _ := k32.NewProc("GetTickCount64").Call()
	return awake, uint64(ticks) * 10000, true
}
func startStatsRuntime() func() {
	if qaReadOnly {
		return func() {}
	}
	done := make(chan struct{})
	ended := make(chan struct{})
	go func() {
		defer close(ended)
		t := time.NewTicker(time.Second)
		defer t.Stop()
		var prevAwake, prevFull uint64
		var prevOK bool
		for {
			select {
			case <-done:
				return
			case <-t.C:
				now := time.Now()
				if !app.stats.status(true).Enabled {
					prevOK = false
					if now.Second() == 0 {
						app.stats.retain(now)
					}
					continue
				}
				awake, full, clockOK := statsAwakeClocks()
				continuous := clockOK && prevOK && awake >= prevAwake && full >= prevFull &&
					statsContinuousAwake(awake-prevAwake, full-prevFull)
				prevAwake, prevFull, prevOK = awake, full, clockOK
				safe := sessionCanOperate()
				idle, ok := pcIdle()
				active := safe && ok && idle < statsActiveIdle
				app.mu.Lock()
				alive := app.alive
				var lux *float64
				at := app.lastSeen
				if alive && app.haveLux && !app.cal.Active && !app.recovery && !app.fusionLimited && now.Sub(at) >= 0 && now.Sub(at) <= 12*time.Second {
					v := app.lastLux
					lux = &v
				}
				app.mu.Unlock()
				app.stats.tickObserved(now, safe, active, alive, lux, at, ok && clockOK, idle >= statsActiveIdle, continuous)
			}
		}
	}()
	return func() { close(done); <-ended; app.stats.flush(time.Now()) }
}
