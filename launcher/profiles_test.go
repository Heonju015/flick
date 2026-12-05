package main

import (
	"archive/zip"
	"bytes"
	"os"
	"path/filepath"
	"strings"
	"testing"
)

func TestEditResourcePacks(t *testing.T) {
	dir := t.TempDir()
	os.WriteFile(filepath.Join(dir, "options.txt"), []byte("lang:ko_kr\nresourcePacks:[\"vanilla\",\"file/old.zip\"]\n"), 0o644)
	if err := editResourcePacks(dir, []string{"file/new.zip"}, []string{"file/old.zip"}); err != nil {
		t.Fatal(err)
	}
	raw, _ := os.ReadFile(filepath.Join(dir, "options.txt"))
	if !strings.Contains(string(raw), `resourcePacks:["vanilla","file/new.zip"]`) || !strings.Contains(string(raw), "lang:ko_kr") {
		t.Fatalf("got %q", raw)
	}
}

func TestSafeJoin(t *testing.T) {
	for _, bad := range []string{"../x.jar", "mods/../../x", "/etc/passwd"} {
		if _, err := safeJoin("/game", bad); err == nil {
			t.Error(bad)
		}
	}
	if p, err := safeJoin("/game", "mods/a.jar"); err != nil || p != filepath.Join("/game", "mods", "a.jar") {
		t.Error(p, err)
	}
}

func mrpack(t *testing.T, index string, extra map[string]string) []byte {
	var buf bytes.Buffer
	w := zip.NewWriter(&buf)
	f, _ := w.Create("modrinth.index.json")
	f.Write([]byte(index))
	for name, body := range extra {
		f, _ := w.Create(name)
		f.Write([]byte(body))
	}
	if err := w.Close(); err != nil {
		t.Fatal(err)
	}
	return buf.Bytes()
}

func TestApplyMrpack(t *testing.T) {
	home := t.TempDir()
	build := BuildInfo{Minecraft: "1.21.11"}
	index := `{"formatVersion":1,"game":"minecraft","name":"x","files":[
	  {"path":"mods/sodium-fabric-0.6.jar","hashes":{"sha1":"aa"},"downloads":["https://cdn/x"],"fileSize":3},
	  {"path":"mods/fabric-api-0.1.jar","hashes":{"sha1":"bb"},"downloads":["https://cdn/y"],"fileSize":3},
	  {"path":"mods/server-only.jar","env":{"client":"unsupported","server":"required"},"downloads":["https://cdn/z"]}],
	  "dependencies":{"minecraft":"1.21.11","fabric-loader":"0.17.0"}}`
	p := &Profile{ID: "p1"}
	if err := applyMrpack(home, p, mrpack(t, index, map[string]string{"overrides/config/a.txt": "hi"}), build); err != nil {
		t.Fatal(err)
	}
	if len(p.PackFiles) != 1 || p.PackFiles[0].Path != "mods/sodium-fabric-0.6.jar" {
		t.Fatalf("%+v", p.PackFiles)
	}
	if !p.providedSlugs()["sodium"] {
		t.Error("sodium from the pack must stop the launcher adding its own")
	}
	if raw, _ := os.ReadFile(filepath.Join(p.gameDir(home), "config", "a.txt")); string(raw) != "hi" {
		t.Error("overrides not extracted")
	}

	wrong := strings.Replace(index, `"minecraft":"1.21.11"`, `"minecraft":"1.20.1"`, 1)
	if err := applyMrpack(home, &Profile{ID: "p2"}, mrpack(t, wrong, nil), build); err == nil {
		t.Error("other game version must be refused")
	}
	evil := `{"game":"minecraft","files":[],"dependencies":{"minecraft":"1.21.11","fabric-loader":"1"}}`
	if err := applyMrpack(home, &Profile{ID: "p3"}, mrpack(t, evil, map[string]string{"overrides/../../escape.txt": "x"}), build); err == nil {
		t.Error("path escape must be refused")
	}
}

func TestProfilesDefault(t *testing.T) {
	home := t.TempDir()
	list := loadProfiles(home)
	if len(list) != 1 || list[0].ID != defaultProfileID || list[0].gameDir(home) != filepath.Join(home, "game") {
		t.Fatalf("%+v", list)
	}
}
