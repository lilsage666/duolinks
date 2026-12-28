//go:build windows && amd64

package main

import (
	"context"
	"encoding/binary"
	"os"
	"path/filepath"
	"testing"
	"time"
)

func TestSpeechSelection916(t *testing.T) {
	d := t.TempDir()
	py := filepath.Join(d, "python.exe")
	if e := os.WriteFile(py, []byte("fixture"), 0600); e != nil {
		t.Fatal(e)
	}
	a, b := filepath.Join(d, "portable"), filepath.Join(d, "legacy")
	write := func(dir string, names ...string) {
		t.Helper()
		if e := os.MkdirAll(dir, 0700); e != nil {
			t.Fatal(e)
		}
		for _, n := range names {
			if e := os.WriteFile(filepath.Join(dir, n), []byte("data"), 0600); e != nil {
				t.Fatal(e)
			}
		}
	}
	pick := func() speechInstall916 { return findSpeech916([]string{py}, []string{a, b}) }
	if pick().issue != "未找到本地语音模型" {
		t.Fatal("absent")
	}
	write(a, "model.bin")
	if pick().issue != "本地语音模型文件不完整" {
		t.Fatal("partial")
	}
	write(b, "config.json", "model.bin", "tokenizer.json")
	if x := pick(); x.model != b || x.issue != "" {
		t.Fatal("complete legacy model must win over incomplete portable model without a worker")
	}
	write(a, "config.json", "tokenizer.json")
	if pick().model != a {
		t.Fatal("complete portable model should win")
	}
	if x := findSpeech916(nil, []string{a}); x.issue != "已找到模型，未找到 Python" {
		t.Fatal("missing runtime mislabeled")
	}
	if e := os.WriteFile(filepath.Join(a, "config.json"), nil, 0600); e != nil {
		t.Fatal(e)
	}
	if pick().model != b {
		t.Fatal("empty portable config")
	}
}
func TestSpeechLocalReadOnly916(t *testing.T) {
	if os.Getenv("DUOLINKS_QA_NATIVE_VOICE") != "1" {
		t.Skip("opt-in offline native load and synthetic silence")
	}
	d := t.TempDir()
	old, e0 := os.Getwd()
	if e0 != nil {
		t.Fatal(e0)
	}
	if e0 = os.Chdir(d); e0 != nil {
		t.Fatal(e0)
	}
	t.Cleanup(func() { _ = os.Chdir(old) })
	ctx, cancel := context.WithTimeout(context.Background(), 90*time.Second)
	defer cancel()
	if ok, why := speechInspect916(); !ok {
		t.Fatal(why)
	}
	if got := probeSpeech916(ctx); got != "本地语音模型加载成功" {
		t.Fatal(got)
	}
	t.Log("offline model loaded via embedded worker in standalone test executable")
	wav := make([]byte, 44+32000)
	copy(wav, "RIFF")
	binary.LittleEndian.PutUint32(wav[4:], uint32(len(wav)-8))
	copy(wav[8:], "WAVEfmt ")
	binary.LittleEndian.PutUint32(wav[16:], 16)
	binary.LittleEndian.PutUint16(wav[20:], 1)
	binary.LittleEndian.PutUint16(wav[22:], 1)
	binary.LittleEndian.PutUint32(wav[24:], 16000)
	binary.LittleEndian.PutUint32(wav[28:], 32000)
	binary.LittleEndian.PutUint16(wav[32:], 2)
	binary.LittleEndian.PutUint16(wav[34:], 16)
	copy(wav[36:], "data")
	binary.LittleEndian.PutUint32(wav[40:], 32000)
	p := filepath.Join(d, "silence.wav")
	if e := os.WriteFile(p, wav, 0600); e != nil {
		t.Fatal(e)
	}
	b, e := runSpeech916(ctx, speechInstallLocal916(), p)
	if e != nil {
		t.Fatal(e)
	}
	if len(b) == 0 {
		t.Fatal("no response")
	}
	t.Log("synthetic silence completed without a microphone or text injection")
}
