package main

import (
	"bytes"
	"context"
	"encoding/json"
	"net"
	"net/http"
	"net/http/httptest"
	"os"
	"path/filepath"
	"strings"
	"sync"
	"testing"
	"time"
)

const aid91 = "7a40aaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa"
const bid91 = "7a40bbbb-bbbb-4bbb-8bbb-bbbbbbbbbbbb"

type testHTTP91 struct {
	code int
	body map[string]any
}

func testMulti91(t *testing.T) (*App, *httptest.Server) {
	t.Helper()
	a, e := newApp(t.TempDir())
	if e != nil {
		t.Fatal(e)
	}
	a.alive = true
	a.multi91 = &devices91{Registry91: Registry91{Version: 91}, save: func(Registry91) error { return nil }, live: map[string]*live91{}, host: "127.0.0.1", port: 8766, pin: "fixture", serverID: "fixture"}
	s := httptest.NewTLSServer(a)
	t.Cleanup(s.Close)
	return a, s
}
func tx91(t *testing.T, s *httptest.Server, method, path, id, tok string, body any) testHTTP91 {
	t.Helper()
	b, _ := json.Marshal(body)
	r, e := http.NewRequest(method, s.URL+path, bytes.NewReader(b))
	if e != nil {
		t.Fatal(e)
	}
	r.Header.Set("Content-Type", "application/json")
	if id != "" {
		r.Header.Set("X-Duolinks-Device", id)
	}
	if tok != "" {
		r.Header.Set("Authorization", "Bearer "+tok)
	}
	v, e := s.Client().Do(r)
	if e != nil {
		t.Error(e)
		return testHTTP91{}
	}
	defer v.Body.Close()
	var m map[string]any
	if json.NewDecoder(v.Body).Decode(&m) != nil {
		t.Error("invalid response")
	}
	return testHTTP91{v.StatusCode, m}
}
func reg91(t *testing.T, a *App, s *httptest.Server, id, name, mig string) string {
	t.Helper()
	if e := a.beginPair91(mig); e != nil {
		t.Fatal(e)
	}
	p := map[string]any{"id": id, "name": name, "code": a.multi91.invite.code}
	out := tx91(t, s, "POST", "/v91/pair", "", "", p)
	tok, _ := out.body["token"].(string)
	if out.code != 200 || len(tok) < 32 {
		t.Fatal("registration failed", out.code)
	}
	if tx91(t, s, "POST", "/v91/pair", "", "", p).code != 403 {
		t.Fatal("one-use invitation accepted twice")
	}
	return tok
}
func TestDevices91TwoClients(t *testing.T) {
	a, s := testMulti91(t)
	x := reg91(t, a, s, aid91, "phone A", "")
	y := reg91(t, a, s, bid91, "phone B", "")
	if x == y || a.beginPair91("") == nil {
		t.Fatal("capacity")
	}
	if tx91(t, s, "GET", "/v1/status", aid91, y, nil).code != 401 || tx91(t, s, "GET", "/v1/status", bid91, x, nil).code != 401 {
		t.Fatal("credential scope")
	}
	if e := a.grant91(aid91, GrantBits{Remote: true, Actions: true, System: true}); e != nil {
		t.Fatal(e)
	}
	l := tx91(t, s, "GET", "/v5/workbench", aid91, x, nil)
	if l.code != 200 || l.body["sysEnabled"] != true {
		t.Fatal(l)
	}
	l = tx91(t, s, "GET", "/v5/workbench", bid91, y, nil)
	if l.code != 200 || l.body["sysEnabled"] != false || len(l.body["actions"].([]any)) != 0 {
		t.Fatal("secondary permissions")
	}
	if tx91(t, s, "POST", "/v5/workbench/run", bid91, y, map[string]any{"ids": []string{"sys.mute"}}).code != 403 {
		t.Fatal("action scope")
	}
	if tx91(t, s, "POST", "/v4/brightness", bid91, y, nil).code != 403 {
		t.Fatal("second brightness")
	}
	var wg sync.WaitGroup
	for _, p := range []struct {
		id, tok string
		v       int
	}{{aid91, x, 150}, {bid91, y, 900}} {
		p := p
		wg.Add(1)
		go func() {
			defer wg.Done()
			for i := 0; i < 10; i++ {
				if tx91(t, s, "POST", "/v1/lux", p.id, p.tok, map[string]int{"lux": p.v}).code != 200 {
					t.Error("sample")
				}
			}
		}()
	}
	wg.Wait()
	if !a.haveLux || a.lastLux != 150 {
		t.Fatal("wrong primary lux")
	}
	present := map[string]any{"enabled": true, "appForeground": false, "interactive": true, "motion": "unknown", "awayCandidate": true}
	if tx91(t, s, "POST", "/v6/presence", bid91, y, present).code != 200 || a.presence.Candidate {
		t.Fatal("wrong presence")
	}
	if e := a.select91(bid91); e != nil || a.haveLux {
		t.Fatal("source switch reused stale data")
	}
	tx91(t, s, "POST", "/v1/lux", aid91, x, map[string]int{"lux": 100})
	if a.haveLux {
		t.Fatal("old source took over")
	}
	tx91(t, s, "POST", "/v1/lux", bid91, y, map[string]int{"lux": 850})
	if a.lastLux != 850 {
		t.Fatal("new source")
	}
	if e := a.forget91(bid91); e != nil || a.haveLux || a.multi91.Primary != "" {
		t.Fatal("forget fallback")
	}
	if tx91(t, s, "GET", "/v1/status", bid91, y, nil).code != 401 {
		t.Fatal("device still authorized")
	}
	if e := a.grant91(aid91, GrantBits{}); e != nil {
		t.Fatal(e)
	}
	if tx91(t, s, "POST", "/v5/workbench/run", aid91, x, map[string]any{"ids": []string{"sys.mute"}}).code != 403 {
		t.Fatal("grant not revoked")
	}
}
func TestDevices91ExplicitMigration(t *testing.T) {
	a, s := testMulti91(t)
	old := a.token
	a.grants = GrantBits{Remote: true, Actions: true}
	if tx91(t, s, "GET", "/v1/status", "", old, nil).code != 200 {
		t.Fatal("legacy")
	}
	if a.multi91.Primary != legacy91 {
		t.Fatal("legacy missing")
	}
	if a.beginPair91("") != nil {
		t.Fatal("invite")
	}
	a.multi91.invite.until = time.Now().Add(-time.Second)
	if tx91(t, s, "POST", "/v91/pair", "", "", map[string]any{"id": aid91, "name": "A", "code": a.multi91.invite.code}).code != 403 {
		t.Fatal("expired")
	}
	x := reg91(t, a, s, aid91, "A", "legacy")
	if tx91(t, s, "GET", "/v1/status", "", old, nil).code != 401 || !a.multi91.LegacyOff || a.multi91.Primary != aid91 || !a.multi91.Devices[0].Grants.Actions {
		t.Fatal("migration")
	}
	if tx91(t, s, "GET", "/v1/status", aid91, x, nil).code != 200 {
		t.Fatal("new slot")
	}
	b, e := json.Marshal(a.multi91.Registry91)
	if e != nil || strings.Contains(string(b), x) || strings.Contains(string(b), old) {
		t.Fatal("credential disclosure")
	}
	var restored Registry91
	if json.Unmarshal(b, &restored) != nil || !restored.valid91() || restored.Primary != aid91 {
		t.Fatal("persistent registry")
	}
}
func TestDevices91JVMBridge(t *testing.T) {
	path := os.Getenv("DUO91_TEST_INVITE")
	if path == "" {
		t.Skip("manual cross-client fixture")
	}
	a, e := newApp(t.TempDir())
	if e != nil {
		t.Fatal(e)
	}
	a.alive = true
	tr, e := loadSecureTransport(t.TempDir(), 0, func(b []byte, on bool) ([]byte, error) { return append([]byte{}, b...), nil })
	if e != nil {
		t.Fatal(e)
	}
	tr.Port = 0
	bind := os.Getenv("DUO91_TEST_HOST")
	if bind == "" {
		bind = "127.0.0.1"
	}
	handle := http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		host, _, _ := net.SplitHostPort(r.RemoteAddr)
		if host != bind {
			fail(w, 403, "local QA only")
			return
		}
		a.ServeHTTP(w, r)
	})
	if e = tr.listenAt(handle, bind, 0); e != nil {
		t.Fatal(e)
	}
	defer tr.Close()
	port := tr.listener.Addr().(*net.TCPAddr).Port
	a.multi91 = &devices91{Registry91: Registry91{Version: 91}, save: func(Registry91) error { return nil }, live: map[string]*live91{}, host: bind, port: port, pin: tr.Pin, serverID: tr.ServerID}
	defer os.Remove(path)
	defer os.Remove(strings.TrimSuffix(path, filepath.Ext(path)) + "-2.json")
	for i := 0; i < 2; i++ {
		if e = a.beginPair91(""); e != nil {
			t.Fatal(e)
		}
		p := path
		if i == 1 {
			p = strings.TrimSuffix(path, filepath.Ext(path)) + "-2.json"
		}
		a.mu.Lock()
		body := a.multi91.invite.text
		a.mu.Unlock()
		if e = os.WriteFile(p, []byte(body), 0600); e != nil {
			t.Fatal(e)
		}
		t.Log("waiting for client", i+1)
		until := time.Now().Add(175 * time.Second)
		for {
			a.mu.Lock()
			n := len(a.multi91.Devices)
			a.mu.Unlock()
			if n >= i+1 {
				break
			}
			if time.Now().After(until) {
				t.Fatal("pair timed out")
			}
			time.Sleep(time.Second)
		}
	}
	time.Sleep(10 * time.Second)
}
func TestDevices91LegacyIsolationInRuntimeUnion(t *testing.T) {
	a, s := testMulti91(t)
	a.stats.save = func(StatsDisk) error { return nil }
	if e := a.stats.setEnabled(true, time.Now()); e != nil {
		t.Fatal(e)
	}
	old := a.token
	if tx91(t, s, "GET", "/v1/status", "", old, nil).code != 200 {
		t.Fatal("legacy")
	}
	y := reg91(t, a, s, bid91, "B", "")
	if e := a.grant91(bid91, GrantBits{Remote: true, Actions: true, System: true, Stats: true}); e != nil {
		t.Fatal(e)
	}
	if !a.remote || !a.sysEnabled {
		t.Fatal("fixture must enable aggregate runtime")
	}
	for _, p := range []struct{ m, path string }{{"GET", "/v11/stats"}, {"POST", "/v5/workbench/run"}, {"POST", "/v1/key"}} {
		if tx91(t, s, p.m, p.path, "", old, nil).code != 403 {
			t.Fatal("legacy inherited", p.path)
		}
	}
	if tx91(t, s, "GET", "/v11/stats", bid91, y, nil).code != 200 {
		t.Fatal("authorized secure B")
	}
	x := reg91(t, a, s, aid91, "A", legacy91)
	if a.multi91.Devices[a.multi91.find91(aid91)].Grants != (GrantBits{}) || tx91(t, s, "GET", "/v11/stats", aid91, x, nil).code != 403 {
		t.Fatal("inherited privileges on migration")
	}
}

