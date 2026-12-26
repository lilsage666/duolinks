//go:build windows && amd64

package main

import (
	"encoding/json"
	"os"
	"path/filepath"
	"time"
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
		for {
			select {
			case <-done:
				return
			case now := <-t.C:
				if !app.stats.status(true).Enabled {
					if now.Second() == 0 {
						app.stats.retain(now)
					}
					continue
				}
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
				app.stats.tick(now, safe, active, alive, lux, at)
			}
		}
	}()
	return func() { close(done); <-ended; app.stats.flush(time.Now()) }
}
