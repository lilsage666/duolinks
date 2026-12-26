//go:build windows && amd64

package main

import (
	"bytes"
	"context"
	"encoding/base64"
	"encoding/binary"
	"encoding/json"
	"errors"
	"image"
	"image/png"
	"io"
	"os"
	"os/exec"
	"path/filepath"
	"strings"
	"syscall"
	"time"
	"unsafe"
)

// No user-controlled script/arguments. Reads only Start Menu shortcut
// properties, Start registration, App Paths, and selected uninstall metadata.
// Does not follow directory reparse points or invoke/resolve shell shortcuts.
const installedAppsScript = `
$ErrorActionPreference='SilentlyContinue'
[Console]::OutputEncoding=[System.Text.Encoding]::UTF8
$rows=New-Object System.Collections.Generic.List[Object]
function Add-Row($label,$target,$source){
 if($rows.Count -ge 1200 -or [string]::IsNullOrWhiteSpace($label)){return}
 $label=[string]$label;$target=[string]$target
 if($label.Length -gt 150 -or $target.Length -gt 1024){return}
 $rows.Add([pscustomobject]@{Label=$label; Target=$target; Source=$source})
}
function LocalRoot($p){
 if($p -notmatch '^[A-Za-z]:\\'){return $false}
 try{
  $drive=[System.IO.Path]::GetPathRoot($p)
  $d=New-Object System.IO.DriveInfo($drive)
  if($d.DriveType -ne [System.IO.DriveType]::Fixed -and $d.DriveType -ne [System.IO.DriveType]::Removable){return $false}
  $walk=$drive
  foreach($part in ($p.Substring($drive.Length).Split([char]92))){
   if([string]::IsNullOrWhiteSpace($part) -or $part -eq '.' -or $part -eq '..'){return $false}
   $walk=[IO.Path]::Combine($walk,$part);$entry=Get-Item -LiteralPath $walk -Force -ErrorAction Stop
   if(($entry.Attributes -band [IO.FileAttributes]::ReparsePoint) -ne 0){return $false}
  }
  return $true
 }catch{return $false}
}
try{
 $shell=New-Object -ComObject WScript.Shell
 $dirs=New-Object 'System.Collections.Generic.Queue[string]'
 foreach($root in @([Environment]::GetFolderPath('Programs'),[Environment]::GetFolderPath('CommonPrograms'))){
  if((LocalRoot $root) -and (Test-Path -LiteralPath $root -PathType Container)){ $dirs.Enqueue($root) }
 }
 $dirCount=0;$linkCount=0
 while($dirs.Count -gt 0 -and $dirCount -lt 500 -and $linkCount -lt 1600){
  $dir=$dirs.Dequeue();$dirCount++
  foreach($item in @(Get-ChildItem -LiteralPath $dir -Force -ErrorAction SilentlyContinue|Select-Object -First 500)){
   if(($item.Attributes -band [IO.FileAttributes]::ReparsePoint) -ne 0){continue}
   if($item.PSIsContainer){if($dirs.Count -lt 500){$dirs.Enqueue($item.FullName)};continue}
   if($item.Extension -ine '.lnk' -or $linkCount -ge 1600){continue};$linkCount++
   try{
    $shortcut=$shell.CreateShortcut($item.FullName)
    $target=[string]$shortcut.TargetPath
    if(-not [string]::IsNullOrWhiteSpace([string]$shortcut.Arguments)){$target=''}
    Add-Row $item.BaseName $target 'shortcut'
   }catch{}
  }
 }
}catch{}
try{
 foreach($entry in @(Get-StartApps -ErrorAction SilentlyContinue|Select-Object -First 400)){
  $target=[string]$entry.AppID
  if($target -notmatch '^[A-Za-z]:\\.*\.exe$'){$target=''}
  Add-Row ([string]$entry.Name) $target 'start'
 }
}catch{}
foreach($root in @('HKCU:\Software\Microsoft\Windows\CurrentVersion\App Paths','HKLM:\Software\Microsoft\Windows\CurrentVersion\App Paths','HKLM:\Software\WOW6432Node\Microsoft\Windows\CurrentVersion\App Paths')){
 foreach($entry in @(Get-ChildItem -LiteralPath $root -ErrorAction SilentlyContinue|Select-Object -First 240)){
  try{$target=[string]$entry.GetValue('');Add-Row ([IO.Path]::GetFileNameWithoutExtension($entry.PSChildName)) $target 'app-path'}catch{}
 }
}
foreach($root in @('HKCU:\Software\Microsoft\Windows\CurrentVersion\Uninstall','HKLM:\Software\Microsoft\Windows\CurrentVersion\Uninstall','HKLM:\Software\WOW6432Node\Microsoft\Windows\CurrentVersion\Uninstall')){
 foreach($entry in @(Get-ChildItem -LiteralPath $root -ErrorAction SilentlyContinue|Select-Object -First 220)){
  try{
   if($entry.GetValue('SystemComponent') -eq 1 -or -not [string]::IsNullOrWhiteSpace([string]$entry.GetValue('ParentKeyName')) -or -not [string]::IsNullOrWhiteSpace([string]$entry.GetValue('ReleaseType'))){continue}
   $label=[string]$entry.GetValue('DisplayName')
   # Display name only, never uninstaller commands/DisplayIcon.
   Add-Row $label '' 'installed'
  }catch{}
 }
}
ConvertTo-Json -InputObject @($rows.ToArray()) -Compress -Depth 3
`

