package main

import (
	"context"
	"encoding/json"
	"errors"
	"net/http"
	"net/url"
	"sort"
	"strconv"
	"strings"
	"time"
	"unicode"
)

const catalogMaxRows = 1000
const catalogMaxIcon = 3000
const catalogTTL = 10 * time.Minute
const catalogRefreshMin = 30 * time.Second
const catalogMaxLaunch = 32

// Only provider-owned local paths are kept in private memory. The wire/public
// view has no paths, link IDs, arguments, uninstall commands, or process data.
type installedApp struct{ Label, Path, Icon string }
type catalogEntry struct {
	installedApp
	ID string
}
type CatalogItem struct {
	ID        string `json:"id"`
	Label     string `json:"label"`
	Available bool   `json:"available"`
	Added     bool   `json:"added"`
	ActionID  string `json:"actionId,omitempty"`
	Icon      string `json:"icon,omitempty"`
}
type CatalogQuery struct {
	Query   string `json:"q"`
	Offset  int    `json:"offset"`
	Limit   int    `json:"limit"`
	Refresh bool   `json:"refresh"`
}
type CatalogPage struct {
	OK         bool          `json:"ok"`
	Enabled    bool          `json:"enabled"`
	Items      []CatalogItem `json:"items"`
	NextOffset *int          `json:"nextOffset"`
	Total      int           `json:"total"`
	Revision   string        `json:"revision"`
	Loading    bool          `json:"loading"`
	Message    string        `json:"message,omitempty"`
}
type catalogState struct {
	Enabled           bool
	Provider          func(context.Context) ([]installedApp, error)
	Validate          func(string) (string, error)
	Save              func([]Action) error
	RefreshIcon       func(string, string)
	Entries           []catalogEntry
	Revision          string
	Loaded, Attempted time.Time
	Loading           bool
	Error             string
	Generation        uint64
	Cancel            context.CancelFunc
}

