package main

import (
	"crypto/sha256"
	"crypto/tls"
	"encoding/base64"
	"encoding/json"
	"errors"
	"fmt"
	"io"
	"net"
	"net/http"
	"os"
	"path/filepath"
	"strings"
	"testing"
	"time"
)

func testCodec91(b []byte, enc bool) ([]byte, error) {
	if enc {
		return append([]byte("fixture:"), b...), nil
	}
	if !strings.HasPrefix(string(b), "fixture:") {
		return nil, errors.New("fixture invalid")
	}
	return append([]byte(nil), b[8:]...), nil
}
func pinnedClient91(pin string) *http.Client {
	return &http.Client{Timeout: 2 * time.Second, Transport: &http.Transport{TLSClientConfig: &tls.Config{MinVersion: tls.VersionTLS12, InsecureSkipVerify: true, VerifyConnection: func(c tls.ConnectionState) error {
		if len(c.PeerCertificates) != 1 {
			return errors.New("certificate missing")
		}
		h := sha256.Sum256(c.PeerCertificates[0].RawSubjectPublicKeyInfo)
		if pin != "sha256/"+base64.StdEncoding.EncodeToString(h[:]) {
			return errors.New("wrong pin")
		}
		return nil
	}}}}
}
func TestSecureTransport91(t *testing.T) {
	d := t.TempDir()
	a, e := loadSecureTransport(d, 8765, testCodec91)
	if e != nil {
		t.Fatal(e)
	}
	b, e := loadSecureTransport(d, 8765, testCodec91)
	if e != nil || a.ServerID != b.ServerID || a.Pin != b.Pin {
		t.Fatal("identity changed", e)
	}
	if string(a.certificate.Certificate[0]) == string(b.certificate.Certificate[0]) {
		t.Fatal("certificate issuance unexpectedly identical")
	}
	h := http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		if r.TLS == nil {
			t.Error("plaintext handler")
		}
		if r.Header.Get("Authorization") != "Bearer synthetic-token" {
			http.Error(w, "unauthorized", 401)
			return
		}
		io.WriteString(w, "connected")
	})
	a.Port = 0
	if e = a.listenAt(h, "127.0.0.1", 0); e != nil {
		t.Fatal(e)
	}
	defer a.Close()
	dial := func(c *http.Client, target *secureTransport) error {
		req, _ := http.NewRequest("GET", "https://127.0.0.1:"+strconv91(target.Port)+"/", nil)
		req.Header.Set("Authorization", "Bearer synthetic-token")
		r, e := c.Do(req)
		if e != nil {
			return e
		}
		defer r.Body.Close()
		if r.StatusCode != 200 {
			return errors.New("http failure")
		}
		return nil
	}
	c := pinnedClient91(a.Pin)
	if e = dial(c, a); e != nil {
		t.Fatal(e)
	}
	if e = dial(pinnedClient91("sha256/test-wrong-pin"), a); e == nil {
		t.Fatal("wrong pin accepted")
	}
	udp, e := net.DialUDP("udp4", nil, a.discovery.LocalAddr().(*net.UDPAddr))
	if e != nil {
		t.Fatal(e)
	}
	defer udp.Close()
	udp.SetDeadline(time.Now().Add(time.Second))
	udp.Write([]byte(secureDiscoveryQuery))
	buf := make([]byte, 512)
	n, e := udp.Read(buf)
	if e != nil {
		t.Fatal(e)
	}
	var obj map[string]interface{}
	if e = json.Unmarshal(buf[:n], &obj); e != nil || len(obj) != 3 || obj["serverId"] != a.ServerID || obj["port"] != float64(a.Port) || obj["v"] != float64(91) {
		t.Fatal("bad discovery", obj, e)
	}
	if e = a.Close(); e != nil {
		t.Fatal(e)
	}
	// Different listening address/port, renewed self-signed cert, same identity.
	b.Port = 0
	if e = b.listenAt(h, "127.0.0.1", 0); e != nil {
		t.Fatal(e)
	}
	defer b.Close()
	if e = dial(c, b); e != nil {
		t.Fatal("reconnect with new certificate", e)
	}
	// Current identity record corruption must fail closed, not silently rotate.
	if e = os.WriteFile(filepath.Join(d, "secure-identity-v91.dpapi"), []byte("broken"), 0600); e != nil {
		t.Fatal(e)
	}
	if _, e = loadSecureTransport(d, 8765, testCodec91); e == nil {
		t.Fatal("corrupt identity accepted")
	}
}
func strconv91(n int) string { return fmt.Sprint(n) }