type nativeInstalledRow struct{ Label, Target, Source string }
type limitedCatalogWriter struct {
	b   bytes.Buffer
	max int
}

func (w *limitedCatalogWriter) Write(p []byte) (int, error) {
	if len(p) > w.max-w.b.Len() {
		return 0, errors.New("catalogue output limit")
	}
	return w.b.Write(p)
}
func catalogSkipName(s string) bool {
	s = strings.ToLower(strings.TrimSpace(s))
	for _, bad := range []string{"uninstall", "unins0", "remove program", "install wizard", "setup wizard", "driver package", "driver installer", "redistributable", "visual c++ runtime", ".net runtime", ".net host", "windows sdk", "windows kit", "runtime library", "runtime package", "language pack", "security update", "hotfix", "update for", "device driver", "卸载", "驱动程序", "运行库", "语言包", "安装向导", "安全更新", "维护工具", "软件更新助手"} {
		if strings.Contains(s, bad) {
			return true
		}
	}
	for _, bad := range []string{"cmd", "powershell", "windows powershell", "pwsh", "regedit", "registry editor", "注册表编辑器", "command prompt", "命令提示符", "task scheduler", "任务计划程序", "msconfig", "system configuration", "计算机管理", "computer management", "device manager", "设备管理器", "visual studio installer", "python", "node.js", "wsl", "windows terminal", "terminal", "windows administrative tools", "windows tools", "控制面板", "control panel"} {
		if s == bad || strings.HasPrefix(s, bad+" (") || strings.HasPrefix(s, bad+" ") {
			return true
		}
	}
	return false
}
func safeNativeExeName(path string) bool {
	n := strings.ToLower(filepath.Base(path))
	if strings.HasPrefix(n, "unins") || strings.HasPrefix(n, "uninstall") || strings.HasPrefix(n, "setup") || strings.HasPrefix(n, "installer") || strings.HasSuffix(n, "uninstall.exe") {
		return false
	}
	for _, v := range []string{"msiexec.exe", "msconfig.exe", "mmc.exe", "regedit.exe", "control.exe", "taskschd.exe", "schtasks.exe", "taskmgr.exe", "diskpart.exe", "bcdedit.exe", "shutdown.exe", "runas.exe", "secedit.exe", "net.exe", "net1.exe", "netsh.exe", "sc.exe", "dism.exe", "sfc.exe", "pnputil.exe", "devcon.exe", "forfiles.exe", "msbuild.exe", "mshta.exe", "installutil.exe", "msdt.exe", "fodhelper.exe", "computerdefaults.exe", "eventvwr.exe", "conhost.exe", "dllhost.exe", "msmpeng.exe", "update.exe", "updater.exe", "crashpad_handler.exe", "go.exe", "java.exe", "javaw.exe", "dotnet.exe", "gcc.exe", "cl.exe", "cmake.exe", "ninja.exe", "git.exe", "ssh.exe", "ftp.exe", "iperf.exe", "vbc.exe", "csc.exe", "adb.exe", "fastboot.exe"} {
		if n == v {
			return false
		}
	}
	windir := strings.ToLower(filepath.Clean(os.Getenv("SystemRoot")))
	p := strings.ToLower(filepath.Clean(path))
	if windir != "" && windir != "." && strings.HasPrefix(p, windir+"\\") {
		switch n {
		case "explorer.exe", "notepad.exe", "mspaint.exe", "calc.exe", "snippingtool.exe", "write.exe":
			return true
		}
		return false
	}
	return true
}
func localOrdinaryPath(p string) bool {
	// Check each path component without following a directory reparse point;
	// deny mapped/network drives before any metadata read.
	if len(p) < 4 || p[1] != ':' || p[2] != '\\' || !((p[0] >= 'a' && p[0] <= 'z') || (p[0] >= 'A' && p[0] <= 'Z')) {
		return false
	}
	if strings.ContainsAny(p[3:], ":\r\n\x00\"") {
		return false
	}
	root := p[:3]
	rt, _, _ := k32.NewProc("GetDriveTypeW").Call(uintptr(unsafe.Pointer(u(root))))
	if rt != 2 && rt != 3 {
		return false
	}
	current := root
	for _, component := range strings.Split(p[3:], "\\") {
		if component == "" || component == "." || component == ".." {
			return false
		}
		current = filepath.Join(current, component)
		attr, _, _ := k32.NewProc("GetFileAttributesW").Call(uintptr(unsafe.Pointer(u(current))))
		if uint32(attr) == 0xffffffff || attr&0x400 != 0 {
			return false
		}
	}
	return true
}
func ordinaryPE(path string) bool {
	f, e := os.Open(path)
	if e != nil {
		return false
	}
	defer f.Close()
	var dos [64]byte
	if _, e = io.ReadFull(f, dos[:]); e != nil || dos[0] != 'M' || dos[1] != 'Z' {
		return false
	}
	off := int64(binary.LittleEndian.Uint32(dos[60:64]))
	if off < 64 || off > 1024*1024 {
		return false
	}
	var head [26]byte
	if _, e = f.ReadAt(head[:], off); e != nil || string(head[:4]) != "PE\x00\x00" {
		return false
	}
	flags := binary.LittleEndian.Uint16(head[22:24])
	magic := binary.LittleEndian.Uint16(head[24:26])
	return flags&0x2000 == 0 && (magic == 0x10b || magic == 0x20b)
}
func verifiedLaunchPath(raw string) (string, error) {
	if len(raw) < 4 || len(raw) > 1024 || strings.ContainsAny(raw, "\r\n\x00\"") || !filepath.IsAbs(raw) || strings.HasPrefix(raw, "\\\\") {
		return "", errors.New("invalid local executable")
	}
	p := filepath.Clean(raw)
	if !strings.EqualFold(filepath.Ext(p), ".exe") || !localOrdinaryPath(p) || !acceptableExe(p) || !safeNativeExeName(p) || !ordinaryPE(p) {
		return "", errors.New("unverified executable")
	}
	return p, nil
}

