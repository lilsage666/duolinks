package main

import "testing"

func TestV22PersonalityDefaultsIndependent(t *testing.T) {
	e, i := lampPersonalityValues(lampPersonalityPrefs{})
	if !e || !i {
		t.Fatal("default")
	}
	no := false
	e, i = lampPersonalityValues(lampPersonalityPrefs{EmotionEnabled: &no})
	if e || !i {
		t.Fatal("emotion setting coupled")
	}
	e, i = lampPersonalityValues(lampPersonalityPrefs{IdleEnabled: &no})
	if !e || i {
		t.Fatal("idle setting coupled")
	}
	e, i = lampPersonalityValues(lampPersonalityPrefs{&no, &no})
	if e || i {
		t.Fatal("both off")
	}
}
