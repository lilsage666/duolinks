package main

import (
	"bytes"
	"encoding/base64"
	"encoding/json"
	"image"
	"image/png"
	"os"
	"path/filepath"
	"strings"
	"testing"
)

func TestV38ServiceIntentRestart(t *testing.T) {
	p, e := serviceIntent(true, "10.77.0.9")
	if e != nil {
		t.Fatal(e)
	}
	file := filepath.Join(t.TempDir(), "service.json")
	b, _ := json.Marshal(p)
	if e = os.WriteFile(file, b, 0600); e != nil {
		t.Fatal(e)
	}
	var q ServiceIntent
	b, _ = os.ReadFile(file)
	if e = json.Unmarshal(b, &q); e != nil {
		t.Fatal(e)
	}
	if a, ok := serviceRestoreAddress(q, true, false, false, ServiceIntent{}); !ok || a != p.Address {
		t.Fatal("ordinary reopen")
	}
	if _, ok := serviceRestoreAddress(q, true, true, false, ServiceIntent{}); ok {
		t.Fatal("unauthorized Windows login")
	}
	q, _ = serviceIntent(false, "")
	b, _ = json.Marshal(q)
	_ = os.WriteFile(file, b, 0600)
	b, _ = os.ReadFile(file)
	_ = json.Unmarshal(b, &q)
	if _, ok := serviceRestoreAddress(q, true, false, false, p); ok {
		t.Fatal("explicit stop")
	}
	if _, ok := serviceRestoreAddress(q, true, true, true, p); ok {
		t.Fatal("stop overrides login")
	}
	if _, ok := serviceRestoreAddress(ServiceIntent{}, false, false, false, p); ok {
		t.Fatal("old preference not inferred")
	}
	if _, ok := serviceRestoreAddress(ServiceIntent{}, false, true, true, p); !ok {
		t.Fatal("old explicit login grant not preserved")
	}
	for _, bad := range []string{"0.0.0.0", "8.8.8.8", "127.0.0.1", "::1", "bogus"} {
		if _, e := serviceIntent(true, bad); e == nil {
			t.Fatal("unsafe address", bad)
		}
	}
}
func TestV38RegisteredLaunchMetadata(t *testing.T) {
	var raw bytes.Buffer
	_ = png.Encode(&raw, image.NewNRGBA(image.Rect(0, 0, 32, 32)))
	ico := base64.StdEncoding.EncodeToString(raw.Bytes())
	if !validLaunchIcon(ico) || validLaunchIcon("https://bad") || validLaunchIcon(strings.Repeat("A", 3001)) {
		t.Fatal("icon validator")
	}
	a := Action{ID: "reg-approved", Label: "打开 示例", Kind: "launch", Value: "D:/private/path.exe", DisplayName: "示例", Icon: ico}
	b, _ := json.Marshal(a)
	s := string(b)
	if strings.Contains(s, "private") || !strings.Contains(s, `"displayName":"示例"`) || !strings.Contains(s, `"icon":"`) {
		t.Fatal("public metadata")
	}
	a = Action{ID: "sys.win", Label: "Win", Kind: "system", Value: "win"}
	b, _ = json.Marshal(a)
	if strings.Contains(string(b), "icon") || strings.Contains(string(b), "displayName") {
		t.Fatal("old action compatibility")
	}
	if plainLaunchName("Example.exe") != "Example" {
		t.Fatal("manual fallback")
	}
}
