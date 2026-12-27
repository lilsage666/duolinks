package main

import "testing"

func TestSelectorMaterial0912(t *testing.T) {
	for _, v := range []string{"system", "glass"} {
		if !validSelectorMaterial0912(v) {
			t.Fatal(v)
		}
	}
	for _, v := range []string{"", "force", "GLASS", "<script>", "glass system", "../glass"} {
		if validSelectorMaterial0912(v) {
			t.Fatal(v)
		}
	}
}

func TestSelectorMaterialClass0912(t *testing.T) {
	if selectorMaterialClass0912("system") != "" || selectorMaterialClass0912("glass") != "selector-glass-force" || selectorMaterialClass0912("invalid") != "selector-glass-force" {
		t.Fatal("material default/mapping")
	}
}
