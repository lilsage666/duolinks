package main

import (
	"bytes"
	"encoding/json"
	"io"
	"net/http/httptest"
	"testing"
	"time"
)

func TestV39StatsDailyAggregation(t *testing.T) {
	s := newStats()
	s.save = func(StatsDisk) error { return nil }
	zone := time.FixedZone("LocalTest", 8*3600)
	base := time.Date(2026, 12, 25, 12, 0, 0, 0, zone)
	zero, high := 0., 200.
	s.tick(base, true, true, true, &zero, base)
	if d, _ := s.snapshot("", base); len(d.Light) != 0 || d.ComputerSeconds != 0 {
		t.Fatal("default opt-in")
	}
	if e := s.setEnabled(true, base); e != nil {
		t.Fatal(e)
	}
	if e := s.markPhone(base, true, true); e != nil {
		t.Fatal(e)
	}
	s.tick(base.Add(time.Millisecond), true, true, true, &zero, base.Add(time.Millisecond))
	for i := 1; i <= 10; i++ {
		n := base.Add(time.Duration(i)*time.Second + time.Millisecond)
		if i == 5 {
			s.markPhone(n, true, true)
		}
		s.tick(n, true, true, true, &high, base.Add(time.Second))
	}
	d, _ := s.snapshot("", base)
	if len(d.Light) != 1 || d.Light[0].Minute != 720 || d.Light[0].Samples != 2 || d.Light[0].Lux != 100 || d.ComputerSeconds != 10 || d.PhoneOverlapSeconds != 10 {
		t.Fatalf("unexpected aggregate %+v", d)
	}
	s.tick(base.Add(11*time.Second+time.Millisecond), true, true, true, nil, time.Time{})
	s.tick(base.Add(12*time.Second+time.Millisecond), true, true, true, nil, time.Time{})
	s.tick(base.Add(13*time.Second+time.Millisecond), true, true, true, nil, time.Time{})   // stale phone
	s.tick(base.Add(14*time.Second+time.Millisecond), false, false, true, nil, time.Time{}) // lock
	s.tick(base.Add(15*time.Second+time.Millisecond), true, true, true, nil, time.Time{})   // preceding lock shouldn't count
	d, _ = s.snapshot("", base)
	if d.ComputerSeconds != 13 || d.PhoneOverlapSeconds != 12 {
		t.Fatalf("lock/stale %+v", d)
	}
	s.markPhone(base.Add(16*time.Second), false, false)
	s.tick(base.Add(16*time.Second+time.Millisecond), true, true, false, nil, time.Time{})
	// No extrapolation over a long sleep, and real zero remains separate after gap.
	next := base.Add(15 * time.Minute)
	s.tick(next, true, true, true, &zero, next)
	d, _ = s.snapshot("", next)
	if len(d.Light) != 2 || d.Light[1].Lux != 0 || d.Light[1].Minute != 735 || d.ComputerSeconds != 14 {
		t.Fatalf("gap/zero %+v", d)
	}
	// Midnight boundaries and date validation.
	mid := time.Date(2026, 12, 25, 23, 59, 59, 0, zone)
	s.tick(mid, true, true, true, nil, time.Time{})
	s.tick(mid.Add(time.Second), true, true, true, nil, time.Time{})
	s.tick(mid.Add(2*time.Second), true, true, true, nil, time.Time{})
	day1, _ := s.snapshot("2026-12-25", mid.Add(2*time.Second))
	day2, _ := s.snapshot("", mid.Add(2*time.Second))
	if day1.Hours[23].ComputerSeconds != 1 || day2.Hours[0].ComputerSeconds != 1 || day2.Date != "2026-12-26" {
		t.Fatal("midnight split")
	}
	if _, ok := s.snapshot("2026-01-01", mid); ok {
		t.Fatal("retention date")
	}
	if _, ok := s.snapshot("2026-12-26", mid); ok {
		t.Fatal("future date")
	}
	if e := s.setRemote(true); e != nil {
		t.Fatal(e)
	}
	b, _ := json.Marshal(s.disk)
	var saved StatsDisk
	_ = json.Unmarshal(b, &saved)
	r := newStats()
	r.load(saved, mid.Add(2*time.Second))
	if !r.status(true).Enabled || r.status(true).RemoteEnabled {
		t.Fatal("persistent consent and session remote scope")
	}
	copyDay, _ := r.snapshot("2026-12-25", mid.Add(2*time.Second))
	if copyDay.PhoneOverlapSeconds != day1.PhoneOverlapSeconds || len(copyDay.Light) != 2 {
		t.Fatal("restored aggregate")
	}
	if e := s.clear(mid); e != nil {
		t.Fatal(e)
	}
	d, _ = s.snapshot("", mid)
	if d.CoverageSeconds != 0 || len(d.Light) != 0 {
		t.Fatal("clear")
	}
}
func TestV39StatsAuthenticatedAPI(t *testing.T) {
	a, server := fixture(t)
	t0 := time.Date(2026, 12, 25, 0, 0, 0, 0, time.UTC)
	a.clockFn = func() time.Time { return t0 }
	a.stats.save = func(StatsDisk) error { return nil }
	code, _ := req(t, server, a.token, "GET", "/v11/stats", "", nil)
	if code != 403 {
		t.Fatal(code)
	}
	post := func(token, body string) int {
		c, _ := req(t, server, token, "POST", "/v11/stats/presence", "application/json", []byte(body))
		return c
	}
	if post(a.token, `{"interactive":true,"otherApp":true}`) != 403 {
		t.Fatal("off consent")
	}
	if e := a.stats.setEnabled(true, t0); e != nil {
		t.Fatal(e)
	}
	if post("invalid", `{"interactive":true,"otherApp":true}`) != 401 {
		t.Fatal("bad auth")
	}
	if post(a.token, `{"interactive":true,"otherApp":true,"package":"private"}`) != 400 {
		t.Fatal("reject extra package")
	}
	if post(a.token, `{"interactive":false,"otherApp":true}`) != 400 {
		t.Fatal("invalid phone")
	}
	if post(a.token, `{"interactive":true,"otherApp":true}`) != 200 {
		t.Fatal("phone consent signal")
	}
	if e := a.stats.setRemote(true); e != nil {
		t.Fatal(e)
	}
	code, m := req(t, server, a.token, "GET", "/v11/stats?date=2026-12-25", "", nil)
	if code != 200 || m["date"] != "2026-12-25" || m["estimated"] != true || len(m["hours"].([]any)) != 24 || len(m["light"].([]any)) != 0 {
		t.Fatalf("response %d %+v", code, m)
	}
	for _, p := range []string{"/v11/stats?date=2026-12-26", "/v11/stats?date=2026-12-25&date=2026-12-25", "/v11/stats?q=x"} {
		code, _ = req(t, server, a.token, "GET", p, "", nil)
		if code != 400 {
			t.Fatal("bad query", p, code)
		}
	}
	a.stats.resetPhone()
	code, _ = req(t, server, a.token, "GET", "/v11/stats", "", nil)
	if code != 403 {
		t.Fatal("session revoke")
	}
}

