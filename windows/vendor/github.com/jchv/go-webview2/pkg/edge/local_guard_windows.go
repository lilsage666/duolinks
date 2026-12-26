//go:build windows

package edge

import (
	"fmt"
	"golang.org/x/sys/windows"
	"sync/atomic"
	"unsafe"
)

type guardVT struct{ Query, Add, Release, Invoke ComProc }
type guardHandler struct {
	V   *guardVT
	Ref uint32
}

func guardQuery(this *guardHandler, iid uintptr, out *uintptr) uintptr {
	if out == nil {
		return 0x80004003
	}
	*out = uintptr(unsafe.Pointer(this))
	atomic.AddUint32(&this.Ref, 1)
	return 0
}
func guardAdd(this *guardHandler) uintptr { return uintptr(atomic.AddUint32(&this.Ref, 1)) }
func guardRelease(this *guardHandler) uintptr {
	return uintptr(atomic.AddUint32(&this.Ref, ^uint32(0)))
}
func navInvoke(_ *guardHandler, _ uintptr, args uintptr) uintptr {
	if args == 0 {
		return 0
	}
	vt := *(*uintptr)(unsafe.Pointer(args))
	f := (*[10]ComProc)(unsafe.Pointer(vt))
	var pu *uint16
	hr, _, _ := f[3].Call(args, uintptr(unsafe.Pointer(&pu)))
	allowed := false
	if int32(hr) >= 0 && pu != nil {
		uri := windows.UTF16PtrToString(pu)
		allowed = uri == "about:blank" || uri == permittedLocalURI
		windows.CoTaskMemFree(unsafe.Pointer(pu))
	}
	if !allowed {
		f[8].Call(args, 1)
	}
	return 0
}
func newWinInvoke(_ *guardHandler, _ uintptr, args uintptr) uintptr {
	if args != 0 {
		vt := *(*uintptr)(unsafe.Pointer(args))
		f := (*[11]ComProc)(unsafe.Pointer(vt))
		f[6].Call(args, 1)
	}
	return 0
}

var navVT = guardVT{NewComProc(guardQuery), NewComProc(guardAdd), NewComProc(guardRelease), NewComProc(navInvoke)}
var newVT = guardVT{NewComProc(guardQuery), NewComProc(guardAdd), NewComProc(guardRelease), NewComProc(newWinInvoke)}
var permittedLocalURI string
var navGuard = guardHandler{V: &navVT, Ref: 1}
var windowGuard = guardHandler{V: &newVT, Ref: 1}

// LockdownLocalDocument cancels external navigations and all new windows.
// The in-memory app document created by NavigateToString has about:blank origin.
func (e *Chromium) LockdownLocalDocument(uri string) error {
	permittedLocalURI = uri
	var a, b _EventRegistrationToken
	hr, _, _ := e.webview.vtbl.AddNavigationStarting.Call(uintptr(unsafe.Pointer(e.webview)), uintptr(unsafe.Pointer(&navGuard)), uintptr(unsafe.Pointer(&a)))
	if int32(hr) < 0 {
		return fmt.Errorf("navigation guard HRESULT 0x%x", hr)
	}
	hr, _, _ = e.webview.vtbl.AddNewWindowRequested.Call(uintptr(unsafe.Pointer(e.webview)), uintptr(unsafe.Pointer(&windowGuard)), uintptr(unsafe.Pointer(&b)))
	if int32(hr) < 0 {
		return fmt.Errorf("popup guard HRESULT 0x%x", hr)
	}
	return nil
}
