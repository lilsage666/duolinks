//go:build windows && amd64

package main

import (
	"testing"
	"unsafe"
)

func TestMouseInput91LayoutNoDispatch(t *testing.T) {
	var x mouseInput91
	if unsafe.Sizeof(x) != 40 || unsafe.Offsetof(x.Flags) != 20 || unsafe.Offsetof(x.Extra) != 32 {
		t.Fatal("Win64 INPUT ABI")
	}
	for _, v := range []struct {
		name string
		flag uint32
	}{{"left", 2}, {"right", 8}, {"middle", 32}} {
		a, ok := mouseClickPair91(v.name)
		if !ok || len(a) != 2 || a[0].Kind != 0 || a[0].Flags != v.flag || a[1].Flags != v.flag<<1 || a[0].DX != 0 || a[0].DY != 0 || a[1].DX != 0 || a[1].DY != 0 {
			t.Fatal("invalid generated mouse input", v.name)
		}
	}
	if _, ok := mouseClickPair91("custom"); ok {
		t.Fatal("arbitrary mouse input accepted")
	}
	// Deliberately do not call SendInput or interact with any window.
}
