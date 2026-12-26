//go:build windows && amd64

package main

import (
	"encoding/json"
	"errors"
	"os"
	"path/filepath"
)

func grantPath() string { return filepath.Join(lightDir, "device-grants-v40.dpapi") }
func invalidateStoredGrants() error {
	if lightDir == "" {
		return errors.New("配置目录不可用")
	}
	e := os.Remove(grantPath())
	if os.IsNotExist(e) {
		return nil
	}
	return e
}
func saveProtectedGrants(token, address string, b GrantBits) error {
	if qaReadOnly || lightDir == "" {
		return errors.New("授权配置不可写")
	}
	clear, e := encodeGrantRecord(token, address, b)
	if e != nil {
		return e
	}
	enc, e := protect(clear, true)
	if e != nil {
		return e
	}
	if e = os.MkdirAll(lightDir, 0700); e != nil {
		return e
	}
	f, e := os.CreateTemp(lightDir, "device-grants-*.tmp")
	if e != nil {
		return e
	}
	defer os.Remove(f.Name())
	if _, e = f.Write(enc); e != nil {
		f.Close()
		return e
	}
	if e = f.Close(); e != nil {
		return e
	}
	return os.Rename(f.Name(), grantPath())
}
func loadProtectedGrants(token, address string) (GrantBits, bool) {
	if qaReadOnly || lightDir == "" {
		return GrantBits{}, false
	}
	st, e := os.Stat(grantPath())
	if e != nil || !st.Mode().IsRegular() || st.Size() < 1 || st.Size() > 16384 {
		return GrantBits{}, false
	}
	b, e := os.ReadFile(grantPath())
	if e != nil {
		return GrantBits{}, false
	}
	clear, e := protect(b, false)
	if e != nil {
		return GrantBits{}, false
	}
	return decodeGrantRecord(clear, token, address)
}

// Statistics is a separate local opt-in. Disable must revoke sharing even on
// an ordinary app reopen with LAN deliberately stopped and no active scope.
func revokeOfflineStatsGrant(token string) error {
	st, e := os.Stat(grantPath())
	if os.IsNotExist(e) {
		return nil
	}
	if e != nil {
		return e
	}
	if !st.Mode().IsRegular() || st.Size() <= 0 || st.Size() > 16384 {
		return invalidateStoredGrants()
	}
	enc, e := os.ReadFile(grantPath())
	if e != nil {
		return e
	}
	plain, e := protect(enc, false)
	if e != nil {
		return invalidateStoredGrants()
	}
	var r GrantRecord
	if json.Unmarshal(plain, &r) != nil {
		return invalidateStoredGrants()
	}
	b, ok := decodeGrantRecord(plain, token, r.Address)
	if !ok {
		return invalidateStoredGrants()
	}
	if !b.Stats {
		return nil
	}
	b.Stats = false
	if e = saveProtectedGrants(token, r.Address, b); e != nil {
		return invalidateStoredGrants()
	}
	return nil
}
