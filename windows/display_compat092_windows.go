//go:build windows && amd64

package main

import (
	"errors"
	"fmt"
	"strings"
	"sync"
	"syscall"
	"time"
	"unsafe"
)

type ddcObservation092 struct {
	Physical, Valid, CapsBrightness int
	Code                            uint32
	InvalidRange                    bool
}

func errorCode092(e error) uint32 {
	if v, ok := e.(syscall.Errno); ok {
		return uint32(v)
	}
	return 0
}

var displayHardware092 sync.Mutex

// Query only the active DisplayConfig paths. Private source/target strings
// stay in this process for device binding. No GDI/DDC/WMI writes occur here.
func activePaths092() ([]activeDisplay092, error) {
	if unsafe.Sizeof(gammaConfigPath{}) != 72 || unsafe.Sizeof(configMode{}) != 64 || unsafe.Sizeof(configTargetName{}) != 420 {
		return nil, errors.New("Topology structure mismatch")
	}
	info := u32.NewProc("DisplayConfigGetDeviceInfo")
	for try := 0; try < 3; try++ {
		var np, nm uint32
		if r, _, _ := u32.NewProc("GetDisplayConfigBufferSizes").Call(2, uintptr(unsafe.Pointer(&np)), uintptr(unsafe.Pointer(&nm))); r != 0 || np == 0 || np > 32 || nm == 0 || nm > 128 {
			return nil, errors.New("Active topology unavailable")
		}
		paths := make([]gammaConfigPath, np)
		modes := make([]configMode, nm)
		if r, _, _ := u32.NewProc("QueryDisplayConfig").Call(2, uintptr(unsafe.Pointer(&np)), uintptr(unsafe.Pointer(&paths[0])), uintptr(unsafe.Pointer(&nm)), uintptr(unsafe.Pointer(&modes[0])), 0); r == 122 {
			continue
		} else if r != 0 || np == 0 || np > uint32(len(paths)) {
			return nil, errors.New("Active topology unavailable")
		}
		out := make([]activeDisplay092, 0, np)
		for _, p := range paths[:np] {
			s := configSourceName{Header: configHeaderFor(1, unsafe.Sizeof(configSourceName{}), p.Source.Adapter, p.Source.ID)}
			t := configTargetName{Header: configHeaderFor(2, unsafe.Sizeof(configTargetName{}), p.Target.Adapter, p.Target.ID)}
			v := activeDisplay092{Technology: p.Target.Technology, AdapterLow: p.Target.Adapter.Low, AdapterHigh: p.Target.Adapter.High, TargetID: p.Target.ID, Available: p.Target.Available != 0 && p.Flags&1 != 0}
			if r, _, _ := info.Call(uintptr(unsafe.Pointer(&s))); r == 0 {
				v.Source = syscall.UTF16ToString(s.Name[:])
			}
			if r, _, _ := info.Call(uintptr(unsafe.Pointer(&t))); r == 0 {
				v.Path = syscall.UTF16ToString(t.Path[:])
				v.Model = syscall.UTF16ToString(t.Friendly[:])
				id := canonicalPath092(v.Path, false)
				if id != "" {
					bits := strings.Split(id, "\\")
					if len(bits) > 1 && len(bits[1]) >= 3 {
						v.Manufacturer = bits[1][:3]
						if v.Model == "" {
							v.Model = bits[1]
						}
					}
				}
			}
			if v.Source == "" || canonicalPath092(v.Path, false) == "" {
				v.Available = false
			}
			out = append(out, v)
		}
		observeTopology092(out)
		return out, nil
	}
	return nil, errors.New("Display topology changing")
}
func onePath092() (activeDisplay092, int, error) {
	rows, e := activePaths092()
	if e != nil {
		return activeDisplay092{}, 0, e
	}
	if len(rows) != 1 || !rows[0].Available {
		return activeDisplay092{}, len(rows), errBrightnessChanged
	}
	return rows[0], 1, nil
}
func readWMI092() ([]readBacklight092, error) {
	rows, e := callFastWMI(wmiRequest{Op: "read"})
	return adaptWMI092(rows), e
}
func adaptWMI092(rows []wmiBrightness) []readBacklight092 {
	out := make([]readBacklight092, 0, len(rows))
	for _, r := range rows {
		out = append(out, readBacklight092{r.Instance, r.Level, r.Levels, r.Writable})
	}
	return out
}
func wmiDisplay092(v *readBacklight092, why string) DisplayState {
	d := DisplayState{Total: 1, Mode: "WMI · 不可用"}
	if v == nil {
		return d
	}
	actual := v.Level
	d.Actual = &actual
	if why != "" {
		d.Mode = "WMI · 仅可读取"
		return d
	}
	if _, ok := chooseWMILevel092(20, v.Levels); !ok {
		d.Mode = "WMI · 亮度档位不可确认"
		return d
	}
	d.Count = 1
	d.ID = "WMI:" + v.Instance
	d.Mode = "WMI · 1 台"
	// Keep actual levels, including observed low original values for recovery,
	// but automatic/manual controllers retain their 20–100 target boundaries.
	for _, x := range v.Levels {
		if x >= 0 && x <= 100 {
			d.Levels = append(d.Levels, x)
		}
	}
	return d
}
func ddcDisplay092(p activeDisplay092, s *survey) (DisplayState, *monitorReading) {
	d := DisplayState{Total: 1, Mode: "DDC/CI · 不可读取"}
	o := s.observed[strings.ToUpper(p.Source)]
	if o.Physical != 1 || o.Valid != 1 || len(s.valid) != 1 {
		if o.Physical > 1 {
			d.Mode = "DDC/CI · 多物理显示器，已暂停"
		}
		return d, nil
	}
	m := &s.valid[0]
	if m.Source != strings.ToUpper(p.Source) {
		return d, nil
	}
	if o.CapsBrightness != 1 {
		actual := m.Percent
		d.Actual = &actual
		d.Mode = "DDC/CI · 仅可读取"
		return d, nil
	}
	id := privateDDCID092(p, m.Index)
	if id == "" {
		return d, nil
	}
	d.ID = id
	d.Count = 1
	d.Mode = "DDC/CI · 1 台"
	actual := m.Percent
	d.Actual = &actual
	d.Levels = ddcLevels(m.Low, m.High)
	return d, m
}

