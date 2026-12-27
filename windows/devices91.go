package main

import (
	"bytes"
	"context"
	"crypto/rand"
	"crypto/sha256"
	"crypto/subtle"
	"crypto/tls"
	"encoding/base64"
	"encoding/json"
	"errors"
	"io"

	"net"
	"net/http"
	"strings"
	"time"
	"unicode"
)

const legacy91 = "legacy"

type Device91 struct {
	ID     string    `json:"id"`
	Name   string    `json:"name"`
	Digest string    `json:"digest"`
	Grants GrantBits `json:"grants"`
}
type Registry91 struct {
	Version    int        `json:"version"`
	Primary    string     `json:"primaryId"`
	LegacyPeer string     `json:"legacyPeer,omitempty"`
	LegacyOff  bool       `json:"legacyOff"`
	Devices    []Device91 `json:"devices"`
}
type live91 struct {
	Seen       time.Time
	rows       []Reading
	mode, room string
	estimated  map[string]bool
	lightAt    time.Time
}
type invitation91 struct {
	code, text string
	until      time.Time
	migrate    bool
}
type devices91 struct {
	sequence uint64
	inflight map[uint64]context.CancelFunc
	Registry91
	live                map[string]*live91
	invite              invitation91
	save                func(Registry91) error
	serverID, pin, host string
	port                int
	activeAddress       func() string
	discoveryReady      func() bool
	errorText           string
}

// Cancel slow, already admitted requests before waiting for an administrative write lock.
func (a *App) preempt91() {
	a.mu.Lock()
	if d := a.multi91; d != nil {
		for _, cancel := range d.inflight {
			cancel()
		}
		a.cancelVoiceTicketLocked()
	}
	a.mu.Unlock()
}

type contextKey91 struct{}
type actor91 struct {
	ID      string
	Primary bool
	Grants  GrantBits
}

func actorOf91(r *http.Request) (actor91, bool) {
	x, ok := r.Context().Value(contextKey91{}).(actor91)
	return x, ok
}
func validID91(id string) bool {
	if len(id) != 36 || id[14] != '4' || !strings.ContainsRune("89ab", rune(id[19])) {
		return false
	}
	for i, c := range id {
		if i == 8 || i == 13 || i == 18 || i == 23 {
			if c != '-' {
				return false
			}
		} else if !strings.ContainsRune("0123456789abcdef", c) {
			return false
		}
	}
	return true
}
func cleanName91(s string) string {
	s = strings.TrimSpace(s)
	if s == "" || len([]rune(s)) > 48 || strings.IndexFunc(s, func(r rune) bool { return unicode.IsControl(r) || unicode.In(r, unicode.Cf) }) >= 0 {
		return ""
	}
	return s
}
func secret91() (string, error) {
	var b [32]byte
	_, e := rand.Read(b[:])
	return base64.RawURLEncoding.EncodeToString(b[:]), e
}
func digest91(s string) string {
	x := sha256.Sum256([]byte(s))
	return base64.RawURLEncoding.EncodeToString(x[:])
}
func (d Registry91) copy91() Registry91 { d.Devices = append([]Device91(nil), d.Devices...); return d }
func (d Registry91) find91(id string) int {
	for i, v := range d.Devices {
		if v.ID == id {
			return i
		}
	}
	return -1
}
func (d Registry91) valid91() bool {
	if d.Version != 91 || len(d.Devices) > 2 || d.Primary != "" && d.find91(d.Primary) < 0 {
		return false
	}
	seen := map[string]bool{}
	for _, v := range d.Devices {
		if v.ID == legacy91 {
			if d.LegacyOff || v.Digest != "" {
				return false
			}
		} else {
			raw, e := base64.RawURLEncoding.DecodeString(v.Digest)
			if !validID91(v.ID) || e != nil || len(raw) != 32 {
				return false
			}
		}
		if seen[v.ID] || cleanName91(v.Name) == "" {
			return false
		}
		seen[v.ID] = true
	}
	return true
}
func (d *devices91) commit91(next Registry91) error {
	if !next.valid91() || d.save == nil {
		return errors.New("设备配置不可用")
	}
	if e := d.save(next); e != nil {
		return errors.New("设备配置保存失败")
	}
	d.Registry91 = next
	return nil
}
func (a *App) resetPrimary91Locked() {
	a.haveLux = false
	a.lastSeen = time.Time{}
	a.readings = nil
	a.roomID = ""
	a.selectedRoom = ""
	a.ema = 0
	a.lastLux = 0
	a.filterAt = time.Time{}
	a.fusionEvidenceAt = time.Time{}
	a.lowLight = false
	a.lowSince = time.Time{}
	a.brightSince = time.Time{}
	a.clearRampLocked()
	a.applied = -1
	a.peer.reset()
	a.presence.Candidate = false
	a.presence.Since = time.Time{}
	a.presence.Seen = time.Time{}
}
func (a *App) select91(id string) error {
	a.preempt91()
	a.gate91.Lock()
	defer a.gate91.Unlock()
	a.adjust.Lock()
	heldAdjust := true
	defer func() {
		if heldAdjust {
			a.adjust.Unlock()
		}
	}()
	a.mu.Lock()
	d := a.multi91
	if d == nil || d.find91(id) < 0 || a.cal.Active {
		a.mu.Unlock()
		return errors.New("设备不可切换")
	}
	if d.Primary == id {
		a.mu.Unlock()
		return nil
	}
	n := d.copy91()
	n.Primary = id
	e := d.commit91(n)
	if e != nil {
		a.mu.Unlock()
		return e
	}
	a.resetPrimary91Locked()
	a.refreshGrants91Locked()
	a.mu.Unlock()
	a.adjust.Unlock()
	heldAdjust = false
	a.dismissPresence(true)
	return nil
}
func (a *App) refreshGrants91Locked() {
	d := a.multi91
	if d == nil || !a.alive {
		return
	}
	var all GrantBits
	for _, v := range d.Devices {
		b := v.Grants
		if v.ID == legacy91 {
			b = a.grants
		}
		if v.ID == d.Primary {
			all.Brightness = b.Brightness
		}
		all.Stats = all.Stats || b.Stats
		all.Remote = all.Remote || b.Remote
		all.Actions = all.Actions || b.Actions
		all.Launch = all.Launch || b.Launch
		all.System = all.System || b.System
		all.Catalog = all.Catalog || b.Catalog
	}
	a.applyGrantsLocked(all)
}

