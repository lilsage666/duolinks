package main

import (
	"errors"
	"fmt"
	"math"
	"net/http"
	"strings"
	"time"
	"unicode/utf8"
)

type Reading struct {
	ID   string  `json:"id"`
	Name string  `json:"name"`
	Lux  float64 `json:"lux"`
	Role string  `json:"role"`
}
type readingInput struct {
	Estimated bool     `json:"estimated,omitempty"`
	ID        string   `json:"id"`
	Name      string   `json:"name"`
	Lux       *float64 `json:"lux"`
	Role      string   `json:"role"`
}
type lightInput struct {
	FusionMode string         `json:"fusionMode,omitempty"`
	Readings   []readingInput `json:"readings"`
	RoomID     string         `json:"roomId"`
}
type DisplayState struct {
	ID, Mode     string
	Count, Total int
	Actual       *int
	Levels       []int
}
type LightStatus struct {
	FusionMode      string            `json:"fusionMode"`
	FusionSource    string            `json:"fusionSource"`
	FusionEstimated bool              `json:"fusionEstimated"`
	FusionLimited   bool              `json:"fusionLimited"`
	FusionReason    string            `json:"fusionReason,omitempty"`
	Hold            HoldView          `json:"hold"`
	Comfort         LightComfort      `json:"comfort"`
	LowLight        bool              `json:"lowLight"`
	RangeMin        int               `json:"rangeMin"`
	RangeMax        int               `json:"rangeMax"`
	ManualEnabled   bool              `json:"manualEnabled"`
	ManualOverride  bool              `json:"manualOverride"`
	AutoEnabled     bool              `json:"autoEnabled"`
	Profile         BrightnessProfile `json:"profile"`
	ManualSupported bool              `json:"manualSupported"`
	Lux             *float64          `json:"lux"`
	Recommended     *int              `json:"recommended"`
	Actual          *int              `json:"actual"`
	SensorCount     int               `json:"sensorCount"`
	Calibrating     bool              `json:"calibrating"`
	Recovering      bool              `json:"recovering"`
	Readings        []Reading         `json:"readings,omitempty"`
	RoomID          string            `json:"roomId,omitempty"`
	Mode            string            `json:"mode,omitempty"`
}

func bounded(s string, n int) bool {
	return utf8.ValidString(s) && len([]rune(s)) <= n && !strings.ContainsAny(s, "\r\n\x00")
}
func validateLight(p lightInput) ([]Reading, error) {
	if len(p.Readings) < 1 || len(p.Readings) > 4 || !bounded(p.RoomID, 96) || (p.FusionMode != "" && p.FusionMode != "max" && p.FusionMode != "primary") || (p.FusionMode == "primary" && p.RoomID == "") {
		return nil, errors.New("invalid readings")
	}
	seen := map[string]bool{}
	out := make([]Reading, 0, len(p.Readings))
	for _, r := range p.Readings {
		if r.ID == "" || r.Name == "" || !bounded(r.ID, 96) || !bounded(r.Name, 120) || seen[r.ID] || (r.Estimated && r.Role != "rear") || r.Lux == nil || *r.Lux < 0 || *r.Lux > 1e6 || math.IsNaN(*r.Lux) || math.IsInf(*r.Lux, 0) || (r.Role != "front" && r.Role != "rear" && r.Role != "unknown") {
			return nil, errors.New("invalid sensor reading")
		}
		seen[r.ID] = true
		out = append(out, Reading{r.ID, r.Name, *r.Lux, r.Role})
	}
	if p.RoomID != "" && !seen[p.RoomID] {
		return nil, errors.New("unknown room sensor")
	}
	return out, nil
}

