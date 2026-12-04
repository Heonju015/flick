// bambam launcher: installs Minecraft with the bambam visual client and starts it.
//
// Everything goes into its own folder (%APPDATA%\.bambam), never the player's .minecraft:
// Mojang's Java runtime, the game, Fabric, the embedded client and optional performance mods.
// The Minecraft session is reused from a launcher the player is already logged in to.
package main

import (
	"bufio"
	"errors"
	"flag"
	"fmt"
	"os"
	"os/exec"
	"path/filepath"
	"strconv"
	"strings"
	"time"
)

func main() {
	setupConsole()
	code := run()
	pauseOnExit()
	os.Exit(code)
}

func run() int {
	offline := flag.String("offline", "", "offline mode with this name (singleplayer only)")
	noOpt := flag.Bool("no-opt", false, "skip the performance mods this time")
	dryRun := flag.Bool("dry-run", false, "install everything, print the command, don't start")
	wait := flag.Bool("wait", false, "stay until the game exits")
	flag.Parse()

	build, clientJar, err := loadBuildInfo()
	if err != nil {
		fail("%v", err)
		return 1
	}
	banner(build.Version)

	home := launcherHome()
	if err := os.MkdirAll(home, 0o755); err != nil {
		fail("설치 폴더를 만들 수 없습니다: %v", err)
		return 1
	}
	cfg := loadConfig(home)
	if _, err := os.Stat(configPath(home)); err != nil {
		saveConfig(home, cfg) // write defaults so the player can find and edit them
	}
	if *noOpt {
		cfg.Optimization = false
	}
	info("설치 폴더: %s", home)

	acc, ok := chooseAccount(home, &cfg, *offline)
	if !ok {
		return 1
	}

	gameDir := filepath.Join(home, "game")
	firstRunOptions(gameDir)
	inst, javaExe, opt, err := install(home, gameDir, build, clientJar, cfg.Optimization)
	if err != nil {
		fail("설치 실패: %v", err)
		return 1
	}

	args := buildCommand(home, gameDir, inst, acc, cfg, build.Version)
	if *dryRun {
		fmt.Println(javaExe + " " + redact(args, acc.Token))
		return 0
	}

	for attempt := 0; ; attempt++ {
		crashed, err := start(home, gameDir, javaExe, args, *wait)
		if err != nil {
			fail("게임을 시작하지 못했습니다: %v", err)
			return 1
		}
		if !crashed {
			return 0
		}
		// A performance mod that does not get along with this game version is the usual cause.
		if attempt == 0 && len(opt) > 0 {
			warn("게임이 바로 종료됐습니다. 최적화 모드(%s)를 빼고 다시 시도합니다.", strings.Join(opt, ", "))
			cfg.Optimization = false
			saveConfig(home, cfg)
			if _, _, opt, err = install(home, gameDir, build, clientJar, false); err != nil {
				fail("설치 실패: %v", err)
				return 1
			}
			continue
		}
		fail("게임이 오류로 종료됐습니다. 로그: %s", filepath.Join(gameDir, "logs", "latest.log"))
		return 1
	}
}

func install(home, gameDir string, build BuildInfo, clientJar []byte, optimization bool) (*Install, string, []string, error) {
	info("마인크래프트 %s + Fabric %s 준비 중…", build.Minecraft, build.FabricLoader)
	inst, err := resolveGame(home, build.Minecraft, build.FabricLoader)
	if err != nil {
		return nil, "", nil, err
	}
	if err := downloadAll("게임 파일", inst.Downloads); err != nil {
		return nil, "", nil, err
	}
	assets, err := assetDownloads(home, &inst.Version)
	if err != nil {
		return nil, "", nil, fmt.Errorf("리소스 목록: %w", err)
	}
	if err := downloadAll("리소스", assets); err != nil {
		return nil, "", nil, err
	}
	javaExe, err := ensureJava(home, inst.Version.JavaVersion.Component)
	if err != nil {
		return nil, "", nil, err
	}
	opt, err := installMods(gameDir, build, clientJar, optimization)
	if err != nil {
		return nil, "", nil, fmt.Errorf("모드: %w", err)
	}
	if len(opt) > 0 {
		ok("bambam 클라이언트 v%s + 최적화(%s)", build.Version, strings.Join(opt, ", "))
	} else {
		ok("bambam 클라이언트 v%s", build.Version)
	}
	return inst, javaExe, opt, nil
}