// Extract executable resource only, directly via Win32 ExtractIconEx;
// no ShellExecute, no icon path supplied by shortcut or registry.
func catalogIcon(path string) string {
	var icon uintptr
	lib := syscall.NewLazyDLL("shell32.dll")
	n, _, _ := lib.NewProc("ExtractIconExW").Call(uintptr(unsafe.Pointer(u(path))), 0, 0, uintptr(unsafe.Pointer(&icon)), 1)
	if n == 0 || uint32(n) == 0xffffffff || icon == 0 {
		return ""
	}
	defer u32.NewProc("DestroyIcon").Call(icon)
	dc, _, _ := g32.NewProc("CreateCompatibleDC").Call(0)
	if dc == 0 {
		return ""
	}
	defer g32.NewProc("DeleteDC").Call(dc)
	// BITMAPINFOHEADER with a top-down 32-bit BGRA DIB.
	var bi [40]byte
	binary.LittleEndian.PutUint32(bi[:4], 40)
	binary.LittleEndian.PutUint32(bi[4:8], 32)
	binary.LittleEndian.PutUint32(bi[8:12], uint32(0xffffffe0))
	binary.LittleEndian.PutUint16(bi[12:14], 1)
	binary.LittleEndian.PutUint16(bi[14:16], 32)
	var bits uintptr
	bmp, _, _ := g32.NewProc("CreateDIBSection").Call(dc, uintptr(unsafe.Pointer(&bi[0])), 0, uintptr(unsafe.Pointer(&bits)), 0, 0)
	if bmp == 0 || bits == 0 {
		return ""
	}
	defer g32.NewProc("DeleteObject").Call(bmp)
	old, _, _ := g32.NewProc("SelectObject").Call(dc, bmp)
	if old == 0 || old == ^uintptr(0) {
		return ""
	}
	defer g32.NewProc("SelectObject").Call(dc, old)
	pix := unsafe.Slice((*byte)(unsafe.Pointer(bits)), 32*32*4)
	for i := range pix {
		pix[i] = 0
	}
	if ok, _, _ := u32.NewProc("DrawIconEx").Call(dc, 0, 0, icon, 32, 32, 0, 0, 3); ok == 0 {
		return ""
	}
	img := image.NewNRGBA(image.Rect(0, 0, 32, 32))
	any := false
	for i := 3; i < len(pix); i += 4 {
		if pix[i] > 0 {
			any = true
			break
		}
	}
	if !any {
		return ""
	} // old masked icon: generic fallback rather than fake pixels
	for i := 0; i < len(pix); i += 4 {
		a := int(pix[i+3])
		img.Pix[i+3] = byte(a)
		if a == 0 {
			continue
		}
		// DIB is premultiplied; PNG NRGBA is straight alpha.
		cv := func(x byte) byte {
			v := int(x) * 255 / a
			if v > 255 {
				v = 255
			}
			return byte(v)
		}
		img.Pix[i] = cv(pix[i+2])
		img.Pix[i+1] = cv(pix[i+1])
		img.Pix[i+2] = cv(pix[i])
	}
	var b bytes.Buffer
	if png.Encode(&b, img) != nil {
		return ""
	}
	enc := base64.StdEncoding.EncodeToString(b.Bytes())
	if len(enc) > catalogMaxIcon {
		return ""
	}
	return enc
}
func enumerateInstalledApps(ctx context.Context) ([]installedApp, error) {
	root := os.Getenv("SystemRoot")
	if root == "" {
		return nil, errors.New("Windows unavailable")
	}
	ps := filepath.Join(root, "System32", "WindowsPowerShell", "v1.0", "powershell.exe")
	cmd := exec.CommandContext(ctx, ps, "-NoProfile", "-NonInteractive", "-STA", "-Command", installedAppsScript)
	cmd.SysProcAttr = &syscall.SysProcAttr{HideWindow: true}
	w := &limitedCatalogWriter{max: 2 * 1024 * 1024}
	cmd.Stdout = w
	cmd.Stderr = io.Discard
	if e := cmd.Run(); e != nil {
		return nil, errors.New("catalogue enumeration unavailable")
	}
	var native []nativeInstalledRow
	if e := json.Unmarshal(w.b.Bytes(), &native); e != nil {
		return nil, errors.New("catalogue enumeration invalid")
	}
	rows := []installedApp{}
	seen := map[string]bool{}
	icons := 0
	start := time.Now()
	for _, r := range native {
		if ctx.Err() != nil {
			return nil, ctx.Err()
		}
		if len(rows) >= catalogMaxRows {
			break
		}
		label := cleanCatalogName(r.Label)
		if label == "" || catalogSkipName(label) {
			continue
		}
		item := installedApp{Label: label}
		if r.Target != "" {
			if p, e := verifiedLaunchPath(r.Target); e == nil && !catalogSkipName(strings.TrimSuffix(filepath.Base(p), filepath.Ext(p))) {
				k := strings.ToLower(p)
				if seen[k] {
					continue
				}
				seen[k] = true
				item.Path = p
				// Bounded resource extraction; missing/unsupported icons use a generic mark.
				if icons < 160 && time.Since(start) < 8*time.Second {
					item.Icon = catalogIcon(p)
					icons++
				}
			} else if r.Source == "shortcut" || r.Source == "app-path" {
				continue
			}
		}
		// A StartApps/UWP or uninstall display-name-only item is shown but not runnable.
		rows = append(rows, item)
	}
	return rows, nil
}
func initAppCatalog() {
	app.catalog.Provider = enumerateInstalledApps
	app.catalog.Validate = verifiedLaunchPath
	app.catalog.Save = saveLaunchActions
	app.catalog.RefreshIcon = refreshLaunchIcon
}
