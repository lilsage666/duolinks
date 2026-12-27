package main

import (
	"errors"
	"fmt"
	"strings"
	"testing"
	"time"
)

func TestWorkbenchAuthorizationAndGroupExecution(t *testing.T) {
	a, s := fixture(t)
	unlocked := true
	launches, systems, editors := []string{}, []string{}, []string{}
	a.sessionFn = func() bool { return unlocked }
	a.actions = []Action{{"x1", "应用一", "launch", "local-path-one", "", ""}, {"x2", "应用二", "launch", "local-path-two", "", ""}, {"k1", "向上", "key", "up", "", ""}, {"m1", "左键", "mouse", "left", "", ""}, {"bad", "失效", "launch", "bad-path", "", ""}}
	a.launchValidateFn = func(v Action) bool { return strings.HasPrefix(v.Value, "local-path") }
	a.actionFn = func(h uintptr, v Action) error {
		if v.Kind == "launch" {
			launches = append(launches, v.ID)
		} else {
			if h != 123 {
				return errors.New("wrong editor")
			}
			editors = append(editors, v.ID)
		}
		return nil
	}
	a.sysFn = func(v string) error { systems = append(systems, v); return nil }
	call := func(tok, body string, want int) {
		t.Helper()
		c, m := req(t, s, tok, "POST", "/v5/workbench/run", "application/json", []byte(body))
		if c != want {
			t.Fatalf("%s =>%d want%d %v", body, c, want, m)
		}
	}
	c, m := req(t, s, a.token, "GET", "/v5/workbench", "", nil)
	if c != 200 || m["sysEnabled"] != false || m["launchEnabled"] != false {
		t.Fatal(c, m)
	}
	if fmt.Sprint(m["actions"]) == "" || strings.Contains(fmt.Sprint(m), "local-path") {
		t.Fatal("private path leaked")
	}
	call("bad", `{"ids":["sys.win"]}`, 401)
	call(a.token, `{"ids":["sys.win"]}`, 403)
	call(a.token, `{"ids":["x1"]}`, 403)
	a.sysEnabled = true
	a.launchEnabled = true
	call(a.token, `{"ids":[]}`, 400)
	call(a.token, `{"ids":["x1","x1"]}`, 400)
	call(a.token, `{"ids":["x1","unknown"]}`, 404)
	call(a.token, `{"ids":["x1","bad"]}`, 409)
	call(a.token, `{"ids":["x1","sys.win"]}`, 400)
	call(a.token, `{"ids":["k1"]}`, 403)
	call(a.token, `{"ids":["x1"],"path":"cmd.exe"}`, 400)
	if len(launches)+len(systems)+len(editors) != 0 {
		t.Fatal("preflight caused partial execution")
	}
	unlocked = false
	call(a.token, `{"ids":["sys.win"]}`, 409)
	call(a.token, `{"ids":["x1"]}`, 409)
	unlocked = true
	a.cal.Active = true
	call(a.token, `{"ids":["sys.win"]}`, 409)
	a.cal.Active = false
	call(a.token, `{"ids":["x2","x1"]}`, 200)
	if fmt.Sprint(launches) != "[x2 x1]" {
		t.Fatal(launches)
	}
	call(a.token, `{"ids":["sys.win"]}`, 429)
	a.lastAction = time.Time{}
	call(a.token, `{"ids":["sys.screenshot"]}`, 200)
	if fmt.Sprint(systems) != "[screenshot]" {
		t.Fatal(systems)
	}
	a.lastAction = time.Time{}
	a.remote = true
	a.actionEnabled = true
	a.target = 123
	call(a.token, `{"ids":["m1"]}`, 200)
	if fmt.Sprint(editors) != "[m1]" {
		t.Fatal(editors)
	}
}
func TestSystemFixedKeySequences(t *testing.T) {
	for _, v := range systemActions {
		seq := systemKeySpecs(v.Value)
		if len(seq) < 2 {
			t.Fatal(v)
		}
		pressed := map[uint16]bool{}
		for _, k := range seq {
			if k.Up {
				if !pressed[k.VK] {
					t.Fatal("up without down", v)
				}
				delete(pressed, k.VK)
			} else {
				if pressed[k.VK] {
					t.Fatal("duplicate down")
				}
				pressed[k.VK] = true
			}
		}
		if len(pressed) != 0 {
			t.Fatal("stuck modifier", v)
		}
	}
	q := systemKeySpecs("screenshot")
	if len(q) != 6 || q[0].VK != 0x5b || q[1].VK != 0x10 || q[2].VK != 0x53 {
		t.Fatal(q)
	}
	if systemKeySpecs("arbitrary") != nil {
		t.Fatal("unknown key accepted")
	}
}

