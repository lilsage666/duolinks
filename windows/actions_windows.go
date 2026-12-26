//go:build windows && amd64

package main

import (
	"encoding/json"
	"errors"
	"os"
	"os/exec"
	"path/filepath"
	"strings"
	"syscall"
	"unsafe"
)

type launchConfig struct {
	Path, ID string
	Label    string `json:"Label,omitempty"`
}

func defaultActions() []Action {
	return []Action{{"key-enter", "确认 Enter", "key", "enter", "", ""}, {"key-up", "向上", "key", "up", "", ""}, {"key-down", "向下", "key", "down", "", ""}, {"key-tab", "Tab", "key", "tab", "", ""}, {"key-escape", "取消 Esc", "key", "escape", "", ""}, {"key-stop", "停止 Ctrl+C", "key", "ctrl_c", "", ""}, {"mouse-left", "鼠标左键", "mouse", "left", "", ""}, {"mouse-right", "鼠标右键", "mouse", "right", "", ""}, {"mouse-middle", "鼠标中键", "mouse", "middle", "", ""}}
}
func actionFile() string {
	d, _ := os.UserConfigDir()
	return filepath.Join(d, "DeskLink", "action.json")
}
func acceptableExe(p string) bool {
	if !filepath.IsAbs(p) || strings.HasPrefix(p, "\\\\") || !strings.EqualFold(filepath.Ext(p), ".exe") {
		return false
	}
	name := strings.ToLower(filepath.Base(p))
	for _, bad := range []string{"cmd.exe", "powershell.exe", "pwsh.exe", "wscript.exe", "cscript.exe", "mshta.exe", "rundll32.exe", "regsvr32.exe", "reg.exe", "schtasks.exe", "msiexec.exe", "certutil.exe", "curl.exe", "bitsadmin.exe", "python.exe", "pythonw.exe", "node.exe", "bash.exe", "wsl.exe", "wt.exe"} {
		if name == bad {
			return false
		}
	}
	if strings.Contains(p[2:], ":") || strings.ContainsAny(p, "\r\n") {
		return false
	}
	s, e := os.Stat(p)
	return e == nil && s.Mode().IsRegular()
}
func workbenchFile() string {
	d, _ := os.UserConfigDir()
	return filepath.Join(d, "DeskLink", "workbench-v10.json")
}
func loadActions() {
	actions := defaultActions()
	cfg := []launchConfig{}
	if b, e := os.ReadFile(workbenchFile()); e == nil {
		_ = json.Unmarshal(b, &cfg)
	} else if os.IsNotExist(e) {
		if b, e := os.ReadFile(actionFile()); e == nil {
			var c launchConfig
			if json.Unmarshal(b, &c) == nil {
				cfg = append(cfg, c)
			}
		}
	}
	seen := map[string]bool{}
	paths := map[string]bool{}
	for _, c := range cfg {
		if len(actions) >= 41 {
			break
		}
		p := strings.ToLower(filepath.Clean(c.Path))
		if len(c.ID) < 16 || !bounded(c.ID, 80) || seen[c.ID] || paths[p] || !acceptableExe(c.Path) {
			continue
		}
		seen[c.ID] = true
		paths[p] = true
		label := cleanCatalogName(c.Label)
		if label == "" || strings.EqualFold(label, filepath.Base(c.Path)) {
			label = launchFriendlyName(c.Path)
		}
		if label == "" {
			label = "应用"
		}
		if r := []rune(label); len(r) > 37 {
			label = string(r[:36]) + "…"
		}
		actions = append(actions, Action{ID: c.ID, Label: "打开 " + label, Kind: "launch", Value: c.Path, DisplayName: label})
	}
	app.mu.Lock()
	app.actions = actions
	app.mu.Unlock()
	// Extract only registered, validated executable resources, off the UI thread.
	go func() {
		for _, v := range actions {
			if v.Kind == "launch" {
				refreshLaunchIcon(v.ID, v.Value)
			}
		}
	}()
}

