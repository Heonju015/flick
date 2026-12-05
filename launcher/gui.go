package main

import (
	"bytes"
	"embed"
	"encoding/json"
	"errors"
	"fmt"
	"io"
	"io/fs"
	"net"
	"net/http"
	"os"
	"os/exec"
	"path/filepath"
	"runtime"
	"strconv"
	"strings"
	"sync"
	"time"
)

// The launcher window: a small local web app served on 127.0.0.1 and shown in an app-style
// Edge window. Only this machine can reach it, and every API call needs the per-run token.

//go:embed web
var webFS embed.FS

// onGameStarted is called once the game process is up (set by the window).
var onGameStarted func()

type logLine struct {
	Level string `json:"level"`
	Text  string `json:"text"`
}

// Task is the one long job the window runs at a time (a launch, a download, a modpack install).
type Task struct {
	Running  bool      `json:"running"`
	Kind     string    `json:"kind"`
	Title    string    `json:"title"`
	Label    string    `json:"label"`
	Done     int       `json:"done"`
	Total    int       `json:"total"`
	Log      []logLine `json:"log"`
	Error    string    `json:"error"`
	Started  bool      `json:"started"` // game process is up
	Finished time.Time `json:"finished"`
	Seq      int       `json:"seq"`
}

type app struct {
	home  string
	build BuildInfo
	jar   []byte
	token string
	port  int

	mu       sync.Mutex
	cfg      Config
	profiles []*Profile
	task     Task
	lastPing time.Time
	window   *exec.Cmd
	closed   bool // the window process exited
	quit     bool // a newer launcher took over
	logFile  *os.File
}

type lockInfo struct {
	Port    int    `json:"port"`
	Token   string `json:"token"`
	Version string `json:"version"`
}

func appArgs(url, dataDir string) []string {
	return []string{"--app=" + url, "--user-data-dir=" + dataDir, "--window-size=1180,740",
		"--no-first-run", "--no-default-browser-check", "--disable-background-timer-throttling",
		"--disable-renderer-backgrounding", "--disable-features=Translate"}
}

