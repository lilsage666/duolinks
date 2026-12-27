package main

import (
	"bytes"
	"context"
	"encoding/json"
	"net/http"
	"sync"
	"testing"
	"time"
)

func voiceWithTicket(t *testing.T, s *http.Client, url, token, ticket string) (int, map[string]any) {
	t.Helper()
	r, e := http.NewRequest("POST", url+"/v2/voice", bytes.NewReader(wav()))
	if e != nil {
		t.Fatal(e)
	}
	r.Header.Set("Authorization", "Bearer "+token)
	r.Header.Set("Content-Type", "audio/wav")
	if ticket != "" {
		r.Header.Set("X-Voice-Target", ticket)
	}
	resp, e := s.Do(r)
	if e != nil {
		t.Fatal(e)
	}
	defer resp.Body.Close()
	var m map[string]any
	if e = json.NewDecoder(resp.Body).Decode(&m); e != nil {
		t.Fatal(e)
	}
	return resp.StatusCode, m
}
func TestFollowForegroundVoiceTicket(t *testing.T) {
	a, s := fixture(t)
	a.followForeground = true
	a.voiceReady = func() bool { return true }
	var fmu sync.Mutex
	current := ForegroundTarget{42, 24, 123, 99, "opaque-1", 1, "Code"}
	safe := true
	a.foregroundFn = func() (ForegroundTarget, bool) { fmu.Lock(); defer fmu.Unlock(); return current, safe }
	a.foregroundNameFn = func() string { return "Code" }
	a.voiceFn = func(ctx context.Context, path string) (string, error) { return "请修改材质，不要发送\n", nil }
	inserted := 0
	a.followInsertFn = func(f ForegroundTarget, text string) error {
		inserted++
		if text != "请修改材质，不要发送" {
			t.Fatal(text)
		}
		return nil
	}
	issue := func(want int) string {
		t.Helper()
		c, m := req(t, s, a.token, "POST", "/v5/voice-target", "application/json", []byte("{}"))
		if c != want {
			t.Fatal(c, m)
		}
		if c == 200 {
			return m["ticket"].(string)
		}
		return ""
	}
	issue(403)
	a.remote = true
	c, m := req(t, s, a.token, "GET", "/v1/status", "", nil)
	if c != 200 || m["followForeground"] != true || m["foregroundApp"] != "Code" {
		t.Fatal(c, m)
	}
	c, _ = voiceWithTicket(t, s.Client(), s.URL, a.token, "")
	if c != 409 {
		t.Fatal("missing", c)
	}
	ticket := issue(200)
	c, m = voiceWithTicket(t, s.Client(), s.URL, a.token, ticket)
	if c != 200 || m["inserted"] != true || inserted != 1 {
		t.Fatal(c, m)
	}
	c, _ = voiceWithTicket(t, s.Client(), s.URL, a.token, ticket)
	if c != 409 {
		t.Fatal("reused", c)
	}
	ticket = issue(200)
	a.mu.Lock()
	a.voiceTicket.Expiry = time.Now().Add(-time.Second)
	a.mu.Unlock()
	c, _ = voiceWithTicket(t, s.Client(), s.URL, a.token, ticket)
	if c != 409 {
		t.Fatal("expired", c)
	}
	ticket = issue(200)
	fmu.Lock()
	current.Runtime = "different-field"
	current.Generation++
	fmu.Unlock()
	func() {
		deadline := time.Now().Add(2 * time.Second)
		for time.Now().Before(deadline) {
			a.mu.Lock()
			v := a.voiceTicket
			observed := v != nil && v.changed.Load()
			a.mu.Unlock()
			if observed {
				return
			}
			time.Sleep(time.Millisecond * 5)
		}
		t.Fatal("focus monitor did not observe a changed field")
	}()
	c, m = voiceWithTicket(t, s.Client(), s.URL, a.token, ticket)
	if c != 200 || m["inserted"] != false || inserted != 1 {
		t.Fatal("same window changed focus", c, m)
	}
	ticket = issue(200)
	fmu.Lock()
	old := current
	current.HWND = 99
	current.Generation++
	fmu.Unlock()
	func() {
		deadline := time.Now().Add(2 * time.Second)
		for time.Now().Before(deadline) {
			a.mu.Lock()
			v := a.voiceTicket
			observed := v != nil && v.changed.Load()
			a.mu.Unlock()
			if observed {
				return
			}
			time.Sleep(time.Millisecond * 5)
		}
		t.Fatal("focus monitor did not observe a changed field")
	}()
	fmu.Lock()
	current = old
	fmu.Unlock()
	c, m = voiceWithTicket(t, s.Client(), s.URL, a.token, ticket)
	if c != 200 || m["inserted"] != false || inserted != 1 {
		t.Fatal("returned to original", c, m)
	}
	ticket = issue(200)
	a.voiceFn = func(ctx context.Context, path string) (string, error) {
		fmu.Lock()
		current.Generation++
		fmu.Unlock()
		return "草稿", nil
	}
	c, m = voiceWithTicket(t, s.Client(), s.URL, a.token, ticket)
	if c != 200 || m["inserted"] != false || inserted != 1 {
		t.Fatal("changed during ASR", c, m)
	}
	fmu.Lock()
	safe = false
	fmu.Unlock()
	issue(409)
	fmu.Lock()
	safe = true
	fmu.Unlock()
	ticket = issue(200)
	a.mu.Lock()
	a.followForeground = false
	a.target = 12
	a.focusFn = func(uintptr) uintptr { return 12 }
	a.mu.Unlock()
	c, _ = voiceWithTicket(t, s.Client(), s.URL, a.token, ticket)
	if c != 409 {
		t.Fatal("cross-mode fallback", c)
	}
}
func TestFollowKeyRechecksActualFocus(t *testing.T) {
	a, s := fixture(t)
	a.followForeground = true
	a.remote = true
	a.actionEnabled = true
	a.sessionFn = func() bool { return true }
	target := ForegroundTarget{42, 24, 123, 99, "p", 1, "Code"}
	n := 0
	calls := 0
	unsafe := false
	switching := false
	a.foregroundFn = func() (ForegroundTarget, bool) {
		calls++
		x := target
		if switching && calls%2 == 0 {
			x.Focus++
		}
		return x, !unsafe
	}
	a.followActionFn = func(f ForegroundTarget, v Action) error {
		n++
		if f.HWND != 42 || v.Value != "up" {
			t.Fatal(f, v)
		}
		return nil
	}
	a.actions = []Action{{"key-up", "向上", "key", "up", "", ""}}
	c, _ := req(t, s, a.token, "POST", "/v5/workbench/run", "application/json", []byte(`{"ids":["key-up"]}`))
	if c != 200 || n != 1 {
		t.Fatal(c, n)
	}
	a.lastAction = time.Time{}
	switching = true
	c, _ = req(t, s, a.token, "POST", "/v5/workbench/run", "application/json", []byte(`{"ids":["key-up"]}`))
	if c != 409 || n != 1 {
		t.Fatal(c, n)
	}
	a.lastKey = time.Time{}
	unsafe = true
	c, _ = req(t, s, a.token, "POST", "/v1/key", "application/json", []byte(`{"key":"up"}`))
	if c != 409 || n != 1 {
		t.Fatal(c, n)
	}
}