// Hold the authority barrier across service shutdown, so admitted operations
// cannot execute after the next service generation starts.
func (a *App) lockStop91() {
	a.preempt91()
	a.gate91.Lock()
}

func (a *App) grant91(id string, b GrantBits) error {
	a.preempt91()
	a.gate91.Lock()
	defer a.gate91.Unlock()
	a.mu.Lock()
	defer a.mu.Unlock()
	d := a.multi91
	if d == nil || !a.alive || id == legacy91 {
		return errors.New("授权不可用")
	}
	i := d.find91(id)
	if i < 0 {
		return errors.New("设备不存在")
	}
	if normalizeGrantBits(b, a.stats.status(true).Enabled) != b {
		return errors.New("授权组合无效")
	}
	n := d.copy91()
	n.Devices[i].Grants = b
	if e := d.commit91(n); e != nil {
		return e
	}
	a.cancelVoiceTicketLocked()
	a.refreshGrants91Locked()
	return nil
}

// Patch only the requested permission against the current durable record.
func (a *App) patchGrant91(id, key string, enabled bool) error {
	a.preempt91()
	a.gate91.Lock()
	defer a.gate91.Unlock()
	a.mu.Lock()
	defer a.mu.Unlock()
	d := a.multi91
	if d == nil || !a.alive || d.find91(id) < 0 {
		return errors.New("设备不存在或未连接服务")
	}
	i := d.find91(id)
	b := d.Devices[i].Grants
	if id == legacy91 {
		if d.LegacyOff || a.grantSave == nil || a.grantAddress == "" {
			return errors.New("旧版授权不可用")
		}
		b = a.grants
	}
	switch key {
	case "brightness":
		b.Brightness = enabled
	case "stats":
		if enabled && !a.stats.status(true).Enabled {
			return errors.New("请先启用统计")
		}
		b.Stats = enabled
	case "remote":
		b.Remote = enabled
	case "actions":
		if enabled && !b.Remote {
			return errors.New("须先开启遥控")
		}
		b.Actions = enabled
	case "launch":
		b.Launch = enabled
	case "system":
		b.System = enabled
	case "catalog":
		if enabled && (!b.Launch || a.catalog.Provider == nil) {
			return errors.New("须先授权应用启动")
		}
		b.Catalog = enabled
	default:
		return errors.New("未知授权")
	}
	b = normalizeGrantBits(b, a.stats.status(true).Enabled)
	if id == legacy91 {
		if e := a.grantSave(a.token, a.grantAddress, b); e != nil {
			return errors.New("授权保存失败，未修改")
		}
		a.grants = b
	} else {
		n := d.copy91()
		n.Devices[i].Grants = b
		if e := d.commit91(n); e != nil {
			return e
		}
	}
	a.cancelVoiceTicketLocked()
	a.refreshGrants91Locked()
	return nil
}

