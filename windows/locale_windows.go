//go:build windows && amd64

package main

import "strings"

var uiPreference = "system"
var languageProc = k32.NewProc("GetUserDefaultUILanguage")

func readSystemUILocale() string { id, _, _ := languageProc.Call(); return systemUILocale(uint16(id)) }
func nativeText(s string) string {
	return localizedText(resolvedUILocale(uiPreference, readSystemUILocale()), s)
}
func loadUILanguage() {
	var p string
	if loadLocalJSON("ui-language-v1.json", &p) && validUILanguage(p) {
		uiPreference = p
	} else {
		uiPreference = "system"
	}
}
func updateWindowLanguage() {
	if hwnd != 0 {
		setTxt.Call(hwnd, ptr(u(nativeText("duolinks  |  局域网控制台"))))
	}
}
func translateDialog(s string) string {
	v := nativeText(s)
	if v != s {
		return v
	}
	if strings.HasPrefix(s, "无法检查duolinks重复运行：") {
		return nativeText("无法检查duolinks重复运行：") + strings.TrimPrefix(s, "无法检查duolinks重复运行：")
	}
	return s
}
