package main

import (
	"crypto/ecdsa"
	"crypto/elliptic"
	"crypto/rand"
	"crypto/sha256"
	"crypto/tls"
	"crypto/x509"
	"crypto/x509/pkix"
	"encoding/base64"
	"encoding/hex"
	"encoding/json"
	"errors"
	"io"
	"log"
	mathbig "math/big"
	"net"
	"net/http"
	"os"
	"path/filepath"
	"strconv"
	"sync"
	"time"
)

const secureDiscoveryPort = 48765
const secureDiscoveryQuery = "DUOLINKS_DISCOVER_91"
const secureIdleTimeout91 = 8 * time.Second

type secureTransport struct {
	ServerID        string
	Pin             string
	Port            int
	BindAddress     string // Set before Listen: user-selected IPv4
	watchStop       chan struct{}
	activeAddress   string
	certificate     tls.Certificate
	mu              sync.Mutex
	server          *http.Server
	discovery       *net.UDPConn
	discoveryFailed bool
	multicast       *net.UDPConn
	listener        net.Listener
}

type secureIdentityRecord struct {
	Version int    `json:"version"`
	ID      string `json:"id"`
	Key     []byte `json:"key"`
}
type secureProtector func([]byte, bool) ([]byte, error)

var secureIdentityMu sync.Mutex

func newSecureTransport(stateDir string, legacyPort int) (*secureTransport, error) {
	return loadSecureTransport(stateDir, legacyPort, secureIdentityProtect)
}

func loadSecureTransport(stateDir string, legacyPort int, codec secureProtector) (*secureTransport, error) {
	if stateDir == "" || legacyPort < 0 || legacyPort >= 65535 || codec == nil {
		return nil, errors.New("secure transport configuration invalid")
	}
	secureIdentityMu.Lock()
	defer secureIdentityMu.Unlock()
	path := filepath.Join(stateDir, "secure-identity-v91.dpapi")
	var rec secureIdentityRecord
	st, e := os.Lstat(path)
	if e == nil {
		if !st.Mode().IsRegular() || st.Size() < 1 || st.Size() > 65536 {
			return nil, errors.New("secure identity invalid")
		}
		data, e := os.ReadFile(path)
		if e != nil {
			return nil, e
		}
		clear, e := codec(data, false)
		if e != nil {
			return nil, e
		}
		defer clearBytes91(clear)
		if json.Unmarshal(clear, &rec) != nil || rec.Version != 91 {
			return nil, errors.New("secure identity invalid")
		}
	} else if os.IsNotExist(e) {
		key, e := ecdsa.GenerateKey(elliptic.P256(), rand.Reader)
		if e != nil {
			return nil, e
		}
		der, e := x509.MarshalPKCS8PrivateKey(key)
		if e != nil {
			return nil, e
		}
		randomID := make([]byte, 16)
		if _, e = rand.Read(randomID); e != nil {
			return nil, e
		}
		rec = secureIdentityRecord{91, hex.EncodeToString(randomID), der}
		plain, e := json.Marshal(rec)
		if e != nil {
			return nil, e
		}
		defer clearBytes91(plain)
		enc, e := codec(plain, true)
		if e != nil {
			return nil, e
		}
		if e = os.MkdirAll(stateDir, 0700); e != nil {
			return nil, e
		}
		f, e := os.CreateTemp(stateDir, "secure-identity-*.tmp")
		if e != nil {
			return nil, e
		}
		defer os.Remove(f.Name())
		_, e = f.Write(enc)
		if e == nil {
			e = f.Sync()
		}
		ce := f.Close()
		if e == nil {
			e = ce
		}
		if e != nil {
			return nil, e
		}
		// Do not replace an existing identity if another process won startup.
		if e = os.Link(f.Name(), path); e != nil {
			return nil, e
		}
	} else {
		return nil, e
	}
	defer clearBytes91(rec.Key)
	id, e := hex.DecodeString(rec.ID)
	if e != nil || len(id) != 16 {
		return nil, errors.New("secure identity ID invalid")
	}
	parsed, e := x509.ParsePKCS8PrivateKey(rec.Key)
	if e != nil {
		return nil, e
	}
	key, ok := parsed.(*ecdsa.PrivateKey)
	if !ok || key.Curve != elliptic.P256() {
		return nil, errors.New("secure identity key invalid")
	}
	cert, pin, e := secureCert91(key, rec.ID)
	if e != nil {
		return nil, e
	}
	return &secureTransport{ServerID: rec.ID, Pin: pin, Port: legacyPort + 1, certificate: cert}, nil
}

