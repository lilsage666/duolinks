package main

import (
	"testing"
	"time"
)

func TestStatusMetadataSlowOS0910(t *testing.T) {
	a, s := testMulti91(t)
	x := reg91(t, a, s, aid91, "A", "")
	y := reg91(t, a, s, bid91, "B", "")
	if e := a.grant91(aid91, GrantBits{Remote: true}); e != nil {
		t.Fatal(e)
	}
	voiceEntered, fgEntered := make(chan struct{}), make(chan struct{})
	release := make(chan struct{})
	a.voiceReady = func() bool { close(voiceEntered); <-release; return true }
	a.foregroundNameFn = func() string { close(fgEntered); <-release; return "fixture-app" }
	stop := a.startStatusMetadata091()
	defer func() { stop(); close(release) }()
	<-voiceEntered
	<-fgEntered
	check := func() {
		done := make(chan bool, 1)
		go func() {
			sa := tx91(t, s, "GET", "/v1/status", aid91, x, nil)
			sb := tx91(t, s, "GET", "/v1/status", bid91, y, nil)
			la := tx91(t, s, "POST", "/v1/lux", aid91, x, map[string]int{"lux": 118})
			lb := tx91(t, s, "POST", "/v1/lux", bid91, y, map[string]int{"lux": 900})
			done <- sa.code == 200 && sb.code == 200 && la.code == 200 && lb.code == 200 && sa.body["foregroundApp"] == "" && sb.body["foregroundApp"] == "" && sa.body["voiceReady"] == false
		}()
		select {
		case ok := <-done:
			if !ok {
				t.Fatal("slow observation status failed or leaked unconfirmed metadata")
			}
		case <-time.After(time.Second):
			t.Fatal("heartbeat blocked by slow voice/foreground observation")
		}
	}
	check()
	if e := a.grant91(aid91, GrantBits{}); e != nil {
		t.Fatal(e)
	}
	time.Sleep(5200 * time.Millisecond)
	check()
	a.mu.Lock()
	v := a.lastLux
	a.mu.Unlock()
	if v != 118 {
		t.Fatal("secondary lux replaced primary")
	}
	t.Log("real authenticated TLS status/lux and grant revocation passed while both metadata observations blocked >5s")
}

func TestStatusMetadataStaleOrRevoked0910(t *testing.T) {
	a, _ := newApp(t.TempDir())
	a.alive = true
	a.remote = true
	a.followForeground = true
	entered, release := make(chan struct{}), make(chan struct{})
	// The in-flight observation started under an earlier grant and returns
	// only after the user revoked it. The result must never be published.
	a.foregroundNameFn = func() string { close(entered); <-release; return "obsolete-fixture-app" }
	a.voiceReady = func() bool { return true }
	stop := a.startStatusMetadata091()
	<-entered
	a.mu.Lock()
	a.remote = false
	a.binding++
	a.mu.Unlock()
	stop()
	close(release)
	deadline := time.Now().Add(time.Second)
	for a.statusMetadata.foreground.Load() == nil && time.Now().Before(deadline) {
		time.Sleep(time.Millisecond)
	}
	v := a.statusMetadata.foreground.Load()
	if v == nil || v.name != "" {
		t.Fatal("revoked observation published")
	}
	// Verify that an old acquisition time cannot appear fresh after a delayed return.
	b, _ := newApp(t.TempDir())
	b.statusMetadata = new(statusMetadata091)
	m := b.statusMetadata
	m.voice.Store(&statusVoice091{at: time.Now().Add(-7 * time.Second), ready: true})
	m.foreground.Store(&statusForeground091{at: time.Now().Add(-3 * time.Second), name: "stale-fixture-app"})
	if b.statusVoiceReady() || b.statusForegroundName() != "" {
		t.Fatal("expired observations accepted")
	}
}
