//go:build windows && amd64

package main

import (
	"encoding/json"
	"errors"
	"fmt"
	"os"
	"path/filepath"
	"time"
)

type lightPrefs struct {
	Dark, Bright float64
	Room         string
}
type recoveryPoint struct {
	ID    string
	Level int
}

var lightDir string

func writeLocalJSON(name string, v any) error {
	if lightDir == "" {
		return errors.New("配置路径不可用")
	}
	b, e := json.Marshal(v)
	if e != nil {
		return e
	}
	if e = os.MkdirAll(lightDir, 0700); e != nil {
		return e
	}
	f, e := os.CreateTemp(lightDir, "v5-*.tmp")
	if e != nil {
		return e
	}
	defer os.Remove(f.Name())
	if _, e = f.Write(b); e != nil {
		f.Close()
		return e
	}
	if e = f.Close(); e != nil {
		return e
	}
	return os.Rename(f.Name(), filepath.Join(lightDir, name))
}
func loadLocalJSON(name string, v any) bool {
	b, e := os.ReadFile(filepath.Join(lightDir, name))
	return e == nil && json.Unmarshal(b, v) == nil
}
func initLightPrefs() {
	d, e := os.UserConfigDir()
	if e == nil {
		lightDir = filepath.Join(d, "DeskLink")
	}
	app.queryFn = hardwareRead
	app.singleSetFn = hardwareSingleSet
	app.stepFn = hardwareRampStep
	app.exactStepFn = func(id string, n int) (DisplayState, error) { return hardwareRampStep092(id, n, true) }
	var cfg lightPrefs
	if loadLocalJSON("light-v5.json", &cfg) && cfg.Dark >= 0 && cfg.Bright > cfg.Dark && cfg.Bright <= 1e6 && bounded(cfg.Room, 96) {
		app.darkLux = cfg.Dark
		app.brightLux = cfg.Bright
		app.selectedRoom = cfg.Room
	}
	var pf CalProfile
	if loadLocalJSON("calibration-v5.json", &pf) {
		if valid, e := calibratedProfile(pf.DisplayID, pf.Points); e == nil {
			app.profile = valid
		}
	}
	var recover recoveryPoint
	if loadLocalJSON("cal-recovery-v5.json", &recover) && recover.ID != "" && recover.Level >= 0 && recover.Level <= 100 {
		app.recovery = true
		app.recoveryID = recover.ID
		app.recoveryLevel = recover.Level
		app.cal.Message = fmt.Sprintf("上次校准中断，原亮度 %d%%；可手动恢复", recover.Level)
	}
	app.saveProfile = func(p CalProfile) error { return writeLocalJSON("calibration-v5.json", p) }
	app.saveRecovery = func(id string, n int) error {
		e := writeLocalJSON("cal-recovery-v5.json", recoveryPoint{id, n})
		if e == nil {
			app.mu.Lock()
			app.recovery = true
			app.recoveryID = id
			app.recoveryLevel = n
			app.mu.Unlock()
		}
		return e
	}
	app.clearRecovery = func() {
		_ = os.Remove(filepath.Join(lightDir, "cal-recovery-v5.json"))
		app.mu.Lock()
		app.recovery = false
		app.recoveryID = ""
		app.mu.Unlock()
	}
	// Read-only probe on launch; never calls a brightness setter.
	go func() {
		app.adjust.Lock()
		defer app.adjust.Unlock()
		d, e := hardwareRead()
		if e != nil {
			d.Mode = "无可读取背光"
		}
		app.mu.Lock()
		app.display = d
		app.lastQuery = time.Now()
		app.mu.Unlock()
	}()
}
func saveLightPrefs() error {
	app.mu.Lock()
	p := lightPrefs{app.darkLux, app.brightLux, app.selectedRoom}
	app.mu.Unlock()
	return writeLocalJSON("light-v5.json", p)
}
func resetCalibration() error {
	app.mu.Lock()
	if app.cal.Active {
		app.mu.Unlock()
		return errors.New("正在校准")
	}
	app.mu.Unlock()
	if e := os.Remove(filepath.Join(lightDir, "calibration-v5.json")); e != nil && !os.IsNotExist(e) {
		return e
	}
	app.mu.Lock()
	app.profile = CalProfile{}
	app.mu.Unlock()
	return nil
}
func restoreInterrupted() error {
	app.adjust.Lock()
	defer app.adjust.Unlock()
	app.mu.Lock()
	r, id, n := app.recovery, app.recoveryID, app.recoveryLevel
	active := app.cal.Active
	app.mu.Unlock()
	if !r || active {
		return errors.New("没有可恢复的中断校准")
	}
	if e := hardwareSingleSet(id, n); e != nil {
		return e
	}
	app.clearRecovery()
	app.mu.Lock()
	app.cal.Message = "原亮度已恢复"
	app.haveLux = false
	app.lastApply = time.Now()
	app.mu.Unlock()
	return nil
}

func initBrightnessPrefs() {
	var automatic bool
	if loadLocalJSON("brightness-mode-v9.json", &automatic) {
		app.auto = automatic
		app.manualHold = !automatic
	} else if _, e := os.Stat(filepath.Join(lightDir, "brightness-mode-v9.json")); e == nil {
		app.auto = false
		app.manualHold = true
	}
	app.saveMode = func(on bool) error { return writeLocalJSON("brightness-mode-v9.json", on) }
	var ns NightlyStored
	if loadLocalJSON("nightly-v45.json", &ns) && ns.Plan.Target != nil && *ns.Plan.Target >= 0 && *ns.Plan.Target <= 100 && ns.DisplayID != "" {
		app.nightly = ns.Plan
		app.nightly.DisplayID = ns.DisplayID
		app.nightly.Last = ns.Last
		app.nightly.Remote = ns.Remote
	}
	app.saveNightly = func(p NightlyStored) error { return writeLocalJSON("nightly-v45.json", p) }
	var mode BrightnessModeV35
	if loadLocalJSON("brightness-mode-v35.json", &mode) {
		app.auto = mode.Auto && mode.Hold == nil
		app.manualHold = !app.auto
		if validStoredHold(mode.Hold) {
			app.hold = mode.Hold
			app.auto = false
			app.manualHold = true
		}
	} else if _, e := os.Stat(filepath.Join(lightDir, "brightness-mode-v35.json")); e == nil {
		app.auto = false
		app.manualHold = true
	}
	app.saveHoldMode = func(mode BrightnessModeV35) error { return writeLocalJSON("brightness-mode-v35.json", mode) }
	var b BrightnessOffsets
	if loadLocalJSON("brightness-v8.json", &b) || loadLocalJSON("brightness-v7.json", &b) {
		if _, _, ok := b.bounds(app.min, app.max); ok {
			app.offsets = b
		}
	}
	app.saveOffsets = func(b BrightnessOffsets) error { return writeLocalJSON("brightness-v8.json", b) }
}
