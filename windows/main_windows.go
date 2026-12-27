//go:build windows && amd64

package main

import (
	"encoding/json"
	"errors"
	"fmt"
	"net"
	"net/http"
	"os"
	"os/exec"
	"path/filepath"
	"runtime"
	"sort"
	"strconv"
	"strings"
	"sync/atomic"
	"syscall"
	"time"
	"unsafe"
)

func u(s string) *uint16    { p, _ := syscall.UTF16PtrFromString(s); return p }
func ptr(p *uint16) uintptr { return uintptr(unsafe.Pointer(p)) }

type point struct{ X, Y int32 }
type msg struct {
	H       uintptr
	M       uint32
	_       uint32
	W, L    uintptr
	T       uint32
	Pt      point
	Private uint32
}
type wc struct {
	Size, Style            uint32
	Proc                   uintptr
	ClsExtra, WndExtra     int32
	Inst, Icon, Cursor, Bg uintptr
	Menu, Name             *uint16
	IconSm                 uintptr
}
type trayData struct {
	Size                uint32
	H                   uintptr
	ID, Flags, Callback uint32
	Icon                uintptr
	Tip                 [128]uint16
	State, StateMask    uint32
	Info                [256]uint16
	Version             uint32
	Title               [64]uint16
	InfoFlags           uint32
	GUID                [16]byte
	BalloonIcon         uintptr
}

var create = u32.NewProc("CreateWindowExW")
var send = u32.NewProc("SendMessageW")
var setTxt = u32.NewProc("SetWindowTextW")
var getTxt = u32.NewProc("GetWindowTextW")
var show = u32.NewProc("ShowWindow")
var enable = u32.NewProc("EnableWindow")
var def = u32.NewProc("DefWindowProcW")
var dest = u32.NewProc("DestroyWindow")
var app *App
var hwnd, inst, normal, bold, small, big, mono, icon uintptr
var dpi = 96
var controls = map[int]uintptr{}
var server *http.Server
var serveGeneration uintptr

const serveFailedMessage uint32 = 0x8057

var listenAddr string
var wake chan struct{}
var captureAt time.Time
var lockedPid atomic.Uint32
var capName, tip string
var configPath string
var tray trayData
var ips []net.IP
var trayMsg = uint32(0x8001)
var taskbarMsg uint32

