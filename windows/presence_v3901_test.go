package main

import (
	"testing"
	"time"
)

// Exercise the actual HTTP walk, with a fake clock and overlay; no hardware.
func TestV3901BackgroundOnlyPresence(t *testing.T) {
	a, s := fixture(t)
	now := time.Date(2026, 12, 25, 14, 0, 0, 0, time.UTC)
	idle := time.Minute
	safe := true
	shows, hides := 0, 0
	a.clockFn = func() time.Time { return now }
	a.idleFn = func() (time.Duration, bool) { return idle, true }
	a.sessionFn = func() bool { return safe }
	a.overlayFn = func(on bool, _ PresenceConfig) bool {
		if on {
			shows++
		} else {
			hides++
		}
		return true
	}
	c := a.presence.Config
	c.Enabled = true
	if e := a.configurePresence(c); e != nil {
		t.Fatal(e)
	}
	send := func(body string, want int) {
		t.Helper()
		status, msg := req(t, s, a.token, "POST", "/v6/presence", "application/json", []byte(body))
		if status != want {
			t.Fatal(status, msg)
		}
	}
	unknown := `{"enabled":true,"appForeground":false,"interactive":true,"motion":"unknown","awayCandidate":true}`
	placed := `{"enabled":true,"appForeground":false,"interactive":true,"motion":"placed","awayCandidate":true}`
	off := `{"enabled":false,"appForeground":false,"interactive":true,"motion":"unknown","awayCandidate":false}`
	lock := `{"enabled":true,"appForeground":false,"interactive":false,"motion":"unknown","awayCandidate":false}`
	foreground := `{"enabled":true,"appForeground":true,"interactive":true,"motion":"unknown","awayCandidate":false}`
	p := `{"enabled":true,"appForeground":false,"interactive":true,"motion":"unknown","awayCandidate":false}`
	send(p, 200) // older client conservative false accepted
	send(`{"enabled":true,"appForeground":true,"interactive":true,"motion":"unknown","awayCandidate":true}`, 400)
	send(`{"enabled":true,"appForeground":false,"interactive":false,"motion":"placed","awayCandidate":true}`, 400)
	send(`{"enabled":false,"appForeground":false,"interactive":true,"motion":"unknown","awayCandidate":true}`, 400)
	send(`{"enabled":true,"appForeground":false,"interactive":true,"motion":"invented","awayCandidate":true}`, 400)
	_, st := req(t, s, a.token, "GET", "/v1/status", "", nil)
	if st["presenceBackgroundOnly"] != true {
		t.Fatal("missing capability")
	}
	// Start candidate at t=0. Motion changes unknown/placed do not reset timer.
	for i := 0; i <= 12; i++ {
		if i%2 == 0 {
			send(unknown, 200)
		} else {
			send(placed, 200)
		}
		if i < 12 && a.presence.Active {
			t.Fatal("too early")
		}
		if i < 12 {
			now = now.Add(5 * time.Second)
		}
	}
	if !a.presence.Active || shows != 1 {
		t.Fatalf("not active at exactly 60s: %v %d", a.presence.Active, shows)
	}
	// PC input immediately dismisses. Holding/motion doesn't matter.
	idle = 0
	a.presencePulse()
	if a.presence.Active || hides != 1 {
		t.Fatal("PC input")
	}
	send(unknown, 200)
	idle = time.Minute
	send(placed, 200)
	if !a.presence.Active {
		t.Fatal("idle gate re-entry")
	}
	send(lock, 200)
	if a.presence.Active {
		t.Fatal("phone lock didn't dismiss")
	}
	cycle := func(msg string) {
		for i := 0; i <= 12; i++ {
			if i > 0 {
				now = now.Add(5 * time.Second)
			}
			send(msg, 200)
		}
		if !a.presence.Active {
			t.Fatal("not active")
		}
	}
	cycle(unknown)
	send(foreground, 200)
	if a.presence.Active {
		t.Fatal("foreground didn't dismiss")
	}
	cycle(placed)
	send(off, 200)
	if a.presence.Active {
		t.Fatal("consent off didn't dismiss")
	}
	cycle(unknown)
	safe = false
	a.presencePulse()
	if a.presence.Active {
		t.Fatal("PC lock didn't dismiss")
	}
	safe = true
	send(unknown, 200)
	if !a.presence.Active {
		t.Fatal("expected eligible")
	}
	now = now.Add(presenceFresh)
	a.presencePulse()
	if a.presence.Active {
		t.Fatal("dead heartbeat didn't dismiss")
	}
	c.Enabled = false
	if e := a.configurePresence(c); e != nil {
		t.Fatal(e)
	}
	for i := 0; i <= 12; i++ {
		now = now.Add(5 * time.Second)
		send(unknown, 200)
	}
	if a.presence.Active {
		t.Fatal("PC consent off triggered")
	}
}
