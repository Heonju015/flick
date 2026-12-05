//go:build !windows

package main

// No DPAPI here: accounts.json is written readable by the current user only (0600).
func protect(b []byte) ([]byte, error)   { return b, nil }
func unprotect(b []byte) ([]byte, error) { return b, nil }
