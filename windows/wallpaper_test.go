package main

import (
	"bytes"
	"encoding/json"
	"image"
	imgcolor "image/color"
	"image/jpeg"
	"image/png"
	"testing"
)

func TestV34WallpaperBoundedLocalBitmap(t *testing.T) {
	img := image.NewRGBA(image.Rect(0, 0, 32, 16))
	for y := 0; y < 16; y++ {
		for x := 0; x < 32; x++ {
			if x < 16 {
				img.SetRGBA(x, y, imgcolor.RGBA{R: 0, G: 0, B: 0, A: 255})
			} else {
				img.SetRGBA(x, y, imgcolor.RGBA{R: 255, G: 255, B: 255, A: 255})
			}
		}
	}
	var raw bytes.Buffer
	if e := png.Encode(&raw, img); e != nil {
		t.Fatal(e)
	}
	data, e := prepareWallpaper(raw.Bytes())
	if e != nil || !validStoredWallpaper(data) {
		t.Fatal(e)
	}
	d, e := jpeg.Decode(bytes.NewReader(data))
	if e != nil {
		t.Fatal(e)
	}
	r1, g1, b1, _ := d.At(3, 7).RGBA()
	r2, g2, b2, _ := d.At(28, 7).RGBA()
	for _, v := range []uint32{r1, g1, b1} {
		if v/257 < 191 || v/257 > 198 {
			t.Fatal("white veil mismatch", v/257)
		}
	}
	for _, v := range []uint32{r2, g2, b2} {
		if v/257 < 250 {
			t.Fatal("white altered", v/257)
		}
	}
	for _, bad := range [][]byte{nil, []byte("<svg onload='x'/>"), []byte("https://example.invalid/wall.jpg")} {
		if _, e = prepareWallpaper(bad); e == nil {
			t.Fatal("invalid photo accepted")
		}
	}
	for _, m := range []string{"dynamic", "static", "wallpaper"} {
		if !validBackgroundMode(m) {
			t.Fatal(m)
		}
	}
	if validBackgroundMode("https://example.invalid") {
		t.Fatal("arbitrary background mode")
	}
}
func TestV34LegacyWarmthProfileValuesAndToggleCompatibility(t *testing.T) {
	a, s := fixture(t)
	solar := newSolar()
	w, f := mockWarmth(t)
	a.solar = solar
	a.warmth = w
	a.manualPermission = true
	var old WarmthProfile
	if e := json.Unmarshal([]byte(`{"enabled":false,"mode":"schedule","strength":77,"dayStrength":23,"nightStrength":88,"sunrise":"06:12","sunset":"20:45","transitionMinutes":50}`), &old); e != nil {
		t.Fatal(e)
	}
	if e := w.configure(old, wallTime(12, 0)); e != nil {
		t.Fatal(e)
	}
	for _, v := range []string{`{"enabled":true}`, `{"enabled":false}`} {
		c, r := req(t, s, a.token, "POST", "/v8/warmth-enhanced", "application/json", []byte(v))
		if c != 409 || r["ok"] != false {
			t.Fatal(c, r)
		}
	}
	st := w.status(true)
	if st.WarmthProfile != normalizeWarmth46(old) || f.writes != 0 || !st.Continuous || !st.Enhanced {
		t.Fatal("legacy toggle changed profile or curve", st)
	}
}

func TestAudit91SilkMotionMigration(t *testing.T) {
	for _, c := range []struct {
		old    string
		pref   bool
		want   string
		motion bool
	}{
		{"dynamic", false, "dynamic", true}, {"static", true, "static", false},
		{"silk", false, "static", false}, {"silk", true, "dynamic", true},
		{"wallpaper", true, "wallpaper", true}, {"wallpaper", false, "wallpaper", false},
		{"unknown", false, "static", false},
	} {
		m, p := resolveBackground91(c.old, c.pref)
		if m != c.want || p != c.motion {
			t.Fatal(c, m, p)
		}
	}
}
