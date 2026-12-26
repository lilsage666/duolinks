//go:build windows && amd64 && qafocus

package main
import("os";"strconv";"testing";"time")
func TestNativeFocusReadOnly(t *testing.T){
 expectPID,_:=strconv.Atoi(os.Getenv("DUO_QA_PID"))
 if expectPID==0{t.Fatal("explicit isolated test window required")}
 mode:=os.Getenv("DUO_QA_MODE")
 startFocusHooks();defer stopFocusHooks()
 time.Sleep(350*time.Millisecond)
 h,p,_,_,ok:=allowedForegroundWindow()
 if !ok||p!=uint32(expectPID){t.Fatal("isolated test window is not foreground",ok,p==uint32(expectPID))}
 f:=foregroundFocusHWND(h)
 target,safe:=captureForeground()
 if mode=="normal"{
  if !safe||!target.valid(){a:=getUIAFocus();t.Fatalf("confirming standard isolated text field failed: native focus=%t UIA safe=%t hook=%t",f!=0,a.ok,hooksReady.Load())}
  t.Log("standard isolated field recognized (no text read or input)")
 }else if mode=="password"{if safe{t.Fatal("password field accepted")};t.Log("password field rejected")}else{t.Fatal("invalid test mode")}
}
