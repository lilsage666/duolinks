package main

// A local visual preference, not a permission or a network command.
func validSkin0914(id string) bool {
	switch id {
	case "original", "porcelain", "lunar", "forest", "midnight", "obsidian":
		return true
	}
	return false
}
