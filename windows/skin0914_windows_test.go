//go:build windows && amd64 && qareadonly

package main

import "testing"

func TestSkin0914Persistence(t *testing.T) {
	old := lightDir
	lightDir = t.TempDir()
	defer func() { lightDir = old }()
	for _, v := range []string{"porcelain", "lunar", "forest", "midnight", "obsidian", "original"} {
		if err := writeLocalJSON("skin-0914.json", v); err != nil {
			t.Fatal(err)
		}
		var got string
		if !loadLocalJSON("skin-0914.json", &got) || got != v || !validSkin0914(got) {
			t.Fatalf("not durable: %s", v)
		}
	}
}
