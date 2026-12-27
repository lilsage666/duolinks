//go:build windows && amd64

package main

import (
	"errors"
	"os"
	"syscall"
	"unsafe"
)

var u32 = syscall.NewLazyDLL("user32.dll")
var g32 = syscall.NewLazyDLL("gdi32.dll")
var k32 = syscall.NewLazyDLL("kernel32.dll")
var sh32 = syscall.NewLazyDLL("shell32.dll")
var dx = syscall.NewLazyDLL("dxva2.dll")
var getFG = u32.NewProc("GetForegroundWindow")
var getWinPid = u32.NewProc("GetWindowThreadProcessId")
var sendInput = u32.NewProc("SendInput")
var enumMon = u32.NewProc("EnumDisplayMonitors")
var countMon = dx.NewProc("GetNumberOfPhysicalMonitorsFromHMONITOR")
var openMon = dx.NewProc("GetPhysicalMonitorsFromHMONITOR")
var closeMon = dx.NewProc("DestroyPhysicalMonitors")
var readMon = dx.NewProc("GetMonitorBrightness")
var writeMon = dx.NewProc("SetMonitorBrightness")

type physical struct {
	H    uintptr
	Name [128]uint16
}

// Retained for older callers only; route through the same verified one-display
// controller. Never fan out writes to arbitrary monitors.
func hardwareLevel(n int) (string, error) {
	d, e := hardwareRead()
	if e != nil || d.ID == "" || d.Total != 1 || d.Count != 1 || d.Actual == nil {
		return "", errBrightnessChanged
	}
	result, e := hardwareRampStep(d.ID, n)
	return result.Mode, e
}

type input struct {
	Kind        uint32
	pad         uint32
	VK, Scan    uint16
	Flags, Time uint32
	pad2        uint32
	Extra       uintptr
	pad3        [8]byte
}

var namesVK = map[string]uint16{"enter": 13, "up": 38, "down": 40, "tab": 9, "escape": 27, "ctrl_c": 67}

func keyEvent(v uint16, up, extended bool) input {
	f := uint32(0)
	if up {
		f |= 2
	}
	if extended {
		f |= 1
	}
	return input{Kind: 1, VK: v, Flags: f}
}
func winPID(h uintptr) uint32 { var p uint32; getWinPid.Call(h, uintptr(unsafe.Pointer(&p))); return p }

var keyState = u32.NewProc("GetAsyncKeyState")

func keyTo(target uintptr, key string) error {
	specs := editorKeySpecs(key)
	if len(specs) == 0 {
		return errors.New("未知按键")
	}
	fg, _, _ := getFG.Call()
	if fg == 0 || fg != target || winPID(fg) == uint32(os.Getpid()) {
		return errors.New("目标窗口不在前台；需切换至已绑定的应用")
	}
	if !isTargetAlive(target) {
		return errors.New("目标窗口已关闭或改变；需重新绑定")
	}
	for _, k := range []uintptr{0x10, 0x11, 0x12, 0x5b, 0x5c} {
		r, _, _ := keyState.Call(k)
		if r&0x8000 != 0 {
			return errors.New("电脑修饰键处于按下状态；释放后重试")
		}
	}
	data := make([]input, 0, len(specs))
	for _, v := range specs {
		data = append(data, keyEvent(v.VK, v.Up, v.Extended))
	}
	if !isTargetAlive(target) || focused(target) == 0 || !sessionCanOperate() || !modifiersClear() {
		return errors.New("目标或焦点已改变")
	}
	r, _, _ := sendInput.Call(uintptr(len(data)), uintptr(unsafe.Pointer(&data[0])), unsafe.Sizeof(input{}))
	if int(r) != len(data) {
		return errors.New("Windows 未接受按键；不支持管理员或安全桌面")
	}
	return nil
}
