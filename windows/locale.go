package main

import (
	_ "embed"
	"encoding/json"
	"strings"
)

//go:embed locales/en.json
var englishJSON string
var nativeCatalog = func() map[string]string {
	m := map[string]string{}
	if err := json.Unmarshal([]byte(englishJSON), &m); err != nil {
		panic(err)
	}
	return m
}()

func validUILanguage(p string) bool { return p == "system" || p == "en" || p == "zh-CN" }
func systemUILocale(lang uint16) string {
	if lang&1023 == 4 {
		return "zh-CN"
	}
	return "en"
}
func resolvedUILocale(p, system string) string {
	if p == "zh-CN" || p == "en" {
		return p
	}
	return system
}
func localizedText(locale, s string) string {
	if locale == "en" {
		if v, ok := nativeCatalog[strings.TrimSpace(s)]; ok {
			return strings.Replace(s, strings.TrimSpace(s), v, 1)
		}
	}
	return s
}
