package main

import (
	"context"
	"crypto/rand"
	"crypto/subtle"
	"encoding/base32"
	"encoding/json"
	"io"
	"math"
	"mime"
	"net"
	"net/http"
	"strings"
	"sync"
	"time"
)

const maxAudio = 30 * 1024 * 1024

var allowedKeys = map[string]bool{"enter": true, "up": true, "down": true, "tab": true, "escape": true, "ctrl_c": true}

func newToken() (string, error) {
	var b [15]byte
	_, e := rand.Read(b[:])
	return base32.StdEncoding.WithPadding(base32.NoPadding).EncodeToString(b[:]), e
}

type App struct {
	gate91                         sync.RWMutex
	multi91                        *devices91
	appVoiceConfig                 AppVoiceConfig
	appVoiceFn                     func(ForegroundTarget, string, string) error
	nativeVoicePending             bool
	nativeVoiceAt                  time.Time
	grants                         GrantBits
	grantAddress                   string
	grantSave                      func(string, string, GrantBits) error
	grantInvalidate                func() error
	grantSuspendRemote             bool
	stats                          *StatsController
	catalog                        catalogState
	warmth                         *WarmthController
	solar                          *SolarController
	presence                       Presence
	presenceOp                     sync.Mutex
	idleFn                         func() (time.Duration, bool)
	overlayFn                      func(bool, PresenceConfig) bool
	savePresenceConfig             func(PresenceConfig) error
	savePresenceRecovery           func(*PresenceRecovery) error
	followForeground               bool
	foregroundFn                   func() (ForegroundTarget, bool)
	navForegroundFn                func() (ForegroundTarget, bool)
	foregroundNameFn               func() string
	followActionFn                 func(ForegroundTarget, Action) error
	followInsertFn                 func(ForegroundTarget, string) error
	voiceTicket                    *VoiceTicket
	sysEnabled, launchEnabled      bool
	sessionFn                      func() bool
	sysFn                          func(string) error
	screenshotFn                   func(ForegroundTarget, string) (string, error)
	launchValidateFn               func(Action) bool
	clockFn                        func() time.Time
	filterInput, jumpInput         float64
	filterAt, jumpSince            time.Time
	rampAt, retryAt                time.Time
	rampDisplay                    string
	rampTarget                     int
	stepFn                         func(string, int) (DisplayState, error)
	exactStepFn                    func(string, int) (DisplayState, error)
	offsets                        BrightnessOffsets
	manualPermission               bool
	lastManual                     time.Time
	manualSerial                   uint64
	manualHold                     bool
	hold                           *BrightnessHold
	nightly                        NightlyPlan
	saveNightly                    func(NightlyStored) error
	saveHoldMode                   func(BrightnessModeV35) error
	saveMode                       func(bool) error
	lowLight                       bool
	lowSince, brightSince          time.Time
	saveOffsets                    func(BrightnessOffsets) error
	recovery                       bool
	recoveryID                     string
	recoveryLevel                  int
	readings                       []Reading
	roomID, selectedRoom           string
	fusionEvidenceAt               time.Time
	fusionMode, fusionSource       string
	fusionEstimated, fusionLimited bool
	fusionActual, fusionEvidence   int
	fusionHaveActual               bool
	darkLux, brightLux             float64
	display                        DisplayState
	lastQuery                      time.Time
	queryFn                        func() (DisplayState, error)
	singleSetFn                    func(string, int) error
	cal                            Calibration
	profile                        CalProfile
	saveProfile                    func(CalProfile) error
	saveRecovery                   func(string, int) error
	clearRecovery                  func()
	mu                             sync.Mutex
	token, dir                     string
	auto, remote                   bool
	target                         uintptr
	min, max                       int
	ema                            float64
	haveLux                        bool
	lastLux                        float64
	lastSeen, lastApply, lastKey   time.Time
	peer                           PeerConnection
	applied                        int
	brightness, info, lastAudio    string
	pending                        float64
	voiceReady                     func() bool
	voiceInspect916                func() (bool, string)
	statusMetadata                 *statusMetadata091
	voiceFn                        func(context.Context, string) (string, error)
	focusFn                        func(uintptr) uintptr
	insertFn                       func(uintptr, uintptr, string) error
	binding                        uint64
	actions                        []Action
	actionEnabled                  bool
	lastAction                     time.Time
	actionFn                       func(uintptr, Action) error
	keyFn                          func(uintptr, string) error
	setFn                          func(int) (string, error)
	busy                           chan struct{}
	audioBusy                      chan struct{}
	epoch                          uint64
	alive                          bool
	adjust                         sync.Mutex
}

