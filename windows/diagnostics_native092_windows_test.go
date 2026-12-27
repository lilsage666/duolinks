//go:build windows && amd64 && qareadonly

package main

import (
	"os"
	"strings"
	"testing"
	"time"
)

func TestNativeDiagnostics092ReadOnly(t *testing.T) {
	if os.Getenv("DUOLINKS_READONLY_DEVICE_QA") != "1" || !qaReadOnly {
		t.Skip("explicit read-only device QA required")
	}
	inv := inventory092()
	rows := checkDisplays092(inv)
	if len(rows) == 0 {
		t.Fatal("no diagnostic rows")
	}
	report := generateDiagReport092(rows, time.Now().UTC().Format("2006-01-02 15:04 UTC"), nil)
	if !safeDiagReport092(report) {
		t.Fatal("diagnostic export failed privacy filter")
	}
	for _, r := range rows {
		// Only allow the already-redacted public monitor model, route, capability
		// and coarse errors; no raw paths/ID, actual brightness, user data.
		if r.Group == "display" || r.Group == "brightness" || r.Group == "warmth" {
			if strings.Contains(r.ID, "display.") || r.ID == "topology" || r.ID == "gamma.ramp" {
				t.Logf("%s [%s] %s", r.ID, r.Status, r.Value)
			}
		}
	}
}
