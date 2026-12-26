//go:build windows && amd64

package main

import (
	"bytes"
	_ "embed"
	"encoding/base64"
	"errors"
	"image"
	imgcolor "image/color"
	"image/jpeg"
	_ "image/png"
	"io"
	"os"
	"os/exec"
	"path/filepath"
	"runtime"
	"strings"
	"sync"
	"sync/atomic"
	"syscall"
	"time"
	"unsafe"
)

//go:embed ambient/ambient-moonline.jpg
var ambientMoon []byte

//go:embed ambient/ambient-prism.jpg
var ambientPrism []byte

//go:embed ambient/ambient-dusk.jpg
var ambientDusk []byte

//go:embed ambient/ambient-moonline-thumb.jpg
var ambientMoonThumb []byte

//go:embed ambient/ambient-prism-thumb.jpg
var ambientPrismThumb []byte

//go:embed ambient/ambient-dusk-thumb.jpg
var ambientDuskThumb []byte

type lastInputInfo struct{ Size, Time uint32 }

func pcIdle() (time.Duration, bool) {
	x := lastInputInfo{Size: 8}
	r, _, _ := u32.NewProc("GetLastInputInfo").Call(uintptr(unsafe.Pointer(&x)))
	if r == 0 {
		return 0, false
	}
	tick, _, _ := k32.NewProc("GetTickCount64").Call()
	ms := uint32(tick) - x.Time
	if ms > 86400000 {
		ms = 86400000
	}
	return time.Duration(ms) * time.Millisecond, true
}

var customThumbBase64 string

