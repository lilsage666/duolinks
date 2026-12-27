//go:build windows && amd64 && qareadonly

package main

import (
	"testing"
)

func TestSelectorMaterialNative0912Persistence(t *testing.T) {
	old := lightDir
	lightDir = t.TempDir()
	defer func() { lightDir = old }()
	const name = "selector-material-0912.json"
	var saved string
	if loadLocalJSON(name, &saved) {
		t.Fatal("unexpected existing preference")
	}
	for _, v := range []string{"glass", "system"} {
		if err := writeLocalJSON(name, v); err != nil {
			t.Fatal(err)
		}
		saved = ""
		if !loadLocalJSON(name, &saved) || !validSelectorMaterial0912(saved) || saved != v {
			t.Fatal("failed local roundtrip")
		}
	}
	if err := writeLocalJSON(name, "invalid"); err != nil {
		t.Fatal(err)
	}
	if !loadLocalJSON(name, &saved) || validSelectorMaterial0912(saved) {
		t.Fatal("invalid setting accepted")
	}
}
