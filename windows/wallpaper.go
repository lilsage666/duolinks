package main

import (
	"bytes"
	"errors"
	"image"
	imgcolor "image/color"
	"image/jpeg"
	_ "image/png"
	"math"
)

const wallpaperMaxBytes = 25 * 1024 * 1024
const wallpaperMaxOutput = 600 * 1024

func validBackgroundMode(s string) bool { return s == "dynamic" || s == "static" || s == "wallpaper" }

// The visual choice "silk" now has one entry point. Existing internal modes
// remain unchanged so upgrades and downgrades retain their motion preference.
func silkMode(motion bool) string {
	if motion {
		return "dynamic"
	}
	return "static"
}
func resolveBackground91(mode string, motion bool) (string, bool) {
	switch mode {
	case "silk":
		return silkMode(motion), motion
	case "dynamic":
		return mode, true
	case "static":
		return mode, false
	case "wallpaper":
		return mode, motion
	default:
		return silkMode(motion), motion
	}
}

func prepareWallpaper(raw []byte) ([]byte, error) {
	if len(raw) == 0 || len(raw) > wallpaperMaxBytes {
		return nil, errors.New("图片不超过25 MB")
	}
	cfg, format, e := image.DecodeConfig(bytes.NewReader(raw))
	if e != nil || (format != "jpeg" && format != "png") || cfg.Width < 1 || cfg.Height < 1 || cfg.Width > 8192 || cfg.Height > 8192 || int64(cfg.Width)*int64(cfg.Height) > 24_000_000 {
		return nil, errors.New("只支持尺寸安全的本机JPG/PNG图片")
	}
	img, _, e := image.Decode(bytes.NewReader(raw))
	if e != nil {
		return nil, errors.New("图片无法解码")
	}
	w, h := cfg.Width, cfg.Height
	if w > 960 || h > 960 {
		scale := 960 / float64(max(w, h))
		w = max(1, int(float64(w)*scale))
		h = max(1, int(float64(h)*scale))
	}
	b := img.Bounds()
	out := image.NewRGBA(image.Rect(0, 0, w, h))
	// Local user-selected photo at 24% against solid white, including
	// transparency compositing; code never captures another app or screen.
	for y := 0; y < h; y++ {
		for x := 0; x < w; x++ {
			r, g, bl, a := img.At(b.Min.X+x*b.Dx()/w, b.Min.Y+y*b.Dy()/h).RGBA()
			blend := func(v uint32) uint8 { return uint8(255 - math.Round(.24*float64(a-v)/257)) }
			out.SetRGBA(x, y, imgcolor.RGBA{blend(r), blend(g), blend(bl), 255})
		}
	}
	var buf bytes.Buffer
	if e = jpeg.Encode(&buf, out, &jpeg.Options{Quality: 85}); e != nil || buf.Len() > wallpaperMaxOutput {
		return nil, errors.New("壁纸转换失败")
	}
	return buf.Bytes(), nil
}
func validStoredWallpaper(b []byte) bool {
	if len(b) == 0 || len(b) > wallpaperMaxOutput {
		return false
	}
	c, format, e := image.DecodeConfig(bytes.NewReader(b))
	return e == nil && format == "jpeg" && c.Width > 0 && c.Height > 0 && c.Width <= 960 && c.Height <= 960
}