func runWindow(home string, build BuildInfo, jar []byte, noWindow bool, packPath string) error {
	lockPath := filepath.Join(home, "launcher.lock")
	// Already open? Bring up another window on the running launcher instead.
	if raw, err := os.ReadFile(lockPath); err == nil && !noWindow {
		var l lockInfo
		if json.Unmarshal(raw, &l) == nil && l.Port > 0 {
			c := http.Client{Timeout: time.Second}
			req, _ := http.NewRequest(http.MethodPost, fmt.Sprintf("http://127.0.0.1:%d/api/ping", l.Port), nil)
			req.Header.Set("X-Bambam-Token", l.Token)
			if resp, err := c.Do(req); err == nil {
				resp.Body.Close()
				if resp.StatusCode == http.StatusOK && l.Version != build.Version {
					// An older (or newer) launcher is still open: it would start the game with its own
					// client. Ask it to close and take over.
					req, _ := http.NewRequest(http.MethodPost, fmt.Sprintf("http://127.0.0.1:%d/api/quit", l.Port), nil)
					req.Header.Set("X-Bambam-Token", l.Token)
					if r2, err := c.Do(req); err == nil {
						r2.Body.Close()
					}
					// Give its window a moment to close so ours does not open inside it.
					time.Sleep(1500 * time.Millisecond)
				} else if resp.StatusCode == http.StatusOK {
					if packPath != "" {
						sendPack(l, packPath)
					}
					_, err := openWindow(fmt.Sprintf("http://127.0.0.1:%d/?t=%s", l.Port, l.Token), filepath.Join(home, "window"))
					return err
				}
			}
		}
	}

	ln, err := net.Listen("tcp", "127.0.0.1:0")
	if err != nil {
		return err
	}
	a := &app{home: home, build: build, jar: jar, token: randomToken(24), port: ln.Addr().(*net.TCPAddr).Port,
		cfg: loadConfig(home), profiles: loadProfiles(home)}
	sortProfiles(a.profiles)
	saveProfiles(home, a.profiles)
	raw, _ := json.Marshal(lockInfo{Port: a.port, Token: a.token, Version: build.Version})
	os.WriteFile(lockPath, raw, 0o600)
	defer func() {
		// Only remove the lock if it is still ours (a newer launcher may have replaced it).
		if raw, err := os.ReadFile(lockPath); err == nil {
			var l lockInfo
			if json.Unmarshal(raw, &l) == nil && l.Token == a.token {
				os.Remove(lockPath)
			}
		}
	}()

	// launcher.log: everything the window shows, for when something goes wrong.
	if f, err := os.Create(filepath.Join(home, "launcher.log")); err == nil {
		a.logFile = f
		defer f.Close()
		fmt.Fprintf(f, "bambam %s · %s/%s · %s\n", build.Version, runtime.GOOS, runtime.GOARCH, time.Now().Format(time.RFC3339))
	}
	logSink = a.log
	progressSink = a.progress
	onGameStarted = func() {
		a.mu.Lock()
		a.task.Started = true
		closeIt := a.cfg.CloseOnLaunch
		a.mu.Unlock()
		if closeIt {
			go func() {
				time.Sleep(1500 * time.Millisecond)
				a.mu.Lock()
				if a.window != nil && a.window.Process != nil {
					a.window.Process.Kill()
				}
				a.mu.Unlock()
			}()
		}
	}

	url := fmt.Sprintf("http://127.0.0.1:%d/?t=%s", a.port, a.token)
	if noWindow {
		fmt.Println(url)
	} else {
		cmd, err := openWindow(url, filepath.Join(home, "window"))
		if err != nil {
			return fmt.Errorf("창을 열 수 없습니다: %w", err)
		}
		a.window = cmd
		if cmd != nil {
			go func() {
				cmd.Wait()
				a.mu.Lock()
				a.closed = true
				a.mu.Unlock()
			}()
		}
	}

	if packPath != "" {
		if raw, err := os.ReadFile(packPath); err == nil {
			a.importPack(raw)
		}
	}

	srv := &http.Server{Handler: a.routes(), ReadHeaderTimeout: 10 * time.Second}
	go func() {
		start := time.Now()
		for range time.Tick(2 * time.Second) {
			a.mu.Lock()
			since := time.Since(a.lastPing)
			if a.lastPing.IsZero() {
				since = time.Since(start)
			}
			idle := !a.task.Running
			gone := a.closed && since > 10*time.Second || since > 150*time.Second || a.quit
			a.mu.Unlock()
			if idle && gone && (!noWindow || a.quit) {
				srv.Close()
				return
			}
		}
	}()
	if err := srv.Serve(ln); err != nil && !errors.Is(err, http.ErrServerClosed) {
		return err
	}
	return nil
}

func (a *app) log(level, msg string) {
	a.mu.Lock()
	defer a.mu.Unlock()
	if a.logFile != nil {
		fmt.Fprintf(a.logFile, "%s [%s] %s\n", time.Now().Format("15:04:05"), level, msg)
	}
	a.task.Log = append(a.task.Log, logLine{level, msg})
	if len(a.task.Log) > 200 {
		a.task.Log = a.task.Log[len(a.task.Log)-200:]
	}
	a.task.Seq++
}

func (a *app) progress(label string, done, total int) {
	a.mu.Lock()
	a.task.Label, a.task.Done, a.task.Total = label, done, total
	a.task.Seq++
	a.mu.Unlock()
}

// begin claims the task slot; the job runs in the background.
func (a *app) begin(kind, title string, job func() error) error {
	a.mu.Lock()
	if a.task.Running {
		a.mu.Unlock()
		return errors.New("다른 작업이 진행 중입니다")
	}
	a.task = Task{Running: true, Kind: kind, Title: title, Seq: a.task.Seq + 1}
	if a.logFile != nil {
		fmt.Fprintf(a.logFile, "%s ---- %s: %s\n", time.Now().Format("15:04:05"), kind, title)
	}
	a.mu.Unlock()
	go func() {
		err := job()
		a.mu.Lock()
		a.task.Running = false
		a.task.Finished = time.Now()
		if err != nil {
			a.task.Error = err.Error()
		}
		a.task.Seq++
		a.mu.Unlock()
		if err != nil {
			a.log("fail", err.Error())
		}
	}()
	return nil
}

func (a *app) profile(id string) *Profile {
	for _, p := range a.profiles {
		if p.ID == id {
			return p
		}
	}
	return nil
}