func customAmbientPath() string { return filepath.Join(lightDir, "ambient-custom-v12.jpg") }
func customThumbPath() string   { return filepath.Join(lightDir, "ambient-custom-thumb-v12.jpg") }
func ambientData(name string) ([]byte, error) {
	switch name {
	case "moonline":
		return ambientMoon, nil
	case "prism":
		return ambientPrism, nil
	case "dusk":
		return ambientDusk, nil
	case "custom":
		return os.ReadFile(customAmbientPath())
	}
	return nil, errors.New("未知背景")
}
func writeImageAtomic(path string, data []byte) error {
	if e := os.MkdirAll(filepath.Dir(path), 0700); e != nil {
		return e
	}
	f, e := os.CreateTemp(filepath.Dir(path), "ambient-*.tmp")
	if e != nil {
		return e
	}
	defer os.Remove(f.Name())
	if _, e = f.Write(data); e != nil {
		_ = f.Close()
		return e
	}
	if e = f.Close(); e != nil {
		return e
	}
	return os.Rename(f.Name(), path)
}
func scaledImage(src image.Image, w, h int) *image.RGBA {
	out := image.NewRGBA(image.Rect(0, 0, w, h))
	b := src.Bounds()
	for y := 0; y < h; y++ {
		for x := 0; x < w; x++ {
			out.Set(x, y, src.At(b.Min.X+x*b.Dx()/w, b.Min.Y+y*b.Dy()/h))
		}
	}
	return out
}
func chooseAmbientImage() error {
	windir := os.Getenv("SystemRoot")
	cmd := exec.Command(filepath.Join(windir, "System32", "WindowsPowerShell", "v1.0", "powershell.exe"), "-NoProfile", "-STA", "-Command", "Add-Type -AssemblyName System.Windows.Forms; $f=New-Object System.Windows.Forms.OpenFileDialog; $f.Filter='Images (*.jpg;*.jpeg;*.png)|*.jpg;*.jpeg;*.png'; if($f.ShowDialog() -eq 'OK'){[Console]::OutputEncoding=[Text.Encoding]::UTF8;[Console]::WriteLine($f.FileName)}")
	cmd.SysProcAttr = &syscall.SysProcAttr{HideWindow: true}
	b, e := cmd.Output()
	p := strings.TrimSpace(string(b))
	if e != nil {
		return errors.New("无法打开图片选择器")
	}
	if p == "" {
		return nil
	}
	if !filepath.IsAbs(p) || strings.HasPrefix(p, "\\\\") {
		return errors.New("需选择本机图片")
	}
	file, e := os.Open(p)
	if e != nil {
		return errors.New("无法读取图片")
	}
	defer file.Close()
	raw, e := io.ReadAll(io.LimitReader(file, 25*1024*1024+1))
	if e != nil || len(raw) > 25*1024*1024 {
		return errors.New("图片不超过25 MB")
	}
	cfg, _, e := image.DecodeConfig(bytes.NewReader(raw))
	if e != nil || cfg.Width < 1 || cfg.Height < 1 || cfg.Width > 8192 || cfg.Height > 8192 || int64(cfg.Width)*int64(cfg.Height) > 24_000_000 {
		return errors.New("图片尺寸超出限制")
	}
	img, _, e := image.Decode(bytes.NewReader(raw))
	if e != nil {
		return errors.New("图片格式无法读取")
	}
	w, h := cfg.Width, cfg.Height
	if w > 1920 || h > 1920 {
		if w > h {
			h = h * 1920 / w
			w = 1920
		} else {
			w = w * 1920 / h
			h = 1920
		}
		if w < 1 {
			w = 1
		}
		if h < 1 {
			h = 1
		}
	}
	norm := scaledImage(img, w, h)
	var a, t bytes.Buffer
	if e = jpeg.Encode(&a, norm, &jpeg.Options{Quality: 88}); e != nil {
		return e
	}
	tw := 320
	th := h * tw / w
	if th > 220 {
		th = 220
	}
	if th < 1 {
		th = 1
	}
	if e = jpeg.Encode(&t, scaledImage(norm, tw, th), &jpeg.Options{Quality: 80}); e != nil {
		return e
	}
	if e = writeImageAtomic(customAmbientPath(), a.Bytes()); e != nil {
		return e
	}
	if e = writeImageAtomic(customThumbPath(), t.Bytes()); e != nil {
		return e
	}
	customThumbBase64 = base64.StdEncoding.EncodeToString(t.Bytes())
	app.mu.Lock()
	c := app.presence.Config
	app.mu.Unlock()
	c.Background = "custom"
	return app.configurePresence(c)
}
func initPresencePrefs() {
	if b, e := os.ReadFile(customThumbPath()); e == nil && len(b) < 300000 {
		customThumbBase64 = base64.StdEncoding.EncodeToString(b)
	}
	var c PresenceConfig
	if loadLocalJSON("presence-v12.json", &c) && validPresenceConfig(c) {
		if c.Background == "custom" {
			if _, e := os.Stat(customAmbientPath()); e != nil {
				c.Background = "moonline"
			}
		}
		app.presence.Config = c
	}
	var rec PresenceRecovery
	if loadLocalJSON("presence-recovery-v12.json", &rec) && rec.ID != "" && rec.Original >= 20 && rec.Original <= 100 && rec.LastDim >= 20 && rec.LastDim < rec.Original {
		app.presence.Recovery = &rec
	}
	app.savePresenceConfig = func(c PresenceConfig) error { return writeLocalJSON("presence-v12.json", c) }
	app.savePresenceRecovery = func(r *PresenceRecovery) error {
		if r == nil {
			e := os.Remove(filepath.Join(lightDir, "presence-recovery-v12.json"))
			if os.IsNotExist(e) {
				return nil
			}
			return e
		}
		return writeLocalJSON("presence-recovery-v12.json", r)
	}
	app.idleFn = pcIdle
	app.overlayFn = setAmbientOverlay
	if qaReadOnly {
		app.overlayFn = nil
		app.savePresenceRecovery = nil
		app.presence.Recovery = nil
	}
}
func startPresenceRuntime() func() {
	done := make(chan struct{})
	go func() {
		t := time.NewTicker(120 * time.Millisecond)
		defer t.Stop()
		app.adjust.Lock()
		app.presenceHardwareTick()
		app.adjust.Unlock()
		for {
			select {
			case <-done:
				return
			case <-t.C:
				app.presencePulse()
			}
		}
	}()
	return func() { close(done); app.dismissPresence(true); closeAmbientOverlay() }
}

const ambientWM = 0x8052

type overlayRequest struct {
	canceled atomic.Bool
	on       bool
	cfg      PresenceConfig
	reply    chan bool
}