// The user-selected dual route is the maximum of the current authorized,
// independent sensor IDs. Primary mode is a single explicitly selected sensor.
// A tie is deterministic, preferring the named room sensor then stable ID.
func fuseWinner(readings []Reading, room, mode string) Reading {
	if len(readings) == 0 {
		return Reading{}
	}
	winner := readings[0]
	for _, r := range readings {
		if mode == "primary" && r.ID == room {
			return r
		}
		if r.Lux > winner.Lux || (r.Lux == winner.Lux && (r.ID == room || winner.ID != room && r.ID < winner.ID)) {
			winner = r
		}
	}
	return winner
}
func fuse(readings []Reading, room string) float64 { return fuseWinner(readings, room, "max").Lux }
func readingByID(rows []Reading, id string) (Reading, bool) {
	for _, r := range rows {
		if r.ID == id {
			return r, true
		}
	}
	return Reading{}, false
}

// Max is always reported. If measured illumination on the winning sensor
// repeatedly rises with our own increasing backlight while a separate sensor
// stays stable, pause further automatic output to avoid optical feedback.
// Choosing primary, changing winning sensor, or a genuine independent ambient
// change clears the guard; no hidden minimum or weighted substitution.
func (a *App) feedbackGuardLocked(rows []Reading, winner Reading, room, mode string, now time.Time) {
	actual, valid := 0, a.display.Actual != nil
	if valid {
		actual = *a.display.Actual
	}
	old, ok := readingByID(a.readings, winner.ID)
	continuous := a.haveLux && now.Sub(a.lastSeen) >= 0 && now.Sub(a.lastSeen) <= rampFresh && a.fusionSource == winner.ID && a.fusionMode == mode
	if !continuous || mode != "max" || len(rows) < 2 || a.cal.Active || a.recovery || a.manualHold || !a.auto || !valid || !a.fusionHaveActual || !ok {
		a.fusionLimited = false
		a.fusionEvidence = 0
	} else {
		comparable, stable := false, true
		for _, r := range rows {
			if r.ID == winner.ID {
				continue
			}
			if prev, found := readingByID(a.readings, r.ID); found {
				comparable = true
				if math.Abs(r.Lux-prev.Lux) > math.Max(3, prev.Lux*.12) {
					stable = false
				}
			}
		}
		if !comparable || !stable || winner.Lux < old.Lux*.75 {
			a.fusionLimited = false
			a.fusionEvidence = 0
		}
		if !a.fusionLimited && !a.fusionEvidenceAt.IsZero() && now.Sub(a.fusionEvidenceAt) > 3*time.Second {
			a.fusionEvidence = 0
		}
		if !a.fusionLimited && comparable && stable && actual > a.fusionActual && now.Sub(a.lastApply) >= 0 && now.Sub(a.lastApply) <= 2*time.Second && winner.Lux > old.Lux+math.Max(8, old.Lux*.15) {
			a.fusionEvidence++
			a.fusionEvidenceAt = now
			threshold := 3
			if room != "" && winner.ID != room {
				threshold = 2
			}
			if a.fusionEvidence >= threshold {
				a.fusionLimited = true
			}
		} else if !a.fusionLimited && actual < a.fusionActual {
			a.fusionEvidence = 0
		}
	}
	a.fusionActual = actual
	a.fusionHaveActual = valid
}
func mapAnchors(x, dark, bright float64, lo, hi int) int {
	if dark < 0 || bright <= dark || math.IsNaN(dark) || math.IsNaN(bright) {
		dark = 5
		bright = 500
	}
	return int(math.Round(float64(lo) + float64(hi-lo)*clamp((math.Log1p(x)-math.Log1p(dark))/(math.Log1p(bright)-math.Log1p(dark)), 0, 1)))
}
func normalized(lo, cur, hi uint32) (int, bool) {
	if hi <= lo || cur < lo || cur > hi {
		return 0, false
	}
	return int(math.Round(float64(cur-lo) * 100 / float64(hi-lo))), true
}
func (a *App) sampleLight(rows []Reading, room string) { a.sampleLightMode(rows, room, "max", nil) }
func (a *App) sampleLightMode(rows []Reading, room, mode string, estimated map[string]bool) {
	a.mu.Lock()
	defer a.mu.Unlock()
	a.sampleLightLocked(rows, room, mode, estimated)
}
func (a *App) sampleLightLocked(rows []Reading, room, mode string, estimated map[string]bool) {
	now := a.clock()
	if mode == "" {
		mode = "max"
	}
	if mode == "primary" && a.selectedRoom != "" {
		for _, r := range rows {
			if r.ID == a.selectedRoom {
				room = r.ID
				break
			}
		}
	}
	if !a.haveLux || now.Sub(a.lastSeen) > rampFresh {
		a.lowLight = false
		a.lowSince = time.Time{}
		a.brightSince = time.Time{}
	}
	winner := fuseWinner(rows, room, mode)
	a.feedbackGuardLocked(rows, winner, room, mode, now)
	a.readings = append([]Reading(nil), rows...)
	a.fusionMode = mode
	a.fusionSource = winner.ID
	a.fusionEstimated = estimated[winner.ID]
	a.roomID = room
	x := winner.Lux
	a.acceptLuxLocked(x, now)
	a.lastLux = x
	a.haveLux = true
	a.lastSeen = now
	a.updateLowLightLocked(now)
	if a.cal.Active {
		for _, r := range rows {
			if r.ID == a.cal.SensorID {
				a.cal.addSample(r.Lux, now)
				break
			}
		}
	}
}
func (a *App) lightStatusLocked(now time.Time) LightStatus {
	a.updateLowLightLocked(now)
	mode := a.fusionMode
	if mode == "" {
		mode = "max"
	}
	s := LightStatus{FusionMode: mode, Hold: a.holdViewLocked(a.hold, a.hold != nil, now), Comfort: a.comfortLocked(now), LowLight: a.lowLight, RangeMin: 20, RangeMax: 100, ManualEnabled: a.manualPermission && a.alive, ManualOverride: a.overrideLocked(now), AutoEnabled: a.auto, ManualSupported: a.brightnessCapableLocked(), Profile: BrightnessProfile{a.offsets, a.min, a.max}, SensorCount: len(a.readings), Calibrating: a.cal.Active, Recovering: a.recovery, RoomID: a.roomID, Mode: a.display.Mode}
	if a.alive && a.haveLux && now.Sub(a.lastSeen) >= 0 && now.Sub(a.lastSeen) <= 12*time.Second {
		x := a.lastLux
		s.Lux = &x
		a.advanceFilterLocked(now)
		n := a.recommendLuxLocked(a.lastLux)
		lo, hi, ok := a.offsets.bounds(a.min, a.max)
		if !ok {
			lo, hi, _ = BrightnessOffsets{}.bounds(a.min, a.max)
		}
		if _, reachable := boundedLevels092(a.display.Levels, lo, hi); reachable {
			s.Recommended = &n
		}
		s.FusionSource = a.fusionSource
		s.FusionEstimated = a.fusionEstimated
		s.FusionLimited = a.fusionLimited
		if s.FusionLimited {
			s.FusionReason = "检测到背光与感光读数联动；自动调光已暂停，可切换单路光感"
		}
		s.Readings = append([]Reading(nil), a.readings...)
	} else {
		s.SensorCount = 0
	}
	if a.display.Actual != nil {
		v := *a.display.Actual
		s.Actual = &v
	}
	return s
}
func (a *App) recommendLocked() int { return a.recommendLuxLocked(a.ema) }
func (a *App) recommendLuxLocked(lux float64) int {
	lo, hi, ok := a.offsets.bounds(a.min, a.max)
	if !ok {
		lo, hi, _ = BrightnessOffsets{}.bounds(a.min, a.max)
	}
	n := mapAnchors(lux, a.darkLux, a.brightLux, lo, hi)
	if a.profile.DisplayID == a.display.ID && a.display.Total == 1 && a.display.Count == 1 {
		n = offsetProfileMap(a.profile, n, lo, hi)
	}
	return supportedTarget(n, lo, hi, a.display.Levels)
}
func (a *App) lightHTTP(w http.ResponseWriter, r *http.Request, tok string, generation uint64) {
	var p lightInput
	if !smallJSON(w, r, &p) {
		return
	}
	rows, e := validateLight(p)
	if e != nil {
		fail(w, 400, e.Error())
		return
	}
	estimated := map[string]bool{}
	for _, r := range p.Readings {
		estimated[r.ID] = r.Estimated
	}
	a.mu.Lock()
	if !a.alive || a.token != tok || a.epoch != generation {
		a.mu.Unlock()
		fail(w, 403, "connection changed")
		return
	}
	a.sampleActor91Locked(r, rows, p.RoomID, p.FusionMode, estimated)
	a.mu.Unlock()
	reply(w, 200, map[string]any{"ok": true})
}
func (a *App) displayTextLocked() string {
	if a.display.Actual != nil {
		return fmt.Sprintf("%d%%", *a.display.Actual)
	}
	if a.display.Count == 0 {
		return "不支持 / 未检测"
	}
	return "多显示器"
}

