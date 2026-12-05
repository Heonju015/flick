package main

import (
	"crypto/rand"
	"encoding/hex"
	"encoding/json"
	"fmt"
	"os"
	"path/filepath"
	"sort"
	"strings"
	"time"
)

// A Profile is one modpack: its own game folder (worlds, options, mods, resource packs) on top of the
// shared game files. The bambam client, Fabric API and the performance mods are added to every one.
type Profile struct {
	ID   string `json:"id"`
	Name string `json:"name"`
	// Color is the accent of its card (#rrggbb).
	Color string `json:"color"`
	// MemoryMB overrides the launcher setting when > 0.
	MemoryMB int `json:"memoryMb,omitempty"`
	// Optimization adds Sodium / Lithium / FerriteCore (unless the profile already has them).
	Optimization bool      `json:"optimization"`
	Content      []Content `json:"content"`
	// Pack is set when the profile was installed from a Modrinth modpack.
	Pack       *PackInfo  `json:"pack,omitempty"`
	PackFiles  []PackFile `json:"packFiles,omitempty"`
	Created    time.Time  `json:"created"`
	LastPlayed time.Time  `json:"lastPlayed,omitempty"`
}

// Content is a mod or resource pack added from Modrinth.
type Content struct {
	ProjectID string `json:"projectId"`
	Slug      string `json:"slug"`
	Title     string `json:"title"`
	IconURL   string `json:"iconUrl,omitempty"`
	Author    string `json:"author,omitempty"`
	Kind      string `json:"kind"` // "mod" or "resourcepack"
	VersionID string `json:"versionId"`
	Version   string `json:"version"`
	Filename  string `json:"filename"`
	URL       string `json:"url"`
	Sha1      string `json:"sha1"`
	Size      int64  `json:"size"`
	Enabled   bool   `json:"enabled"`
	// Dependency marks a mod added because another one needs it.
	Dependency bool `json:"dependency,omitempty"`
	// Applied: a resource pack already switched on in options.txt once.
	Applied bool `json:"applied,omitempty"`
}

type PackInfo struct {
	ProjectID string `json:"projectId"`
	Title     string `json:"title"`
	Version   string `json:"version"`
	IconURL   string `json:"iconUrl,omitempty"`
}

// PackFile is a file listed in a modpack's modrinth.index.json, relative to the game folder.
type PackFile struct {
	Path string `json:"path"`
	URL  string `json:"url"`
	Sha1 string `json:"sha1"`
	Size int64  `json:"size"`
}

const defaultProfileID = "default"

var profileColors = []string{"#a77bff", "#ff7bc8", "#7bb8ff", "#5fe0b0", "#ffb86b", "#ff6b8b"}

func profilesPath(home string) string { return filepath.Join(home, "profiles.json") }

// gameDir is the profile's own folder. The first profile keeps the folder older versions used.
func (p *Profile) gameDir(home string) string {
	if p.ID == defaultProfileID {
		return filepath.Join(home, "game")
	}
	return filepath.Join(home, "profiles", p.ID)
}

func (c Content) dir() string {
	if c.Kind == "resourcepack" {
		return "resourcepacks"
	}
	return "mods"
}

func loadProfiles(home string) []*Profile {
	var list []*Profile
	if raw, err := os.ReadFile(profilesPath(home)); err == nil {
		json.Unmarshal(raw, &list)
	}
	hasDefault := false
	for _, p := range list {
		if p.ID == defaultProfileID {
			hasDefault = true
		}
		if p.Color == "" {
			p.Color = profileColors[0]
		}
	}
	if !hasDefault {
		list = append([]*Profile{{ID: defaultProfileID, Name: "bambam", Color: profileColors[0],
			Optimization: true, Created: time.Now()}}, list...)
	}
	return list
}

func saveProfiles(home string, list []*Profile) error {
	raw, err := json.MarshalIndent(list, "", "  ")
	if err != nil {
		return err
	}
	tmp := profilesPath(home) + ".tmp"
	if err := os.WriteFile(tmp, append(raw, '\n'), 0o644); err != nil {
		return err
	}
	return os.Rename(tmp, profilesPath(home))
}

func newProfileID() string {
	b := make([]byte, 6)
	rand.Read(b)
	return hex.EncodeToString(b)
}

func cleanProfileName(name string) (string, error) {
	name = strings.TrimSpace(name)
	if name == "" {
		return "", fmt.Errorf("이름을 입력하세요")
	}
	if len([]rune(name)) > 32 {
		return "", fmt.Errorf("이름은 32자까지입니다")
	}
	return name, nil
}

