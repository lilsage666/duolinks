//go:build windows && amd64

package main

import (
	"errors"
	"path/filepath"
	"strings"
	"sync/atomic"
	"syscall"
	"time"
	"unicode/utf16"
	"unsafe"
)

func nativeSimplifiedChinese(s string) (string, error) {
	src := utf16.Encode([]rune(s))
	if len(src) == 0 {
		return "", nil
	}
	p := k32.NewProc("LCMapStringEx")
	n, _, _ := p.Call(ptr(u("zh-CN")), 0x02000000, uintptr(unsafe.Pointer(&src[0])), uintptr(len(src)), 0, 0, 0, 0, 0)
	if n == 0 || n > uintptr(len(src)*4+32) {
		return "", errors.New("简体中文转换不可用")
	}
	dst := make([]uint16, n)
	r, _, _ := p.Call(ptr(u("zh-CN")), 0x02000000, uintptr(unsafe.Pointer(&src[0])), uintptr(len(src)), uintptr(unsafe.Pointer(&dst[0])), uintptr(len(dst)), 0, 0, 0)
	if r != n {
		return "", errors.New("简体中文转换失败")
	}
	return string(utf16.Decode(dst)), nil
}
func nativeProcessPath(pid uint32) string {
	h, _, _ := k32.NewProc("OpenProcess").Call(0x1000, 0, uintptr(pid))
	if h == 0 {
		return ""
	}
	defer k32.NewProc("CloseHandle").Call(h)
	var name [32768]uint16
	n := uint32(len(name))
	if r, _, _ := k32.NewProc("QueryFullProcessImageNameW").Call(h, 0, uintptr(unsafe.Pointer(&name[0])), uintptr(unsafe.Pointer(&n))); r == 0 || n == 0 {
		return ""
	}
	return syscall.UTF16ToString(name[:n])
}
func nativeAppVoice(t ForegroundTarget, path, ch string) error {
	if !repeatForeground(t) || !modifiersClear() {
		return errors.New("前台或焦点已改变")
	}
	// Explicitly configured shortcut only for the exact locally registered
	// executable path, never an arbitrary remote key or guessed app shortcut.
	if path != "" && strings.EqualFold(filepath.Clean(nativeProcessPath(t.PID)), filepath.Clean(path)) {
		if p, e := verifiedLaunchPath(path); e != nil || !strings.EqualFold(p, path) {
			return errors.New("已配置应用路径不可验证")
		}
		specs := voiceChordSpecs(ch)
		if len(specs) == 0 {
			return errors.New("未配置应用听写快捷键")
		}
		events := make([]input, 0, len(specs))
		for _, v := range specs {
			events = append(events, keyEvent(v.VK, v.Up, v.Extended))
		}
		if !repeatForeground(t) || !modifiersClear() {
			return errors.New("前台或焦点已改变")
		}
		n, _, _ := sendInput.Call(uintptr(len(events)), uintptr(unsafe.Pointer(&events[0])), unsafe.Sizeof(input{}))
		if int(n) != len(events) {
			return errors.New("应用未接收听写快捷键")
		}
		return nil
	}
	return invokeVisibleVoiceButton(t)
}

type voiceUIARequest struct {
	target    ForegroundTarget
	deadline  time.Time
	cancelled atomic.Bool
	result    chan error
}

var voiceUIAReq = make(chan *voiceUIARequest)

func invokeVisibleVoiceButton(t ForegroundTarget) error {
	uiaOnce.Do(func() { go uiAutomationWorker() })
	req := &voiceUIARequest{target: t, deadline: time.Now().Add(1200 * time.Millisecond), result: make(chan error, 1)}
	tm := time.NewTimer(time.Until(req.deadline))
	defer tm.Stop()
	select {
	case voiceUIAReq <- req:
	case <-tm.C:
		return errors.New("应用语音控件不可用")
	}
	select {
	case e := <-req.result:
		return e
	case <-tm.C:
		req.cancelled.Store(true)
		return errors.New("未能及时确认唯一语音控件；可在设置选择应用听写快捷键")
	}
}