func (a *App) forget91(id string) error {
	a.preempt91()
	a.gate91.Lock()
	defer a.gate91.Unlock()
	a.adjust.Lock()
	heldAdjust := true
	defer func() {
		if heldAdjust {
			a.adjust.Unlock()
		}
	}()
	a.mu.Lock()
	d := a.multi91
	if d == nil || d.find91(id) < 0 || a.cal.Active {
		a.mu.Unlock()
		return errors.New("设备不可移除")
	}
	n := d.copy91()
	i := n.find91(id)
	n.Devices = append(n.Devices[:i], n.Devices[i+1:]...)
	primary := n.Primary == id
	if primary {
		n.Primary = ""
	}
	if id == legacy91 {
		n.LegacyOff = true
	}
	if e := d.commit91(n); e != nil {
		a.mu.Unlock()
		return e
	}
	delete(d.live, id)
	a.stats.resetPhoneDevice(id)
	d.invite = invitation91{}
	if primary {
		a.resetPrimary91Locked()
	}
	a.cancelVoiceTicketLocked()
	a.refreshGrants91Locked()
	a.mu.Unlock()
	a.adjust.Unlock()
	heldAdjust = false
	if primary {
		a.dismissPresence(true)
	}
	return nil
}
func (a *App) beginPair91(id string) error {
	a.gate91.Lock()
	defer a.gate91.Unlock()
	a.mu.Lock()
	defer a.mu.Unlock()
	d := a.multi91
	if d != nil && d.activeAddress != nil {
		d.host = d.activeAddress()
	}
	if d == nil || !a.alive || d.pin == "" || d.host == "" {
		return errors.New("安全配对服务未就绪")
	}
	if id != "" && (id != legacy91 || d.find91(id) < 0) {
		return errors.New("无可迁移设备")
	}
	if id == "" && len(d.Devices) >= 2 {
		return errors.New("最多连接两台设备")
	}
	code, e := secret91()
	if e != nil {
		return e
	}
	b, e := json.Marshal(map[string]any{"v": 91, "host": d.host, "port": d.port, "serverId": d.serverID, "pin": d.pin, "code": code})
	if e != nil {
		return e
	}
	d.invite = invitation91{code, string(b), a.clock().Add(3 * time.Minute), id == legacy91}
	return nil
}
func (a *App) pair91(w http.ResponseWriter, r *http.Request) {
	if r.Method != "POST" || r.TLS == nil || r.URL.RawQuery != "" {
		fail(w, 403, "secure pairing required")
		return
	}
	_ = http.NewResponseController(w).SetReadDeadline(time.Now().Add(5 * time.Second))
	var p struct{ Code, ID, Name string }
	if !smallJSON(w, r, &p) {
		return
	}
	if !validID91(p.ID) || cleanName91(p.Name) == "" {
		fail(w, 400, "invalid device")
		return
	}
	a.gate91.Lock()
	defer a.gate91.Unlock()
	a.adjust.Lock()
	a.mu.Lock()
	resetPrimary := false
	defer func() {
		a.mu.Unlock()
		a.adjust.Unlock()
		if resetPrimary {
			a.dismissPresence(true)
		}
	}()
	d := a.multi91
	if d == nil || !a.alive {
		fail(w, 503, "unavailable")
		return
	}
	inv := d.invite
	if inv.code == "" || !a.clock().Before(inv.until) || subtle.ConstantTimeCompare([]byte(p.Code), []byte(inv.code)) != 1 {
		fail(w, 403, "invalid invitation")
		return
	}
	if d.find91(p.ID) >= 0 {
		fail(w, 409, "device already paired")
		return
	}
	n := d.copy91()
	token, e := secret91()
	if e != nil {
		fail(w, 503, "unavailable")
		return
	}
	rec := Device91{ID: p.ID, Name: cleanName91(p.Name), Digest: digest91(token)}
	if inv.migrate {
		idx := n.find91(legacy91)
		if idx < 0 {
			fail(w, 409, "no legacy slot")
			return
		}
		rec.Grants = a.grants
		n.Devices[idx] = rec
		n.LegacyOff = true
		if n.Primary == legacy91 {
			n.Primary = p.ID
			resetPrimary = true
		}
	} else {
		if len(n.Devices) >= 2 {
			fail(w, 409, "device limit")
			return
		}
		n.Devices = append(n.Devices, rec)
		if len(n.Devices) == 1 {
			n.Primary = p.ID
		}
	}
	if e = d.commit91(n); e != nil {
		resetPrimary = false
		fail(w, 503, e.Error())
		return
	}
	d.invite = invitation91{}
	if inv.migrate {
		delete(d.live, legacy91)
		a.stats.resetPhoneDevice(legacy91)
		if resetPrimary {
			a.resetPrimary91Locked()
		}
	}
	a.refreshGrants91Locked()
	reply(w, 200, map[string]any{"ok": true, "serverId": d.serverID, "id": p.ID, "token": token, "primary": n.Primary == p.ID})
}
func (a *App) topology91Locked() map[string]any {
	d := a.multi91
	if d == nil {
		return nil
	}
	rows := []map[string]any{}
	now := a.clock()
	for _, v := range d.Devices {
		b := v.Grants
		if v.ID == legacy91 {
			b = a.grants
		}
		var seen int64
		online := false
		if l := d.live[v.ID]; l != nil && !l.Seen.IsZero() {
			seen = l.Seen.UnixMilli()
			online = a.alive && now.Sub(l.Seen) >= 0 && now.Sub(l.Seen) < 12*time.Second
		}
		rows = append(rows, map[string]any{"id": v.ID, "name": v.Name, "online": online, "primary": v.ID == d.Primary, "lastSeenMs": seen, "grants": b})
	}
	m := map[string]any{"primaryId": d.Primary, "devices": rows}
	if d.activeAddress != nil {
		m["secureAvailable"] = d.activeAddress() != ""
	}
	if d.discoveryReady != nil {
		m["discoveryAvailable"] = d.discoveryReady()
	}

	if now.Before(d.invite.until) {
		m["pairURI"] = d.invite.text
		m["pairExpiresMs"] = d.invite.until.UnixMilli()
	}
	if d.errorText != "" {
		m["error"] = d.errorText
	}
	return m
}
func (a *App) ServeHTTP(w http.ResponseWriter, r *http.Request) {
	host, _, e := net.SplitHostPort(r.RemoteAddr)
	ip := net.ParseIP(host)
	if e != nil || (!privateIP(ip) && !ip.IsLoopback() && !(r.TLS != nil && securePrivateIP91(ip))) || r.Header.Get("Origin") != "" || r.Header.Get("Sec-Fetch-Site") != "" {
		fail(w, 403, "native LAN client required")
		return
	}
	if r.URL.Path == "/v91/pair" {
		a.pair91(w, r)
		return
	}
	a.gate91.RLock()
	held := true
	defer func() {
		if held {
			a.gate91.RUnlock()
		}
	}()
	a.mu.Lock()
	d := a.multi91
	if d == nil {
		a.mu.Unlock()
		a.serveLegacy91(w, r)
		return
	}
	id := r.Header.Get("X-Duolinks-Device")
	auth := r.Header.Get("Authorization")
	if !strings.HasPrefix(auth, "Bearer ") || len(auth) > 160 {
		a.mu.Unlock()
		fail(w, 401, "unauthorized")
		return
	}
	epoch := a.epoch
	tok := a.token
	secret := auth[7:]
	n := d.find91(id)
	if !a.alive {
		a.mu.Unlock()
		fail(w, 503, "stopped")
		return
	}
	var grants GrantBits
	if id == "" {
		if d.LegacyOff || subtle.ConstantTimeCompare([]byte(tok), []byte(secret)) != 1 {
			a.mu.Unlock()
			fail(w, 401, "unauthorized")
			return
		}
		if d.LegacyPeer != "" && d.LegacyPeer != host {
			a.mu.Unlock()
			fail(w, 403, "legacy peer changed; pair using the PC")
			return
		}
		id = legacy91
		n = d.find91(id)
		if n < 0 {
			next := d.copy91()
			if len(next.Devices) >= 2 {
				a.mu.Unlock()
				fail(w, 409, "device limit")
				return
			}
			next.LegacyPeer = host
			next.Devices = append(next.Devices, Device91{ID: id, Name: "旧版手机"})
			if len(next.Devices) == 1 {
				next.Primary = id
			}
			if d.commit91(next) != nil {
				a.mu.Unlock()
				fail(w, 503, "storage unavailable")
				return
			}
			a.refreshGrants91Locked()
		}
		if d.LegacyPeer == "" {
			n := d.copy91()
			n.LegacyPeer = host
			if d.commit91(n) != nil {
				a.mu.Unlock()
				fail(w, 503, "storage unavailable")
				return
			}
		}
		grants = a.grants
	} else {
		if r.TLS == nil || r.TLS.Version < tls.VersionTLS12 || n < 0 || id == legacy91 || subtle.ConstantTimeCompare([]byte(d.Devices[n].Digest), []byte(digest91(secret))) != 1 {
			a.mu.Unlock()
			fail(w, 401, "unauthorized")
			return
		}
		grants = d.Devices[n].Grants
	}
	actor := actor91{id, id == d.Primary, grants}
	if !authz91(actor, r.URL.Path, r.Method) {
		a.mu.Unlock()
		fail(w, 403, "device not authorized")
		return
	}
	if d.live[id] == nil {
		d.live[id] = &live91{}
	}
	d.live[id].Seen = a.clock()
	ctx, cancel := context.WithCancel(r.Context())
	d.sequence++
	serial := d.sequence
	if d.inflight == nil {
		d.inflight = map[uint64]context.CancelFunc{}
	}
	d.inflight[serial] = cancel
	controller := http.NewResponseController(w)
	completedCancel := make(chan struct{})
	stopCancel := context.AfterFunc(ctx, func() {
		defer close(completedCancel)
		_ = controller.SetReadDeadline(time.Now())
		if r.Body != nil {
			_ = r.Body.Close()
		}
	})
	a.mu.Unlock()
	defer func() {
		if !stopCancel() {
			<-completedCancel
		}
		cancel()
		a.mu.Lock()
		delete(d.inflight, serial)
		a.mu.Unlock()
	}()
	rr := r.Clone(context.WithValue(ctx, contextKey91{}, actor))
	rr.Header.Set("Authorization", "Bearer "+tok)
	// Voice uploads/ASR can take minutes. Never keep the administrative gate across them.
	// The final foreground write rechecks the original actor, grant, app generation and cancellation.
	if r.URL.Path == "/v2/voice" {
		a.gate91.RUnlock()
		held = false
	}

	if r.Method == "POST" && r.URL.Path != "/v2/voice" {
		// No slow network body is ever read under the global app mutex or authority gate.
		a.gate91.RUnlock()
		held = false
		_ = controller.SetReadDeadline(time.Now().Add(5 * time.Second))
		body, e := io.ReadAll(http.MaxBytesReader(w, r.Body, 2048))
		if e != nil {
			fail(w, 400, "invalid or incomplete body")
			return
		}
		rr.Body = io.NopCloser(bytes.NewReader(body))
		a.gate91.RLock()
		held = true
		a.mu.Lock()
		still := a.alive && a.epoch == epoch && a.multi91 == d && a.token == tok && r.Context().Err() == nil && ctx.Err() == nil
		idx := d.find91(id)
		if still && idx >= 0 {
			current := d.Devices[idx].Grants
			if id == legacy91 {
				current = a.grants
				still = !d.LegacyOff
			} else {
				still = d.Devices[idx].Digest == digest91(secret)
			}
			still = still && actor.Primary == (d.Primary == id) && actor.Grants == current && authz91(actor, r.URL.Path, r.Method)
		} else {
			still = false
		}
		a.mu.Unlock()
		if !still {
			fail(w, 403, "device authorization changed")
			return
		}
	}
	if r.URL.Path == "/v2/voice" {
		a.serveLegacy91(w, rr)
		return
	}
	// HTTP response writes can block indefinitely on a phone that has stopped
	// reading. Assemble bounded JSON while authority is held, then send it
	// after releasing the authority lock (and all handler data mutexes).
	out := &bufferedResponse91{header: make(http.Header)}
	a.serveLegacy91(out, rr)
	if held {
		a.gate91.RUnlock()
		held = false
	}
	if ctx.Err() != nil {
		fail(w, 403, "device authorization changed")
		return
	}
	_ = controller.SetWriteDeadline(time.Now().Add(5 * time.Second))
	out.send91(w)
}