func clearBytes91(b []byte) {
	for i := range b {
		b[i] = 0
	}
}
func secureCert91(key *ecdsa.PrivateKey, id string) (tls.Certificate, string, error) {
	serial, e := rand.Int(rand.Reader, new(mathbig.Int).Lsh(mathbig.NewInt(1), 128))
	if e != nil {
		return tls.Certificate{}, "", e
	}
	now := time.Now()
	tmpl := x509.Certificate{SerialNumber: serial, Subject: pkix.Name{CommonName: "duolinks " + id}, NotBefore: now.Add(-24 * time.Hour), NotAfter: now.AddDate(5, 0, 0), KeyUsage: x509.KeyUsageDigitalSignature, ExtKeyUsage: []x509.ExtKeyUsage{x509.ExtKeyUsageServerAuth}, BasicConstraintsValid: true}
	der, e := x509.CreateCertificate(rand.Reader, &tmpl, &tmpl, &key.PublicKey, key)
	if e != nil {
		return tls.Certificate{}, "", e
	}
	cert, e := x509.ParseCertificate(der)
	if e != nil {
		return tls.Certificate{}, "", e
	}
	digest := sha256.Sum256(cert.RawSubjectPublicKeyInfo)
	return tls.Certificate{Certificate: [][]byte{der}, PrivateKey: key, Leaf: cert}, "sha256/" + base64.StdEncoding.EncodeToString(digest[:]), nil
}

// Restrict routes to private, link-local, loopback and explicitly selected CGNAT.
func securePrivateIP91(ip net.IP) bool {
	if ip.To4() == nil {
		return false
	}
	v := ip.To4()
	return v.IsPrivate() || v.IsLoopback() || v.IsLinkLocalUnicast() || (v[0] == 100 && v[1] >= 64 && v[1] <= 127)
}
func secureInterface91(address string) (net.Interface, error) {
	ip := net.ParseIP(address)
	if !securePrivateIP91(ip) {
		return net.Interface{}, errors.New("select a private IPv4 interface")
	}
	all, e := net.Interfaces()
	if e != nil {
		return net.Interface{}, e
	}
	for _, n := range all {
		if n.Flags&net.FlagUp == 0 {
			continue
		}
		addrs, _ := n.Addrs()
		for _, a := range addrs {
			if v, ok := a.(*net.IPNet); ok && v.IP.Equal(ip) {
				return n, nil
			}
		}
	}
	return net.Interface{}, errors.New("selected interface unavailable")
}
func chooseSecureAddress91(addrs []net.Addr, previous string) string {
	var only string
	for _, a := range addrs {
		n, ok := a.(*net.IPNet)
		if !ok || !securePrivateIP91(n.IP) {
			continue
		}
		v := n.IP.String()
		if v == previous {
			return v
		}
		if only == "" {
			only = v
		} else if only != v {
			only = "ambiguous"
		}
	}
	if only == "ambiguous" {
		return ""
	}
	return only
}
func secureDiscoveryAllowed91(ip, local net.IP) bool {
	if local.IsLoopback() {
		return ip.IsLoopback()
	}
	if !securePrivateIP91(ip) {
		return false
	}
	iface, e := secureInterface91(local.String())
	if e != nil {
		return false
	}
	addrs, _ := iface.Addrs()
	for _, a := range addrs {
		if n, ok := a.(*net.IPNet); ok && n.IP.Equal(local) && n.Contains(ip) {
			return true
		}
	}
	return false
}