func TestV14ExpandedCatalog(t *testing.T) {
	a, s := fixture(t)
	a.sessionFn = func() bool { return true }
	a.sysFn = func(v string) error { return nil }
	a.followForeground = true
	catalog := a.workbenchListLocked()
	seen := map[string]bool{}
	for _, v := range catalog {
		if seen[v.ID] {
			t.Fatal("duplicate", v.ID)
		}
		seen[v.ID] = true
	}
	for _, v := range append(append([]Action{}, systemActions...), editorActions...) {
		if !seen[v.ID] {
			t.Fatal("missing", v.ID)
		}
		seq := systemKeySpecs(v.Value)
		if v.Kind == "key" {
			seq = editorKeySpecs(v.Value)
		}
		if len(seq) < 2 || len(seq)%2 != 0 {
			t.Fatal("invalid mapping", v)
		}
		for i := 0; i < len(seq)/2; i++ {
			up := seq[len(seq)-1-i]
			if seq[i].Up || !up.Up || up.VK != seq[i].VK || up.Extended != seq[i].Extended {
				t.Fatal("unbalanced chord", v, seq)
			}
		}
		a.lastAction = time.Time{}
		if c, _ := req(t, s, a.token, "POST", "/v5/workbench/run", "application/json", []byte(fmt.Sprintf(`{"ids":[%q]}`, v.ID))); c != 403 {
			t.Fatalf("unauthorized %s => %d", v.ID, c)
		}
	}
	a.sysEnabled = true
	for _, v := range systemActions {
		a.lastAction = time.Time{}
		if c, _ := req(t, s, a.token, "POST", "/v5/workbench/run", "application/json", []byte(fmt.Sprintf(`{"ids":[%q]}`, v.ID))); c != 200 {
			t.Fatalf("system %s => %d", v.ID, c)
		}
	}
	if editorKeySpecs("arbitrary") != nil {
		t.Fatal("unknown editor mapping")
	}
}

func TestV14EditorFrontOnlyAndExactMappings(t *testing.T) {
	a, s := fixture(t)
	a.sessionFn = func() bool { return true }
	a.remote = true
	a.actionEnabled = true
	a.followForeground = true
	good := ForegroundTarget{42, 24, 123, 99, "text-input", 9, "Editor"}
	var safe = true
	var changed = false
	n := 0
	a.foregroundFn = func() (ForegroundTarget, bool) {
		f := good
		if changed {
			n++
			f.Generation += uint64(n)
		}
		return f, safe
	}
	dispatched := []string{}
	a.followActionFn = func(f ForegroundTarget, v Action) error {
		if !sameForeground(good, f) {
			t.Fatal("wrong target")
		}
		dispatched = append(dispatched, v.ID)
		return nil
	}
	call := func(id string, want int) {
		t.Helper()
		a.lastAction = time.Time{}
		c, m := req(t, s, a.token, "POST", "/v5/workbench/run", "application/json", []byte(fmt.Sprintf(`{"ids":[%q]}`, id)))
		if c != want {
			t.Fatal(id, c, want, m)
		}
	}
	for _, v := range editorActions {
		call(v.ID, 200)
	}
	if len(dispatched) != 6 {
		t.Fatal(dispatched)
	}
	safe = false
	call("edit.save", 409)
	safe = true
	changed = true
	call("edit.save", 409)
	changed = false
	a.followForeground = false
	a.target = 42
	call("edit.save", 409)
	if len(dispatched) != 6 {
		t.Fatal("unsafe dispatch")
	}
	expected := map[string][]uint16{
		"play_pause": {0xb3}, "prev_track": {0xb1}, "next_track": {0xb0}, "alt_tab": {0x12, 9}, "task_view": {0x5b, 9}, "show_desktop": {0x5b, 0x44}, "win_e": {0x5b, 0x45}, "win_left": {0x5b, 0x25}, "win_right": {0x5b, 0x27}, "win_up": {0x5b, 0x26}, "task_manager": {0x11, 0x10, 0x1b},
		"edit.save": {17, 0x53}, "edit.undo": {17, 0x5a}, "edit.redo": {17, 0x59}, "edit.find": {17, 0x46}, "edit.command_palette": {17, 16, 0x50}, "edit.quick_open": {17, 0x50},
	}
	for name, want := range expected {
		q := systemKeySpecs(name)
		if len(q) == 0 {
			q = editorKeySpecs(name)
		}
		if len(q) != 2*len(want) {
			t.Fatal(name, q)
		}
		for i, k := range want {
			if q[i].Up || q[i].VK != k {
				t.Fatal(name, q)
			}
		}
	}
}

func TestV17SystemTileLayoutValidation(t *testing.T) {
	ids := defaultSystemTiles()
	if !validSystemTiles(ids) || len(ids) != 7 || !validSystemTiles([]string{}) {
		t.Fatal(ids)
	}
	if !validSystemTiles([]string{"sys.screenshot_full", "sys.play_pause", "sys.win_left"}) {
		t.Fatal("catalog items rejected")
	}
	for _, v := range [][]string{nil, {"sys.win", "sys.win"}, {"edit.save"}, {"arbitrary"}} {
		if validSystemTiles(v) {
			t.Fatal("bad layout accepted", v)
		}
	}
}
