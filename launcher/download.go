package main

import (
	"crypto/sha1"
	"encoding/hex"
	"encoding/json"
	"errors"
	"fmt"
	"io"
	"net/http"
	"os"
	"path/filepath"
	"strings"
	"sync"
	"sync/atomic"
	"time"
)

var httpClient = &http.Client{Timeout: 5 * time.Minute}

const userAgent = "bambam-launcher"

func get(url string, header map[string]string) (*http.Response, error) {
	req, err := http.NewRequest(http.MethodGet, url, nil)
	if err != nil {
		return nil, err
	}
	req.Header.Set("User-Agent", userAgent)
	for k, v := range header {
		req.Header.Set(k, v)
	}
	return httpClient.Do(req)
}

// fetchJSON GETs url and decodes it into v, retrying transient failures.
func fetchJSON(url string, v any) error {
	var last error
	for attempt := 0; attempt < 4; attempt++ {
		if attempt > 0 {
			time.Sleep(time.Duration(attempt) * time.Second)
		}
		resp, err := get(url, nil)
		if err != nil {
			last = err
			continue
		}
		body, err := io.ReadAll(resp.Body)
		resp.Body.Close()
		if err != nil {
			last = err
			continue
		}
		if resp.StatusCode != http.StatusOK {
			last = fmt.Errorf("%s: HTTP %d", url, resp.StatusCode)
			if resp.StatusCode == http.StatusNotFound {
				break
			}
			continue
		}
		return json.Unmarshal(body, v)
	}
	return last
}

// Download is one file to put on disk. Sha1 may be empty (then an existing file is trusted).
type Download struct {
	URL        string
	Path       string
	Sha1       string
	Size       int64
	Executable bool
	// QuickCheck trusts an existing file of the right size without hashing it.
	QuickCheck bool
}

func sha1Hex(b []byte) string {
	h := sha1.Sum(b)
	return hex.EncodeToString(h[:])
}

func fileSha1(path string) (string, error) {
	f, err := os.Open(path)
	if err != nil {
		return "", err
	}
	defer f.Close()
	h := sha1.New()
	if _, err := io.Copy(h, f); err != nil {
		return "", err
	}
	return hex.EncodeToString(h.Sum(nil)), nil
}

// upToDate reports whether d is already on disk with the expected content.
func (d Download) upToDate() bool {
	st, err := os.Stat(d.Path)
	if err != nil || st.IsDir() {
		return false
	}
	if d.Size > 0 && st.Size() != d.Size {
		return false
	}
	if d.Sha1 == "" || d.QuickCheck {
		return true
	}
	sum, err := fileSha1(d.Path)
	return err == nil && strings.EqualFold(sum, d.Sha1)
}

func (d Download) fetch() error {
	var last error
	for attempt := 0; attempt < 4; attempt++ {
		if attempt > 0 {
			time.Sleep(time.Duration(attempt) * time.Second)
		}
		if last = d.fetchOnce(); last == nil {
			return nil
		}
	}
	return fmt.Errorf("%s: %w", d.URL, last)
}

func (d Download) fetchOnce() error {
	if err := os.MkdirAll(filepath.Dir(d.Path), 0o755); err != nil {
		return err
	}
	resp, err := get(d.URL, nil)
	if err != nil {
		return err
	}
	defer resp.Body.Close()
	if resp.StatusCode != http.StatusOK {
		return fmt.Errorf("HTTP %d", resp.StatusCode)
	}
	tmp := d.Path + ".part"
	f, err := os.Create(tmp)
	if err != nil {
		return err
	}
	h := sha1.New()
	_, err = io.Copy(io.MultiWriter(f, h), resp.Body)
	if cerr := f.Close(); err == nil {
		err = cerr
	}
	if err != nil {
		os.Remove(tmp)
		return err
	}
	if d.Sha1 != "" && !strings.EqualFold(hex.EncodeToString(h.Sum(nil)), d.Sha1) {
		os.Remove(tmp)
		return errors.New("checksum mismatch")
	}
	if d.Executable {
		os.Chmod(tmp, 0o755)
	}
	os.Remove(d.Path)
	return os.Rename(tmp, d.Path)
}

// downloadAll fetches every missing or stale file with a worker pool and a progress line.
func downloadAll(label string, files []Download) error {
	var todo []Download
	seen := map[string]bool{}
	for _, d := range files {
		if seen[d.Path] {
			continue
		}
		seen[d.Path] = true
		if !d.upToDate() {
			todo = append(todo, d)
		}
	}
	if len(todo) == 0 {
		ok("%s: 최신 상태", label)
		return nil
	}

	var done atomic.Int64
	var firstErr error
	var mu sync.Mutex
	jobs := make(chan Download)
	var wg sync.WaitGroup
	for w := 0; w < 16; w++ {
		wg.Add(1)
		go func() {
			defer wg.Done()
			for d := range jobs {
				if err := d.fetch(); err != nil {
					mu.Lock()
					if firstErr == nil {
						firstErr = err
					}
					mu.Unlock()
				}
				done.Add(1)
			}
		}()
	}
	stop := make(chan struct{})
	go func() {
		t := time.NewTicker(150 * time.Millisecond)
		defer t.Stop()
		for {
			select {
			case <-stop:
				return
			case <-t.C:
				progress(label, int(done.Load()), len(todo))
			}
		}
	}()
	for _, d := range todo {
		jobs <- d
	}
	close(jobs)
	wg.Wait()
	close(stop)
	progress(label, len(todo), len(todo))
	fmt.Println()
	return firstErr
}
