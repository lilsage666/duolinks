package main

import (
	"errors"
	"strings"
	"time"
	"unicode/utf16"
)

// Only one application-owned Run value is managed. No arbitrary startup commands.
const startupValueName = "duolinks.LocalConsole"

func startupCommand(exe string, absolute, exists bool) (string, error) {
	if !absolute || !exists || !strings.HasSuffix(strings.ToLower(exe), ".exe") || strings.ContainsAny(exe, "\"\x00\r\n") {
		return "", errors.New("无法确认当前程序的绝对路径")
	}
	cmd := "\"" + exe + "\" --autostart"
	if len(utf16.Encode([]rune(cmd))) > 259 {
		return "", errors.New("程序路径过长，无法登记Windows启动项")
	}
	return cmd, nil
}

type StartupStore interface {
	Read() (string, bool, error)
	Write(string) error
	Delete() error
}

func setStartup(store StartupStore, enabled bool, command string) error {
	if !enabled {
		if e := store.Delete(); e != nil {
			return e
		}
		_, exists, e := store.Read()
		if e != nil {
			return e
		}
		if exists {
			return errors.New("Windows未确认启动项已删除")
		}
		return nil
	}
	if command == "" {
		return errors.New("程序路径无法确认")
	}
	if err := store.Write(command); err != nil {
		return err
	}
	actual, ok, err := store.Read()
	if err != nil {
		return err
	}
	if !ok || actual != command {
		return errors.New("Windows未确认启动项登记")
	}
	return nil
}

// Only authenticated valid GET /v1/status counts as a peer. Two separated
// heartbeats establish an edge; status polling and LAN-service-only do not.
const peerFresh = 12 * time.Second
const peerStabilize = 350 * time.Millisecond

type PeerConnection struct {
	first, last time.Time
	online      bool
	serial      uint64
}

func (p *PeerConnection) reset() { p.first = time.Time{}; p.last = time.Time{}; p.online = false }
func (p *PeerConnection) fresh(now time.Time) bool {
	if p.last.IsZero() || now.Before(p.last) || now.Sub(p.last) > peerFresh {
		p.reset()
		return false
	}
	return p.online
}
func (p *PeerConnection) mark(now time.Time) {
	p.fresh(now)
	if p.first.IsZero() {
		p.first = now
	}
	p.last = now
	if !p.online && now.Sub(p.first) >= peerStabilize {
		p.online = true
		p.serial++
	}
}
