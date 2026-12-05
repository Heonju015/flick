//go:build !windows

package main

import (
	"fmt"
	"os"
)

func attachConsole() {}

func setupConsole() {}

func pauseOnExit() {}

func fatalBox(msg string) { fmt.Fprintln(os.Stderr, "bambam:", msg) }