func (a *app) save() {
	sortProfiles(a.profiles)
	saveProfiles(a.home, a.profiles)
	saveConfig(a.home, a.cfg)
}

// ---------------------------------------------------------------- HTTP

type apiError struct {
	code int
	msg  string
}

func (e apiError) Error() string { return e.msg }

func bad(format string, args ...any) error {
	return apiError{http.StatusBadRequest, fmt.Sprintf(format, args...)}
}

func (a *app) routes() http.Handler {
	mux := http.NewServeMux()
	static, _ := fs.Sub(webFS, "web")
	files := http.FileServer(http.FS(static))
	mux.HandleFunc("/", func(w http.ResponseWriter, r *http.Request) {
		if r.URL.Query().Get("code") != "" || r.URL.Query().Get("error") != "" {
			a.authCallback(w, r)
			return
		}
		w.Header().Set("Cache-Control", "no-store")
		files.ServeHTTP(w, r)
	})
	mux.HandleFunc("/auth/microsoft", a.authStart)

	api := map[string]func(*http.Request) (any, error){
		"/api/ping": a.apiPing,
		"/api/quit": func(*http.Request) (any, error) {
			a.mu.Lock()
			a.quit = true
			if a.window != nil && a.window.Process != nil {
				a.window.Process.Kill()
			}
			a.mu.Unlock()
			return map[string]bool{"ok": true}, nil
		},
		"/api/state":            a.apiState,
		"/api/task":             a.apiTask,
		"/api/settings":         a.apiSettings,
		"/api/select":           a.apiSelect,
		"/api/launch":           a.apiLaunch,
		"/api/profiles/create":  a.apiProfileCreate,
		"/api/profiles/update":  a.apiProfileUpdate,
		"/api/profiles/delete":  a.apiProfileDelete,
		"/api/profiles/open":    a.apiProfileOpen,
		"/api/content/add":      a.apiContentAdd,
		"/api/content/toggle":   a.apiContentToggle,
		"/api/content/remove":   a.apiContentRemove,
		"/api/modrinth/search":  a.apiSearch,
		"/api/accounts/offline": a.apiAccountOffline,
		"/api/accounts/remove":  a.apiAccountRemove,
		"/api/modpack/import":   a.apiPackImport,
		"/api/report":           a.apiReport,
		"/api/log/open": func(r *http.Request) (any, error) {
			var in struct{ Report bool }
			decode(r, &in)
			name := "launcher.log"
			if in.Report {
				name = "report.txt"
			}
			return map[string]bool{"ok": true}, openFolder(filepath.Join(a.home, name))
		},
		"/api/accounts/official": func(*http.Request) (any, error) {
			how, err := openOfficialLauncher()
			return map[string]string{"opened": how}, err
		},
	}
	for path, h := range api {
		h := h
		mux.HandleFunc(path, func(w http.ResponseWriter, r *http.Request) {
			if !a.trusted(r) {
				http.Error(w, "forbidden", http.StatusForbidden)
				return
			}
			out, err := h(r)
			w.Header().Set("Content-Type", "application/json")
			w.Header().Set("Cache-Control", "no-store")
			if err != nil {
				code := http.StatusInternalServerError
				var ae apiError
				if errors.As(err, &ae) {
					code = ae.code
				}
				w.WriteHeader(code)
				json.NewEncoder(w).Encode(map[string]string{"error": err.Error()})
				return
			}
			json.NewEncoder(w).Encode(out)
		})
	}
	return mux
}

// trusted: right Host (no DNS rebinding) and the per-run token in a header (no cross-site requests).
func (a *app) trusted(r *http.Request) bool {
	host := r.Host
	if host != fmt.Sprintf("127.0.0.1:%d", a.port) && host != fmt.Sprintf("localhost:%d", a.port) {
		return false
	}
	return r.Header.Get("X-Bambam-Token") == a.token
}

func decode(r *http.Request, v any) error {
	if r.Method != http.MethodPost {
		return apiError{http.StatusMethodNotAllowed, "POST only"}
	}
	if err := json.NewDecoder(http.MaxBytesReader(nil, r.Body, 1<<20)).Decode(v); err != nil {
		return bad("잘못된 요청: %v", err)
	}
	return nil
}

func (a *app) apiPing(r *http.Request) (any, error) {
	a.mu.Lock()
	a.lastPing = time.Now()
	a.mu.Unlock()
	return map[string]bool{"ok": true}, nil
}

