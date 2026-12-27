package main

import (
	"context"
	"crypto/tls"
	"fmt"
	"io"
	"net"
	"net/http"
	"net/http/httptrace"
	"strings"
	"testing"
	"time"
)

// Reproduce the old Android per-request connection-pool churn on real pinned
// TLS sockets. Keep all client transports alive and deliberately never reuse
// them, just like independent Network object pools. Limits/old idle are
// compared without widening the listener or admitting unauthenticated traffic.
func TestSecureIdleChurn0910(t *testing.T) {
	type fixture struct {
		address, pin string
		close        func()
	}
	start := func(old bool) fixture {
		x, e := loadSecureTransport(t.TempDir(), 0, testCodec91)
		if e != nil {
			t.Fatal(e)
		}
		x.Port = 0
		h := http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
			if r.Header.Get("Authorization") != "Bearer synthetic-A" && r.Header.Get("Authorization") != "Bearer synthetic-B" {
				http.Error(w, "unauthorized", 401)
				return
			}
			w.Header().Set("Content-Type", "application/json")
			io.WriteString(w, `{"ok":true}`)
		})
		if !old {
			if e = x.listenAt(h, "127.0.0.1", 0); e != nil {
				t.Fatal(e)
			}
			if x.server.IdleTimeout != secureIdleTimeout91 {
				t.Fatal("production idle configuration mismatch")
			}
			return fixture{fmt.Sprintf("https://127.0.0.1:%d", x.Port), x.Pin, func() { _ = x.Close() }}
		}
		raw, e := net.Listen("tcp4", "127.0.0.1:0")
		if e != nil {
			t.Fatal(e)
		}
		srv := &http.Server{Handler: h, TLSConfig: &tls.Config{Certificates: []tls.Certificate{x.certificate}, MinVersion: tls.VersionTLS12}, ReadHeaderTimeout: 5 * time.Second, ReadTimeout: 120 * time.Second, WriteTimeout: 180 * time.Second, IdleTimeout: 20 * time.Second, MaxHeaderBytes: 8192}
		go func() { _ = srv.ServeTLS(secureBoundListener91{raw, make(chan struct{}, 32)}, "", "") }()
		return fixture{"https://" + raw.Addr().String(), x.Pin, func() { _ = srv.Close() }}
	}
	old, newer := start(true), start(false)
	defer old.close()
	defer newer.close()
	type sum struct {
		ok, fail int
		err      error
	}
	exercise := func(f fixture, report chan<- sum) {
		out := sum{}
		clients := []*http.Client{}
		defer func() {
			for _, c := range clients {
				c.CloseIdleConnections()
			}
			report <- out
		}()
		tick := time.NewTicker(330 * time.Millisecond)
		defer tick.Stop()
		for i := 0; i < 36; i++ {
			if i > 0 {
				<-tick.C
			}
			c := pinnedClient91(f.pin)
			clients = append(clients, c)
			method, path, body := "GET", "/v1/status", ""
			if i%2 == 1 {
				method, path, body = "POST", "/v3/light", `{"lux":118}`
			}
			req, _ := http.NewRequest(method, f.address+path, strings.NewReader(body))
			token := "synthetic-A"
			if i%4 >= 2 {
				token = "synthetic-B"
			}
			req.Header.Set("Authorization", "Bearer "+token)
			r, e := c.Do(req)
			if e != nil {
				out.fail++
				continue
			}
			_, e = io.ReadAll(r.Body)
			r.Body.Close()
			if r.StatusCode == 200 && e == nil {
				out.ok++
			} else {
				out.fail++
			}
		}
	}
	a, b := make(chan sum, 1), make(chan sum, 1)
	go exercise(old, a)
	go exercise(newer, b)
	// A normal stable pool should reuse an HTTP connection across a 5-second
	// status interval, including the same verified certificate.
	pooled := make(chan bool, 1)
	go func() {
		c := pinnedClient91(newer.pin)
		defer c.CloseIdleConnections()
		fetch := func(reused *bool) bool {
			ctx := httptrace.WithClientTrace(context.Background(), &httptrace.ClientTrace{GotConn: func(info httptrace.GotConnInfo) { *reused = info.Reused }})
			r, _ := http.NewRequestWithContext(ctx, "GET", newer.address+"/v1/status", nil)
			r.Header.Set("Authorization", "Bearer synthetic-A")
			res, e := c.Do(r)
			if e != nil {
				return false
			}
			defer res.Body.Close()
			_, e = io.ReadAll(res.Body)
			return e == nil && res.StatusCode == 200
		}
		first, reused := false, false
		if !fetch(&first) {
			pooled <- false
			return
		}
		time.Sleep(5 * time.Second)
		pooled <- fetch(&reused) && reused
	}()
	before, after := <-a, <-b
	if before.ok >= 36 || before.fail == 0 || after.ok != 36 || after.fail != 0 || !<-pooled {
		t.Fatalf("old=%+v new=%+v or expected pooled reuse failed", before, after)
	}
	t.Logf("actual pinned TLS, 3 requests/sec two synthetic actors: old20s/32slot accepted=%d rejected=%d; new8s/32slot accepted=%d rejected=%d; 5s pooled reuse retained", before.ok, before.fail, after.ok, after.fail)
}
