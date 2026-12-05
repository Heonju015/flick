//go:build windows

package main

import (
	"os"
	"syscall"
)

var kernel32 = syscall.NewLazyDLL("kernel32.dll")

// ownConsole: the launcher opened its own console window (not started from a terminal).
var ownConsole bool

// attachConsole gives the windowed exe a console for --cli: the terminal it was started from,
// or a new window.
func attachConsole() {
	const attachParent = ^uintptr(0)
	if r, _, _ := kernel32.NewProc("AttachConsole").Call(attachParent); r == 0 {
		kernel32.NewProc("AllocConsole").Call()
		ownConsole = true
	}
	if f, err := os.OpenFile("CONOUT$", os.O_RDWR, 0); err == nil {
		os.Stdout, os.Stderr = f, f
	}
	if f, err := os.OpenFile("CONIN$", os.O_RDWR, 0); err == nil {
		os.Stdin = f
	}
}

// setupConsole switches the console to UTF-8 (Korean text) and turns on ANSI colors.
func setupConsole() {
	k := kernel32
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

// pauseOnExit keeps a console window the launcher opened itself until the player has read it.
func pauseOnExit() {
	if ownConsole {
		prompt("Enter를 누르면 닫힙니다…")
	}
}

// fatalBox shows an error when there is no window or console to show it in.
func fatalBox(msg string) {
	const mbIconError = 0x10
	syscall.NewLazyDLL("user32.dll").NewProc("MessageBoxW").Call(0,
		uintptr(unsafePtr(syscall.StringToUTF16Ptr(msg))),
		uintptr(unsafePtr(syscall.StringToUTF16Ptr("bambam"))), mbIconError)
}
