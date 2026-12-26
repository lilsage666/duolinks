package main

import (
	"bytes"
	"net/http/httptest"
	"strings"
	"testing"
	"time"
)

func TestV41SimplifiedASROutputPreservesOtherText(t *testing.T) {
	raw := []byte(`{"text":"繁體中文、語音輸入 C++/foo.bar(1)！ English & 42。"}`)
	got, e := parseSpeechOutput(raw, func(s string) (string, error) {
		return strings.NewReplacer("繁", "繁", "體", "体", "語", "语", "輸", "输").Replace(s), nil
	})
	if e != nil || got != "繁体中文、语音输入 C++/foo.bar(1)！ English & 42。" {
		t.Fatal(got, e)
	}
	if !exactVoiceButtonName("Voice input") || !exactVoiceButtonName("开始听写") || exactVoiceButtonName("Send") || exactVoiceButtonName("Search") || exactVoiceButtonName("Stop listening") || exactVoiceButtonName("Voice input and send") {
		t.Fatal("name allowlist")
	}
	for _, v := range []string{"ctrl_shift_m", "ctrl_alt_m", "alt_shift_m", "ctrl_shift_space"} {
		spec := voiceChordSpecs(v)
		if len(spec) < 4 {
			t.Fatal(v)
		}
		for _, x := range spec {
			if x.VK == 13 || x.VK == 0x5b || x.VK == 9 {
				t.Fatal("unsafe key", x)
			}
		}
	}
	if len(voiceChordSpecs("enter")) != 0 || validAppVoiceConfig(AppVoiceConfig{"arbitrary", "enter"}) {
		t.Fatal("arbitrary shortcut")
	}
}
func TestV41AppVoiceHTTPAndGuards(t *testing.T) {
	a, s := fixture(t)
	a.sessionFn = func() bool { return true }
	a.followForeground = true
	target := ForegroundTarget{HWND: 1, Focus: 2, PID: 3, Birth: 4, Runtime: "mock", Generation: 1, AppName: "Mock"}
	a.foregroundFn = func() (ForegroundTarget, bool) { return target, true }
	count := 0
	a.appVoiceFn = func(t ForegroundTarget, p, ch string) error { count++; return nil }
	post := func(tok, body string) int {
		c, _ := req(t, s, tok, "POST", "/v5/workbench/run", "application/json", []byte(body))
		return c
	}
	tap := `{"ids":["edit.app_voice"],"trigger":"tap"}`
	if post("bad", tap) != 401 || post(a.token, tap) != 403 {
		t.Fatal("permission")
	}
	a.remote = true
	a.actionEnabled = true
	for _, bad := range []string{`{"ids":["edit.app_voice"],"trigger":"gesture"}`, `{"ids":["edit.app_voice"]}`, `{"ids":["edit.app_voice","sys.win"],"trigger":"tap"}`} {
		if post(a.token, bad) != 400 {
			t.Fatal("not single tap")
		}
	}
	a.cal.Active = true
	if post(a.token, tap) != 409 {
		t.Fatal("cal")
	}
	a.cal.Active = false
	a.voiceTicket = &VoiceTicket{Expiry: time.Now().Add(time.Minute)}
	if post(a.token, tap) != 409 {
		t.Fatal("phone recording")
	}
	a.voiceTicket = nil
	a.audioBusy <- struct{}{}
	if post(a.token, tap) != 409 {
		t.Fatal("ASR busy")
	}
	<-a.audioBusy
	if post(a.token, tap) != 200 || count != 1 {
		t.Fatal("native voice not invoked")
	}
	if post(a.token, tap) != 429 || count != 1 {
		t.Fatal("duplicate")
	}
	a.lastAction = time.Time{}
	a.sessionFn = func() bool { return false }
	if post(a.token, tap) != 409 {
		t.Fatal("locked")
	}
	a.sessionFn = func() bool { return true }
	n := 0
	a.foregroundFn = func() (ForegroundTarget, bool) { n++; v := target; v.Generation = uint64(n); return v, true }
	if post(a.token, tap) != 409 || count != 1 {
		t.Fatal("changed focus")
	}
	// Slow authenticated body populated before epoch change must not invoke an action.
	b := &v39BlockedBody{start: make(chan struct{}), release: make(chan struct{}), r: bytes.NewBufferString(tap)}
	r := httptest.NewRequest("POST", "/v5/workbench/run", b)
	r.RemoteAddr = "127.0.0.1:1234"
	r.Header.Set("Authorization", "Bearer "+a.token)
	r.Header.Set("Content-Type", "application/json")
	w := httptest.NewRecorder()
	done := make(chan struct{})
	go func() { a.ServeHTTP(w, r); close(done) }()
	<-b.start
	a.mu.Lock()
	a.epoch++
	a.mu.Unlock()
	close(b.release)
	<-done
	if w.Code != 403 || count != 1 {
		t.Fatal("stale body", w.Code)
	}
}
