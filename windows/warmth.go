package main

import (
	"errors"
	"math"
	"net/http"
	"sync"
	"sync/atomic"
	"time"
)

type WarmthProfile struct {
	Enabled           bool   `json:"enabled"`
	Mode              string `json:"mode"`
	Strength          int    `json:"strength"`
	DayStrength       int    `json:"dayStrength"`
	NightStrength     int    `json:"nightStrength"`
	Sunrise           string `json:"sunrise"`
	Sunset            string `json:"sunset"`
	TransitionMinutes int    `json:"transitionMinutes"`
	AmbientOffset     int    `json:"ambientOffset"`
	AmbientMin        int    `json:"ambientMin"`
	AmbientMax        int    `json:"ambientMax"`
}
type WarmthInput struct {
	Enabled           *bool   `json:"enabled"`
	Mode              *string `json:"mode"`
	Strength          *int    `json:"strength"`
	DayStrength       *int    `json:"dayStrength"`
	NightStrength     *int    `json:"nightStrength"`
	Sunrise           *string `json:"sunrise"`
	Sunset            *string `json:"sunset"`
	TransitionMinutes *int    `json:"transitionMinutes"`
	AmbientOffset     *int    `json:"ambientOffset,omitempty"`
	AmbientMin        *int    `json:"ambientMin,omitempty"`
	AmbientMax        *int    `json:"ambientMax,omitempty"`
}
type WarmthStatus struct {
	WarmthProfile
	Version       int    `json:"version"`
	ResumePending bool   `json:"resumePending"`
	AmbientFresh  bool   `json:"ambientFresh"`
	Enhanced      bool   `json:"enhanced"` // legacy compatibility capability, not a toggle
	Continuous    bool   `json:"continuous"`
	Supported     bool   `json:"supported"`
	RemoteEnabled bool   `json:"remoteEnabled"`
	Effective     *int   `json:"effective"`
	Reason        string `json:"reason"` // Empty explicitly clears an earlier probing/compatibility notice.
}

func defaultWarmth() WarmthProfile {
	return WarmthProfile{false, "manual", 30, 0, 70, "06:30", "18:30", 40, 0, 0, 100}
}
func clockMinute(s string) (int, bool) {
	if len(s) != 5 || s[2] != ':' || s[0] < '0' || s[0] > '9' || s[1] < '0' || s[1] > '9' || s[3] < '0' || s[3] > '9' || s[4] < '0' || s[4] > '9' {
		return 0, false
	}
	h := int(s[0]-'0')*10 + int(s[1]-'0')
	m := int(s[3]-'0')*10 + int(s[4]-'0')
	return h*60 + m, h < 24 && m < 60
}
func validWarmth(p WarmthProfile) bool {
	p = normalizeWarmth46(p)
	a, ok := clockMinute(p.Sunrise)
	b, ok2 := clockMinute(p.Sunset)
	return ok && ok2 && a != b && (p.Mode == "manual" || p.Mode == "schedule" || p.Mode == "ambient") && p.AmbientOffset >= -20 && p.AmbientOffset <= 20 && p.AmbientMin >= 0 && p.AmbientMax <= 100 && p.AmbientMin < p.AmbientMax && p.Strength >= 0 && p.Strength <= 100 && p.DayStrength >= 0 && p.DayStrength <= 100 && p.NightStrength >= 0 && p.NightStrength <= 100 && p.TransitionMinutes >= 0 && p.TransitionMinutes <= 120
}
func (p WarmthInput) profile() (WarmthProfile, bool) {
	if p.Enabled == nil || p.Mode == nil || p.Strength == nil || p.DayStrength == nil || p.NightStrength == nil || p.Sunrise == nil || p.Sunset == nil || p.TransitionMinutes == nil {
		return WarmthProfile{}, false
	}
	x := WarmthProfile{*p.Enabled, *p.Mode, *p.Strength, *p.DayStrength, *p.NightStrength, *p.Sunrise, *p.Sunset, *p.TransitionMinutes, 0, 0, 100}
	if p.AmbientOffset != nil {
		x.AmbientOffset = *p.AmbientOffset
	}
	if p.AmbientMin != nil {
		x.AmbientMin = *p.AmbientMin
	}
	if p.AmbientMax != nil {
		x.AmbientMax = *p.AmbientMax
	}
	if x.AmbientMax <= x.AmbientMin {
		return WarmthProfile{}, false
	}
	return x, validWarmth(x)
}
func warmthAt(p WarmthProfile, now time.Time) int {
	if !validWarmth(p) {
		return 0
	}
	if p.Mode == "manual" {
		return p.Strength
	}
	rise, _ := clockMinute(p.Sunrise)
	set, _ := clockMinute(p.Sunset)
	minute := float64(now.Hour()*60+now.Minute()) + float64(now.Second())/60
	dayLen := (set - rise + 1440) % 1440
	dayElapsed := math.Mod(minute-float64(rise)+1440, 1440)
	from, to, elapsed, length := p.NightStrength, p.DayStrength, dayElapsed, dayLen
	if dayElapsed >= float64(dayLen) {
		from, to, elapsed, length = p.DayStrength, p.NightStrength, dayElapsed-float64(dayLen), 1440-dayLen
	}
	n := math.Min(float64(p.TransitionMinutes), float64(length))
	if n <= 0 || elapsed >= n {
		return to
	}
	return int(math.Round(float64(from) + float64(to-from)*(elapsed/n)))
}