// sortProfiles: the default first, then most recently played / created.
func sortProfiles(list []*Profile) {
	last := func(p *Profile) time.Time {
		if p.LastPlayed.After(p.Created) {
			return p.LastPlayed
		}
		return p.Created
	}
	sort.SliceStable(list, func(i, j int) bool {
		if (list[i].ID == defaultProfileID) != (list[j].ID == defaultProfileID) {
			return list[i].ID == defaultProfileID
		}
		return last(list[i]).After(last(list[j]))
	})
}

// providedSlugs: performance mods the profile already brings, so the launcher does not add a second copy.
func (p *Profile) providedSlugs() map[string]bool {
	have := map[string]bool{}
	for _, c := range p.Content {
		if c.Kind == "mod" {
			have[c.Slug] = true
		}
	}
	for _, f := range p.PackFiles {
		name := strings.ToLower(filepath.Base(f.Path))
		for _, slug := range optimizationMods {
			if strings.HasPrefix(name, strings.ReplaceAll(slug, "-", "")) || strings.HasPrefix(name, slug) {
				have[slug] = true
			}
		}
	}
	return have
}

// syncProfile puts the profile's files in place before a launch: downloads what is missing,
// keeps disabled mods out of the way and switches on newly added resource packs.
func syncProfile(home string, p *Profile) error {
	dir := p.gameDir(home)
	var downloads []Download
	for _, c := range p.Content {
		path := filepath.Join(dir, c.dir(), c.Filename)
		off := path + ".disabled"
		if c.Kind == "mod" && !c.Enabled {
			if _, err := os.Stat(path); err == nil {
				os.Rename(path, off)
			}
			continue
		}
		if _, err := os.Stat(off); err == nil {
			os.Rename(off, path)
		}
		downloads = append(downloads, Download{URL: c.URL, Path: path, Sha1: c.Sha1, Size: c.Size})
	}
	for _, f := range p.PackFiles {
		path, err := safeJoin(dir, f.Path)
		if err != nil {
			continue
		}
		downloads = append(downloads, Download{URL: f.URL, Path: path, Sha1: f.Sha1, Size: f.Size})
	}
	if len(downloads) > 0 {
		if err := downloadAll("모드팩 파일", downloads); err != nil {
			return err
		}
	}
	var packs []string
	for i := range p.Content {
		c := &p.Content[i]
		if c.Kind == "resourcepack" && c.Enabled && !c.Applied {
			packs = append(packs, "file/"+c.Filename)
			c.Applied = true
		}
	}
	if len(packs) > 0 {
		return editResourcePacks(dir, packs, nil)
	}
	return nil
}

// safeJoin joins a pack-relative path, refusing anything that escapes the folder.
func safeJoin(dir, rel string) (string, error) {
	rel = filepath.FromSlash(rel)
	if filepath.IsAbs(rel) || strings.HasPrefix(filepath.Clean(rel), "..") || filepath.VolumeName(rel) != "" {
		return "", fmt.Errorf("잘못된 경로: %s", rel)
	}
	return filepath.Join(dir, filepath.Clean(rel)), nil
}

// editResourcePacks adds / removes entries of the resourcePacks list in options.txt.
func editResourcePacks(gameDir string, add, remove []string) error {
	path := filepath.Join(gameDir, "options.txt")
	raw, _ := os.ReadFile(path)
	lines := strings.Split(strings.TrimRight(string(raw), "\n"), "\n")
	if len(raw) == 0 {
		lines = []string{"onboardAccessibility:false", "lang:ko_kr"}
	}
	idx := -1
	packs := []string{"vanilla"}
	for i, l := range lines {
		if strings.HasPrefix(l, "resourcePacks:") {
			idx = i
			var cur []string
			if json.Unmarshal([]byte(strings.TrimPrefix(l, "resourcePacks:")), &cur) == nil {
				packs = cur
			}
		}
	}
	drop := map[string]bool{}
	for _, r := range remove {
		drop[r] = true
	}
	var out []string
	have := map[string]bool{}
	for _, p := range packs {
		if !drop[p] && !have[p] {
			out = append(out, p)
			have[p] = true
		}
	}
	for _, a := range add {
		if !have[a] {
			out = append(out, a) // last = highest priority
			have[a] = true
		}
	}
	enc, _ := json.Marshal(out)
	line := "resourcePacks:" + string(enc)
	if idx >= 0 {
		lines[idx] = line
	} else {
		lines = append(lines, line)
	}
	os.MkdirAll(gameDir, 0o755)
	return os.WriteFile(path, []byte(strings.Join(lines, "\n")+"\n"), 0o644)
}