func (a *app) apiTask(r *http.Request) (any, error) {
	a.mu.Lock()
	defer a.mu.Unlock()
	a.lastPing = time.Now()
	t := a.task
	t.Log = append([]logLine(nil), a.task.Log...)
	return t, nil
}

// AccountView is an account as the window lists it.
type AccountView struct {
	Key    string `json:"key"`
	Name   string `json:"name"`
	UUID   string `json:"uuid"`
	Source string `json:"source"`
	Kind   string `json:"kind"` // microsoft, imported, offline
}

func (a *app) accounts() []AccountView {
	var out []AccountView
	seen := map[string]bool{}
	for _, m := range loadMSAccounts(a.home) {
		out = append(out, AccountView{"ms:" + m.UUID, m.Name, m.UUID, "Microsoft", "microsoft"})
		seen[m.UUID] = true
	}
	for _, i := range findAccounts() {
		if seen[i.UUID] {
			continue
		}
		seen[i.UUID] = true
		out = append(out, AccountView{"import:" + i.UUID, i.Name, i.UUID, i.Source, "imported"})
	}
	if n := a.cfg.OfflineName; n != "" {
		out = append(out, AccountView{"offline:" + n, n, offlineAccount(n).UUID, "오프라인", "offline"})
	}
	return out
}

func (a *app) apiState(r *http.Request) (any, error) {
	accounts := a.accounts()
	a.mu.Lock()
	defer a.mu.Unlock()
	a.lastPing = time.Now()
	sel := a.cfg.SelectedAccount
	found := false
	for _, acc := range accounts {
		found = found || acc.Key == sel
	}
	if !found {
		sel = ""
		if len(accounts) > 0 {
			sel = accounts[0].Key
		}
	}
	selProfile := a.cfg.SelectedProfile
	if a.profile(selProfile) == nil {
		selProfile = a.profiles[0].ID
	}
	return map[string]any{
		"version":         a.build.Version,
		"minecraft":       a.build.Minecraft,
		"fabric":          a.build.FabricLoader,
		"home":            a.home,
		"profiles":        a.profiles,
		"selectedProfile": selProfile,
		"accounts":        accounts,
		"selectedAccount": sel,
		"settings": map[string]any{
			"memoryMb":      a.cfg.MemoryMB,
			"optimization":  a.cfg.Optimization,
			"closeOnLaunch": a.cfg.CloseOnLaunch,
			"msReady":       clientID(a.cfg) != "",
			"msClientId":    a.cfg.MSClientID,
			"maxMemoryMb":   maxMemoryMB(),
		},
	}, nil
}

func (a *app) apiSettings(r *http.Request) (any, error) {
	var in struct {
		MemoryMB      *int    `json:"memoryMb"`
		Optimization  *bool   `json:"optimization"`
		CloseOnLaunch *bool   `json:"closeOnLaunch"`
		MSClientID    *string `json:"msClientId"`
	}
	if err := decode(r, &in); err != nil {
		return nil, err
	}
	a.mu.Lock()
	defer a.mu.Unlock()
	if in.MemoryMB != nil {
		a.cfg.MemoryMB = clampInt(*in.MemoryMB, 1024, maxMemoryMB())
	}
	if in.Optimization != nil {
		a.cfg.Optimization = *in.Optimization
	}
	if in.CloseOnLaunch != nil {
		a.cfg.CloseOnLaunch = *in.CloseOnLaunch
	}
	if in.MSClientID != nil {
		id := strings.TrimSpace(*in.MSClientID)
		if id != "" && !validClientID(id) {
			return nil, bad("앱 ID 형식이 아닙니다 (xxxxxxxx-xxxx-xxxx-xxxx-xxxxxxxxxxxx)")
		}
		a.cfg.MSClientID = id
	}
	a.save()
	return map[string]bool{"ok": true}, nil
}

func (a *app) apiSelect(r *http.Request) (any, error) {
	var in struct{ Profile, Account string }
	if err := decode(r, &in); err != nil {
		return nil, err
	}
	a.mu.Lock()
	defer a.mu.Unlock()
	if in.Profile != "" && a.profile(in.Profile) != nil {
		a.cfg.SelectedProfile = in.Profile
	}
	if in.Account != "" {
		a.cfg.SelectedAccount = in.Account
	}
	a.save()
	return map[string]bool{"ok": true}, nil
}