func TestSecureSelectedRoute91(t *testing.T) {
	ipnet := func(s string) net.Addr { ip, n, _ := net.ParseCIDR(s); n.IP = ip; return n }
	if v := chooseSecureAddress91([]net.Addr{ipnet("192.168.1.42/24"), ipnet("100.64.0.1/24")}, "192.168.1.42"); v != "192.168.1.42" {
		t.Fatal(v)
	}
	if v := chooseSecureAddress91([]net.Addr{ipnet("192.168.1.43/24")}, "192.168.1.42"); v != "192.168.1.43" {
		t.Fatal(v)
	}
	if v := chooseSecureAddress91([]net.Addr{ipnet("192.168.1.43/24"), ipnet("192.168.1.44/24")}, "192.168.1.42"); v != "" {
		t.Fatal("ambiguous route", v)
	}
	if v := chooseSecureAddress91([]net.Addr{ipnet("8.8.8.8/24")}, "192.168.1.42"); v != "" {
		t.Fatal("public route", v)
	}
}

func TestAudit91DiscoveryConflictKeepsPinnedTLS(t *testing.T) {
	blocker, e := net.ListenUDP("udp4", &net.UDPAddr{IP: net.ParseIP("127.0.0.1"), Port: 0})
	if e != nil {
		t.Fatal(e)
	}
	defer blocker.Close()
	port := blocker.LocalAddr().(*net.UDPAddr).Port
	tr, e := loadSecureTransport(t.TempDir(), 0, testCodec91)
	if e != nil {
		t.Fatal(e)
	}
	tr.Port = 0
	a, e := newApp(t.TempDir())
	if e != nil {
		t.Fatal(e)
	}
	a.alive = true
	if e = tr.listenAt(a, "127.0.0.1", port); e != nil {
		t.Fatal("optional socket blocked TLS", e)
	}
	defer tr.Close()
	a.mu.Lock()
	a.multi91 = &devices91{Registry91: Registry91{Version: 91}, live: map[string]*live91{}, save: func(Registry91) error { return nil }, host: tr.ActiveAddress(), pin: tr.Pin, serverID: tr.ServerID, port: tr.Port, activeAddress: tr.ActiveAddress, discoveryReady: tr.discoveryReady91}
	a.mu.Unlock()
	if tr.discoveryReady91() {
		t.Fatal("conflict incorrectly reported ready")
	}
	c := pinnedClient91(tr.Pin)
	addr := "https://127.0.0.1:" + strconv91(tr.Port)
	if e = a.beginPair91(""); e != nil {
		t.Fatal("manual pair unavailable", e)
	}
	a.mu.Lock()
	code := a.multi91.invite.code
	a.mu.Unlock()
	p, _ := json.Marshal(map[string]string{"id": aid91, "name": "fixture", "code": code})
	r, _ := http.NewRequest("POST", addr+"/v91/pair", strings.NewReader(string(p)))
	r.Header.Set("Content-Type", "application/json")
	resp, e := c.Do(r)
	if e != nil {
		t.Fatal(e)
	}
	var pair map[string]any
	_ = json.NewDecoder(resp.Body).Decode(&pair)
	resp.Body.Close()
	token, _ := pair["token"].(string)
	if resp.StatusCode != 200 || token == "" {
		t.Fatal("pair failed", resp.StatusCode)
	}
	if e = a.patchGrant91(aid91, "brightness", true); e != nil {
		t.Fatal(e)
	}
	check := func() {
		req, _ := http.NewRequest("GET", addr+"/v1/status", nil)
		req.Header.Set("Authorization", "Bearer "+token)
		req.Header.Set("X-Duolinks-Device", aid91)
		res, e := c.Do(req)
		if e != nil {
			t.Fatal(e)
		}
		defer res.Body.Close()
		var m map[string]any
		if e = json.NewDecoder(res.Body).Decode(&m); e != nil || res.StatusCode != 200 || m["deviceV91"].(map[string]any)["grants"].(map[string]any)["brightness"] != true {
			t.Fatal("authorization changed")
		}
	}
	check()
	_ = blocker.Close()
	tr.mu.Lock()
	tr.startDiscovery91Locked("127.0.0.1", port)
	tr.mu.Unlock()
	if !tr.discoveryReady91() {
		t.Fatal("same-port recovery unavailable")
	}
	check()
	udp, e := net.DialUDP("udp4", nil, &net.UDPAddr{IP: net.ParseIP("127.0.0.1"), Port: port})
	if e != nil {
		t.Fatal(e)
	}
	defer udp.Close()
	_ = udp.SetDeadline(time.Now().Add(time.Second))
	_, _ = udp.Write([]byte(secureDiscoveryQuery))
	buf := make([]byte, 256)
	n, e := udp.Read(buf)
	var m map[string]any
	if e != nil || json.Unmarshal(buf[:n], &m) != nil || len(m) != 3 || m["serverId"] != tr.ServerID || m["port"] != float64(tr.Port) {
		t.Fatal("recovered discovery invalid", e)
	}
	if e := tr.Close(); e != nil {
		t.Fatal(e)
	}
	if tr.discoveryReady91() || tr.ActiveAddress() != "" {
		t.Fatal("close did not clear sockets")
	}
}
