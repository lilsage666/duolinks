//go:build windows && amd64

package main

func secureIdentityProtect(b []byte, encrypt bool) ([]byte, error) { return protect(b, encrypt) }
