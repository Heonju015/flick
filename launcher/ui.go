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

var stdin = bufio.NewReader(os.Stdin)

func banner(version string) {
	fmt.Println(cAccent + `
  ██████   █████  ███    ███ ██████   █████  ███    ███
  ██   ██ ██   ██ ████  ████ ██   ██ ██   ██ ████  ████
  ██████  ███████ ██ ████ ██ ██████  ███████ ██ ████ ██
  ██   ██ ██   ██ ██  ██  ██ ██   ██ ██   ██ ██  ██  ██
  ██████  ██   ██ ██      ██ ██████  ██   ██ ██      ██` + cReset)
	fmt.Printf("  %sVisual Client v%s%s\n\n", cDim, version, cReset)
}

func info(format string, a ...any) { fmt.Printf("  "+cAccent+"›"+cReset+" "+format+"\n", a...) }
func ok(format string, a ...any)   { fmt.Printf("  "+cGreen+"✓"+cReset+" "+format+"\n", a...) }
func warn(format string, a ...any) { fmt.Printf("  "+cYellow+"!"+cReset+" "+format+"\n", a...) }
func fail(format string, a ...any) { fmt.Printf("  "+cRed+"✗"+cReset+" "+format+"\n", a...) }

func progress(label string, done, total int) {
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
	line, _ := stdin.ReadString('\n')
	return strings.TrimSpace(line)
}
