package main

import (
	"math"
	"time"
)

func ambientRecommendation(lux float64, min, max, offset int) int {
	x := []float64{0, 10, 30, 100, 200, 500, 1000, 2000}
	y := []float64{80, 80, 65, 45, 30, 15, 5, 0}
	v := 0.0
	if lux < 0 || math.IsNaN(lux) || math.IsInf(lux, 0) {
		return -1
	}
	for i := 1; i < len(x); i++ {
		if lux <= x[i] {
			t := (math.Log1p(lux) - math.Log1p(x[i-1])) / (math.Log1p(x[i]) - math.Log1p(x[i-1]))
			v = y[i-1] + (y[i]-y[i-1])*t
			break
		}
	}
	return int(math.Round(clamp(v+float64(offset), float64(min), float64(max))))
}
func normalizeWarmth46(p WarmthProfile) WarmthProfile {
	if p.AmbientMin == 0 && p.AmbientMax == 0 {
		p.AmbientMax = 100
	}
	return p
}
func (w *WarmthController) setLux46(now time.Time, lux float64, fresh bool) {
	w.mu.Lock()
	defer w.publishAndUnlock()
	if !fresh || ambientRecommendation(lux, 0, 100, 0) < 0 {
		w.ambientFresh = false
		w.ambientTime = time.Time{}
		return
	}
	if !w.ambientFresh || w.ambientTime.IsZero() {
		w.ambientLux = lux
	} else {
		dt := math.Max(0, math.Min(10, now.Sub(w.ambientTime).Seconds()))
		alpha := 1 - math.Exp(-dt/3)
		w.ambientLux += alpha * (lux - w.ambientLux)
	}
	w.ambientTime = now
	w.ambientFresh = true
}
func (w *WarmthController) ambientLevel(now time.Time) (int, bool) {
	if !w.ambientFresh || w.ambientTime.IsZero() || now.Sub(w.ambientTime) > 4*time.Second || now.Before(w.ambientTime) {
		w.ambientFresh = false
		w.ambientAppliedAt = time.Time{}
		return 0, false
	}
	p := normalizeWarmth46(w.profile)
	target := ambientRecommendation(w.ambientLux, p.AmbientMin, p.AmbientMax, p.AmbientOffset)
	prev := 0
	if w.effective != nil {
		prev = *w.effective
	}
	delta := target - prev
	dt := 2.0
	if !w.ambientAppliedAt.IsZero() {
		dt = clamp(now.Sub(w.ambientAppliedAt).Seconds(), 0, 2)
	}
	w.ambientAppliedAt = now
	if math.Abs(float64(delta)) <= 2 {
		return prev, true
	}
	limit := int(math.Floor(dt * 3))
	if delta > limit {
		delta = limit
	}
	if delta < -limit {
		delta = -limit
	}
	return prev + delta, true
}
