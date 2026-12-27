package main

import (
	"errors"
	"fmt"
	"net/http"
	"time"
)

var systemActions = []Action{
	{"sys.win", "Win 键", "system", "win", "", ""},
	{"sys.screenshot", "截图选区", "system", "screenshot", "", ""},
	{"sys.mute", "静音 / 取消", "system", "mute", "", ""},
	{"sys.volume_up", "音量 +", "system", "volume_up", "", ""},
	{"sys.volume_down", "音量 −", "system", "volume_down", "", ""},
	{"sys.play_pause", "播放 / 暂停", "system", "play_pause", "", ""},
	{"sys.prev_track", "上一首", "system", "prev_track", "", ""},
	{"sys.next_track", "下一首", "system", "next_track", "", ""},
	{"sys.alt_tab", "切换应用", "system", "alt_tab", "", ""},
	{"sys.task_view", "任务视图", "system", "task_view", "", ""},
	{"sys.show_desktop", "显示桌面", "system", "show_desktop", "", ""},
	{"sys.win_e", "资源管理器", "system", "win_e", "", ""},
	{"sys.win_left", "向左贴靠", "system", "win_left", "", ""},
	{"sys.win_right", "向右贴靠", "system", "win_right", "", ""},
	{"sys.win_up", "最大化窗口", "system", "win_up", "", ""},
	{"sys.task_manager", "任务管理器", "system", "task_manager", "", ""},
}

var screenshotActions = []Action{
	{"sys.screenshot_window", "软件截图", "system", "window", "", ""},
	{"sys.screenshot_full", "全屏截图", "system", "full", "", ""},
}
var editorActions = []Action{
	{"edit.save", "保存 Ctrl+S", "key", "edit.save", "", ""},
	{"edit.undo", "撤销 Ctrl+Z", "key", "edit.undo", "", ""},
	{"edit.redo", "重做 Ctrl+Y", "key", "edit.redo", "", ""},
	{"edit.find", "查找 Ctrl+F", "key", "edit.find", "", ""},
	{"edit.command_palette", "命令面板 Ctrl+Shift+P", "key", "edit.command_palette", "", ""},
	{"edit.quick_open", "快速打开 Ctrl+P", "key", "edit.quick_open", "", ""},
}