func TestDevices91RevokeDuringVoice(t *testing.T) {
	a, s := testMulti91(t)
	x := reg91(t, a, s, aid91, "A", "")
	if e := a.grant91(aid91, GrantBits{Remote: true, Actions: true}); e != nil {
		t.Fatal(e)
	}
	started := make(chan struct{})
	release := make(chan struct{})
	insert := make(chan bool, 1)
	a.followForeground = false
	a.target = 15
	a.sessionFn = func() bool { return true }
	a.focusFn = func(uintptr) uintptr { return 20 }
	a.voiceReady = func() bool { return true }
	a.insertFn = func(uintptr, uintptr, string) error { insert <- true; return nil }
	a.voiceFn = func(ctx context.Context, path string) (string, error) {
		close(started)
		<-release
		return "fixture", nil
	}
	done := make(chan int, 1)
	go func() {
		r, _ := http.NewRequest("POST", s.URL+"/v2/voice", bytes.NewReader(wav()))
		r.Header.Set("Authorization", "Bearer "+x)
		r.Header.Set("X-Duolinks-Device", aid91)
		r.Header.Set("Content-Type", "audio/wav")
		out, e := s.Client().Do(r)
		if e != nil {
			done <- 0
			return
		}
		defer out.Body.Close()
		done <- out.StatusCode
	}()
	select {
	case <-started:
	case <-time.After(3 * time.Second):
		t.Fatal("ASR did not start")
	}
	rev := make(chan error, 1)
	go func() { rev <- a.grant91(aid91, GrantBits{}) }()
	select {
	case e := <-rev:
		if e != nil {
			t.Fatal(e)
		}
	case <-time.After(time.Second):
		close(release)
		t.Fatal("revoke blocked on ASR")
	}
	close(release)
	if code := <-done; code != 403 {
		t.Fatal("revoked voice returned", code)
	}
	select {
	case <-insert:
		t.Fatal("revoked voice inserted text")
	default:
	}
}
