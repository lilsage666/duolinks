//go:build windows && amd64

package main

import (
	"errors"
	"image"
	"os"
	"os/exec"
	"path/filepath"
	"runtime"
	"syscall"
	"time"
	"unsafe"
)

type screenDIB struct {
	Size                         uint32
	Width, Height                int32
	Planes, BitCount             uint16
	Compression, SizeImage       uint32
	XPelsPerMeter, YPelsPerMeter int32
	ClrUsed, ClrImportant        uint32
}

func screenshotFolder() (string, error) {
	home, e := os.UserHomeDir()
	if e != nil || home == "" {
		return "", errors.New("找不到当前用户图片目录")
	}
	return filepath.Join(home, "Pictures", "duolinks Screenshots"), nil
}
func openScreenshotFolder() error {
	p, e := screenshotFolder()
	if e != nil {
		return e
	}
	if e = os.MkdirAll(p, 0700); e != nil {
		return errors.New("无法创建截图目录")
	}
	windir := os.Getenv("SystemRoot")
	if windir == "" {
		return errors.New("Windows目录不可用")
	}
	cmd := exec.Command(filepath.Join(windir, "explorer.exe"), p)
	if e = cmd.Start(); e != nil {
		return errors.New("无法打开截图文件夹")
	}
	go cmd.Wait()
	return nil
}

var dwmScreen = syscall.NewLazyDLL("dwmapi.dll")

