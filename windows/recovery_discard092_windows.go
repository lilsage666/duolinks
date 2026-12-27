//go:build windows && amd64

package main

import (
	"errors"
	"os"
	"path/filepath"
)

// Only the native local settings UI calls this after explicit confirmation.
// Delete only the exact interrupted calibration recovery record.
func discardLegacyCalibrationRecovery092() error {
	if qaReadOnly || lightDir == "" {
		return errors.New("恢复配置不可写")
	}
	return app.discardLegacyCalRecovery092(func() error {
		e := os.Remove(filepath.Join(lightDir, "cal-recovery-v5.json"))
		if os.IsNotExist(e) {
			return nil
		}
		return e
	})
}
