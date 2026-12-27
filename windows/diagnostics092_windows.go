//go:build windows && amd64

package main

import (
	"context"
	"encoding/json"
	"errors"
	"fmt"
	"os"
	"os/exec"
	"path/filepath"
	"strings"
	"syscall"
	"time"
	"unsafe"
)

type diagGPU092 struct{ Family, Version string }
type diagMonitor092 struct{ Instance, Manufacturer, Model string }
type diagInventory092 struct {
	WinVersion, Build string
	GPU               []diagGPU092
	Monitors          []diagMonitor092
}

// Read only the selected WMI fields. SerialNumberID, computer/user name, paths,
// installed app inventory and other private system metadata are never queried.
const diagInventoryScript092 = `
$ErrorActionPreference='Stop'
[Console]::OutputEncoding=[System.Text.UTF8Encoding]::new($false)
$os=$null;try{$os=Get-CimInstance Win32_OperatingSystem -Property Version,BuildNumber}catch{}
$gpu=@();try{$gpu=@(Get-CimInstance Win32_VideoController -Property AdapterCompatibility,DriverVersion|Select-Object -First 8|ForEach-Object{[pscustomobject]@{Family=$_.AdapterCompatibility;Version=$_.DriverVersion}})}catch{}
$mon=@();try{$mon=@(Get-CimInstance -Namespace root/WMI -ClassName WmiMonitorID -Property Active,InstanceName,ManufacturerName,UserFriendlyName|Where-Object {$_.Active}|Select-Object -First 16|ForEach-Object{[pscustomobject]@{Instance=$_.InstanceName;Manufacturer=(-join ($_.ManufacturerName|Where-Object {$_ -ne 0}|ForEach-Object {[char]$_}));Model=(-join ($_.UserFriendlyName|Where-Object {$_ -ne 0}|ForEach-Object {[char]$_}))}})}catch{}
[Console]::WriteLine((ConvertTo-Json -InputObject ([pscustomobject]@{WinVersion=$os.Version;Build=$os.BuildNumber;GPU=$gpu;Monitors=$mon}) -Depth 4 -Compress))
`