func (a *App) workbenchListLocked() []Action {
	out := append([]Action{}, a.actions...)
	out = append(out, systemActions...)
	out = append(out, screenshotActions...)
	out = append(out, editorActions...)
	return append(out, appVoiceAction)
}
func (a *App) workbenchHTTP(w http.ResponseWriter, r *http.Request, tok string, epoch uint64) {
	if r.URL.Path == "/v5/workbench" {
		if r.Method != "GET" {
			fail(w, 405, "method not allowed")
			return
		}
		a.mu.Lock()
		defer a.mu.Unlock()
		if !a.alive || a.token != tok {
			fail(w, 403, "service stopped")
			return
		}
		list := a.workbenchListLocked()
		sys, launch, editor := a.sysEnabled, a.launchEnabled, a.remote && a.actionEnabled
		if actor, ok := actorOf91(r); ok {
			out := []Action{}
			for _, item := range list {
				if allowsAction91(actor.Grants, item) {
					out = append(out, item)
				}
			}
			list = out
			sys = sys && actor.Grants.System
			launch = launch && actor.Grants.Launch
			editor = editor && actor.Grants.Remote && actor.Grants.Actions
		}
		reply(w, 200, map[string]any{"ok": true, "sysEnabled": sys, "launchEnabled": launch, "editorEnabled": editor, "actions": list})
		return
	}
	if r.Method != "POST" {
		fail(w, 405, "method not allowed")
		return
	}
	var p struct {
		IDs     []string `json:"ids"`
		Trigger string   `json:"trigger"`
	}
	if !smallJSON(w, r, &p) {
		return
	}
	if p.Trigger != "" && p.Trigger != "tap" && p.Trigger != "gesture" {
		fail(w, 400, "invalid trigger")
		return
	}
	if actor, ok := actorOf91(r); ok {
		a.mu.Lock()
		list := a.workbenchListLocked()
		a.mu.Unlock()
		for _, id := range p.IDs {
			allowed := false
			for _, item := range list {
				if id == item.ID && allowsAction91(actor.Grants, item) {
					allowed = true
					break
				}
			}
			if !allowed {
				fail(w, 403, "device action not authorized")
				return
			}
		}
	}
	if containsAppVoice(p.IDs) {
		a.appVoiceHTTP(w, r, tok, epoch, p.IDs, p.Trigger)
		return
	}
	if hasScreenshot(p.IDs) {
		code, name, e := a.runScreenshot(tok, p.IDs, p.Trigger, false)
		if e != nil {
			fail(w, code, e.Error())
			return
		}
		reply(w, 200, map[string]any{"ok": true, "fileName": name})
		return
	}
	if p.Trigger == "gesture" {
		for _, id := range p.IDs {
			if id == "sys.screenshot" {
				fail(w, 400, "截图须由用户主动触发")
				return
			}
		}
	}
	a.dismissPresence(true)
	code, e := a.runWorkbench(tok, p.IDs, false)
	if e != nil {
		fail(w, code, e.Error())
		return
	}
	reply(w, 200, map[string]any{"ok": true})
}
func (a *App) runWorkbench(tok string, ids []string, local bool) (int, error) {
	if containsAppVoice(ids) {
		return 400, errors.New("应用语音须由用户单次主动触发")
	}
	if hasScreenshot(ids) {
		return 400, errors.New("截图须由用户单次主动触发")
	}
	if len(ids) < 1 || len(ids) > 8 {
		return 400, errors.New("操作数量须为 1–8 项")
	}
	a.mu.Lock()
	defer a.mu.Unlock()
	if !local && (!a.alive || a.token != tok) {
		return 403, errors.New("服务未授权")
	}
	if a.cal.Active || a.recovery {
		return 409, errors.New("校准期间不可遥控")
	}
	if a.sessionFn == nil || !a.sessionFn() {
		return 409, errors.New("本机桌面须处于解锁状态")
	}
	list := a.workbenchListLocked()
	items := make([]Action, 0, len(ids))
	seen := map[string]bool{}
	for _, id := range ids {
		if id == "" || !bounded(id, 80) || seen[id] {
			return 400, errors.New("重复或无效的操作ID")
		}
		seen[id] = true
		f := false
		for _, v := range list {
			if v.ID == id {
				items = append(items, v)
				f = true
				break
			}
		}
		if !f {
			return 404, errors.New("未知操作")
		}
	}
	for _, v := range items {
		if len(items) > 1 && v.Kind != "launch" {
			return 400, errors.New("组合仅允许已登记的启动程序")
		}
		switch v.Kind {
		case "launch":
			if !local && !a.launchEnabled {
				return 403, errors.New("未授予应用启动权限")
			}
			if a.actionFn == nil || a.launchValidateFn == nil || !a.launchValidateFn(v) {
				return 409, errors.New("启动程序已不可用")
			}
		case "key", "mouse":
			if len(v.ID) > 5 && v.ID[:5] == "edit." && !a.followForeground {
				return 409, errors.New("编辑器快捷操作需要前台应用控制")
			}
			if !a.remote || !a.actionEnabled || (!a.followForeground && a.target == 0) {
				return 403, errors.New("须在电脑启用前台遥控")
			}
			if (!a.followForeground && a.actionFn == nil) || (a.followForeground && a.followActionFn == nil) {
				return 409, errors.New("编辑器遥控不可用")
			}
		case "system":
			if !local && !a.sysEnabled {
				return 403, errors.New("未授予系统快捷操作权限")
			}
			if a.sysFn == nil {
				return 409, errors.New("系统快捷操作不可用")
			}
		default:
			return 409, errors.New("操作不可用")
		}
	}
	now := time.Now()
	gap := 300 * time.Millisecond
	if len(items) > 1 || items[0].Kind == "launch" {
		gap = time.Second
	}
	if now.Sub(a.lastAction) < gap {
		return 429, errors.New("操作请求过于频繁")
	}
	a.lastAction = now
	for i, v := range items {
		if !a.sessionFn() {
			return 409, fmt.Errorf("桌面已锁定，已执行%d项", i)
		}
		var e error
		if v.Kind == "system" {
			e = a.sysFn(v.Value)
		} else if a.followForeground && (v.Kind == "key" || v.Kind == "mouse") {
			e = a.followDispatchLocked(v)
		} else {
			e = a.actionFn(a.target, v)
		}
		if e != nil {
			return 409, fmt.Errorf("第%d项执行失败：%s", i+1, e.Error())
		}
	}
	return 200, nil
}

