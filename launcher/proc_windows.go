//go:build windows

package main

import (
	"os/exec"
	"path/filepath"
	"strings"
	"syscall"
)

// detach lets the game outlive the launcher's console window, and uses javaw so the game opens no console.
func detach(cmd *exec.Cmd) {
	if strings.EqualFold(filepath.Base(cmd.Path), "java.exe") {
		w := filepath.Join(filepath.Dir(cmd.Path), "javaw.exe")
		cmd.Path = w
		cmd.Args[0] = w
	}
	const detachedProcess, newGroup = 0x00000008, 0x00000200
	cmd.SysProcAttr = &syscall.SysProcAttr{CreationFlags: detachedProcess | newGroup}
}
