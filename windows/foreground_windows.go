//go:build windows && amd64

package main

import (
	"errors"
	"fmt"
	"os"
	"path/filepath"
	"runtime"
	"strings"
	"sync"
	"sync/atomic"
	"syscall"
	"time"
	"unicode/utf16"
	"unsafe"
)

var focusGeneration atomic.Uint64
var hooksReady atomic.Bool
var hookThread atomic.Uint32
var winEventCallback = syscall.NewCallback(func(hook, event, window, obj, child, thread, ms uintptr) uintptr {
	if event == 0x8005 && window != 0 {
		fg, _, _ := getFG.Call()
		root, _, _ := u32.NewProc("GetAncestor").Call(window, 2)
		if fg != window && fg != root {
			return 0
		}
	}
	focusGeneration.Add(1)
	return 0
})

func startFocusHooks() {
	ready := make(chan struct{})
	go func() {
		runtime.LockOSThread()
		defer runtime.UnlockOSThread()
		tid, _, _ := k32.NewProc("GetCurrentThreadId").Call()
		hookThread.Store(uint32(tid))
		var m msg
		u32.NewProc("PeekMessageW").Call(uintptr(unsafe.Pointer(&m)), 0, 0, 0, 0)
		fh, _, _ := u32.NewProc("SetWinEventHook").Call(3, 3, 0, winEventCallback, 0, 0, 0)
		kh, _, _ := u32.NewProc("SetWinEventHook").Call(0x8005, 0x8005, 0, winEventCallback, 0, 0, 0)
		hooksReady.Store(fh != 0 && kh != 0)
		close(ready)
		defer func() {
			hooksReady.Store(false)
			for _, h := range []uintptr{fh, kh} {
				if h != 0 {
					u32.NewProc("UnhookWinEvent").Call(h)
				}
			}
		}()
		if !hooksReady.Load() {
			return
		}
		for {
			r, _, _ := u32.NewProc("GetMessageW").Call(uintptr(unsafe.Pointer(&m)), 0, 0, 0)
			if int32(r) <= 0 {
				return
			}
			u32.NewProc("TranslateMessage").Call(uintptr(unsafe.Pointer(&m)))
			u32.NewProc("DispatchMessageW").Call(uintptr(unsafe.Pointer(&m)))
		}
	}()
	select {
	case <-ready:
	case <-time.After(time.Second):
	}
}
func stopFocusHooks() {
	if id := hookThread.Load(); id != 0 {
		u32.NewProc("PostThreadMessageW").Call(uintptr(id), 0x12, 0, 0)
	}
}
func windowClass(h uintptr) string {
	var b [256]uint16
	n, _, _ := u32.NewProc("GetClassNameW").Call(h, uintptr(unsafe.Pointer(&b[0])), uintptr(len(b)))
	if n == 0 {
		return ""
	}
	return syscall.UTF16ToString(b[:])
}
func appMeta(h uintptr) (uint32, uint64, string, bool) {
	if h == 0 {
		return 0, 0, "", false
	}
	pid := winPID(h)
	if pid == 0 || pid == uint32(os.Getpid()) {
		return 0, 0, "", false
	}
	p, _, _ := k32.NewProc("OpenProcess").Call(0x1000, 0, uintptr(pid))
	if p == 0 {
		return 0, 0, "", false
	}
	defer k32.NewProc("CloseHandle").Call(p)
	var birth, exit, kernel, user uint64
	ok, _, _ := k32.NewProc("GetProcessTimes").Call(p, uintptr(unsafe.Pointer(&birth)), uintptr(unsafe.Pointer(&exit)), uintptr(unsafe.Pointer(&kernel)), uintptr(unsafe.Pointer(&user)))
	if ok == 0 || birth == 0 {
		return 0, 0, "", false
	}
	var name [32768]uint16
	size := uint32(len(name))
	ok, _, _ = k32.NewProc("QueryFullProcessImageNameW").Call(p, 0, uintptr(unsafe.Pointer(&name[0])), uintptr(unsafe.Pointer(&size)))
	if ok == 0 || size == 0 {
		return 0, 0, "", false
	}
	path := syscall.UTF16ToString(name[:size])
	base := filepath.Base(path)
	low := strings.ToLower(base)
	for _, bad := range []string{"winlogon.exe", "logonui.exe", "lockapp.exe", "consent.exe", "credentialuibroker.exe", "securedesktop.exe", "taskmgr.exe", "shellexperiencehost.exe", "startmenuexperiencehost.exe", "searchhost.exe", "searchapp.exe", "applicationframehost.exe", "dwm.exe", "lsass.exe", "1password.exe", "bitwarden.exe", "keepass.exe", "keepassxc.exe"} {
		if low == bad {
			return 0, 0, "", false
		}
	}
	if strings.HasPrefix(low, "duolinks") {
		return 0, 0, "", false
	}
	return pid, birth, cleanAppName(strings.TrimSuffix(base, filepath.Ext(base))), true
}
func allowedForegroundWindow() (uintptr, uint32, uint64, string, bool) {
	if !sessionCanOperate() {
		return 0, 0, 0, "", false
	}
	h, _, _ := getFG.Call()
	if h == 0 || h == hwnd {
		return 0, 0, 0, "", false
	}
	desk, _, _ := u32.NewProc("GetDesktopWindow").Call()
	shell, _, _ := u32.NewProc("GetShellWindow").Call()
	if h == desk || h == shell {
		return 0, 0, 0, "", false
	}
	cls := strings.ToLower(windowClass(h))
	switch cls {
	case "", "progman", "workerw", "shell_traywnd", "shell_secondarytraywnd", "dv2controlhost", "tooltips_class32":
		return 0, 0, 0, "", false
	}
	visible, _, _ := u32.NewProc("IsWindowVisible").Call(h)
	mini, _, _ := u32.NewProc("IsIconic").Call(h)
	if visible == 0 || mini != 0 {
		return 0, 0, 0, "", false
	}
	pid, birth, name, ok := appMeta(h)
	return h, pid, birth, name, ok
}
func foregroundAppName() string {
	_, _, _, name, ok := allowedForegroundWindow()
	if !ok {
		return ""
	}
	return name
}
func foregroundFocusHWND(h uintptr) uintptr {
	tid, _, _ := getWinPid.Call(h, 0)
	if tid == 0 {
		return 0
	}
	g := guiInfo{Size: uint32(unsafe.Sizeof(guiInfo{}))}
	r, _, _ := u32.NewProc("GetGUIThreadInfo").Call(tid, uintptr(unsafe.Pointer(&g)))
	if r == 0 || g.Focus == 0 || g.Flags&0x1e != 0 {
		return 0
	}
	root, _, _ := u32.NewProc("GetAncestor").Call(g.Focus, 2)
	if root != h {
		return 0
	}
	cls := strings.ToLower(windowClass(g.Focus))
	if strings.Contains(cls, "edit") {
		style, _, _ := u32.NewProc("GetWindowLongPtrW").Call(g.Focus, ^uintptr(15))
		if style&0x20 != 0 {
			return 0
		}
	}
	return g.Focus
}

