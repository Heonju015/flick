package main

import (
	"crypto/md5"
	"encoding/hex"
	"encoding/json"
	"net/http"
	"os"
	"path/filepath"
	"runtime"
	"sort"
	"strings"
	"time"
)

// Account is a Minecraft session the game can start with.
// The token never leaves this machine except to Mojang's own servers.
type Account struct {
	Name    string
	UUID    string // without dashes
	Token   string
	XUID    string
	Source  string // where it was imported from
	Expires time.Time
	Offline bool
}

func (a Account) UserType() string {
	if a.Offline {
		return "legacy"
	}
	return "msa"
}

// accountSources lists the files of launchers that keep a logged-in Minecraft session.
func accountSources() []struct{ name, path, format string } {
	home, _ := os.UserHomeDir()
	var mc, prism, local string
	switch runtime.GOOS {
	case "windows":
		appdata := os.Getenv("APPDATA")
		local = os.Getenv("LOCALAPPDATA")
		mc = filepath.Join(appdata, ".minecraft")
		prism = filepath.Join(appdata, "PrismLauncher")
	case "darwin":
		mc = filepath.Join(home, "Library", "Application Support", "minecraft")
		prism = filepath.Join(home, "Library", "Application Support", "PrismLauncher")
	default:
		mc = filepath.Join(home, ".minecraft")
		prism = filepath.Join(home, ".local", "share", "PrismLauncher")
	}
	out := []struct{ name, path, format string }{
		{"공식 런처", filepath.Join(mc, "launcher_accounts_microsoft_store.json"), "official"},
		{"공식 런처", filepath.Join(mc, "launcher_accounts.json"), "official"},
		{"Prism Launcher", filepath.Join(prism, "accounts.json"), "prism"},
	}
	if local != "" {
		// The Xbox app / Microsoft Store edition of the official launcher.
		store := filepath.Join(local, "Packages", "Microsoft.4297127D64EC6_8wekyb3d8bbwe", "LocalCache", "Roaming", ".minecraft")
		out = append(out,
			struct{ name, path, format string }{"공식 런처 (Xbox 앱)", filepath.Join(store, "launcher_accounts_microsoft_store.json"), "official"},
			struct{ name, path, format string }{"공식 런처 (Xbox 앱)", filepath.Join(store, "launcher_accounts.json"), "official"})
	}
	return out
}

// findAccounts reads every known launcher's account file. Accounts without a usable
// token (logged out, or a launcher that encrypts its tokens) are skipped.
func findAccounts() []Account {
	var out []Account
	seen := map[string]bool{}
	for _, src := range accountSources() {
		raw, err := os.ReadFile(src.path)
		if err != nil {
			continue
		}
		var found []Account
		switch src.format {
		case "official":
			found = parseOfficial(raw)
		case "prism":
			found = parsePrism(raw)
		}
		for _, a := range found {
			a.Source = src.name
			key := a.UUID + a.Token
			if a.Token == "" || a.UUID == "" || seen[key] {
				continue
			}
			seen[key] = true
			out = append(out, a)
		}
	}
	// Launchers that keep accounts in a database rather than a JSON file.
	for _, a := range modrinthAccounts() {
		key := a.UUID + a.Token
		if a.Token == "" || a.UUID == "" || seen[key] {
			continue
		}
		seen[key] = true
		out = append(out, a)
	}
	// Freshest token first.
	sort.SliceStable(out, func(i, j int) bool { return out[i].Expires.After(out[j].Expires) })
	return out
}

// modrinthDBs lists the Modrinth App account databases to try. Modrinth keeps
// logged-in sessions in app.db (table minecraft_users), beside its settings.
// The settings dir is dirs::data_dir()/<app id>, overridable by THESEUS_CONFIG_DIR.
func modrinthDBs() []string {
	var bases []string
	if env := os.Getenv("THESEUS_CONFIG_DIR"); env != "" {
		bases = append(bases, env)
	}
	home, _ := os.UserHomeDir()
	var dataDir string
	switch runtime.GOOS {
	case "windows":
		dataDir = os.Getenv("APPDATA") // dirs::data_dir() -> Roaming
	case "darwin":
		dataDir = filepath.Join(home, "Library", "Application Support")
	default:
		if x := os.Getenv("XDG_DATA_HOME"); x != "" {
			dataDir = x
		} else {
			dataDir = filepath.Join(home, ".local", "share")
		}
	}
	if dataDir != "" {
		// The exact app-id folder is set by the app shell; try the known names.
		for _, id := range []string{"com.modrinth.ModrinthApp", "ModrinthApp", "com.modrinth.theseus"} { // unverified: folder name
			bases = append(bases, filepath.Join(dataDir, id))
		}
	}
	var out []string
	for _, b := range bases {
		out = append(out, filepath.Join(b, "app.db"))
	}
	return out
}

