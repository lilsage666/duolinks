package main

import (
	"errors"
	"strings"
	"time"
)

// Caller holds a.mu. Old DDC IDs describe a GDI name, friendly name and
// index, not the physical DisplayConfig target; never retarget them silently.
func (a *App) canDiscardLegacyCalRecovery092Locked() bool {
	return a.recovery && !a.cal.Active && strings.HasPrefix(a.recoveryID, "DDC:") &&
		a.display.ID != a.recoveryID
}

// Local-only operation. The trusted UI must obtain explicit confirmation first.
// Never reads/writes hardware or guesses another display. Persist manual before
// clearing the recovery marker so a crash cannot resume automation from stale data.
func (a *App) discardLegacyCalRecovery092(remove func() error) error {
	a.adjust.Lock()
	defer a.adjust.Unlock()
	a.mu.Lock()
	defer a.mu.Unlock()
	if !a.canDiscardLegacyCalRecovery092Locked() {
		return errors.New("没有可放弃的旧显示器恢复点")
	}
	if remove == nil || a.saveHoldMode == nil {
		return errors.New("恢复配置不可写")
	}
	if e := a.commitHoldModeLocked(false, nil); e != nil {
		return errors.New("保存手动模式失败；恢复保护仍启用")
	}
	if e := remove(); e != nil {
		return errors.New("删除旧恢复点失败；恢复保护仍启用")
	}
	a.recovery = false
	a.recoveryID = ""
	a.recoveryLevel = 0
	a.haveLux = false
	a.lastSeen = time.Time{}
	a.readings = nil
	a.applied = -1
	a.clearRampLocked()
	a.cal.Message = "已放弃旧恢复点；保持当前亮度与手动模式"
	return nil
}