func hardwareRead() (DisplayState, error) {
	displayHardware092.Lock()
	defer displayHardware092.Unlock()
	p, total, e := onePath092()
	if e != nil {
		if total > 1 {
			return DisplayState{Total: total, Mode: "多显示器 · 调光已暂停"}, nil
		}
		recordDiagEvent092("brightness_read_unavailable", time.Now())
		return DisplayState{Total: total, Mode: "显示器身份不可确认"}, nil
	}
	var d DisplayState
	switch {
	case internalTech092(p.Technology):
		rows, e := readWMI092()
		if e != nil {
			d = DisplayState{Total: 1, Mode: "WMI · 不可读取"}
		} else {
			v, why := matchWMI092(p, rows)
			d = wmiDisplay092(v, why)
		}
	case externalTech092(p.Technology):
		s := surveyDDCFor092(map[string]bool{strings.ToUpper(p.Source): true})
		d, _ = ddcDisplay092(p, s)
		s.close()
	default:
		d = DisplayState{Total: 1, Mode: "连接类型不可确认"}
	}
	if again, _, e := onePath092(); e != nil || !sameDisplay092(p, again) {
		recordDiagEvent092("topology_changed", time.Now())
		return DisplayState{Mode: "显示器已改变，等待检测"}, nil
	}
	d = applyDisplayFault092(d)
	if d.Count != 1 || d.ID == "" {
		recordDiagEvent092("brightness_read_unavailable", time.Now())
	}
	return d, nil
}