type secureBoundConn91 struct {
	net.Conn
	once    sync.Once
	release func()
}

func (c *secureBoundConn91) Close() error { e := c.Conn.Close(); c.once.Do(c.release); return e }

type secureBoundListener91 struct {
	net.Listener
	slots chan struct{}
}

func (l secureBoundListener91) Accept() (net.Conn, error) {
	for {
		c, e := l.Listener.Accept()
		if e != nil {
			return nil, e
		}
		remote, ok := c.RemoteAddr().(*net.TCPAddr)
		if !ok || !securePrivateIP91(remote.IP) {
			c.Close()
			continue
		}
		select {
		case l.slots <- struct{}{}:
			return &secureBoundConn91{Conn: c, release: func() { <-l.slots }}, nil
		default:
			recordDiagEvent092("secure_capacity", time.Now())
			c.Close()
		}
	}
}

func (t *secureTransport) Listen(handler http.Handler) error {
	t.mu.Lock()
	defer t.mu.Unlock()
	if t.server != nil || t.watchStop != nil {
		return errors.New("secure transport already running")
	}
	iface, e := secureInterface91(t.BindAddress)
	if e != nil {
		return e
	}
	if e = t.listenAtLocked(handler, t.BindAddress, secureDiscoveryPort); e != nil {
		return e
	}
	stop := make(chan struct{})
	t.watchStop = stop
	go t.watchAddress91(handler, iface, t.BindAddress, stop)
	return nil
}
func (t *secureTransport) watchAddress91(handler http.Handler, initial net.Interface, previous string, stop chan struct{}) {
	tick := time.NewTicker(2 * time.Second)
	defer tick.Stop()
	for {
		select {
		case <-stop:
			return
		case <-tick.C:
		}
		// Same interface only; never open on a different VPN or adapter automatically.
		iface, e := net.InterfaceByIndex(initial.Index)
		next := ""
		if e == nil && iface.Name == initial.Name && iface.HardwareAddr.String() == initial.HardwareAddr.String() && iface.Flags&net.FlagUp != 0 {
			addrs, _ := iface.Addrs()
			next = chooseSecureAddress91(addrs, previous)
		}
		t.mu.Lock()
		if t.watchStop != stop {
			t.mu.Unlock()
			return
		}
		if next != t.activeAddress {
			recordDiagEvent092("secure_reconnecting", time.Now())
			_ = t.closeListeners91()
			if next != "" {
				if t.listenAtLocked(handler, next, secureDiscoveryPort) == nil {
					previous = next
				}
			}
		} else if next != "" && t.discovery == nil {
			// Optional discovery may recover while the established TLS service
			// remains available on the same authorized interface.
			t.startDiscovery91Locked(next, secureDiscoveryPort)
		}
		t.mu.Unlock()
	}
}
func (t *secureTransport) ActiveAddress() string {
	t.mu.Lock()
	defer t.mu.Unlock()
	return t.activeAddress
}
func (t *secureTransport) listenAt(handler http.Handler, bind string, discoveryPort int) error {
	t.mu.Lock()
	defer t.mu.Unlock()
	return t.listenAtLocked(handler, bind, discoveryPort)
}
func (t *secureTransport) listenAtLocked(handler http.Handler, bind string, discoveryPort int) error {
	if t.server != nil {
		return errors.New("secure transport already running")
	}
	if !securePrivateIP91(net.ParseIP(bind)) {
		return errors.New("unsafe local bind")
	}
	raw, e := net.Listen("tcp4", net.JoinHostPort(bind, strconv.Itoa(t.Port)))
	if e != nil {
		return e
	}
	if t.Port == 0 {
		t.Port = raw.Addr().(*net.TCPAddr).Port
	}
	t.activeAddress = bind
	server := &http.Server{Handler: handler, TLSConfig: &tls.Config{Certificates: []tls.Certificate{t.certificate}, MinVersion: tls.VersionTLS12}, ReadHeaderTimeout: 5 * time.Second, ReadTimeout: 120 * time.Second, WriteTimeout: 180 * time.Second, IdleTimeout: secureIdleTimeout91, MaxHeaderBytes: 8192, ErrorLog: log.New(io.Discard, "", 0)}
	t.server = server
	t.listener = raw
	l := secureBoundListener91{raw, make(chan struct{}, 32)}
	go func() { _ = server.ServeTLS(l, "", "") }()
	t.startDiscovery91Locked(bind, discoveryPort)
	return nil
}

