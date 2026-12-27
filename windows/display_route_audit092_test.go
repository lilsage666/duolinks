package main

import (
	"strings"
	"testing"
)

const monitorIFace092 = "{e6f07b5f-ee97-4a90-b076-33f57bf4eaa7}"

func pathFixture092(instance string) string {
	return `\\?\DISPLAY#SHP1234#` + instance + "#" + monitorIFace092
}
func TestDisplayRoute092IndependentIdentity(t *testing.T) {
	p := activeDisplay092{Source: `\\.\DISPLAY1`, Path: pathFixture092("5&abc123&0&UID1"), Technology: 11, Available: true}
	good := readBacklight092{Instance: `display\shp1234\5&ABC123&0&UID1_0`, Level: 45, Levels: []int{0, 30, 100}, Writable: true}
	stale := good
	stale.Instance = `DISPLAY\SHP1234\5&abc123&0&UID2_0`
	if row, why := matchWMI092(p, []readBacklight092{good}); row == nil || why != "" || row.Instance != good.Instance {
		t.Fatal("exact WMI match rejected", why)
	}
	if row, _ := matchWMI092(p, []readBacklight092{stale}); row != nil {
		t.Fatal("same model wrong instance accepted")
	}
	if row, why := matchWMI092(p, []readBacklight092{good, stale}); row == nil || why == "" {
		t.Fatal("ambiguous active rows writable")
	}
	nonWritable := good
	nonWritable.Writable = false
	if row, why := matchWMI092(p, []readBacklight092{nonWritable}); row == nil || why == "" {
		t.Fatal("missing write method accepted")
	}
	duplicate := good
	duplicate.Instance = `DISPLAY\SHP1234\5&abc123&0&UID1_1`
	if row, _ := matchWMI092(p, []readBacklight092{good, duplicate}); row != nil {
		t.Fatal("duplicate same instance accepted")
	}
	ext := p
	ext.Technology = 5
	if row, _ := matchWMI092(ext, []readBacklight092{good}); row != nil {
		t.Fatal("external routed to WMI")
	}
	id := privateDDCID092(ext, 0)
	if !strings.HasPrefix(id, "DDC2:") || strings.Contains(id, "UID") {
		t.Fatal("raw ID leaked")
	}
	other := ext
	other.Path = pathFixture092("5&abc123&0&UID2")
	if sameDisplay092(ext, other) || privateDDCID092(other, 0) == id {
		t.Fatal("hot-swapped same model reused ID")
	}
	// Miracast/indirect/unknown cannot use native hardware control.
	for _, tech := range []uint32{15, 16, 17, 0xffffffff} {
		x := ext
		x.Technology = tech
		if privateDDCID092(x, 0) != "" || matchable092(x, good) {
			t.Fatalf("unsafe connector %d", tech)
		}
	}
}
func matchable092(p activeDisplay092, r readBacklight092) bool {
	v, _ := matchWMI092(p, []readBacklight092{r})
	return v != nil
}
func TestDisplayRoute092IndependentQuantization(t *testing.T) {
	for _, target := range []int{20, 21, 50, 100} {
		if v, ok := chooseWMILevel092(target, []int{0, 50, 100}); !ok || v < 20 || v > 100 {
			t.Fatal("unsafe WMI level", target, v)
		}
		for _, rangePair := range [][2]uint32{{0, 1}, {10, 12}, {0, 4}, {10, 110}, {0, 4294967295}} {
			raw, ok := chooseDDCValue092(rangePair[0], rangePair[1], target)
			if !ok {
				t.Fatal("DDC level absent", rangePair, target)
			}
			v, ok := normalized(rangePair[0], raw, rangePair[1])
			if !ok || v < 20 || v > 100 {
				t.Fatal("unsafe DDC level", rangePair, target, v)
			}
		}
	}
	if _, ok := chooseWMILevel092(10, []int{0, 20, 100}); ok {
		t.Fatal("non-exact WMI original restore")
	}
	if _, ok := chooseDDCValue092(0, 1, 10); ok {
		t.Fatal("non-exact DDC original restore")
	}
	if raw, ok := chooseDDCValue092(0, 100, 10); !ok || raw != 10 {
		t.Fatal("exact DDC original not recoverable")
	}
}

func TestDisplayRoute092RangeAndCalibrationQuantization(t *testing.T) {
	if _, ok := boundedLevels092([]int{0, 50, 100}, 20, 40); ok {
		t.Fatal("unreachable user range accepted")
	}
	if got, ok := boundedLevels092([]int{0, 30, 50, 90, 100}, 25, 60); !ok || len(got) != 2 || got[0] != 30 || got[1] != 50 {
		t.Fatal(got, ok)
	}
	if _, ok := snapCalibration092([]int{20, 33, 46, 60}, []int{0, 50, 100}, 20, 60); ok {
		t.Fatal("duplicated/unsafe calibration points")
	}
	if got, ok := snapCalibration092([]int{20, 40, 60, 80}, []int{0, 20, 40, 60, 80, 100}, 20, 80); !ok || len(got) != 4 {
		t.Fatal(got, ok)
	}
	if exactLevel092(45, []int{0, 50, 100}) || !exactLevel092(0, []int{0, 50, 100}) {
		t.Fatal("incorrect exact recovery check")
	}
}

// Real controller entry points refuse unsupported user ranges without even
// invoking the fake native writer. A reachable automatic step uses exact
// dispatch rather than the quantizing manual path.
func TestDisplayRoute092ControllerRangeAndExactDispatch(t *testing.T) {
	r := newFakeRamp(t, 100)
	a := r.a
	r.levels = []int{0, 50, 100}
	a.min = 20
	a.max = 40
	a.manualPermission = true
	a.display, _ = a.queryFn()
	normal := a.stepFn
	exactCalls := 0
	normalCalls := 0
	a.stepFn = func(id string, n int) (DisplayState, error) { normalCalls++; return normal(id, n) }
	a.exactStepFn = func(id string, n int) (DisplayState, error) {
		exactCalls++
		if n != 50 {
			t.Fatalf("out-of-range automatic level %d", n)
		}
		return normal(id, n)
	}
	r.lux(5)
	for i := 0; i < 8; i++ {
		r.step(rampInterval)
	}
	if len(r.writes) != 0 || a.lightStatusLocked(r.now).Recommended != nil {
		t.Fatal("unattainable range endorsed or written")
	}
	if _, code, e := a.applyHold(a.token, holdReq("start", "measure", "forever", 0, false)); code != 409 || e == nil || len(r.writes) != 0 {
		t.Fatal("unreachable measured hold")
	}
	a.max = 60
	for i := 0; i < 8; i++ {
		r.step(rampInterval)
	}
	if exactCalls == 0 || normalCalls != 0 || r.cur != 50 {
		t.Fatal("verified automatic level did not use exact dispatch", exactCalls, normalCalls, r.cur)
	}
}