// Persistence called under App.mu by both catalogue and legacy manual UI.
// Existing action IDs and order are retained; old files without labels migrate.
func saveLaunchActions(actions []Action) error {
	cfg := []launchConfig{}
	for _, act := range actions {
		if act.Kind == "launch" {
			cfg = append(cfg, launchConfig{Path: act.Value, ID: act.ID, Label: launchSavedName(act)})
		}
	}
	return writeLocalJSON("workbench-v10.json", cfg)
}
func editLaunch(id string, dir int, remove bool) error {
	app.mu.Lock()
	defer app.mu.Unlock()
	list := append([]Action{}, app.actions...)
	indices := []int{}
	at := -1
	for i, v := range list {
		if v.Kind == "launch" {
			if v.ID == id {
				at = len(indices)
			}
			indices = append(indices, i)
		}
	}
	if at < 0 {
		return errors.New("程序不存在")
	}
	i := indices[at]
	if remove {
		list = append(list[:i], list[i+1:]...)
	} else if dir == -1 || dir == 1 {
		j := at + dir
		if j < 0 || j >= len(indices) {
			return nil
		}
		list[i], list[indices[j]] = list[indices[j]], list[i]
	} else {
		return errors.New("无效排序")
	}
	if e := saveLaunchActions(list); e != nil {
		return e
	}
	app.actions = list
	return nil
}
func selectExe() {
	windir := os.Getenv("SystemRoot")
	cmd := exec.Command(filepath.Join(windir, "System32", "WindowsPowerShell", "v1.0", "powershell.exe"), "-NoProfile", "-STA", "-Command", "Add-Type -AssemblyName System.Windows.Forms; $f=New-Object System.Windows.Forms.OpenFileDialog; $f.Filter='Windows executable (*.exe)|*.exe'; if($f.ShowDialog() -eq 'OK'){[Console]::OutputEncoding=[Text.Encoding]::UTF8; [Console]::WriteLine($f.FileName)}")
	cmd.SysProcAttr = &syscall.SysProcAttr{HideWindow: true}
	b, e := cmd.Output()
	p := strings.TrimSpace(string(b))
	if e != nil || p == "" {
		return
	}
	app.mu.Lock()
	act, _, e := app.registerLaunchLocked(p, launchFriendlyName(p))
	app.mu.Unlock()
	if e != nil {
		box(e.Error())
		return
	}
	value(34, "启动动作："+strings.TrimPrefix(act.Label, "打开 "))
	tip = "已添加应用"

}
func dispatchAction(h uintptr, a Action) error {
	switch a.Kind {
	case "launch":
		p, e := verifiedLaunchPath(a.Value)
		if e != nil {
			return errors.New("配置的程序已不可用")
		}
		cmd := exec.Command(p)
		cmd.Dir = filepath.Dir(p)
		if e := cmd.Start(); e != nil {
			return errors.New("无法打开指定程序")
		}
		go cmd.Wait()
		return nil
	case "key":
		return keyTo(h, a.Value)
	case "mouse":
		if focused(h) == 0 {
			return errors.New("目标不在前台")
		}
		var p point
		r, _, _ := u32.NewProc("GetCursorPos").Call(uintptr(unsafe.Pointer(&p)))
		if r == 0 {
			return errors.New("无法读取鼠标位置")
		}
		packed := uintptr(uint64(uint32(p.X)) | uint64(uint32(p.Y))<<32)
		at, _, _ := u32.NewProc("WindowFromPoint").Call(packed)
		root, _, _ := u32.NewProc("GetAncestor").Call(at, 2)
		if root != h || focused(h) == 0 {
			return errors.New("鼠标不在绑定窗口内")
		}
		var flags uint32
		switch a.Value {
		case "left":
			flags = 2
		case "right":
			flags = 8
		case "middle":
			flags = 32
		default:
			return errors.New("unknown mouse action")
		}
		u32.NewProc("mouse_event").Call(uintptr(flags), 0, 0, 0, 0)
		u32.NewProc("mouse_event").Call(uintptr(flags<<1), 0, 0, 0, 0)
		return nil
	}
	return errors.New("unknown action")
}