func scale(n int) uintptr { return uintptr(n * dpi / 96) }
func textOf(h uintptr) string {
	buf := make([]uint16, 512)
	n, _, _ := getTxt.Call(h, uintptr(unsafe.Pointer(&buf[0])), uintptr(len(buf)))
	return syscall.UTF16ToString(buf[:n])
}
func value(id int, s string) {
	if textOf(controls[id]) != s {
		setTxt.Call(controls[id], ptr(u(s)))
		invalidate(controls[id])
	}
}
func live(id int, on bool) {
	v := uintptr(0)
	if on {
		v = 1
	}
	enable.Call(controls[id], v)
}
func checked(id int) bool { return toggleState[id] }
func check(id int, on bool) {
	if toggleState[id] != on {
		toggleState[id] = on
		invalidate(controls[id])
	}
}
func box(s string) {
	u32.NewProc("MessageBoxW").Call(hwnd, ptr(u(translateDialog(s))), ptr(u("duolinks")), 0x40)
}
func mkfont(size, weight int, name string) uintptr {
	h, _, _ := g32.NewProc("CreateFontW").Call(uintptr(-int(scale(size))), 0, 0, 0, uintptr(weight), 0, 0, 0, 1, 0, 0, 5, 0, ptr(u(name)))
	return h
}
func child(id int, cl, s string, style, ex uintptr, x, y, w, h int, font uintptr) uintptr {
	a, _, _ := create.Call(ex, ptr(u(cl)), ptr(u(s)), uintptr(0x50000000)|style, scale(x), scale(y), scale(w), scale(h), hwnd, uintptr(id), inst, 0)
	controls[id] = a
	send.Call(a, 0x30, font, 1)
	return a
}
func label(id int, s string, x, y, w, h int, font uintptr) {
	child(id, "STATIC", s, 0, 0, x, y, w, h, font)
}
func button(id int, s string, x, y, w, h int) { child(id, "BUTTON", s, 0x1000B, 0, x, y, w, h, normal) }
func edit(id int, s string, x, y, w, h int, ro bool, font uintptr) {
	style := uintptr(0x10080)
	if ro {
		style |= 0x800
	}
	child(id, "EDIT", s, style, 0x200, x, y, w, h, font)
}
func addrs() {
	send.Call(controls[2], 0x14b, 0, 0)
	ips = nil
	ifaces, _ := net.Interfaces()
	type row struct {
		score int
		ip    net.IP
		name  string
	}
	var rs []row
	for _, f := range ifaces {
		if f.Flags&net.FlagUp == 0 || f.Flags&net.FlagLoopback != 0 {
			continue
		}
		aa, _ := f.Addrs()
		for _, a := range aa {
			ip, _, e := net.ParseCIDR(a.String())
			if e == nil && securePrivateIP91(ip) && !ip.IsLoopback() {
				score := 0
				n := strings.ToLower(f.Name)
				if strings.Contains(n, "wi-fi") || strings.Contains(n, "wlan") || strings.Contains(n, "ethernet") || strings.Contains(n, "以太网") {
					score -= 2
				}
				if strings.Contains(n, "virtual") || strings.Contains(n, "vpn") || strings.Contains(n, "vethernet") {
					score += 4
				}
				rs = append(rs, row{score, ip, f.Name})
			}
		}
	}
	sort.SliceStable(rs, func(i, j int) bool { return rs[i].score < rs[j].score })
	for _, r := range rs {
		ips = append(ips, r.ip)
		send.Call(controls[2], 0x143, 0, ptr(u(r.ip.String()+"   ·   "+r.name)))
	}
	if len(ips) > 0 {
		send.Call(controls[2], 0x14e, 0, 0)
	}
}

type config struct {
	Min int `json:"min"`
	Max int `json:"max"`
}

