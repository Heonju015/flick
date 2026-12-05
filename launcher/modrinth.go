package main

import (
	"archive/zip"
	"bytes"
	"encoding/json"
	"fmt"
	"io"
	"net/http"
	"net/url"
	"os"
	"path/filepath"
	"strconv"
	"strings"
)

// modrinthAPI can be pointed at a test server with BAMBAM_MODRINTH_API.
var modrinthAPI = func() string {
	if u := os.Getenv("BAMBAM_MODRINTH_API"); u != "" {
		return strings.TrimSuffix(u, "/")
	}
	return "https://api.modrinth.com/v2"
}()

// Projects the launcher installs itself; a dependency on them is already met.
const fabricAPIProject = "P7dR8mSH"

type ModrinthHit struct {
	ProjectID   string   `json:"project_id"`
	Slug        string   `json:"slug"`
	Title       string   `json:"title"`
	Description string   `json:"description"`
	Author      string   `json:"author"`
	IconURL     string   `json:"icon_url"`
	Downloads   int64    `json:"downloads"`
	Follows     int64    `json:"follows"`
	Categories  []string `json:"display_categories"`
	ProjectType string   `json:"project_type"`
}

type ModrinthVersion struct {
	ID            string `json:"id"`
	ProjectID     string `json:"project_id"`
	Name          string `json:"name"`
	VersionNumber string `json:"version_number"`
	VersionType   string `json:"version_type"`
	Files         []struct {
		URL      string `json:"url"`
		Filename string `json:"filename"`
		Primary  bool   `json:"primary"`
		Size     int64  `json:"size"`
		Hashes   struct {
			Sha1 string `json:"sha1"`
		} `json:"hashes"`
	} `json:"files"`
	Dependencies []struct {
		ProjectID      string `json:"project_id"`
		VersionID      string `json:"version_id"`
		DependencyType string `json:"dependency_type"`
	} `json:"dependencies"`
}

type ModrinthProject struct {
	ID          string `json:"id"`
	Slug        string `json:"slug"`
	Title       string `json:"title"`
	IconURL     string `json:"icon_url"`
	ProjectType string `json:"project_type"`
}

var modrinthKinds = map[string]bool{"mod": true, "resourcepack": true, "modpack": true}

// modrinthSearch lists projects of a kind that work with this game version (and Fabric).
func modrinthSearch(kind, query, sortBy string, offset int, mc string) ([]ModrinthHit, int, error) {
	if !modrinthKinds[kind] {
		return nil, 0, fmt.Errorf("unknown kind %q", kind)
	}
	facets := [][]string{{"project_type:" + kind}, {"versions:" + mc}}
	if kind != "resourcepack" {
		facets = append(facets, []string{"categories:fabric"})
	}
	enc, _ := json.Marshal(facets)
	switch sortBy {
	case "downloads", "follows", "newest", "updated":
	default:
		sortBy = "relevance"
	}
	q := url.Values{}
	q.Set("query", query)
	q.Set("facets", string(enc))
	q.Set("index", sortBy)
	q.Set("limit", "24")
	q.Set("offset", strconv.Itoa(offset))
	var res struct {
		Hits      []ModrinthHit `json:"hits"`
		TotalHits int           `json:"total_hits"`
	}
	if err := fetchJSON(modrinthAPI+"/search?"+q.Encode(), &res); err != nil {
		return nil, 0, err
	}
	return res.Hits, res.TotalHits, nil
}

func modrinthProject(id string) (ModrinthProject, error) {
	var p ModrinthProject
	err := fetchJSON(modrinthAPI+"/project/"+url.PathEscape(id), &p)
	return p, err
}

