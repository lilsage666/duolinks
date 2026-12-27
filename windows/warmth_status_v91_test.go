package main

import (
	"encoding/json"
	"strings"
	"testing"
)

func TestV91WarmthStatusExplicitlyClearsProbeReason(t *testing.T) {
	w, f := mockWarmth(t)
	reason := func() string {
		t.Helper()
		b, e := json.Marshal(w.status(false))
		if e != nil {
			t.Fatal(e)
		}
		var d map[string]any
		if e = json.Unmarshal(b, &d); e != nil {
			t.Fatal(e)
		}
		r, ok := d["reason"].(string)
		if !ok {
			t.Fatal("missing reason after state change")
		}
		return r
	}
	if got := reason(); got != "正在检测显示器兼容性" {
		t.Fatal(got)
	}
	p := defaultWarmth()
	p.Enabled = true
	if err := w.configure(p, wallTime(12, 0)); err != nil {
		t.Fatal(err)
	}
	if got := reason(); got != "" || !w.status(false).Supported || f.writes != 1 {
		t.Fatalf("healthy state: %q", got)
	}
	w.tick(wallTime(12, 1), true)
	if got := reason(); !strings.Contains(got, "暂停") {
		t.Fatal(got)
	}
	w.tick(wallTime(12, 2), false)
	if got := reason(); got != "" {
		t.Fatal(got)
	}
	f.unsupported = true
	w.tick(wallTime(12, 3), false)
	if got := reason(); got != "HDR or multiple displays" || w.status(false).Supported {
		t.Fatal(got)
	}
}
