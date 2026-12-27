package main

import (
	"bytes"
	"crypto/sha256"
	"crypto/subtle"
	"encoding/hex"
	"encoding/json"
	"errors"
	"io"
)

type GrantBits struct {
	Brightness bool `json:"brightness"`
	Stats      bool `json:"stats"`
	Remote     bool `json:"remote"`
	Actions    bool `json:"actions"`
	Launch     bool `json:"launch"`
	System     bool `json:"system"`
	Catalog    bool `json:"catalog"`
}
type GrantRecord struct {
	Version int       `json:"version"`
	Pairing string    `json:"pairing"`
	Address string    `json:"address"`
	Bits    GrantBits `json:"bits"`
}

func pairingFingerprint(token string) string {
	h := sha256.Sum256([]byte("duolinks-authorized-device-v40\x00" + token))
	return hex.EncodeToString(h[:])
}
func normalizeGrantBits(b GrantBits, statsEnabled bool) GrantBits {
	if !b.Remote {
		b.Actions = false
	}
	if !b.Launch {
		b.Catalog = false
	}
	if !statsEnabled {
		b.Stats = false
	}
	return b
}
func encodeGrantRecord(token, address string, b GrantBits) ([]byte, error) {
	p, e := serviceIntent(true, address)
	if e != nil || len(token) != 24 {
		return nil, errors.New("配对或局域网身份无效")
	}
	return json.Marshal(GrantRecord{Version: 1, Pairing: pairingFingerprint(token), Address: p.Address, Bits: normalizeGrantBits(b, true)})
}
func decodeGrantRecord(raw []byte, token, address string) (GrantBits, bool) {
	if len(raw) == 0 || len(raw) > 4096 || len(token) != 24 {
		return GrantBits{}, false
	}
	p, e := serviceIntent(true, address)
	if e != nil {
		return GrantBits{}, false
	}
	var r GrantRecord
	d := json.NewDecoder(bytes.NewReader(raw))
	d.DisallowUnknownFields()
	if d.Decode(&r) != nil || d.Decode(new(any)) != io.EOF || r.Version != 1 || r.Address != p.Address || subtle.ConstantTimeCompare([]byte(r.Pairing), []byte(pairingFingerprint(token))) != 1 {
		return GrantBits{}, false
	}
	if r.Bits != normalizeGrantBits(r.Bits, true) {
		return GrantBits{}, false
	}
	return r.Bits, true
}

// Scope is assigned only after a successful listener bind. Caller holds a.mu.
func (a *App) openGrantScopeLocked(address string, b GrantBits) {
	a.grantAddress = address
	a.grants = normalizeGrantBits(b, a.stats.status(true).Enabled)
	a.grantSuspendRemote = false
	a.applyGrantsLocked(a.grants)
}
func (a *App) applyGrantsLocked(b GrantBits) {
	// Authorization state only. Never replay an action, old target, hold, ramp or ticket.
	b = normalizeGrantBits(b, a.stats.status(true).Enabled)
	if a.manualPermission != b.Brightness {
		a.manualSerial++
	}
	a.manualPermission = b.Brightness
	if a.remote != b.Remote || a.actionEnabled != b.Actions {
		a.binding++
		a.cancelVoiceTicketLocked()
		a.target = 0
	}
	a.remote = b.Remote
	a.followForeground = true
	a.actionEnabled = b.Actions
	a.sysEnabled = b.System
	a.launchEnabled = b.Launch
	if a.catalog.Enabled != b.Catalog {
		a.resetCatalogLocked()
		a.catalog.Enabled = b.Catalog && a.catalog.Provider != nil
	}
	_ = a.stats.setRemote(b.Stats)
}
func (a *App) updateGrantLocked(kind string, on bool) error {
	if !a.alive || a.grantSave == nil || a.grantAddress == "" {
		return errors.New("须先启动可信局域网服务")
	}
	selected := -1
	if a.multi91 != nil {
		selected = a.multi91.find91(a.multi91.Primary)
		if selected < 0 {
			return errors.New("请先选择已配对手机")
		}
		if selected >= 0 && a.multi91.Primary == legacy91 {
			selected = -1
		}
	}
	next := a.grants
	if selected >= 0 {
		next = a.multi91.Devices[selected].Grants
	}
	switch kind {
	case "brightness":
		next.Brightness = on
	case "stats":
		if on && !a.stats.status(true).Enabled {
			return errors.New("请先启用统计")
		}
		next.Stats = on
	case "remote":
		next.Remote = on
		next.Actions = on // explicit primary remote button as prior behavior
	case "actions":
		if on && !next.Remote {
			return errors.New("须先开启遥控")
		}
		next.Actions = on
	case "system":
		next.System = on
	case "launch":
		next.Launch = on
	case "catalog":
		if on && (!next.Launch || a.catalog.Provider == nil) {
			return errors.New("须先授权应用启动")
		}
		next.Catalog = on
	default:
		return errors.New("未知授权")
	}
	next = normalizeGrantBits(next, a.stats.status(true).Enabled)
	if selected >= 0 {
		n := a.multi91.copy91()
		n.Devices[selected].Grants = next
		if e := a.multi91.commit91(n); e != nil {
			return e
		}
		a.refreshGrants91Locked()
		return nil
	}
	if e := a.grantSave(a.token, a.grantAddress, next); e != nil {
		if on {
			return errors.New("无法安全保存授权；未开启")
		}
		// Revocation remains effective now; remove any previous protected grant
		// so failed persistence cannot silently resurrect a revoked authorization.
		a.grants = GrantBits{}
		a.applyGrantsLocked(a.grants)
		if a.grantInvalidate != nil {
			if e = a.grantInvalidate(); e != nil {
				return errors.New("授权已临时全部撤销，但安全配置无法清除；请检查配置目录权限")
			}
		}
		return errors.New("授权保存失败；已清除全部持久授权")
	}
	a.grants = next
	if a.multi91 != nil {
		a.refreshGrants91Locked()
	} else {
		a.applyGrantsLocked(next)
	}
	return nil
}

// Runtime-only suspension for calibration. The live target and ticket are
// invalidated; permission is reinstated only after cal/recovery complete.
func (a *App) restoreSuspendedRemoteLocked() {
	if a.grantSuspendRemote && a.alive && !a.cal.Active && !a.recovery {
		a.grantSuspendRemote = false
		if a.multi91 != nil {
			a.refreshGrants91Locked()
		} else {
			a.applyGrantsLocked(a.grants)
		}
	}
}
