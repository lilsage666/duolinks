package main

import (
	"crypto/sha256"
	"fmt"
	"strings"
)

// Private OS identifiers are used only to bind hardware actions; never export
// these values in a diagnostic report.
type activeDisplay092 struct {
	AdapterLow, TargetID              uint32
	AdapterHigh                       int32
	Source, Path, Model, Manufacturer string
	Technology                        uint32
	Available                         bool
}
type readBacklight092 struct {
	Instance string
	Level    int
	Levels   []int
	Writable bool
}

func internalTech092(t uint32) bool { return t == 0x80000000 || t == 6 || t == 11 || t == 13 }
func externalTech092(t uint32) bool {
	switch t {
	case 0, 1, 2, 3, 4, 5, 8, 9, 10, 12, 14, 18:
		return true
	}
	return false
}
func connector092(t uint32) string {
	switch t {
	case 0x80000000, 6, 11, 13:
		return "Internal"
	case 0:
		return "VGA"
	case 4:
		return "DVI"
	case 5:
		return "HDMI"
	case 10:
		return "DisplayPort"
	case 18:
		return "DisplayPort USB"
	case 15:
		return "Wireless"
	case 16, 17:
		return "Indirect or virtual"
	case 1, 2, 3, 8, 9, 12, 14:
		return "External"
	default:
		return "Unknown"
	}
}
func canonicalPath092(raw string, wmi bool) string {
	if len(raw) > 512 || len(raw) < 8 {
		return ""
	}
	raw = strings.TrimSpace(raw)
	var p []string
	if wmi {
		p = strings.Split(raw, "\\")
		if len(p) != 3 {
			return ""
		}
		x := strings.LastIndexByte(p[2], '_')
		if x >= 0 && x+1 < len(p[2]) {
			digits := true
			for _, c := range p[2][x+1:] {
				if c < '0' || c > '9' {
					digits = false
					break
				}
			}
			if digits {
				p[2] = p[2][:x]
			}
		}
	} else {
		if !strings.HasPrefix(raw, `\\?\`) {
			return ""
		}
		p = strings.Split(raw[4:], "#")
		if len(p) != 4 || !strings.EqualFold(p[3], "{e6f07b5f-ee97-4a90-b076-33f57bf4eaa7}") {
			return ""
		}
		p = p[:3]
	}
	if !strings.EqualFold(p[0], "DISPLAY") || p[1] == "" || p[2] == "" {
		return ""
	}
	for _, s := range p[1:] {
		for _, c := range s {
			if !(c >= 'a' && c <= 'z' || c >= 'A' && c <= 'Z' || c >= '0' && c <= '9' || strings.ContainsRune("&_-.", c)) {
				return ""
			}
		}
	}
	return strings.ToUpper(strings.Join(p, "\\"))
}
func matchWMI092(p activeDisplay092, rows []readBacklight092) (*readBacklight092, string) {
	if !p.Available || !internalTech092(p.Technology) {
		return nil, "Not an active internal display"
	}
	id := canonicalPath092(p.Path, false)
	if id == "" {
		return nil, "Monitor identity unavailable"
	}
	var out *readBacklight092
	for i := range rows {
		if canonicalPath092(rows[i].Instance, true) != id {
			continue
		}
		if out != nil {
			return nil, "Multiple matching WMI instances"
		}
		out = &rows[i]
	}
	if out == nil {
		return nil, "No matching active WMI instance"
	}
	if out.Level < 0 || out.Level > 100 {
		return nil, "Invalid brightness readback"
	}
	if !out.Writable {
		return out, "WMI read-only; brightness method unavailable"
	}
	// The existing WMI write helper also requires an unambiguous active row.
	if len(rows) != 1 {
		return out, "Multiple active WMI instances; control paused"
	}
	return out, ""
}
func privateDDCID092(p activeDisplay092, index int) string {
	if !p.Available || !externalTech092(p.Technology) || p.Source == "" || canonicalPath092(p.Path, false) == "" || index < 0 {
		return ""
	}
	h := sha256.Sum256([]byte(strings.ToUpper(p.Source) + "\x00" + canonicalPath092(p.Path, false) + fmt.Sprintf("\x00%d", index)))
	return fmt.Sprintf("DDC2:%x", h)
}
func sameDisplay092(a, b activeDisplay092) bool {
	return a.Available && b.Available && a.Technology == b.Technology && strings.EqualFold(a.Source, b.Source) && canonicalPath092(a.Path, false) != "" && canonicalPath092(a.Path, false) == canonicalPath092(b.Path, false)
}
func chooseWMILevel092(target int, levels []int) (int, bool) {
	if target < 0 || target > 100 {
		return 0, false
	}
	if len(levels) == 0 {
		return 0, false
	}
	best, dist := -1, 101
	for _, v := range levels {
		if v < 0 || v > 100 || (target >= 20 && v < 20) || (target < 20 && v != target) {
			continue
		}
		d := absInt(v - target)
		if d < dist || d == dist && v < best {
			best, dist = v, d
		}
	}
	return best, best >= 0
}
func chooseDDCValue092(lo, hi uint32, target int) (uint32, bool) {
	if target < 0 || target > 100 || hi <= lo {
		return 0, false
	}
	delta := uint64(hi - lo)
	raw := lo + uint32((delta*uint64(target)+50)/100)
	if target >= 20 {
		for raw < hi {
			v, ok := normalized(lo, raw, hi)
			if !ok {
				return 0, false
			}
			if v >= 20 {
				break
			}
			raw++
		}
	}
	if target < 20 {
		if actual, ok := normalized(lo, raw, hi); !ok || actual != target {
			return 0, false
		}
	}
	return raw, true
}

// A nonempty quantized level list with no value inside the user range is
// unavailable, not a continuous driver. Nil is the existing continuous case.
func boundedLevels092(levels []int, lo, hi int) ([]int, bool) {
	if len(levels) == 0 {
		return nil, true
	}
	out := make([]int, 0, len(levels))
	for _, v := range levels {
		if v >= lo && v <= hi {
			out = append(out, v)
		}
	}
	return out, len(out) > 0
}
func snapCalibration092(points, levels []int, lo, hi int) ([]int, bool) {
	if len(levels) == 0 {
		return points, true
	}
	within, ok := boundedLevels092(levels, lo, hi)
	if !ok {
		return nil, false
	}
	out := make([]int, 0, len(points))
	for _, n := range points {
		best, dist := 0, 1000
		for _, v := range within {
			d := absInt(v - n)
			if d < dist || d == dist && v < best {
				best, dist = v, d
			}
		}
		if len(out) > 0 && best <= out[len(out)-1] {
			return nil, false
		}
		out = append(out, best)
	}
	return out, true
}

func exactLevel092(n int, levels []int) bool {
	if n < 0 || n > 100 {
		return false
	}
	if len(levels) == 0 {
		return true
	}
	for _, v := range levels {
		if v == n {
			return true
		}
	}
	return false
}
