//go:build windows && amd64

package main

import (
	"os"
	"runtime"
	"sync/atomic"
	"syscall"
	"testing"
	"time"
	"unsafe"
)

func TestV41NativeSimplifiedSpeechOutput(t *testing.T) {
	text, e := parseSpeechOutput([]byte(`{"text":"測試繁體中文、網頁語音與漢字 C++ foo.bar(1)！ English & 42。"}`), nativeSimplifiedChinese)
	if e != nil || text != "测试繁体中文、网页语音与汉字 C++ foo.bar(1)！ English & 42。" {
		t.Fatalf("native mapping %q %v", text, e)
	}
	t.Log("Native LCMapStringEx simplified mapping and unchanged ASCII/Unicode punctuation")
}
func TestV41NativeUIAVoiceFixture(t *testing.T) {
	// This fixture owns a non-activating small synthetic window. It never sends
	// keyboard/mouse input or invokes a control outside its PID/HWND.
	var clicks atomic.Int32
	ready := make(chan uintptr, 1)
	finished := make(chan struct{})
	class := "DuoLinksV41IsolatedUIA"
	go func() {
		runtime.LockOSThread()
		defer runtime.UnlockOSThread()
		defer close(finished)
		mod, _, _ := k32.NewProc("GetModuleHandleW").Call(0)
		cb := syscall.NewCallback(func(h uintptr, m uint32, w, l uintptr) uintptr {
			if m == 0x111 && w&0xffff == 4101 {
				clicks.Add(1)
				return 0
			}
			if m == 0x8058 {
				create.Call(0, ptr(u("BUTTON")), ptr(u("Voice input")), 0x50000000, 10, 55, 125, 30, h, 4103, mod, 0)
				return 0
			}
			if m == 0x10 {
				dest.Call(h)
				return 0
			}
			if m == 2 {
				u32.NewProc("PostQuitMessage").Call(0)
				return 0
			}
			r, _, _ := def.Call(h, uintptr(m), w, l)
			return r
		})
		cls := wc{Proc: cb, Inst: mod, Name: u(class)}
		cls.Size = uint32(unsafe.Sizeof(cls))
		if v, _, _ := u32.NewProc("RegisterClassExW").Call(uintptr(unsafe.Pointer(&cls))); v == 0 {
			ready <- 0
			return
		}
		h, _, _ := create.Call(0x08000080, ptr(u(class)), ptr(u("duolinks isolated UIA fixture")), 0x90c80000, 50, 50, 290, 150, 0, 0, mod, 0)
		if h == 0 {
			ready <- 0
			return
		}
		b, _, _ := create.Call(0, ptr(u("BUTTON")), ptr(u("Voice input")), 0x50010000, 10, 10, 125, 30, h, 4101, mod, 0)
		create.Call(0, ptr(u("BUTTON")), ptr(u("Send")), 0x50000000, 145, 10, 110, 30, h, 4102, mod, 0)
		if b == 0 {
			dest.Call(h)
			ready <- 0
			return
		}
		show.Call(h, 4)
		u32.NewProc("UpdateWindow").Call(h)
		ready <- h
		var msg0 msg
		for {
			v, _, _ := u32.NewProc("GetMessageW").Call(uintptr(unsafe.Pointer(&msg0)), 0, 0, 0)
			if int32(v) <= 0 {
				break
			}
			u32.NewProc("TranslateMessage").Call(uintptr(unsafe.Pointer(&msg0)))
			u32.NewProc("DispatchMessageW").Call(uintptr(unsafe.Pointer(&msg0)))
		}
	}()
	var h uintptr
	select {
	case h = <-ready:
	case <-time.After(3 * time.Second):
		t.Fatal("fixture window timeout")
	}
	if h == 0 {
		t.Fatal("fixture unavailable")
	}
	defer func() {
		u32.NewProc("PostMessageW").Call(h, 0x10, 0, 0)
		select {
		case <-finished:
		case <-time.After(2 * time.Second):
		}
	}()
	runtime.LockOSThread()
	defer runtime.UnlockOSThread()
	hr, _, _ := ole32.NewProc("CoInitializeEx").Call(0, 0)
	if !hrok(hr) {
		t.Fatal("COM")
	}
	defer ole32.NewProc("CoUninitialize").Call()
	var ui uintptr
	cls := syscall.GUID{Data1: 0xff48dba4, Data2: 0x60ef, Data3: 0x4201, Data4: [8]byte{0xaa, 0x87, 0x54, 0x10, 0x3e, 0xef, 0x59, 0x4e}}
	iid := syscall.GUID{Data1: 0x30cbe57d, Data2: 0xd9d0, Data3: 0x452a, Data4: [8]byte{0xab, 0x13, 0x7a, 0xc5, 0xac, 0x48, 0x25, 0xee}}
	hr, _, _ = ole32.NewProc("CoCreateInstance").Call(uintptr(unsafe.Pointer(&cls)), 0, 1, uintptr(unsafe.Pointer(&iid)), uintptr(unsafe.Pointer(&ui)))
	if !hrok(hr) || ui == 0 {
		t.Fatal("UIA")
	}
	defer comCall(ui, 2)
	if winPID(h) != uint32(os.Getpid()) || windowClass(h) != class {
		t.Fatal("not owned")
	}
	el, e := findVoiceButton(ui, h, uint32(os.Getpid()), time.Now().Add(4*time.Second), nil)
	if e != nil {
		t.Fatal(e)
	}
	defer comCall(el, 2)
	if uiaName(el) != "Voice input" || !safeVoiceElement(el, uint32(os.Getpid())) || winPID(h) != uint32(os.Getpid()) {
		t.Fatal("wrong synthetic control")
	}
	// Query only the exact IUIAutomationInvokePattern and invoke solely our own
	// synthetic control; no real mic, no search, no keyboard, no foreground switch.
	inv, e := voiceInvokePattern(el)
	if e != nil {
		t.Fatal(e)
	}
	defer comCall(inv, 2)
	if winPID(h) != uint32(os.Getpid()) || windowClass(h) != class || !hrok(comCall(inv, 3)) {
		t.Fatal("synthetic invoke failed")
	}
	for i := 0; i < 30 && clicks.Load() == 0; i++ {
		time.Sleep(50 * time.Millisecond)
	}
	if clicks.Load() != 1 {
		t.Fatal("synthetic callback missing")
	}
	u32.NewProc("PostMessageW").Call(h, 0x8058, 0, 0)
	time.Sleep(150 * time.Millisecond)
	if x, e := findVoiceButton(ui, h, uint32(os.Getpid()), time.Now().Add(3*time.Second), nil); e == nil {
		comCall(x, 2)
		t.Fatal("ambiguous voice buttons accepted")
	}
	t.Log("Unique real UIA synthetic button invoked once; duplicate rejected; no user app input.")
}
