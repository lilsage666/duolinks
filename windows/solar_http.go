package main

import (
	"errors"
	"net/http"
)

func (a *App) solarPermission(tok string, local bool) (int, error) {
	a.mu.Lock()
	defer a.mu.Unlock()
	if !local && (!a.alive || a.token != tok || !a.manualPermission) {
		return 403, errors.New("未授予手机调光权限")
	}
	if a.cal.Active || a.recovery {
		return 409, errors.New("显示器校准进行中")
	}
	if a.solar == nil || a.warmth == nil {
		return 409, errors.New("此功能不可用")
	}
	return 200, nil
}
func (a *App) changeSolar(in SolarInput, tok string, local bool) (int, error) {
	if in.Enabled == nil || (in.Latitude == nil) != (in.Longitude == nil) || (!*in.Enabled && in.Latitude != nil) {
		return 400, errors.New("无效地区配置")
	}
	if in.Latitude != nil && !quantizedCoordinates(*in.Latitude, *in.Longitude) {
		return 400, errors.New("仅接受0.1度粗略坐标")
	}
	a.adjust.Lock()
	defer a.adjust.Unlock()
	if code, e := a.solarPermission(tok, local); e != nil {
		return code, e
	}
	p := a.solar.currentPref()
	if in.Latitude != nil {
		p = coordinatePref(*in.Latitude, *in.Longitude)
	} else {
		p.Enabled = *in.Enabled
	}
	if !validSolarPref(p) {
		return 400, errors.New("未选择地区或确认近似位置")
	}
	if e := a.solar.configure(p, a.clock()); e != nil {
		return 409, e
	}
	return 200, nil
}
func (a *App) refreshSolar(tok string, local bool) (int, error) {
	a.adjust.Lock()
	defer a.adjust.Unlock()
	if code, e := a.solarPermission(tok, local); e != nil {
		return code, e
	}
	if !a.solar.kick(a.clock(), true) {
		return 409, errors.New("地区日出日落同步未启用或数据暂不可用")
	}
	return 200, nil
}

// Older clients can discover the legacy endpoint, but must not change the
// new continuous curve. Preserve the prior authorization and calibration gates.
func (a *App) changeEnhanced(_ bool, tok string, local bool) (int, error) {
	a.adjust.Lock()
	defer a.adjust.Unlock()
	if code, e := a.solarPermission(tok, local); e != nil {
		return code, e
	}
	return 409, errors.New("暖光已使用连续渐增强度，无需切换增强档")
}
func (a *App) solarHTTP(w http.ResponseWriter, r *http.Request, tok string) {
	if r.Method != "POST" {
		fail(w, 405, "method not allowed")
		return
	}
	var code int
	var e error
	switch r.URL.Path {
	case "/v8/solar":
		var p SolarInput
		if !smallJSON(w, r, &p) {
			return
		}
		code, e = a.changeSolar(p, tok, false)
	case "/v8/solar/refresh":
		var p struct{}
		if !smallJSON(w, r, &p) {
			return
		}
		code, e = a.refreshSolar(tok, false)
	case "/v8/warmth-enhanced":
		var p ToggleInput
		if !smallJSON(w, r, &p) {
			return
		}
		if p.Enabled == nil {
			fail(w, 400, "enabled required")
			return
		}
		code, e = a.changeEnhanced(*p.Enabled, tok, false)
	default:
		fail(w, 404, "not found")
		return
	}
	if e != nil {
		fail(w, code, e.Error())
		return
	}
	reply(w, 200, map[string]any{"ok": true})
}