// session turns the chosen account into a game session.
func (a *app) session(key string) (Account, error) {
	kind, id, _ := strings.Cut(key, ":")
	switch kind {
	case "ms":
		for _, m := range loadMSAccounts(a.home) {
			if m.UUID == id {
				info("Microsoft 계정 확인 중…")
				return msSession(a.home, a.cfg, m)
			}
		}
	case "import":
		for _, acc := range findAccounts() {
			if acc.UUID == id {
				if checkToken(acc) == tokenExpired {
					return Account{}, fmt.Errorf("%s 로그인 정보가 만료됐습니다. %s를 한 번 열어 갱신하세요", acc.Name, acc.Source)
				}
				return acc, nil
			}
		}
	case "offline":
		if validOfflineName(id) {
			warn("오프라인 모드: 싱글플레이만 가능합니다")
			return offlineAccount(id), nil
		}
	}
	return Account{}, errors.New("계정을 선택하세요")
}

func (a *app) apiLaunch(r *http.Request) (any, error) {
	var in struct{ Profile string }
	decode(r, &in)
	a.mu.Lock()
	p := a.profile(in.Profile)
	if p == nil {
		p = a.profile(a.cfg.SelectedProfile)
	}
	if p == nil {
		p = a.profiles[0]
	}
	a.cfg.SelectedProfile = p.ID
	cfg := a.cfg
	a.mu.Unlock()
	accounts := a.accounts()
	key := cfg.SelectedAccount
	if key == "" && len(accounts) > 0 {
		key = accounts[0].Key
	}
	return map[string]bool{"ok": true}, a.begin("launch", p.Name, func() error {
		acc, err := a.session(key)
		if err != nil {
			return err
		}
		ok("계정: %s (%s)", acc.Name, acc.Source)
		err = play(a.home, a.build, a.jar, cfg, p, acc, false)
		a.mu.Lock()
		a.save()
		a.mu.Unlock()
		return err
	})
}

var hexColor = func(s string) bool {
	if len(s) != 7 || s[0] != '#' {
		return false
	}
	_, err := strconv.ParseUint(s[1:], 16, 32)
	return err == nil
}

func (a *app) apiProfileCreate(r *http.Request) (any, error) {
	var in struct{ Name, Color string }
	if err := decode(r, &in); err != nil {
		return nil, err
	}
	name, err := cleanProfileName(in.Name)
	if err != nil {
		return nil, bad("%v", err)
	}
	if !hexColor(in.Color) {
		in.Color = profileColors[len(name)%len(profileColors)]
	}
	a.mu.Lock()
	defer a.mu.Unlock()
	p := &Profile{ID: newProfileID(), Name: name, Color: in.Color, Optimization: true, Created: time.Now()}
	os.MkdirAll(p.gameDir(a.home), 0o755)
	firstRunOptions(p.gameDir(a.home))
	a.profiles = append(a.profiles, p)
	a.cfg.SelectedProfile = p.ID
	a.save()
	return p, nil
}

func (a *app) apiProfileUpdate(r *http.Request) (any, error) {
	var in struct {
		ID           string
		Name         *string
		Color        *string
		MemoryMB     *int  `json:"memoryMb"`
		Optimization *bool `json:"optimization"`
	}
	if err := decode(r, &in); err != nil {
		return nil, err
	}
	a.mu.Lock()
	defer a.mu.Unlock()
	p := a.profile(in.ID)
	if p == nil {
		return nil, bad("모드팩이 없습니다")
	}
	if in.Name != nil {
		name, err := cleanProfileName(*in.Name)
		if err != nil {
			return nil, bad("%v", err)
		}
		p.Name = name
	}
	if in.Color != nil && hexColor(*in.Color) {
		p.Color = *in.Color
	}
	if in.MemoryMB != nil {
		p.MemoryMB = 0
		if *in.MemoryMB > 0 {
			p.MemoryMB = clampInt(*in.MemoryMB, 1024, maxMemoryMB())
		}
	}
	if in.Optimization != nil {
		p.Optimization = *in.Optimization
	}
	a.save()
	return p, nil
}

