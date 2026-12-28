package main

import (
	"crypto/sha256"
	"fmt"
	"regexp"
	"sort"
	"strings"
	"sync"
	"time"
	"unicode"
)

const diagMaxRows092 = 100
const diagMaxEvents092 = 40
const diagMaxReport092 = 60000

type diagnosticRow092 struct {
	Group  string `json:"group"`
	ID     string `json:"id"`
	Label  string `json:"label"`
	Status string `json:"status"`
	Value  string `json:"value"`
	Reason string `json:"reason"`
}
type diagnosticState092 struct {
	Status                  string             `json:"status"`
	Revision                uint64             `json:"revision"`
	CheckedAt               string             `json:"checkedAt,omitempty"`
	Rows                    []diagnosticRow092 `json:"rows"`
	Report                  string             `json:"report,omitempty"`
	Error                   string             `json:"error,omitempty"`
	Saved                   bool               `json:"saved,omitempty"`
	RecoveryActionAvailable bool               `json:"recoveryActionAvailable"`
}

var diagnosticUI092 = struct {
	sync.Mutex
	diagnosticState092
}{diagnosticState092: diagnosticState092{Status: "idle", Rows: []diagnosticRow092{}}}

type diagEvent092 struct {
	Category string
	Minute   time.Time
}

var diagnosticEvents092 struct {
	sync.Mutex
	rows     []diagEvent092
	topology [32]byte
	have     bool
}
var allowedDiagEvents092 = map[string]bool{
	"topology_changed": true, "brightness_read_unavailable": true, "brightness_write_refused": true, "brightness_readback_unconfirmed": true,
	"color_query_unavailable": true, "color_conflict": true, "service_started": true, "service_stopped": true, "discovery_unavailable": true, "discovery_recovered": true, "secure_reconnecting": true, "secure_capacity": true,
	"diagnostics_completed": true, "diagnostics_failed": true, "legacy_recovery_discarded": true,
}

func recordDiagEvent092(category string, now time.Time) {
	if !allowedDiagEvents092[category] || now.IsZero() {
		return
	}
	diagnosticEvents092.Lock()
	defer diagnosticEvents092.Unlock()
	m := now.UTC().Truncate(time.Minute)
	rows := diagnosticEvents092.rows
	if len(rows) > 0 && rows[len(rows)-1].Category == category && rows[len(rows)-1].Minute == m {
		return
	}
	if len(rows) >= diagMaxEvents092 {
		copy(rows, rows[1:])
		rows = rows[:diagMaxEvents092-1]
	}
	diagnosticEvents092.rows = append(rows, diagEvent092{category, m})
}
func observeTopology092(paths []activeDisplay092) {
	// Topology fingerprint is in-memory ONLY, never in snapshot/report.
	parts := make([]string, 0, len(paths))
	for _, p := range paths {
		parts = append(parts, fmt.Sprintf("%s|%s|%d|%t", p.Source, p.Path, p.Technology, p.Available))
	}
	sort.Strings(parts)
	h := sha256.Sum256([]byte(strings.Join(parts, "\x00")))
	diagnosticEvents092.Lock()
	changed := diagnosticEvents092.have && diagnosticEvents092.topology != h
	diagnosticEvents092.topology = h
	diagnosticEvents092.have = true
	diagnosticEvents092.Unlock()
	if changed {
		recordDiagEvent092("topology_changed", time.Now())
	}
}

var diagPrivate092 = regexp.MustCompile(`(?i)(?:\b(?:[0-9]{1,3}\.){3}[0-9]{1,3}\b|[a-z]:[\\/]|\\\\|/(?:home|Users)/|://|Bearer\s+|(?:token|pin|serial|password|secret|username)\s*[:=]\s*\S+|(?:[0-9a-f]{2}[:-]){5}[0-9a-f]{2}|(?:\b[0-9a-f]{1,4}:){3,}[0-9a-f:]+|::[0-9a-f]{1,4}\b|[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}|\b[A-Za-z0-9_=-]{24,}\b|@)`)
var diagRootPath092 = regexp.MustCompile(`(?:^|[\s=])/[A-Za-z0-9._-]`)
var diagID092 = regexp.MustCompile(`^[a-z][a-z0-9_.-]{0,36}$`)
var modelChars092 = regexp.MustCompile(`^[A-Za-z0-9][A-Za-z0-9 .()+_-]{0,47}$`)
var modelBad092 = regexp.MustCompile(`(?i)(?:serial|(?:^|\s)sn(?:\s|:|[-_])|[0-9a-f]{16,}|[0-9]{12,})`)
var versionChars092 = regexp.MustCompile(`^[0-9]{1,8}(?:\.[0-9]{1,8}){0,5}$`)

