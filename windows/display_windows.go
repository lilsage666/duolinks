//go:build windows && amd64

package main

import (
	"context"
	"errors"
	"fmt"
	"os"
	"os/exec"
	"path/filepath"
	"strconv"
	"strings"
	"syscall"
	"time"
	"unsafe"
)

type monitorInfo struct {
	Size          uint32
	Monitor, Work [4]int32
	Flags         uint32
	Device        [32]uint16
}
type monitorReading struct {
	Handle             uintptr
	ID                 string
	Low, Current, High uint32
	Percent            int
}
type survey struct {
	logical, physical int
	handles           [][]physical
	valid             []monitorReading
}

var surveyCB = syscall.NewCallback(func(h, hdc, rect, param uintptr) uintptr {
	s := (*survey)(unsafe.Pointer(param))
	s.logical++
	var n uint32
	mi := monitorInfo{Size: uint32(unsafe.Sizeof(monitorInfo{}))}
	u32.NewProc("GetMonitorInfoW").Call(h, uintptr(unsafe.Pointer(&mi)))
	device := syscall.UTF16ToString(mi.Device[:])
	if r, _, _ := countMon.Call(h, uintptr(unsafe.Pointer(&n))); r == 0 || n == 0 || n > 64 {
		return 1
	}
	ph := make([]physical, n)
	if r, _, _ := openMon.Call(h, uintptr(n), uintptr(unsafe.Pointer(&ph[0]))); r == 0 {
		return 1
	}
	s.handles = append(s.handles, ph)
	s.physical += int(n)
	for i, v := range ph {
		var lo, cur, hi uint32
		if r, _, _ := readMon.Call(v.H, uintptr(unsafe.Pointer(&lo)), uintptr(unsafe.Pointer(&cur)), uintptr(unsafe.Pointer(&hi))); r != 0 {
			if p, ok := normalized(lo, cur, hi); ok {
				s.valid = append(s.valid, monitorReading{v.H, "DDC:" + device + ":" + syscall.UTF16ToString(v.Name[:]) + ":" + strconv.Itoa(i), lo, cur, hi, p})
			}
		}
	}
	return 1
})

func surveyDDC() *survey {
	s := &survey{}
	enumMon.Call(0, 0, surveyCB, uintptr(unsafe.Pointer(s)))
	return s
}
func (s *survey) close() {
	for _, v := range s.handles {
		if len(v) > 0 {
			closeMon.Call(uintptr(len(v)), uintptr(unsafe.Pointer(&v[0])))
		}
	}
}
func (s *survey) state() DisplayState {
	total := s.logical
	if s.physical > total {
		total = s.physical
	}
	d := DisplayState{Count: len(s.valid), Total: total, Mode: fmt.Sprintf("DDC/CI · %d 台", len(s.valid))}
	if len(s.valid) == 1 && total == 1 {
		x := s.valid[0].Percent
		d.Actual = &x
		d.ID = s.valid[0].ID
		d.Levels = ddcLevels(s.valid[0].Low, s.valid[0].High)
	}
	return d
}

type wmiBrightness struct {
	Instance string
	Level    int
	Levels   []int
}

