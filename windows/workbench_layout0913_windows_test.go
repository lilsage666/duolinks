//go:build windows && amd64 && qareadonly

package main

import "testing"

func TestNativeEmptyWorkbenchLayout0913(t *testing.T) {
	old := lightDir
	lightDir = t.TempDir()
	defer func() { lightDir = old }()
	const file = "workbench-system-v17.json"
	explicit := []string{}
	if !validSystemTiles(explicit) || validSystemTiles(nil) {
		t.Fatal("empty layout contract")
	}
	if err := writeLocalJSON(file, explicit); err != nil {
		t.Fatal(err)
	}
	var saved []string
	if !loadLocalJSON(file, &saved) || saved == nil || len(saved) != 0 || !validSystemTiles(saved) {
		t.Fatal("explicit empty layout not durable")
	}
}