// modrinthBestVersion picks the newest release (else newest pre-release) for this game version.
// Resource packs rarely list every game version, so they fall back to any version.
func modrinthBestVersion(projectID, kind, mc string) (ModrinthVersion, error) {
	loader := "fabric"
	if kind == "resourcepack" {
		loader = "minecraft"
	}
	try := func(gameVersion bool) ([]ModrinthVersion, error) {
		q := url.Values{}
		q.Set("loaders", fmt.Sprintf(`[%q]`, loader))
		if gameVersion {
			q.Set("game_versions", fmt.Sprintf(`[%q]`, mc))
		}
		var vs []ModrinthVersion
		err := fetchJSON(modrinthAPI+"/project/"+url.PathEscape(projectID)+"/version?"+q.Encode(), &vs)
		return vs, err
	}
	vs, err := try(true)
	if err == nil && len(vs) == 0 && kind == "resourcepack" {
		vs, err = try(false)
	}
	if err != nil {
		return ModrinthVersion{}, err
	}
	for _, stable := range []bool{true, false} {
		for _, v := range vs {
			if (!stable || v.VersionType == "release") && len(v.Files) > 0 {
				return v, nil
			}
		}
	}
	return ModrinthVersion{}, fmt.Errorf("마인크래프트 %s용 버전이 없습니다", mc)
}

func primaryFile(v ModrinthVersion) (string, string, string, int64) {
	f := v.Files[0]
	for _, x := range v.Files {
		if x.Primary {
			f = x
			break
		}
	}
	return f.URL, filepath.Base(f.Filename), f.Hashes.Sha1, f.Size
}

// resolveContent turns a project into the Content entries to add: the project and, for mods,
// every required dependency the profile does not have yet.
func resolveContent(p *Profile, projectID, kind, mc string) ([]Content, error) {
	have := map[string]bool{fabricAPIProject: true}
	for _, c := range p.Content {
		have[c.ProjectID] = true
	}
	var out []Content
	var add func(id string, dep bool) error
	add = func(id string, dep bool) error {
		if have[id] {
			return nil
		}
		have[id] = true
		proj, err := modrinthProject(id)
		if err != nil {
			return err
		}
		v, err := modrinthBestVersion(proj.ID, kind, mc)
		if err != nil {
			return fmt.Errorf("%s: %w", proj.Title, err)
		}
		u, name, sha, size := primaryFile(v)
		out = append(out, Content{ProjectID: proj.ID, Slug: proj.Slug, Title: proj.Title, IconURL: proj.IconURL,
			Kind: kind, VersionID: v.ID, Version: v.VersionNumber, Filename: name, URL: u, Sha1: sha, Size: size,
			Enabled: true, Dependency: dep})
		if kind != "mod" {
			return nil
		}
		for _, d := range v.Dependencies {
			if d.DependencyType == "required" && d.ProjectID != "" {
				if err := add(d.ProjectID, true); err != nil {
					return err
				}
			}
		}
		return nil
	}
	if err := add(projectID, false); err != nil {
		return nil, err
	}
	if len(out) == 0 {
		return nil, fmt.Errorf("이미 추가돼 있습니다")
	}
	return out, nil
}

// downloadContent fetches content files into the profile folder right away.
func downloadContent(home string, p *Profile, list []Content) error {
	var ds []Download
	for _, c := range list {
		ds = append(ds, Download{URL: c.URL, Path: filepath.Join(p.gameDir(home), c.dir(), c.Filename), Sha1: c.Sha1, Size: c.Size})
	}
	return downloadAll("다운로드", ds)
}

// ---------------------------------------------------------------- modpacks (.mrpack)

type mrpackIndex struct {
	FormatVersion int    `json:"formatVersion"`
	Game          string `json:"game"`
	Name          string `json:"name"`
	VersionID     string `json:"versionId"`
	Files         []struct {
		Path   string `json:"path"`
		Hashes struct {
			Sha1 string `json:"sha1"`
		} `json:"hashes"`
		Env *struct {
			Client string `json:"client"`
		} `json:"env"`
		Downloads []string `json:"downloads"`
		FileSize  int64    `json:"fileSize"`
	} `json:"files"`
	Dependencies map[string]string `json:"dependencies"`
}

