package main

import (
	"encoding/json"
	"fmt"
	"os"
	"path/filepath"
	"runtime"
	"strings"
)

const versionManifestURL = "https://piston-meta.mojang.com/mc/game/version_manifest_v2.json"

// Rule is a library / argument condition from a version json.
type Rule struct {
	Action   string          `json:"action"`
	OS       *RuleOS         `json:"os"`
	Features map[string]bool `json:"features"`
}

type RuleOS struct {
	Name string `json:"name"`
	Arch string `json:"arch"`
}

// allowed applies Mojang's rule semantics: with rules, start disallowed; each matching rule sets the action.
// No optional feature (demo, custom resolution, quick play) is enabled.
func allowed(rules []Rule) bool {
	if len(rules) == 0 {
		return true
	}
	ok := false
	for _, r := range rules {
		match := true
		if r.OS != nil {
			if r.OS.Name != "" && r.OS.Name != mojangOS() {
				match = false
			}
			if r.OS.Arch == "x86" && runtime.GOARCH != "386" {
				match = false
			}
		}
		for _, want := range r.Features {
			if want {
				match = false
			}
		}
		if match {
			ok = r.Action == "allow"
		}
	}
	return ok
}

type Artifact struct {
	Path string `json:"path"`
	Sha1 string `json:"sha1"`
	Size int64  `json:"size"`
	URL  string `json:"url"`
}

type Library struct {
	Name      string `json:"name"`
	URL       string `json:"url"` // Fabric style: maven repository root
	Sha1      string `json:"sha1"`
	Size      int64  `json:"size"`
	Downloads struct {
		Artifact *Artifact `json:"artifact"`
	} `json:"downloads"`
	Rules []Rule `json:"rules"`
}

// Argument is a plain string or {rules, value} where value is a string or a list.
type Argument struct {
	Rules  []Rule
	Values []string
}

func (a *Argument) UnmarshalJSON(b []byte) error {
	var s string
	if json.Unmarshal(b, &s) == nil {
		a.Values = []string{s}
		return nil
	}
	var obj struct {
		Rules []Rule          `json:"rules"`
		Value json.RawMessage `json:"value"`
	}
	if err := json.Unmarshal(b, &obj); err != nil {
		return err
	}
	a.Rules = obj.Rules
	if json.Unmarshal(obj.Value, &s) == nil {
		a.Values = []string{s}
		return nil
	}
	return json.Unmarshal(obj.Value, &a.Values)
}

type VersionJSON struct {
	ID           string `json:"id"`
	InheritsFrom string `json:"inheritsFrom"`
	MainClass    string `json:"mainClass"`
	Type         string `json:"type"`
	Assets       string `json:"assets"`
	AssetIndex   struct {
		ID   string `json:"id"`
		Sha1 string `json:"sha1"`
		Size int64  `json:"size"`
		URL  string `json:"url"`
	} `json:"assetIndex"`
	Downloads struct {
		Client Artifact `json:"client"`
	} `json:"downloads"`
	JavaVersion struct {
		Component    string `json:"component"`
		MajorVersion int    `json:"majorVersion"`
	} `json:"javaVersion"`
	Libraries []Library `json:"libraries"`
	Arguments struct {
		Game []Argument `json:"game"`
		JVM  []Argument `json:"jvm"`
	} `json:"arguments"`
	Logging struct {
		Client struct {
			Argument string   `json:"argument"`
			File     Artifact `json:"file"`
		} `json:"client"`
	} `json:"logging"`
}

// mavenPath turns "group:artifact:version[:classifier]" into a repository-relative jar path.
func mavenPath(name string) string {
	parts := strings.Split(name, ":")
	if len(parts) < 3 {
		return ""
	}
	group := strings.ReplaceAll(parts[0], ".", "/")
	file := parts[1] + "-" + parts[2]
	if len(parts) > 3 {
		file += "-" + parts[3]
	}
	return group + "/" + parts[1] + "/" + parts[2] + "/" + file + ".jar"
}

// libraryKey identifies a library regardless of version, so Fabric's copy replaces vanilla's.
func libraryKey(name string) string {
	parts := strings.Split(name, ":")
	if len(parts) > 3 {
		return parts[0] + ":" + parts[1] + ":" + parts[3]
	}
	if len(parts) >= 2 {
		return parts[0] + ":" + parts[1]
	}
	return name
}

// Install is a resolved, downloadable game: vanilla + Fabric merged.
type Install struct {
	Version   VersionJSON
	ClientJar string
	Classpath []string
	Downloads []Download
	LogConfig string
}