// Fixed semantic key sequences shared with tests. No arbitrary virtual-key input.
type SystemKeySpec struct {
	VK           uint16
	Up, Extended bool
}

func systemKeySpecs(kind string) []SystemKeySpec {
	switch kind {
	case "play_pause":
		return chord(0xb3, true)
	case "prev_track":
		return chord(0xb1, true)
	case "next_track":
		return chord(0xb0, true)
	case "alt_tab":
		return chord(9, false, 0x12)
	case "task_view":
		return chord(9, false, 0x5b)
	case "show_desktop":
		return chord(0x44, false, 0x5b)
	case "win_e":
		return chord(0x45, false, 0x5b)
	case "win_left":
		return chord(0x25, true, 0x5b)
	case "win_right":
		return chord(0x27, true, 0x5b)
	case "win_up":
		return chord(0x26, true, 0x5b)
	case "task_manager":
		return chord(0x1b, false, 0x11, 0x10)
	case "win":
		return []SystemKeySpec{{0x5b, false, true}, {0x5b, true, true}}
	case "screenshot":
		return []SystemKeySpec{{0x5b, false, true}, {0x10, false, false}, {0x53, false, false}, {0x53, true, false}, {0x10, true, false}, {0x5b, true, true}}
	case "mute", "volume_up", "volume_down":
		v := uint16(0xad)
		if kind == "volume_up" {
			v = 0xaf
		} else if kind == "volume_down" {
			v = 0xae
		}
		return []SystemKeySpec{{v, false, true}, {v, true, true}}
	}
	return nil
}

// Each fixed chord releases every key in reverse order. Not exposed as a user-defined API.
func chord(key uint16, extended bool, mods ...uint16) []SystemKeySpec {
	v := make([]SystemKeySpec, 0, 2*(len(mods)+1))
	for _, m := range mods {
		v = append(v, SystemKeySpec{m, false, m == 0x5b})
	}
	v = append(v, SystemKeySpec{key, false, extended}, SystemKeySpec{key, true, extended})
	for i := len(mods) - 1; i >= 0; i-- {
		m := mods[i]
		v = append(v, SystemKeySpec{m, true, m == 0x5b})
	}
	return v
}
func editorKeySpecs(key string) []SystemKeySpec {
	switch key {
	case "enter":
		return chord(13, false)
	case "up":
		return chord(38, true)
	case "down":
		return chord(40, true)
	case "tab":
		return chord(9, false)
	case "escape":
		return chord(27, false)
	case "ctrl_c":
		return chord(67, false, 17)
	case "edit.save":
		return chord(0x53, false, 17)
	case "edit.undo":
		return chord(0x5a, false, 17)
	case "edit.redo":
		return chord(0x59, false, 17)
	case "edit.find":
		return chord(0x46, false, 17)
	case "edit.command_palette":
		return chord(0x50, false, 17, 16)
	case "edit.quick_open":
		return chord(0x50, false, 17)
	}
	return nil
}

// Desktop-only preferred tiles. The phone has its own ordering. Existing
// launch order remains in its original config and is never overwritten.
func defaultSystemTiles() []string {
	return []string{"sys.win", "sys.screenshot", "sys.mute", "sys.volume_up", "sys.volume_down", "sys.screenshot_window", "sys.screenshot_full"}
}
func validSystemTiles(ids []string) bool {
	// Missing/null is not a deliberate empty layout; explicit [] is valid.
	if ids == nil {
		return false
	}
	allowed := map[string]bool{}
	for _, v := range systemActions {
		allowed[v.ID] = true
	}
	for _, v := range screenshotActions {
		allowed[v.ID] = true
	}
	if len(ids) > len(allowed) {
		return false
	}
	seen := map[string]bool{}
	for _, id := range ids {
		if !allowed[id] || seen[id] {
			return false
		}
		seen[id] = true
	}
	return true
}
