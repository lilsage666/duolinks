//go:build windows

package main

import (
	"encoding/binary"
	"errors"
	"os"
	"path/filepath"
	"strings"
	"syscall"
	"time"
	"unicode/utf16"
	"unsafe"
)

const runKeyPath = `Software\Microsoft\Windows\CurrentVersion\Run`
const approvedKeyPath = `Software\Microsoft\Windows\CurrentVersion\Explorer\StartupApproved\Run`

type registryStartup struct{}

func readRegistryValue(path, name string) ([]byte, uint32, bool, error) {
	var h syscall.Handle
	if e := syscall.RegOpenKeyEx(syscall.HKEY_CURRENT_USER, syscall.StringToUTF16Ptr(path), 0, syscall.KEY_QUERY_VALUE, &h); e != nil {
		if e == syscall.ERROR_FILE_NOT_FOUND {
			return nil, 0, false, nil
		}
		return nil, 0, false, e
	}
	defer syscall.RegCloseKey(h)
	b := make([]byte, 4096)
	n := uint32(len(b))
	var kind uint32
	e := syscall.RegQueryValueEx(h, syscall.StringToUTF16Ptr(name), nil, &kind, &b[0], &n)
	if e == syscall.ERROR_FILE_NOT_FOUND {
		return nil, 0, false, nil
	}
	if e != nil {
		return nil, 0, false, e
	}
	if n > uint32(len(b)) {
		return nil, 0, false, errors.New("注册表启动项过长")
	}
	return b[:n], kind, true, nil
}
func (registryStartup) Read() (string, bool, error) {
	b, kind, found, e := readRegistryValue(runKeyPath, startupValueName)
	if e != nil || !found {
		return "", found, e
	}
	if kind != 1 || len(b)%2 != 0 {
		return "", true, errors.New("现有duolinks启动项格式异常")
	}
	u := make([]uint16, len(b)/2)
	for i := range u {
		u[i] = binary.LittleEndian.Uint16(b[2*i:])
	}
	if len(u) > 0 && u[len(u)-1] == 0 {
		u = u[:len(u)-1]
	}
	return string(utf16.Decode(u)), true, nil
}
func openRunWrite() (syscall.Handle, error) {
	var h syscall.Handle
	e := syscall.RegOpenKeyEx(syscall.HKEY_CURRENT_USER, syscall.StringToUTF16Ptr(runKeyPath), 0, syscall.KEY_SET_VALUE, &h)
	return h, e
}

var advapiStartup = syscall.NewLazyDLL("advapi32.dll")

func (registryStartup) Write(command string) error {
	h, e := openRunWrite()
	if e != nil {
		return e
	}
	defer syscall.RegCloseKey(h)
	v, e := syscall.UTF16FromString(command)
	if e != nil {
		return e
	}
	rc, _, _ := advapiStartup.NewProc("RegSetValueExW").Call(uintptr(h), uintptr(unsafe.Pointer(syscall.StringToUTF16Ptr(startupValueName))), 0, 1, uintptr(unsafe.Pointer(&v[0])), uintptr(len(v)*2))
	if rc != 0 {
		return syscall.Errno(rc)
	}
	return nil
}
func (registryStartup) Delete() error {
	h, e := openRunWrite()
	if e == syscall.ERROR_FILE_NOT_FOUND {
		return nil
	}
	if e != nil {
		return e
	}
	defer syscall.RegCloseKey(h)
	rc, _, _ := advapiStartup.NewProc("RegDeleteValueW").Call(uintptr(h), uintptr(unsafe.Pointer(syscall.StringToUTF16Ptr(startupValueName))))
	if rc != 0 && rc != uintptr(syscall.ERROR_FILE_NOT_FOUND) {
		return syscall.Errno(rc)
	}
	return nil
}

type startupPrefs struct {
	LAN     bool   `json:"lan"`
	Address string `json:"address"`
}
type StartupStatus struct {
	Enabled   bool   `json:"enabled"`
	Available bool   `json:"available"`
	LAN       bool   `json:"lan"`
	Reason    string `json:"reason"`
}

var startupLocal startupPrefs
var lastServiceIntent ServiceIntent
var serviceIntentExists bool
var startupCache StartupStatus
var startupReadAt time.Time

