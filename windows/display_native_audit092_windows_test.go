//go:build windows && amd64 && qareadonly

package main

import (
	"os"
	"strings"
	"testing"
)

// Explicit, separately compiled native QA only. Never initializes App or
// calls a display setter. Do not run this on routine Go tests.
func TestDisplayNative092ReadOnlyWMI(t *testing.T) {
	if os.Getenv("DUOLINKS_READONLY_DEVICE_QA") != "1" {
		t.Skip("explicit read-only device QA required")
	}
	if !qaReadOnly {
		t.Fatal("read-only build required")
	}
	defer closeFastWMI()
	paths, err := activePaths092()
	if err != nil {
		t.Fatal("active display topology unavailable (no writes)")
	}
	if len(paths) != 1 {
		t.Skipf("active paths=%d; singleton read-only WMI fixture not applicable", len(paths))
	}
	panel := paths[0]
	if !panel.Available || !internalTech092(panel.Technology) {
		t.Skip("single internal display not confirmed; no WMI/DDC probe attempted")
	}
	code := "unknown"
	pieces := strings.Split(canonicalPath092(panel.Path, false), "\\")
	if len(pieces) == 3 {
		// Canonical EDID product model code, never the instance/connector path.
		if v := safeMonitorModel092(pieces[1]); v != "" {
			code = v
		}
	}
	rows, err := readWMI092()
	if err != nil {
		t.Fatal("read-only WMI probe unavailable")
	}
	matching, why := matchWMI092(panel, rows)
	if matching == nil || why != "" {
		t.Fatal("exact display identity and WMI control capability not confirmed")
	}
	if _, ok := chooseWMILevel092(20, matching.Levels); !ok {
		t.Fatal("WMI safe levels unavailable")
	}
	state, err := hardwareRead()
	if err != nil || state.ID != "WMI:"+matching.Instance || state.Count != 1 || state.Total != 1 || state.Actual == nil {
		t.Fatal("verified singleton WMI read route not confirmed (identity/readback withheld)")
	}
	// Values are read into memory solely to verify capability; never print raw
	// IDs, display paths or actual brightness. Internal hardwareRead dispatches
	// exclusively to WMI; this test calls no DDC survey or setter.
	t.Logf("active_paths=1 model_code=%s connector=%s route=WMI matched=true readable=true levels=%d hardware_writes=0", code, connector092(panel.Technology), len(state.Levels))
}
