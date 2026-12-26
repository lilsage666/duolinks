package main

import (
	"context"
	"encoding/json"
	"errors"
	"net/http/httptest"
	"strings"
	"sync/atomic"
	"testing"
	"time"
	"unicode/utf16"
)

func waitCatalog(t *testing.T, a *App, s *httptest.Server, q string) map[string]any {
	t.Helper()
	stop := time.Now().Add(2 * time.Second)
	for time.Now().Before(stop) {
		c, m := req(t, s, a.token, "GET", "/v10/apps/catalog"+q, "", nil)
		if c != 200 {
			t.Fatal(c, m)
		}
		if m["loading"] == false {
			return m
		}
		time.Sleep(5 * time.Millisecond)
	}
	t.Fatal("catalog loading timeout")
	return nil
}
func catalogueTestBackend(a *App, calls, saves *atomic.Int32) {
	a.catalog.Provider = func(ctx context.Context) ([]installedApp, error) {
		calls.Add(1)
		return []installedApp{{Label: "Beta", Path: `C:\Apps\Beta.exe`}, {Label: "Alpha", Path: `C:\Apps\Alpha.exe`, Icon: "iVBORw0KGgoSynthetic"}, {Label: "alpha duplicate", Path: `c:\apps\ALPHA.exe`}, {Label: "Beta"}, {Label: "Store App"}, {Label: `C:\private\bad`}}, nil
	}
	a.catalog.Validate = func(p string) (string, error) {
		if p == `C:\Apps\Alpha.exe` || p == `C:\Apps\Beta.exe` {
			return p, nil
		}
		return "", errors.New("unverified")
	}
	a.catalog.Save = func(rows []Action) error { saves.Add(1); return nil }
}
func TestV37CatalogWireAuthorizationPaginationAndAdd(t *testing.T) {
	a, s := fixture(t)
	var calls, saves atomic.Int32
	catalogueTestBackend(a, &calls, &saves)
	path := "/v10/apps/catalog"
	if c, _ := req(t, s, "bad", "GET", path, "", nil); c != 401 {
		t.Fatal(c)
	}
	if c, _ := req(t, s, a.token, "GET", path, "", nil); c != 403 || calls.Load() != 0 {
		t.Fatal(c, calls.Load())
	}
	a.mu.Lock()
	if a.toggleCatalogLocked() {
		t.Fatal("enabled without launch")
	}
	a.launchEnabled = true
	if !a.toggleCatalogLocked() {
		t.Fatal("enable")
	}
	a.mu.Unlock()
	if c, _ := req(t, s, a.token, "GET", path+"?q=x&q=y", "", nil); c != 400 {
		t.Fatal(c)
	}
	if c, _ := req(t, s, a.token, "GET", path+"?limit=61", "", nil); c != 400 {
		t.Fatal(c)
	}
	if c, _ := req(t, s, a.token, "GET", path+"?arbitrary=1", "", nil); c != 400 {
		t.Fatal(c)
	}
	if c, _ := req(t, s, a.token, "GET", "/v1/status?q=x", "", nil); c != 400 {
		t.Fatal("legacy query loosened", c)
	}
	page := waitCatalog(t, a, s, "?limit=1")
	if page["total"] != float64(3) || page["nextOffset"] != float64(1) {
		t.Fatal(page)
	}
	item := page["items"].([]any)[0].(map[string]any)
	rev := page["revision"].(string)
	id := item["id"].(string)
	if item["label"] != "Alpha" || item["available"] != true || item["added"] != false || len(id) < 16 || len(rev) < 16 {
		t.Fatal(item)
	}
	wire, _ := json.Marshal(page)
	if strings.Contains(string(wire), "C:\\") || strings.Contains(string(wire), "private") || strings.Contains(string(wire), `"path"`) {
		t.Fatal("private catalogue path leaked", string(wire))
	}
	page2 := waitCatalog(t, a, s, "?offset=1&limit=1")
	if page2["items"].([]any)[0].(map[string]any)["label"] != "Beta" {
		t.Fatal(page2)
	}
	store := waitCatalog(t, a, s, "?q=store")["items"].([]any)[0].(map[string]any)
	if store["available"] != false {
		t.Fatal(store)
	}
	requestAdd := func(i, r string) (int, map[string]any) {
		b, _ := json.Marshal(map[string]string{"id": i, "revision": r})
		return req(t, s, a.token, "POST", "/v10/apps/add", "application/json", b)
	}
	if c, _ := requestAdd("AAAAAAAAAAAAAAAAAAAA", rev); c != 404 {
		t.Fatal(c)
	}
	if c, _ := requestAdd(id, "BBBBBBBBBBBBBBBBBBBB"); c != 409 {
		t.Fatal(c)
	}
	if c, _ := requestAdd(store["id"].(string), rev); c != 409 {
		t.Fatal(c)
	}
	bad, _ := json.Marshal(map[string]string{"id": id, "revision": rev, "path": `\\server\share\bad.exe`})
	if c, _ := req(t, s, a.token, "POST", "/v10/apps/add", "application/json", bad); c != 400 {
		t.Fatal(c)
	}
	c, m := requestAdd(id, rev)
	if c != 200 || m["action"].(map[string]any)["kind"] != "launch" {
		t.Fatal(c, m)
	}
	actionID := m["action"].(map[string]any)["id"]
	if c, m := requestAdd(id, rev); c != 200 || m["action"].(map[string]any)["id"] != actionID || saves.Load() != 1 {
		t.Fatal(c, m, saves.Load())
	}
	row := waitCatalog(t, a, s, "?q=alpha")["items"].([]any)[0].(map[string]any)
	if row["added"] != true || row["actionId"] != actionID {
		t.Fatal(row)
	}
	c, m = req(t, s, a.token, "GET", "/v5/workbench", "", nil)
	if c != 200 {
		t.Fatal(c, m)
	}
	found := false
	for _, v := range m["actions"].([]any) {
		if v.(map[string]any)["id"] == actionID {
			found = true
		}
	}
	if !found {
		t.Fatal("old workbench did not receive action")
	}
	a.mu.Lock()
	a.resetCatalogLocked()
	a.mu.Unlock()
	if c, _ := requestAdd(id, rev); c != 403 {
		t.Fatal(c)
	}
	if c, _ := req(t, s, a.token, "GET", path, "", nil); c != 403 {
		t.Fatal(c)
	}
	if calls.Load() != 1 {
		t.Fatal("unexpected discovery", calls.Load())
	}
	a.mu.Lock()
	a.toggleCatalogLocked()
	a.mu.Unlock()
	newer := waitCatalog(t, a, s, "")
	if newer["revision"] == rev {
		t.Fatal("old revision reused")
	}
	if c, _ := requestAdd(id, rev); c != 409 {
		t.Fatal(c)
	}
}
func TestV37CatalogLocalOfflineRevalidateAndSaveFailure(t *testing.T) {
	a, _ := fixture(t)
	var calls, saves atomic.Int32
	catalogueTestBackend(a, &calls, &saves)
	a.alive = false
	q := CatalogQuery{Limit: 30}
	p, c := a.catalogPage("", true, q)
	if c != 200 || !p.Loading {
		t.Fatal(p, c)
	}
	for i := 0; i < 100 && p.Loading; i++ {
		time.Sleep(5 * time.Millisecond)
		p, c = a.catalogPage("", true, q)
	}
	if len(p.Items) != 3 || c != 200 {
		t.Fatal(p, c)
	}
	a.mu.Lock()
	a.catalog.Validate = func(string) (string, error) { return "", errors.New("gone") }
	a.mu.Unlock()
	if _, c, e := a.catalogAdd("", true, p.Items[0].ID, p.Revision); c != 409 || e == nil || saves.Load() != 0 {
		t.Fatal(c, e)
	}
	a.mu.Lock()
	a.catalog.Validate = func(p string) (string, error) { return p, nil }
	a.catalog.Save = func([]Action) error { return errors.New("disk") }
	a.mu.Unlock()
	if _, c, e := a.catalogAdd("", true, p.Items[0].ID, p.Revision); c != 409 || e == nil || len(a.actions) != 0 {
		t.Fatal(c, e)
	}
	a.mu.Lock()
	a.catalog.Save = func([]Action) error { return nil }
	a.mu.Unlock()
	if v, c, e := a.catalogAdd("", true, p.Items[0].ID, p.Revision); c != 200 || e != nil || v.Value == "" {
		t.Fatal(v, c, e)
	}
	a.mu.Lock()
	a.catalog.Loaded = a.clock().Add(-11 * time.Minute)
	a.mu.Unlock()
	if _, c, e := a.catalogAdd("", true, p.Items[0].ID, p.Revision); c != 409 || e == nil {
		t.Fatal(c, e)
	}
	a.mu.Lock()
	v, c, e := a.registerLaunchLocked(`C:\Apps\Long.exe`, strings.Repeat("😀", 90))
	a.mu.Unlock()
	if c != 200 || e != nil || len(utf16.Encode([]rune(v.Label))) > 80 {
		t.Fatal(c, e, v.Label)
	}
}
func TestV37CatalogueRevocationCancelsInFlight(t *testing.T) {
	a, s := fixture(t)
	start := make(chan struct{})
	cancelled := make(chan struct{})
	a.catalog.Provider = func(ctx context.Context) ([]installedApp, error) {
		close(start)
		<-ctx.Done()
		close(cancelled)
		return nil, ctx.Err()
	}
	a.mu.Lock()
	a.launchEnabled = true
	a.toggleCatalogLocked()
	a.mu.Unlock()
	if c, m := req(t, s, a.token, "GET", "/v10/apps/catalog", "", nil); c != 200 || m["loading"] != true {
		t.Fatal(c, m)
	}
	select {
	case <-start:
	case <-time.After(time.Second):
		t.Fatal("not started")
	}
	a.mu.Lock()
	a.resetCatalogLocked()
	a.mu.Unlock()
	select {
	case <-cancelled:
	case <-time.After(time.Second):
		t.Fatal("not canceled")
	}
	if c, _ := req(t, s, a.token, "GET", "/v10/apps/catalog", "", nil); c != 403 {
		t.Fatal(c)
	}
}