type GammaRamp [3][256]uint16
type GammaState struct {
	ID   string
	Ramp GammaRamp
}
type GammaRecovery struct {
	ID             string
	Original, Last GammaRamp
	Pending        *GammaRamp
}

func validGamma(r GammaRamp) bool {
	for c := 0; c < 3; c++ {
		if r[c][255] < 16384 {
			return false
		}
		for i := 1; i < 256; i++ {
			if r[c][i] < r[c][i-1] {
				return false
			}
		}
	}
	return true
}

// Relative RGB attenuation only; not a measured Kelvin value. Always derive
// from the original ramp; exact 0 returns original. Approximate 100% warmth.
// V34 one continuous curve: exact old ordinary gain through 50%, then
// smoothstep*strength² transitions to the old enhanced max at 100%. The
// extra component and its derivative are zero at 50%; no discrete mode.
func warmthGain(x float64) [3]float64 {
	x = math.Max(0, math.Min(1, x))
	t := math.Max(0, math.Min(1, (x-.5)/.5))
	extra := t * t * (3 - 2*t) * x * x
	return [3]float64{1, 1 - .12*x - .06*extra, 1 - .30*x - .12*extra}
}
func warmGamma(r GammaRamp, level int) GammaRamp {
	if level <= 0 {
		return r
	}
	if level > 100 {
		level = 100
	}
	g := warmthGain(float64(level) / 100)
	// Preserve exact legacy ordinary rounding through the entire unchanged
	// 0-50 region; floating-point operation order is intentionally identical.
	if level <= 50 {
		g[1] = 1 - .12*float64(level)/100
		g[2] = 1 - .30*float64(level)/100
	}
	out := r
	for c := 0; c < 3; c++ {
		for i := 0; i < 256; i++ {
			out[c][i] = uint16(math.Round(float64(r[c][i]) * g[c]))
		}
	}
	return out
}

type WarmthController struct {
	mu                            sync.Mutex
	statusSnapshot                atomic.Pointer[WarmthStatus]
	resumePending                 bool
	ambientLux                    float64
	ambientFresh                  bool
	ambientTime, ambientAppliedAt time.Time
	profile                       WarmthProfile
	solar                         *SolarController
	supported                     bool
	effective                     *int
	reason                        string
	recovery                      *GammaRecovery
	fault                         bool
	query                         func() (GammaState, error)
	write                         func(string, GammaRamp, GammaRamp) (GammaState, error)
	saveProfile                   func(WarmthProfile) error
	saveRecovery                  func(*GammaRecovery) error
}

