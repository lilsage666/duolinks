package main

import (
	"context"
	"errors"
	"net/http/httptest"
	"os"
	"path/filepath"
	"testing"
	"time"
)

func TestV40GrantsRestartIdentityAndIndependentScopes(t *testing.T) {
	addr := "10.77.0.4"
	token := "ABCDEFGHIJKLMNOPQRSTUVWX"
	alternate := "ZYXWVUTSRQPONMLKJIHGFEDC"
	file := filepath.Join(t.TempDir(), "auth.json")
	save := func(tok, ad string, b GrantBits) error {
		data, e := encodeGrantRecord(tok, ad, b)
		if e != nil {
			return e
		}
		return os.WriteFile(file, data, 0600)
	}
	invalidate := func() error { return os.Remove(file) }
	setup := func(tok, ad string, stats bool) (*App, *httptest.Server) {
		a, e := newApp(t.TempDir())
		if e != nil {
			t.Fatal(e)
		}
		a.token = tok
		a.alive = false
		a.grantSave = save
		a.grantInvalidate = invalidate
		a.stats.save = func(StatsDisk) error { return nil }
		if stats {
			_ = a.stats.setEnabled(true, time.Now())
		}
		a.catalog.Provider = func(context.Context) ([]installedApp, error) { return nil, nil }
		// Same scope opening function the actual native listener calls before Serve.
		var b GrantBits
		if data, e := os.ReadFile(file); e == nil {
			v, ok := decodeGrantRecord(data, tok, ad)
			if ok {
				b = v
			} else {
				_ = os.Remove(file)
			}
		}
		a.mu.Lock()
		a.alive = true
		a.stats.resetPhone()
		a.openGrantScopeLocked(ad, b)
		a.mu.Unlock()
		server := httptest.NewServer(a)
		t.Cleanup(server.Close)
		return a, server
	}
	a, s := setup(token, addr, true)
	assertStatus := func(a *App, s *httptest.Server, manual, statistics, remote, actions, launch, system, catalog bool) {
		t.Helper()
		code, m := req(t, s, a.token, "GET", "/v1/status", "", nil)
		if code != 200 {
			t.Fatal(code)
		}
		if m["light"].(map[string]any)["manualEnabled"] != manual || m["stats"].(map[string]any)["remoteEnabled"] != statistics || m["remoteEnabled"] != remote {
			t.Fatalf("status %+v", m)
		}
		code, w := req(t, s, a.token, "GET", "/v5/workbench", "", nil)
		if code != 200 || w["editorEnabled"] != actions || w["launchEnabled"] != launch || w["sysEnabled"] != system || m["appCatalogEnabled"] != catalog {
			t.Fatalf("workbench %+v", w)
		}
	}
	assertStatus(a, s, false, false, false, false, false, false, false)
	toggle := func(a *App, kind string, on bool) {
		t.Helper()
		a.mu.Lock()
		defer a.mu.Unlock()
		if e := a.updateGrantLocked(kind, on); e != nil {
			t.Fatal(e)
		}
	}
	toggle(a, "brightness", true)
	toggle(a, "stats", true)
	toggle(a, "remote", true)
	toggle(a, "actions", false)
	toggle(a, "launch", true)
	toggle(a, "catalog", true)
	assertStatus(a, s, true, true, true, false, true, false, true)
	// Stop disables runtime but the protected record is not modified, and no target/key/command is replayed.
	a.mu.Lock()
	a.alive = false
	a.stats.resetPhone()
	a.applyGrantsLocked(GrantBits{})
	a.mu.Unlock()
	if c, _ := req(t, s, token, "GET", "/v1/status", "", nil); c != 503 {
		t.Fatal("stopped service")
	}
	b, s2 := setup(token, addr, true)
	assertStatus(b, s2, true, true, true, false, true, false, true)
	if b.target != 0 || b.voiceTicket != nil || b.haveLux {
		t.Fatal("replayed stale action/target")
	}
	toggle(b, "brightness", false)
	toggle(b, "stats", false)
	toggle(b, "remote", false)
	toggle(b, "launch", false)
	toggle(b, "system", true)
	c, s3 := setup(token, addr, true)
	assertStatus(c, s3, false, false, false, false, false, true, false)
	toggle(c, "stats", true)
	d, s4 := setup(token, addr, false)
	assertStatus(d, s4, false, false, false, false, false, true, false)
	// Wrong and changed network is cleared; old scope cannot accidentally revive.
	toggle(d, "brightness", true)
	e, s5 := setup(token, "10.77.0.5", true)
	assertStatus(e, s5, false, false, false, false, false, false, false)
	f, s6 := setup(token, addr, true)
	assertStatus(f, s6, false, false, false, false, false, false, false)
	toggle(f, "brightness", true)
	g, s7 := setup(alternate, addr, true)
	assertStatus(g, s7, false, false, false, false, false, false, false)
	// Missing/corrupt configuration is closed.
	_ = os.WriteFile(file, []byte("{wrong"), 0600)
	h, s8 := setup(alternate, addr, true)
	assertStatus(h, s8, false, false, false, false, false, false, false)
}
func TestV40GrantFailureAndCalibrationSuspension(t *testing.T) {
	a, _ := newApp(t.TempDir())
	a.alive = true
	a.token = "ABCDEFGHIJKLMNOPQRSTUVWX"
	a.grantAddress = "10.77.0.4"
	a.grantSave = func(string, string, GrantBits) error { return nil }
	if e := a.updateGrantLocked("remote", true); e != nil {
		t.Fatal(e)
	}
	a.grantSuspendRemote = true
	a.remote = false
	a.actionEnabled = false
	a.cal.Active = true
	a.restoreSuspendedRemoteLocked()
	if a.remote {
		t.Fatal("restored during calibration")
	}
	a.cal.Active = false
	a.recovery = true
	a.restoreSuspendedRemoteLocked()
	if a.remote {
		t.Fatal("restored during recovery")
	}
	a.recovery = false
	a.restoreSuspendedRemoteLocked()
	if !a.remote || !a.actionEnabled || a.target != 0 {
		t.Fatal("not restored")
	}
	a.grantSave = func(string, string, GrantBits) error { return errors.New("disk") }
	invalidated := false
	a.grantInvalidate = func() error { invalidated = true; return nil }
	if e := a.updateGrantLocked("brightness", true); e == nil || a.manualPermission {
		t.Fatal("unsaved enable")
	}
	if e := a.updateGrantLocked("remote", false); e == nil || !invalidated || a.remote || a.actionEnabled || a.grants != (GrantBits{}) {
		t.Fatal("revocation failure not closed")
	}
}