// installModpack downloads a Modrinth modpack into a new profile. Only packs for this game
// version on Fabric can run with the client; others are refused.
func installModpack(home string, projectID string, build BuildInfo) (*Profile, error) {
	proj, err := modrinthProject(projectID)
	if err != nil {
		return nil, err
	}
	v, err := modrinthBestVersion(proj.ID, "modpack", build.Minecraft)
	if err != nil {
		return nil, err
	}
	u, _, sha, _ := primaryFile(v)
	resp, err := get(u, nil)
	if err != nil {
		return nil, err
	}
	defer resp.Body.Close()
	if resp.StatusCode != http.StatusOK {
		return nil, fmt.Errorf("모드팩 다운로드: HTTP %d", resp.StatusCode)
	}
	raw, err := io.ReadAll(io.LimitReader(resp.Body, 512<<20))
	if err != nil {
		return nil, err
	}
	if sha != "" && !strings.EqualFold(sha1Hex(raw), sha) {
		return nil, fmt.Errorf("모드팩 파일이 손상됐습니다")
	}
	p := &Profile{ID: newProfileID(), Name: proj.Title, Color: profileColors[len(proj.Title)%len(profileColors)],
		Optimization: true, Pack: &PackInfo{ProjectID: proj.ID, Title: proj.Title, Version: v.VersionNumber, IconURL: proj.IconURL}}
	if err := applyMrpack(home, p, raw, build); err != nil {
		os.RemoveAll(p.gameDir(home))
		return nil, err
	}
	return p, nil
}

func applyMrpack(home string, p *Profile, raw []byte, build BuildInfo) error {
	zr, err := zip.NewReader(bytes.NewReader(raw), int64(len(raw)))
	if err != nil {
		return fmt.Errorf("모드팩 형식 오류: %w", err)
	}
	var idx mrpackIndex
	for _, f := range zr.File {
		if f.Name == "modrinth.index.json" {
			r, err := f.Open()
			if err != nil {
				return err
			}
			err = json.NewDecoder(r).Decode(&idx)
			r.Close()
			if err != nil {
				return fmt.Errorf("modrinth.index.json: %w", err)
			}
		}
	}
	if idx.Game != "minecraft" {
		return fmt.Errorf("모드팩 정보가 없습니다")
	}
	if mc := idx.Dependencies["minecraft"]; mc != build.Minecraft {
		return fmt.Errorf("이 모드팩은 마인크래프트 %s용입니다 (bambam: %s)", mc, build.Minecraft)
	}
	if _, ok := idx.Dependencies["fabric-loader"]; !ok {
		return fmt.Errorf("Fabric 모드팩만 지원합니다")
	}
	if p.Name == "" {
		p.Name = strings.TrimSpace(idx.Name)
		if p.Name == "" {
			p.Name = "모드팩"
		}
		if r := []rune(p.Name); len(r) > 32 {
			p.Name = string(r[:32])
		}
	}
	if p.Pack == nil {
		p.Pack = &PackInfo{Title: p.Name, Version: idx.VersionID}
	}
	dir := p.gameDir(home)
	for _, f := range idx.Files {
		if f.Env != nil && f.Env.Client == "unsupported" || len(f.Downloads) == 0 {
			continue
		}
		name := strings.ToLower(filepath.Base(f.Path))
		if strings.HasPrefix(name, "fabric-api") {
			continue // the launcher's own Fabric API matches the client
		}
		if _, err := safeJoin(dir, f.Path); err != nil {
			return err
		}
		p.PackFiles = append(p.PackFiles, PackFile{Path: f.Path, URL: f.Downloads[0], Sha1: f.Hashes.Sha1, Size: f.FileSize})
	}
	// overrides/ and client-overrides/ are copied over the game folder.
	for _, prefix := range []string{"overrides/", "client-overrides/"} {
		for _, f := range zr.File {
			if !strings.HasPrefix(f.Name, prefix) || f.FileInfo().IsDir() {
				continue
			}
			dst, err := safeJoin(dir, strings.TrimPrefix(f.Name, prefix))
			if err != nil {
				return err
			}
			if err := extractZipFile(f, dst); err != nil {
				return err
			}
		}
	}
	return nil
}

func extractZipFile(f *zip.File, dst string) error {
	if err := os.MkdirAll(filepath.Dir(dst), 0o755); err != nil {
		return err
	}
	r, err := f.Open()
	if err != nil {
		return err
	}
	defer r.Close()
	w, err := os.Create(dst)
	if err != nil {
		return err
	}
	_, err = io.Copy(w, io.LimitReader(r, 1<<30))
	if cerr := w.Close(); err == nil {
		err = cerr
	}
	return err
}
