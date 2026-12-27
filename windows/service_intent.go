package main

import (
	"errors"
	"net"
)

type ServiceIntent struct {
	Running bool   `json:"running"`
	Address string `json:"address"`
}

func serviceIntent(on bool, addr string) (ServiceIntent, error) {
	if !on {
		return ServiceIntent{}, nil
	}
	ip := net.ParseIP(addr)
	if ip == nil || ip.To4() == nil || !securePrivateIP91(ip) || ip.IsLoopback() {
		return ServiceIntent{}, errors.New("局域网地址无效")
	}
	return ServiceIntent{true, ip.String()}, nil
}
func serviceRestoreAddress(p ServiceIntent, exists, login, loginAuthorized bool, legacy ServiceIntent) (string, bool) {
	if !exists { // old versions required explicit login grant; never infer from pairing
		if !login || !loginAuthorized {
			return "", false
		}
		p = legacy
	}
	if !p.Running || login && !loginAuthorized {
		return "", false
	}
	q, e := serviceIntent(true, p.Address)
	return q.Address, e == nil
}

func isCurrentServiceFailure(active bool, current, observed uintptr) bool {
	return active && current == observed
}