// chooseAccount picks the Minecraft session: a logged-in launcher account, else offline.
func chooseAccount(home string, cfg *Config, offline string) (Account, bool) {
	if offline != "" {
		if !validOfflineName(offline) {
			fail("오프라인 이름은 영문/숫자/_ 3~16자여야 합니다")
			return Account{}, false
		}
		warn("오프라인 모드: 싱글플레이만 가능합니다")
		return offlineAccount(offline), true
	}

	info("로그인된 런처 계정 찾는 중…")
	var usable []Account
	expired := 0
	names := map[string]bool{}
	for _, a := range findAccounts() {
		if names[a.Name] {
			continue
		}
		switch checkToken(a) {
		case tokenValid, tokenUnknown:
			usable = append(usable, a)
			names[a.Name] = true
		case tokenExpired:
			expired++
		}
	}

	if len(usable) > 0 {
		pick := 0
		for i, a := range usable {
			if a.Name == cfg.Account {
				pick = i
			}
		}
		if len(usable) > 1 && cfg.Account == "" {
			for i, a := range usable {
				fmt.Printf("    %d) %s %s(%s)%s\n", i+1, a.Name, cDim, a.Source, cReset)
			}
			if n, err := strconv.Atoi(prompt("계정 번호 [1]: ")); err == nil && n >= 1 && n <= len(usable) {
				pick = n - 1
			}
		}
		acc := usable[pick]
		if cfg.Account != acc.Name {
			cfg.Account = acc.Name
			saveConfig(home, *cfg)
		}
		ok("계정: %s %s(%s)%s", acc.Name, cDim, acc.Source, cReset)
		return acc, true
	}

	if expired > 0 {
		warn("로그인 정보가 만료됐습니다. 공식 런처나 Prism Launcher를 한 번 열어 갱신한 뒤 다시 실행하세요.")
	} else {
		warn("로그인된 런처 계정이 없습니다 (공식 런처 / Prism Launcher).")
	}
	name := cfg.OfflineName
	if a := prompt("오프라인(싱글플레이 전용)으로 할까요? 이름 입력 [%s] (빈칸=종료): ", name); a != "" {
		name = a
	} else if name == "" {
		return Account{}, false
	}
	if !validOfflineName(name) {
		fail("이름은 영문/숫자/_ 3~16자여야 합니다")
		return Account{}, false
	}
	cfg.OfflineName = name
	saveConfig(home, *cfg)
	return offlineAccount(name), true
}

// start runs the game. Unless wait is set it returns once the game has been up for a while;
// crashed reports an early non-zero exit.
func start(home, gameDir, javaExe string, args []string, wait bool) (crashed bool, err error) {
	logPath := filepath.Join(home, "game-output.log")
	logFile, err := os.Create(logPath)
	if err != nil {
		return false, err
	}
	defer logFile.Close()

	cmd := exec.Command(javaExe, args...)
	cmd.Dir = gameDir
	cmd.Stdout = logFile
	cmd.Stderr = logFile
	detach(cmd)
	if err := cmd.Start(); err != nil {
		return false, err
	}
	ok("게임 시작! %s(메뉴: P · 줌: C)%s", cDim, cReset)

	done := make(chan error, 1)
	go func() { done <- cmd.Wait() }()
	var timeout <-chan time.Time
	if !wait {
		timeout = time.After(60 * time.Second)
	}
	select {
	case err := <-done:
		var exit *exec.ExitError
		if err == nil || !errors.As(err, &exit) {
			if err != nil {
				return false, err
			}
			info("게임이 종료됐습니다")
			return false, nil
		}
		fail("게임이 코드 %d로 종료됨. 마지막 로그:", exit.ExitCode())
		printTail(logPath, 15)
		return true, nil
	case <-timeout:
		ok("게임이 실행 중입니다. 이 창은 닫아도 됩니다.")
		cmd.Process.Release()
		return false, nil
	}
}

// firstRunOptions skips vanilla's first-launch accessibility screen and starts in Korean.
// Only on a fresh install: after that options.txt is the player's.
func firstRunOptions(gameDir string) {
	p := filepath.Join(gameDir, "options.txt")
	if _, err := os.Stat(p); err == nil {
		return
	}
	os.MkdirAll(gameDir, 0o755)
	os.WriteFile(p, []byte("onboardAccessibility:false\nlang:ko_kr\n"), 0o644)
}

func printTail(path string, n int) {
	f, err := os.Open(path)
	if err != nil {
		return
	}
	defer f.Close()
	var lines []string
	sc := bufio.NewScanner(f)
	sc.Buffer(make([]byte, 64*1024), 1024*1024)
	for sc.Scan() {
		lines = append(lines, sc.Text())
		if len(lines) > n {
			lines = lines[1:]
		}
	}
	for _, l := range lines {
		fmt.Printf("    %s%s%s\n", cDim, l, cReset)
	}
}