type uiaReply struct {
	pid           uint32
	id            string
	ok            bool
	safeNoRuntime bool
}

var uiaOnce sync.Once
var uiaReq = make(chan chan uiaReply)
var ole32 = syscall.NewLazyDLL("ole32.dll")
var oleaut = syscall.NewLazyDLL("oleaut32.dll")

type variantData struct {
	Vt         uint16
	R1, R2, R3 uint16
	Value      uintptr
	Extra      uintptr
}

func comCall(p uintptr, index int, args ...uintptr) uintptr {
	vt := *(*uintptr)(unsafe.Pointer(p))
	fn := *(*uintptr)(unsafe.Pointer(vt + uintptr(index)*unsafe.Sizeof(uintptr(0))))
	r, _, _ := syscall.SyscallN(fn, append([]uintptr{p}, args...)...)
	return r
}
func hrok(r uintptr) bool { return int32(r) >= 0 }
func variantProp(el uintptr, prop uint32, vt uint16) (uintptr, bool) {
	var v variantData
	hr := comCall(el, 11, uintptr(prop), 1, uintptr(unsafe.Pointer(&v))) // GetCurrentPropertyValueEx(ignore defaults)
	defer oleaut.NewProc("VariantClear").Call(uintptr(unsafe.Pointer(&v)))
	if !hrok(hr) || v.Vt != vt {
		return 0, false
	}
	return v.Value, true
}
func runtimeID(el uintptr) (string, bool) {
	var sa uintptr
	if !hrok(comCall(el, 4, uintptr(unsafe.Pointer(&sa)))) || sa == 0 {
		return "", false
	}
	defer oleaut.NewProc("SafeArrayDestroy").Call(sa)
	dim, _, _ := oleaut.NewProc("SafeArrayGetDim").Call(sa)
	if dim != 1 {
		return "", false
	}
	var lo, hi int32
	r, _, _ := oleaut.NewProc("SafeArrayGetLBound").Call(sa, 1, uintptr(unsafe.Pointer(&lo)))
	if !hrok(r) {
		return "", false
	}
	r, _, _ = oleaut.NewProc("SafeArrayGetUBound").Call(sa, 1, uintptr(unsafe.Pointer(&hi)))
	if !hrok(r) || hi < lo || hi-lo >= 64 {
		return "", false
	}
	elem, _, _ := oleaut.NewProc("SafeArrayGetElemsize").Call(sa)
	if elem != 4 {
		return "", false
	}
	var data uintptr
	r, _, _ = oleaut.NewProc("SafeArrayAccessData").Call(sa, uintptr(unsafe.Pointer(&data)))
	if !hrok(r) || data == 0 {
		return "", false
	}
	defer oleaut.NewProc("SafeArrayUnaccessData").Call(sa)
	v := unsafe.Slice((*int32)(unsafe.Pointer(data)), int(hi-lo+1))
	return fmt.Sprint(v), true
}
func queryUIAFocus(ui uintptr) uiaReply {
	if ui == 0 {
		return uiaReply{}
	}
	var el uintptr
	if !hrok(comCall(ui, 8, uintptr(unsafe.Pointer(&el)))) || el == 0 {
		return uiaReply{}
	}
	defer comCall(el, 2)
	pid, ok := variantProp(el, 30002, 3)
	if !ok || pid == 0 {
		return uiaReply{}
	}
	pass, ok := variantProp(el, 30019, 11)
	if !ok || uint16(pass) != 0 {
		return uiaReply{}
	}
	focused, ok := variantProp(el, 30008, 11)
	if !ok || uint16(focused) == 0 {
		return uiaReply{}
	}
	enabled, ok := variantProp(el, 30010, 11)
	if !ok || uint16(enabled) == 0 {
		return uiaReply{}
	}
	id, ok := runtimeID(el)
	if !ok {
		return uiaReply{pid: uint32(pid), safeNoRuntime: true}
	}
	return uiaReply{pid: uint32(pid), id: id, ok: true}
}
func uiAutomationWorker() {
	runtime.LockOSThread()
	defer runtime.UnlockOSThread()
	rc, _, _ := ole32.NewProc("CoInitializeEx").Call(0, 0)
	ok := hrok(rc)
	if ok {
		defer ole32.NewProc("CoUninitialize").Call()
	}
	var ui uintptr
	if ok {
		cls := syscall.GUID{Data1: 0xff48dba4, Data2: 0x60ef, Data3: 0x4201, Data4: [8]byte{0xaa, 0x87, 0x54, 0x10, 0x3e, 0xef, 0x59, 0x4e}}
		iid := syscall.GUID{Data1: 0x30cbe57d, Data2: 0xd9d0, Data3: 0x452a, Data4: [8]byte{0xab, 0x13, 0x7a, 0xc5, 0xac, 0x48, 0x25, 0xee}}
		h, _, _ := ole32.NewProc("CoCreateInstance").Call(uintptr(unsafe.Pointer(&cls)), 0, 1, uintptr(unsafe.Pointer(&iid)), uintptr(unsafe.Pointer(&ui)))
		if !hrok(h) {
			ui = 0
		}
	}
	for {
		select {
		case ch := <-uiaReq:
			ch <- queryUIAFocus(ui)
		case r := <-voiceUIAReq:
			r.result <- queryVoiceButton(ui, r)
		}
	}
}
func getUIAFocus() uiaReply {
	uiaOnce.Do(func() { go uiAutomationWorker() })
	resp := make(chan uiaReply, 1)
	// one in-flight probe only; timeouts fail closed, no queue or focus guessing
	timer := time.NewTimer(300 * time.Millisecond)
	defer timer.Stop()
	select {
	case uiaReq <- resp:
	case <-timer.C:
		return uiaReply{}
	}
	select {
	case r := <-resp:
		return r
	case <-timer.C:
		return uiaReply{}
	}
}
func captureForeground() (ForegroundTarget, bool)    { return captureForegroundMode(false) }
func captureNavForeground() (ForegroundTarget, bool) { return captureForegroundMode(true) }
func captureForegroundMode(nav bool) (ForegroundTarget, bool) {
	// Without both WinEvent hooks, a transient switch could be missed: refuse.
	if !hooksReady.Load() {
		return ForegroundTarget{}, false
	}
	gen := focusGeneration.Load()
	h, pid, birth, name, ok := allowedForegroundWindow()
	if !ok {
		return ForegroundTarget{}, false
	}
	f := foregroundFocusHWND(h)
	if f == 0 {
		return ForegroundTarget{}, false
	}
	a := getUIAFocus()
	if a.pid != pid {
		return ForegroundTarget{}, false
	}
	if !a.ok {
		// Only arrows may use stable native focus when UIA explicitly confirms
		// non-password, focused, enabled and the same process but lacks RuntimeId.
		if !nav || !a.safeNoRuntime {
			return ForegroundTarget{}, false
		}
		a.id = fmt.Sprintf("arrow-native:%x", f)
	}
	h2, pid2, birth2, _, ok := allowedForegroundWindow()
	if !ok || h != h2 || pid != pid2 || birth != birth2 || foregroundFocusHWND(h) != f || focusGeneration.Load() != gen {
		return ForegroundTarget{}, false
	}
	return ForegroundTarget{h, f, pid, birth, a.id, gen, name}, true
}
func repeatForeground(t ForegroundTarget) bool {
	f, ok := captureForeground()
	return ok && sameForeground(t, f)
}
func repeatActionForeground(t ForegroundTarget, v Action) bool {
	if !isArrowAction(v) {
		return repeatForeground(t)
	}
	f, ok := captureNavForeground()
	return ok && sameForeground(t, f)
}
func modifiersClear() bool {
	for _, k := range []uintptr{0x10, 0x11, 0x12, 0x5b, 0x5c} {
		r, _, _ := keyState.Call(k)
		if r&0x8000 != 0 {
			return false
		}
	}
	return true
}
func followAction(t ForegroundTarget, v Action) error {
	if !repeatActionForeground(t, v) || !modifiersClear() {
		return errors.New("前台/焦点变化或修饰键按住")
	}
	if v.Kind == "key" {
		specs := editorKeySpecs(v.Value)
		if len(specs) == 0 {
			return errors.New("未知按键")
		}
		data := make([]input, 0, len(specs))
		for _, v := range specs {
			data = append(data, keyEvent(v.VK, v.Up, v.Extended))
		}
		if !repeatActionForeground(t, v) || !modifiersClear() {
			return errors.New("前台或焦点已改变")
		}
		n, _, _ := sendInput.Call(uintptr(len(data)), uintptr(unsafe.Pointer(&data[0])), unsafe.Sizeof(input{}))
		if int(n) != len(data) {
			return errors.New("目标未接收按键")
		}
		return nil
	}
	if v.Kind != "mouse" {
		return errors.New("不支持的前台动作")
	}
	if _, ok := mouseClickFlags91(v.Value); !ok {
		return errors.New("未知鼠标动作")
	}
	var p point
	r, _, _ := u32.NewProc("GetCursorPos").Call(uintptr(unsafe.Pointer(&p)))
	if r == 0 {
		return errors.New("无法读取鼠标位置")
	}
	packed := uintptr(uint64(uint32(p.X)) | uint64(uint32(p.Y))<<32)
	at, _, _ := u32.NewProc("WindowFromPoint").Call(packed)
	root, _, _ := u32.NewProc("GetAncestor").Call(at, 2)
	if root != t.HWND || !repeatActionForeground(t, v) || !modifiersClear() {
		return errors.New("鼠标不在原前台窗口内")
	}
	// Re-evaluate cursor immediately before sending fixed click.
	var q point
	r, _, _ = u32.NewProc("GetCursorPos").Call(uintptr(unsafe.Pointer(&q)))
	if r == 0 || q != p {
		return errors.New("鼠标位置已改变")
	}
	if !repeatActionForeground(t, v) || !modifiersClear() {
		return errors.New("前台或焦点已改变")
	}
	r, _, _ = u32.NewProc("GetCursorPos").Call(uintptr(unsafe.Pointer(&q)))
	if r == 0 || q != p {
		return errors.New("鼠标位置已改变")
	}
	return sendMouseClick91(v.Value)
}
func followInsert(t ForegroundTarget, s string) error {
	if !repeatForeground(t) || !modifiersClear() {
		return errors.New("无法确认原输入焦点；转写文本可复制")
	}
	data := make([]input, 0, len(s)*2)
	for _, r := range utf16.Encode([]rune(s)) {
		data = append(data, input{Kind: 1, Scan: r, Flags: 4}, input{Kind: 1, Scan: r, Flags: 6})
	}
	if len(data) == 0 {
		return nil
	}
	if !repeatForeground(t) || !modifiersClear() {
		return errors.New("原输入焦点已改变；转写文本可复制")
	}
	n, _, _ := sendInput.Call(uintptr(len(data)), uintptr(unsafe.Pointer(&data[0])), unsafe.Sizeof(input{}))
	if int(n) != len(data) {
		return errors.New("文本输入未完成；请检查或复制转写草稿")
	}
	return nil
}
