package main

import (
	"errors"
	"fmt"
	"image"
	"image/png"
	"os"
	"path/filepath"
	"strings"
	"time"
)

func hasScreenshot(ids []string) bool {
	for _, id := range ids {
		if id == "sys.screenshot_window" || id == "sys.screenshot_full" {
			return true
		}
	}
	return false
}
func (a *App) runScreenshot(tok string, ids []string, trigger string, local bool) (int, string, error) {
	if len(ids) != 1 || !hasScreenshot(ids) || trigger != "tap" {
		return 400, "", errors.New("截图只能单次主动点击")
	}
	// Check actual local permission and safe input desktop before removing overlay.
	a.mu.Lock()
	if !local && (!a.alive || a.token != tok || !a.sysEnabled) {
		a.mu.Unlock()
		return 403, "", errors.New("未授予系统快捷操作权限")
	}
	if a.cal.Active || a.recovery || a.sessionFn == nil || !a.sessionFn() || a.foregroundFn == nil || a.screenshotFn == nil {
		a.mu.Unlock()
		return 409, "", errors.New("当前桌面无法安全截图")
	}
	if time.Since(a.lastAction) < time.Second {
		a.mu.Unlock()
		return 429, "", errors.New("截图操作过快")
	}
	target, ok := a.foregroundFn()
	if !ok || !target.valid() {
		a.mu.Unlock()
		return 409, "", errors.New("无法确认安全截图目标；切换至目标应用后触发截图")
	}
	a.lastAction = time.Now()
	a.mu.Unlock()
	a.dismissPresence(true)
	a.mu.Lock()
	defer a.mu.Unlock()
	if !local && (!a.alive || a.token != tok || !a.sysEnabled) {
		return 403, "", errors.New("未授予系统快捷操作权限")
	}
	if a.cal.Active || a.recovery || a.presence.Active || a.presence.Recovery != nil || !a.sessionFn() {
		return 409, "", errors.New("氛围屏或背光恢复处理中；暂不可截图")
	}
	now, ok := a.foregroundFn()
	if !ok || !sameForeground(target, now) {
		return 409, "", errors.New("前台应用或输入焦点已改变；需重新触发截图")
	}
	mode := "window"
	if ids[0] == "sys.screenshot_full" {
		mode = "full"
	}
	name, e := a.screenshotFn(target, mode)
	if e != nil {
		return 409, "", e
	}
	// Never expose paths or arbitrary app titles.
	if name == "" || filepath.Base(name) != name || strings.ContainsAny(name, "/\\\r\n") || !strings.HasSuffix(name, ".png") {
		return 409, "", errors.New("截图保存状态异常")
	}
	return 200, name, nil
}
func saveScreenshotPNG(dir, mode string, img image.Image, now time.Time) (string, error) {
	if img == nil || (mode != "window" && mode != "full") {
		return "", errors.New("无效截图")
	}
	if e := os.MkdirAll(dir, 0700); e != nil {
		return "", errors.New("无法创建本机截图目录")
	}
	stamp := now.Format("20060102-150405.000")
	for i := 0; i < 100; i++ {
		name := fmt.Sprintf("duolinks-%s-%s-%02d.png", mode, stamp, i)
		path := filepath.Join(dir, name)
		f, e := os.OpenFile(path, os.O_WRONLY|os.O_CREATE|os.O_EXCL, 0600)
		if os.IsExist(e) {
			continue
		}
		if e != nil {
			return "", errors.New("无法保存本机截图")
		}
		e = png.Encode(f, img)
		closeErr := f.Close()
		if e != nil || closeErr != nil {
			_ = os.Remove(path)
			return "", errors.New("截图编码或保存失败")
		}
		return name, nil
	}
	return "", errors.New("截图文件名冲突；保存失败")
}