func cleanCatalogName(s string) string {
	s = strings.TrimSpace(strings.Map(func(r rune) rune {
		if unicode.IsControl(r) || r == '\u202e' || r == '\u202d' || r == '\u2066' || r == '\u2067' || r == '\u2068' || r == '\u2069' {
			return -1
		}
		return r
	}, s))
	if len([]rune(s)) > 100 || strings.Contains(s, "\\") || strings.Contains(s, "://") || strings.HasPrefix(s, "/") {
		return ""
	}
	return s
}
func normalizedCatalog(rows []installedApp) []catalogEntry {
	// Prefer a verified path over matching unavailable name. A single path
	// gets one opaque per-revision candidate; sort names for stable pagination.
	seenPath := map[string]bool{}
	seenName := map[string]bool{}
	out := []catalogEntry{}
	for _, wantPath := range []bool{true, false} {
		for _, r := range rows {
			if len(out) >= catalogMaxRows {
				break
			}
			r.Label = cleanCatalogName(r.Label)
			if r.Label == "" || (r.Path != "") != wantPath {
				continue
			}
			name := strings.ToLower(r.Label)
			path := strings.ToLower(r.Path)
			if wantPath {
				if seenPath[path] {
					continue
				}
				seenPath[path] = true
			} else if seenName[name] {
				continue
			}
			seenName[name] = true
			if len(r.Icon) > catalogMaxIcon {
				r.Icon = ""
			}
			id, e := newToken()
			if e != nil {
				continue
			}
			out = append(out, catalogEntry{r, id})
		}
	}
	sort.SliceStable(out, func(i, j int) bool {
		a, b := strings.ToLower(out[i].Label), strings.ToLower(out[j].Label)
		if a == b {
			return out[i].Path < out[j].Path
		}
		return a < b
	})
	return out
}
func (a *App) catalogAllowedLocked(token string, local bool) bool {
	if a.catalog.Provider == nil {
		return false
	}
	if local {
		return !a.cal.Active && !a.recovery
	}
	return a.alive && a.token == token && a.launchEnabled && a.catalog.Enabled && !a.cal.Active && !a.recovery && (a.sessionFn == nil || a.sessionFn())
}
func (a *App) resetCatalogLocked() {
	c := &a.catalog
	c.Enabled = false
	c.Generation++
	if c.Cancel != nil {
		c.Cancel()
		c.Cancel = nil
	}
	c.Entries = nil
	c.Revision = ""
	c.Loaded = time.Time{}
	c.Attempted = time.Time{}
	c.Loading = false
	c.Error = ""
}
func (a *App) toggleCatalogLocked() bool {
	if a.catalog.Enabled {
		a.resetCatalogLocked()
		return true
	}
	if !a.alive || !a.launchEnabled || a.catalog.Provider == nil {
		return false
	}
	// Fresh authorization invalidates all previous candidate identifiers.
	a.resetCatalogLocked()
	a.catalog.Enabled = true
	return true
}
func (a *App) startCatalogLocked(now time.Time, force bool) {
	c := &a.catalog
	if c.Loading || c.Provider == nil {
		return
	}
	if !c.Attempted.IsZero() && now.Sub(c.Attempted) >= 0 && now.Sub(c.Attempted) < catalogRefreshMin {
		return
	}
	if !force && !c.Loaded.IsZero() && now.Sub(c.Loaded) >= 0 && now.Sub(c.Loaded) < catalogTTL {
		return
	}
	c.Generation++
	gen := c.Generation
	c.Loading = true
	c.Attempted = now
	c.Error = ""
	// Invalidate old IDs immediately during refresh.
	c.Revision = ""
	c.Entries = nil
	c.Loaded = time.Time{}
	ctx, cancel := context.WithTimeout(context.Background(), 35*time.Second)
	c.Cancel = cancel
	provider := c.Provider
	go func() {
		defer cancel()
		rows, e := provider(ctx)
		list := normalizedCatalog(rows)
		revision, revErr := newToken()
		a.mu.Lock()
		defer a.mu.Unlock()
		if a.catalog.Generation != gen {
			return
		}
		a.catalog.Loading = false
		a.catalog.Cancel = nil
		if e != nil || revErr != nil {
			a.catalog.Error = "已安装应用目录暂不可用；可手动选择应用位置"
			return
		}
		a.catalog.Revision = revision
		a.catalog.Entries = list
		a.catalog.Loaded = a.clock()
	}()
}
func validCatalogQuery(q CatalogQuery) bool {
	if len([]rune(q.Query)) > 80 || q.Offset < 0 || q.Offset > catalogMaxRows || q.Limit < 1 || q.Limit > 60 {
		return false
	}
	for _, r := range q.Query {
		if unicode.IsControl(r) {
			return false
		}
	}
	return true
}
func parseCatalogQuery(raw string) (CatalogQuery, error) {
	q := CatalogQuery{Limit: 30}
	v, e := url.ParseQuery(raw)
	if e != nil {
		return q, e
	}
	for k, vs := range v {
		if len(vs) != 1 {
			return q, errors.New("duplicate query")
		}
		x := vs[0]
		switch k {
		case "q":
			q.Query = x
		case "offset":
			q.Offset, e = strconv.Atoi(x)
		case "limit":
			q.Limit, e = strconv.Atoi(x)
		case "refresh":
			if x != "1" {
				return q, errors.New("invalid refresh")
			}
			q.Refresh = true
		default:
			return q, errors.New("invalid query")
		}
		if e != nil {
			return q, e
		}
	}
	if !validCatalogQuery(q) {
		return q, errors.New("invalid query")
	}
	return q, nil
}
func (a *App) catalogPage(token string, local bool, q CatalogQuery) (CatalogPage, int) {
	empty := CatalogPage{Items: []CatalogItem{}}
	a.mu.Lock()
	defer a.mu.Unlock()
	if !a.catalogAllowedLocked(token, local) {
		return empty, 403
	}
	if !validCatalogQuery(q) {
		return empty, 400
	}
	now := a.clock()
	a.startCatalogLocked(now, q.Refresh)
	c := &a.catalog
	p := CatalogPage{OK: true, Enabled: true, Items: []CatalogItem{}, Revision: c.Revision, Loading: c.Loading, Message: c.Error}
	name := strings.ToLower(strings.TrimSpace(q.Query))
	if c.Loading {
		return p, 200
	}
	registered := map[string]Action{}
	for _, act := range a.actions {
		if act.Kind == "launch" {
			registered[strings.ToLower(act.Value)] = act
		}
	}
	for _, r := range c.Entries {
		if name != "" && !strings.Contains(strings.ToLower(r.Label), name) {
			continue
		}
		i := p.Total
		p.Total++
		if i < q.Offset || i >= q.Offset+q.Limit {
			continue
		}
		row := CatalogItem{ID: r.ID, Label: r.Label, Available: r.Path != "", Icon: r.Icon}
		if act, ok := registered[strings.ToLower(r.Path)]; ok && r.Path != "" {
			row.Added = true
			row.ActionID = act.ID
		}
		p.Items = append(p.Items, row)
	}
	if q.Offset+len(p.Items) < p.Total {
		n := q.Offset + len(p.Items)
		p.NextOffset = &n
	}
	return p, 200
}