// COM worker owns all elements. No browser DOM/text, no arbitrary clicks.
func uiaName(el uintptr) string {
	var v variantData
	hr := comCall(el, 11, 30005, 1, uintptr(unsafe.Pointer(&v)))
	defer oleaut.NewProc("VariantClear").Call(uintptr(unsafe.Pointer(&v)))
	if !hrok(hr) || v.Vt != 8 || v.Value == 0 {
		return ""
	}
	n, _, _ := oleaut.NewProc("SysStringLen").Call(v.Value)
	if n == 0 || n > 100 {
		return ""
	}
	return string(utf16.Decode(unsafe.Slice((*uint16)(unsafe.Pointer(v.Value)), int(n))))
}
func safeVoiceElement(el uintptr, pid uint32) bool {
	p, ok := variantProp(el, 30002, 3)
	if !ok || uint32(p) != pid {
		return false
	}
	typ, ok := variantProp(el, 30003, 3)
	if !ok || typ != 50000 {
		return false
	}
	enabled, ok := variantProp(el, 30010, 11)
	if !ok || uint16(enabled) == 0 {
		return false
	}
	off, ok := variantProp(el, 30022, 11)
	if !ok || uint16(off) != 0 {
		return false
	}
	pass, ok := variantProp(el, 30019, 11)
	if ok && uint16(pass) != 0 {
		return false
	}
	inv, ok := variantProp(el, 30031, 11)
	if !ok || uint16(inv) == 0 {
		return false
	}
	return exactVoiceButtonName(uiaName(el))
}
func voiceTargetStill(ui uintptr, t ForegroundTarget) bool {
	h, pid, birth, _, ok := allowedForegroundWindow()
	if !ok || h != t.HWND || pid != t.PID || birth != t.Birth || foregroundFocusHWND(h) != t.Focus || focusGeneration.Load() != t.Generation || !modifiersClear() {
		return false
	}
	a := queryUIAFocus(ui)
	return a.ok && a.pid == pid && a.id == t.Runtime && focusGeneration.Load() == t.Generation
}
func findVoiceButton(ui uintptr, h uintptr, pid uint32, deadline time.Time, cancelled *atomic.Bool) (uintptr, error) {
	if ui == 0 || (cancelled != nil && cancelled.Load()) || !time.Now().Before(deadline) {
		return 0, errors.New("语音控件不可用")
	}
	var root uintptr
	if !hrok(comCall(ui, 6, h, uintptr(unsafe.Pointer(&root)))) || root == 0 {
		return 0, errors.New("无法确认当前应用界面")
	}
	defer comCall(root, 2)
	v := variantData{Vt: 3, Value: 50000}
	var cond uintptr
	if !hrok(comCall(ui, 23, 30003, uintptr(unsafe.Pointer(&v)), uintptr(unsafe.Pointer(&cond)))) || cond == 0 {
		return 0, errors.New("无法读取应用语音控件")
	}
	defer comCall(cond, 2)
	var rows uintptr
	if !hrok(comCall(root, 6, 4, cond, uintptr(unsafe.Pointer(&rows)))) || rows == 0 {
		return 0, errors.New("应用语音控件不可用")
	}
	defer comCall(rows, 2)
	var n int32
	if !hrok(comCall(rows, 3, uintptr(unsafe.Pointer(&n)))) || n < 1 || n > 256 {
		return 0, errors.New("未找到可验证的应用语音按钮；请在设置配置听写快捷键")
	}
	var selected uintptr
	for i := int32(0); i < n; i++ {
		if (cancelled != nil && cancelled.Load()) || !time.Now().Before(deadline) {
			if selected != 0 {
				comCall(selected, 2)
			}
			return 0, errors.New("语音控件确认超时")
		}
		var el uintptr
		if !hrok(comCall(rows, 4, uintptr(i), uintptr(unsafe.Pointer(&el)))) || el == 0 {
			continue
		}
		if !safeVoiceElement(el, pid) {
			comCall(el, 2)
			continue
		}
		if selected != 0 {
			comCall(el, 2)
			comCall(selected, 2)
			return 0, errors.New("存在多个语音按钮；请配置应用听写快捷键")
		}
		selected = el
	}
	if selected == 0 {
		return 0, errors.New("未找到明确可见的语音按钮；请配置应用听写快捷键")
	}
	return selected, nil
}
func voiceInvokePattern(el uintptr) (uintptr, error) {
	var invoke uintptr
	// IUIAutomationElement::GetCurrentPatternAs (14). Explicit IID is safer
	// than assuming an IUnknown pointer has the Invoke vtable.
	iid := syscall.GUID{Data1: 0xfb377fbe, Data2: 0x8ea6, Data3: 0x46d5, Data4: [8]byte{0x9c, 0x73, 0x64, 0x99, 0x64, 0x2d, 0x30, 0x59}}
	if !hrok(comCall(el, 14, 10000, uintptr(unsafe.Pointer(&iid)), uintptr(unsafe.Pointer(&invoke)))) || invoke == 0 {
		return 0, errors.New("语音按钮不支持安全调用")
	}
	return invoke, nil
}
func queryVoiceButton(ui uintptr, r *voiceUIARequest) error {
	if ui == 0 || r.cancelled.Load() || !time.Now().Before(r.deadline) || !voiceTargetStill(ui, r.target) {
		return errors.New("前台或焦点已改变")
	}
	selected, e := findVoiceButton(ui, r.target.HWND, r.target.PID, r.deadline, &r.cancelled)
	if e != nil {
		return e
	}
	defer comCall(selected, 2)
	invoke, e := voiceInvokePattern(selected)
	if e != nil {
		return e
	}
	defer comCall(invoke, 2)
	if !safeVoiceElement(selected, r.target.PID) || !voiceTargetStill(ui, r.target) || r.cancelled.Load() || !time.Now().Before(r.deadline) {
		return errors.New("目标语音控件状态已改变")
	}
	if !hrok(comCall(invoke, 3)) {
		return errors.New("应用拒绝语音调用")
	}
	return nil
}
