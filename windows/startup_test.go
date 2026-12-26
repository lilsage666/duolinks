package main

import (
	"errors"
	"strings"
	"testing"
	"time"
)

type fakeStartup struct {
	value                 string
	present, ignore, fail bool
	writes, deletes       int
}

func (f *fakeStartup) Read() (string, bool, error) {
	if f.fail {
		return "", false, errors.New("denied")
	}
	return f.value, f.present, nil
}
func (f *fakeStartup) Write(v string) error {
	f.writes++
	if f.fail {
		return errors.New("denied")
	}
	if !f.ignore {
		f.value = v
		f.present = true
	}
	return nil
}
func (f *fakeStartup) Delete() error {
	f.deletes++
	if f.fail {
		return errors.New("denied")
	}
	if !f.ignore {
		f.present = false
		f.value = ""
	}
	return nil
}
func TestV32StartupExplicitRegistrationAndValidation(t *testing.T) {
	f := &fakeStartup{}
	cmd, e := startupCommand(`C:\Example Path\duolinks.exe`, true, true)
	if e != nil || cmd != `"C:\Example Path\duolinks.exe" --autostart` {
		t.Fatal(cmd, e)
	}
	for _, p := range []string{`relative.exe`, `C:\a.cmd`, `C:\a"b.exe`, strings.Repeat("x", 260) + ".exe"} {
		_, e := startupCommand(p, p != "relative.exe", true)
		if e == nil {
			t.Fatal("accepted invalid startup path")
		}
	}
	if _, e := startupCommand(`C:\missing.exe`, true, false); e == nil {
		t.Fatal("missing accepted")
	}
	if f.present || f.writes != 0 {
		t.Fatal("not default off")
	}
	if e = setStartup(f, true, cmd); e != nil || !f.present || f.writes != 1 {
		t.Fatal(e)
	}
	f.ignore = true
	if e = setStartup(f, false, ""); e == nil {
		t.Fatal("unconfirmed removal accepted")
	}
	f.ignore = false
	if e = setStartup(f, false, ""); e != nil || f.present {
		t.Fatal(e)
	}
	f.ignore = true
	if e = setStartup(f, true, cmd); e == nil {
		t.Fatal("unconfirmed registration accepted")
	}
	f.ignore = false
	f.fail = true
	if e = setStartup(f, true, cmd); e == nil {
		t.Fatal("denial not reported")
	}
}
func TestV32AuthenticatedPeerDebounceAndReconnect(t *testing.T) {
	a, s := fixture(t)
	now := time.Date(2026, 12, 25, 9, 0, 0, 0, time.UTC)
	a.mu.Lock()
	a.clockFn = func() time.Time { return now }
	a.mu.Unlock()
	advance := func(d time.Duration) { a.mu.Lock(); now = now.Add(d); a.mu.Unlock() }
	seen := func() (bool, uint64) { a.mu.Lock(); defer a.mu.Unlock(); return a.peer.fresh(now), a.peer.serial }
	status := func(token string) int { c, _ := req(t, s, token, "GET", "/v1/status", "", nil); return c }
	if status("invalid") != 401 {
		t.Fatal("bad token accepted")
	}
	if v, n := seen(); v || n != 0 {
		t.Fatal("unauthenticated connection")
	}
	if status(a.token) != 200 {
		t.Fatal("status")
	}
	if v, n := seen(); v || n != 0 {
		t.Fatal("single request triggered")
	}
	advance(100 * time.Millisecond)
	status(a.token)
	if v, n := seen(); v || n != 0 {
		t.Fatal("burst triggered")
	}
	advance(300 * time.Millisecond)
	status(a.token)
	if v, n := seen(); !v || n != 1 {
		t.Fatal("stable connection not announced")
	}
	advance(3 * time.Second)
	status(a.token)
	if v, n := seen(); !v || n != 1 {
		t.Fatal("duplicate announcement")
	}
	advance(13 * time.Second)
	if v, n := seen(); v || n != 1 {
		t.Fatal("timeout not disconnected")
	}
	status(a.token)
	advance(500 * time.Millisecond)
	status(a.token)
	if v, n := seen(); !v || n != 2 {
		t.Fatal("reconnect not announced")
	}
	a.mu.Lock()
	a.peer.reset()
	a.mu.Unlock()
	if v, n := seen(); v || n != 2 {
		t.Fatal("reset not disconnected")
	}
}
