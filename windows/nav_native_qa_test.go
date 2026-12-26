//go:build windows && amd64 && qafocus

package main

import (
	"os"
	"strconv"
	"testing"
	"time"
	"unsafe"
)

func TestV17NativeArrowIsolated(t *testing.T) {
	expectPID, _ := strconv.Atoi(os.Getenv("DUO_QA_PID"))
	if expectPID == 0 {
		t.Fatal("explicit own synthetic test window required")
	}
	startFocusHooks()
	defer stopFocusHooks()
	time.Sleep(350 * time.Millisecond)
	target, ok := captureForeground()
	if !ok || target.PID != uint32(expectPID) {
		t.Fatal("owned test field unavailable; no input sent")
	}
	if os.Getenv("DUO_QA_MODE") != "normal" {
		t.Fatal("normal synthetic mode required")
	}
	getSel := func() (uint32, uint32) {
		var a, b uint32
		u32.NewProc("SendMessageW").Call(target.Focus, 0xB0, uintptr(unsafe.Pointer(&a)), uintptr(unsafe.Pointer(&b)))
		return a, b
	}
	a, b := getSel()
	if a != b || a < 6 || a > 10 {
		t.Fatalf("unexpected synthetic initial selection %d %d; no input sent", a, b)
	}
	app, s := fixture(t)
	app.remote = true
	app.actionEnabled = true
	app.followForeground = true
	app.sessionFn = sessionCanOperate
	app.foregroundFn = func() (ForegroundTarget, bool) {
		v, ok := captureForeground()
		return v, ok && v.PID == uint32(expectPID) && v.HWND == target.HWND && v.Focus == target.Focus
	}
	app.followActionFn = followAction
	app.actions = []Action{{"key-up", "向上", "key", "up", "", ""}, {"key-down", "向下", "key", "down", "", ""}}
	c, m := req(t, s, app.token, "POST", "/v5/workbench/run", "application/json", []byte(`{"ids":["key-up"],"trigger":"tap"}`))
	if c != 200 {
		t.Fatal(c, m)
	}
	time.Sleep(200 * time.Millisecond)
	u, v := getSel()
	if u != v || u >= a {
		t.Fatal("up did not move synthetic caret", u, v, a)
	}
	time.Sleep(200 * time.Millisecond)
	c, m = req(t, s, app.token, "POST", "/v5/workbench/run", "application/json", []byte(`{"ids":["key-down"],"trigger":"tap"}`))
	if c != 200 {
		t.Fatal(c, m)
	}
	time.Sleep(200 * time.Millisecond)
	d, e := getSel()
	if d != e || d != a {
		t.Fatal("down did not return synthetic caret", d, e, a)
	}
	t.Logf("synthetic isolated multiline selection indices only: %d -> %d -> %d; HTTP fixed arrows delivered once", a, u, d)
}