// Hysteresis on fresh, real fused lux; low light is an inline hint only.
func (a *App) updateLowLightLocked(now time.Time) {
	if !a.alive || a.cal.Active || a.recovery || !a.haveLux || now.Sub(a.lastSeen) > rampFresh {
		a.lowLight = false
		a.lowSince = time.Time{}
		a.brightSince = time.Time{}
		return
	}
	if a.lastLux < 75 {
		a.brightSince = time.Time{}
		if a.lowSince.IsZero() {
			a.lowSince = now
		}
		if now.Sub(a.lowSince) >= 6*time.Second {
			a.lowLight = true
		}
	} else if a.lastLux > 100 {
		a.lowSince = time.Time{}
		if a.brightSince.IsZero() {
			a.brightSince = now
		}
		if now.Sub(a.brightSince) >= 3*time.Second {
			a.lowLight = false
		}
	} else {
		a.lowSince = time.Time{}
		a.brightSince = time.Time{}
	}
}

// This five-band indicator is a software reference, not an official health threshold.
// CCOHS workplace survey (computer tasks 75–300 lx):
// https://www.ccohs.ca/oshanswers/ergonomics/lighting/lighting_survey.html
// CCOHS eye-discomfort guidance (office context 300–500 lx):
// https://www.ccohs.ca/oshanswers/ergonomics/office/eye_discomfort.html
// OSHA glare/workstation guidance:
// https://www.osha.gov/etools/computer-workstations/workstation-environment
// Phone sensors are indicative; they cannot quantify glare or certified illuminance.
type LightComfort struct {
	Level    string   `json:"level"`
	Label    string   `json:"label"`
	Position *float64 `json:"position"`
	Advice   string   `json:"advice"`
}

