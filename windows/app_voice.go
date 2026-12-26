package main

import (
	"encoding/json"
	"errors"
	"net/http"
	"strings"
	"time"
	"unicode"
)

const appVoiceID = "edit.app_voice"

var appVoiceAction = Action{ID: appVoiceID, Label: "应用语音", Kind: "key", Value: appVoiceID}

type AppVoiceConfig struct {
	ActionID string `json:"actionId"`
	Chord    string `json:"chord"`
}

func voiceChordSpecs(ch string) []SystemKeySpec {
	switch ch {
	case "ctrl_shift_m":
		return chord(0x4d, false, 0x11, 0x10)
	case "ctrl_alt_m":
		return chord(0x4d, false, 0x11, 0x12)
	case "alt_shift_m":
		return chord(0x4d, false, 0x12, 0x10)
	case "ctrl_shift_space":
		return chord(0x20, false, 0x11, 0x10)
	}
	return nil
}
func validAppVoiceConfig(c AppVoiceConfig) bool {
	if c.ActionID == "" {
		return c.Chord == ""
	}
	return len(c.ActionID) >= 16 && bounded(c.ActionID, 80) && len(voiceChordSpecs(c.Chord)) > 0
}
func exactVoiceButtonName(s string) bool {
	s = strings.ToLower(strings.TrimSpace(s))
	switch s {
	case "dictate", "start dictation", "start voice input", "voice input", "voice typing", "start voice typing", "start listening", "search by voice", "语音输入", "開始語音輸入", "开始语音输入", "开始听写", "開始聽寫", "听写", "聽寫", "语音搜索", "語音搜尋":
		return true
	}
	return false
}
func (a *App) appVoicePathLocked() string {
	c := a.appVoiceConfig
	if !validAppVoiceConfig(c) || c.ActionID == "" {
		return ""
	}
	for _, v := range a.actions {
		if v.ID == c.ActionID && v.Kind == "launch" {
			return v.Value
		}
	}
	return ""
}
func (a *App) runAppVoice(tok string, epoch uint64, ids []string, trigger string, local bool) (int, error) {
	if trigger != "tap" || len(ids) != 1 || ids[0] != appVoiceID {
		return 400, errors.New("应用语音仅支持单次主动点击")
	}
	a.mu.Lock()
	permitted := a.alive && (local || (a.token == tok && a.epoch == epoch)) && a.remote && a.actionEnabled && a.followForeground
	a.mu.Unlock()
	if !permitted {
		return 403, errors.New("须启用当前配对的前台遥控")
	}
	a.dismissPresence(true)
	a.mu.Lock()
	defer a.mu.Unlock()
	if !a.alive || (!local && (a.token != tok || a.epoch != epoch)) || !a.remote || !a.actionEnabled || !a.followForeground {
		return 403, errors.New("须启用当前配对的前台遥控")
	}
	if a.cal.Active || a.recovery || a.sessionFn == nil || !a.sessionFn() || a.foregroundFn == nil || a.appVoiceFn == nil {
		return 409, errors.New("当前前台应用不可操作")
	}
	if len(a.audioBusy) > 0 || a.nativeVoicePending || a.voiceTicket != nil && !time.Now().After(a.voiceTicket.Expiry) {
		return 409, errors.New("正在使用手机语音输入，请先结束")
	}
	if time.Since(a.lastAction) < 1200*time.Millisecond {
		return 429, errors.New("操作过于频繁")
	}
	t, ok := a.foregroundFn()
	if !ok || !t.valid() {
		return 409, errors.New("请将目标应用置于前台，确保焦点不在密码控件")
	}
	now, ok := a.foregroundFn()
	if !ok || !sameForeground(t, now) {
		return 409, errors.New("前台或焦点已改变")
	}
	a.lastAction = time.Now()
	a.nativeVoicePending = true
	// Caller holds a.mu so token/epoch, grant and binding cannot change before
	// actual native guard/dispatch commits; no arbitrary endpoint key or text.
	err := a.appVoiceFn(t, a.appVoicePathLocked(), a.appVoiceConfig.Chord)
	a.nativeVoicePending = false
	a.nativeVoiceAt = time.Now()
	if err != nil {
		return 409, err
	}
	// Prevent immediate phone ASR double-start while the app enters voice UI.
	a.nativeVoiceAt = time.Now()
	return 200, nil
}
func (a *App) appVoiceHTTP(w http.ResponseWriter, r *http.Request, tok string, epoch uint64, ids []string, trigger string) {
	code, e := a.runAppVoice(tok, epoch, ids, trigger, false)
	if e != nil {
		fail(w, code, e.Error())
		return
	}
	reply(w, 200, map[string]any{"ok": true})
}
func containsAppVoice(ids []string) bool {
	for _, id := range ids {
		if id == appVoiceID {
			return true
		}
	}
	return false
}
func simplifyHanRuns(s string, convert func(string) (string, error)) (string, error) {
	var out strings.Builder
	var han strings.Builder
	flush := func() error {
		if han.Len() == 0 {
			return nil
		}
		mapped, e := convert(han.String())
		if e != nil {
			return e
		}
		out.WriteString(mapped)
		han.Reset()
		return nil
	}
	for _, r := range s {
		if unicode.Is(unicode.Han, r) {
			han.WriteRune(r)
		} else {
			if e := flush(); e != nil {
				return "", e
			}
			out.WriteRune(r)
		}
	}
	if e := flush(); e != nil {
		return "", e
	}
	return out.String(), nil
}

func parseSpeechOutput(b []byte, convert func(string) (string, error)) (string, error) {
	var out struct{ Text string }
	if json.Unmarshal(b, &out) != nil {
		return "", errors.New("invalid ASR output")
	}
	return simplifyHanRuns(strings.TrimSpace(out.Text), convert)
}