func inventory092() diagInventory092 {
	var out diagInventory092
	b, e := powershellLocal(diagInventoryScript092, nil)
	if e != nil || len(b) > 65536 {
		return out
	}
	if json.Unmarshal([]byte(strings.TrimPrefix(string(b), "\ufeff")), &out) != nil {
		return diagInventory092{}
	}
	return out
}
func hardwareModel092(s string) string {
	v := safeMonitorModel092(s)
	digit, alpha := false, false
	for _, c := range v {
		digit = digit || c >= '0' && c <= '9'
		alpha = alpha || c >= 'A' && c <= 'Z' || c >= 'a' && c <= 'z'
	}
	if digit && alpha {
		return v
	}
	return ""
}
func modelForPath092(p activeDisplay092, inventory diagInventory092) (string, string) {
	m := hardwareModel092(p.Model)
	maker := safeMonitorModel092(p.Manufacturer)
	key := canonicalPath092(p.Path, false)
	if len(maker) != 3 {
		maker = ""
	}
	// Prefer EDID monitor model only on the exact active device, never the
	// WMI instance name. No serial field is requested.
	for _, v := range inventory.Monitors {
		if key != "" && canonicalPath092(v.Instance, true) == key {
			if x := hardwareModel092(v.Model); x != "" {
				m = x
			}
			if x := safeMonitorModel092(v.Manufacturer); len(x) == 3 {
				maker = x
			}
			break
		}
	}
	if key != "" && (m == "" || strings.EqualFold(m, "Generic PnP Monitor")) {
		bits := strings.Split(key, "\\")
		if len(bits) > 1 {
			m = safeMonitorModel092(bits[1])
		}
	}
	if maker == "" {
		maker = "Unknown"
	}
	if m == "" {
		m = "Unknown"
	}
	return maker, m
}
func colorModeForPath092(p activeDisplay092) (string, string) {
	if !p.Available {
		return "Unknown", "unknown"
	}
	info := u32.NewProc("DisplayConfigGetDeviceInfo")
	adapter := configLUID{p.AdapterLow, p.AdapterHigh}
	modern := configAdvanced2{Header: configHeaderFor(15, unsafe.Sizeof(configAdvanced2{}), adapter, p.TargetID)}
	if r, _, _ := info.Call(uintptr(unsafe.Pointer(&modern))); r == 0 {
		if gammaSDRModern(modern.ActiveMode, modern.Flags, modern.Encoding, modern.Bits) == nil {
			return "SDR RGB", "supported"
		}
		if modern.ActiveMode == 2 {
			return "HDR active", "limited"
		}
		if modern.ActiveMode == 1 {
			return "Wide colour active", "limited"
		}
		return "Advanced colour or format unknown", "unknown"
	} else if r == 50 || r == 87 || r == 120 {
		legacy := configAdvanced{Header: configHeaderFor(9, unsafe.Sizeof(configAdvanced{}), adapter, p.TargetID)}
		if q, _, _ := info.Call(uintptr(unsafe.Pointer(&legacy))); q == 0 {
			if gammaSDRLegacy(legacy.Flags, legacy.Encoding, legacy.Bits) == nil {
				return "SDR RGB (legacy query)", "supported"
			}
			if legacy.Flags&6 != 0 {
				return "Advanced colour active or uncertain", "limited"
			}
		}
	}
	return "Unknown", "unknown"
}
func checkDisplays092(inv diagInventory092) []diagnosticRow092 {
	var rows []diagnosticRow092
	add := func(group, id, label, status, value, reason string) {
		rows = append(rows, makeDiagRow092(group, id, label, status, value, reason))
	}
	// Never block the GUI or contend with a calibration/ramp. A diagnostic can
	// be repeated when the existing hardware owner is done.
	if !displayHardware092.TryLock() {
		add("display", "hardware.busy", "显示器检测", "unknown", "Busy", "Another display operation is active. Try again.")
		return rows
	}
	defer displayHardware092.Unlock()
	paths, e := activePaths092()
	if e != nil || len(paths) == 0 {
		add("display", "topology", "活动显示器", "unknown", "Unavailable", "Windows active topology could not be confirmed.")
		return rows
	}
	topoStatus := "supported"
	why := "Single active output"
	if len(paths) != 1 {
		topoStatus = "limited"
		why = "Multiple active outputs; hardware writes intentionally paused."
	} else if !paths[0].Available {
		topoStatus = "unknown"
		why = "Physical display identity could not be confirmed."
	}
	add("display", "topology", "活动显示器", topoStatus, fmt.Sprintf("%d active output(s)", len(paths)), why)
	// All native operations are reads; no hardware ownership is acquired.
	wmi, wmErr := readWMI092()
	filter := map[string]bool{}
	for i, p := range paths {
		if i >= 12 {
			break
		}
		if p.Available {
			filter[strings.ToUpper(p.Source)] = true
		}
	}
	survey := surveyDDCFor092(filter)
	defer survey.close()
	for i, p := range paths {
		if i >= 12 {
			add("display", "additional.outputs", "其他显示器", "limited", "Additional outputs omitted", "Snapshot bounded to 12 per-display rows.")
			break
		}
		key := fmt.Sprintf("display.%d", i+1)
		maker, model := modelForPath092(p, inv)
		status := "supported"
		if !p.Available {
			status = "unknown"
		}
		add("display", key, "显示器型号", status, fmt.Sprintf("%d: %s %s", i+1, maker, model), connector092(p.Technology))
		color, colorStatus := colorModeForPath092(p)
		add("warmth", key+".colour", "色彩模式", colorStatus, color, "Hardware colour adjustment requires confirmed single-output SDR RGB.")
		if internalTech092(p.Technology) {
			v, why := matchWMI092(p, wmi)
			if wmErr != nil {
				add("brightness", key+".wmi", "WMI 背光", "unknown", "Read unavailable", "WMI provider unavailable or timed out.")
			} else if v == nil {
				add("brightness", key+".wmi", "WMI 背光", "unsupported", "Not confirmed", why)
			} else if why != "" {
				add("brightness", key+".wmi", "WMI 背光", "limited", "Readable", why)
			} else if _, ok := chooseWMILevel092(20, v.Levels); !ok {
				add("brightness", key+".wmi", "WMI 背光", "limited", "Readable", "Safe control levels are not confirmed.")
			} else {
				add("brightness", key+".wmi", "WMI 背光", status, fmt.Sprintf("Readable, %d levels", len(v.Levels)), "Standard WMI method is present; no write was tested.")
			}
		} else {
			add("brightness", key+".wmi", "WMI 背光", "limited", "Not selected", "Only confirmed internal displays use WMI control.")
		}
		o := survey.observed[strings.ToUpper(p.Source)]
		ds := "unsupported"
		dv := "Not readable"
		dr := "No verified DDC brightness reply."
		if o.Valid > 0 {
			ds = "limited"
			dv = "Readable"
			dr = "Physical handle or capability cannot be confirmed for writes."
			if o.CapsBrightness == 1 && o.Physical == 1 && o.Valid == 1 && externalTech092(p.Technology) {
				ds = "supported"
				dr = "DDC brightness capability and range confirmed; no write was tested."
			}
		}
		if o.Code != 0 && o.Valid == 0 {
			dr = fmt.Sprintf("Windows read error %d.", o.Code)
		}
		if o.InvalidRange {
			dr = "Driver returned an invalid brightness range."
		}
		if internalTech092(p.Technology) && o.Valid > 0 {
			ds = "limited"
			dr = "Internal panel: WMI is the preferred route; DDC will not be used for control."
		}
		add("brightness", key+".ddc", "DDC/CI 背光", ds, dv, dr)
		route := "Not selected"
		routeStatus := "unsupported"
		reason := "No verified standard control route."
		if len(paths) != 1 {
			routeStatus = "limited"
			reason = "Multiple active outputs; no automatic or manual hardware writes."
		} else if p.Available && internalTech092(p.Technology) && wmErr == nil {
			v, w := matchWMI092(p, wmi)
			if v != nil && w == "" {
				if _, ok := chooseWMILevel092(20, v.Levels); ok {
					route = "WMI"
					routeStatus = "supported"
					reason = "Verified active internal display."
				}
			}
		} else if p.Available && externalTech092(p.Technology) && o.Valid == 1 && o.CapsBrightness == 1 && o.Physical == 1 {
			route = "DDC/CI"
			routeStatus = "supported"
			reason = "Verified external physical display."
		}
		if routeStatus == "supported" && currentDisplayFault092() != "" {
			faulted := false
			if route == "WMI" {
				v, w := matchWMI092(p, wmi)
				faulted = v != nil && w == "" && "WMI:"+v.Instance == currentDisplayFault092()
			}
			if route == "DDC/CI" {
				faulted = privateDDCID092(p, 0) == currentDisplayFault092()
			}
			if faulted {
				routeStatus = "limited"
				reason = "Previous write was refused or result unknown. Control paused until service restart; no retry during diagnostics."
				if f := displayFault092.Load(); f != nil && f.Pending {
					reason = "Write acknowledged; waiting for exact readback from the same monitor. No repeated write; restart service only if unresolved."
				}
			}
		}
		add("brightness", key+".route", "调光路由", routeStatus, route, reason)
	}
	// Recheck topology before returning. Mixed hot-plug results do not claim
	// supported writes; the control path independently validates every request.
	again, e := activePaths092()
	stable := e == nil && len(again) == len(paths)
	if stable {
		for i := range paths {
			if !sameDisplay092(paths[i], again[i]) {
				stable = false
				break
			}
		}
	}
	if !stable {
		for i := range rows {
			if rows[i].Status == "supported" {
				rows[i].Status = "unknown"
				rows[i].Reason = "Topology changed during the read-only probe."
			}
		}
		add("display", "topology.changed", "拓扑变化", "unknown", "Changed", "Repeat diagnostics when the display layout is stable.")
		return rows
	}
	if len(paths) == 1 && paths[0].Available && (internalTech092(paths[0].Technology) || externalTech092(paths[0].Technology)) {
		if _, e := nativeGammaQuery(); e == nil {
			add("warmth", "gamma.ramp", "Gamma 曲线", "supported", "Readable", "GDI gamma capability and ramp are readable; no write was tested.")
		} else {
			recordDiagEvent092("color_query_unavailable", time.Now())
			add("warmth", "gamma.ramp", "Gamma 曲线", "limited", "Unavailable", "The active SDR/GDI ramp or colour ownership could not be confirmed.")
		}
	} else {
		add("warmth", "gamma.ramp", "Gamma 曲线", "limited", "Not queried", "Multiple, virtual or unknown outputs are not supported for GDI gamma.")
	}
	return rows
}
func runtimeDiagnostics092() []diagnosticRow092 {
	var rows []diagnosticRow092
	add := func(group, id, label, status, value, reason string) {
		rows = append(rows, makeDiagRow092(group, id, label, status, value, reason))
	}
	if app == nil {
		return rows
	}
	app.mu.Lock()
	alive := app.alive
	d := app.multi91
	active, discovery, legacy := false, false, false
	n := 0
	var g GrantBits
	if d != nil {
		n = len(d.Devices)
		legacy = !d.LegacyOff && d.find91(legacy91) >= 0
		if d.activeAddress != nil {
			active = alive && d.activeAddress() != ""
		}
		if d.discoveryReady != nil {
			discovery = active && d.discoveryReady()
		}
		g = app.selectedGrants91Locked()
	}
	statsOn := app.stats.status(alive).Enabled
	warmStatus := app.warmth.status(app.alive && app.manualPermission)
	auto := app.auto
	away := app.presence.Config.Enabled
	remote := app.remote
	catalog := app.catalog.Provider != nil
	recover := app.recovery
	speech := app.statusVoiceReady()
	app.mu.Unlock()
	switch {
	case active:
		add("network", "tls", "安全连接", "supported", "TLS active", "Pinned device identity; trusted LAN listener.")
	case alive:
		add("network", "tls", "安全连接", "limited", "Waiting or unavailable", "Selected adapter or TLS listener is not available.")
	default:
		add("network", "tls", "安全连接", "unknown", "Stopped", "Local service is not running.")
	}
	if discovery {
		add("network", "discovery", "局域网发现", "supported", "Available", "Same selected adapter; discovery is not authentication.")
	} else if active {
		add("network", "discovery", "局域网发现", "limited", "Manual address fallback", "TLS remains available; discovery port or adapter unavailable.")
	} else {
		add("network", "discovery", "局域网发现", "unknown", "Not active", "No running secure listener.")
	}
	add("network", "legacy", "旧版连接", boolStatus092(legacy), boolOn092(legacy), "Legacy pairing authorization is separate.")
	add("network", "paired", "已配对设备", "supported", fmt.Sprintf("%d of 2", n), "No device names or identifiers included.")
	for _, r := range []struct {
		id, label string
		on        bool
	}{{"brightness", "调光授权", g.Brightness}, {"remote", "遥控授权", g.Remote}, {"actions", "按键授权", g.Actions}, {"system", "系统操作授权", g.System}, {"launch", "启动应用授权", g.Launch}, {"catalog", "应用目录授权", g.Catalog}, {"stats", "统计查看授权", g.Stats}} {
		add("permissions", r.id, r.label, boolStatus092(r.on), boolOn092(r.on), "Selected device only; no credential values.")
	}
	add("features", "statistics", "本机统计", boolStatus092(statsOn), boolOn092(statsOn), "No usage amounts or history collected.")
	add("features", "auto", "自动亮度", boolStatus092(auto), boolOn092(auto), "Setting only; hardware capability checked separately.")
	add("features", "away", "离席模式", boolStatus092(away), boolOn092(away), "Setting only.")
	add("features", "workbench", "工作台遥控", boolStatus092(remote), boolOn092(remote), "Authorization status only.")
	add("features", "catalog", "应用目录", boolStatus092(catalog), boolOn092(catalog), "No application names or paths collected.")
	add("features", "speech", "本地语音", boolStatus092(speech), boolOn092(speech), "Model readiness only; no audio or text collected.")
	if recover {
		add("features", "recovery", "校准恢复", "limited", "Recovery pending", "No test writes during diagnosis.")
	}
	if strings.Contains(warmStatus.Reason, "外部") || strings.Contains(warmStatus.Reason, "其他软件修改") {
		add("warmth", "ownership", "色彩控制冲突", "limited", "External colour change detected", "Do not overwrite other colour control software.")
	} else if warmStatus.ResumePending {
		add("warmth", "ownership", "色彩控制冲突", "limited", "Resume pending", "Warmth remains paused until the user confirms.")
	}
	return rows
}
func boolStatus092(b bool) string {
	if b {
		return "supported"
	}
	return "limited"
}
func boolOn092(b bool) string {
	if b {
		return "Enabled / available"
	}
	return "Disabled / unavailable"
}
func startNativeDiagnostics092() {
	if !startDiagnostics092() {
		return
	}
	go func() {
		rows := []diagnosticRow092{}
		inv := inventory092()
		version := safeDriverVersion092(inv.WinVersion)
		build := safeDriverVersion092(inv.Build)
		st := "supported"
		if version == "Unknown" || build == "Unknown" {
			st = "unknown"
		}
		rows = append(rows, makeDiagRow092("system", "windows", "Windows 版本", st, version, "Build "+build), makeDiagRow092("system", "version", "软件版本", "supported", "duolinks v0.91.2", "Windows amd64"))
		if len(inv.GPU) == 0 {
			rows = append(rows, makeDiagRow092("system", "driver", "图形驱动", "unknown", "Unavailable", "Driver information not returned."))
		} else {
			seen := map[string]bool{}
			for i, g := range inv.GPU {
				if i >= 8 {
					break
				}
				name, ver := driverFamily092(g.Family), safeDriverVersion092(g.Version)
				k := name + " " + ver
				if seen[k] {
					continue
				}
				seen[k] = true
				rows = append(rows, makeDiagRow092("system", fmt.Sprintf("driver.%d", i+1), "图形驱动", "supported", name, ver))
			}
		}
		rows = append(rows, checkDisplays092(inv)...)
		rows = append(rows, runtimeDiagnostics092()...)
		completeDiagnostics092(rows, true, time.Now())
	}()
}

