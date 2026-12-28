//go:build windows && amd64

package main

import (
	"crypto/subtle"
	_ "embed"
	"encoding/base64"
	"encoding/json"
	"errors"
	"fmt"
	"github.com/jchv/go-webview2/pkg/edge"
	"os"
	"path/filepath"
	"strconv"
	"strings"
	"time"
	"unsafe"
)

//go:embed interface.html
var uiHTML string

//go:embed locale_ui.js
var localeUIJS string

//go:embed optical-v29.js
var opticalJS string

//go:embed duolinks-lamp.js
var lampJS string
var chrome *edge.Chromium
var uiSession, scriptNonce, lastState string
var uiReady, tokenRevealed bool
var startupDeadline0921 time.Time
var startupFailure0921 string
var qaRotated bool
var workbenchResult uint64
var lastPeerNotice uint64
var systemTileOrder = defaultSystemTiles()
var glassEnabled = true
var soundEnabled = true
var soundStyle = "thock"
var soundLevel = 100
var lampEmotionEnabled = true
var lampIdleEnabled = true

//go:embed ui-sfx/key_thock.wav
var sfxThock []byte

//go:embed ui-sfx/key_clack.wav
var sfxClack []byte

//go:embed ui-sfx/key_tactile.wav
var sfxTactile []byte

//go:embed ui-sfx/key_clicky.wav
var sfxClicky []byte

//go:embed ui-sfx/key_large.wav
var foley_key_large []byte

//go:embed ui-sfx/key_round.wav
var foley_key_round []byte

//go:embed ui-sfx/key_square.wav
var foley_key_square []byte

//go:embed ui-sfx/key_tall.wav
var foley_key_tall []byte

//go:embed ui-sfx/key_wide.wav
var foley_key_wide []byte

//go:embed ui-sfx/b_key_round.wav
var foley_b_key_round []byte

//go:embed ui-sfx/b_key_square.wav
var foley_b_key_square []byte

//go:embed ui-sfx/b_key_tall.wav
var foley_b_key_tall []byte

//go:embed ui-sfx/b_key_wide.wav
var foley_b_key_wide []byte

//go:embed ui-sfx/b_key_large.wav
var foley_b_key_large []byte

//go:embed ui-sfx/lamp_curious.wav
var foley_lamp_curious []byte

//go:embed ui-sfx/lamp_land.wav
var foley_lamp_land []byte

//go:embed ui-sfx/lamp_nod.wav
var foley_lamp_nod []byte

//go:embed ui-sfx/lamp_release.wav
var foley_lamp_release []byte

//go:embed ui-sfx/lamp_shy.wav
var foley_lamp_shy []byte

//go:embed ui-sfx/lamp_spring.wav
var foley_lamp_spring []byte

//go:embed ui-sfx/rotary_tick.wav
var foley_rotary_tick []byte

//go:embed ui-sfx/switch_off.wav
var foley_switch_off []byte

//go:embed ui-sfx/switch_on.wav
var foley_switch_on []byte

//go:embed ui-sfx/dial_detent.wav
var sfxDial []byte

func saveLampPersonality(emotion, idle bool) error {
	if e := writeLocalJSON("lamp-personality-v22.json", lampPersonalityPrefs{&emotion, &idle}); e != nil {
		return e
	}
	lampEmotionEnabled, lampIdleEnabled = emotion, idle
	return nil
}

type soundPrefs struct {
	Enabled bool
	Style   string
}

func validSoundStyle(s string) bool {
	return s == "thock" || s == "clack" || s == "tactile" || s == "clicky" || s == "off"
}
func saveSoundPrefs(enabled bool, style string) error {
	if !validSoundStyle(style) {
		return fmt.Errorf("无效音色")
	}
	if style == "off" {
		enabled = false
	}
	if e := writeLocalJSON("sound-v13.json", soundPrefs{enabled, style}); e != nil {
		return e
	}
	soundEnabled, soundStyle = enabled, style
	return nil
}

var entranceMotionOverride bool // explicit local exception for startup only
var entranceEnabled = true
var entrancePrefPath string
var glassPrefPath string
var selectorMaterial0912 = "glass"
var skin0914 = "original"

const uiOrigin = "https://duolinks.invalid/ui"

var holdPreview *HoldView
var holdResult string
var holdResultSerial uint64
var catalogUIOpen bool
var catalogUIQuery CatalogQuery
var catalogUITip, lastCatalogState string

