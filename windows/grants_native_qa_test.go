//go:build windows && amd64

package main

import (
	"os"
	"testing"
)

func TestV40NativeGrantDPAPIIsolated(t *testing.T) {
	old := lightDir
	lightDir = t.TempDir()
	defer func() { lightDir = old }()
	token := "ABCDEFGHIJKLMNOPQRSTUVWX"
	other := "ZYXWVUTSRQPONMLKJIHGFEDC"
	addr := "10.77.0.4"
	bits := GrantBits{Brightness: true, Stats: true, Remote: true, Actions: false, Launch: true}
	if qaReadOnly {
		if e := saveProtectedGrants(token, addr, bits); e == nil {
			t.Fatal("read-only build accepted a grant write")
		}
		if _, e := os.Stat(grantPath()); !os.IsNotExist(e) {
			t.Fatal("read-only grant file should not exist", e)
		}
		return
	}
	if e := saveProtectedGrants(token, addr, bits); e != nil {
		t.Fatal(e)
	}
	if b, ok := loadProtectedGrants(token, addr); !ok || b != bits {
		t.Fatal("protected round trip")
	}
	if _, ok := loadProtectedGrants(other, addr); ok {
		t.Fatal("wrong token")
	}
	if _, ok := loadProtectedGrants(token, "10.77.0.5"); ok {
		t.Fatal("wrong address")
	}
	if e := revokeOfflineStatsGrant(token); e != nil {
		t.Fatal(e)
	}
	bits.Stats = false
	if b, ok := loadProtectedGrants(token, addr); !ok || b != bits {
		t.Fatal("offline revoke")
	}
	if e := os.WriteFile(grantPath(), []byte("bad"), 0600); e != nil {
		t.Fatal(e)
	}
	if _, ok := loadProtectedGrants(token, addr); ok {
		t.Fatal("corrupt grant")
	}
	if e := invalidateStoredGrants(); e != nil {
		t.Fatal(e)
	}
	t.Log("DPAPI and scope round trip, isolated temp path; no user configuration changed")
}