type v39BlockedBody struct {
	start, release chan struct{}
	r              io.Reader
	entered        bool
}

func (b *v39BlockedBody) Read(p []byte) (int, error) {
	if !b.entered {
		b.entered = true
		close(b.start)
		<-b.release
	}
	return b.r.Read(p)
}
func (b *v39BlockedBody) Close() error { return nil }
func TestV39SlowOldRequestsRejected(t *testing.T) {
	cases := []struct{ path, body string }{{"/v1/lux", `{"lux":900}`}, {"/v3/light", `{"readings":[{"id":"old","name":"test","lux":999,"role":"front"}]}`}, {"/v6/presence", `{"enabled":true,"appForeground":false,"interactive":true,"motion":"held","awayCandidate":true}`}, {"/v11/stats/presence", `{"interactive":true,"otherApp":true}`}}
	for _, item := range cases {
		for _, rotate := range []bool{false, true} {
			t.Run(item.path+map[bool]string{false: "/restart", true: "/rotate"}[rotate], func(t *testing.T) {
				a, _ := fixture(t)
				a.stats.save = func(StatsDisk) error { return nil }
				_ = a.stats.setEnabled(true, time.Now())
				b := &v39BlockedBody{start: make(chan struct{}), release: make(chan struct{}), r: bytes.NewBufferString(item.body)}
				r := httptest.NewRequest("POST", item.path, b)
				r.RemoteAddr = "127.0.0.1:1234"
				r.Header.Set("Authorization", "Bearer "+a.token)
				r.Header.Set("Content-Type", "application/json")
				w := httptest.NewRecorder()
				done := make(chan struct{})
				go func() { a.ServeHTTP(w, r); close(done) }()
				<-b.start
				a.mu.Lock()
				if rotate {
					a.token = "replacement-token"
				} else {
					a.epoch++
					a.alive = true
				}
				a.peer.reset()
				a.mu.Unlock()
				a.stats.resetPhone()
				close(b.release)
				<-done
				if w.Code != 403 || a.haveLux || a.presence.Candidate || !a.stats.phoneAt.IsZero() {
					t.Fatalf("old request committed: %d %s", w.Code, w.Body.String())
				}
			})
		}
	}
}
func TestV39BackgroundPeerAndListenerGeneration(t *testing.T) {
	a, s := fixture(t)
	now := time.Date(2026, 12, 25, 1, 0, 0, 0, time.UTC)
	a.clockFn = func() time.Time { return now }
	for i := 0; i < 5; i++ {
		c, _ := req(t, s, a.token, "POST", "/v1/lux", "application/json", []byte(`{"lux":1}`))
		if c != 200 {
			t.Fatal(c)
		}
		now = now.Add(4 * time.Second)
	}
	if !a.peer.fresh(now) || a.peer.serial != 1 {
		t.Fatal("background valid samples fail peer freshness")
	}
	now = now.Add(14 * time.Second)
	if a.peer.fresh(now) {
		t.Fatal("stale peer")
	}
	if !isCurrentServiceFailure(true, 9, 9) || isCurrentServiceFailure(true, 9, 8) || isCurrentServiceFailure(false, 9, 9) {
		t.Fatal("failed listener generation")
	}
}