var ambientOnce sync.Once
var ambientReady = make(chan struct{})
var ambientHwnd atomic.Uintptr
var ambientVisible atomic.Bool
var ambientReq = make(chan *overlayRequest, 1)
var overlayPixels []byte
var overlayW, overlayH int32
var overlayProc = syscall.NewCallback(ambientWndProc)

type dibHeader struct {
	Size                   uint32
	Width, Height          int32
	Planes, BitCount       uint16
	Compression, SizeImage uint32
	XPels, YPels           int32
	ClrUsed, ClrImportant  uint32
}

func decodeOverlay(bg string) error {
	data, e := ambientData(bg)
	if e != nil {
		return e
	}
	im, _, e := image.Decode(bytes.NewReader(data))
	if e != nil {
		return e
	}
	b := im.Bounds()
	w, h := b.Dx(), b.Dy()
	if w < 1 || h < 1 || int64(w)*int64(h) > 9_000_000 {
		return errors.New("背景尺寸无效")
	}
	pix := make([]byte, w*h*4)
	for y := 0; y < h; y++ {
		for x := 0; x < w; x++ {
			c := imgcolor.NRGBAModel.Convert(im.At(b.Min.X+x, b.Min.Y+y)).(imgcolor.NRGBA)
			i := (y*w + x) * 4
			pix[i] = c.B
			pix[i+1] = c.G
			pix[i+2] = c.R
			pix[i+3] = 255
		}
	}
	overlayPixels = pix
	overlayW = int32(w)
	overlayH = int32(h)
	return nil
}
func hideAmbient(h uintptr) { show.Call(h, 0); ambientVisible.Store(false) }
func drawAmbient(h uintptr) {
	var ps paintStruct
	dc, _, _ := u32.NewProc("BeginPaint").Call(h, uintptr(unsafe.Pointer(&ps)))
	defer u32.NewProc("EndPaint").Call(h, uintptr(unsafe.Pointer(&ps)))
	if dc == 0 || len(overlayPixels) == 0 {
		return
	}
	var cr rect
	u32.NewProc("GetClientRect").Call(h, uintptr(unsafe.Pointer(&cr)))
	w, hei := cr.R-cr.L, cr.B-cr.T
	if w <= 0 || hei <= 0 {
		return
	}
	sw, sh := overlayW, overlayH
	var x, y int32
	if int64(sw)*int64(hei) > int64(sh)*int64(w) {
		nw := int32(int64(sh) * int64(w) / int64(hei))
		x = (sw - nw) / 2
		sw = nw
	} else {
		nh := int32(int64(sw) * int64(hei) / int64(w))
		y = (sh - nh) / 2
		sh = nh
	}
	info := dibHeader{Size: 40, Width: overlayW, Height: -overlayH, Planes: 1, BitCount: 32}
	g32.NewProc("SetStretchBltMode").Call(dc, 4)
	g32.NewProc("StretchDIBits").Call(dc, 0, 0, uintptr(w), uintptr(hei), uintptr(x), uintptr(y), uintptr(sw), uintptr(sh), uintptr(unsafe.Pointer(&overlayPixels[0])), uintptr(unsafe.Pointer(&info)), 0, 0x00cc0020)
}
func ambientWndProc(h uintptr, m uint32, w, l uintptr) uintptr {
	switch m {
	case 0x84:
		return ^uintptr(0)
	case 0x21:
		return 3
	case 0x14:
		return 1
	case 0x0F:
		drawAmbient(h)
		return 0
	case 0x113:
		if ambientVisible.Load() {
			idle, ok := pcIdle()
			if !ok || idle < presenceDelay || !sessionCanOperate() {
				hideAmbient(h)
			}
		}
		return 0
	case ambientWM:
		select {
		case r := <-ambientReq:
			if r.canceled.Load() {
				r.reply <- false
				return 0
			}
			if !r.on {
				hideAmbient(h)
				r.reply <- true
				return 0
			}
			idle, ok := pcIdle()
			if !ok || idle < presenceDelay || !sessionCanOperate() || decodeOverlay(r.cfg.Background) != nil {
				r.reply <- false
				return 0
			}
			if r.canceled.Load() {
				r.reply <- false
				return 0
			}
			if app != nil {
				app.mu.Lock()
				valid := app.presenceCanShowLocked(app.clock(), idle, ok)
				app.mu.Unlock()
				if !valid {
					r.reply <- false
					return 0
				}
			}
			n, _, _ := u32.NewProc("SetLayeredWindowAttributes").Call(h, 0, uintptr(opacityByte(r.cfg.Opacity)), 2)
			if n == 0 {
				r.reply <- false
				return 0
			}
			width, _, _ := u32.NewProc("GetSystemMetrics").Call(0)
			height, _, _ := u32.NewProc("GetSystemMetrics").Call(1)
			if width == 0 || height == 0 {
				r.reply <- false
				return 0
			}
			n, _, _ = u32.NewProc("SetWindowPos").Call(h, ^uintptr(0), 0, 0, width, height, 0x10|0x40)
			if n == 0 {
				r.reply <- false
				return 0
			}
			show.Call(h, 4)
			ambientVisible.Store(true)
			if r.canceled.Load() {
				hideAmbient(h)
				r.reply <- false
				return 0
			}
			u32.NewProc("InvalidateRect").Call(h, 0, 1)
			r.reply <- true
		default:
		}
		return 0
	case 0x10:
		hideAmbient(h)
		dest.Call(h)
		return 0
	case 2:
		u32.NewProc("PostQuitMessage").Call(0)
		return 0
	}
	r, _, _ := def.Call(h, uintptr(m), w, l)
	return r
}
func ambientThread() {
	runtime.LockOSThread()
	defer runtime.UnlockOSThread()
	in, _, _ := k32.NewProc("GetModuleHandleW").Call(0)
	name := u("DuolinksAmbientV12")
	wcx := wc{Style: 3, Proc: overlayProc, Inst: in, Name: name}
	wcx.Size = uint32(unsafe.Sizeof(wcx))
	r, _, _ := u32.NewProc("RegisterClassExW").Call(uintptr(unsafe.Pointer(&wcx)))
	if r == 0 {
		close(ambientReady)
		return
	}
	// WS_EX_LAYERED|TRANSPARENT|NOACTIVATE|TOOLWINDOW|TOPMOST
	h, _, _ := create.Call(0x080800a8, ptr(name), ptr(u("duolinks ambient")), 0x80000000, 0, 0, 1, 1, 0, 0, in, 0)
	ambientHwnd.Store(h)
	close(ambientReady)
	if h == 0 {
		return
	}
	defer ambientHwnd.Store(0)
	u32.NewProc("SetTimer").Call(h, 1, 100, 0)
	var m msg
	for {
		r, _, _ := u32.NewProc("GetMessageW").Call(uintptr(unsafe.Pointer(&m)), 0, 0, 0)
		if int32(r) <= 0 {
			return
		}
		u32.NewProc("TranslateMessage").Call(uintptr(unsafe.Pointer(&m)))
		u32.NewProc("DispatchMessageW").Call(uintptr(unsafe.Pointer(&m)))
	}
}
func setAmbientOverlay(on bool, c PresenceConfig) bool {
	if !on && ambientHwnd.Load() == 0 {
		return true
	}
	ambientOnce.Do(func() { go ambientThread() })
	select {
	case <-ambientReady:
	case <-time.After(time.Second):
		return false
	}
	h := ambientHwnd.Load()
	if h == 0 {
		return false
	}
	r := &overlayRequest{on: on, cfg: c, reply: make(chan bool, 1)}
	select {
	case ambientReq <- r:
	case <-time.After(300 * time.Millisecond):
		return false
	}
	u32.NewProc("PostMessageW").Call(h, ambientWM, 0, 0)
	select {
	case ok := <-r.reply:
		return ok
	case <-time.After(2 * time.Second):
		r.canceled.Store(true)
		u32.NewProc("ShowWindowAsync").Call(h, 0)
		return false
	}
}
func closeAmbientOverlay() {
	if h := ambientHwnd.Load(); h != 0 {
		u32.NewProc("PostMessageW").Call(h, 0x10, 0, 0)
	}
}
