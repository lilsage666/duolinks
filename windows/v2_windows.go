//go:build windows && amd64

package main

import (
	"errors"
	"os"
	"path/filepath"
	"syscall"
	"unicode/utf16"
	"unsafe"
)

type blob struct {
	N uint32
	P *byte
}

func protect(data []byte, enc bool) ([]byte, error) {
	if len(data) == 0 {
		return nil, errors.New("empty")
	}
	in := blob{uint32(len(data)), &data[0]}
	out := blob{}
	name := "CryptProtectData"
	if !enc {
		name = "CryptUnprotectData"
	}
	r, _, _ := syscall.NewLazyDLL("crypt32.dll").NewProc(name).Call(uintptr(unsafe.Pointer(&in)), 0, 0, 0, 0, 1, uintptr(unsafe.Pointer(&out)))
	if r == 0 || out.P == nil {
		return nil, errors.New("DPAPI failed")
	}
	defer k32.NewProc("LocalFree").Call(uintptr(unsafe.Pointer(out.P)))
	return append([]byte(nil), unsafe.Slice(out.P, out.N)...), nil
}
func tokenFile() string {
	d, _ := os.UserConfigDir()
	return filepath.Join(d, "DeskLink", "pairing.dpapi")
}
func saveToken(token string) error {
	b, e := protect([]byte(token), true)
	if e != nil {
		return e
	}
	p := tokenFile()
	if e = os.MkdirAll(filepath.Dir(p), 0700); e != nil {
		return e
	}
	f, e := os.CreateTemp(filepath.Dir(p), "pairing-*.tmp")
	if e != nil {
		return e
	}
	defer os.Remove(f.Name())
	if _, e = f.Write(b); e != nil {
		f.Close()
		return e
	}
	if e = f.Close(); e != nil {
		return e
	}
	return os.Rename(f.Name(), p)
}
func persistentToken() (string, error) {
	p := tokenFile()
	if b, e := os.ReadFile(p); e == nil {
		v, e := protect(b, false)
		if e != nil || len(v) != 24 {
			return "", errors.New("配对凭证损坏；备份 pairing.dpapi 后重启应用")
		}
		return string(v), nil
	} else if !os.IsNotExist(e) {
		return "", e
	}
	v, e := newToken()
	if e == nil {
		e = saveToken(v)
	}
	return v, e
}

type guiInfo struct {
	Size, Flags                               uint32
	Active, Focus, Capture, Menu, Move, Caret uintptr
	Rect                                      [4]int32
}

func focused(h uintptr) uintptr {
	fg, _, _ := getFG.Call()
	if fg != h || h == 0 || !isTargetAlive(h) {
		return 0
	}
	tid, _, _ := getWinPid.Call(h, 0)
	g := guiInfo{Size: uint32(unsafe.Sizeof(guiInfo{}))}
	r, _, _ := u32.NewProc("GetGUIThreadInfo").Call(tid, uintptr(unsafe.Pointer(&g)))
	if r == 0 || g.Focus == 0 {
		return 0
	}
	return g.Focus
}
func insertText(h, f uintptr, s string) error {
	if focused(h) != f {
		return errors.New("输入焦点已改变")
	}
	for _, k := range []uintptr{0x10, 0x11, 0x12, 0x5b, 0x5c} {
		r, _, _ := keyState.Call(k)
		if r&0x8000 != 0 {
			return errors.New("电脑有修饰键按住")
		}
	}
	// Unicode key events, not paste or Enter. No clipboard changes.
	data := make([]input, 0, len(s)*2)
	for _, r := range utf16.Encode([]rune(s)) {
		data = append(data, input{Kind: 1, Scan: r, Flags: 4}, input{Kind: 1, Scan: r, Flags: 6})
	}
	if len(data) == 0 {
		return nil
	}
	if focused(h) != f {
		return errors.New("输入焦点已改变")
	}
	r, _, _ := sendInput.Call(uintptr(len(data)), uintptr(unsafe.Pointer(&data[0])), unsafe.Sizeof(input{}))
	if int(r) != len(data) {
		return errors.New("目标应用未接收全部 Unicode 输入")
	}
	return nil
}
func color(r, g, b uintptr) uintptr { return r | (g << 8) | (b << 16) }

var darkBrush uintptr

func getDarkBrush() uintptr {
	if darkBrush == 0 {
		darkBrush, _, _ = g32.NewProc("CreateSolidBrush").Call(color(13, 16, 20))
	}
	return darkBrush
}