func currentStartupCommand() (string, error) {
	exe, e := os.Executable()
	if e != nil {
		return "", e
	}
	st, e := os.Stat(exe)
	return startupCommand(exe, filepath.IsAbs(exe), e == nil && !st.IsDir())
}
func readStartupStatus(force bool) StartupStatus {
	if !force && !startupReadAt.IsZero() && time.Since(startupReadAt) < 3*time.Second {
		return startupCache
	}
	startupReadAt = time.Now()
	s := StartupStatus{LAN: startupLocal.LAN}
	cmd, e := currentStartupCommand()
	v, found, err := (registryStartup{}).Read()
	s.Enabled = found
	s.Available = e == nil && err == nil && !qaReadOnly
	switch {
	case e != nil:
		s.Reason = e.Error()
	case err != nil:
		s.Reason = "无法读取启动项：" + err.Error()
	case !found:
		s.Reason = "Windows 登录时不启动应用"
	case !strings.EqualFold(v, cmd):
		s.Reason = "启动项指向旧版本；重新登记可更新路径"
	default:
		s.Reason = "已登记；可在Windows启动应用中管理"
		// Read only: Windows may mark a registered item disabled. Never overwrite
		// those OS approval flags or mistake registration for actual OS permission.
		if b, kind, ok, _ := readRegistryValue(approvedKeyPath, startupValueName); ok && kind == 3 && len(b) >= 4 && b[0] == 3 && b[1] == 0 && b[2] == 0 && b[3] == 0 {
			s.Reason = "Windows 启动项已禁用；可在系统设置中管理"
		}
	}
	startupCache = s
	return s
}
func initStartup() {
	_ = loadLocalJSON("startup-v32.json", &startupLocal)
	serviceIntentExists = loadLocalJSON("service-intent-v38.json", &lastServiceIntent)
	// A malformed existing file must not fall back to old authorization.
	if _, e := os.Stat(filepath.Join(lightDir, "service-intent-v38.json")); e == nil {
		serviceIntentExists = true
	}
	readStartupStatus(true)
}
func rememberService(on bool, address string) error {
	if qaReadOnly {
		return nil
	}
	v, e := serviceIntent(on, address)
	if e != nil {
		return e
	}
	if e = writeLocalJSON("service-intent-v38.json", v); e != nil {
		return e
	}
	lastServiceIntent = v
	serviceIntentExists = true
	return nil
}
func setLocalStartup(enabled bool) error {
	if qaReadOnly {
		return errors.New("只读测试模式")
	}
	cmd, e := currentStartupCommand()
	if enabled && e != nil {
		return e
	}
	if e = setStartup(registryStartup{}, enabled, cmd); e != nil {
		return e
	}
	if !enabled && startupLocal.LAN {
		p := startupPrefs{}
		if e = writeLocalJSON("startup-v32.json", p); e == nil {
			startupLocal = p
		}
	}
	readStartupStatus(true)
	return e
}
func setStartupLAN(enabled bool) error {
	if qaReadOnly {
		return errors.New("只读测试模式")
	}
	p := startupPrefs{}
	if enabled {
		s := readStartupStatus(true)
		if !s.Enabled || !s.Available {
			return errors.New("须先启用应用自启动")
		}
		cmd, e := currentStartupCommand()
		v, found, re := (registryStartup{}).Read()
		if e != nil || re != nil || !found || !strings.EqualFold(cmd, v) {
			return errors.New("须先重新登记当前版本的启动项")
		}

		idx, _, _ := send.Call(controls[2], 0x147, 0, 0)
		if int(idx) < 0 || int(idx) >= len(ips) {
			return errors.New("请选择可信局域网地址")
		}
		p = startupPrefs{LAN: true, Address: ips[idx].String()}
	}
	if e := writeLocalJSON("startup-v32.json", p); e != nil {
		return e
	}
	startupLocal = p
	readStartupStatus(true)
	return nil
}
func loginLaunch() bool {
	for _, v := range os.Args[1:] {
		if v == "--autostart" {
			return true
		}
	}
	return false
}
func startSavedLAN() {
	if qaReadOnly {
		return
	}
	login := loginLaunch()
	loginAuthorized := false
	if login && startupLocal.LAN {
		cmd, e := currentStartupCommand()
		value, ok, re := (registryStartup{}).Read()
		loginAuthorized = e == nil && re == nil && ok && strings.EqualFold(value, cmd)
	}
	address, ok := serviceRestoreAddress(lastServiceIntent, serviceIntentExists, login, loginAuthorized, ServiceIntent{Running: startupLocal.LAN, Address: startupLocal.Address})
	if !ok {
		return
	}
	if login && !strings.EqualFold(address, startupLocal.Address) {
		tip = "服务未恢复：登录启动地址与上次地址不一致"
		refresh()
		return
	}
	// A familiar numeric IP on a different adapter is not the previously selected network.
	var saved selectedInterface91
	if loadLocalJSON("service-interface-v91.json", &saved) && saved.Address == address && saved.Index > 0 {
		resolved := restoreChangedAddress91(address)
		if resolved == "" {
			tip = "服务未恢复：原网卡不可用，请重新选择"
			refresh()
			return
		}
		address = resolved
	}
	for i, ip := range ips {
		if ip.String() == address {
			send.Call(controls[2], 0x14e, uintptr(i), 0)
			start()
			return
		}
	}
	tip = "服务未恢复：上次局域网地址已改变，请重新选择"
	refresh()
}
func acquireSingleInstance() (uintptr, bool, error) {
	h, _, e := k32.NewProc("CreateMutexW").Call(0, 0, uintptr(unsafe.Pointer(syscall.StringToUTF16Ptr(`Local\duolinks.LocalConsole`))))
	if h == 0 {
		return 0, false, e
	}
	if e == syscall.Errno(183) {
		k32.NewProc("CloseHandle").Call(h)
		return 0, false, nil
	}
	// Prior versions had the same native application class but no mutex.
	old, _, _ := u32.NewProc("FindWindowW").Call(uintptr(unsafe.Pointer(syscall.StringToUTF16Ptr("DeskLinkLocalV13"))), 0)
	if old != 0 {
		k32.NewProc("CloseHandle").Call(h)
		return 0, false, nil
	}
	return h, true, nil
}