func newWarmth() *WarmthController {
	w := &WarmthController{profile: defaultWarmth(), reason: "正在检测显示器兼容性"}
	w.publishStatusLocked()
	return w
}

// Snapshot the last confirmed warmth state. Status and light heartbeats must
// never wait on a potentially slow display driver while the app mutex is held.
// The caller's current authorization is applied separately; no cached grant.
func (w *WarmthController) statusLocked() WarmthStatus {
	var effective *int
	if w.effective != nil {
		v := *w.effective
		effective = &v
	}
	return WarmthStatus{WarmthProfile: normalizeWarmth46(w.profile), Version: 46, AmbientFresh: w.ambientFresh, ResumePending: w.resumePending, Enhanced: true, Continuous: true, Supported: w.supported, Effective: effective, Reason: w.reason}
}
func (w *WarmthController) publishStatusLocked() { s := w.statusLocked(); w.statusSnapshot.Store(&s) }
func (w *WarmthController) publishAndUnlock()    { w.publishStatusLocked(); w.mu.Unlock() }
func (w *WarmthController) status(remote bool) WarmthStatus {
	if w == nil {
		return WarmthStatus{WarmthProfile: defaultWarmth(), Version: 46, Enhanced: true, Continuous: true, Reason: "此显示器暂不支持暖光"}
	}
	if w.mu.TryLock() {
		s := w.statusLocked()
		w.statusSnapshot.Store(&s)
		w.mu.Unlock()
		out := s
		if out.Effective != nil {
			v := *out.Effective
			out.Effective = &v
		}
		out.RemoteEnabled = remote && out.Supported
		return out
	}
	s := w.statusSnapshot.Load()
	if s == nil {
		return WarmthStatus{WarmthProfile: defaultWarmth(), Version: 46, Enhanced: true, Continuous: true, Reason: "正在检测显示器兼容性"}
	}
	out := *s
	if out.Effective != nil {
		v := *out.Effective
		out.Effective = &v
	}
	out.RemoteEnabled = remote && out.Supported
	return out
}
func (w *WarmthController) inspectLocked() (GammaState, error) {
	if w.query == nil || w.write == nil {
		w.supported = false
		return GammaState{}, errors.New("此显示器暂不支持暖光")
	}
	s, e := w.query()
	if e != nil {
		w.supported = false
		return s, e
	}
	if s.ID == "" || !validGamma(s.Ramp) {
		w.supported = false
		return s, errors.New("无法确认显示器原始色彩曲线")
	}
	w.supported = true
	return s, nil
}
func (w *WarmthController) persistRecovery(r *GammaRecovery) error {
	if w.saveRecovery == nil {
		return errors.New("无法保存暖光恢复点")
	}
	if e := w.saveRecovery(r); e != nil {
		return errors.New("无法保存暖光恢复点")
	}
	w.recovery = r
	return nil
}
func (w *WarmthController) faultLocked(reason string) {
	w.fault = true
	w.profile.Enabled = false
	w.effective = nil
	w.reason = reason
	if w.saveProfile != nil {
		_ = w.saveProfile(w.profile)
	}
}
func ownedGamma(r *GammaRecovery, v GammaRamp) bool {
	return r != nil && (v == r.Last || (r.Pending != nil && v == *r.Pending))
}
func (w *WarmthController) restoreLocked() error {
	if w.recovery == nil {
		w.effective = nil
		return nil
	}
	r := w.recovery
	s, e := w.inspectLocked()
	if e != nil {
		w.reason = "原色彩曲线恢复待确认：" + e.Error()
		return e
	}
	if s.ID != r.ID {
		w.reason = "原显示器未确认，保留暖光恢复点"
		return errors.New(w.reason)
	}
	if s.Ramp == r.Original {
		return w.persistRecovery(nil)
	}
	if !ownedGamma(r, s.Ramp) {
		w.reason = "检测到系统或其他软件修改颜色，已暂停暖光，不覆盖外部配置"
		if e := w.persistRecovery(nil); e != nil {
			return e
		}
		w.fault = true
		w.profile.Enabled = false
		w.effective = nil
		if w.saveProfile != nil {
			_ = w.saveProfile(w.profile)
		}
		return nil
	}
	out, e := w.write(r.ID, s.Ramp, r.Original)
	if e != nil || out.ID != r.ID || out.Ramp != r.Original {
		w.reason = "原色彩曲线恢复待确认"
		return errors.New(w.reason)
	}
	w.effective = nil
	return w.persistRecovery(nil)
}
func (w *WarmthController) tick(now time.Time, paused bool) {
	if w == nil {
		return
	}
	w.mu.Lock()
	defer w.publishAndUnlock()
	w.tickLocked(now, paused)
}
func (w *WarmthController) tickLocked(now time.Time, paused bool) {
	if paused {
		if w.recovery != nil && !w.fault {
			if e := w.restoreLocked(); e != nil {
				w.faultLocked("校准前暖光恢复失败")
			}
		}
		w.effective = nil
		if !w.fault {
			w.reason = "校准中，暖光已暂停"
		}
		return
	}
	if !w.profile.Enabled {
		if !w.fault {
			if _, e := w.inspectLocked(); e != nil {
				w.reason = e.Error()
			} else {
				if w.resumePending {
					w.reason = "暖光已暂停，开启恢复"
				} else {
					w.reason = "暖光已关闭"
				}
			}
		}
		return
	}
	if w.fault {
		return
	}
	s, e := w.inspectLocked()
	if e != nil {
		w.faultLocked(e.Error())
		return
	}
	r := w.recovery
	if r != nil && (s.ID != r.ID || !ownedGamma(r, s.Ramp)) {
		if s.ID == r.ID {
			_ = w.persistRecovery(nil)
		}
		w.faultLocked("显示器或色彩配置已改变，暖光已暂停，不覆盖外部设置")
		return
	}
	p, regionalNow := w.solar.schedule(w.profile, now)
	n := warmthAt(p, regionalNow)
	if w.profile.Mode == "ambient" {
		v, ok := w.ambientLevel(now)
		if !ok {
			w.reason = "等待环境光"
			return
		}
		n = v
	}
	if n == 0 {
		if e := w.restoreLocked(); e != nil {
			w.faultLocked(w.reason)
			return
		}
		w.effective = &n
		w.reason = ""
		return
	}
	if r == nil {
		// A strongly unequal pre-existing RGB ramp likely already implements a
		// color transform. Do not compound it: user may prefer OS Night Light.
		for _, i := range []int{128, 192, 255} {
			lo, hi := s.Ramp[0][i], s.Ramp[0][i]
			for c := 1; c < 3; c++ {
				if s.Ramp[c][i] < lo {
					lo = s.Ramp[c][i]
				}
				if s.Ramp[c][i] > hi {
					hi = s.Ramp[c][i]
				}
			}
			if hi > 0 && float64(hi-lo)/float64(hi) > .12 {
				w.faultLocked("已有较强色彩变换，暖光未修改；可使用系统夜间模式")
				return
			}
		}
		for c := 0; c < 3; c++ {
			if s.Ramp[c][255] < 32768 {
				w.faultLocked("显示器现有颜色曲线较强，暖光未修改")
				return
			}
		}
		r = &GammaRecovery{ID: s.ID, Original: s.Ramp, Last: s.Ramp}
	}
	desired := warmGamma(r.Original, n)
	if !validGamma(desired) {
		w.faultLocked("暖光曲线超出安全范围；调节已停止")
		_ = w.restoreLocked()
		return
	}
	if s.Ramp == desired {
		w.effective = &n
		w.reason = ""
		return
	}
	pending := *r
	pending.Pending = &desired
	if e := w.persistRecovery(&pending); e != nil {
		w.faultLocked(e.Error())
		return
	}
	out, e := w.write(r.ID, s.Ramp, desired)
	if e != nil || out.ID != r.ID || out.Ramp != desired {
		// Driver may silently ignore a write; only restore an exact owned ramp.
		msg := "显示驱动未确认暖光写入，已暂停；可使用 Windows 夜间模式"
		if e2 := w.restoreLocked(); e2 != nil {
			msg += "；原色彩曲线恢复待确认"
		}
		w.faultLocked(msg)
		w.supported = false
		return
	}
	pending.Last = out.Ramp
	pending.Pending = nil
	if e := w.persistRecovery(&pending); e != nil {
		w.faultLocked(e.Error())
		_ = w.restoreLocked()
		return
	}
	w.effective = &n
	w.reason = ""
}
func (w *WarmthController) configure(p WarmthProfile, now time.Time) error {
	if w == nil {
		return errors.New("暖光不可用")
	}
	w.mu.Lock()
	defer w.publishAndUnlock()
	if !validWarmth(p) {
		return errors.New("无效暖光设置")
	}
	if p.Enabled {
		if _, e := w.inspectLocked(); e != nil {
			w.reason = e.Error()
			return e
		}
		if w.recovery != nil && !w.profile.Enabled {
			if e := w.restoreLocked(); e != nil {
				return e
			}
		}
	} else if w.recovery != nil {
		if e := w.restoreLocked(); e != nil {
			w.faultLocked(w.reason)
			return e
		}
	}
	if w.saveProfile == nil || w.saveProfile(p) != nil {
		return errors.New("无法保存暖光设置")
	}
	if w.profile.Mode != p.Mode {
		w.ambientFresh = false
		w.ambientAppliedAt = time.Time{}
	}
	w.resumePending = false
	w.profile = normalizeWarmth46(p)
	w.fault = false
	w.tickLocked(now, false)
	if p.Enabled && !w.profile.Enabled {
		return errors.New(w.reason)
	}
	return nil
}
func (w *WarmthController) pauseForCalibration() error {
	if w == nil {
		return nil
	}
	w.mu.Lock()
	defer w.publishAndUnlock()
	if e := w.restoreLocked(); e != nil {
		return e
	}
	w.effective = nil
	w.reason = "校准中，暖光已暂停"
	return nil
}
func (w *WarmthController) shutdown() {
	if w == nil {
		return
	}
	w.mu.Lock()
	defer w.publishAndUnlock()
	desired := w.profile.Enabled || w.resumePending
	e := w.restoreLocked()
	w.profile.Enabled = false
	w.effective = nil
	if w.saveProfile != nil {
		p := w.profile
		p.Enabled = desired && !w.fault && e == nil
		_ = w.saveProfile(p)
	}
}
func (a *App) warmthHTTP(w http.ResponseWriter, r *http.Request, tok string) {
	if r.Method != "POST" {
		fail(w, 405, "method not allowed")
		return
	}
	var p WarmthInput
	if !smallJSON(w, r, &p) {
		return
	}
	v, ok := p.profile()
	if !ok {
		fail(w, 400, "invalid warmth profile")
		return
	}
	code, e := a.changeWarmth(v, tok, false)
	if e != nil {
		fail(w, code, e.Error())
		return
	}
	reply(w, 200, map[string]any{"ok": true})
}
func (a *App) changeWarmth(v WarmthProfile, tok string, local bool) (int, error) {
	if !validWarmth(v) {
		return 400, errors.New("无效暖光设置")
	}
	a.adjust.Lock()
	defer a.adjust.Unlock()
	a.mu.Lock()
	if !local && (!a.alive || a.token != tok || !a.manualPermission) {
		a.mu.Unlock()
		return 403, errors.New("未授予手机调光权限")
	}
	if a.cal.Active || a.recovery {
		a.mu.Unlock()
		return 409, errors.New("显示器校准进行中")
	}
	w := a.warmth
	a.mu.Unlock()
	if w == nil {
		return 409, errors.New("暖光不可用")
	}
	if e := w.configure(v, a.clock()); e != nil {
		return 409, e
	}
	return 200, nil
}
