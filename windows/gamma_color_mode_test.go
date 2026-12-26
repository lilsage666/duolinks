package main

import "testing"

func TestV23GammaActualModeAndLegacyGuard(t *testing.T) {
	// Actual user's Windows 26300 read-only diagnostic: modern flags69,
	// activeColorMode SDR, RGB, 8bpc; old flags5 was ambiguous.
	if e := gammaSDRModern(0, 69, 0, 8); e != nil {
		t.Fatal(e)
	}
	if gammaSDRLegacy(5, 0, 8) == nil {
		t.Fatal("old ambiguous interface must remain conservative")
	}
	for _, v := range []struct{ mode, flags, enc, bits uint32 }{{1, 0, 0, 8}, {2, 0, 0, 10}, {3, 0, 0, 8}, {0, 2, 0, 8}, {0, 32, 0, 8}, {0, 128, 0, 8}, {0, 69, 1, 8}, {0, 69, 0, 0}} {
		if gammaSDRModern(v.mode, v.flags, v.enc, v.bits) == nil {
			t.Fatal("unsafe color accepted", v)
		}
	}
	if gammaSDRLegacy(0, 0, 8) != nil || gammaSDRLegacy(2, 0, 8) == nil || gammaSDRLegacy(4, 0, 8) == nil {
		t.Fatal("legacy regression")
	}
}