func unknownComfort() LightComfort {
	return LightComfort{"unknown", "—", nil, "等待照度数据"}
}
func classifyComfort(lux float64) LightComfort {
	if lux < 0 || math.IsNaN(lux) || math.IsInf(lux, 0) {
		return unknownComfort()
	}
	var p float64
	var level, label, advice string
	switch {
	case lux < 75:
		p = .2 * lux / 75
		level = "very_dark"
		label = "过暗"
		advice = "建议增加环境照明"
	case lux < 200:
		p = .2 + .2*(lux-75)/125
		level = "dim"
		label = "偏暗"
		advice = "建议增加环境照明"
	case lux <= 500:
		p = .4 + .2*(lux-200)/300
		level = "comfortable"
		label = "舒适"
		advice = "适宜桌面照明"
	case lux <= 1000:
		p = .6 + .2*(lux-500)/500
		level = "bright"
		label = "偏亮"
		advice = "注意反光与眩光"
	default:
		p = .8 + .2*clamp((lux-1000)/1000, 0, 1)
		level = "very_bright"
		label = "过亮"
		advice = "注意直射光与眩光"
	}
	return LightComfort{level, label, &p, advice}
}
func (a *App) comfortLocked(now time.Time) LightComfort {
	if !a.alive || !a.haveLux || a.cal.Active || a.recovery || now.Sub(a.lastSeen) > rampFresh {
		c := unknownComfort()
		if a.cal.Active || a.recovery {
			c.Advice = "校准期间暂停评估"
		}
		return c
	}
	return classifyComfort(a.lastLux)
}
