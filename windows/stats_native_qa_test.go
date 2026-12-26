//go:build windows && amd64

package main

import (
	"testing"
	"time"
)

// Read-only native observation; never reports the user's idle seconds/session.
func TestV39NativeStatsObservationReadOnly(t *testing.T) {
	idle, ok := pcIdle()
	if !ok || idle < 0 || idle > 24*time.Hour {
		t.Fatal("native idle observation unavailable")
	}
	_ = sessionCanOperate()
	t.Log("GetLastInputInfo and safe session observation executed; no event content collected, no writes, no launch")
}
