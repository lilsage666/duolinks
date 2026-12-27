//go:build windows && amd64

package main

import (
	"errors"
	"unsafe"
)

// Windows x64 INPUT containing the MOUSEINPUT union. No cursor movement,
// absolute coordinates or externally supplied flags are accepted.
type mouseInput91 struct {
	Kind              uint32
	_                 uint32
	DX, DY            int32
	Data, Flags, Time uint32
	_                 uint32
	Extra             uintptr
}

func mouseClickFlags91(button string) (uint32, bool) {
	switch button {
	case "left":
		return 2, true
	case "right":
		return 8, true
	case "middle":
		return 32, true
	}
	return 0, false
}
func mouseClickPair91(button string) ([]mouseInput91, bool) {
	f, ok := mouseClickFlags91(button)
	if !ok {
		return nil, false
	}
	return []mouseInput91{{Flags: f}, {Flags: f << 1}}, true
}
func sendMouseClick91(button string) error {
	events, ok := mouseClickPair91(button)
	if !ok {
		return errors.New("未知鼠标动作")
	}
	n, _, _ := sendInput.Call(uintptr(len(events)), uintptr(unsafe.Pointer(&events[0])), unsafe.Sizeof(mouseInput91{}))
	if n == uintptr(len(events)) {
		return nil
	}
	// Best-effort release only the button we injected if Windows accepted
	// just its down event. No retry of the click or change of target.
	if n == 1 {
		_, _, _ = sendInput.Call(1, uintptr(unsafe.Pointer(&events[1])), unsafe.Sizeof(mouseInput91{}))
	}
	return errors.New("Windows 未接受完整鼠标点击")
}
