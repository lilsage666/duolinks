//go:build windows && amd64

package main

import (
	"bytes"
	"os"
	"path/filepath"
	"testing"
)

// Isolated user-scope DPAPI, no production configuration, listener, display, input or app launch.
func TestV091NativeIsolatedPersistence(t *testing.T) {
	if qaReadOnly {
		t.Skip("this fixture requires a writable temporary directory")
	}
	oldDir := lightDir
	lightDir = t.TempDir()
	defer func() { lightDir = oldDir }()
	n := Registry91{Version: 91, Primary: aid91, LegacyOff: true, Devices: []Device91{{ID: aid91, Name: "fixture A", Digest: digest91("fixture-a"), Grants: GrantBits{Remote: true, Actions: true}}, {ID: bid91, Name: "fixture B", Digest: digest91("fixture-b"), Grants: GrantBits{Stats: true}}}}
	if e := saveRegistry91(n); e != nil {
		t.Fatal(e)
	}
	raw, e := os.ReadFile(filepath.Join(lightDir, "paired-devices-v91.dpapi"))
	if e != nil || bytes.Contains(raw, []byte("fixture A")) {
		t.Fatal("record was not protected")
	}
	r, e := loadRegistry91(false)
	if e != nil || r.Primary != aid91 || r.Devices[0].Grants != n.Devices[0].Grants || r.Devices[1].Grants != n.Devices[1].Grants || !r.LegacyOff {
		t.Fatal("could not restore device-specific grants", e)
	}
	a, e := newSecureTransport(lightDir, 8765)
	if e != nil {
		t.Fatal(e)
	}
	b, e := newSecureTransport(lightDir, 8765)
	if e != nil || a.Pin != b.Pin || a.ServerID != b.ServerID {
		t.Fatal("Windows TLS identity did not survive reopen", e)
	}
}
