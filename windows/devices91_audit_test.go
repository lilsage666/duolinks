package main

import (
	"context"
	"crypto/tls"
	"encoding/json"
	"fmt"
	"io"
	"net/http"
	"net/http/httptest"
	"strings"
	"testing"
	"time"
)

func TestAudit91SecondaryMigrationDoesNotResetPrimary(t *testing.T) {
	a, s := testMulti91(t)
	x := reg91(t, a, s, aid91, "first", "")
	// A legacy peer is added as second, not as source.
	if tx91(t, s, "GET", "/v1/status", "", a.token, nil).code != 200 {
		t.Fatal("legacy second")
	}
	if tx91(t, s, "POST", "/v1/lux", aid91, x, map[string]int{"lux": 330}).code != 200 {
		t.Fatal("primary lux")
	}
	p := map[string]any{"enabled": true, "appForeground": false, "interactive": true, "motion": "unknown", "awayCandidate": true}
	if tx91(t, s, "POST", "/v6/presence", aid91, x, p).code != 200 {
		t.Fatal("primary presence")
	}
	y := reg91(t, a, s, bid91, "migrated", "legacy")
	if tx91(t, s, "GET", "/v1/status", bid91, y, nil).code != 200 {
		t.Fatal("migrated")
	}
	a.mu.Lock()
	defer a.mu.Unlock()
	if a.multi91.Primary != aid91 || !a.haveLux || a.lastLux != 330 || !a.presence.Candidate {
		t.Fatal("secondary migration interrupted primary")
	}
}

func TestAudit91SingleGrantPatchIsolation(t *testing.T) {
	a, s := testMulti91(t)
	x := reg91(t, a, s, aid91, "first", "")
	y := reg91(t, a, s, bid91, "second", "")
	for _, p := range []struct {
		id, key string
		on      bool
	}{{aid91, "remote", true}, {aid91, "actions", true}, {aid91, "system", true}, {bid91, "brightness", true}, {aid91, "remote", false}} {
		if e := a.patchGrant91(p.id, p.key, p.on); e != nil {
			t.Fatal(e)
		}
	}
	a.mu.Lock()
	A := a.multi91.Devices[a.multi91.find91(aid91)].Grants
	B := a.multi91.Devices[a.multi91.find91(bid91)].Grants
	a.mu.Unlock()
	if A != (GrantBits{System: true}) || B != (GrantBits{Brightness: true}) {
		t.Fatal("patch clobbered unrelated grants", A, B)
	}
	if tx91(t, s, "POST", "/v1/key", bid91, y, map[string]string{"key": "enter"}).code != 403 || tx91(t, s, "POST", "/v1/key", aid91, x, map[string]string{"key": "enter"}).code != 403 {
		t.Fatal("cross device input allowed")
	}
	if e := a.patchGrant91(aid91, "actions", true); e == nil {
		t.Fatal("child permission without parent")
	}
	if e := a.forget91(aid91); e != nil {
		t.Fatal(e)
	}
	a.mu.Lock()
	defer a.mu.Unlock()
	a.grantAddress = "192.168.1.2"
	a.grantSave = func(string, string, GrantBits) error { t.Fatal("unselected legacy grant saved"); return nil }
	a.grants = GrantBits{Remote: true}
	if a.selectedGrants91Locked() != (GrantBits{}) || a.updateGrantLocked("system", true) == nil {
		t.Fatal("fallback authorization without selection")
	}
}

// An authenticated but incomplete body is preempted by shutdown without
// allowing its old actor to cross into a restarted, same-token service.
func TestAudit91SlowBodyStopBarrier(t *testing.T) {
	a, s := testMulti91(t)
	x := reg91(t, a, s, aid91, "first", "")
	rd, wr := io.Pipe()
	defer wr.Close()
	req, _ := http.NewRequest("POST", s.URL+"/v1/lux", rd)
	req.Header.Set("Content-Type", "application/json")
	req.Header.Set("Authorization", "Bearer "+x)
	req.Header.Set("X-Duolinks-Device", aid91)
	done := make(chan int, 1)
	go func() {
		r, e := s.Client().Do(req)
		if e != nil {
			done <- 0
			return
		}
		defer r.Body.Close()
		done <- r.StatusCode
	}()
	go func() { _, _ = wr.Write([]byte("{\"lux\":")) }()
	until := time.Now().Add(2 * time.Second)
	for {
		a.mu.Lock()
		n := len(a.multi91.inflight)
		a.mu.Unlock()
		if n > 0 {
			break
		}
		if time.Now().After(until) {
			t.Fatal("request never admitted")
		}
		time.Sleep(5 * time.Millisecond)
	}
	stopped := make(chan struct{})
	go func() {
		a.lockStop91()
		a.mu.Lock()
		a.epoch++
		a.alive = false
		a.mu.Unlock()
		a.gate91.Unlock()
		close(stopped)
	}()
	select {
	case <-stopped:
	case <-time.After(2 * time.Second):
		t.Fatal("stop blocked by incomplete body")
	}
	a.mu.Lock()
	a.epoch++
	a.alive = true
	a.mu.Unlock()
	_ = wr.Close()
	select {
	case code := <-done:
		if code == 200 {
			t.Fatal("old body survived shutdown")
		}
	case <-time.After(2 * time.Second):
		t.Fatal("request not cancelled")
	}
	a.mu.Lock()
	defer a.mu.Unlock()
	if a.haveLux {
		t.Fatal("old sample published")
	}
}

