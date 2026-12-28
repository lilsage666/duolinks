package main

import "testing"

func TestSkin0914Allowlist(t *testing.T) {
	for _, id := range []string{"original", "porcelain", "lunar", "forest", "midnight", "obsidian"} {
		if !validSkin0914(id) {
			t.Fatal(id)
		}
	}
	for _, id := range []string{"", "amber", "../../x", "fern", "1", "Original", "<svg>"} {
		if validSkin0914(id) {
			t.Fatal(id)
		}
	}
}