// Discovery is convenience only, never the trust anchor. On a port conflict
// keep pinned TLS available for manual address entry; do not open an alternate
// port or another interface.
func (t *secureTransport) startDiscovery91Locked(bind string, discoveryPort int) {
	if t.server == nil || t.activeAddress != bind || t.discovery != nil {
		return
	}
	udp, e := net.ListenUDP("udp4", &net.UDPAddr{IP: net.ParseIP(bind), Port: discoveryPort})
	if e != nil {
		t.discoveryFailed = true
		recordDiagEvent092("discovery_unavailable", time.Now())
		return
	}
	if t.discoveryFailed {
		recordDiagEvent092("discovery_recovered", time.Now())
		t.discoveryFailed = false
	}
	t.discovery = udp
	go t.serveDiscovery(udp, udp, t.Port)
	// Explicit membership on the selected interface only; no secrets are sent.
	if discoveryPort == secureDiscoveryPort {
		if iface, e := secureInterface91(bind); e == nil {
			group := &net.UDPAddr{IP: net.ParseIP("239.255.91.65"), Port: discoveryPort}
			if m, e := net.ListenMulticastUDP("udp4", &iface, group); e == nil {
				t.multicast = m
				go t.serveDiscovery(m, udp, t.Port)
			}
		}
	}
}

func (t *secureTransport) discoveryReady91() bool {
	t.mu.Lock()
	defer t.mu.Unlock()
	return t.discovery != nil && t.activeAddress != ""
}

func (t *secureTransport) serveDiscovery(udp, reply *net.UDPConn, port int) {
	response, _ := json.Marshal(struct {
		V        int    `json:"v"`
		ServerID string `json:"serverId"`
		Port     int    `json:"port"`
	}{91, t.ServerID, port})
	var buf [256]byte
	// Global token bucket, bounded by burst 8 and replenishment 10/sec;
	// no per-address cache, to avoid unbounded memory and reflection.
	allowance := float64(8)
	last := time.Now()
	for {
		n, peer, e := udp.ReadFromUDP(buf[:])
		if e != nil {
			return
		}
		if string(buf[:n]) != secureDiscoveryQuery {
			continue
		}
		now := time.Now()
		allowance += now.Sub(last).Seconds() * 10
		last = now
		if allowance > 8 {
			allowance = 8
		}
		if allowance < 1 {
			continue
		}
		allowance--
		if !secureDiscoveryAllowed91(peer.IP, reply.LocalAddr().(*net.UDPAddr).IP) {
			continue
		}
		_ = reply.SetWriteDeadline(now.Add(200 * time.Millisecond))
		_, _ = reply.WriteToUDP(response, peer)
	}
}
func (t *secureTransport) Close() error {
	t.mu.Lock()
	defer t.mu.Unlock()
	if t.watchStop != nil {
		close(t.watchStop)
		t.watchStop = nil
	}
	return t.closeListeners91()
}
func (t *secureTransport) closeListeners91() error {
	t.activeAddress = ""
	if t.listener != nil {
		_ = t.listener.Close()
		t.listener = nil
	}
	if t.multicast != nil {
		_ = t.multicast.Close()
		t.multicast = nil
	}
	if t.discovery != nil {
		_ = t.discovery.Close()
		t.discovery = nil
	}
	if t.server != nil {
		e := t.server.Close()
		t.server = nil
		if errors.Is(e, net.ErrClosed) {
			return nil
		}
		return e
	}
	return nil
}