// Hard-stalled output must not hold the device authorization lock.
type stuckWriter91 struct {
	header           http.Header
	started, release chan struct{}
}

func (s *stuckWriter91) Header() http.Header { return s.header }
func (s *stuckWriter91) WriteHeader(int)     {}
func (s *stuckWriter91) Write(b []byte) (int, error) {
	close(s.started)
	<-s.release
	return len(b), nil
}

func TestAudit91SlowResponseDoesNotBlockRevoke(t *testing.T) {
	a, s := testMulti91(t)
	x := reg91(t, a, s, aid91, "first", "")
	if e := a.patchGrant91(aid91, "launch", true); e != nil {
		t.Fatal(e)
	}
	r, _ := http.NewRequest("GET", s.URL+"/v5/workbench", nil)
	r.RemoteAddr = "127.0.0.1:59999"
	r.TLS = &tls.ConnectionState{Version: tls.VersionTLS12}
	r.Header.Set("Authorization", "Bearer "+x)
	r.Header.Set("X-Duolinks-Device", aid91)
	w := &stuckWriter91{make(http.Header), make(chan struct{}), make(chan struct{})}
	done := make(chan struct{})
	go func() { a.ServeHTTP(w, r); close(done) }()
	select {
	case <-w.started:
	case <-time.After(2 * time.Second):
		t.Fatal("response not started")
	}
	revoked := make(chan error, 1)
	go func() { revoked <- a.patchGrant91(aid91, "launch", false) }()
	select {
	case e := <-revoked:
		if e != nil {
			close(w.release)
			t.Fatal(e)
		}
	case <-time.After(2 * time.Second):
		close(w.release)
		t.Fatal("slow response blocked revocation")
	}
	close(w.release)
	<-done
}

func TestAudit91MaxSupportedResponses(t *testing.T) {
	a, s := testMulti91(t)
	x := reg91(t, a, s, aid91, "first", "")
	a.mu.Lock()
	a.catalog.Provider = func(context.Context) ([]installedApp, error) { return nil, nil }
	a.stats.mu.Lock()
	a.stats.disk.Enabled = true
	now := a.clock()
	day := blankStatsDay(localDate(now), now)
	for i := 0; i < 288; i++ {
		day.Light = append(day.Light, StatsLight{i * 5, 1000000, 10000})
	}
	a.stats.disk.Days[day.Date] = day
	a.stats.mu.Unlock()
	a.mu.Unlock()
	if e := a.grant91(aid91, GrantBits{Stats: true, Launch: true, Catalog: true}); e != nil {
		t.Fatal(e)
	}
	a.mu.Lock()
	a.catalog.Loaded = now
	a.catalog.Revision = "fixture"
	for i := 0; i < 61; i++ {
		a.catalog.Entries = append(a.catalog.Entries, catalogEntry{installedApp{Label: fmt.Sprintf("%02d%s", i, strings.Repeat("&", 98)), Path: fmt.Sprintf("C:\\private_audit\\app%d.exe", i), Icon: strings.Repeat("/", 3000)}, fmt.Sprintf("%024d", i)})
	}
	for i := 0; i < 32; i++ {
		a.actions = append(a.actions, Action{ID: fmt.Sprintf("app.%d", i), Kind: "launch", Label: strings.Repeat("&", 100), Icon: strings.Repeat("/", 3000), Value: "C:\\private_audit\\app.exe"})
	}
	a.mu.Unlock()
	page := tx91(t, s, "GET", "/v10/apps/catalog?limit=60", aid91, x, nil)
	if page.code != 200 || len(page.body["items"].([]any)) != 60 || page.body["nextOffset"] != float64(60) {
		t.Fatal("valid maximal page failed", page.code)
	}
	raw, _ := json.Marshal(page.body)
	if strings.Contains(string(raw), "private_audit") {
		t.Fatal("private path leaked")
	}
	next := tx91(t, s, "GET", "/v10/apps/catalog?limit=60&offset=60", aid91, x, nil)
	if next.code != 200 || len(next.body["items"].([]any)) != 1 {
		t.Fatal("pagination failed")
	}
	if tx91(t, s, "GET", "/v10/apps/catalog?limit=61", aid91, x, nil).code != 400 {
		t.Fatal("invalid limit accepted")
	}
	wb := tx91(t, s, "GET", "/v5/workbench", aid91, x, nil)
	if wb.code != 200 || len(wb.body["actions"].([]any)) != 32 {
		t.Fatal("valid max workbench payload failed", wb.code)
	}
	stats := tx91(t, s, "GET", "/v11/stats", aid91, x, nil)
	if stats.code != 200 || len(stats.body["light"].([]any)) != 288 {
		t.Fatal("full day response failed", stats.code)
	}
	status := tx91(t, s, "GET", "/v1/status", aid91, x, nil)
	if status.code != 200 {
		t.Fatal("subsequent update")
	}
	// No successful/truncated partial data even if a future route overflows.
	b := &bufferedResponse91{header: make(http.Header)}
	b.WriteHeader(200)
	if _, e := b.Write(make([]byte, 1<<20+1)); e == nil {
		t.Fatal("overflow accepted")
	}
	rec := httptest.NewRecorder()
	b.send91(rec)
	if rec.Code != 500 || !strings.Contains(rec.Body.String(), "response too large") {
		t.Fatal("overflow not explicit")
	}
}
