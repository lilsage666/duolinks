//go:build !windows || !amd64

package main

import "errors"

func secureIdentityProtect([]byte, bool) ([]byte, error) {
	return nil, errors.New("secure identity requires Windows DPAPI")
}