// Must be called with a.mu. Validation comes from the native provider only, not
// a network/JS target path. Persist first, then atomically replace the whitelist.
func (a *App) registerLaunchLocked(path, label string, metadata ...string) (Action, int, error) {
	var out Action
	if a.catalog.Validate == nil || a.catalog.Save == nil {
		return out, 409, errors.New("应用登记不可用")
	}
	p, e := a.catalog.Validate(path)
	if e != nil || p == "" {
		return out, 409, errors.New("启动入口不可用；请选择本机应用位置")
	}
	n := 0
	for _, act := range a.actions {
		if act.Kind != "launch" {
			continue
		}
		n++
		if strings.EqualFold(act.Value, p) {
			return act, 200, nil
		}
	}
	if n >= catalogMaxLaunch {
		return out, 409, errors.New("工作台最多登记32个应用")
	}
	id, e := newToken()
	if e != nil {
		return out, 503, errors.New("无法创建应用ID")
	}
	label = cleanCatalogName(label)
	if label == "" {
		return out, 400, errors.New("应用名称无效")
	}
	if r := []rune(label); len(r) > 37 {
		label = string(r[:36]) + "…"
	}
	icon := ""
	if len(metadata) > 0 && validLaunchIcon(metadata[0]) {
		icon = metadata[0]
	}
	out = Action{ID: id, Label: "打开 " + label, Kind: "launch", Value: p, DisplayName: label, Icon: icon}
	list := append(append([]Action{}, a.actions...), out)
	if e = a.catalog.Save(list); e != nil {
		return Action{}, 409, errors.New("无法保存工作台")
	}
	a.actions = list
	if out.Icon == "" && a.catalog.RefreshIcon != nil {
		go a.catalog.RefreshIcon(out.ID, out.Value)
	}
	return out, 200, nil
}
func (a *App) catalogAdd(token string, local bool, id, revision string) (Action, int, error) {
	a.mu.Lock()
	defer a.mu.Unlock()
	if !a.catalogAllowedLocked(token, local) {
		return Action{}, 403, errors.New("应用目录权限未授予")
	}
	c := &a.catalog
	if !bounded(id, 80) || !bounded(revision, 80) || len(id) < 16 || len(revision) < 16 {
		return Action{}, 400, errors.New("应用选择无效")
	}
	now := a.clock()
	if c.Loading || c.Revision != revision || c.Loaded.IsZero() || now.Sub(c.Loaded) < 0 || now.Sub(c.Loaded) >= catalogTTL {
		return Action{}, 409, errors.New("应用目录已更新；请刷新")
	}
	for _, v := range c.Entries {
		if v.ID == id {
			if v.Path == "" {
				return Action{}, 409, errors.New("无可验证启动入口；请选择应用位置")
			}
			return a.registerLaunchLocked(v.Path, v.Label, v.Icon)
		}
	}
	return Action{}, 404, errors.New("未找到应用")
}
func (a *App) catalogHTTP(w http.ResponseWriter, r *http.Request, tok string) {
	if r.URL.Path == "/v10/apps/catalog" && r.Method == "GET" {
		// Gate before parsing or scheduling enumeration and recheck while serving.
		a.mu.Lock()
		allowed := a.catalogAllowedLocked(tok, false)
		a.mu.Unlock()
		if !allowed {
			fail(w, 403, "app catalogue disabled")
			return
		}
		q, e := parseCatalogQuery(r.URL.RawQuery)
		if e != nil {
			fail(w, 400, "invalid catalog query")
			return
		}
		p, code := a.catalogPage(tok, false, q)
		if code != 200 {
			fail(w, code, "app catalogue disabled")
			return
		}
		w.Header().Set("Content-Type", "application/json; charset=utf-8")
		w.Header().Set("Cache-Control", "no-store")
		w.Header().Set("X-Content-Type-Options", "nosniff")
		w.WriteHeader(200)
		// Page bounded to sixty labels and 3000-byte icons. No private paths.
		_ = json.NewEncoder(w).Encode(p)
		return
	}
	if r.URL.Path == "/v10/apps/add" && r.Method == "POST" {
		a.mu.Lock()
		allowed := a.catalogAllowedLocked(tok, false)
		a.mu.Unlock()
		if !allowed {
			fail(w, 403, "app catalogue disabled")
			return
		}
		var p struct {
			ID       string `json:"id"`
			Revision string `json:"revision"`
		}
		if !smallJSON(w, r, &p) {
			return
		}
		action, code, e := a.catalogAdd(tok, false, p.ID, p.Revision)
		if e != nil {
			fail(w, code, e.Error())
			return
		}
		reply(w, 200, map[string]any{"ok": true, "action": action})
		return
	}
	fail(w, 405, "method not allowed")
}