type bridgeMsg struct {
	Grants     *GrantBits      `json:"grants"`
	GrantKey   string          `json:"grantKey"`
	AppVoice   *AppVoiceConfig `json:"appVoice"`
	StatsDate  string          `json:"statsDate"`
	Catalog    *CatalogQuery   `json:"catalog"`
	Revision   string          `json:"revision"`
	Hold       *HoldRequest    `json:"hold"`
	City       string          `json:"city"`
	Enabled    *bool           `json:"enabled"`
	SoundStyle string          `json:"soundStyle"`
	SoundLevel *int            `json:"soundLevel"`
	Warmth     *WarmthInput    `json:"warmth"`
	Opacity    *int            `json:"opacity"`
	DimPercent *int            `json:"dimPercent"`
	Background string          `json:"background"`
	ID         string          `json:"id"`
	IDs        []string        `json:"ids"`
	Trigger    string          `json:"trigger"`
	Direction  int             `json:"direction"`
	Percent    *int            `json:"percent"`
	Trim       *int            `json:"trim"`
	MinOffset  *int            `json:"minOffset"`
	MaxOffset  *int            `json:"maxOffset"`
	Sensor     string          `json:"sensor"`
	Dark       float64         `json:"dark"`
	Bright     float64         `json:"bright"`
	Token      string          `json:"token"`
	Action     string          `json:"action"`
	Index      int             `json:"index"`
	Min        int             `json:"min"`
	Max        int             `json:"max"`
}
type calView struct {
	Active     bool   `json:"active"`
	Phase      string `json:"phase"`
	Level      int    `json:"level"`
	Index      int    `json:"index"`
	Total      int    `json:"total"`
	Samples    int    `json:"samples"`
	Ready      bool   `json:"ready"`
	Message    string `json:"message"`
	HasProfile bool   `json:"hasProfile"`
	CanStart   bool   `json:"canStart"`
	Recovery   bool   `json:"recovery"`
}
type panelState struct {
	Diagnostics92         diagnosticState092 `json:"diagnostics92"`
	DevicesV91            map[string]any     `json:"devicesV91,omitempty"`
	Language              string             `json:"uiLanguage"`
	SelectorMaterial      string             `json:"selectorMaterial"`
	Skin0914              string             `json:"skin0914"`
	SystemLanguage        string             `json:"systemLanguage"`
	AppVoice              AppVoiceConfig     `json:"appVoice"`
	Stats                 StatsStatus        `json:"stats"`
	StatsDay              *StatsDay          `json:"statsDay,omitempty"`
	StatsToday            string             `json:"statsToday"`
	StatsEarliest         string             `json:"statsEarliest"`
	StatsError            string             `json:"statsError,omitempty"`
	AppCatalogEnabled     bool               `json:"appCatalogEnabled"`
	HoldPreview           *HoldView          `json:"holdPreview"`
	HoldResult            string             `json:"holdResult"`
	HoldResultSerial      uint64             `json:"holdResultSerial"`
	BackgroundForceMotion bool               `json:"backgroundForceMotion"`
	BackgroundMode        string             `json:"backgroundMode"`
	WallpaperAvailable    bool               `json:"wallpaperAvailable"`
	Solar                 SolarStatus        `json:"solar"`
	SolarSearch           SolarSearchStatus  `json:"solarSearch"`
	Startup               StartupStatus      `json:"startup"`
	ConnectionSerial      uint64             `json:"connectionSerial"`
	SoundStyle            string             `json:"soundStyle"`
	SoundLevel            int                `json:"soundLevel"`
	Warmth                WarmthStatus       `json:"warmth"`
	VoiceRecording        bool               `json:"voiceRecording"`
	Presence              PresenceStatus     `json:"presence"`
	CustomThumb           string             `json:"customThumb"`
	Sound                 bool               `json:"sound"`
	SysEnabled            bool               `json:"sysEnabled"`
	LaunchEnabled         bool               `json:"launchEnabled"`
	Workbench             []Action           `json:"workbench"`
	SystemTiles           []string           `json:"systemTiles"`
	WorkbenchResult       uint64             `json:"workbenchResult"`
	EntranceOverride      bool               `json:"entranceOverride"`
	Entrance              bool               `json:"entrance"`
	PowerSaver            bool               `json:"powerSaver"`
	WindowVisible         bool               `json:"windowVisible"`
	ActiveWindow          bool               `json:"activeWindow"`
	LampEmotion           bool               `json:"lampEmotion"`
	LampIdle              bool               `json:"lampIdle"`
	Light                 LightStatus        `json:"light"`
	Dark                  float64            `json:"dark"`
	Bright                float64            `json:"bright"`
	Room                  string             `json:"room"`
	Cal                   calView            `json:"cal"`
	Glass                 bool               `json:"glass"`
	Online                bool               `json:"online"`
	Remote                bool               `json:"remote"`
	Auto                  bool               `json:"auto"`
	Actions               bool               `json:"actions"`
	VoiceIssue916         string             `json:"voiceIssue916"`
	VoiceReady            bool               `json:"voiceReady"`
	VoiceState            string             `json:"voiceState"`
	Address               string             `json:"address"`
	Device                string             `json:"device"`
	Target                string             `json:"target"`
	Binding               string             `json:"binding"`
	Lux                   string             `json:"lux"`
	Brightness            string             `json:"brightness"`
	Launch                string             `json:"launch"`
	Tip                   string             `json:"tip"`
	Token                 string             `json:"token"`
	Nets                  []string           `json:"nets"`
	NetIndex              int                `json:"netIndex"`
	Min, Max              int
}

var statsUIOpen bool
var statsUIDate string

