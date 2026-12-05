package main

import (
	"fmt"
	"net/url"
	"os"
	"path/filepath"
	"strings"
)

// Performance mods pulled from Modrinth when optimization is on. None of them changes gameplay or
// lowers visual quality (render distance, view, effects stay as set):
//   - sodium: rendering engine; lithium: game logic; ferrite-core: memory
//   - entityculling: skips entities / block entities hidden behind blocks (occlusion culling)
//   - immediatelyfast: batches HUD, text and entity draw calls
//   - badoptimizations: caches per-frame work (lightmap, sky colour, …)
var optimizationMods = []string{"sodium", "lithium", "ferrite-core", "entityculling", "immediatelyfast", "badoptimizations"}

const managedList = ".bambam-managed"

// installMods writes the embedded client, Fabric API and (optionally) the performance mods into
// mods/, and removes jars a previous run put there that are no longer wanted. Jars the player
// added themselves are left alone.
func installMods(gameDir string, info BuildInfo, clientJar []byte, optimization bool, skip map[string]bool) ([]string, error) {
	modsDir := filepath.Join(gameDir, "mods")
	if err := os.MkdirAll(modsDir, 0o755); err != nil {
		return nil, err
	}
	want := map[string]bool{}

	client := "bambam-client.jar"
	want[client] = true
	if old, err := os.ReadFile(filepath.Join(modsDir, client)); err != nil || string(old) != string(clientJar) {
		if err := os.WriteFile(filepath.Join(modsDir, client), clientJar, 0o644); err != nil {
			return nil, err
		}
	}

	api := "fabric-api-" + info.FabricAPI + ".jar"
	want[api] = true
	apiURL := fmt.Sprintf("https://maven.fabricmc.net/net/fabricmc/fabric-api/fabric-api/%s/%s",
		url.PathEscape(info.FabricAPI), url.PathEscape(api))
	downloads := []Download{{URL: apiURL, Path: filepath.Join(modsDir, api), Sha1: fetchText(apiURL + ".sha1")}}

	var names []string
	if optimization {
		for _, slug := range optimizationMods {
			if skip[slug] {
				continue // the profile has its own copy
			}
			d, err := modrinthLatest(slug, info.Minecraft, modsDir)
			if err != nil {
				warn("최적화 모드 %s 건너뜀 (Modrinth 연결 실패)", slug)
				continue
			}
			want[filepath.Base(d.Path)] = true
			downloads = append(downloads, d)
			names = append(names, slug)
		}
	}
	if err := downloadAll("모드", downloads); err != nil {
		return nil, err
	}

	// Drop what we installed before but no longer want (an updated version, optimization off).
	listPath := filepath.Join(modsDir, managedList)
	if raw, err := os.ReadFile(listPath); err == nil {
		for _, name := range strings.Split(string(raw), "\n") {
			name = strings.TrimSpace(name)
			if name != "" && !want[name] && filepath.Base(name) == name {
				os.Remove(filepath.Join(modsDir, name))
			}
		}
	}
	var list []string
	for name := range want {
		list = append(list, name)
	}
	os.WriteFile(listPath, []byte(strings.Join(list, "\n")+"\n"), 0o644)
	return names, nil
}

func fetchText(u string) string {
	resp, err := get(u, nil)
	if err != nil {
		return ""
	}
	defer resp.Body.Close()
	if resp.StatusCode != 200 {
		return ""
	}
	buf := make([]byte, 128)
	n, _ := resp.Body.Read(buf)
	if f := strings.Fields(string(buf[:n])); len(f) > 0 && len(f[0]) == 40 {
		return f[0]
	}
	return ""
}

// modrinthLatest finds the newest Fabric build of a Modrinth project for this game version.
func modrinthLatest(slug, mc, modsDir string) (Download, error) {
	q := url.Values{}
	q.Set("loaders", `["fabric"]`)
	q.Set("game_versions", fmt.Sprintf(`["%s"]`, mc))
	var versions []struct {
		VersionType string `json:"version_type"`
		Files       []struct {
			URL      string `json:"url"`
			Filename string `json:"filename"`
			Primary  bool   `json:"primary"`
			Size     int64  `json:"size"`
			Hashes   struct {
				Sha1 string `json:"sha1"`
			} `json:"hashes"`
		} `json:"files"`
	}
	if err := fetchJSON(modrinthAPI+"/project/"+slug+"/version?"+q.Encode(), &versions); err != nil {
		return Download{}, err
	}
	// Prefer a release; fall back to the newest beta if there is no release yet.
	for _, stableOnly := range []bool{true, false} {
		for _, v := range versions {
			if stableOnly && v.VersionType != "release" {
				continue
			}
			for _, f := range v.Files {
				if f.Primary || len(v.Files) == 1 {
					return Download{URL: f.URL, Path: filepath.Join(modsDir, filepath.Base(f.Filename)),
						Sha1: f.Hashes.Sha1, Size: f.Size}, nil
				}
			}
		}
	}
	return Download{}, fmt.Errorf("%s 버전 없음", mc)
}
