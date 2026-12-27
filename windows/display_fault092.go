package main

import (
	"errors"
	"sync/atomic"
)

// The private route identity is never exported. Only a successful WMI write
// followed by delayed exact observation can clear a pending readback fault.
// An explicit refusal / unknown dispatch stays paused until the user restarts
// the LAN service, never based on capability probing or a different monitor.
type displayFaultState092 struct {
	ID      string
	Target  int
	Pending bool
}

var displayFault092 atomic.Pointer[displayFaultState092]

func currentDisplayFault092() string {
	if f := displayFault092.Load(); f != nil {
		return f.ID
	}
	return ""
}
func markDisplayFault092(id string) {
	if id != "" {
		displayFault092.Store(&displayFaultState092{ID: id})
	}
}
func markDisplayPending092(id string, target int) {
	if id != "" && target >= 0 && target <= 100 {
		displayFault092.Store(&displayFaultState092{ID: id, Target: target, Pending: true})
	} else {
		markDisplayFault092(id)
	}
}
func clearDisplayFault092() { displayFault092.Store(nil) }
func applyDisplayFault092(d DisplayState) DisplayState {
	f := displayFault092.Load()
	if f == nil || d.ID == "" || d.ID != f.ID {
		return d
	}
	if f.Pending && d.Total == 1 && d.Count == 1 && d.Actual != nil && *d.Actual == f.Target {
		if displayFault092.CompareAndSwap(f, nil) {
			return d
		}
		// A concurrent explicit reset or new fault merits a fresh evaluation.
		return applyDisplayFault092(d)
	}
	d.ID = ""
	d.Count = 0
	if f.Pending {
		d.Mode = "等待背光读回确认；仍未确认时请检查兼容性后重启服务"
	} else {
		d.Mode = "驱动写入未确认；请检查兼容性后重启服务"
	}
	return d
}

type wmiFailure092 struct {
	Phase  string
	Target int
}

func (f *wmiFailure092) Error() string { return "WMI brightness " + f.Phase }
func classifyWMIFailure092(phase string, target int) error {
	switch phase {
	case "preflight":
		return &wmiFailure092{Phase: phase, Target: -1}
	case "write":
		return &wmiFailure092{Phase: phase, Target: target}
	case "verify":
		if target >= 0 && target <= 100 {
			return &wmiFailure092{Phase: phase, Target: target}
		}
	}
	return errors.New("WMI brightness result unknown")
}
