//go:build windows && amd64

package main

import (
	"context"
	"testing"
	"time"
)

// Aggregates actual local metadata only. Never persists config, starts any
// discovered application, exposes names/paths, or changes Windows settings.
func TestV37NativeCatalogReadOnly(t *testing.T) {
	ctx, cancel := context.WithTimeout(context.Background(), 40*time.Second)
	defer cancel()
	rows, e := enumerateInstalledApps(ctx)
	if e != nil {
		t.Fatal("bounded read-only discovery failed", e)
	}
	r := normalizedCatalog(rows)
	ready, unknown, icons := 0, 0, 0
	for _, v := range r {
		if v.Path == "" {
			unknown++
			continue
		}
		if _, e := verifiedLaunchPath(v.Path); e != nil {
			t.Fatal("discovered entry no longer validates")
		}
		ready++
		if v.Icon != "" {
			icons++
		}
	}
	t.Logf("Actual local read-only catalogue: total=%d verified=%d display-only=%d extracted-icons=%d (no names/paths transmitted; no launches or writes)", len(r), ready, unknown, icons)
	if ready == 0 {
		t.Fatal("no verified local executable entry")
	}
	for _, p := range []string{`\\server\share\app.exe`, `C:\Windows\System32\cmd.exe`, `C:\Windows\regedit.exe`, `C:\Windows\System32\notepad.exe --bad`, `C:\fake\a.exe:stream`} {
		if _, e := verifiedLaunchPath(p); e == nil {
			t.Fatal("unsafe path accepted")
		}
	}
}
