package main

import (
	"testing"
	"time"
)

// Actual authenticated TLS HTTP endpoints, same authority and app mutex as
// production. A synthetic color driver blocks for longer than Android's
// five-second read timeout; status and primary/secondary lux must continue.
func TestTLSHeartbeatWhileWarmthDriverBlocked0924(t *testing.T) {
	a, s := testMulti91(t)
	x := reg91(t, a, s, aid91, "A", "")
	y := reg91(t, a, s, bid91, "B", "")
	if e := a.grant91(aid91, GrantBits{Brightness: true}); e != nil {
		t.Fatal(e)
	}
	if e := a.grant91(bid91, GrantBits{Brightness: true}); e != nil {
		t.Fatal(e)
	}
	a.mu.Lock()
	a.warmth = newWarmth()
	w := a.warmth
	a.mu.Unlock()
	w.mu.Lock()
	w.supported = true
	w.effective = nil
	entered := make(chan struct{})
	release := make(chan struct{})
	driverDone := make(chan struct{})
	w.write = func(string, GammaRamp, GammaRamp) (GammaState, error) {
		t.Error("disabled warmth unexpectedly requested gamma write")
		return GammaState{}, nil
	}
	w.query = func() (GammaState, error) {
		close(entered)
		<-release
		return GammaState{ID: "mock", Ramp: identityGamma()}, nil
	}
	w.publishAndUnlock()
	go func() { defer close(driverDone); w.tick(time.Now(), false) }()
	<-entered
	defer func() { close(release); <-driverDone }()
	started := time.Now()
	type result struct {
		a, b, la, lb int
		pa, pb       bool
	}
	probe := func(expectA bool) {
		out := make(chan result, 1)
		go func() {
			sa := tx91(t, s, "GET", "/v1/status", aid91, x, nil)
			sb := tx91(t, s, "GET", "/v1/status", bid91, y, nil)
			la := tx91(t, s, "POST", "/v1/lux", aid91, x, map[string]int{"lux": 118})
			lb := tx91(t, s, "POST", "/v1/lux", bid91, y, map[string]int{"lux": 900})
			var pa, pb bool
			if v, ok := sa.body["warmth"].(map[string]any); ok {
				pa = v["remoteEnabled"] == true
			}
			if v, ok := sb.body["warmth"].(map[string]any); ok {
				pb = v["remoteEnabled"] == true
			}
			out <- result{sa.code, sb.code, la.code, lb.code, pa, pb}
		}()
		select {
		case r := <-out:
			if r.a != 200 || r.b != 200 || r.la != 200 || r.lb != 200 || r.pb || r.pa != expectA {
				t.Fatalf("TLS heartbeat failed or secondary got remote authorization: %+v", r)
			}
		case <-time.After(time.Second):
			t.Fatal("TLS status/lux blocked behind synthetic gamma driver")
		}
	}
	probe(true)
	if e := a.grant91(aid91, GrantBits{}); e != nil {
		t.Fatal(e)
	}
	// Revoked grant is applied on each status even while old profile is cached.
	v := tx91(t, s, "GET", "/v1/status", aid91, x, nil)
	if v.code != 200 || v.body["warmth"].(map[string]any)["remoteEnabled"] == true {
		t.Fatal("cached warmth snapshot revived revoked grant")
	}
	if tx91(t, s, "POST", "/v7/warmth", aid91, x, map[string]any{}).code != 403 {
		t.Fatal("revoked remote color operation authorized")
	}
	a.mu.Lock()
	fresh := a.freshHoldLightLocked(a.clock())
	lux := a.lastLux
	manual := a.selectedGrants91Locked().Brightness
	a.mu.Unlock()
	if !fresh || lux != 118 || manual {
		t.Fatal("local selected-primary lux no longer independent of remote permission")
	}
	time.Sleep(5200 * time.Millisecond)
	probe(false)
	if time.Since(started) < 5*time.Second {
		t.Fatal("driver did not exceed phone timeout")
	}
	a.mu.Lock()
	lux = a.lastLux
	a.mu.Unlock()
	if lux != 118 {
		t.Fatal("secondary lux took primary control")
	}
	t.Logf("real TLS status/lux and grant revocation stayed responsive with driver blocked >5s; primary isolated")
}
