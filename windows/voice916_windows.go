//go:build windows && amd64

package main

import (
	"context"
	_ "embed"
	"errors"
	"os"
	"os/exec"
	"path/filepath"
	"strings"
	"sync/atomic"
	"syscall"
	"time"
)

// Local reviewed implementation travels inside the EXE, independently of its launch directory.
//
//go:embed voice_worker.py
var speechWorker916 string
var probeInProgress916 atomic.Bool

type speechInstall916 struct{ python, model, issue string }

func nonempty916(path string) bool {
	info, e := os.Stat(path)
	return e == nil && info.Mode().IsRegular() && info.Size() > 0
}
func findSpeech916(pys, models []string) speechInstall916 {
	var out speechInstall916
	for _, p := range pys {
		if filepath.IsAbs(p) && !strings.Contains(strings.ToLower(filepath.Clean(p)), `\microsoft\windowsapps\`) && nonempty916(p) {
			out.python = p
			break
		}
	}
	partial := false
	for _, dir := range models {
		if !filepath.IsAbs(dir) {
			continue
		}
		if fi, e := os.Stat(dir); e != nil || !fi.IsDir() {
			continue
		}
		partial = true
		if nonempty916(filepath.Join(dir, "model.bin")) && nonempty916(filepath.Join(dir, "tokenizer.json")) && nonempty916(filepath.Join(dir, "config.json")) {
			out.model = dir
			break
		}
	}
	switch {
	case out.model == "" && partial:
		out.issue = "本地语音模型文件不完整"
	case out.model == "":
		out.issue = "未找到本地语音模型"
	case out.python == "":
		out.issue = "已找到模型，未找到 Python"
	}
	return out
}
func speechInstallLocal916() speechInstall916 {
	home, e := os.UserHomeDir()
	exe, _ := os.Executable()
	var ms, ps []string
	if filepath.IsAbs(exe) {
		ms = append(ms, filepath.Join(filepath.Dir(exe), "model"))
	}
	if e == nil && filepath.IsAbs(home) {
		ms = append(ms, filepath.Join(home, "Documents", "DeskLink-V2-ASR", "model"))
		ps = append(ps, filepath.Join(home, "AppData", "Local", "Programs", "Python", "Python312", "python.exe"))
	}
	py, _ := exec.LookPath("python.exe")
	ps = append(ps, py)
	return findSpeech916(ps, ms)
}
func speechInspect916() (bool, string) { i := speechInstallLocal916(); return i.issue == "", i.issue }
func speechReady() bool                { ok, _ := speechInspect916(); return ok }
func runSpeech916(ctx context.Context, i speechInstall916, arg string) ([]byte, error) {
	if i.issue != "" || i.python == "" || i.model == "" {
		return nil, errors.New(i.issue)
	}
	cmd := exec.CommandContext(ctx, i.python, "-E", "-B", "-c", speechWorker916, i.model, arg)
	cmd.SysProcAttr = &syscall.SysProcAttr{HideWindow: true}
	b, e := cmd.Output()
	if ctx.Err() != nil {
		return nil, errors.New("本地语音检测超时")
	}
	if e != nil {
		if r, ok := e.(*exec.ExitError); ok {
			switch r.ExitCode() {
			case 41:
				return nil, errors.New("已找到模型，语音运行库未就绪")
			case 42:
				return nil, errors.New("已找到模型，但无法加载")
			}
		}
		return nil, errors.New("本地语音引擎运行失败")
	}
	return b, nil
}
func speechRecognize(ctx context.Context, path string) (string, error) {
	b, e := runSpeech916(ctx, speechInstallLocal916(), path)
	if e != nil {
		return "", e
	}
	return parseSpeechOutput(b, nativeSimplifiedChinese)
}
func probeSpeech916(ctx context.Context) string {
	b, e := runSpeech916(ctx, speechInstallLocal916(), "--probe")
	if e != nil {
		return e.Error()
	}
	if string(b) != "ready" {
		return "本地语音引擎运行失败"
	}
	return "本地语音模型加载成功"
}
func requestSpeechProbe916() {
	if !probeInProgress916.CompareAndSwap(false, true) {
		return
	}
	go func() {
		defer probeInProgress916.Store(false)
		ctx, cancel := context.WithTimeout(context.Background(), 30*time.Second)
		defer cancel()
		box(probeSpeech916(ctx))
	}()
}
