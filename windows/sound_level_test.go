package main

import "testing"

func TestV19SoundLevelDefaultsAndRange(t *testing.T) {
	if soundLevelOrDefault(nil) != 100 {
		t.Fatal("missing legacy preference must preserve volume")
	}
	for _, v := range []int{0, 25, 100} {
		if !validSoundLevel(&v) || soundLevelOrDefault(&v) != v {
			t.Fatal(v)
		}
	}
	for _, v := range []int{-1, 101, 999999} {
		if validSoundLevel(&v) || soundLevelOrDefault(&v) != 100 {
			t.Fatal(v)
		}
	}
}
