//go:build windows

package main

import (
	"os"
	"syscall"
)

// setupConsole switches the console to UTF-8 (Korean text) and turns on ANSI colors.
func setupConsole() {
	k := syscall.NewLazyDLL("kernel32.dll")
	k.NewProc("SetConsoleOutputCP").Call(65001)
	k.NewProc("SetConsoleCP").Call(65001)
	k.NewProc("SetConsoleTitleW").Call(uintptr(unsafePtr(syscall.StringToUTF16Ptr("bambam launcher"))))
	h := syscall.Handle(os.Stdout.Fd())
	var mode uint32
	if r, _, _ := k.NewProc("GetConsoleMode").Call(uintptr(h), uintptr(unsafePtr(&mode))); r != 0 {
		const enableVT = 0x0004
		k.NewProc("SetConsoleMode").Call(uintptr(h), uintptr(mode|enableVT))
	}
}

// pauseOnExit keeps a double-clicked console window open so the player can read the result.
func pauseOnExit() {
	prompt("Enter를 누르면 닫힙니다…")
}
