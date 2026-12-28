package main

import (
	"bytes"
	"context"
	"encoding/binary"
	"encoding/json"
	"io"
	"math"
	"net/http"
	"net/http/httptest"

	"testing"
	"time"
)

func fixture(t *testing.T) (*App, *httptest.Server) {
	t.Helper()
	a, e := newApp(t.TempDir())
	if e != nil {
		t.Fatal(e)
	}
	a.alive = true
	s := httptest.NewServer(a)
	t.Cleanup(s.Close)
	return a, s
}
func req(t *testing.T, s *httptest.Server, token, method, path, ct string, body []byte) (int, map[string]any) {
	t.Helper()
	r, e := http.NewRequest(method, s.URL+path, bytes.NewReader(body))
	if e != nil {
		t.Fatal(e)
	}
	r.Header.Set("Authorization", "Bearer "+token)
	if ct != "" {
		r.Header.Set("Content-Type", ct)
	}
	res, e := s.Client().Do(r)
	if e != nil {
		t.Fatal(e)
	}
	defer res.Body.Close()
	var m map[string]any
	if e = json.NewDecoder(res.Body).Decode(&m); e != nil {
		t.Fatal(e)
	}
	return res.StatusCode, m
}
func TestPairing(t *testing.T) {
	a, s := fixture(t)
	if len(a.token) < 16 {
		t.Fatal("token too short")
	}
	code, m := req(t, s, a.token, "GET", "/v1/status", "", nil)
	if code != 200 || m["ok"] != true || m["remoteEnabled"] != false {
		t.Fatalf("%d %#v", code, m)
	}
	code, _ = req(t, s, "unpaired", "GET", "/v1/status", "", nil)
	if code != 401 {
		t.Fatal(code)
	}
	nt, _ := newToken()
	if nt == a.token {
		t.Fatal("repeated token")
	}
}
func TestLuxTiming(t *testing.T) {
	a, s := fixture(t)
	count := 0
	a.setFn = func(level int) (string, error) {
		count++
		if level < 20 || level > 100 {
			t.Fatal(level)
		}
		return "simulated", nil
	}
	for _, z := range []string{"{}", "{\"lux\":-1}", "{\"lux\":1000001}", "{\"lux\":null}", "{\"lux\":3}{}"} {
		c, _ := req(t, s, a.token, "POST", "/v1/lux", "application/json", []byte(z))
		if c != 400 {
			t.Fatal(z, c)
		}
	}
	c, _ := req(t, s, a.token, "POST", "/v1/lux", "application/json", []byte("{\"lux\":405.8}"))
	if c != 200 {
		t.Fatal(c)
	}
	a.tick()
	a.tick()
	if count != 1 {
		t.Fatal(count)
	}
	a.mu.Lock()
	a.lastApply = time.Time{}
	a.lastSeen = time.Now().Add(-13 * time.Second)
	a.ema = 1
	a.mu.Unlock()
	a.tick()
	if count != 1 {
		t.Fatal("stale sample applied")
	}
	a.sample(100)
	a.mu.Lock()
	a.auto = false
	a.mu.Unlock()
	a.tick()
	if count != 1 {
		t.Fatal("pause ignored")
	}
}
func TestLuxCurve(t *testing.T) {
	prev := 0
	for _, x := range []float64{0, 2, 20, 100, 500, 1000, 1500, 10000, 1e6} {
		v := mapLux(x, 20, 85)
		if v < prev || v < 20 || v > 85 {
			t.Fatal(v)
		}
		prev = v
	}
	if mapLux(0, 20, 85) != 20 || mapLux(1500, 20, 85) != 85 {
		t.Fatal("bounds")
	}
	a, _ := newApp(t.TempDir())
	now := time.Unix(1750000000, 0)
	a.clockFn = func() time.Time { return now }
	a.sample(10)
	now = now.Add(time.Second)
	a.sample(1000)
	// A single large jump must not replace the baseline. log/expm1
	// round trips are not an observable change in illuminance.
	if math.Abs(a.ema-10) > 1e-9 || a.filterInput != 10 {
		t.Fatalf("single outlier: ema=%v input=%v", a.ema, a.filterInput)
	}
	now = now.Add(200 * time.Millisecond)
	a.sample(1000)
	if a.filterInput != 1000 {
		t.Fatalf("confirmed jump not accepted: input=%v", a.filterInput)
	}
	now = now.Add(100 * time.Millisecond)
	a.advanceFilterLocked(now)
	if a.ema <= 10 || a.ema >= 1000 || math.IsNaN(a.ema) {
		t.Fatal(a.ema)
	}
}
func TestFixedKeys(t *testing.T) {
	a, s := fixture(t)
	a.sessionFn = func() bool { return true }
	n := 0
	a.keyFn = func(_ uintptr, k string) error { n++; return nil }
	post := func(k string) int {
		c, _ := req(t, s, a.token, "POST", "/v1/key", "application/json", []byte("{\"key\":\""+k+"\"}"))
		return c
	}
	if post("enter") != 403 || post("f13") != 400 {
		t.Fatal("gate")
	}
	a.mu.Lock()
	a.target = 9
	a.remote = true
	a.mu.Unlock()
	for _, k := range []string{"up", "down", "enter", "tab", "escape", "ctrl_c"} {
		a.mu.Lock()
		a.lastKey = time.Time{}
		a.mu.Unlock()
		if post(k) != 200 {
			t.Fatal(k)
		}
	}
	if n != 6 || post("down") != 429 {
		t.Fatal("debounce")
	}
	a.mu.Lock()
	a.remote = false
	a.mu.Unlock()
	if post("enter") != 403 {
		t.Fatal("not revoked")
	}
}
func wav() []byte {
	b := make([]byte, 44+3200)
	copy(b, "RIFF")
	binary.LittleEndian.PutUint32(b[4:], uint32(len(b)-8))
	copy(b[8:], "WAVEfmt ")
	binary.LittleEndian.PutUint32(b[16:], 16)
	binary.LittleEndian.PutUint16(b[20:], 1)
	binary.LittleEndian.PutUint16(b[22:], 1)
	binary.LittleEndian.PutUint32(b[24:], 16000)
	binary.LittleEndian.PutUint32(b[28:], 32000)
	binary.LittleEndian.PutUint16(b[32:], 2)
	binary.LittleEndian.PutUint16(b[34:], 16)
	copy(b[36:], "data")
	binary.LittleEndian.PutUint32(b[40:], 3200)
	return b
}
func TestStopped(t *testing.T) {
	a, s := fixture(t)
	a.mu.Lock()
	a.alive = false
	a.mu.Unlock()
	c, _ := req(t, s, a.token, "GET", "/v1/status", "", nil)
	if c != 503 {
		t.Fatal(c)
	}
}
func TestRejectBrowserOrigin(t *testing.T) {
	a, s := fixture(t)
	r, _ := http.NewRequest("GET", s.URL+"/v1/status", nil)
	r.Header.Set("Authorization", "Bearer "+a.token)
	r.Header.Set("Origin", "http://example.invalid")
	res, e := s.Client().Do(r)
	if e != nil {
		t.Fatal(e)
	}
	defer res.Body.Close()
	io.Copy(io.Discard, res.Body)
	if res.StatusCode != 403 {
		t.Fatal(res.StatusCode)
	}
}
func TestVoiceFlow(t *testing.T) {
	a, s := fixture(t)
	a.sessionFn = func() bool { return true }
	a.voiceReady = func() bool { return true }
	a.target = 42
	a.remote = true
	a.focusFn = func(uintptr) uintptr { return 24 }
	a.voiceFn = func(ctx context.Context, path string) (string, error) {
		if !validPCM(path, int64(len(wav()))) {
			t.Fatal("not valid")
		}
		return "用 Blender 的 MCP 改一下材质，先不要提交\n", nil
	}
	var result string
	a.insertFn = func(h, f uintptr, text string) error { result = text; return nil }
	c, m := req(t, s, a.token, "POST", "/v2/voice", "audio/wav", wav())
	if c != 200 || m["inserted"] != true || result != "用 Blender 的 MCP 改一下材质，先不要提交" {
		t.Fatalf("%d %#v %q", c, m, result)
	}
	a.voiceFn = func(ctx context.Context, path string) (string, error) {
		a.mu.Lock()
		a.binding++
		a.mu.Unlock()
		return "草稿", nil
	}
	c, m = req(t, s, a.token, "POST", "/v2/voice", "audio/wav", wav())
	if c != 200 || m["inserted"] != false {
		t.Fatal(c, m)
	}
	a.remote = false
	c, _ = req(t, s, a.token, "POST", "/v2/voice", "audio/wav", wav())
	if c != 403 {
		t.Fatal(c)
	}
}
func TestActionAllowlist(t *testing.T) {
	a, s := fixture(t)
	a.remote = true
	a.actionEnabled = true
	a.target = 2
	a.actions = []Action{{"one", "test", "key", "enter", "", ""}}
	n := 0
	a.actionFn = func(_ uintptr, _ Action) error { n++; return nil }
	c, m := req(t, s, a.token, "GET", "/v2/actions", "", nil)
	if c != 200 || m["enabled"] != true {
		t.Fatal(c, m)
	}
	c, _ = req(t, s, a.token, "POST", "/v2/action", "application/json", []byte("{\"id\":\"arbitrary\"}"))
	if c != 404 {
		t.Fatal(c)
	}
	c, _ = req(t, s, a.token, "POST", "/v2/action", "application/json", []byte("{\"id\":\"one\"}"))
	if c != 200 || n != 1 {
		t.Fatal(c, n)
	}
	c, _ = req(t, s, a.token, "POST", "/v2/action", "application/json", []byte("{\"id\":\"one\"}"))
	if c != 429 {
		t.Fatal(c)
	}
}
