package main

import (
	"testing"
	"time"
)

func TestVoiceTicketCrossDeviceContention91(t *testing.T) {
	a, s := testMulti91(t)
	x := reg91(t, a, s, aid91, "A", "")
	y := reg91(t, a, s, bid91, "B", "")
	for _, id := range []string{aid91, bid91} {
		if e := a.grant91(id, GrantBits{Remote: true, Actions: true}); e != nil {
			t.Fatal(e)
		}
	}
	a.mu.Lock()
	a.followForeground = true
	a.voiceReady = func() bool { return true }
	a.foregroundFn = func() (ForegroundTarget, bool) {
		return ForegroundTarget{42, 24, 123, 99, "fixture", 1, "Editor"}, true
	}
	a.mu.Unlock()
	issue := func(id, tok string, want int) string {
		t.Helper()
		got := tx91(t, s, "POST", "/v5/voice-target", id, tok, map[string]any{})
		if got.code != want {
			t.Fatal("voice target", got.code, want, got.body)
		}
		v, _ := got.body["ticket"].(string)
		return v
	}
	first := issue(aid91, x, 200)
	issue(bid91, y, 409)
	a.mu.Lock()
	if a.voiceTicket == nil || a.voiceTicket.ID != first {
		t.Fatal("first ticket replaced")
	}
	a.mu.Unlock()
	retry := issue(aid91, x, 200)
	if retry == first || retry == "" {
		t.Fatal("same phone retry did not issue a new ticket")
	}
	// Emulate the short gap after consuming the ticket, before claiming audioBusy.
	a.mu.Lock()
	a.voiceTicket.consumed = true
	a.mu.Unlock()
	issue(aid91, x, 409)
	issue(bid91, y, 409)
	a.mu.Lock()
	a.cancelVoiceTicketLocked()
	a.audioBusy <- struct{}{}
	a.mu.Unlock()
	issue(aid91, x, 409)
	issue(bid91, y, 409)
	<-a.audioBusy
	issue(bid91, y, 200)
	// An expired unused ticket must not block the other phone forever.
	a.mu.Lock()
	a.voiceTicket.Expiry = time.Now().Add(-time.Second)
	a.mu.Unlock()
	issue(aid91, x, 200)
	// A grant revoke cancels the ephemeral session lease; no automatic fallback.
	if e := a.grant91(aid91, GrantBits{}); e != nil {
		t.Fatal(e)
	}
	issue(aid91, x, 403)
	issue(bid91, y, 200)
	a.mu.Lock()
	a.cancelVoiceTicketLocked()
	a.mu.Unlock()
}
