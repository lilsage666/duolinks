package main

// Independent app-local percent, with 100 preserving all pre-V19 audio levels.
func validSoundLevel(p *int) bool { return p != nil && *p >= 0 && *p <= 100 }
func soundLevelOrDefault(p *int) int {
	if validSoundLevel(p) {
		return *p
	}
	return 100
}
