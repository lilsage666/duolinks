//go:build windows && amd64 && qaambient

package main

import(
 "testing"
 "time"
 "unsafe"
)
func TestNativeAmbientLayerReadOnly(t *testing.T){
 ambientOnce.Do(func(){go ambientThread()})
 select{case <-ambientReady:case <-time.After(time.Second):t.Fatal("native overlay class not ready")}
 h:=ambientHwnd.Load();if h==0{t.Fatal("cannot create native hidden overlay")};defer closeAmbientOverlay()
 style,_,_:=u32.NewProc("GetWindowLongPtrW").Call(h,^uintptr(19))
 const required=0x080800a8
 if style&required!=required{t.Fatalf("wrong extended flags %x",style)}
 vis,_,_:=u32.NewProc("IsWindowVisible").Call(h);if vis!=0{t.Fatal("QA window unexpectedly visible")}
 for _,p:=range []int{40,75,90}{
  alpha:=opacityByte(p)
  ok,_,_:=u32.NewProc("SetLayeredWindowAttributes").Call(h,0,uintptr(alpha),2);if ok==0{t.Fatal("SetLayeredWindowAttributes failed")}
  var key,flags uint32;var actual byte
  ok,_,_=u32.NewProc("GetLayeredWindowAttributes").Call(h,uintptr(unsafe.Pointer(&key)),uintptr(unsafe.Pointer(&actual)),uintptr(unsafe.Pointer(&flags)))
  if ok==0||actual!=alpha||flags&2==0{t.Fatal("layer readback",p,actual,flags)}
  t.Logf("%d%% -> native alpha %d (hidden)",p,actual)
 }
 for _,bg:=range []string{"moonline","prism","dusk"}{if e:=decodeOverlay(bg);e!=nil||overlayW!=1920||overlayH!=1080||len(overlayPixels)!=1920*1080*4{t.Fatal(bg,e)}}
 t.Log("Layered, transparent-click-through, no-activate, toolwindow, topmost flags verified; no backlight calls or visible screen coverage.")
}
