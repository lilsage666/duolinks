package main

type lampPersonalityPrefs struct {
	EmotionEnabled *bool
	IdleEnabled    *bool
}

func lampPersonalityValues(p lampPersonalityPrefs) (emotion, idle bool) {
	emotion, idle = true, true
	if p.EmotionEnabled != nil {
		emotion = *p.EmotionEnabled
	}
	if p.IdleEnabled != nil {
		idle = *p.IdleEnabled
	}
	return
}
