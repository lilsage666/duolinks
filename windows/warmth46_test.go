package main

import (
	"encoding/json"
	"math"
	"testing"
	"time"
)

func TestV46LuxRecommendation(t *testing.T) {
	last := 101
	for i := 0; i <= 3000; i++ {
		n := ambientRecommendation(float64(i), 0, 100, 0)
		if n > last || n < 0 {
			t.Fatal(i, n, last)
		}
		last = n
	}
	for _, v := range []struct {
		lux float64
		n   int
	}{{0, 80}, {10, 80}, {30, 65}, {100, 45}, {200, 30}, {500, 15}, {1000, 5}, {2000, 0}} {
		if ambientRecommendation(v.lux, 0, 100, 0) != v.n {
			t.Fatal(v)
		}
	}
	if ambientRecommendation(math.NaN(), 0, 100, 0) != -1 || ambientRecommendation(0, 20, 70, 10) != 70 || ambientRecommendation(2000, 20, 70, -5) != 20 {
		t.Fatal("bounds")
	}
}
func TestV46AmbientValidityAndSlew(t *testing.T) {
	w := newWarmth()
	w.profile.Mode = "ambient"
	now := time.Now()
	if _, ok := w.ambientLevel(now); ok {
		t.Fatal("unknown")
	}
	w.setLux46(now, 0, true)
	n, ok := w.ambientLevel(now)
	if !ok || n != 6 {
		t.Fatal(n, ok)
	}
	w.effective = &n
	w.setLux46(now.Add(2*time.Second), 0, true)
	n, ok = w.ambientLevel(now.Add(2 * time.Second))
	if !ok || n != 12 {
		t.Fatal(n, ok)
	}
	if _, ok = w.ambientLevel(now.Add(8 * time.Second)); ok {
		t.Fatal("stale")
	}
	p := defaultWarmth()
	p.Mode = "ambient"
	p.AmbientOffset = -13
	p.AmbientMin = 12
	p.AmbientMax = 77
	b, _ := json.Marshal(p)
	var restored WarmthProfile
	if json.Unmarshal(b, &restored) != nil || !validWarmth(restored) || p != restored {
		t.Fatal(restored)
	}
}