func hardwareRampStep(id string, n int) (DisplayState, error) {
	return hardwareRampStep092(id, n, false)
}
func hardwareRampStep092(id string, n int, exactLevel bool) (DisplayState, error) {
	if qaReadOnly || n < 0 || n > 100 || id == "" || !sessionCanOperate() {
		return DisplayState{}, errors.New("显示器控制不可用")
	}
	displayHardware092.Lock()
	defer displayHardware092.Unlock()
	if id == currentDisplayFault092() && !exactLevel {
		return DisplayState{}, errors.New("驱动写入未确认；请检查兼容性后重启服务")
	}
	p, total, e := onePath092()
	if e != nil || total != 1 {
		return DisplayState{}, errBrightnessChanged
	}
	var d DisplayState
	if strings.HasPrefix(id, "WMI:") && internalTech092(p.Technology) {
		exact := strings.TrimPrefix(id, "WMI:")
		if canonicalPath092(exact, true) == "" || canonicalPath092(exact, true) != canonicalPath092(p.Path, false) {
			return DisplayState{}, errBrightnessChanged
		}
		// Helper confirms exactly the original active WMI instance and method,
		// bounds supported levels, writes once, and reads the same instance back.
		rows, e := callFastWMI(wmiRequest{Op: "set", ID: exact, Level: n, Exact: exactLevel})
		if e != nil {
			var f *wmiFailure092
			if errors.As(e, &f) {
				switch f.Phase {
				case "preflight":
					recordDiagEvent092("brightness_read_unavailable", time.Now())
					return DisplayState{}, errBrightnessChanged
				case "verify":
					markDisplayPending092(id, f.Target)
					recordDiagEvent092("brightness_readback_unconfirmed", time.Now())
					return DisplayState{}, errors.New("WMI 已写入，等待同一实例读回确认")
				}
			}
			// An explicit refusal or lost/invalid transport response can mean
			// that hardware was touched. Never repeat a write automatically.
			markDisplayFault092(id)
			recordDiagEvent092("brightness_write_refused", time.Now())
			return DisplayState{}, errors.New("WMI 驱动拒绝或写入结果未知")
		}
		v, why := matchWMI092(p, adaptWMI092(rows))
		d = wmiDisplay092(v, why)
	} else if strings.HasPrefix(id, "DDC2:") && externalTech092(p.Technology) {
		s := surveyDDCFor092(map[string]bool{strings.ToUpper(p.Source): true})
		defer s.close()
		var m *monitorReading
		d, m = ddcDisplay092(p, s)
		if m == nil || d.ID != id {
			return DisplayState{}, errBrightnessChanged
		}
		val, ok := chooseDDCValue092(m.Low, m.High, n)
		if exactLevel && ok {
			v, yes := normalized(m.Low, val, m.High)
			ok = yes && v == n
		}
		if !ok {
			return DisplayState{}, errors.New("亮度档位不可确认")
		}
		// Reconfirm active target just before a physical handle write.
		if again, _, e := onePath092(); e != nil || !sameDisplay092(p, again) {
			return DisplayState{}, errBrightnessChanged
		}
		if val != m.Current {
			if r, _, _ := writeMon.Call(m.Handle, uintptr(val)); r == 0 {
				markDisplayFault092(id)
				recordDiagEvent092("brightness_write_refused", time.Now())
				return DisplayState{}, errors.New("DDC/CI 写入失败")
			}
		}
		var lo, cur, hi uint32
		confirmed := false
		for attempt := 0; attempt < 3; attempt++ {
			if r, _, _ := readMon.Call(m.Handle, uintptr(unsafe.Pointer(&lo)), uintptr(unsafe.Pointer(&cur)), uintptr(unsafe.Pointer(&hi))); r != 0 && cur == val && lo == m.Low && hi == m.High {
				confirmed = true
				break
			}
			if attempt < 2 {
				time.Sleep(20 * time.Millisecond)
			}
		}
		if !confirmed {
			markDisplayFault092(id)
			recordDiagEvent092("brightness_readback_unconfirmed", time.Now())
			return DisplayState{}, errors.New("DDC/CI 读回未确认")
		}
		v, ok := normalized(lo, cur, hi)
		if !ok || lo != m.Low || hi != m.High {
			return DisplayState{}, errBrightnessChanged
		}
		d.Actual = &v
		d.Levels = ddcLevels(lo, hi)
	} else {
		return DisplayState{}, errBrightnessChanged
	}
	if again, _, e := onePath092(); e != nil || !sameDisplay092(p, again) || d.ID != id || d.Count != 1 || d.Actual == nil {
		markDisplayFault092(id)
		recordDiagEvent092("brightness_readback_unconfirmed", time.Now())
		return DisplayState{}, errBrightnessChanged
	}
	// Do not report a requested value as actual or silently try another driver.
	if n >= 20 && *d.Actual < 20 {
		markDisplayFault092(id)
		recordDiagEvent092("brightness_readback_unconfirmed", time.Now())
		return DisplayState{}, fmt.Errorf("背光读回超出安全范围")
	}
	if (n < 20 || exactLevel) && *d.Actual != n {
		return DisplayState{}, errors.New("原亮度恢复未确认")
	}
	return d, nil
}