func copyDiagnosticReport092() {
	report, ok := beginDiagnosticExport092()
	if !ok {
		return
	}
	if qaReadOnly {
		completeDiagnosticExport092(false, "只读测试模式")
		return
	}
	if err := copyText092(report); err != nil {
		completeDiagnosticExport092(false, "无法复制诊断日志")
		return
	}
	completeDiagnosticExport092(false, "")
}
func copyText092(s string) error {
	if !safeDiagReport092(s) {
		return errors.New("Invalid report")
	}
	text, e := syscall.UTF16FromString(s)
	if e != nil {
		return e
	}
	open, _, _ := u32.NewProc("OpenClipboard").Call(hwnd)
	if open == 0 {
		return errors.New("Clipboard unavailable")
	}
	defer u32.NewProc("CloseClipboard").Call()
	h, _, _ := k32.NewProc("GlobalAlloc").Call(2, uintptr(len(text))*2)
	if h == 0 {
		return errors.New("Clipboard allocation failed")
	}
	keep := false
	defer func() {
		if !keep {
			k32.NewProc("GlobalFree").Call(h)
		}
	}()
	address, _, _ := k32.NewProc("GlobalLock").Call(h)
	if address == 0 {
		return errors.New("Clipboard lock failed")
	}
	copy(unsafe.Slice((*uint16)(unsafe.Pointer(address)), len(text)), text)
	k32.NewProc("GlobalUnlock").Call(h)
	if r, _, _ := u32.NewProc("EmptyClipboard").Call(); r == 0 {
		return errors.New("Clipboard unavailable")
	}
	if r, _, _ := u32.NewProc("SetClipboardData").Call(13, h); r == 0 {
		return errors.New("Clipboard unavailable")
	}
	keep = true
	return nil
}
func saveDiagnosticReport092() {
	report, ok := beginDiagnosticExport092()
	if !ok {
		return
	}
	if qaReadOnly {
		completeDiagnosticExport092(false, "只读测试模式")
		return
	}
	go func() {
		saved, err := saveTextDiagnostic092(report)
		if err != nil {
			completeDiagnosticExport092(false, "无法保存日志，请选择新的本机文件")
			return
		}
		completeDiagnosticExport092(saved, "")
	}()
}
func saveTextDiagnostic092(report string) (bool, error) {
	if !safeDiagReport092(report) {
		return false, errors.New("Invalid report")
	}
	windir := os.Getenv("SystemRoot")
	if windir == "" {
		return false, errors.New("Windows unavailable")
	}
	ctx, cancel := context.WithTimeout(context.Background(), 2*time.Minute)
	defer cancel()
	script := "$ErrorActionPreference='Stop'; Add-Type -AssemblyName System.Windows.Forms; $f=New-Object System.Windows.Forms.SaveFileDialog; $f.Filter='Diagnostic text (*.txt)|*.txt';$f.DefaultExt='txt';$f.AddExtension=$true;$f.OverwritePrompt=$true;$f.FileName='duolinks-diagnostic-'+(Get-Date -Format 'yyyyMMdd-HHmmss')+'.txt';if($f.ShowDialog() -eq 'OK'){[Console]::OutputEncoding=[System.Text.Encoding]::UTF8;[Console]::WriteLine($f.FileName)}"
	cmd := exec.CommandContext(ctx, filepath.Join(windir, "System32", "WindowsPowerShell", "v1.0", "powershell.exe"), "-NoProfile", "-STA", "-Command", script)
	cmd.SysProcAttr = &syscall.SysProcAttr{HideWindow: true}
	b, e := cmd.Output()
	if e != nil || len(b) > 4096 {
		return false, errors.New("Save dialog unavailable")
	}
	path := strings.TrimSpace(strings.TrimPrefix(string(b), "\ufeff"))
	if path == "" {
		return false, nil
	}
	if !filepath.IsAbs(path) || strings.HasPrefix(path, `\\`) || !strings.EqualFold(filepath.Ext(path), ".txt") {
		return false, errors.New("Local text file required")
	}
	dir, e := filepath.EvalSymlinks(filepath.Dir(path))
	if e != nil || !filepath.IsAbs(dir) || strings.HasPrefix(dir, `\\`) {
		return false, errors.New("Local directory required")
	}
	vol := filepath.VolumeName(dir)
	if len(vol) != 2 || vol[1] != ':' {
		return false, errors.New("Local volume required")
	}
	drive, _, _ := k32.NewProc("GetDriveTypeW").Call(uintptr(unsafe.Pointer(syscall.StringToUTF16Ptr(vol + "\\"))))
	if drive != 2 && drive != 3 && drive != 6 {
		return false, errors.New("Local volume required")
	}
	// Do not overwrite an existing file, even if a path was selected twice.
	dest := filepath.Join(dir, filepath.Base(path))
	f, e := os.OpenFile(dest, os.O_WRONLY|os.O_CREATE|os.O_EXCL, 0600)
	if e != nil {
		return false, e
	}
	if _, e = f.WriteString(report); e == nil {
		e = f.Sync()
	}
	c := f.Close()
	if e == nil {
		e = c
	}
	if e != nil {
		_ = os.Remove(dest)
		return false, e
	}
	return true, nil
}
