package main

import (
	"encoding/json"
	"os"
	"path/filepath"
	"runtime"
)

// Config is bambam.json in the launcher home; edit it to change memory etc.
type Config struct {
	// MemoryMB is the max Java heap (-Xmx).
	MemoryMB int `json:"memoryMb"`
	// Optimization adds Sodium / Lithium / FerriteCore from Modrinth.
	Optimization bool `json:"optimization"`
	// Account is the name of the last chosen account ("" = ask / auto).
	Account string `json:"account"`
	// OfflineName is used when no logged-in launcher account is found (singleplayer only).
	OfflineName string `json:"offlineName"`
	// ExtraJvmArgs are appended to the Java command line.
	ExtraJvmArgs []string `json:"extraJvmArgs"`
	// SelectedAccount is the launcher window's choice: "ms:<uuid>", "import:<uuid>" or "offline:<name>".
	SelectedAccount string `json:"selectedAccount,omitempty"`
	// SelectedProfile is the modpack the Play button starts.
	SelectedProfile string `json:"selectedProfile,omitempty"`
	// MSClientID overrides the built-in Azure app ID used for Microsoft sign-in.
	MSClientID string `json:"msClientId,omitempty"`
	// CloseOnLaunch closes the launcher window once the game is running.
	CloseOnLaunch bool `json:"closeOnLaunch"`
}

func defaultConfig() Config {
	return Config{MemoryMB: 4096, Optimization: true}
}

func configPath(home string) string { return filepath.Join(home, "bambam.json") }

func loadConfig(home string) Config {
	c := defaultConfig()
	if raw, err := os.ReadFile(configPath(home)); err == nil {
		json.Unmarshal(raw, &c)
	}
	if c.MemoryMB < 1024 {
		c.MemoryMB = 1024
	}
	return c
}

func saveConfig(home string, c Config) {
	raw, _ := json.MarshalIndent(c, "", "  ")
	os.WriteFile(configPath(home), append(raw, '\n'), 0o644)
}

// launcherHome is where everything the launcher installs lives, apart from the player's
// own .minecraft: %APPDATA%\.bambam on Windows, ~/.bambam elsewhere.
func launcherHome() string {
	if h := os.Getenv("BAMBAM_HOME"); h != "" {
		return h
	}
	if runtime.GOOS == "windows" {
		if a := os.Getenv("APPDATA"); a != "" {
			return filepath.Join(a, ".bambam")
		}
	}
	h, _ := os.UserHomeDir()
	return filepath.Join(h, ".bambam")
}

// Mojang's OS names, used by library and argument rules.
func mojangOS() string {
	switch runtime.GOOS {
	case "windows":
		return "windows"
	case "darwin":
		return "osx"
	default:
		return "linux"
	}
}

// javaPlatform is the key in Mojang's java-runtime index.
func javaPlatform() string {
	switch runtime.GOOS {
	case "windows":
		switch runtime.GOARCH {
		case "arm64":
			return "windows-arm64"
		case "386":
			return "windows-x86"
		}
		return "windows-x64"
	case "darwin":
		if runtime.GOARCH == "arm64" {
			return "mac-os-arm64"
		}
		return "mac-os"
	default:
		if runtime.GOARCH == "386" {
			return "linux-i386"
		}
		return "linux"
	}
}

// memCap leaves 2 GB for the system, rounded down to 512 MB, at least 2 GB.
func memCap(totalMB int) int {
	m := (totalMB - 2048) / 512 * 512
	if m < 2048 {
		m = 2048
	}
	return m
}