func powershellLocal(script string, extra []string) ([]byte, error) {
	ctx, cancel := context.WithTimeout(context.Background(), 8*time.Second)
	defer cancel()
	windir := os.Getenv("SystemRoot")
	if windir == "" {
		return nil, errors.New("Windows unavailable")
	}
	cmd := exec.CommandContext(ctx, filepath.Join(windir, "System32", "WindowsPowerShell", "v1.0", "powershell.exe"), "-NoLogo", "-NoProfile", "-NonInteractive", "-Command", script)
	cmd.SysProcAttr = &syscall.SysProcAttr{HideWindow: true}
	cmd.Env = append(os.Environ(), extra...)
	return cmd.Output()
}
func wmiState(total int, list []wmiBrightness) DisplayState {
	if len(list) > total {
		total = len(list)
	}
	d := DisplayState{Count: len(list), Total: total, Mode: fmt.Sprintf("WMI · %d 台", len(list))}
	if len(list) == 1 && total == 1 && list[0].Level >= 0 && list[0].Level <= 100 {
		v := list[0].Level
		d.Actual = &v
		d.ID = "WMI:" + list[0].Instance
		d.Levels = append([]int(nil), list[0].Levels...)
	}
	return d
}
func readWMI(total int) (DisplayState, error) {
	list, e := callFastWMI(wmiRequest{Op: "read"})
	if e != nil {
		return DisplayState{Total: total, Mode: "无可读取背光"}, e
	}
	return wmiState(total, list), nil
}
func hardwareRead() (DisplayState, error) {
	s := surveyDDC()
	d := s.state()
	s.close()
	if d.Count > 0 {
		return d, nil
	}
	return readWMI(d.Total)
}

// Fast topology check before WMI writes; do not probe DDC luminance on every internal-panel frame.
var countTopologyCB = syscall.NewCallback(func(h, hdc, rect, param uintptr) uintptr {
	n := (*int)(unsafe.Pointer(param))
	var physicalCount uint32
	r, _, _ := countMon.Call(h, uintptr(unsafe.Pointer(&physicalCount)))
	if r != 0 && physicalCount > 1 && physicalCount <= 64 {
		*n += int(physicalCount)
	} else {
		*n += 1
	}
	return 1
})

func topologyTotal() int {
	n := 0
	enumMon.Call(0, 0, countTopologyCB, uintptr(unsafe.Pointer(&n)))
	return n
}
func hardwareRampStep(id string, n int) (DisplayState, error) {
	if n < 0 || n > 100 || id == "" {
		return DisplayState{}, errors.New("invalid target")
	}
	if strings.HasPrefix(id, "WMI:") {
		total := topologyTotal()
		if total != 1 {
			return DisplayState{}, errBrightnessChanged
		}
		list, e := callFastWMI(wmiRequest{Op: "set", ID: strings.TrimPrefix(id, "WMI:"), Level: n})
		if e != nil {
			return DisplayState{}, e
		}
		d := wmiState(total, list)
		if d.ID != id || d.Total != 1 || d.Actual == nil {
			return DisplayState{}, errBrightnessChanged
		}
		return d, nil
	}
	if !strings.HasPrefix(id, "DDC:") {
		return DisplayState{}, errors.New("未知显示器")
	}
	s := surveyDDC()
	defer s.close()
	d := s.state()
	if d.ID != id || d.Total != 1 || d.Count != 1 {
		return DisplayState{}, errBrightnessChanged
	}
	m := s.valid[0]
	value := m.Low + uint32((uint64(m.High-m.Low)*uint64(n)+50)/100)
	if value != m.Current {
		if r, _, _ := writeMon.Call(m.Handle, uintptr(value)); r == 0 {
			return DisplayState{}, errors.New("DDC/CI 写入失败")
		}
	}
	var lo, cur, hi uint32
	if r, _, _ := readMon.Call(m.Handle, uintptr(unsafe.Pointer(&lo)), uintptr(unsafe.Pointer(&cur)), uintptr(unsafe.Pointer(&hi))); r == 0 {
		return DisplayState{}, errors.New("DDC/CI 读回失败")
	}
	v, ok := normalized(lo, cur, hi)
	if !ok {
		return DisplayState{}, errors.New("背光范围无效")
	}
	d.Actual = &v
	d.Levels = ddcLevels(lo, hi)
	return d, nil
}
func ddcLevels(lo, hi uint32) []int {
	if hi <= lo || hi-lo >= 100 {
		return nil
	}
	levels := make([]int, 0, hi-lo+1)
	for n := lo; ; n++ {
		v, ok := normalized(lo, n, hi)
		if ok {
			levels = append(levels, v)
		}
		if n == hi {
			break
		}
	}
	return levels
}
func hardwareSingleSet(id string, n int) error { _, e := hardwareRampStep(id, n); return e }