// resolveGame reads the vanilla and Fabric version files and lists everything to download.
func resolveGame(home, mc, loader string) (*Install, error) {
	var manifest struct {
		Versions []struct {
			ID   string `json:"id"`
			URL  string `json:"url"`
			Sha1 string `json:"sha1"`
		} `json:"versions"`
	}
	if err := fetchJSON(versionManifestURL, &manifest); err != nil {
		return nil, fmt.Errorf("버전 목록: %w", err)
	}
	var vanillaURL string
	for _, v := range manifest.Versions {
		if v.ID == mc {
			vanillaURL = v.URL
		}
	}
	if vanillaURL == "" {
		return nil, fmt.Errorf("마인크래프트 %s 버전을 찾을 수 없음", mc)
	}
	var vanilla VersionJSON
	if err := fetchJSON(vanillaURL, &vanilla); err != nil {
		return nil, fmt.Errorf("버전 정보: %w", err)
	}
	var fabric VersionJSON
	fabricURL := fmt.Sprintf("https://meta.fabricmc.net/v2/versions/loader/%s/%s/profile/json", mc, loader)
	if err := fetchJSON(fabricURL, &fabric); err != nil {
		return nil, fmt.Errorf("Fabric 정보: %w", err)
	}

	libDir := filepath.Join(home, "libraries")
	inst := &Install{Version: vanilla}
	v := &inst.Version
	v.ID = fabric.ID
	v.MainClass = fabric.MainClass
	v.Arguments.JVM = append(v.Arguments.JVM, fabric.Arguments.JVM...)
	v.Arguments.Game = append(v.Arguments.Game, fabric.Arguments.Game...)

	// Fabric libraries first; a vanilla library with the same group:artifact is dropped.
	seen := map[string]bool{}
	for _, lib := range append(append([]Library{}, fabric.Libraries...), vanilla.Libraries...) {
		if !allowed(lib.Rules) {
			continue
		}
		key := libraryKey(lib.Name)
		if seen[key] {
			continue
		}
		seen[key] = true
		var d Download
		if a := lib.Downloads.Artifact; a != nil && a.URL != "" {
			d = Download{URL: a.URL, Path: filepath.Join(libDir, filepath.FromSlash(a.Path)), Sha1: a.Sha1, Size: a.Size}
		} else if lib.URL != "" {
			p := mavenPath(lib.Name)
			d = Download{URL: strings.TrimSuffix(lib.URL, "/") + "/" + p, Path: filepath.Join(libDir, filepath.FromSlash(p)), Sha1: lib.Sha1, Size: lib.Size}
		} else {
			continue
		}
		inst.Downloads = append(inst.Downloads, d)
		inst.Classpath = append(inst.Classpath, d.Path)
	}

	inst.ClientJar = filepath.Join(home, "versions", mc, mc+".jar")
	c := vanilla.Downloads.Client
	inst.Downloads = append(inst.Downloads, Download{URL: c.URL, Path: inst.ClientJar, Sha1: c.Sha1, Size: c.Size})
	inst.Classpath = append(inst.Classpath, inst.ClientJar)

	if lf := vanilla.Logging.Client.File; lf.URL != "" {
		inst.LogConfig = filepath.Join(home, "assets", "log_configs", filepath.Base(lf.URL))
		inst.Downloads = append(inst.Downloads, Download{URL: lf.URL, Path: inst.LogConfig, Sha1: lf.Sha1, Size: lf.Size})
	}
	return inst, nil
}

// assetDownloads reads the asset index (saving it where the game looks) and lists every object.
func assetDownloads(home string, v *VersionJSON) ([]Download, error) {
	idx := filepath.Join(home, "assets", "indexes", v.AssetIndex.ID+".json")
	d := Download{URL: v.AssetIndex.URL, Path: idx, Sha1: v.AssetIndex.Sha1, Size: v.AssetIndex.Size}
	if !d.upToDate() {
		if err := d.fetch(); err != nil {
			return nil, err
		}
	}
	raw, err := os.ReadFile(idx)
	if err != nil {
		return nil, err
	}
	var index struct {
		Objects map[string]struct {
			Hash string `json:"hash"`
			Size int64  `json:"size"`
		} `json:"objects"`
	}
	if err := json.Unmarshal(raw, &index); err != nil {
		return nil, err
	}
	var out []Download
	for _, o := range index.Objects {
		sub := o.Hash[:2] + "/" + o.Hash
		// Size check only: hashing ~4000 small files on every start is slow; downloads are hash-checked.
		out = append(out, Download{
			URL:        "https://resources.download.minecraft.net/" + sub,
			Path:       filepath.Join(home, "assets", "objects", o.Hash[:2], o.Hash),
			Sha1:       o.Hash,
			Size:       o.Size,
			QuickCheck: true,
		})
	}
	return out, nil
}
