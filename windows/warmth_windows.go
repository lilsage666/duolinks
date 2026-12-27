//go:build windows && amd64

package main

import (
	"crypto/sha256"
	"errors"
	"fmt"
	"syscall"
	"time"
	"unsafe"
)

type configLUID struct {
	Low  uint32
	High int32
}
type configSource struct {
	Adapter         configLUID
	ID, Mode, Flags uint32
}
type configTarget struct {
	Adapter                                                                                 configLUID
	ID, Mode, Technology, Rotation, Scaling, Numerator, Denominator, Scan, Available, Flags uint32
}
type gammaConfigPath struct {
	Source configSource
	Target configTarget
	Flags  uint32
}
type configMode struct {
	Type, ID uint32
	Adapter  configLUID
	Payload  [48]byte
}
type configHeader struct {
	Type, Size uint32
	Adapter    configLUID
	ID         uint32
}
type configAdvanced struct {
	Header                configHeader
	Flags, Encoding, Bits uint32
}

// Windows SDK DISPLAYCONFIG_GET_ADVANCED_COLOR_INFO_2 (type 15).
// New API explicitly reports activeColorMode; unlike legacy flags, capability
// bits and reserved bit 2 do not imply that wide color is actively enabled.
type configAdvanced2 struct {
	Header                            configHeader
	Flags, Encoding, Bits, ActiveMode uint32
}
type configSourceName struct {
	Header configHeader
	Name   [32]uint16
}
type configTargetName struct {
	Header                configHeader
	Flags, Technology     uint32
	Manufacturer, Product uint16
	Connector             uint32
	Friendly              [64]uint16
	Path                  [128]uint16
}

func configHeaderFor(typ uint32, size uintptr, adapter configLUID, id uint32) configHeader {
	return configHeader{typ, uint32(size), adapter, id}
}

