//go:build !windows

package main

import (
	"os"
	"strconv"
	"strings"
)

func maxMemoryMB() int {
	raw, err := os.ReadFile("/proc/meminfo")
	if err != nil {
		return 16384
	}
	for _, l := range strings.Split(string(raw), "\n") {
		if f := strings.Fields(l); len(f) >= 2 && f[0] == "MemTotal:" {
			if kb, err := strconv.Atoi(f[1]); err == nil {
				return memCap(kb / 1024)
			}
		}
	}
	return 16384
}