// Current routes return JSON only. The 1 MiB bound comfortably exceeds the
// maximum catalog page (60 × 3000 byte icon), workbench and statistics.
type bufferedResponse91 struct {
	header   http.Header
	body     bytes.Buffer
	status   int
	overflow bool
}

func (b *bufferedResponse91) Header() http.Header { return b.header }
func (b *bufferedResponse91) WriteHeader(n int) {
	if b.status == 0 {
		b.status = n
	}
}
func (b *bufferedResponse91) Write(p []byte) (int, error) {
	if b.status == 0 {
		b.status = http.StatusOK
	}
	if b.overflow || len(p) > 1<<20-b.body.Len() {
		b.overflow = true
		return 0, errors.New("response too large")
	}
	return b.body.Write(p)
}
func (b *bufferedResponse91) send91(w http.ResponseWriter) {
	if b.overflow {
		fail(w, 500, "response too large")
		return
	}
	for k, v := range b.header {
		w.Header()[k] = v
	}
	if b.status == 0 {
		b.status = http.StatusOK
	}
	w.WriteHeader(b.status)
	_, _ = w.Write(b.body.Bytes())
}
func authz91(v actor91, path, method string) bool {
	b := v.Grants
	switch path {
	case "/v1/status", "/v3/light", "/v1/lux", "/v6/presence", "/v11/stats/presence", "/v5/workbench":
		return true
	case "/v11/stats":
		return b.Stats
	case "/v5/workbench/run":
		return b.Remote || b.Launch || b.System
	case "/v2/action", "/v2/actions":
		return b.Remote && b.Actions
	case "/v1/key", "/v2/voice", "/v5/voice-target":
		return b.Remote
	case "/v10/apps/catalog", "/v10/apps/add":
		return b.Launch && b.Catalog
	case "/v9/brightness/hold", "/v8/solar", "/v8/solar/refresh", "/v8/warmth-enhanced", "/v7/warmth", "/v4/brightness", "/v4/brightness/resume", "/v4/brightness/profile":
		return v.Primary && (method == "GET" || b.Brightness)
	default:
		return false
	}
}
func allowsAction91(b GrantBits, v Action) bool {
	switch v.Kind {
	case "launch":
		return b.Launch
	case "system":
		return b.System
	case "key", "mouse":
		return b.Remote && b.Actions
	}
	return false
}
func (a *App) sampleActor91Locked(r *http.Request, rows []Reading, room, mode string, estimated map[string]bool) {
	if x, ok := actorOf91(r); ok {
		l := a.multi91.live[x.ID]
		l.rows = append([]Reading{}, rows...)
		l.room = room
		l.mode = mode
		l.estimated = estimated
		l.lightAt = a.clock()
		if !x.Primary {
			return
		}
	}
	a.sampleLightLocked(rows, room, mode, estimated)
	a.peer.mark(a.clock())
}
func actorID91(r *http.Request) string { v, _ := actorOf91(r); return v.ID }

func (a *App) selectedGrants91Locked() GrantBits {
	if d := a.multi91; d != nil {
		if i := d.find91(d.Primary); i >= 0 {
			if d.Primary == legacy91 && !d.LegacyOff {
				return a.grants
			}
			if d.Primary != legacy91 {
				return d.Devices[i].Grants
			}
		}
		return GrantBits{}
	}
	return a.grants
}

func (a *App) voiceActorOK91Locked(r *http.Request) bool {
	if r.Context().Err() != nil {
		return false
	}
	actor, ok := actorOf91(r)
	if !ok {
		return true
	}
	d := a.multi91
	if d == nil || !a.alive {
		return false
	}
	i := d.find91(actor.ID)
	if i < 0 {
		return false
	}
	if actor.ID == legacy91 {
		return !d.LegacyOff && a.grants.Remote
	}
	return d.Devices[i].Grants.Remote
}
