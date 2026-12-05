//go:build windows

package main

import (
	"os"
	"os/exec"
	"path/filepath"
	"syscall"
)

// openWindow shows the launcher page in an app-style Edge (or Chrome) window with its own profile,
// so it looks like a program, not a browser tab. It returns the window's process, or nil when it
// had to fall back to the default browser.
func openWindow(url, dataDir string) (*exec.Cmd, error) {
	var candidates []string
	for _, env := range []string{"ProgramFiles(x86)", "ProgramFiles", "LOCALAPPDATA"} {
		base := os.Getenv(env)
		if base == "" {
			continue
		}
		candidates = append(candidates,
			filepath.Join(base, "Microsoft", "Edge", "Application", "msedge.exe"),
			filepath.Join(base, "Google", "Chrome", "Application", "chrome.exe"))
	}
	for _, exe := range candidates {
		if _, err := os.Stat(exe); err != nil {
			continue
		}
		cmd := exec.Command(exe, appArgs(url, dataDir)...)
		if err := cmd.Start(); err == nil {
			return cmd, nil
		}
	}
	cmd := exec.Command("rundll32", "url.dll,FileProtocolHandler", url)
	cmd.SysProcAttr = &syscall.SysProcAttr{HideWindow: true}
	return nil, cmd.Start()
}
