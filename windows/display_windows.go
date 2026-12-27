//go:build windows && amd64

package main

import (
	"context"
	"errors"
	"os"
	"os/exec"
	"path/filepath"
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
	ID, Source         string
	Index              int
	Low, Current, High uint32
	Percent            int
}
type survey struct {
	logical, physical int
	handles           [][]physical
	valid             []monitorReading
	filter            map[string]bool
	observed          map[string]ddcObservation092
}

var surveyCB = syscall.NewCallback(func(h, hdc, rect, param uintptr) uintptr {
	s := (*survey)(unsafe.Pointer(param))
	s.logical++
	var n uint32
	mi := monitorInfo{Size: uint32(unsafe.Sizeof(monitorInfo{}))}
	u32.NewProc("GetMonitorInfoW").Call(h, uintptr(unsafe.Pointer(&mi)))
	device := syscall.UTF16ToString(mi.Device[:])
	if device == "" || s.filter != nil && !s.filter[strings.ToUpper(device)] {
		return 1
	}
	key := strings.ToUpper(device)
	o := s.observed[key]
	defer func() { s.observed[key] = o }()

	if r, _, e := countMon.Call(h, uintptr(unsafe.Pointer(&n))); r == 0 || n == 0 || n > 64 {
		o.Code = errorCode092(e)
		return 1
	}
	ph := make([]physical, n)
	if r, _, e := openMon.Call(h, uintptr(n), uintptr(unsafe.Pointer(&ph[0]))); r == 0 {
		o.Code = errorCode092(e)
		return 1
	}
	s.handles = append(s.handles, ph)
	s.physical += int(n)
	o.Physical += int(n)
	for i, v := range ph {
		var caps, col uint32
		if r, _, _ := dx.NewProc("GetMonitorCapabilities").Call(v.H, uintptr(unsafe.Pointer(&caps)), uintptr(unsafe.Pointer(&col))); r != 0 && caps&2 != 0 {
			o.CapsBrightness++
		}
		var lo, cur, hi uint32
		if r, _, e := readMon.Call(v.H, uintptr(unsafe.Pointer(&lo)), uintptr(unsafe.Pointer(&cur)), uintptr(unsafe.Pointer(&hi))); r != 0 {
			if p, ok := normalized(lo, cur, hi); ok {
				s.valid = append(s.valid, monitorReading{Handle: v.H, Source: key, Index: i, Low: lo, Current: cur, High: hi, Percent: p})
				o.Valid++
			} else {
				o.InvalidRange = true
			}
		} else {
			o.Code = errorCode092(e)
		}
	}
	return 1
})

func surveyDDCFor092(filter map[string]bool) *survey {
	s := &survey{filter: filter, observed: map[string]ddcObservation092{}}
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

type wmiBrightness struct {
	Instance string
	Level    int
	Levels   []int
	Writable bool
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
func hardwareSingleSet(id string, n int) error { _, e := hardwareRampStep092(id, n, true); return e }
