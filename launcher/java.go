package main

import (
	"fmt"
	"os"
	"path/filepath"
	"runtime"
)

const javaIndexURL = "https://launchermeta.mojang.com/v1/products/java-runtime/2ec0cc96c44e5a76b9c8b7c39df7210883d12871/all.json"

// ensureJava installs Mojang's own Java runtime for this game version (the player needs no Java)
// and returns the java executable.
func ensureJava(home, component string) (string, error) {
	if component == "" {
		component = "java-runtime-delta"
	}
	dir := filepath.Join(home, "runtime", component, javaPlatform())
	exe := filepath.Join(dir, "bin", "java")
	if runtime.GOOS == "windows" {
		exe += ".exe"
	} else if runtime.GOOS == "darwin" {
		exe = filepath.Join(dir, "jre.bundle", "Contents", "Home", "bin", "java")
	}

	var index map[string]map[string][]struct {
		Manifest struct {
			URL string `json:"url"`
		} `json:"manifest"`
		Version struct {
			Name string `json:"name"`
		} `json:"version"`
	}
	if err := fetchJSON(javaIndexURL, &index); err != nil {
		if _, serr := os.Stat(exe); serr == nil {
			warn("Java 목록을 받지 못해 설치된 Java를 그대로 사용합니다")
			return exe, nil
		}
		return "", fmt.Errorf("Java 목록: %w", err)
	}
	entries := index[javaPlatform()][component]
	if len(entries) == 0 {
		return "", fmt.Errorf("이 OS(%s)용 Java(%s)가 없습니다", javaPlatform(), component)
	}
	var manifest struct {
		Files map[string]struct {
			Type       string `json:"type"`
			Executable bool   `json:"executable"`
			Target     string `json:"target"`
			Downloads  struct {
				Raw Artifact `json:"raw"`
			} `json:"downloads"`
		} `json:"files"`
	}
	if err := fetchJSON(entries[0].Manifest.URL, &manifest); err != nil {
		return "", fmt.Errorf("Java 파일 목록: %w", err)
	}

	var files []Download
	var links [][2]string
	for name, f := range manifest.Files {
		p := filepath.Join(dir, filepath.FromSlash(name))
		switch f.Type {
		case "directory":
			os.MkdirAll(p, 0o755)
		case "file":
			r := f.Downloads.Raw
			files = append(files, Download{URL: r.URL, Path: p, Sha1: r.Sha1, Size: r.Size, Executable: f.Executable, QuickCheck: true})
		case "link":
			links = append(links, [2]string{f.Target, p})
		}
	}
	if err := downloadAll("Java "+entries[0].Version.Name, files); err != nil {
		return "", err
	}
	for _, l := range links {
		if _, err := os.Lstat(l[1]); err != nil {
			os.Symlink(l[0], l[1])
		}
	}
	if _, err := os.Stat(exe); err != nil {
		return "", fmt.Errorf("java 실행 파일이 없습니다: %s", exe)
	}
	return exe, nil
}
