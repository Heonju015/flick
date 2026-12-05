package main

import (
	"os"
	"path/filepath"
	"strconv"
	"strings"
)

// buildCommand returns the java arguments for the merged vanilla + Fabric version.
func buildCommand(home, gameDir string, inst *Install, acc Account, cfg Config, launcherVersion string) []string {
	v := &inst.Version
	nativesDir := filepath.Join(home, "natives", v.ID)
	os.MkdirAll(nativesDir, 0o755)

	vars := map[string]string{
		"auth_player_name":    acc.Name,
		"version_name":        v.ID,
		"game_directory":      gameDir,
		"assets_root":         filepath.Join(home, "assets"),
		"assets_index_name":   v.AssetIndex.ID,
		"auth_uuid":           acc.UUID,
		"auth_access_token":   acc.Token,
		"auth_session":        acc.Token,
		"clientid":            "",
		"auth_xuid":           acc.XUID,
		"user_type":           acc.UserType(),
		"user_properties":     "{}",
		"version_type":        "bambam",
		"natives_directory":   nativesDir,
		"launcher_name":       "bambam",
		"launcher_version":    launcherVersion,
		"classpath":           strings.Join(inst.Classpath, string(os.PathListSeparator)),
		"classpath_separator": string(os.PathListSeparator),
		"library_directory":   filepath.Join(home, "libraries"),
		"path":                inst.LogConfig,
	}
	expand := func(s string) string {
		return os.Expand(s, func(k string) string {
			if val, ok := vars[k]; ok {
				return val
			}
			return "${" + k + "}"
		})
	}

	args := []string{
		"-Xms512M",
		"-Xmx" + strconv.Itoa(cfg.MemoryMB) + "M",
		"-XX:+UseG1GC", "-XX:+ParallelRefProcEnabled", "-XX:MaxGCPauseMillis=200",
		"-XX:+UnlockExperimentalVMOptions", "-XX:+DisableExplicitGC", "-XX:G1NewSizePercent=30",
		"-XX:G1MaxNewSizePercent=40", "-XX:G1HeapRegionSize=8M", "-XX:G1ReservePercent=20",
	}
	args = append(args, cfg.ExtraJvmArgs...)
	if inst.LogConfig != "" && v.Logging.Client.Argument != "" {
		args = append(args, expand(v.Logging.Client.Argument))
	}
	for _, a := range v.Arguments.JVM {
		if allowed(a.Rules) {
			for _, s := range a.Values {
				args = append(args, expand(s))
			}
		}
	}
	args = append(args, v.MainClass)
	for _, a := range v.Arguments.Game {
		if allowed(a.Rules) {
			for _, s := range a.Values {
				args = append(args, expand(s))
			}
		}
	}
	// For testing: e.g. BAMBAM_GAME_ARGS="--quickPlaySingleplayer test" opens a world directly.
	args = append(args, strings.Fields(os.Getenv("BAMBAM_GAME_ARGS"))...)
	return args
}

// redact hides the session token when a command line is printed.
func redact(args []string, token string) string {
	s := strings.Join(args, " ")
	if len(token) > 4 {
		s = strings.ReplaceAll(s, token, "<token>")
	}
	return s
}