func (a *app) apiProfileDelete(r *http.Request) (any, error) {
	var in struct{ ID string }
	if err := decode(r, &in); err != nil {
		return nil, err
	}
	a.mu.Lock()
	defer a.mu.Unlock()
	if in.ID == defaultProfileID {
		return nil, bad("기본 모드팩은 지울 수 없습니다")
	}
	if a.task.Running {
		return nil, bad("작업이 끝난 뒤에 지우세요")
	}
	p := a.profile(in.ID)
	if p == nil {
		return nil, bad("모드팩이 없습니다")
	}
	dir := p.gameDir(a.home)
	if filepath.Dir(dir) != filepath.Join(a.home, "profiles") {
		return nil, bad("잘못된 폴더")
	}
	os.RemoveAll(dir)
	var out []*Profile
	for _, x := range a.profiles {
		if x.ID != in.ID {
			out = append(out, x)
		}
	}
	a.profiles = out
	if a.cfg.SelectedProfile == in.ID {
		a.cfg.SelectedProfile = defaultProfileID
	}
	a.save()
	return map[string]bool{"ok": true}, nil
}

func (a *app) apiProfileOpen(r *http.Request) (any, error) {
	var in struct{ ID, Sub string }
	if err := decode(r, &in); err != nil {
		return nil, err
	}
	a.mu.Lock()
	p := a.profile(in.ID)
	a.mu.Unlock()
	dir := a.home
	if p != nil {
		dir = p.gameDir(a.home)
		switch in.Sub {
		case "mods", "resourcepacks", "screenshots", "saves", "logs":
			dir = filepath.Join(dir, in.Sub)
		}
	}
	os.MkdirAll(dir, 0o755)
	return map[string]bool{"ok": true}, openFolder(dir)
}

func openFolder(dir string) error {
	switch runtime.GOOS {
	case "windows":
		return exec.Command("explorer", dir).Start()
	case "darwin":
		return exec.Command("open", dir).Start()
	}
	return exec.Command("xdg-open", dir).Start()
}

func (a *app) apiContentAdd(r *http.Request) (any, error) {
	var in struct{ Profile, ProjectID, Kind, Title string }
	if err := decode(r, &in); err != nil {
		return nil, err
	}
	if !modrinthKinds[in.Kind] {
		return nil, bad("알 수 없는 종류")
	}
	if in.Kind == "modpack" {
		return map[string]bool{"ok": true}, a.begin("modpack", in.Title, func() error {
			info("모드팩 %s 설치 중…", in.Title)
			p, err := installModpack(a.home, in.ProjectID, a.build)
			if err != nil {
				return err
			}
			p.Created = time.Now()
			if err := syncProfile(a.home, p); err != nil {
				return err
			}
			a.mu.Lock()
			a.profiles = append(a.profiles, p)
			a.cfg.SelectedProfile = p.ID
			a.save()
			a.mu.Unlock()
			ok("%s 설치 완료 (파일 %d개)", p.Name, len(p.PackFiles))
			return nil
		})
	}
	a.mu.Lock()
	p := a.profile(in.Profile)
	a.mu.Unlock()
	if p == nil {
		return nil, bad("모드팩을 선택하세요")
	}
	return map[string]bool{"ok": true}, a.begin("content", in.Title, func() error {
		a.mu.Lock()
		snapshot := *p
		snapshot.Content = append([]Content(nil), p.Content...)
		a.mu.Unlock()
		list, err := resolveContent(&snapshot, in.ProjectID, in.Kind, a.build.Minecraft)
		if err != nil {
			return err
		}
		if err := downloadContent(a.home, p, list); err != nil {
			return err
		}
		a.mu.Lock()
		p.Content = append(p.Content, list...)
		a.save()
		a.mu.Unlock()
		if len(list) > 1 {
			ok("%s 추가됨 (+ 필요한 모드 %d개)", list[0].Title, len(list)-1)
		} else {
			ok("%s 추가됨", list[0].Title)
		}
		return nil
	})
}

