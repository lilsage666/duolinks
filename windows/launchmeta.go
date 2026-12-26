package main

import (
	"bytes"
	"encoding/base64"
	"image/png"
	"strings"
)

func validLaunchIcon(s string) bool {
	if s == "" || len(s) > 3000 {
		return false
	}
	raw, e := base64.StdEncoding.Strict().DecodeString(s)
	if e != nil {
		return false
	}
	conf, e := png.DecodeConfig(bytes.NewReader(raw))
	return e == nil && conf.Width > 0 && conf.Height > 0 && conf.Width <= 64 && conf.Height <= 64
}
func plainLaunchName(s string) string {
	s = cleanCatalogName(strings.TrimSpace(s))
	if len(s) >= 4 && strings.EqualFold(s[len(s)-4:], ".exe") {
		s = s[:len(s)-4]
	}
	return s
}

func launchSavedName(a Action) string {
	if a.DisplayName != "" {
		return a.DisplayName
	}
	return strings.TrimPrefix(a.Label, "打开 ")
}
