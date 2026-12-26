package main

import (
	"fmt"
	"image"
	imgcolor "image/color"
	"image/png"
	"os"
	"path/filepath"
	"strings"
	"testing"
	"time"
)

func TestV16ScreenshotExplicitTapAndForeground(t *testing.T) {
	a, s := fixture(t)
	a.sessionFn = func() bool { return true }
	f := ForegroundTarget{42, 24, 123, 99, "text-input", 9, "Editor"}
	safe := true
	changed := false
	reads := 0
	captures := []string{}
	a.foregroundFn = func() (ForegroundTarget, bool) {
		out := f
		if changed {
			reads++
			out.Generation += uint64(reads)
		}
		return out, safe
	}
	a.screenshotFn = func(t ForegroundTarget, mode string) (string, error) {
		if !sameForeground(t, f) {
			return "", fmt.Errorf("wrong target")
		}
		captures = append(captures, mode)
		return "duolinks-" + mode + "-example.png", nil
	}
	call := func(body string, want int) map[string]any {
		t.Helper()
		a.lastAction = time.Time{}
		c, m := req(t, s, a.token, "POST", "/v5/workbench/run", "application/json", []byte(body))
		if c != want {
			t.Fatal(body, c, want, m)
		}
		return m
	}
	call(`{"ids":["sys.screenshot_window"],"trigger":"tap"}`, 403)
	a.sysEnabled = true
	call(`{"ids":["sys.screenshot_window"]}`, 400)
	call(`{"ids":["sys.screenshot_window"],"trigger":"gesture"}`, 400)
	call(`{"ids":["sys.screenshot_full","sys.win"],"trigger":"tap"}`, 400)
	call(`{"ids":["sys.screenshot"],"trigger":"gesture"}`, 400)
	a.sessionFn = func() bool { return false }
	call(`{"ids":["sys.screenshot_full"],"trigger":"tap"}`, 409)
	a.sessionFn = func() bool { return true }
	a.cal.Active = true
	call(`{"ids":["sys.screenshot_full"],"trigger":"tap"}`, 409)
	a.cal.Active = false
	safe = false
	call(`{"ids":["sys.screenshot_full"],"trigger":"tap"}`, 409)
	safe = true
	changed = true
	call(`{"ids":["sys.screenshot_full"],"trigger":"tap"}`, 409)
	changed = false
	if len(captures) != 0 {
		t.Fatal(captures)
	}
	code, m := req(t, s, a.token, "GET", "/v5/workbench", "", nil)
	if code != 200 || !strings.Contains(fmt.Sprint(m), "sys.screenshot_window") || !strings.Contains(fmt.Sprint(m), "sys.screenshot_full") {
		t.Fatal(code, m)
	}
	m = call(`{"ids":["sys.screenshot_window"],"trigger":"tap"}`, 200)
	if m["fileName"] != "duolinks-window-example.png" {
		t.Fatal(m)
	}
	m = call(`{"ids":["sys.screenshot_full"],"trigger":"tap"}`, 200)
	if m["fileName"] != "duolinks-full-example.png" {
		t.Fatal(m)
	}
	c, _ := req(t, s, a.token, "POST", "/v5/workbench/run", "application/json", []byte(`{"ids":["sys.screenshot_full"],"trigger":"tap"}`))
	if c != 429 {
		t.Fatal(c)
	}
	if fmt.Sprint(captures) != "[window full]" {
		t.Fatal(captures)
	}
}
func TestV16SyntheticPNGUniqueness(t *testing.T) {
	dir := t.TempDir()
	img := image.NewRGBA(image.Rect(0, 0, 72, 48))
	for y := 0; y < 48; y++ {
		for x := 0; x < 72; x++ {
			img.SetRGBA(x, y, imgcolor.RGBA{uint8(x * 3), uint8(y * 5), 170, 255})
		}
	}
	now := time.Unix(1770000000, 123000000)
	n1, e := saveScreenshotPNG(dir, "window", img, now)
	if e != nil {
		t.Fatal(e)
	}
	n2, e := saveScreenshotPNG(dir, "window", img, now)
	if e != nil || n1 == n2 {
		t.Fatal(n1, n2, e)
	}
	for _, n := range []string{n1, n2} {
		f, e := os.Open(filepath.Join(dir, n))
		if e != nil {
			t.Fatal(e)
		}
		out, e := png.Decode(f)
		f.Close()
		if e != nil || out.Bounds() != img.Bounds() || out.At(17, 29) != img.At(17, 29) {
			t.Fatal(n, e)
		}
	}
}
