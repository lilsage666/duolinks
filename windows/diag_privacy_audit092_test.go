package main

import (
	"strings"
	"testing"
	"time"
)

func TestDiagAudit092EveryAllowedCategoryExportable(t *testing.T) {
	for code := range allowedDiagEvents092 {
		report := generateDiagReport092([]diagnosticRow092{makeDiagRow092("brightness", "brightness", "Brightness", "limited", "read only", "No write confirmation")}, "2026-12-27 07:00 UTC", []diagEvent092{{code, time.Now()}})
		if !safeDiagReport092(report) {
			t.Errorf("valid fixed category rejected: %s", code)
		}
	}
}
func TestDiagAudit092WhitelistSensitiveFields(t *testing.T) {
	samples := []string{"192.168.1.123", `C:\Users\HiddenName\Documents`, "Bearer abcdef0123456789", "12345678-aaaa-bbbb-cccc-123456789abc", "aa:bb:cc:dd:ee:ff", "serial: SN-PRIVATE-123", "token: abcdef", "https://localhost:1234/test", "user@example.com", "1234567890abcdefghijklmnopqrstuvwxyz", "fe80:abcd:1234:5678::abcd"}
	rows := []diagnosticRow092{}
	for _, s := range samples {
		rows = append(rows, makeDiagRow092("display", "test", "Read only", "unknown", s, s))
	}
	rows = append(rows, makeDiagRow092("display", "model", "Model", "supported", "SHP1234", "Known model"))
	report := generateDiagReport092(rows, "2026-12-27 07:00 UTC", []diagEvent092{})
	if !safeDiagReport092(report) {
		t.Fatal("sanitized report rejected")
	}
	for _, s := range samples {
		if strings.Contains(report, s) {
			t.Fatal("synthetic sensitive text leaked")
		}
	}
	if !strings.Contains(report, "SHP1234") {
		t.Fatal("whitelisted model discarded")
	}
}

func TestDiagAudit092NoLANAndBoundedRing(t *testing.T) {
	a, s := testMulti91(t)
	token := reg91(t, a, s, aid91, "synthetic phone", "")
	for _, path := range []string{"/diagnostics92", "/v92/diagnostics", "/v92/report", "/v92/diagnosticsReport92"} {
		for _, method := range []string{"GET", "POST"} {
			if r := tx91(t, s, method, path, aid91, token, map[string]any{}); r.code == 200 {
				t.Fatal("local diagnostics exposed on LAN", path)
			}
		}
	}
	// Fixed category only; minute-grained ring stores a bounded count.
	diagnosticEvents092.Lock()
	old := append([]diagEvent092(nil), diagnosticEvents092.rows...)
	diagnosticEvents092.rows = nil
	diagnosticEvents092.Unlock()
	defer func() { diagnosticEvents092.Lock(); diagnosticEvents092.rows = old; diagnosticEvents092.Unlock() }()
	n := time.Date(2026, 1, 1, 0, 0, 0, 0, time.UTC)
	for i := 0; i < 80; i++ {
		at := n.Add(time.Minute * time.Duration(i))
		recordDiagEvent092("brightness_write_refused", at)
		recordDiagEvent092("brightness_write_refused", at)
		recordDiagEvent092("private-192.168.1.2", at)
	}
	diagnosticEvents092.Lock()
	rows := append([]diagEvent092(nil), diagnosticEvents092.rows...)
	diagnosticEvents092.Unlock()
	if len(rows) != diagMaxEvents092 || rows[0].Minute != n.Add(40*time.Minute) || rows[len(rows)-1].Minute != n.Add(79*time.Minute) {
		t.Fatal("bounded or dedupe failure")
	}
	report := generateDiagReport092(nil, "2026-01-01 00:00 UTC", rows)
	if !safeDiagReport092(report) || strings.Contains(report, "192.168.") || len(report) > diagMaxReport092 {
		t.Fatal("ring report invalid")
	}
}