// Official documented DisplayConfig API; unknown topology or advanced color
// disables GDI gamma. No registry, profile, or system Night Light mutation.
func gammaDevice() (string, string, error) {
	if !sessionCanOperate() {
		return "", "", errors.New("桌面锁定或会话不可用")
	}
	if unsafe.Sizeof(gammaConfigPath{}) != 72 || unsafe.Sizeof(configMode{}) != 64 || unsafe.Sizeof(configAdvanced{}) != 32 || unsafe.Sizeof(configAdvanced2{}) != 36 || unsafe.Sizeof(configTargetName{}) != 420 {
		return "", "", errors.New("显示器检测结构不匹配")
	}
	var np, nm uint32
	if r, _, _ := u32.NewProc("GetDisplayConfigBufferSizes").Call(2, uintptr(unsafe.Pointer(&np)), uintptr(unsafe.Pointer(&nm))); r != 0 || np != 1 || nm == 0 || nm > 128 {
		return "", "", errors.New("仅支持明确单显示器 SDR，建议使用 Windows 夜间模式")
	}
	paths := make([]gammaConfigPath, np)
	modes := make([]configMode, nm)
	if r, _, _ := u32.NewProc("QueryDisplayConfig").Call(2, uintptr(unsafe.Pointer(&np)), uintptr(unsafe.Pointer(&paths[0])), uintptr(unsafe.Pointer(&nm)), uintptr(unsafe.Pointer(&modes[0])), 0); r != 0 || np != 1 {
		return "", "", errors.New("无法确认单台显示器拓扑")
	}
	p := paths[0]
	if p.Target.Available == 0 || p.Flags&1 == 0 || !internalTech092(p.Target.Technology) && !externalTech092(p.Target.Technology) {
		return "", "", errors.New("活动显示器不可确认")
	}
	info := u32.NewProc("DisplayConfigGetDeviceInfo")
	modern := configAdvanced2{Header: configHeaderFor(15, unsafe.Sizeof(configAdvanced2{}), p.Target.Adapter, p.Target.ID)}
	r, _, _ := info.Call(uintptr(unsafe.Pointer(&modern)))
	if r == 0 {
		if e := gammaSDRModern(modern.ActiveMode, modern.Flags, modern.Encoding, modern.Bits); e != nil {
			return "", "", e
		}
	} else {
		// Only an API explicitly unsupported/unknown to an older OS permits the
		// conservative legacy query; never downgrade a valid WCG/HDR result or
		// unknown access failure.
		if r != 50 && r != 87 && r != 120 {
			return "", "", errors.New("无法读取当前显示器色彩模式；未启用暖光")
		}
		legacy := configAdvanced{Header: configHeaderFor(9, unsafe.Sizeof(configAdvanced{}), p.Target.Adapter, p.Target.ID)}
		if q, _, _ := info.Call(uintptr(unsafe.Pointer(&legacy))); q != 0 {
			return "", "", errors.New("无法确认当前 SDR 色彩模式")
		}
		if e := gammaSDRLegacy(legacy.Flags, legacy.Encoding, legacy.Bits); e != nil {
			return "", "", e
		}
	}
	source := configSourceName{Header: configHeaderFor(1, unsafe.Sizeof(configSourceName{}), p.Source.Adapter, p.Source.ID)}
	target := configTargetName{Header: configHeaderFor(2, unsafe.Sizeof(configTargetName{}), p.Target.Adapter, p.Target.ID)}
	if r, _, _ := info.Call(uintptr(unsafe.Pointer(&source))); r != 0 {
		return "", "", errors.New("无法读取显示器标识")
	}
	if r, _, _ := info.Call(uintptr(unsafe.Pointer(&target))); r != 0 {
		return "", "", errors.New("无法读取物理显示器标识")
	}
	name := syscall.UTF16ToString(source.Name[:])
	path := syscall.UTF16ToString(target.Path[:])
	if name == "" || canonicalPath092(path, false) == "" {
		return "", "", errors.New("无法读取稳定显示器标识")
	}
	id := fmt.Sprintf("%x", sha256.Sum256([]byte(fmt.Sprintf("%s|%s|%d|%d|%d", name, path, p.Target.Adapter.Low, p.Target.Adapter.High, p.Target.ID))))
	return id, name, nil
}
func gammaDC(name string) (uintptr, error) {
	driver, _ := syscall.UTF16PtrFromString("DISPLAY")
	device, _ := syscall.UTF16PtrFromString(name)
	dc, _, _ := g32.NewProc("CreateDCW").Call(uintptr(unsafe.Pointer(driver)), uintptr(unsafe.Pointer(device)), 0, 0)
	if dc == 0 {
		return 0, errors.New("无法读取显示器颜色能力")
	}
	// COLORMGMTCAPS=121, CM_GAMMA_RAMP=2. See official GetDeviceCaps.
	caps, _, _ := g32.NewProc("GetDeviceCaps").Call(dc, 121)
	if caps&2 == 0 {
		g32.NewProc("DeleteDC").Call(dc)
		return 0, errors.New("显示驱动不支持 Gamma 曲线；可使用 Windows 夜间模式")
	}
	return dc, nil
}
func gammaReadDC(dc uintptr) (GammaRamp, error) {
	var ramp GammaRamp
	if r, _, _ := g32.NewProc("GetDeviceGammaRamp").Call(dc, uintptr(unsafe.Pointer(&ramp[0][0]))); r == 0 || !validGamma(ramp) {
		return GammaRamp{}, errors.New("无法安全读取原始 gamma ramp")
	}
	return ramp, nil
}
func nativeGammaQuery() (GammaState, error) {
	id, name, e := gammaDevice()
	if e != nil {
		return GammaState{}, e
	}
	dc, e := gammaDC(name)
	if e != nil {
		return GammaState{}, e
	}
	defer g32.NewProc("DeleteDC").Call(dc)
	r, e := gammaReadDC(dc)
	return GammaState{id, r}, e
}
func nativeGammaWrite(id string, expected, target GammaRamp) (GammaState, error) {
	if qaReadOnly {
		return GammaState{}, errors.New("只读测试不写入色彩")
	}
	actual, name, e := gammaDevice()
	if e != nil || actual != id {
		return GammaState{}, errors.New("显示器已改变")
	}
	dc, e := gammaDC(name)
	if e != nil {
		return GammaState{}, e
	}
	defer g32.NewProc("DeleteDC").Call(dc)
	before, e := gammaReadDC(dc)
	if e != nil || before != expected {
		return GammaState{actual, before}, errors.New("当前色彩配置已改变")
	}
	// Immediately before write, confirm same display and SDR again.
	again, _, e := gammaDevice()
	if e != nil || again != id {
		return GammaState{}, errors.New("显示器模式已改变")
	}
	if current, e := gammaReadDC(dc); e != nil || current != expected {
		return GammaState{}, errors.New("当前色彩配置已改变")
	}
	if r, _, _ := g32.NewProc("SetDeviceGammaRamp").Call(dc, uintptr(unsafe.Pointer(&target[0][0]))); r == 0 {
		return GammaState{}, errors.New("Windows 拒绝暖光设置")
	}
	after, e := gammaReadDC(dc)
	return GammaState{actual, after}, e
}
func initWarmth() {
	solar := newSolar()
	solar.savePrefs = func(p SolarPrefs) error { return writeLocalJSON("solar-v33.json", p) }
	solar.saveCache = func(c *SolarCache) error { return writeLocalJSON("solar-cache-v33.json", c) }
	var sp SolarPrefs
	var sc *SolarCache
	if loadLocalJSON("solar-v33.json", &sp) {
		_ = loadLocalJSON("solar-cache-v33.json", &sc)
		solar.load(sp, sc)
	}
	if qaReadOnly {
		solar.forecast = nil
		solar.geocode = nil
	}
	app.solar = solar
	w := newWarmth()
	w.solar = solar
	// The old enhanced preference is intentionally not read or rewritten.
	// V34 uses one fixed continuous curve; old profile values remain intact.
	w.query = nativeGammaQuery
	if !qaReadOnly {
		w.write = nativeGammaWrite
	}
	w.saveProfile = func(p WarmthProfile) error { return writeLocalJSON("warmth-v20.json", p) }
	w.saveRecovery = func(r *GammaRecovery) error { return writeLocalJSON("warmth-recovery-v20.json", r) }
	var p WarmthProfile
	if loadLocalJSON("warmth-v20.json", &p) && validWarmth(p) {
		w.resumePending = p.Enabled
		p.Enabled = false
		w.profile = normalizeWarmth46(p)
	}
	var r *GammaRecovery
	if loadLocalJSON("warmth-recovery-v20.json", &r) && r != nil && r.ID != "" && validGamma(r.Original) && validGamma(r.Last) {
		w.recovery = r
	}
	// Explicit program action only for crash recovery if exact previously owned
	// ramp and same SDR device; no automatic enable after restart.
	if w.recovery != nil && !qaReadOnly {
		w.mu.Lock()
		if e := w.restoreLocked(); e != nil {
			w.faultLocked(w.reason)
		}
		w.mu.Unlock()
	}
	app.warmth = w
	w.tick(time.Now(), false)
}
func startWarmthRuntime() func() {
	done := make(chan struct{})
	stopped := make(chan struct{})
	go func() {
		defer close(stopped)
		ticker := time.NewTicker(2 * time.Second)
		defer ticker.Stop()
		for {
			select {
			case <-done:
				return
			case <-ticker.C:
				app.solar.kick(time.Now(), false)
				app.adjust.Lock()
				app.mu.Lock()
				paused := app.cal.Active || app.recovery
				fresh := app.freshHoldLightLocked(app.clock())
				lux := app.lastLux
				app.mu.Unlock()
				app.warmth.setLux46(time.Now(), lux, fresh)
				app.warmth.tick(time.Now(), paused)
				app.adjust.Unlock()
			}
		}
	}()
	return func() {
		close(done)
		<-stopped
		app.solar.stop()
		app.adjust.Lock()
		app.warmth.shutdown()
		app.adjust.Unlock()
	}
}
