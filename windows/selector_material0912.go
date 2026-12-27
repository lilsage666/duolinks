package main

// Selector material is local-only; glass is the explicitly requested default. Forced colors still take precedence.
func validSelectorMaterial0912(v string) bool { return v == "system" || v == "glass" }

func selectorMaterialClass0912(v string) string {
	if v == "system" {
		return ""
	}
	return "selector-glass-force"
}
