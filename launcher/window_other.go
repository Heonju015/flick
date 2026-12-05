//go:build !windows

package main

import (
	"os/exec"
	"runtime"
)

func openWindow(url, dataDir string) (*exec.Cmd, error) {
	for _, exe := range []string{"microsoft-edge", "google-chrome", "chromium", "chromium-browser"} {
		if path, err := exec.LookPath(exe); err == nil {
			cmd := exec.Command(path, appArgs(url, dataDir)...)
			if err := cmd.Start(); err == nil {
				return cmd, nil
			}
		}
	}
	opener := "xdg-open"
	if runtime.GOOS == "darwin" {
		opener = "open"
	}
	return nil, exec.Command(opener, url).Start()
}
