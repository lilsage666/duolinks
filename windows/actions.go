package main

import (
	"net/http"
	"time"
)

type Action struct {
	ID          string `json:"id"`
	Label       string `json:"label"`
	Kind        string `json:"kind"`
	Value       string `json:"-"`
	DisplayName string `json:"displayName,omitempty"`
	Icon        string `json:"icon,omitempty"`
}

func (a *App) actionsHTTP(w http.ResponseWriter, r *http.Request, tok string) {
	var p struct {
		ID string `json:"id"`
	}
	if r.Method == "POST" {
		if !smallJSON(w, r, &p) {
			return
		}
	}
	a.mu.Lock()
	defer a.mu.Unlock()
	enabled := a.alive && a.remote && a.actionEnabled && a.token == tok
	if r.Method == "GET" && r.URL.Path == "/v2/actions" {
		list := append([]Action{}, a.actions...)
		if actor, ok := actorOf91(r); ok {
			f := []Action{}
			for _, v := range list {
				if allowsAction91(actor.Grants, v) {
					f = append(f, v)
				}
			}
			list = f
		}
		reply(w, 200, map[string]any{"ok": true, "actions": list, "enabled": enabled})
		return
	}
	if r.Method != "POST" {
		fail(w, 405, "method not allowed")
		return
	}
	if !enabled {
		fail(w, 403, "actions disabled")
		return
	}
	var selected *Action
	for i := range a.actions {
		if a.actions[i].ID == p.ID {
			selected = &a.actions[i]
			break
		}
	}
	if selected == nil {
		fail(w, 404, "unknown action")
		return
	}
	if actor, ok := actorOf91(r); ok && !allowsAction91(actor.Grants, *selected) {
		fail(w, 403, "device action not authorized")
		return
	}
	if selected.Kind == "launch" && !a.launchEnabled {
		fail(w, 403, "launch disabled")
		return
	}
	if a.cal.Active || a.recovery || (a.sessionFn != nil && !a.sessionFn()) {
		fail(w, 409, "desktop unavailable")
		return
	}
	if time.Since(a.lastAction) < 800*time.Millisecond {
		fail(w, 429, "slow down")
		return
	}
	a.lastAction = time.Now()
	if a.actionFn == nil && !(a.followForeground && (selected.Kind == "key" || selected.Kind == "mouse") && a.followActionFn != nil) {
		fail(w, 409, "actions unavailable")
		return
	}
	var e error
	if a.followForeground && (selected.Kind == "key" || selected.Kind == "mouse") {
		e = a.followDispatchLocked(*selected)
	} else {
		e = a.actionFn(a.target, *selected)
	}
	if e != nil {
		fail(w, 409, e.Error())
		return
	}
	reply(w, 200, map[string]any{"ok": true})
}