func webState() {
	if chrome == nil || !uiReady {
		return
	}
	v, _, _ := u32.NewProc("IsWindowVisible").Call(hwnd)
	min, _, _ := u32.NewProc("IsIconic").Call(hwnd)
	fg, _, _ := getFG.Call()
	// Read only the documented system energy-saver flag. No power setting writes.
	var power [12]byte
	powerOK, _, _ := k32.NewProc("GetSystemPowerStatus").Call(uintptr(unsafe.Pointer(&power[0])))
	voiceReady := app.statusVoiceReady()
	targetPreview := app.statusForegroundName()
	binding := textOf(controls[22])
	app.mu.Lock()
	s := panelState{Language: uiPreference, SelectorMaterial: selectorMaterial0912, Skin0914: skin0914, SystemLanguage: readSystemUILocale(), PowerSaver: powerOK != 0 && power[3] == 1, ActiveWindow: fg == hwnd, LampEmotion: lampEmotionEnabled, LampIdle: lampIdleEnabled, WindowVisible: v != 0 && min == 0, Glass: glassEnabled, Entrance: entranceEnabled, EntranceOverride: entranceMotionOverride, Online: app.alive, Remote: app.remote, Auto: app.auto, Actions: app.actionEnabled, VoiceReady: voiceReady, VoiceIssue916: app.statusVoiceIssue916(), VoiceState: app.lastAudio, Address: listenAddr, Device: "未连接", Target: capName, Binding: binding, Lux: "—", Brightness: app.brightness, Min: app.min, Max: app.max, Tip: tip, Launch: "未配置"}
	if app.followForeground {
		s.Target = "等待前台目标应用"
		if app.remote && targetPreview != "" {
			s.Target = targetPreview
		}
	}
	s.DevicesV91 = app.topology91Locked()
	s.Diagnostics92 = snapshotDiagnostics092(app.canDiscardLegacyCalRecovery092Locked())
	s.Light = app.lightStatusLocked(time.Now())
	s.HoldPreview = holdPreview
	s.HoldResult = holdResult
	s.HoldResultSerial = holdResultSerial
	s.Presence = app.presenceStatusLocked()
	s.CustomThumb = customThumbBase64
	s.Sound = soundEnabled
	s.SoundStyle = soundStyle
	s.SoundLevel = soundLevel
	s.Warmth = app.warmth.status(app.alive && app.manualPermission)
	s.BackgroundMode = backgroundMode
	s.BackgroundForceMotion = backgroundForceMotion
	s.WallpaperAvailable = wallpaperLocalBase64 != ""
	s.Solar = app.solar.status(app.clock(), s.Warmth.WarmthProfile)
	s.SolarSearch = app.solar.searchStatus()
	s.VoiceRecording = len(app.audioBusy) > 0 || (app.voiceTicket != nil && (app.voiceTicket.consumed || time.Now().Before(app.voiceTicket.Expiry)))
	s.SysEnabled = app.sysEnabled
	s.LaunchEnabled = app.launchEnabled
	s.AppCatalogEnabled = app.catalog.Enabled && app.launchEnabled && app.alive
	s.Workbench = app.workbenchListLocked()
	s.AppVoice = app.appVoiceConfig
	s.Stats = app.stats.status(app.alive)
	now := time.Now()
	s.StatsToday = localDate(now)
	s.StatsEarliest = localDate(now.AddDate(0, 0, -statsRetention+1))
	if statsUIOpen {
		if d, ok := app.stats.snapshot(statsUIDate, now); ok {
			s.StatsDay = &d
		}
		app.stats.mu.Lock()
		s.StatsError = app.stats.err
		app.stats.mu.Unlock()
	}
	s.SystemTiles = append([]string{}, systemTileOrder...)
	s.WorkbenchResult = workbenchResult
	s.Dark = app.darkLux
	s.Bright = app.brightLux
	s.Room = app.selectedRoom
	c := app.cal
	s.Cal = calView{Active: c.Active, Phase: c.Phase, Index: c.Index, Total: len(c.Levels), Samples: len(c.Samples), Message: c.Message, HasProfile: len(app.profile.Points) > 0, CanStart: app.hold == nil && app.alive && app.haveLux && time.Since(app.lastSeen) < 12*time.Second && app.display.Count == 1 && app.display.Total == 1 && app.display.Actual != nil && !app.recovery, Recovery: app.recovery && !c.Active}
	if c.Active && c.Index < len(c.Levels) {
		s.Cal.Level = c.Levels[c.Index]
		_, e := stableLux(c.Samples)
		s.Cal.Ready = e == nil
	}
	if tokenRevealed {
		s.Token = app.token
	}
	if app.haveLux && time.Since(app.lastSeen) < 12*time.Second {
		s.Lux = fmt.Sprintf("%.0f", app.lastLux)
	}
	if app.alive && app.peer.fresh(app.clock()) {
		s.Device = "手机在线"
		s.ConnectionSerial = app.peer.serial
	}

	for _, a := range app.actions {
		if a.Kind == "launch" {
			s.Launch = strings.TrimPrefix(a.Label, "打开 ")
			break
		}
	}
	app.mu.Unlock()
	if catalogUIOpen {
		p, code := app.catalogPage("", true, catalogUIQuery)
		catalogUIQuery.Refresh = false
		if code != 200 {
			p.Message = "当前无法读取应用目录"
		}
		if catalogUITip != "" {
			p.Message = catalogUITip
		}
		if data, e := json.Marshal(p); e == nil && string(data) != lastCatalogState {
			lastCatalogState = string(data)
			chrome.Eval("if(window.renderAppCatalog)window.renderAppCatalog(" + string(data) + ")")
		}
	}
	s.Startup = readStartupStatus(false)
	if s.ConnectionSerial > lastPeerNotice {
		lastPeerNotice = s.ConnectionSerial
		if !s.ActiveWindow || !s.WindowVisible {
			trayPeerNotice()
		}
	}
	if !s.Auto {
		s.Brightness = "已暂停"
	} else if s.Brightness == "" {
		s.Brightness = "等待手机"
	}
	for _, i := range ips {
		s.Nets = append(s.Nets, i.String())
	}
	idx, _, _ := send.Call(controls[2], 0x147, 0, 0)
	s.NetIndex = int(idx)
	b, e := json.Marshal(s)
	if e != nil {
		return
	}
	// Only ship the sanitized local bitmap once per revision to the trusted
	// offline frontend, never in network status or every sensor poll.
	if sentWallRevision != wallRevision {
		sentWallRevision = wallRevision
		data, _ := json.Marshal("data:image/jpeg;base64," + wallpaperLocalBase64)
		chrome.Eval("if(window.DuoOptical29)window.DuoOptical29.setWallpaper(" + string(data) + ")")
	}
	if lastState == string(b) {
		return
	}
	lastState = string(b)
	chrome.Eval("if(window.renderDeskLink)window.renderDeskLink(" + string(b) + ")")
	// Internal read-only QA build: fixed synthetic keyboard gesture scoped to its own 3D canvas.
	// This branch is compiled out of the distribution executable.
	if qaReadOnly && !qaRotated && s.Light.Lux != nil && *s.Light.Lux == 801 && len(s.Light.Readings) == 1 && s.Light.Readings[0].ID == "qa-lamp" {
		qaRotated = true
		chrome.Eval("(()=>{let c=document.querySelector('#lamp-model canvas');if(c){for(let i=0;i<5;i++)c.dispatchEvent(new KeyboardEvent('keydown',{key:'ArrowRight',bubbles:true}));}})()")
	}

}
func bridge(message string) {
	// No arbitrary URL, path, shell, text insertion, or script evaluation from HTML.
	// A per-process secret is only injected into our embedded document. All network resources are intercepted.
	if len(message) > 1024 {
		return
	}
	var m bridgeMsg
	d := json.NewDecoder(strings.NewReader(message))
	d.DisallowUnknownFields()
	if d.Decode(&m) != nil || subtle.ConstantTimeCompare([]byte(m.Token), []byte(uiSession)) != 1 {
		return
	}
	app.mu.Lock()
	inCal := app.cal.Active
	app.mu.Unlock()
	if inCal && m.Action != "calNext" && m.Action != "calCancel" && m.Action != "ready" {
		return
	}
	switch m.Action {
	case "toggleSys", "toggleLaunch", "toggleAppCatalog", "toggleManualPermission", "statsRemote", "statsToggle":
		app.preempt91()
		app.gate91.Lock()
		defer app.gate91.Unlock()
	}
	switch m.Action {
	case "manualBrightness", "resumeBrightness", "brightnessProfile", "toggleAuto", "calStart", "bind":
		app.dismissPresence(true)
	}
	switch m.Action {
	case "diagnostics92":
		startNativeDiagnostics092()
	case "diagnosticsReport92":
		makeDiagnosticsReport092()
	case "diagnosticsCopy92":
		copyDiagnosticReport092()
	case "diagnosticsSave92":
		saveDiagnosticReport092()
	case "diagnosticsClearLegacyRecovery92":
		// This token-bound local bridge action is sent only after the
		// dedicated, explicit recovery-confirm dialog. Never a LAN endpoint.
		err := discardLegacyCalibrationRecovery092()
		diagnosticUI092.Lock()
		diagnosticUI092.Revision++
		if err != nil {
			diagnosticUI092.Error = "旧恢复点未清除，保护状态保留"
		} else {
			diagnosticUI092.Error = ""
			recordDiagEvent092("legacy_recovery_discarded", time.Now())
		}
		diagnosticUI092.Unlock()
	case "deviceSelect91", "deviceForget91", "deviceGrant91", "devicePair91":
		if qaReadOnly {
			return
		}
		var err error
		switch m.Action {
		case "deviceSelect91":
			err = app.select91(m.ID)
		case "deviceForget91":
			err = app.forget91(m.ID)
		case "deviceGrant91":
			if m.GrantKey != "" && m.Enabled != nil && m.Grants == nil {
				err = app.patchGrant91(m.ID, m.GrantKey, *m.Enabled)
			} else if m.GrantKey == "" && m.Grants != nil && m.Enabled == nil {
				err = app.grant91(m.ID, *m.Grants)
			} else {
				err = errors.New("无效授权操作")
			}
		case "devicePair91":
			err = app.beginPair91(m.ID)
		}
		if err != nil {
			tip = err.Error()
		}
		app.mu.Lock()
		if app.multi91 != nil {
			app.multi91.errorText = ""
			if err != nil {
				app.multi91.errorText = err.Error()
			}
		}
		app.mu.Unlock()
	case "setSkin0914":
		if !validSkin0914(m.ID) {
			return
		}
		if err := writeLocalJSON("skin-0914.json", m.ID); err != nil {
			tip = "皮肤保存失败"
		} else {
			skin0914 = m.ID
		}
	case "setSelectorMaterial0912":
		if !validSelectorMaterial0912(m.ID) {
			return
		}
		if err := writeLocalJSON("selector-material-0912.json", m.ID); err != nil {
			tip = "选择器材质保存失败"
		} else {
			selectorMaterial0912 = m.ID
		}
	case "setUILanguage":
		if !validUILanguage(m.ID) {
			return
		}
		if err := writeLocalJSON("ui-language-v1.json", m.ID); err != nil {
			tip = "语言设置保存失败"
		} else {
			uiPreference = m.ID
			updateWindowLanguage()
		}
	case "statsView":
		if m.StatsDate == "" || statsDateValid(m.StatsDate, time.Now()) {
			statsUIOpen = true
			statsUIDate = m.StatsDate
		}
	case "statsClose":
		statsUIOpen = false
	case "statsToggle":
		if m.Enabled != nil && !qaReadOnly {
			if e := toggleStats91(*m.Enabled, time.Now()); e != nil {
				tip = e.Error()
			}
		}
	case "statsRemote":
		if m.Enabled != nil && !qaReadOnly {
			app.mu.Lock()
			if e := app.updateGrantLocked("stats", *m.Enabled); e != nil {
				tip = e.Error()
			}
			app.mu.Unlock()
		}
	case "statsClear":
		if !qaReadOnly {
			ok, _, _ := u32.NewProc("MessageBoxW").Call(hwnd, ptr(u(nativeText("永久清除本机统计记录？"))), ptr(u(nativeText("清除统计"))), 0x34)
			if ok == 6 {
				if e := app.stats.clear(time.Now()); e != nil {
					tip = e.Error()
				}
			}
		}
	case "togglePresence":
		app.mu.Lock()
		c := app.presence.Config
		app.mu.Unlock()
		c.Enabled = !c.Enabled
		if e := app.configurePresence(c); e != nil {
			tip = e.Error()
		}
	case "presenceSettings":
		if m.Opacity != nil && m.DimPercent != nil {
			app.mu.Lock()
			c := app.presence.Config
			app.mu.Unlock()
			c.Opacity = *m.Opacity
			c.DimPercent = *m.DimPercent
			if e := app.configurePresence(c); e != nil {
				tip = e.Error()
			}
		}
	case "presenceBackground":
		app.mu.Lock()
		c := app.presence.Config
		app.mu.Unlock()
		c.Background = m.Background
		if c.Background != "custom" || customThumbBase64 != "" {
			if e := app.configurePresence(c); e != nil {
				tip = e.Error()
			}
		}
	case "chooseAmbient":
		if e := chooseAmbientImage(); e != nil {
			tip = e.Error()
		}
	case "toggleSound":
		next := !soundEnabled
		style := soundStyle
		if next && style == "off" {
			style = "thock"
		}
		if e := saveSoundPrefs(next, style); e != nil {
			tip = "音效设置保存失败"
		}
	case "toggleLampEmotion":
		if e := saveLampPersonality(!lampEmotionEnabled, lampIdleEnabled); e != nil {
			tip = "情绪反馈设置保存失败"
		}
	case "toggleLampIdle":
		if e := saveLampPersonality(lampEmotionEnabled, !lampIdleEnabled); e != nil {
			tip = "闲置休眠设置保存失败"
		}
	case "solarSearch":
		if e := app.solar.searchCity(m.City, app.clock()); e != nil {
			tip = e.Error()
		}
	case "solarChoose":
		app.adjust.Lock()
		if _, e := app.solarPermission("", true); e != nil {
			tip = e.Error()
		} else if e := app.solar.choose(m.Index, m.ID, app.clock()); e != nil {
			tip = e.Error()
		} else {
			tip = "已确认地区，正在同步日出日落"
		}
		app.adjust.Unlock()
	case "solarToggle":
		if m.Enabled == nil {
			break
		}
		if _, e := app.changeSolar(SolarInput{Enabled: m.Enabled}, "", true); e != nil {
			tip = e.Error()
		} else {
			tip = "地区日出日落设置已保存"
		}
	case "solarRefresh":
		if _, e := app.refreshSolar("", true); e != nil {
			tip = e.Error()
		} else {
			tip = "正在同步日出日落"
		}
	case "warmthProfile":
		if m.Warmth == nil {
			tip = "无效暖光设置"
			break
		}
		p, ok := m.Warmth.profile()
		if !ok {
			tip = "无效暖光设置"
			break
		}
		if _, e := app.changeWarmth(p, "", true); e != nil {
			tip = e.Error()
		} else {
			tip = "暖光设置已保存"
		}
	case "setSoundLevel":
		if !validSoundLevel(m.SoundLevel) {
			tip = "无效音效强度"
			break
		}
		if e := writeLocalJSON("sound-level-v19.json", *m.SoundLevel); e != nil {
			tip = "音效强度保存失败"
			break
		}
		soundLevel = *m.SoundLevel
	case "setSoundStyle":
		if validSoundStyle(m.SoundStyle) {
			if e := saveSoundPrefs(m.SoundStyle != "off", m.SoundStyle); e != nil {
				tip = "音效设置保存失败"
			}
		}
	case "saveAppVoice":
		if m.AppVoice != nil && validAppVoiceConfig(*m.AppVoice) && !qaReadOnly {
			app.mu.Lock()
			c := *m.AppVoice
			valid := c.ActionID == ""
			for _, v := range app.actions {
				if v.Kind == "launch" && v.ID == c.ActionID {
					valid = true
				}
			}
			if !valid {
				tip = "请先登记对应应用启动入口"
			} else if e := writeLocalJSON("native-voice-v41.json", c); e != nil {
				tip = "应用语音设置保存失败"
			} else {
				app.appVoiceConfig = c
				tip = "应用语音设置已保存"
			}
			app.mu.Unlock()
		}
	case "toggleSys":
		app.mu.Lock()
		if e := app.updateGrantLocked("system", !app.selectedGrants91Locked().System); e != nil {
			tip = e.Error()
		}
		app.mu.Unlock()
	case "toggleLaunch":
		app.mu.Lock()
		if e := app.updateGrantLocked("launch", !app.selectedGrants91Locked().Launch); e != nil {
			tip = e.Error()
		}
		app.mu.Unlock()
	case "toggleAppCatalog":
		app.mu.Lock()
		if e := app.updateGrantLocked("catalog", !app.selectedGrants91Locked().Catalog); e != nil {
			tip = e.Error()
		}
		app.mu.Unlock()
	case "appCatalogList":
		if m.Catalog != nil && validCatalogQuery(*m.Catalog) {
			catalogUIOpen = true
			catalogUIQuery = *m.Catalog
			catalogUITip = ""
			lastCatalogState = ""
		}
	case "appCatalogClose":
		catalogUIOpen = false
		catalogUITip = ""
		lastCatalogState = ""
	case "appCatalogAdd":
		if catalogUIOpen {
			_, _, e := app.catalogAdd("", true, m.ID, m.Revision)
			if e != nil {
				catalogUITip = e.Error()
			} else {
				catalogUITip = "已添加应用"
				tip = "已添加应用"
			}
		}
	case "workbenchRun":
		if containsAppVoice(m.IDs) {
			app.mu.Lock()
			epoch := app.epoch
			app.mu.Unlock()
			if _, e := app.runAppVoice("", epoch, m.IDs, m.Trigger, true); e != nil {
				tip = e.Error()
			} else {
				workbenchResult++
			}
			break
		}

		if hasScreenshot(m.IDs) {
			_, name, e := app.runScreenshot("", m.IDs, m.Trigger, true)
			if e != nil {
				tip = e.Error()
			} else {
				tip = "已保存：" + name
				workbenchResult++
			}
			break
		}
		app.dismissPresence(true)
		if _, e := app.runWorkbench("", m.IDs, true); e != nil {
			tip = e.Error()
		} else {
			workbenchResult++
			tip = "操作已执行"
		}
	case "saveSystemTiles":
		if !validSystemTiles(m.IDs) {
			tip = "快捷操作布局无效"
			break
		}
		if e := writeLocalJSON("workbench-system-v17.json", m.IDs); e != nil {
			tip = "无法保存工作台布局"
			break
		}
		systemTileOrder = append([]string{}, m.IDs...)
		tip = "布局已保存"
	case "openScreenshots":
		if e := openScreenshotFolder(); e != nil {
			tip = e.Error()
		}
	case "removeLaunch":
		if e := editLaunch(m.ID, 0, true); e != nil {
			tip = e.Error()
		} else {
			tip = "应用已移除"
		}
	case "moveLaunch":
		if e := editLaunch(m.ID, m.Direction, false); e != nil {
			tip = e.Error()
		}
	case "brightnessHold":
		if m.Hold != nil {
			v, _, e := app.applyHold("", *m.Hold)
			holdResultSerial++
			holdPreview = nil
			if e != nil {
				holdResult = e.Error()
				tip = holdResult
			} else if m.Hold.Action == "preview" {
				holdPreview = &v
				holdResult = ""
			} else if m.Hold.Action == "update" {
				holdResult = "结束时间已更新"
			} else if m.Hold.Action == "nightlyDisable" {
				holdResult = "每晚锁定已关闭"
			} else if strings.HasPrefix(m.Hold.Action, "nightly") {
				holdResult = "每晚锁定已保存"
			} else if m.Hold.Action == "start" {
				holdResult = "已启用亮度锁定"
				tip = holdResult
			} else {
				holdResult = "亮度锁定已解除"
				tip = holdResult
			}
		}
	case "manualBrightness":
		if m.Percent != nil {
			app.mu.Lock()
			wasHold := app.hold != nil
			app.mu.Unlock()
			_, e := app.applyManual("", *m.Percent)
			if e != nil {
				tip = e.Error()
			} else {
				if wasHold {
					tip = "已应用手动亮度；锁定已解除"
				} else {
					tip = "已应用手动亮度"
				}
			}
		}
	case "resumeBrightness":
		_, e := app.resumeManual("")
		if e != nil {
			tip = e.Error()
		} else {
			tip = "自动亮度已恢复"
		}
	case "brightnessProfile":
		if m.Trim != nil && m.MinOffset != nil && m.MaxOffset != nil {
			_, e := app.updateOffsets("", BrightnessOffsets{*m.Trim, *m.MinOffset, *m.MaxOffset})
			if e != nil {
				tip = e.Error()
			} else {
				tip = "亮度偏移已保存"
			}
		}
	case "toggleManualPermission":
		app.adjust.Lock()
		app.mu.Lock()
		if e := app.updateGrantLocked("brightness", !app.selectedGrants91Locked().Brightness); e != nil {
			tip = e.Error()
		}
		app.mu.Unlock()
		app.adjust.Unlock()
	case "toggleEntranceOverride":
		if entranceEnabled {
			next := !entranceMotionOverride
			if e := writeLocalJSON("entrance-motion-override.json", next); e == nil {
				entranceMotionOverride = next
			} else {
				tip = "开场动画设置无法保存"
			}
		}
	case "toggleEntrance":
		next := !entranceEnabled
		if e := writeLocalJSON("entrance-v7.json", next); e != nil {
			tip = "开场动画设置无法保存"
		} else {
			entranceEnabled = next
		}
	case "setRoom":
		if bounded(m.Sensor, 96) {
			app.mu.Lock()
			valid := m.Sensor == ""
			for _, r := range app.readings {
				if r.ID == m.Sensor {
					valid = true
				}
			}
			if valid {
				app.selectedRoom = m.Sensor
			}
			app.mu.Unlock()
			if valid {
				_ = saveLightPrefs()
			}
		}
	case "saveAnchors":
		if m.Dark >= 0 && m.Bright > m.Dark && m.Bright <= 1e6 {
			app.mu.Lock()
			app.darkLux = m.Dark
			app.brightLux = m.Bright
			app.applied = -1
			app.mu.Unlock()
			if e := saveLightPrefs(); e != nil {
				tip = "照度锚点保存失败"
			} else {
				tip = "照度锚点已保存"
			}
		} else {
			tip = "低照度与高照度锚点无效"
		}
	case "calStart":
		if !bounded(m.Sensor, 96) {
			return
		}
		r, _, _ := u32.NewProc("MessageBoxW").Call(hwnd, ptr(u(nativeText("校准将分档调节显示器背光（20–100%），并显示黑白测试画面。固定手机光感面向屏幕，保持环境照度稳定，关闭 HDR 及内容自适应调光。完成或取消后恢复原亮度。是否开始校准？"))), ptr(u(nativeText("相对亮度校准"))), 0x24)
		if r == 6 {
			app.mu.Lock()
			app.grantSuspendRemote = true
			app.mu.Unlock()
			clearRemote()
			if e := app.calStart(m.Sensor); e != nil {
				tip = e.Error()
				app.mu.Lock()
				app.cal.Message = e.Error()
				app.mu.Unlock()
			}
		}
	case "calNext":
		if e := app.calNext(); e != nil {
			tip = e.Error()
		}
	case "calCancel":
		_ = app.calCancel("校准已取消 · 恢复原亮度")
	case "calReset":
		if e := resetCalibration(); e != nil {
			tip = e.Error()
		} else {
			tip = "校准曲线已重置"
		}
	case "restoreCal":
		r, _, _ := u32.NewProc("MessageBoxW").Call(hwnd, ptr(u(nativeText("恢复中断校准前记录的原亮度，现在执行？"))), ptr(u(nativeText("恢复显示器亮度"))), 0x24)
		if r == 6 {
			if e := restoreInterrupted(); e != nil {
				tip = e.Error()
			}
		}

	case "ready":
		uiReady = true
		startupDeadline0921 = time.Time{}
	case "toggleStartup":
		before := readStartupStatus(true)
		if e := setLocalStartup(!before.Enabled); e != nil {
			tip = "启动设置失败：" + e.Error()
		} else {
			tip = "开机自启动设置已保存"
		}
	case "toggleStartupLAN":
		if e := setStartupLAN(!startupLocal.LAN); e != nil {
			tip = "局域网启动设置失败：" + e.Error()
		} else {
			tip = "局域网启动设置已保存"
		}
	case "startStop":
		command(4)
	case "bind":
		command(22)
	case "toggleAuto":
		command(12)
	case "toggleActions":
		command(32)
	case "copyToken":
		command(6)
	case "backgroundForceMotion":
		if m.Enabled != nil {
			if e := setBackgroundForceMotion(*m.Enabled); e != nil {
				tip = e.Error()
			} else {
				tip = "丝绸动画偏好已保存"
			}
		}
	case "backgroundMode":
		if e := setBackgroundMode(m.ID); e != nil {
			tip = e.Error()
		} else {
			tip = "背景设置已保存"
		}
	case "chooseWallpaper":
		if e := chooseWallpaper(); e != nil {
			tip = e.Error()
		} else {
			tip = "本机壁纸设置已更新"
		}
	case "toggleGlass":
		glassEnabled = !glassEnabled
		if glassPrefPath != "" {
			b, _ := json.Marshal(glassEnabled)
			if e := os.WriteFile(glassPrefPath, b, 0600); e != nil {
				tip = "液态玻璃设置已临时应用；保存失败。"
			}
		}
	case "showToken":
		tokenRevealed = !tokenRevealed
	case "hideToken":
		tokenRevealed = false
	case "rotateToken":
		r, _, _ := u32.NewProc("MessageBoxW").Call(hwnd, ptr(u(nativeText("更换令牌后，原设备须重新配对。是否继续？"))), ptr(u("duolinks")), 0x24)
		if r == 6 {
			command(7)
			tokenRevealed = false
		}
	case "refresh":
		if server == nil {
			command(3)
		}
	case "network":
		if server == nil && m.Index >= 0 && m.Index < len(ips) {
			send.Call(controls[2], 0x14e, uintptr(m.Index), 0)
		}
	case "range":
		if m.Min >= 1 && m.Max <= 100 && m.Min < m.Max {
			value(13, strconv.Itoa(m.Min))
			value(14, strconv.Itoa(m.Max))
			command(15)
		} else {
			tip = "亮度范围无效（1–100）。"
		}
	case "chooseApp", "chooseAppManual":
		catalogUIOpen = false
		command(33)
	case "checkVoice":
		command(28)
	default:
		return
	}
	lastState = ""
	webState()
}
func initializeWeb() error {
	var e error
	uiSession, e = newToken()
	if e != nil {
		return e
	}
	scriptNonce, e = newToken()
	if e != nil {
		return e
	}
	chrome = edge.NewChromium()
	d, e := os.UserConfigDir()
	if e != nil {
		return e
	}
	chrome.DataPath = filepath.Join(d, "DeskLink", "WebView4")
	glassPrefPath = filepath.Join(d, "DeskLink", "glass-v4.json")
	var skinSaved string
	if loadLocalJSON("skin-0914.json", &skinSaved) && validSkin0914(skinSaved) {
		skin0914 = skinSaved
	}
	var savedSelectorMaterial string
	if loadLocalJSON("selector-material-0912.json", &savedSelectorMaterial) && validSelectorMaterial0912(savedSelectorMaterial) {
		selectorMaterial0912 = savedSelectorMaterial
	}
	var savedTiles []string
	if loadLocalJSON("workbench-system-v17.json", &savedTiles) && savedTiles != nil && validSystemTiles(savedTiles) {
		systemTileOrder = savedTiles
	}
	var lampPref lampPersonalityPrefs
	if loadLocalJSON("lamp-personality-v22.json", &lampPref) {
		lampEmotionEnabled, lampIdleEnabled = lampPersonalityValues(lampPref)
	}
	var savedSoundLevel *int
	if loadLocalJSON("sound-level-v19.json", &savedSoundLevel) {
		soundLevel = soundLevelOrDefault(savedSoundLevel)
	}
	var sp soundPrefs
	if loadLocalJSON("sound-v13.json", &sp) && validSoundStyle(sp.Style) {
		soundEnabled = sp.Enabled && sp.Style != "off"
		soundStyle = sp.Style
	} else if b, e := os.ReadFile(filepath.Join(d, "DeskLink", "sound-v10.json")); e == nil {
		_ = json.Unmarshal(b, &soundEnabled)
	}

	if b, e := os.ReadFile(filepath.Join(d, "DeskLink", "entrance-motion-override.json")); e == nil {
		_ = json.Unmarshal(b, &entranceMotionOverride)
	}
	entrancePrefPath = filepath.Join(d, "DeskLink", "entrance-v7.json")
	if b, e := os.ReadFile(entrancePrefPath); e == nil {
		_ = json.Unmarshal(b, &entranceEnabled)
	}
	if b, e := os.ReadFile(glassPrefPath); e == nil {
		_ = json.Unmarshal(b, &glassEnabled)
	}
	chrome.SetGlobalPermission(edge.CoreWebView2PermissionStateDeny)
	chrome.MessageCallback = bridge
	for _, h := range controls {
		show.Call(h, 0)
	}
	show.Call(hwnd, 1)
	u32.NewProc("UpdateWindow").Call(hwnd)
	chrome.AcceleratorKeyCallback = func(k uint) bool { return k == 0x7b || k == 0x74 } // block developer tools / page reload browser accelerators
	if !chrome.Embed(hwnd) {
		chrome = nil
		return fmt.Errorf("WebView2 unavailable")
	}
	if s, e := chrome.GetSettings(); e == nil {
		_ = s.PutAreDevToolsEnabled(false)
		_ = s.PutAreDefaultContextMenusEnabled(false)
		_ = s.PutIsBuiltInErrorPageEnabled(false)
		_ = s.PutIsStatusBarEnabled(false)
		_ = s.PutAreDefaultScriptDialogsEnabled(false)
		_ = s.PutIsZoomControlEnabled(false)
	}
	html := renderEmbeddedDocument0921()
	if e := navigateEmbeddedDocument0921(chrome, html, func(reason string) { startupFailure0921 = reason }); e != nil {
		return e
	}
	startupDeadline0921 = time.Now().Add(30 * time.Second)
	return nil
}
func renderEmbeddedDocument0921() string {
	html := strings.ReplaceAll(strings.ReplaceAll(uiHTML, "__UI_TOKEN__", uiSession), "__SCRIPT_NONCE__", scriptNonce)
	html = strings.ReplaceAll(html, "__LOCALE_UI__", localeUIJS)
	html = strings.ReplaceAll(html, "__EN_CATALOG__", englishJSON)
	html = strings.ReplaceAll(html, "__LOCALE_PREF__", uiPreference)
	html = strings.ReplaceAll(html, "__SELECTOR_MATERIAL_CLASS0912__", selectorMaterialClass0912(selectorMaterial0912))
	html = strings.ReplaceAll(html, "__SKIN0914__", skin0914)
	html = strings.ReplaceAll(html, "__SYSTEM_LOCALE__", readSystemUILocale())
	html = strings.ReplaceAll(html, "__LAMP_SCRIPT__", lampJS)
	html = strings.ReplaceAll(html, "__OPTICAL_SCRIPT__", opticalJS)
	html = strings.ReplaceAll(html, "__AMB_MOON__", base64.StdEncoding.EncodeToString(ambientMoonThumb))
	html = strings.ReplaceAll(html, "__AMB_PRISM__", base64.StdEncoding.EncodeToString(ambientPrismThumb))
	html = strings.ReplaceAll(html, "__AMB_DUSK__", base64.StdEncoding.EncodeToString(ambientDuskThumb))
	html = strings.ReplaceAll(html, "__SFX_THOCK__", base64.StdEncoding.EncodeToString(sfxThock))
	html = strings.ReplaceAll(html, "__SFX_CLACK__", base64.StdEncoding.EncodeToString(sfxClack))
	html = strings.ReplaceAll(html, "__SFX_TACTILE__", base64.StdEncoding.EncodeToString(sfxTactile))
	html = strings.ReplaceAll(html, "__SFX_CLICKY__", base64.StdEncoding.EncodeToString(sfxClicky))
	html = strings.ReplaceAll(html, "__SFX_DIAL__", base64.StdEncoding.EncodeToString(sfxDial))
	html = strings.ReplaceAll(html, "__FOLEY_KEY_LARGE__", base64.StdEncoding.EncodeToString(foley_key_large))
	html = strings.ReplaceAll(html, "__FOLEY_KEY_ROUND__", base64.StdEncoding.EncodeToString(foley_key_round))
	html = strings.ReplaceAll(html, "__FOLEY_KEY_SQUARE__", base64.StdEncoding.EncodeToString(foley_key_square))
	html = strings.ReplaceAll(html, "__FOLEY_KEY_TALL__", base64.StdEncoding.EncodeToString(foley_key_tall))
	html = strings.ReplaceAll(html, "__FOLEY_KEY_WIDE__", base64.StdEncoding.EncodeToString(foley_key_wide))
	html = strings.ReplaceAll(html, "__FOLEY_B_KEY_ROUND__", base64.StdEncoding.EncodeToString(foley_b_key_round))
	html = strings.ReplaceAll(html, "__FOLEY_B_KEY_SQUARE__", base64.StdEncoding.EncodeToString(foley_b_key_square))
	html = strings.ReplaceAll(html, "__FOLEY_B_KEY_TALL__", base64.StdEncoding.EncodeToString(foley_b_key_tall))
	html = strings.ReplaceAll(html, "__FOLEY_B_KEY_WIDE__", base64.StdEncoding.EncodeToString(foley_b_key_wide))
	html = strings.ReplaceAll(html, "__FOLEY_B_KEY_LARGE__", base64.StdEncoding.EncodeToString(foley_b_key_large))
	html = strings.ReplaceAll(html, "__FOLEY_LAMP_CURIOUS__", base64.StdEncoding.EncodeToString(foley_lamp_curious))
	html = strings.ReplaceAll(html, "__FOLEY_LAMP_LAND__", base64.StdEncoding.EncodeToString(foley_lamp_land))
	html = strings.ReplaceAll(html, "__FOLEY_LAMP_NOD__", base64.StdEncoding.EncodeToString(foley_lamp_nod))
	html = strings.ReplaceAll(html, "__FOLEY_LAMP_RELEASE__", base64.StdEncoding.EncodeToString(foley_lamp_release))
	html = strings.ReplaceAll(html, "__FOLEY_LAMP_SHY__", base64.StdEncoding.EncodeToString(foley_lamp_shy))
	html = strings.ReplaceAll(html, "__FOLEY_LAMP_SPRING__", base64.StdEncoding.EncodeToString(foley_lamp_spring))
	html = strings.ReplaceAll(html, "__FOLEY_ROTARY_TICK__", base64.StdEncoding.EncodeToString(foley_rotary_tick))
	html = strings.ReplaceAll(html, "__FOLEY_SWITCH_OFF__", base64.StdEncoding.EncodeToString(foley_switch_off))
	html = strings.ReplaceAll(html, "__FOLEY_SWITCH_ON__", base64.StdEncoding.EncodeToString(foley_switch_on))
	html = strings.ReplaceAll(html, "__ENTRANCE_OVERRIDE__", strconv.FormatBool(entranceMotionOverride))
	html = strings.ReplaceAll(html, "__ENTRANCE_ENABLED__", strconv.FormatBool(entranceEnabled))
	return html
}
func webResize() {
	if chrome != nil {
		chrome.Resize()
	}
}
func webMove() {
	if chrome != nil {
		_ = chrome.NotifyParentWindowPositionChanged()
	}
}
func getWebClient() (int, int) {
	var r rect
	u32.NewProc("GetClientRect").Call(hwnd, uintptr(unsafe.Pointer(&r)))
	return int(r.R), int(r.B)
}
