//go:build windows && amd64

package main

import (
	"encoding/base64"
	"errors"
	"io"
	"os"
	"os/exec"
	"path/filepath"
	"strings"
	"syscall"
	"unsafe"
)

var backgroundMode = "dynamic"
var backgroundForceMotion bool
var backgroundSilkMotion = true
var wallpaperLocalBase64 string
var wallRevision uint64
var sentWallRevision uint64

func wallPath() string { return filepath.Join(lightDir, "app-wallpaper-v34.jpg") }
func initWallpaper() {
	var mode string
	_ = loadLocalJSON("app-background-force-motion-v35.json", &backgroundForceMotion)
	_ = loadLocalJSON("app-background-silk-motion-v91.json", &backgroundSilkMotion)
	if loadLocalJSON("app-background-v34.json", &mode) {
		backgroundMode, backgroundSilkMotion = resolveBackground91(mode, backgroundSilkMotion)
	}
	if f, e := os.Open(wallPath()); e == nil {
		b, re := io.ReadAll(io.LimitReader(f, wallpaperMaxOutput+1))
		_ = f.Close()
		if re == nil && validStoredWallpaper(b) {
			wallpaperLocalBase64 = base64.StdEncoding.EncodeToString(b)
			wallRevision++
		}
	}
	if backgroundMode == "wallpaper" && wallpaperLocalBase64 == "" {
		backgroundMode = silkMode(backgroundSilkMotion)
	}
}
func setBackgroundMode(mode string) error {
	if qaReadOnly {
		return errors.New("只读测试模式")
	}
	if mode != "silk" && !validBackgroundMode(mode) {
		return errors.New("无效背景模式")
	}
	mode, motion := resolveBackground91(mode, backgroundSilkMotion)
	if mode == "wallpaper" && wallpaperLocalBase64 == "" {
		return errors.New("未选择本机壁纸")
	}
	if mode == "wallpaper" {
		// Remember the user's last silk-motion choice before entering wallpaper.
		// While silk is selected, its existing mode file remains authoritative.
		if e := writeLocalJSON("app-background-silk-motion-v91.json", motion); e != nil {
			return e
		}
	}
	if e := writeLocalJSON("app-background-v34.json", mode); e != nil {
		return e
	}
	backgroundMode = mode
	backgroundSilkMotion = motion
	return nil
}
func chooseWallpaper() error {
	if qaReadOnly {
		return errors.New("只读测试模式")
	}
	windir := os.Getenv("SystemRoot")
	if windir == "" {
		return errors.New("Windows不可用")
	}
	cmd := exec.Command(filepath.Join(windir, "System32", "WindowsPowerShell", "v1.0", "powershell.exe"), "-NoProfile", "-STA", "-Command", "Add-Type -AssemblyName System.Windows.Forms; $f=New-Object System.Windows.Forms.OpenFileDialog; $f.Filter='Images (*.jpg;*.jpeg;*.png)|*.jpg;*.jpeg;*.png'; if($f.ShowDialog() -eq 'OK'){[Console]::OutputEncoding=[Text.Encoding]::UTF8;[Console]::WriteLine($f.FileName)}")
	cmd.SysProcAttr = &syscall.SysProcAttr{HideWindow: true}
	b, e := cmd.Output()
	if e != nil {
		return errors.New("无法打开本机图片选择器")
	}
	path := strings.TrimSpace(string(b))
	if path == "" {
		return nil
	}
	if !filepath.IsAbs(path) || strings.HasPrefix(path, "\\\\") {
		return errors.New("需选择本机图片")
	}
	resolved, e := filepath.EvalSymlinks(path)
	if e != nil || !filepath.IsAbs(resolved) || strings.HasPrefix(resolved, "\\\\") {
		return errors.New("需选择本机图片")
	}
	vol := filepath.VolumeName(resolved)
	if len(vol) != 2 || vol[1] != ':' {
		return errors.New("仅支持本机磁盘图片")
	}
	drive, _, _ := k32.NewProc("GetDriveTypeW").Call(uintptr(unsafe.Pointer(syscall.StringToUTF16Ptr(vol + "\\"))))
	if drive == 0 || drive == 1 || drive == 4 {
		return errors.New("仅支持本机磁盘图片")
	}
	f, e := os.Open(resolved)
	if e != nil {
		return errors.New("无法读取图片")
	}
	defer f.Close()
	st, e := f.Stat()
	if e != nil || !st.Mode().IsRegular() || st.Size() > wallpaperMaxBytes {
		return errors.New("图片不超过25 MB")
	}
	raw, e := io.ReadAll(io.LimitReader(f, wallpaperMaxBytes+1))
	if e != nil {
		return errors.New("无法读取图片")
	}
	out, e := prepareWallpaper(raw)
	if e != nil {
		return e
	}
	if e = writeImageAtomic(wallPath(), out); e != nil {
		return errors.New("无法保存本机壁纸副本")
	}
	wallpaperLocalBase64 = base64.StdEncoding.EncodeToString(out)
	wallRevision++
	return setBackgroundMode("wallpaper")
}

func setBackgroundForceMotion(enabled bool) error {
	if qaReadOnly {
		return errors.New("只读测试模式")
	}
	if e := writeLocalJSON("app-background-force-motion-v35.json", enabled); e != nil {
		return e
	}
	backgroundForceMotion = enabled
	return nil
}
