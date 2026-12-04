package main

import (
	"embed"
	"encoding/json"
	"fmt"
	"io/fs"
)

// The visual client is built by Gradle and baked into the exe by build.sh,
// so the player never installs a mod by hand.
//
//go:embed client
var clientFS embed.FS

// BuildInfo pins the versions the embedded client was compiled against.
type BuildInfo struct {
	Version      string `json:"version"`
	Minecraft    string `json:"minecraft"`
	FabricLoader string `json:"fabricLoader"`
	FabricAPI    string `json:"fabricApi"`
	ClientJar    string `json:"clientJar"`
}

func loadBuildInfo() (BuildInfo, []byte, error) {
	var info BuildInfo
	raw, err := fs.ReadFile(clientFS, "client/info.json")
	if err != nil {
		return info, nil, fmt.Errorf("embedded client missing (run build.sh): %w", err)
	}
	if err := json.Unmarshal(raw, &info); err != nil {
		return info, nil, err
	}
	jar, err := fs.ReadFile(clientFS, "client/"+info.ClientJar)
	if err != nil {
		return info, nil, fmt.Errorf("embedded client jar missing: %w", err)
	}
	return info, jar, nil
}
