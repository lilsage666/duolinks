//go:build windows && amd64

package main

import (
	"encoding/json"
	"errors"
	"io"
	"net"
	"os"
	"path/filepath"
)

func saveRegistry91(n Registry91) error {
	if qaReadOnly || !n.valid91() || lightDir == "" {
		return errors.New("不可保存设备注册")
	}
	b, e := json.Marshal(n)
	if e != nil {
		return e
	}
	p, e := protect(b, true)
	if e != nil {
		return e
	}
	if e = os.MkdirAll(lightDir, 0700); e != nil {
		return e
	}
	f, e := os.CreateTemp(lightDir, "devices91-*.tmp")
	if e != nil {
		return e
	}
	defer os.Remove(f.Name())
	if _, e = f.Write(p); e == nil {
		e = f.Sync()
	}
	c := f.Close()
	if e != nil {
		return e
	}
	if c != nil {
		return c
	}
	return os.Rename(f.Name(), filepath.Join(lightDir, "paired-devices-v91.dpapi"))
}
func loadRegistry91(legacyExists bool) (*devices91, error) {
	n := Registry91{Version: 91}
	f, e := os.Open(filepath.Join(lightDir, "paired-devices-v91.dpapi"))
	if os.IsNotExist(e) {
		if legacyExists {
			n.Primary = legacy91
			n.Devices = []Device91{{ID: legacy91, Name: "旧版手机"}}
		}
		if e = saveRegistry91(n); e != nil {
			return nil, e
		}
	} else {
		if e != nil {
			return nil, e
		}
		defer f.Close()
		b, e := io.ReadAll(io.LimitReader(f, 32769))
		if e != nil || len(b) > 32768 {
			return nil, errors.New("设备注册文件无效")
		}
		b, e = protect(b, false)
		if e != nil || json.Unmarshal(b, &n) != nil || !n.valid91() {
			return nil, errors.New("设备注册文件无法验证，未启动服务")
		}
	}
	return &devices91{Registry91: n, live: map[string]*live91{}, save: saveRegistry91}, nil
}

var transport91 *secureTransport

func openTransport91(address string) error {
	t, e := newSecureTransport(lightDir, 8765)
	if e != nil {
		return e
	}
	t.BindAddress = address
	if e = t.Listen(app); e != nil {
		t.Close()
		return e
	}
	transport91 = t
	app.mu.Lock()
	if d := app.multi91; d != nil {
		d.serverID = t.ServerID
		d.pin = t.Pin
		d.port = t.Port
		d.activeAddress = t.ActiveAddress
		d.discoveryReady = t.discoveryReady91
		d.host = address
	}
	app.mu.Unlock()
	return nil
}
func closeTransport91() {
	if transport91 != nil {
		transport91.Close()
		transport91 = nil
	}
	app.mu.Lock()
	if d := app.multi91; d != nil {
		d.invite = invitation91{}
		d.live = map[string]*live91{}
		d.activeAddress = nil
		d.discoveryReady = nil
		d.host = ""
		d.pin = ""
	}
	app.mu.Unlock()
}

type selectedInterface91 struct {
	Address  string
	Index    int
	Name, HW string
}

func rememberInterface91(address string) {
	if qaReadOnly {
		return
	}
	iface, e := secureInterface91(address)
	if e != nil {
		return
	}
	_ = writeLocalJSON("service-interface-v91.json", selectedInterface91{address, iface.Index, iface.Name, iface.HardwareAddr.String()})
}

// Never infer a new adapter from its route; require the recorded index, name and hardware identity.
func restoreChangedAddress91(address string) string {
	var p selectedInterface91
	if !loadLocalJSON("service-interface-v91.json", &p) || p.Address != address || p.Index <= 0 || p.Name == "" {
		return ""
	}
	iface, e := net.InterfaceByIndex(p.Index)
	if e != nil || iface.Name != p.Name || iface.HardwareAddr.String() != p.HW || iface.Flags&net.FlagUp == 0 {
		return ""
	}
	as, e := iface.Addrs()
	if e != nil {
		return ""
	}
	next := chooseSecureAddress91(as, address)
	if p.HW == "" && next != address {
		return ""
	}
	return next
}
