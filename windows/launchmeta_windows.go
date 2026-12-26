//go:build windows && amd64

package main

import (
	"path/filepath"
	"strings"
	"syscall"
	"unsafe"
)

// Read a PE version resource, not a command or external shortcut. No execution.
func launchFriendlyName(path string) string {
	fallback := plainLaunchName(filepath.Base(path))
	if fallback == "" {
		fallback = "应用"
	}
	if _, e := verifiedLaunchPath(path); e != nil {
		return fallback
	}
	dll := syscall.NewLazyDLL("version.dll")
	size, _, _ := dll.NewProc("GetFileVersionInfoSizeW").Call(ptr(u(path)), 0)
	if size == 0 || size > 1024*1024 {
		return fallback
	}
	b := make([]byte, size)
	if ok, _, _ := dll.NewProc("GetFileVersionInfoW").Call(ptr(u(path)), 0, size, uintptr(unsafe.Pointer(&b[0]))); ok == 0 {
		return fallback
	}
	query := dll.NewProc("VerQueryValueW")
	// Resource languages vary; query translation then standard fallbacks.
	var data uintptr
	var n uint32
	langs := []string{"040904b0", "040904e4", "080404b0"}
	if ok, _, _ := query.Call(uintptr(unsafe.Pointer(&b[0])), ptr(u(`\VarFileInfo\Translation`)), uintptr(unsafe.Pointer(&data)), uintptr(unsafe.Pointer(&n))); ok != 0 && n >= 4 && n <= 1024 && data != 0 {
		z := unsafe.Slice((*uint16)(unsafe.Pointer(data)), int(n)/2)
		langs = append([]string{hexLang(z[0]) + hexLang(z[1])}, langs...)
	}
	for _, lang := range langs {
		for _, name := range []string{"ProductName", "FileDescription"} {
			k := `\StringFileInfo\` + lang + `\` + name
			data = 0
			n = 0
			if ok, _, _ := query.Call(uintptr(unsafe.Pointer(&b[0])), ptr(u(k)), uintptr(unsafe.Pointer(&data)), uintptr(unsafe.Pointer(&n))); ok != 0 && data != 0 && n > 1 && n <= 200 {
				val := plainLaunchName(syscall.UTF16ToString(unsafe.Slice((*uint16)(unsafe.Pointer(data)), int(n))))
				if val != "" && !strings.EqualFold(val, "Application") {
					return val
				}
			}
		}
	}
	return fallback
}
func hexLang(v uint16) string {
	const h = "0123456789abcdef"
	return string([]byte{h[(v>>12)&15], h[(v>>8)&15], h[(v>>4)&15], h[v&15]})
}
func refreshLaunchIcon(id, path string) {
	if _, e := verifiedLaunchPath(path); e != nil {
		return
	}
	ico := catalogIcon(path)
	if !validLaunchIcon(ico) {
		return
	}
	app.mu.Lock()
	defer app.mu.Unlock()
	for i := range app.actions {
		v := &app.actions[i]
		if v.ID == id && v.Kind == "launch" && strings.EqualFold(v.Value, path) {
			v.Icon = ico
			return
		}
	}
}