func safeDiagText092(s string) string {
	s = strings.TrimSpace(s)
	if strings.ContainsRune(s, '\\') || diagRootPath092.MatchString(s) || len([]rune(s)) > 180 || strings.IndexFunc(s, func(r rune) bool { return unicode.IsControl(r) || unicode.In(r, unicode.Cf) }) >= 0 || diagPrivate092.MatchString(s) {
		return "Unavailable (redacted)"
	}
	return s
}
func safeMonitorModel092(s string) string {
	s = strings.TrimSpace(s)
	if !modelChars092.MatchString(s) || modelBad092.MatchString(s) || diagPrivate092.MatchString(s) {
		return ""
	}
	return s
}
func driverFamily092(s string) string {
	s = strings.ToLower(s)
	switch {
	case strings.Contains(s, "nvidia"):
		return "NVIDIA"
	case strings.Contains(s, "advanced micro") || strings.Contains(s, "amd") || strings.HasPrefix(s, "ati ") || strings.Contains(s, " ati "):
		return "AMD"
	case strings.Contains(s, "intel"):
		return "Intel"
	case strings.Contains(s, "microsoft"):
		return "Microsoft"
	case strings.Contains(s, "qualcomm"):
		return "Qualcomm"
	default:
		return "Other"
	}
}
func safeDriverVersion092(s string) string {
	if !versionChars092.MatchString(strings.TrimSpace(s)) {
		return "Unknown"
	}
	// Dotted four-part driver numbers look like IPv4 to conservative report/UI
	// privacy filters; display their exact components with a distinct separator.
	return strings.ReplaceAll(strings.TrimSpace(s), ".", " / ")
}
func makeDiagRow092(group, id, label, status, value, reason string) diagnosticRow092 {
	switch group {
	case "system", "display", "brightness", "warmth", "network", "permissions", "features":
	default:
		group = "features"
	}
	if !diagID092.MatchString(id) || diagPrivate092.MatchString(id) {
		id = "unknown"
	}
	switch status {
	case "supported", "limited", "unsupported", "unknown":
	default:
		status = "unknown"
	}
	return diagnosticRow092{group, id, safeDiagText092(label), status, safeDiagText092(value), safeDiagText092(reason)}
}
func cleanDiagRows092(rows []diagnosticRow092) []diagnosticRow092 {
	result := make([]diagnosticRow092, 0, min(len(rows), diagMaxRows092))
	for _, r := range rows {
		if len(result) >= diagMaxRows092 {
			break
		}
		result = append(result, makeDiagRow092(r.Group, r.ID, r.Label, r.Status, r.Value, r.Reason))
	}
	return result
}
func snapshotDiagnostics092(recovery bool) diagnosticState092 {
	diagnosticUI092.Lock()
	defer diagnosticUI092.Unlock()
	s := diagnosticUI092.diagnosticState092
	s.Rows = append([]diagnosticRow092{}, s.Rows...)
	s.RecoveryActionAvailable = recovery
	return s
}
func startDiagnostics092() bool {
	diagnosticUI092.Lock()
	defer diagnosticUI092.Unlock()
	if diagnosticUI092.Status == "loading" {
		return false
	}
	diagnosticUI092.Status = "loading"
	diagnosticUI092.Report = ""
	diagnosticUI092.Error = ""
	diagnosticUI092.Saved = false
	return true
}
func completeDiagnostics092(rows []diagnosticRow092, ok bool, now time.Time) {
	diagnosticUI092.Lock()
	defer diagnosticUI092.Unlock()
	diagnosticUI092.Rows = cleanDiagRows092(rows)
	diagnosticUI092.CheckedAt = now.UTC().Format("2006-01-02 15:04 UTC")
	diagnosticUI092.Report = ""
	diagnosticUI092.Saved = false
	diagnosticUI092.Revision++
	if ok {
		diagnosticUI092.Status = "ready"
		diagnosticUI092.Error = ""
		recordDiagEvent092("diagnostics_completed", now)
	} else {
		diagnosticUI092.Status = "error"
		diagnosticUI092.Error = "检测未完成，请重试"
		recordDiagEvent092("diagnostics_failed", now)
	}
}
func generateDiagReport092(rows []diagnosticRow092, checked string, events []diagEvent092) string {
	var b strings.Builder
	b.WriteString("duolinks v0.91.6 compatibility report\nLocal read-only snapshot; no hardware writes were requested by diagnostics.\n")
	b.WriteString("Checked (UTC): " + safeDiagText092(checked) + "\n\n")
	for _, r := range cleanDiagRows092(rows) {
		fmt.Fprintf(&b, "%s / %s [%s]: %s", r.Group, r.ID, r.Status, r.Value)
		if r.Reason != "" {
			fmt.Fprintf(&b, " — %s", r.Reason)
		}
		b.WriteByte('\n')
	}
	b.WriteString("\nRecent diagnostic categories (minute UTC; no device identifiers):\n")
	if len(events) > diagMaxEvents092 {
		events = events[len(events)-diagMaxEvents092:]
	}
	for _, e := range events {
		if allowedDiagEvents092[e.Category] && !e.Minute.IsZero() {
			fmt.Fprintf(&b, "%s %s\n", e.Minute.UTC().Format("2006-01-02 15:04"), e.Category)
		}
	}
	b.WriteString("\nRead capability is not a guarantee a driver will accept a write. No serial numbers, network addresses, credentials, content, detailed usage, or sensor history are collected in this report.\n")
	r := b.String()
	if len(r) > diagMaxReport092 {
		return ""
	}
	return r
}
func safeDiagReport092(r string) bool {
	if r == "" || len(r) > diagMaxReport092 || strings.ContainsRune(r, 0) {
		return false
	}
	// Only complete, validated event lines may contain long structural
	// enumerations. Scan all dynamic text without removing substrings.
	lines := strings.Split(r, "\n")
	for i, line := range lines {
		if len(line) > 17 && line[16] == ' ' {
			if _, err := time.Parse("2006-01-02 15:04", line[:16]); err == nil && allowedDiagEvents092[line[17:]] {
				lines[i] = line[:16] + " event"
			}
		}
	}
	check := strings.Join(lines, "\n")
	return !diagPrivate092.MatchString(check) && !strings.ContainsRune(check, '\\')
}
func makeDiagnosticsReport092() {
	diagnosticEvents092.Lock()
	events := append([]diagEvent092{}, diagnosticEvents092.rows...)
	diagnosticEvents092.Unlock()
	diagnosticUI092.Lock()
	defer diagnosticUI092.Unlock()
	diagnosticUI092.Revision++
	diagnosticUI092.Saved = false
	if diagnosticUI092.Status != "ready" {
		diagnosticUI092.Error = "请先完成检测"
		return
	}
	r := generateDiagReport092(diagnosticUI092.Rows, diagnosticUI092.CheckedAt, events)
	if !safeDiagReport092(r) {
		diagnosticUI092.Report = ""
		diagnosticUI092.Error = "日志内容无法安全生成"
		return
	}
	diagnosticUI092.Report = r
	diagnosticUI092.Error = ""
}
func beginDiagnosticExport092() (string, bool) {
	diagnosticUI092.Lock()
	defer diagnosticUI092.Unlock()
	if diagnosticUI092.Status != "ready" || !safeDiagReport092(diagnosticUI092.Report) {
		diagnosticUI092.Revision++
		diagnosticUI092.Error = "请先生成诊断日志"
		return "", false
	}
	diagnosticUI092.Status = "loading"
	diagnosticUI092.Error = ""
	diagnosticUI092.Saved = false
	return diagnosticUI092.Report, true
}
func completeDiagnosticExport092(saved bool, reason string) {
	diagnosticUI092.Lock()
	defer diagnosticUI092.Unlock()
	diagnosticUI092.Status = "ready"
	diagnosticUI092.Saved = saved
	diagnosticUI092.Error = safeDiagText092(reason)
	diagnosticUI092.Revision++
}