func (a *app) apiContentToggle(r *http.Request) (any, error) {
	var in struct {
		Profile, ProjectID string
		Enabled            bool
	}
	if err := decode(r, &in); err != nil {
		return nil, err
	}
	a.mu.Lock()
	defer a.mu.Unlock()
	p := a.profile(in.Profile)
	if p == nil {
		return nil, bad("모드팩이 없습니다")
	}
	for i := range p.Content {
		c := &p.Content[i]
		if c.ProjectID != in.ProjectID {
			continue
		}
		c.Enabled = in.Enabled
		path := filepath.Join(p.gameDir(a.home), c.dir(), c.Filename)
		if c.Kind == "mod" {
			if in.Enabled {
				os.Rename(path+".disabled", path)
			} else {
				os.Rename(path, path+".disabled")
			}
		} else if in.Enabled {
			c.Applied = false // switched on again at the next launch
		} else {
			editResourcePacks(p.gameDir(a.home), nil, []string{"file/" + c.Filename})
		}
	}
	a.save()
	return p, nil
}

func (a *app) apiContentRemove(r *http.Request) (any, error) {
	var in struct{ Profile, ProjectID string }
	if err := decode(r, &in); err != nil {
		return nil, err
	}
	a.mu.Lock()
	defer a.mu.Unlock()
	p := a.profile(in.Profile)
	if p == nil {
		return nil, bad("모드팩이 없습니다")
	}
	var keep []Content
	for _, c := range p.Content {
		if c.ProjectID != in.ProjectID {
			keep = append(keep, c)
			continue
		}
		path := filepath.Join(p.gameDir(a.home), c.dir(), c.Filename)
		os.Remove(path)
		os.Remove(path + ".disabled")
		if c.Kind == "resourcepack" {
			editResourcePacks(p.gameDir(a.home), nil, []string{"file/" + c.Filename})
		}
	}
	p.Content = keep
	a.save()
	return p, nil
}

func (a *app) apiSearch(r *http.Request) (any, error) {
	q := r.URL.Query()
	offset, _ := strconv.Atoi(q.Get("offset"))
	hits, total, err := modrinthSearch(q.Get("kind"), q.Get("q"), q.Get("sort"), offset, a.build.Minecraft)
	if err != nil {
		return nil, apiError{http.StatusBadGateway, "Modrinth에 연결할 수 없습니다: " + err.Error()}
	}
	if hits == nil {
		hits = []ModrinthHit{}
	}
	return map[string]any{"hits": hits, "total": total}, nil
}

func (a *app) apiAccountOffline(r *http.Request) (any, error) {
	var in struct{ Name string }
	if err := decode(r, &in); err != nil {
		return nil, err
	}
	if !validOfflineName(in.Name) {
		return nil, bad("이름은 영문/숫자/_ 3~16자여야 합니다")
	}
	a.mu.Lock()
	defer a.mu.Unlock()
	a.cfg.OfflineName = in.Name
	a.cfg.SelectedAccount = "offline:" + in.Name
	a.save()
	return map[string]bool{"ok": true}, nil
}

func (a *app) apiAccountRemove(r *http.Request) (any, error) {
	var in struct{ Key string }
	if err := decode(r, &in); err != nil {
		return nil, err
	}
	kind, id, _ := strings.Cut(in.Key, ":")
	a.mu.Lock()
	defer a.mu.Unlock()
	switch kind {
	case "ms":
		removeMSAccount(a.home, id)
	case "offline":
		a.cfg.OfflineName = ""
	default:
		return nil, bad("다른 런처의 계정은 그 런처에서 로그아웃하세요")
	}
	if a.cfg.SelectedAccount == in.Key {
		a.cfg.SelectedAccount = ""
	}
	a.save()
	return map[string]bool{"ok": true}, nil
}

// ---------------------------------------------------------------- Microsoft sign-in pages

func (a *app) redirectURI() string { return fmt.Sprintf("http://localhost:%d", a.port) }

func (a *app) authStart(w http.ResponseWriter, r *http.Request) {
	if r.URL.Query().Get("t") != a.token {
		http.Error(w, "forbidden", http.StatusForbidden)
		return
	}
	a.mu.Lock()
	cfg := a.cfg
	a.mu.Unlock()
	u, err := msLoginURL(cfg, a.redirectURI())
	if err != nil {
		authPage(w, false, err.Error())
		return
	}
	http.Redirect(w, r, u, http.StatusFound)
}

