//go:build windows && amd64

package main

import (
	"errors"
	"os"
	"strings"
	"syscall"
	"unsafe"
)

var wts = syscall.NewLazyDLL("wtsapi32.dll")

// Only an active user session's unlocked Default input desktop.
func sessionCanOperate() bool {
	var sid uint32
	if r, _, _ := k32.NewProc("ProcessIdToSessionId").Call(uintptr(os.Getpid()), uintptr(unsafe.Pointer(&sid))); r == 0 {
		return false
	}
	var buf uintptr
	var bytes uint32
	r, _, _ := wts.NewProc("WTSQuerySessionInformationW").Call(0, uintptr(sid), 8, uintptr(unsafe.Pointer(&buf)), uintptr(unsafe.Pointer(&bytes)))
	if r == 0 || buf == 0 || bytes < 4 {
		if buf != 0 {
			wts.NewProc("WTSFreeMemory").Call(buf)
		}
		return false
	}
	active := *(*uint32)(unsafe.Pointer(buf)) == 0
	wts.NewProc("WTSFreeMemory").Call(buf)
	if !active {
		return false
	}
	h, _, _ := u32.NewProc("OpenInputDesktop").Call(0, 0, 1)
	if h == 0 {
		return false
	}
	defer u32.NewProc("CloseDesktop").Call(h)
	var name [128]uint16
	var needed uint32
	r, _, _ = u32.NewProc("GetUserObjectInformationW").Call(h, 2, uintptr(unsafe.Pointer(&name[0])), uintptr(len(name)*2), uintptr(unsafe.Pointer(&needed)))
	return r != 0 && strings.EqualFold(syscall.UTF16ToString(name[:]), "Default")
}
func systemKeys(kind string) error {
	if !sessionCanOperate() {
		return errors.New("系统桌面已锁定")
	}
	for _, k := range []uintptr{0x10, 0x11, 0x12, 0x5b, 0x5c} {
		r, _, _ := keyState.Call(k)
		if r&0x8000 != 0 {
			return errors.New("电脑修饰键处于按下状态")
		}
	}
	specs := systemKeySpecs(kind)
	if len(specs) == 0 {
		return errors.New("未知系统快捷操作")
	}
	data := make([]input, 0, len(specs))
	for _, v := range specs {
		data = append(data, keyEvent(v.VK, v.Up, v.Extended))
	}
	if !sessionCanOperate() {
		return errors.New("系统桌面已锁定")
	}
	r, _, _ := sendInput.Call(uintptr(len(data)), uintptr(unsafe.Pointer(&data[0])), unsafe.Sizeof(input{}))
	if int(r) != len(data) {
		return errors.New("Windows未接受快捷键")
	}
	return nil
}