func safeCaptureBounds(h uintptr, mode string) (image.Rectangle, error) {
	if h == 0 || !sessionCanOperate() {
		return image.Rectangle{}, errors.New("当前桌面不可截图")
	}
	if visible, _, _ := u32.NewProc("IsWindowVisible").Call(h); visible == 0 {
		return image.Rectangle{}, errors.New("前台窗口不可见")
	}
	if mini, _, _ := u32.NewProc("IsIconic").Call(h); mini != 0 {
		return image.Rectangle{}, errors.New("窗口已最小化")
	}
	// If available, respect explicit display affinity; never use PrintWindow,
	// off-screen surfaces, GPU/DRM workarounds, or background window rendering.
	var affinity uint32
	if q, _, _ := u32.NewProc("GetWindowDisplayAffinity").Call(h, uintptr(unsafe.Pointer(&affinity))); q != 0 && affinity != 0 {
		return image.Rectangle{}, errors.New("前台窗口限制截图")
	}
	var cloaked uint32
	if q, _, _ := dwmScreen.NewProc("DwmGetWindowAttribute").Call(h, 14, uintptr(unsafe.Pointer(&cloaked)), 4); int32(q) >= 0 && cloaked != 0 {
		return image.Rectangle{}, errors.New("前台窗口不在当前桌面")
	}
	mon, _, _ := u32.NewProc("MonitorFromWindow").Call(h, 0)
	if mon == 0 {
		return image.Rectangle{}, errors.New("无法确认当前显示器")
	}
	mi := monitorInfo{Size: uint32(unsafe.Sizeof(monitorInfo{}))}
	if q, _, _ := u32.NewProc("GetMonitorInfoW").Call(mon, uintptr(unsafe.Pointer(&mi))); q == 0 {
		return image.Rectangle{}, errors.New("读取显示器边界失败")
	}
	m := image.Rect(int(mi.Monitor[0]), int(mi.Monitor[1]), int(mi.Monitor[2]), int(mi.Monitor[3]))
	if mode == "full" {
		return m, nil
	}
	if mode != "window" {
		return image.Rectangle{}, errors.New("无效截图类型")
	}
	var r rect
	q, _, _ := dwmScreen.NewProc("DwmGetWindowAttribute").Call(h, 9, uintptr(unsafe.Pointer(&r)), unsafe.Sizeof(r))
	if int32(q) < 0 {
		if q, _, _ = u32.NewProc("GetWindowRect").Call(h, uintptr(unsafe.Pointer(&r))); q == 0 {
			return image.Rectangle{}, errors.New("读取窗口边界失败")
		}
	}
	// Clip to the ONE active monitor; capture desktop composition only, so any
	// covered part never reveals the underlying app.
	b := image.Rect(int(r.L), int(r.T), int(r.R), int(r.B)).Intersect(m)
	if b.Empty() {
		return image.Rectangle{}, errors.New("窗口在显示器中没有可见区域")
	}
	return b, nil
}
func readCompositedPixels(b image.Rectangle) (*image.RGBA, error) {
	w, h := b.Dx(), b.Dy()
	if w < 1 || h < 1 || w > 16384 || h > 16384 || int64(w)*int64(h) > 64_000_000 {
		return nil, errors.New("截图区域无效或过大")
	}
	dc, _, _ := u32.NewProc("GetDC").Call(0)
	if dc == 0 {
		return nil, errors.New("无法读取可见桌面")
	}
	defer u32.NewProc("ReleaseDC").Call(0, dc)
	mem, _, _ := g32.NewProc("CreateCompatibleDC").Call(dc)
	if mem == 0 {
		return nil, errors.New("无法创建截图画布")
	}
	defer g32.NewProc("DeleteDC").Call(mem)
	info := screenDIB{Size: 40, Width: int32(w), Height: -int32(h), Planes: 1, BitCount: 32}
	var bits uintptr
	dib, _, _ := g32.NewProc("CreateDIBSection").Call(dc, uintptr(unsafe.Pointer(&info)), 0, uintptr(unsafe.Pointer(&bits)), 0, 0)
	if dib == 0 || bits == 0 {
		return nil, errors.New("无法创建截图位图")
	}
	defer g32.NewProc("DeleteObject").Call(dib)
	old, _, _ := g32.NewProc("SelectObject").Call(mem, dib)
	if old == 0 || old == ^uintptr(0) {
		return nil, errors.New("无法选择截图位图")
	}
	defer g32.NewProc("SelectObject").Call(mem, old)
	// Read only composited, currently visible monitor pixels. CAPTUREBLT includes
	// visible layered windows rather than exposing underlying hidden regions.
	q, _, _ := g32.NewProc("BitBlt").Call(mem, 0, 0, uintptr(w), uintptr(h), dc, uintptr(int64(b.Min.X)), uintptr(int64(b.Min.Y)), 0x40CC0020)
	if q == 0 {
		return nil, errors.New("Windows截屏失败或内容受保护")
	}
	g32.NewProc("GdiFlush").Call()
	raw := unsafe.Slice((*byte)(unsafe.Pointer(bits)), w*h*4)
	out := image.NewRGBA(image.Rect(0, 0, w, h))
	nonblack := false
	for i := 0; i < len(raw); i += 4 {
		out.Pix[i] = raw[i+2]
		out.Pix[i+1] = raw[i+1]
		out.Pix[i+2] = raw[i]
		out.Pix[i+3] = 255
		if raw[i] != 0 || raw[i+1] != 0 || raw[i+2] != 0 {
			nonblack = true
		}
	}
	if !nonblack {
		return nil, errors.New("截图为全黑画面，可能受保护或屏幕本身为黑色")
	}
	return out, nil
}
func captureVisibleScreenshot(t ForegroundTarget, mode string) (string, error) {
	runtime.LockOSThread()
	defer runtime.UnlockOSThread()
	// Per-monitor DPI awareness on capture thread only; never change system DPI.
	proc := u32.NewProc("SetThreadDpiAwarenessContext")
	if e := proc.Find(); e == nil {
		old, _, _ := proc.Call(^uintptr(3))
		if old != 0 {
			defer proc.Call(old)
		}
	}
	if h := ambientHwnd.Load(); h != 0 {
		if q, _, _ := u32.NewProc("IsWindowVisible").Call(h); q != 0 {
			return "", errors.New("氛围屏尚未关闭")
		}
	}
	if !repeatForeground(t) {
		return "", errors.New("安全焦点已变化")
	}
	b, e := safeCaptureBounds(t.HWND, mode)
	if e != nil {
		return "", e
	}
	dwmScreen.NewProc("DwmFlush").Call()
	if !repeatForeground(t) {
		return "", errors.New("前台或焦点已改变")
	}
	img, e := readCompositedPixels(b)
	if e != nil {
		return "", e
	}
	if !repeatForeground(t) {
		return "", errors.New("截图期间前台改变，未保存")
	}
	b2, e := safeCaptureBounds(t.HWND, mode)
	if e != nil || b2 != b {
		return "", errors.New("截图期间窗口或显示器位置改变，未保存")
	}
	dir, e := screenshotFolder()
	if e != nil {
		return "", e
	}
	return saveScreenshotPNG(dir, mode, img, time.Now())
}
