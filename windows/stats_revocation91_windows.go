//go:build windows && amd64

package main

import (
	"errors"
	"os"
	"path/filepath"
	"time"
)

// The bridge holds gate91 exclusively across this transition. Do not
// reacquire it here. Always clear persisted old v40 and new v91 permissions.
func revokeStatsSharing91() error {
	app.mu.Lock()
	defer app.mu.Unlock()
	app.grants.Stats = false
	_ = app.stats.setRemote(false)
	legacyErr := revokeOfflineStatsGrant(app.token)
	d := app.multi91
	var registryErr error
	if d == nil {
		_, e := os.Stat(filepath.Join(lightDir, "paired-devices-v91.dpapi"))
		if e == nil {
			d, registryErr = loadRegistry91(false)
		} else if !os.IsNotExist(e) {
			registryErr = e
		}
	}
	if registryErr == nil && d != nil {
		registryErr = revokeRegistryStats91(d)
	}
	if app.alive {
		app.refreshGrants91Locked()
	}
	return errors.Join(legacyErr, registryErr)
}
func toggleStats91(enabled bool, now time.Time) error {
	if enabled {
		if app.stats.status(false).Enabled {
			return nil
		}
		if err := revokeStatsSharing91(); err != nil {
			return errors.New("原统计共享授权无法安全清除；统计未启用")
		}
		return app.stats.setEnabled(true, now)
	}
	// Persist local disable before attempting registry cleanup. If the save
	// fails, keep collection/sharing off in RAM and mark dirty for retry.
	err := app.stats.setEnabled(false, now)
	if err != nil {
		s := app.stats
		s.mu.Lock()
		s.disk.Enabled = false
		s.remote = false
		s.phoneAt = time.Time{}
		s.phoneSince = time.Time{}
		s.phoneInteractive = false
		s.phoneOther = false
		s.phones = nil
		s.lastTick = time.Time{}
		s.lastActive = false
		s.lastIdleKnown = false
		s.lastIdleHigh = false
		s.dirty = true
		s.mu.Unlock()
	}
	revokeErr := revokeStatsSharing91()
	if err != nil || revokeErr != nil {
		return errors.New("统计已暂停；设置或授权未能安全保存，请检查配置目录权限")
	}
	return nil
}