func TestV17ArrowOnlyAlternativeFocus(t *testing.T) {
	a, s := fixture(t)
	a.remote = true
	a.actionEnabled = true
	a.followForeground = true
	a.sessionFn = func() bool { return true }
	a.actions = []Action{{"key-up", "Up", "key", "up", "", ""}, {"key-down", "Down", "key", "down", "", ""}, {"key-enter", "Enter", "key", "enter", "", ""}}
	a.foregroundFn = func() (ForegroundTarget, bool) { return ForegroundTarget{}, false }
	target := ForegroundTarget{42, 24, 123, 99, "arrow-native:18", 9, "Editor"}
	a.navForegroundFn = func() (ForegroundTarget, bool) { return target, true }
	count := 0
	a.followActionFn = func(f ForegroundTarget, v Action) error {
		if !isArrowAction(v) || !sameForeground(f, target) {
			t.Fatal(f, v)
		}
		count++
		return nil
	}
	for _, id := range []string{"key-up", "key-down", "key-enter"} {
		a.lastAction = time.Time{}
		code, m := req(t, s, a.token, "POST", "/v5/workbench/run", "application/json", []byte(`{"ids":["`+id+`"],"trigger":"tap"}`))
		expect := 200
		if id == "key-enter" {
			expect = 409
		}
		if code != expect {
			t.Fatal(id, code, m)
		}
	}
	if count != 2 {
		t.Fatal(count)
	}
	a.navForegroundFn = func() (ForegroundTarget, bool) { return ForegroundTarget{}, false }
	a.lastAction = time.Time{}
	code, _ := req(t, s, a.token, "POST", "/v5/workbench/run", "application/json", []byte(`{"ids":["key-up"],"trigger":"tap"}`))
	if code != 409 || count != 2 {
		t.Fatal(code, count)
	}
}
