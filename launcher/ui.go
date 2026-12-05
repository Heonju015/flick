package main

import (
	"bufio"
	"fmt"
	"os"
	"strings"
)

const (
	cReset  = "\x1b[0m"
	cAccent = "\x1b[38;5;141m"
	cGreen  = "\x1b[32m"
	cYellow = "\x1b[33m"
	cRed    = "\x1b[31m"
	cDim    = "\x1b[90m"
)

var stdin *bufio.Reader

// The launcher window shows the same messages: it sets these.
var (
	logSink      func(level, msg string)
	progressSink func(label string, done, total int)
)

func emit(level, format string, a ...any) {
	if logSink != nil {
		logSink(level, fmt.Sprintf(format, a...))
	}
}

func banner(version string) {
	fmt.Println(cAccent + `
  ██████   █████  ███    ███ ██████   █████  ███    ███
  ██   ██ ██   ██ ████  ████ ██   ██ ██   ██ ████  ████
  ██████  ███████ ██ ████ ██ ██████  ███████ ██ ████ ██
  ██   ██ ██   ██ ██  ██  ██ ██   ██ ██   ██ ██  ██  ██
  ██████  ██   ██ ██      ██ ██████  ██   ██ ██      ██` + cReset)
	fmt.Printf("  %sVisual Client v%s%s\n\n", cDim, version, cReset)
}

func info(format string, a ...any) {
	emit("info", format, a...)
	fmt.Printf("  "+cAccent+"›"+cReset+" "+format+"\n", a...)
}

func ok(format string, a ...any) {
	emit("ok", format, a...)
	fmt.Printf("  "+cGreen+"✓"+cReset+" "+format+"\n", a...)
}

func warn(format string, a ...any) {
	emit("warn", format, a...)
	fmt.Printf("  "+cYellow+"!"+cReset+" "+format+"\n", a...)
}

func fail(format string, a ...any) {
	emit("fail", format, a...)
	fmt.Printf("  "+cRed+"✗"+cReset+" "+format+"\n", a...)
}

func progress(label string, done, total int) {
	if progressSink != nil {
		progressSink(label, done, total)
		return
	}
	const width = 28
	filled := 0
	if total > 0 {
		filled = done * width / total
	}
	bar := strings.Repeat("█", filled) + strings.Repeat("░", width-filled)
	fmt.Printf("\r  %s↓%s %-14s %s%s%s %d/%d   ", cAccent, cReset, label, cAccent, bar, cReset, done, total)
}

// prompt prints a question and returns the trimmed answer ("" on EOF).
func prompt(format string, a ...any) string {
	fmt.Printf("  "+cAccent+"?"+cReset+" "+format, a...)
	if stdin == nil {
		stdin = bufio.NewReader(os.Stdin)
	}
	line, _ := stdin.ReadString('\n')
	return strings.TrimSpace(line)
}
