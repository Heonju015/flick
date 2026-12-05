package main

import (
	"bufio"
	"fmt"
	"net/http"
	"os"
	"path/filepath"
	"runtime"
	"sort"
	"strings"
)

// apiReport bundles what is needed to debug a player's problem (versions, mods, the client's
// settings, the interesting lines of the game log) into one text the player can paste.
// Tokens never appear: launcher.log does not hold them and the game log lines are filtered.
func (a *app) apiReport(*http.Request) (any, error) {
	a.mu.Lock()
	p := a.profile(a.cfg.SelectedProfile)
	if p == nil && len(a.profiles) > 0 {
		p = a.profiles[0]
	}
	cfg := a.cfg
	a.mu.Unlock()

	var b strings.Builder
	fmt.Fprintf(&b, "bambam %s · MC %s · Fabric %s · %s/%s\n", a.build.Version, a.build.Minecraft,
		a.build.FabricLoader, runtime.GOOS, runtime.GOARCH)
	fmt.Fprintf(&b, "memory %d MB · optimization %v\n", cfg.MemoryMB, cfg.Optimization)
	dir := a.home
	if p != nil {
		dir = p.gameDir(a.home)
		fmt.Fprintf(&b, "profile %q (%s) %s\n", p.Name, p.ID, dir)
	}

	b.WriteString("\n== mods ==\n")
	if ents, err := os.ReadDir(filepath.Join(dir, "mods")); err == nil {
		var names []string
		for _, e := range ents {
			names = append(names, e.Name())
		}
		sort.Strings(names)
		b.WriteString(strings.Join(names, "\n"))
		b.WriteString("\n")
	} else {
		fmt.Fprintf(&b, "(%v)\n", err)
	}

	b.WriteString("\n== config/bimbimbambam.json ==\n")
	if data, err := os.ReadFile(filepath.Join(dir, "config", "bimbimbambam.json")); err == nil {
		b.Write(limit(data, 20000))
		b.WriteString("\n")
	} else {
		fmt.Fprintf(&b, "(%v)\n", err)
	}

	b.WriteString("\n== logs/latest.log (bambam / errors) ==\n")
	b.WriteString(gameLogLines(filepath.Join(dir, "logs", "latest.log")))

	b.WriteString("\n== launcher.log (tail) ==\n")
	b.WriteString(tailFile(filepath.Join(a.home, "launcher.log"), 80))

	text := b.String()
	path := filepath.Join(a.home, "report.txt")
	os.WriteFile(path, []byte(text), 0o644)
	return map[string]string{"text": text, "path": path}, nil
}

func limit(b []byte, n int) []byte {
	if len(b) > n {
		return append(b[:n:n], "…"...)
	}
	return b
}

// gameLogLines keeps the first lines (versions, mod list), bambam / [HUD] lines, warnings and
// errors with a couple of stack lines each, and the last lines.
func gameLogLines(path string) string {
	f, err := os.Open(path)
	if err != nil {
		return fmt.Sprintf("(%v)\n", err)
	}
	defer f.Close()
	var all []string
	sc := bufio.NewScanner(f)
	sc.Buffer(make([]byte, 64*1024), 1024*1024)
	for sc.Scan() {
		all = append(all, sc.Text())
	}
	keep := make([]bool, len(all))
	for i, l := range all {
		low := strings.ToLower(l)
		if i < 25 || i >= len(all)-30 || strings.Contains(low, "bimbimbambam") ||
			strings.Contains(l, "[HUD]") || strings.Contains(l, "/ERROR]") || strings.Contains(l, "Exception") ||
			strings.Contains(low, "mixin") && strings.Contains(l, "WARN") {
			for j := i; j < len(all) && j <= i+3; j++ {
				if j == i || strings.HasPrefix(all[j], "\t") || strings.HasPrefix(all[j], "Caused by") {
					keep[j] = true
				}
			}
		}
	}
	var b strings.Builder
	n, skipped := 0, false
	for i, l := range all {
		if !keep[i] {
			skipped = true
			continue
		}
		if skipped {
			b.WriteString("…\n")
			skipped = false
		}
		if strings.Contains(strings.ToLower(l), "accesstoken") || strings.Contains(strings.ToLower(l), "--accesstoken") {
			continue
		}
		b.WriteString(l)
		b.WriteString("\n")
		if n++; n > 600 {
			b.WriteString("(truncated)\n")
			break
		}
	}
	return b.String()
}

func tailFile(path string, lines int) string {
	data, err := os.ReadFile(path)
	if err != nil {
		return fmt.Sprintf("(%v)\n", err)
	}
	all := strings.Split(strings.TrimRight(string(data), "\n"), "\n")
	if len(all) > lines {
		all = all[len(all)-lines:]
	}
	return strings.Join(all, "\n") + "\n"
}
