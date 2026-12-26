package main

import (
	"encoding/json"
	"net/http/httptest"
	"strings"
	"testing"
	"time"
)

func TestV45ImmediateUpdateAndNight(t *testing.T) {
	r := newFakeRamp(t, 62)
	a := r.a
	a.manualPermission = true
	rev := a.holdRevisionLocked()
	p := holdReq("start", "current", "forever", 0, true)
	p.Revision = &rev
	v, c, e := a.applyHold(a.token, p)
	if e != nil || c != 200 || v.Target == nil || *v.Target != 62 || len(r.writes) != 0 {
		t.Fatal(v, c, e)
	}
	u := holdReq("update", "", "duration", 30, true)
	u.Revision = &v.Revision
	v, c, e = a.applyHold(a.token, u)
	if e != nil || c != 200 || *v.Target != 62 || v.Deadline == nil || len(r.writes) != 0 {
		t.Fatal(v, c, e)
	}
	if _, c, _ = a.applyHold(a.token, p); c == 200 {
		t.Fatal("stale revision")
	}
	_, _, e = a.applyHold(a.token, holdReq("cancel", "", "", 0, true))
	if e != nil {
		t.Fatal(e)
	}
	r.now = time.Date(2026, 12, 25, 17, 0, 0, 0, time.UTC)
	n := holdReq("nightlyEnable", "", "", 0, true)
	n.Mode = "fixed"
	n.Start = "18:00"
	n.End = "06:00"
	v, c, e = a.applyHold(a.token, n)
	if e != nil || !v.Nightly.Enabled || *v.Nightly.Target != 62 || c != 200 {
		t.Fatal(v, c, e)
	}
	r.now = r.now.Add(2 * time.Hour)
	a.adjust.Lock()
	a.mu.Lock()
	a.nightlyTickLocked(r.now)
	a.mu.Unlock()
	a.adjust.Unlock()
	if a.hold == nil || !a.hold.Nightly || a.nightly.Last != "2026-12-25" || len(r.writes) != 0 {
		t.Fatal(a.hold, a.nightly)
	}
	_, _, e = a.applyHold(a.token, holdReq("cancel", "", "", 0, true))
	if e != nil {
		t.Fatal(e)
	}
	a.adjust.Lock()
	a.mu.Lock()
	a.nightlyTickLocked(r.now.Add(2 * time.Hour))
	a.mu.Unlock()
	a.adjust.Unlock()
	if a.hold != nil {
		t.Fatal("repeat")
	}
}
func TestV45NightAcrossMidnightAndDST(t *testing.T) {
	z, _ := time.LoadLocation("Europe/Berlin")
	if z == nil {
		t.Skip("zoneinfo")
	}
	p := NightlyPlan{Mode: "fixed", Start: "22:30", End: "06:30"}
	now := time.Date(2026, 3, 29, 3, 30, 0, 0, z)
	s, e, k, ok := nightTimes(p, now)
	if !ok || k != "2026-03-28" || s.Hour() != 22 || e.Hour() != 6 || e.Sub(s) != 7*time.Hour {
		t.Fatal(s, e, k, ok)
	}
}
func TestV45HoldHTTPRevision(t *testing.T) {
	r := newFakeRamp(t, 55)
	a := r.a
	a.manualPermission = true
	req := httptest.NewRequest("GET", "/v9/brightness/hold", nil)
	w := httptest.NewRecorder()
	a.holdHTTP(w, req, a.token, a.epoch)
	var resp struct{ Hold HoldView }
	if json.Unmarshal(w.Body.Bytes(), &resp) != nil || resp.Hold.Version != 45 || resp.Hold.Nightly.Mode != "solar" {
		t.Fatal(w.Body.String())
	}
	p := holdReq("start", "current", "forever", 0, true)
	p.Revision = &resp.Hold.Revision
	b, _ := json.Marshal(p)
	req = httptest.NewRequest("POST", "/v9/brightness/hold", strings.NewReader(string(b)))
	w = httptest.NewRecorder()
	a.holdHTTP(w, req, a.token, a.epoch-1)
	if w.Code == 200 {
		t.Fatal("old epoch accepted")
	}
}