func (a *app) authCallback(w http.ResponseWriter, r *http.Request) {
	q := r.URL.Query()
	if e := q.Get("error"); e != "" {
		msg := q.Get("error_description")
		if e == "access_denied" {
			msg = "로그인을 취소했습니다"
		}
		authPage(w, false, firstLine(msg))
		return
	}
	a.mu.Lock()
	cfg := a.cfg
	a.mu.Unlock()
	acc, err := msFinishLogin(a.home, cfg, q.Get("state"), q.Get("code"))
	if err != nil {
		authPage(w, false, err.Error())
		return
	}
	a.mu.Lock()
	a.cfg.SelectedAccount = "ms:" + acc.UUID
	a.save()
	a.mu.Unlock()
	authPage(w, true, acc.Name)
}

func authPage(w http.ResponseWriter, success bool, msg string) {
	title, sub := "로그인 완료", msg+" 계정으로 로그인했습니다. 이 창은 곧 닫힙니다."
	if !success {
		title, sub = "로그인 실패", msg
	}
	w.Header().Set("Content-Type", "text/html; charset=utf-8")
	fmt.Fprintf(w, `<!DOCTYPE html><html lang="ko"><meta charset="utf-8"><title>bambam</title>
<style>body{margin:0;height:100vh;display:grid;place-items:center;background:#0d0c1a;color:#f5f3ff;
font-family:"Pretendard","Segoe UI","Malgun Gothic",sans-serif}div{text-align:center;max-width:420px;padding:24px}
h1{font-size:22px;margin:0 0 10px;color:%s}p{color:#9c98c0;line-height:1.6;margin:0}</style>
<div><h1>%s</h1><p>%s</p></div><script>%s</script></html>`,
		map[bool]string{true: "#a77bff", false: "#ff6b8b"}[success], htmlEscape(title), htmlEscape(sub),
		map[bool]string{true: "setTimeout(()=>window.close(),1600)", false: ""}[success])
}

func htmlEscape(s string) string {
	return strings.NewReplacer("&", "&amp;", "<", "&lt;", ">", "&gt;", `"`, "&quot;").Replace(s)
}

func clampInt(v, lo, hi int) int {
	if v < lo {
		return lo
	}
	if v > hi {
		return hi
	}
	return v
}

// ---------------------------------------------------------------- .mrpack import

const maxPackBytes = 512 << 20

// importPack installs a .mrpack file as a new modpack in the background.
func (a *app) importPack(raw []byte) error {
	return a.begin("modpack", "모드팩 가져오기", func() error {
		p := &Profile{ID: newProfileID(), Optimization: true, Created: time.Now()}
		info(".mrpack 읽는 중… (%.1f MB)", float64(len(raw))/(1<<20))
		if err := applyMrpack(a.home, p, raw, a.build); err != nil {
			os.RemoveAll(p.gameDir(a.home))
			return err
		}
		p.Color = profileColors[len(p.Name)%len(profileColors)]
		info("%s: 파일 %d개 받는 중…", p.Name, len(p.PackFiles))
		if err := syncProfile(a.home, p); err != nil {
			os.RemoveAll(p.gameDir(a.home))
			return err
		}
		a.mu.Lock()
		a.profiles = append(a.profiles, p)
		a.cfg.SelectedProfile = p.ID
		a.save()
		a.mu.Unlock()
		ok("%s 추가됨 (파일 %d개)", p.Name, len(p.PackFiles))
		return nil
	})
}

func (a *app) apiPackImport(r *http.Request) (any, error) {
	if r.Method != http.MethodPost {
		return nil, apiError{http.StatusMethodNotAllowed, "POST only"}
	}
	raw, err := io.ReadAll(http.MaxBytesReader(nil, r.Body, maxPackBytes))
	if err != nil {
		return nil, bad("파일이 너무 크거나 읽을 수 없습니다")
	}
	if len(raw) < 4 || string(raw[:2]) != "PK" {
		return nil, bad(".mrpack 파일이 아닙니다")
	}
	return map[string]bool{"ok": true}, a.importPack(raw)
}

// sendPack hands a .mrpack to a launcher that is already open.
func sendPack(l lockInfo, path string) {
	raw, err := os.ReadFile(path)
	if err != nil || len(raw) > maxPackBytes {
		return
	}
	req, _ := http.NewRequest(http.MethodPost, fmt.Sprintf("http://127.0.0.1:%d/api/modpack/import", l.Port), bytes.NewReader(raw))
	req.Header.Set("X-Bambam-Token", l.Token)
	if resp, err := (&http.Client{Timeout: time.Minute}).Do(req); err == nil {
		resp.Body.Close()
	}
}
