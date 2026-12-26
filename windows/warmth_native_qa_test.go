//go:build windows && amd64 && qafocus

package main

import "testing"

// This only calls native gamma query; no write or application setup.
func TestV23NativeGammaCapabilityReadOnly(t *testing.T) {
	s, e := nativeGammaQuery()
	if e != nil {
		t.Fatalf("read-only probe: %v", e)
	}
	if s.ID == "" || !validGamma(s.Ramp) {
		t.Fatal("invalid native gamma read")
	}
	t.Log("nativeGammaQuery confirmed singleton SDR RGB and supported readable monotonic gamma; no identifying display data or actual gamma values emitted; no color writes")
}