// modrinthAccounts reads logged-in sessions from the Modrinth App database.
func modrinthAccounts() []Account {
	for _, path := range modrinthDBs() {
		if _, err := os.Stat(path); err != nil {
			continue
		}
		db, err := openSQLite(path)
		if err != nil {
			continue
		}
		root, err := db.sqliteFindTable("minecraft_users")
		if err != nil {
			continue
		}
		rows, err := db.readTable(root)
		if err != nil {
			continue
		}
		// Columns: uuid, active, username, access_token, refresh_token, expires.
		var out []Account
		for _, r := range rows {
			if len(r) < 6 {
				continue
			}
			uuid, _ := r[0].(string)
			name, _ := r[2].(string)
			token, _ := r[3].(string)
			var exp time.Time
			if secs, ok := r[5].(int64); ok && secs > 0 {
				exp = time.Unix(secs, 0)
			}
			if uuid == "" || token == "" {
				continue
			}
			out = append(out, Account{Name: name, UUID: strings.ReplaceAll(uuid, "-", ""),
				Token: token, Expires: exp, Source: "Modrinth"})
		}
		if len(out) > 0 {
			return out
		}
	}
	return nil
}

func parseOfficial(raw []byte) []Account {
	var f struct {
		Accounts map[string]struct {
			AccessToken          string `json:"accessToken"`
			AccessTokenExpiresAt string `json:"accessTokenExpiresAt"`
			MinecraftProfile     struct {
				ID   string `json:"id"`
				Name string `json:"name"`
			} `json:"minecraftProfile"`
		} `json:"accounts"`
	}
	if json.Unmarshal(raw, &f) != nil {
		return nil
	}
	var out []Account
	for _, a := range f.Accounts {
		exp, _ := time.Parse(time.RFC3339Nano, a.AccessTokenExpiresAt)
		out = append(out, Account{Name: a.MinecraftProfile.Name, UUID: strings.ReplaceAll(a.MinecraftProfile.ID, "-", ""),
			Token: a.AccessToken, Expires: exp})
	}
	return out
}

func parsePrism(raw []byte) []Account {
	var f struct {
		Accounts []struct {
			Type    string `json:"type"`
			Profile struct {
				ID   string `json:"id"`
				Name string `json:"name"`
			} `json:"profile"`
			Ygg struct {
				Token string `json:"token"`
				Iat   int64  `json:"iat"`
				Exp   int64  `json:"exp"`
			} `json:"ygg"`
		} `json:"accounts"`
	}
	if json.Unmarshal(raw, &f) != nil {
		return nil
	}
	var out []Account
	for _, a := range f.Accounts {
		if a.Type != "" && a.Type != "MSA" {
			continue
		}
		var exp time.Time
		switch {
		case a.Ygg.Exp > 0:
			exp = time.Unix(a.Ygg.Exp, 0)
		case a.Ygg.Iat > 0:
			exp = time.Unix(a.Ygg.Iat, 0).Add(24 * time.Hour) // Minecraft tokens last a day
		}
		out = append(out, Account{Name: a.Profile.Name, UUID: strings.ReplaceAll(a.Profile.ID, "-", ""),
			Token: a.Ygg.Token, Expires: exp})
	}
	return out
}

type tokenState int

const (
	tokenValid tokenState = iota
	tokenExpired
	tokenUnknown // Mojang unreachable: try anyway
)

// checkToken asks Mojang whether the session still works.
func checkToken(a Account) tokenState {
	resp, err := get("https://api.minecraftservices.com/minecraft/profile",
		map[string]string{"Authorization": "Bearer " + a.Token})
	if err != nil {
		if !a.Expires.IsZero() && time.Now().After(a.Expires) {
			return tokenExpired
		}
		return tokenUnknown
	}
	resp.Body.Close()
	switch resp.StatusCode {
	case http.StatusOK:
		return tokenValid
	case http.StatusUnauthorized, http.StatusForbidden:
		return tokenExpired
	}
	return tokenUnknown
}

// offlineAccount is the vanilla offline-mode identity: same UUID the server would derive.
func offlineAccount(name string) Account {
	sum := md5.Sum([]byte("OfflinePlayer:" + name))
	sum[6] = sum[6]&0x0f | 0x30
	sum[8] = sum[8]&0x3f | 0x80
	return Account{Name: name, UUID: hex.EncodeToString(sum[:]), Token: "0", Offline: true, Source: "오프라인"}
}

func validOfflineName(n string) bool {
	if len(n) < 3 || len(n) > 16 {
		return false
	}
	for _, r := range n {
		if !(r == '_' || r >= '0' && r <= '9' || r >= 'a' && r <= 'z' || r >= 'A' && r <= 'Z') {
			return false
		}
	}
	return true
}