func newApp(dir string) (*App, error) {
	s, e := newToken()
	return &App{stats: newStats(), presence: Presence{Config: PresenceConfig{Enabled: false, DimPercent: 10, Opacity: 75, Background: "moonline"}}, token: s, dir: dir, min: 20, max: 100, darkLux: 5, brightLux: 500, auto: true, applied: -1, busy: make(chan struct{}, 12), audioBusy: make(chan struct{}, 1)}, e
}
func privateIP(ip net.IP) bool        { return ip != nil && ip.To4() != nil && ip.IsPrivate() }
func clamp(n, lo, hi float64) float64 { return math.Max(lo, math.Min(hi, n)) }
func mapLux(x float64, lo, hi int) int {
	return int(math.Round(float64(lo) + float64(hi-lo)*clamp(math.Log1p(x)/math.Log1p(1500), 0, 1)))
}
func (a *App) sample(x float64) {
	a.sampleLight([]Reading{{ID: "legacy", Name: "手机光照", Lux: x, Role: "unknown"}}, "")
}
func reply(w http.ResponseWriter, n int, m map[string]any) {
	w.Header().Set("Content-Type", "application/json; charset=utf-8")
	w.Header().Set("Cache-Control", "no-store")
	w.Header().Set("X-Content-Type-Options", "nosniff")
	w.WriteHeader(n)
	_ = json.NewEncoder(w).Encode(m)
}
func fail(w http.ResponseWriter, n int, msg string) {
	reply(w, n, map[string]any{"ok": false, "error": msg})
}
func smallJSON(w http.ResponseWriter, r *http.Request, v any) bool {
	ct, _, _ := mime.ParseMediaType(r.Header.Get("Content-Type"))
	if ct != "application/json" {
		fail(w, 415, "application/json required")
		return false
	}
	b, e := io.ReadAll(http.MaxBytesReader(w, r.Body, 2048))
	if e != nil {
		fail(w, 413, "body too large")
		return false
	}
	d := json.NewDecoder(strings.NewReader(string(b)))
	d.DisallowUnknownFields()
	if d.Decode(v) != nil || d.Decode(new(any)) != io.EOF {
		fail(w, 400, "invalid JSON")
		return false
	}
	return true
}
func (a *App) serveLegacy91(w http.ResponseWriter, r *http.Request) {
	host, _, e := net.SplitHostPort(r.RemoteAddr)
	ip := net.ParseIP(host)
	if e != nil || (!privateIP(ip) && !ip.IsLoopback() && !(r.TLS != nil && securePrivateIP91(ip))) {
		fail(w, 403, "LAN only")
		return
	}
	if r.Header.Get("Origin") != "" || r.Header.Get("Sec-Fetch-Site") != "" {
		fail(w, 403, "native clients only")
		return
	}
	select {
	case a.busy <- struct{}{}:
		defer func() { <-a.busy }()
	default:
		fail(w, 429, "busy")
		return
	}
	a.mu.Lock()
	tok := a.token
	alive := a.alive
	generation := a.epoch
	a.mu.Unlock()
	if !alive {
		fail(w, 503, "stopped")
		return
	}
	if subtle.ConstantTimeCompare([]byte(r.Header.Get("Authorization")), []byte("Bearer "+tok)) != 1 {
		fail(w, 401, "invalid token")
		return
	}
	if r.URL.RawQuery != "" && !((r.URL.Path == "/v10/apps/catalog" || r.URL.Path == "/v11/stats") && r.Method == "GET") {
		fail(w, 400, "no query parameters")
		return
	}
	if r.URL.Path == "/v1/status" && r.Method == "GET" {
		a.mu.Lock()
		// Service-only and failed authentication never mark a phone connected.
		if !a.alive || a.token != tok || a.epoch != generation {
			a.mu.Unlock()
			fail(w, 403, "connection changed")
			return
		}
		actor, scoped := actorOf91(r)
		if !scoped || actor.Primary {
			a.peer.mark(a.clock())
		}
		on := a.remote
		catalogSupported := a.catalog.Provider != nil
		catalogEnabled := a.catalogAllowedLocked(tok, false)
		follow := a.followForeground
		light := a.lightStatusLocked(a.clock())
		presence := a.presenceStatusLocked()
		warmth := a.warmth.status(a.alive && a.manualPermission)
		solar := a.solar.status(a.clock(), warmth.WarmthProfile)
		statsView := a.stats.status(true)
		var deviceView any
		if scoped {
			deviceView = map[string]any{"id": actor.ID, "primary": actor.Primary, "grants": actor.Grants}
			on = on && actor.Grants.Remote
			catalogEnabled = catalogEnabled && actor.Grants.Catalog
			statsView.RemoteEnabled = statsView.RemoteEnabled && actor.Grants.Stats
			light.ManualEnabled = light.ManualEnabled && actor.Primary && actor.Grants.Brightness
			warmth.RemoteEnabled = warmth.RemoteEnabled && actor.Primary && actor.Grants.Brightness
			if !actor.Primary || !actor.Grants.Brightness {
				solar = SolarStatus{}
			}

			if !actor.Primary {
				light.Lux = nil
				light.SensorCount = 0
				light.Readings = nil
				light.Recommended = nil
				light.FusionSource = ""
				light.FusionReason = ""
				light.RoomID = ""
				light.Comfort = unknownComfort()
				light.LowLight = false
				presence = PresenceStatus{}
				if l := a.multi91.live[actor.ID]; l != nil && len(l.rows) > 0 && a.clock().Sub(l.lightAt) < 12*time.Second {
					v := fuseWinner(l.rows, l.room, l.mode)
					light.Lux = &v.Lux
					light.SensorCount = len(l.rows)
					light.Readings = append([]Reading{}, l.rows...)
					light.FusionSource = v.ID
					light.Comfort = classifyComfort(v.Lux)
				}
			}
		}
		a.mu.Unlock()
		name := ""
		if follow && on {
			name = a.statusForegroundName()
		}
		reply(w, 200, map[string]any{"ok": true, "followForeground": follow, "foregroundApp": name, "remoteEnabled": on, "voiceReady": a.statusVoiceReady(), "version": "2.0.0", "appCatalogSupported": catalogSupported, "appCatalogEnabled": catalogEnabled, "light": light, "presence": presence, "presenceBackgroundOnly": true, "warmth": warmth, "solar": solar, "stats": statsView, "deviceV91": deviceView})
		return
	}
	if r.Method == "POST" {
		switch r.URL.Path {
		case "/v2/action", "/v1/key", "/v2/voice", "/v5/voice-target", "/v4/brightness", "/v4/brightness/resume", "/v4/brightness/profile":
			a.dismissPresence(true)
		}
	}
	if r.URL.Path == "/v11/stats" || r.URL.Path == "/v11/stats/presence" {
		a.statsHTTP(w, r, tok, generation)
		return
	}
	if r.URL.Path == "/v10/apps/catalog" || r.URL.Path == "/v10/apps/add" {
		a.catalogHTTP(w, r, tok)
		return
	}
	if r.URL.Path == "/v9/brightness/hold" {
		a.holdHTTP(w, r, tok, generation)
		return
	}
	if r.URL.Path == "/v8/solar" || r.URL.Path == "/v8/solar/refresh" || r.URL.Path == "/v8/warmth-enhanced" {
		a.solarHTTP(w, r, tok)
		return
	}
	if r.URL.Path == "/v7/warmth" {
		a.warmthHTTP(w, r, tok)
		return
	}
	if r.URL.Path == "/v5/workbench" || r.URL.Path == "/v5/workbench/run" {
		a.workbenchHTTP(w, r, tok, generation)
		return
	}
	if r.URL.Path == "/v2/actions" || r.URL.Path == "/v2/action" {
		a.actionsHTTP(w, r, tok)
		return
	}
	if r.Method != "POST" {
		fail(w, 405, "method not allowed")
		return
	}
	switch r.URL.Path {
	case "/v6/presence":
		a.presenceHTTP(w, r, tok, generation)
		return
	case "/v5/voice-target":
		a.voiceTargetHTTP(w, r, tok)
		return
	case "/v4/brightness", "/v4/brightness/resume", "/v4/brightness/profile":
		a.brightnessHTTP(w, r, tok)
		return
	case "/v3/light":
		a.lightHTTP(w, r, tok, generation)
		return
	case "/v1/lux":
		var p struct {
			Lux *float64 `json:"lux"`
		}
		if !smallJSON(w, r, &p) {
			return
		}
		if p.Lux == nil || *p.Lux < 0 || *p.Lux > 1000000 || math.IsNaN(*p.Lux) || math.IsInf(*p.Lux, 0) {
			fail(w, 400, "invalid lux")
			return
		}
		a.mu.Lock()
		if !a.alive || a.token != tok || a.epoch != generation {
			a.mu.Unlock()
			fail(w, 403, "connection changed")
			return
		}
		a.sampleActor91Locked(r, []Reading{{ID: "legacy", Name: "手机光照", Lux: *p.Lux, Role: "unknown"}}, "", "max", nil)
		a.mu.Unlock()
	case "/v1/key":
		var p struct {
			Key string `json:"key"`
		}
		if !smallJSON(w, r, &p) {
			return
		}
		if !allowedKeys[p.Key] {
			fail(w, 400, "unsupported key")
			return
		}
		a.mu.Lock()
		if !a.alive || !a.remote || a.token != tok || (!a.followForeground && (a.target == 0 || a.keyFn == nil)) {
			a.mu.Unlock()
			fail(w, 403, "remote disabled")
			return
		}
		// Calibration/recovery prohibits input in both remote targeting modes.
		if a.cal.Active || a.recovery || (!a.followForeground && (a.sessionFn == nil || !a.sessionFn())) {
			a.mu.Unlock()
			fail(w, 409, "target temporarily unavailable")
			return
		}
		if time.Since(a.lastKey) < 200*time.Millisecond {
			a.mu.Unlock()
			fail(w, 429, "slow down")
			return
		}
		a.lastKey = time.Now()
		var err error
		if a.followForeground {
			err = a.followDispatchLocked(Action{Kind: "key", Value: p.Key})
		} else {
			err = a.keyFn(a.target, p.Key)
		}
		a.mu.Unlock()
		if err != nil {
			fail(w, 409, err.Error())
			return
		}
	case "/v2/voice":
		a.voice(w, r, tok)
		return
	case "/v1/audio":
		fail(w, 410, "Use /v2/voice")
		return

	default:
		fail(w, 404, "not found")
		return
	}
	reply(w, 200, map[string]any{"ok": true})
}