func saveCurve() bool {
	lo, e := strconv.Atoi(strings.TrimSpace(textOf(controls[13])))
	hi, ee := strconv.Atoi(strings.TrimSpace(textOf(controls[14])))
	if e != nil || ee != nil || lo < 20 || hi > 100 || lo >= hi {
		box("亮度范围须为 20–100 的整数，上限必须高于下限。")
		return false
	}
	app.mu.Lock()
	if _, _, ok := app.offsets.bounds(lo, hi); !ok {
		app.mu.Unlock()
		box("当前偏移导致亮度范围无效；需调整偏移。")
		return false
	}
	app.min = lo
	app.max = hi
	app.applied = -1
	app.mu.Unlock()
	if configPath != "" {
		b, _ := json.Marshal(config{lo, hi})
		if e = os.MkdirAll(filepath.Dir(configPath), 0700); e == nil {
			e = os.WriteFile(configPath, b, 0600)
		}
		if e != nil {
			box("本次设置已应用，但无法写入配置文件。")
		}
	}
	return true
}
func isTargetAlive(h uintptr) bool { return h != 0 && winPID(h) == lockedPid.Load() }
func clearRemote() {
	captureAt = time.Time{}
	app.mu.Lock()
	app.remote = false
	app.cancelVoiceTicketLocked()
	app.binding++
	app.actionEnabled = false
	app.target = 0
	app.mu.Unlock()
	lockedPid.Store(0)
	capName = ""
	value(22, "开启遥控")
}
func start() {
	if server != nil {
		return
	}
	clearDisplayFault092()
	idx, _, _ := send.Call(controls[2], 0x147, 0, 0)
	if int(idx) < 0 || int(idx) >= len(ips) {
		box("无可用局域网 IPv4 地址；需连接与手机相同的可信局域网后刷新。")
		return
	}
	addr := net.JoinHostPort(ips[idx].String(), "8765")
	if qaReadOnly {
		addr = "127.0.0.1:18766"
	}
	ln, e := net.Listen("tcp4", addr)
	if e != nil {
		tip = "无法恢复或启动服务：地址或端口不可用"
		box("无法监听 " + addr + "。端口可能正在使用，或网络已改变。")
		refresh()
		return
	}
	if e = rememberService(true, ips[idx].String()); e != nil {
		_ = ln.Close()
		tip = "服务未启动：无法保存运行状态"
		box(tip)
		refresh()
		return
	}
	server = &http.Server{Handler: app, ReadHeaderTimeout: 5 * time.Second, ReadTimeout: 120 * time.Second, WriteTimeout: 180 * time.Second, IdleTimeout: 20 * time.Second, MaxHeaderBytes: 8192}
	listenAddr = addr
	address := ips[idx].String()
	rememberInterface91(address)
	b, valid := loadProtectedGrants(app.token, address)
	if valid {
		normalized := normalizeGrantBits(b, app.stats.status(true).Enabled)
		if normalized != b {
			if e := saveProtectedGrants(app.token, address, normalized); e != nil {
				valid = false
				b = GrantBits{}
			} else {
				b = normalized
			}
		}
	}
	if !valid && !qaReadOnly {
		if err := invalidateStoredGrants(); err != nil {
			_ = ln.Close()
			server = nil
			listenAddr = ""
			tip = "旧授权配置无法清除；服务未启动"
			box(tip)
			refresh()
			return
		}
	}
	var registry *devices91
	if !qaReadOnly {
		registry, e = loadRegistry91(valid)
		if e != nil {
			_ = ln.Close()
			server = nil
			listenAddr = ""
			box(e.Error())
			return
		}
	}
	app.mu.Lock()
	app.multi91 = registry
	app.epoch++
	app.alive = true
	app.peer.reset()
	app.stats.resetPhone()
	app.openGrantScopeLocked(address, b)
	if registry != nil && len(registry.Devices) > 0 {
		app.refreshGrants91Locked()
	}
	app.haveLux = false
	app.lowLight = false
	app.lowSince = time.Time{}
	app.brightSince = time.Time{}
	app.applied = -1
	app.lastApply = time.Time{}
	app.brightness = "等待照度"
	app.mu.Unlock()
	if !qaReadOnly {
		if e = openTransport91(address); e != nil {
			app.mu.Lock()
			app.multi91.errorText = "安全连接不可用：" + e.Error()
			app.mu.Unlock()
		}
	}
	recordDiagEvent092("service_started", time.Now())
	s := server
	done := make(chan struct{})
	wake = done
	serveGeneration++
	g := serveGeneration
	go func() {
		if e := s.Serve(ln); e != nil && !errors.Is(e, http.ErrServerClosed) {
			u32.NewProc("PostMessageW").Call(hwnd, uintptr(serveFailedMessage), g, 0)
		}
	}()
	go func() {
		t := time.NewTicker(rampInterval)
		defer t.Stop()
		for {
			select {
			case <-done:
				return
			case <-t.C:
				app.tick()
			}
		}
	}()
	if valid && b != (GrantBits{}) {
		tip = "已恢复此配对设备原授权"
	} else {
		tip = "首次连接：在连接设置中查看配对令牌。"
	}
	if b.Remote {
		value(22, "关闭遥控")
	} else {
		value(22, "开启遥控")
	}
	check(32, b.Actions)
	value(4, "停止服务")
	live(2, false)
	live(3, false)
	live(22, true)
	refresh()
}
func stopExplicit() {
	// Stop even if disk is unavailable. Inform the user that restart intent could not be saved.
	e := rememberService(false, "")
	stop()
	if e != nil {
		tip = "服务已停止，但无法保存停止状态"
		box(tip)
		refresh()
	}
}
func stop() {
	app.lockStop91()
	defer app.gate91.Unlock()
	app.dismissPresence(true)
	app.mu.Lock()
	app.epoch++
	app.alive = false
	app.grantSuspendRemote = false
	app.peer.reset()
	app.stats.resetPhone()
	app.manualSerial++
	app.manualPermission = false
	app.sysEnabled = false
	app.launchEnabled = false
	app.resetCatalogLocked()
	app.haveLux = false
	app.lowLight = false
	app.lowSince = time.Time{}
	app.brightSince = time.Time{}
	app.clearRampLocked()
	app.mu.Unlock()
	closeTransport91()
	app.adjust.Lock()
	if app.warmth != nil {
		app.warmth.shutdown()
	}
	app.adjust.Unlock()
	_ = app.calCancel("服务关闭，已取消校准")
	if server == nil {
		return
	}
	clearRemote()
	close(wake)
	_ = server.Close()
	server = nil
	recordDiagEvent092("service_stopped", time.Now())
	serveGeneration++
	listenAddr = ""
	tip = "局域网服务已停止；保持当前亮度。"
	value(4, "启动服务")
	live(2, true)
	live(3, true)
	live(22, false)
	refresh()
}
func rotate() {
	app.preempt91()
	app.gate91.Lock()
	defer app.gate91.Unlock()
	nt, e := newToken()
	if e != nil {
		box("无法生成安全令牌")
		return
	}
	if e = saveToken(nt); e != nil {
		box("令牌无法安全保存")
		return
	}
	clearRemote()
	app.mu.Lock()
	app.token = nt
	app.grants = GrantBits{}
	app.grantSuspendRemote = false
	_ = invalidateStoredGrants()
	app.peer.reset()
	app.stats.resetPhone()
	app.manualSerial++
	app.manualPermission = false
	app.sysEnabled = false
	app.launchEnabled = false
	app.resetCatalogLocked()
	app.mu.Unlock()
	value(5, nt)
	app.mu.Lock()
	app.refreshGrants91Locked()
	app.mu.Unlock()
	tip = "旧版配对令牌已更新；安全配对设备不受影响。"
	refresh()
}
func trayPeerNotice() {
	notify := tray
	notify.Flags = 0x10
	notify.InfoFlags = 0x11 // NIIF_INFO | NIIF_NOSOUND
	copy(notify.Title[:], syscall.StringToUTF16("duolinks"))
	copy(notify.Info[:], syscall.StringToUTF16(nativeText("设备已连接")))
	sh32.NewProc("Shell_NotifyIconW").Call(1, uintptr(unsafe.Pointer(&notify)))
}
func trayAdd() {
	tray = trayData{H: hwnd, ID: 1, Flags: 7, Callback: trayMsg, Icon: icon}
	tray.Size = uint32(unsafe.Sizeof(tray))
	s, _ := syscall.UTF16FromString(nativeText("duolinks · 手机感光与录音"))
	copy(tray.Tip[:], s)
	sh32.NewProc("Shell_NotifyIconW").Call(0, uintptr(unsafe.Pointer(&tray)))
}
func restore() { show.Call(hwnd, 9); u32.NewProc("SetForegroundWindow").Call(hwnd) }
func openFolder() {
	if e := os.MkdirAll(app.dir, 0700); e != nil {
		box("无法打开录音目录")
		return
	}
	q := exec.Command(filepath.Join(os.Getenv("SystemRoot"), "explorer.exe"), app.dir)
	if e := q.Start(); e == nil {
		go q.Wait()
	} else {
		box(app.dir)
	}
}
func refresh() {
	if !qaReadOnly {
		app.holdOfflineTick()
	}
	now := time.Now()
	if !captureAt.IsZero() {
		if !now.Before(captureAt) {
			captureAt = time.Time{}
			h, _, _ := getFG.Call()
			pid := winPID(h)
			if h == 0 || pid == 0 || pid == uint32(os.Getpid()) {
				tip = "未选择目标窗口；重新启动绑定并切换至目标应用。"
				clearRemote()
			} else {
				lockedPid.Store(pid)
				app.mu.Lock()
				app.remote = true
				app.binding++
				app.target = h
				app.mu.Unlock()
				capName = foregroundAppName()
				if capName == "" {
					capName = "已选窗口"
				}
				value(22, "关闭遥控")
				tip = "目标窗口已绑定。"
			}
		} else {
			value(22, fmt.Sprintf("切换至目标应用… %d", int(time.Until(captureAt).Seconds())+1))
		}
	}
	app.mu.Lock()
	app.restoreSuspendedRemoteLocked()
	alive, on, have := app.alive, app.remote, app.haveLux
	when, lx, bs, la := app.lastSeen, app.lastLux, app.brightness, app.lastAudio
	auto := app.auto
	app.mu.Unlock()
	check(12, auto)
	app.mu.Lock()
	actionOn := app.actionEnabled
	app.mu.Unlock()
	check(32, actionOn && on)
	if on {
		value(22, "关闭遥控")
	} else if captureAt.IsZero() {
		value(22, "开启遥控")
	}
	if on {
		value(23, capName)
	} else {
		value(23, "未绑定")
	}
	st := "未启动"
	if alive {
		st = "正在监听 " + listenAddr
	}
	light := "— lx"
	if have {
		ago := int(time.Since(when).Seconds())
		light = fmt.Sprintf("%.1f lx", lx)
		if ago >= 6 {
			light = "照度数据已过期"
		}
	}
	if !auto {
		bs = "已暂停"
	}
	if bs == "" {
		bs = "未调整"
	}
	value(26, st)
	value(36, light)
	value(37, bs)
	if alive {
		value(39, "等待手机")
	} else {
		value(39, "")
	}
	if have && time.Since(when) < 6*time.Second {
		value(39, "手机在线")
	}
	if on {
		value(40, "前台绑定 · 语音不自动发送")
	} else {
		value(40, "只输入草稿，不发送")
	}
	value(34, "快捷动作："+selectedLaunchLabel())
	live(32, on)
	if la != "" {
		value(29, ""+la)
	} else {
		if app.statusVoiceReady() {
			value(29, "本地语音 · 已就绪")
		} else {
			value(29, "本地语音 · 待安装")
		}
	}
	value(30, tip)
	webState()
}
func command(id int) {
	if id == 22 || id == 32 {
		app.preempt91()
		app.gate91.Lock()
		defer app.gate91.Unlock()
	}
	switch id {
	case 3:
		addrs()
	case 4:
		if server != nil {
			stopExplicit()
		} else {
			start()
		}
	case 6:
		send.Call(controls[5], 0xb1, 0, ^uintptr(0))
		send.Call(controls[5], 0x301, 0, 0)
		tip = "配对令牌已复制；请妥善保管。"
		refresh()
	case 7:
		rotate()
	case 12:
		app.adjust.Lock()
		app.mu.Lock()
		if !app.cal.Active && !app.recovery {
			if e := app.setAutoModeLocked(!app.auto); e != nil {
				tip = e.Error()
			}
		}
		isAuto := app.auto
		app.mu.Unlock()
		app.adjust.Unlock()
		check(12, isAuto)
		refresh()
	case 15:
		if saveCurve() {
			tip = "亮度范围已保存。"
			refresh()
		}
	case 22:
		if server == nil {
			return
		}
		app.mu.Lock()
		on := app.selectedGrants91Locked().Remote
		e := app.updateGrantLocked("remote", !on)
		app.mu.Unlock()
		if e != nil {
			tip = e.Error()
		} else if on {
			tip = "遥控授权已撤销"
		} else {
			tip = "已保存遥控授权 · 跟随前台应用"
		}
		capName = ""
		lockedPid.Store(0)
		refresh()
	case 28:
		if speechReady() {
			box("本地识别模型就绪；录音前确认目标应用及输入焦点。")
		} else {
			box("本地识别模型未安装；参阅使用说明配置语音引擎。")
		}
	case 32:
		app.mu.Lock()
		e := app.updateGrantLocked("actions", !app.selectedGrants91Locked().Actions)
		app.mu.Unlock()
		if e != nil {
			tip = e.Error()
		}
		refresh()
	case 33:
		selectExe()
	case 90:
		settingsPage(!isSettings)
	case 91:
		restore()
	case 92:
		stopExplicit()
	case 93:
		dest.Call(hwnd)
	}
}
func wndproc(h uintptr, m uint32, w, l uintptr) uintptr {
	if m == serveFailedMessage {
		if isCurrentServiceFailure(server != nil, serveGeneration, w) {
			stop()
			tip = "局域网服务异常停止；请重新启动服务"
			refresh()
		}
		return 0
	}
	if m == taskbarMsg && taskbarMsg != 0 {
		trayAdd()
		return 0
	}
	if m == trayMsg {
		switch uint32(l) {
		case 0x203:
			restore()
		case 0x205:
			menu, _, _ := u32.NewProc("CreatePopupMenu").Call()
			ap := u32.NewProc("AppendMenuW")
			ap.Call(menu, 0, 91, ptr(u(nativeText("显示主窗口"))))
			ap.Call(menu, 0, 92, ptr(u(nativeText("停止服务"))))
			ap.Call(menu, 0, 93, ptr(u(nativeText("退出 duolinks"))))
			var p point
			u32.NewProc("GetCursorPos").Call(uintptr(unsafe.Pointer(&p)))
			u32.NewProc("SetForegroundWindow").Call(h)
			u32.NewProc("TrackPopupMenu").Call(menu, 0, uintptr(p.X), uintptr(p.Y), 0, h, 0)
			u32.NewProc("DestroyMenu").Call(menu)
		}
		return 0
	}
	switch m {
	case 0x1a: // WM_SETTINGCHANGE: react to display-language changes
		updateWindowLanguage()
		webState()
	case 0x6:
		if w&65535 == 0 && app != nil {
			app.mu.Lock()
			active := app.cal.Active
			app.mu.Unlock()
			if active {
				_ = app.calCancel("测试画面失去前台，校准已取消")
			}
		}
	case 0x5:
		if w == 1 {
			_ = app.calCancel("窗口最小化，校准已取消")
		}
		webResize()
		return 0
	case 0x3:
		webMove()
		return 0
	case 0x14:
		return 1
	case 0x0f:
		if chrome != nil {
			var ps paintStruct
			u32.NewProc("BeginPaint").Call(h, uintptr(unsafe.Pointer(&ps)))
			u32.NewProc("EndPaint").Call(h, uintptr(unsafe.Pointer(&ps)))
			return 0
		}
		drawBackground(h)
		return 0
	case 0x2b:
		return ownerDraw(l)
	case 0x138, 0x133, 0x134, 0x135:
		return controlColor(w, l, m)
	case 0x111:
		if w>>16 == 0 {
			command(int(w & 65535))
		}
		return 0
	case 0x113:
		if startupFailure0921 != "" || (!uiReady && !startupDeadline0921.IsZero() && time.Now().After(startupDeadline0921)) {
			startupDeadline0921 = time.Time{}
			startupFailure0921 = ""
			if chrome != nil {
				_ = chrome.Hide()
			}
			u32.NewProc("KillTimer").Call(hwnd, 1)
			box(nativeText("界面加载失败。请退出后重新启动 duolinks；若仍失败，请检查 WebView2 Runtime。设置和配对未清除。"))
			dest.Call(hwnd)
			return 0
		}
		refresh()
		return 0
	case 0x112:
		if w&0xfff0 == 0xf020 {
			_ = app.calCancel("窗口最小化，校准已取消")
			show.Call(h, 0)
			return 0
		}
	case 0x10:
		dest.Call(h)
		return 0
	case 2:
		if server != nil {
			stop()
		}
		sh32.NewProc("Shell_NotifyIconW").Call(2, uintptr(unsafe.Pointer(&tray)))
		u32.NewProc("PostQuitMessage").Call(0)
		return 0
	}
	r, _, _ := def.Call(h, uintptr(m), w, l)
	return r
}
func run() error {
	runtime.LockOSThread()
	u32.NewProc("SetProcessDPIAware").Call()
	if proc := u32.NewProc("GetDpiForSystem"); proc.Find() == nil {
		n, _, _ := proc.Call()
		if n >= 96 && n <= 240 {
			dpi = int(n)
		}
	}
	var work rect
	u32.NewProc("SystemParametersInfoW").Call(48, 0, uintptr(unsafe.Pointer(&work)), 0)
	if work.B > work.T && int(scale(750)) > int(work.B-work.T) {
		dpi = int(work.B-work.T) * 96 / 750
	}
	if work.R > work.L && int(scale(960)) > int(work.R-work.L) {
		dpi = int(work.R-work.L) * 96 / 960
	}
	if dpi < 72 {
		dpi = 72
	}
	defer runtime.UnlockOSThread()
	// Keep the full panel usable on low-resolution displays; Windows scales legacy window for DPI.
	home, e := os.UserHomeDir()
	if e != nil {
		return e
	}
	app, e = newApp(filepath.Join(home, "Music", "DeskLink Recordings"))
	if e != nil {
		return e
	}
	app.token, e = persistentToken()
	if e != nil {
		return e
	}
	app.keyFn = keyTo
	app.focusFn = focused
	app.insertFn = insertText
	app.voiceReady = speechReady
	app.voiceFn = speechRecognize
	app.actionFn = dispatchAction
	app.followForeground = true
	app.foregroundFn = captureForeground
	app.navForegroundFn = captureNavForeground
	app.foregroundNameFn = foregroundAppName
	app.followActionFn = followAction
	app.followInsertFn = followInsert
	app.appVoiceFn = nativeAppVoice
	app.sysFn = systemKeys
	app.screenshotFn = captureVisibleScreenshot
	app.sessionFn = sessionCanOperate
	app.launchValidateFn = func(a Action) bool {
		if a.Kind != "launch" {
			return false
		}
		_, e := verifiedLaunchPath(a.Value)
		return e == nil
	}
	initAppCatalog()
	loadActions()
	app.setFn = hardwareLevel
	initLightPrefs()
	loadUILanguage()
	var voiceConfig AppVoiceConfig
	if loadLocalJSON("native-voice-v41.json", &voiceConfig) && validAppVoiceConfig(voiceConfig) {
		app.appVoiceConfig = voiceConfig
	}
	if qaReadOnly {
		app.setFn = nil
		app.singleSetFn = nil
		app.stepFn = nil
		app.keyFn = nil
		app.insertFn = nil
		app.actionFn = nil
		app.sysFn = nil
		app.screenshotFn = nil
		app.followActionFn = nil
		app.followInsertFn = nil
		app.appVoiceFn = nil
	}
	if d, e := os.UserConfigDir(); e == nil {
		configPath = filepath.Join(d, "DeskLink", "settings-v8.json")
		if b, e := os.ReadFile(configPath); e == nil {
			var c config
			if json.Unmarshal(b, &c) == nil && c.Min >= 20 && c.Max <= 100 && c.Max > c.Min {
				app.min = int(clamp(float64(c.Min), 20, 99))
				app.max = int(clamp(float64(c.Max), float64(app.min+1), 100))
			}
		}
	}
	initBrightnessPrefs()
	app.grantSave = saveProtectedGrants
	app.grantInvalidate = invalidateStoredGrants
	initStats()
	defer startStatsRuntime()()
	initStartup()
	initPresencePrefs()
	initWallpaper()
	initWarmth()
	defer startWarmthRuntime()()
	defer startPresenceRuntime()()
	inst, _, _ = k32.NewProc("GetModuleHandleW").Call(0)
	icon, _, _ = u32.NewProc("LoadIconW").Call(inst, 1)
	if icon == 0 {
		exe, _ := os.Executable()
		icon, _, _ = u32.NewProc("LoadImageW").Call(0, ptr(u(filepath.Join(filepath.Dir(exe), "duolinks.ico"))), 1, 32, 32, 0x10)
	}
	if icon == 0 {
		icon, _, _ = u32.NewProc("LoadIconW").Call(0, 32512)
	}
	cur, _, _ := u32.NewProc("LoadCursorW").Call(0, 32512)
	cl := u("DeskLinkLocalV13")
	wc1 := wc{Style: 3, Proc: syscall.NewCallback(wndproc), Inst: inst, Icon: icon, Cursor: cur, Bg: getDarkBrush(), Name: cl, IconSm: icon}
	wc1.Size = uint32(unsafe.Sizeof(wc1))
	r, _, _ := u32.NewProc("RegisterClassExW").Call(uintptr(unsafe.Pointer(&wc1)))
	if r == 0 {
		return errors.New("无法注册界面")
	}
	initialW, initialH := scale(1140), scale(796)
	if width := int(work.R - work.L); width > 0 && initialW > uintptr(width) {
		initialW = uintptr(width)
	}
	if height := int(work.B - work.T); height > 0 && initialH > uintptr(height) {
		initialH = uintptr(height)
	}
	hwnd, _, _ = create.Call(0, ptr(cl), ptr(u(nativeText("duolinks  |  局域网控制台"))), 0x02cf0000, 0x80000000, 0x80000000, initialW, initialH, 0, 0, inst, 0)
	if hwnd == 0 {
		return errors.New("无法创建主窗口")
	}
	normal = mkfont(17, 400, "Microsoft YaHei UI")
	small = mkfont(15, 400, "Microsoft YaHei UI")
	bold = mkfont(21, 600, "Microsoft YaHei UI")
	big = mkfont(30, 600, "Segoe UI")
	mono = mkfont(16, 400, "Consolas")
	makeV3UI()
	tip = "首次连接：在连接设置中复制配对令牌。"
	// DWM dark title bar and Windows 11 corner preference when supported.
	if dw := syscall.NewLazyDLL("dwmapi.dll").NewProc("DwmSetWindowAttribute"); dw.Find() == nil {
		var yes int32 = 0
		dw.Call(hwnd, 20, uintptr(unsafe.Pointer(&yes)), 4)
		var corner int32 = 2
		dw.Call(hwnd, 33, uintptr(unsafe.Pointer(&corner)), 4)
	}
	defer app.startStatusMetadata091()()
	addrs()
	refresh()
	if e := initializeWeb(); e != nil {
		return e
	}
	startFocusHooks()
	defer stopFocusHooks()
	taskbar, _, _ := u32.NewProc("RegisterWindowMessageW").Call(ptr(u("TaskbarCreated")))
	taskbarMsg = uint32(taskbar)
	trayAdd()
	u32.NewProc("SetTimer").Call(hwnd, 1, 200, 0)
	show.Call(hwnd, 1)
	u32.NewProc("UpdateWindow").Call(hwnd)
	startSavedLAN()
	gm := u32.NewProc("GetMessageW")
	trans := u32.NewProc("TranslateMessage")
	disp := u32.NewProc("DispatchMessageW")
	var m msg
	for {
		ok, _, _ := gm.Call(uintptr(unsafe.Pointer(&m)), 0, 0, 0)
		if int32(ok) <= 0 {
			break
		}
		trans.Call(uintptr(unsafe.Pointer(&m)))
		disp.Call(uintptr(unsafe.Pointer(&m)))
	}
	return nil
}
func main() {
	h, acquired, e := acquireSingleInstance()
	if e != nil {
		if !loginLaunch() {
			box("无法检查duolinks重复运行：" + e.Error())
		}
		return
	}
	if !acquired {
		if !loginLaunch() {
			box("duolinks 已运行。可在系统托盘打开主窗口。")
		}
		return
	}
	defer k32.NewProc("CloseHandle").Call(h)
	defer closeFastWMI()
	if e := run(); e != nil {
		box(e.Error())
	}
}
