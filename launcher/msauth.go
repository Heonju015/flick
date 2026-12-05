package main

import (
	"bytes"
	"crypto/rand"
	"crypto/sha256"
	"encoding/base64"
	"encoding/json"
	"errors"
	"fmt"
	"io"
	"net/http"
	"net/url"
	"os"
	"path/filepath"
	"strings"
	"sync"
	"time"
)

// Microsoft sign-in (OAuth 2.0 authorization code + PKCE, then Xbox Live -> XSTS -> Minecraft).
//
// It needs an Azure app registration ("Personal Microsoft accounts", public client, redirect URI
// http://localhost) that Mojang has allowed to use the Minecraft API. Its client ID is baked in at
// build time (BAMBAM_MS_CLIENT_ID) or set as "msClientId" in bambam.json.
var msClientID = ""

const (
	msAuthorizeURL = "https://login.microsoftonline.com/consumers/oauth2/v2.0/authorize"
	msTokenURL     = "https://login.microsoftonline.com/consumers/oauth2/v2.0/token"
	msScope        = "XboxLive.signin offline_access"
)

func clientID(cfg Config) string {
	if cfg.MSClientID != "" {
		return cfg.MSClientID
	}
	return msClientID
}

// MSAccount is a stored Microsoft sign-in. Tokens are encrypted for the current Windows user.
type MSAccount struct {
	UUID    string    `json:"uuid"`
	Name    string    `json:"name"`
	XUID    string    `json:"xuid,omitempty"`
	Refresh string    `json:"refresh"`
	Token   string    `json:"token"`
	Expires time.Time `json:"expires"`
}

var msMu sync.Mutex

func msAccountsPath(home string) string { return filepath.Join(home, "accounts.json") }

func loadMSAccounts(home string) []MSAccount {
	var list []MSAccount
	if raw, err := os.ReadFile(msAccountsPath(home)); err == nil {
		json.Unmarshal(raw, &list)
	}
	return list
}

func saveMSAccounts(home string, list []MSAccount) error {
	raw, _ := json.MarshalIndent(list, "", "  ")
	return os.WriteFile(msAccountsPath(home), append(raw, '\n'), 0o600)
}

func seal(s string) string {
	b, err := protect([]byte(s))
	if err != nil {
		return ""
	}
	return base64.StdEncoding.EncodeToString(b)
}

func unseal(s string) string {
	raw, err := base64.StdEncoding.DecodeString(s)
	if err != nil {
		return ""
	}
	b, err := unprotect(raw)
	if err != nil {
		return ""
	}
	return string(b)
}

func storeMSAccount(home string, a MSAccount) error {
	msMu.Lock()
	defer msMu.Unlock()
	list := loadMSAccounts(home)
	for i := range list {
		if list[i].UUID == a.UUID {
			list[i] = a
			return saveMSAccounts(home, list)
		}
	}
	return saveMSAccounts(home, append(list, a))
}

func removeMSAccount(home, uuid string) error {
	msMu.Lock()
	defer msMu.Unlock()
	var out []MSAccount
	for _, a := range loadMSAccounts(home) {
		if a.UUID != uuid {
			out = append(out, a)
		}
	}
	return saveMSAccounts(home, out)
}

// ---------------------------------------------------------------- PKCE login

type pendingLogin struct {
	verifier string
	redirect string
	created  time.Time
}

var (
	pendingMu sync.Mutex
	pending   = map[string]pendingLogin{}
)

func randomToken(n int) string {
	b := make([]byte, n)
	rand.Read(b)
	return base64.RawURLEncoding.EncodeToString(b)
}

// msLoginURL starts a sign-in and returns the Microsoft page to open.
func msLoginURL(cfg Config, redirect string) (string, error) {
	id := clientID(cfg)
	if id == "" {
		return "", errNoClientID
	}
	state, verifier := randomToken(18), randomToken(48)
	sum := sha256.Sum256([]byte(verifier))
	pendingMu.Lock()
	for k, p := range pending {
		if time.Since(p.created) > 15*time.Minute {
			delete(pending, k)
		}
	}
	pending[state] = pendingLogin{verifier: verifier, redirect: redirect, created: time.Now()}
	pendingMu.Unlock()
	q := url.Values{}
	q.Set("client_id", id)
	q.Set("response_type", "code")
	q.Set("redirect_uri", redirect)
	q.Set("scope", msScope)
	q.Set("state", state)
	q.Set("code_challenge", base64.RawURLEncoding.EncodeToString(sum[:]))
	q.Set("code_challenge_method", "S256")
	q.Set("prompt", "select_account")
	return msAuthorizeURL + "?" + q.Encode(), nil
}

var errNoClientID = errors.New("Microsoft 로그인용 앱 ID(msClientId)가 설정되지 않았습니다")

// msFinishLogin trades the code from the redirect for a Minecraft session and stores it.
func msFinishLogin(home string, cfg Config, state, code string) (MSAccount, error) {
	pendingMu.Lock()
	p, ok := pending[state]
	delete(pending, state)
	pendingMu.Unlock()
	if !ok {
		return MSAccount{}, errors.New("로그인 요청이 만료됐습니다. 다시 시도하세요")
	}
	form := url.Values{}
	form.Set("client_id", clientID(cfg))
	form.Set("grant_type", "authorization_code")
	form.Set("code", code)
	form.Set("redirect_uri", p.redirect)
	form.Set("code_verifier", p.verifier)
	form.Set("scope", msScope)
	acc, err := msChain(form)
	if err != nil {
		return MSAccount{}, err
	}
	return acc, storeMSAccount(home, acc)
}

// msSession returns a usable game session for a stored account, refreshing it when needed.
func msSession(home string, cfg Config, a MSAccount) (Account, error) {
	if tok := unseal(a.Token); tok != "" && time.Until(a.Expires) > 10*time.Minute {
		return Account{Name: a.Name, UUID: a.UUID, Token: tok, XUID: a.XUID, Source: "Microsoft", Expires: a.Expires}, nil
	}
	refresh := unseal(a.Refresh)
	if refresh == "" || clientID(cfg) == "" {
		return Account{}, errors.New("다시 로그인해야 합니다")
	}
	form := url.Values{}
	form.Set("client_id", clientID(cfg))
	form.Set("grant_type", "refresh_token")
	form.Set("refresh_token", refresh)
	form.Set("scope", msScope)
	fresh, err := msChain(form)
	if err != nil {
		return Account{}, fmt.Errorf("로그인 갱신 실패 (다시 로그인하세요): %w", err)
	}
	storeMSAccount(home, fresh)
	return Account{Name: fresh.Name, UUID: fresh.UUID, Token: unseal(fresh.Token), XUID: fresh.XUID,
		Source: "Microsoft", Expires: fresh.Expires}, nil
}

// msChain: Microsoft token -> Xbox Live -> XSTS -> Minecraft token -> profile.
func msChain(form url.Values) (MSAccount, error) {
	var ms struct {
		AccessToken  string `json:"access_token"`
		RefreshToken string `json:"refresh_token"`
		Error        string `json:"error"`
		Description  string `json:"error_description"`
	}
	if err := postForm(msTokenURL, form, &ms); err != nil && ms.Error == "" {
		return MSAccount{}, fmt.Errorf("Microsoft: %w", err)
	}
	if ms.AccessToken == "" {
		return MSAccount{}, fmt.Errorf("Microsoft: %s %s", ms.Error, firstLine(ms.Description))
	}

	var xbl struct {
		Token         string `json:"Token"`
		DisplayClaims struct {
			Xui []struct {
				Uhs string `json:"uhs"`
			} `json:"xui"`
		} `json:"DisplayClaims"`
	}
	if err := postJSON("https://user.auth.xboxlive.com/user/authenticate", map[string]any{
		"Properties":   map[string]any{"AuthMethod": "RPS", "SiteName": "user.auth.xboxlive.com", "RpsTicket": "d=" + ms.AccessToken},
		"RelyingParty": "http://auth.xboxlive.com", "TokenType": "JWT",
	}, nil, &xbl); err != nil || len(xbl.DisplayClaims.Xui) == 0 {
		return MSAccount{}, fmt.Errorf("Xbox Live 로그인 실패: %v", err)
	}

	var xsts struct {
		Token         string `json:"Token"`
		XErr          int64  `json:"XErr"`
		DisplayClaims struct {
			Xui []struct {
				Uhs string `json:"uhs"`
				Xid string `json:"xid"`
			} `json:"xui"`
		} `json:"DisplayClaims"`
	}
	err := postJSON("https://xsts.auth.xboxlive.com/xsts/authorize", map[string]any{
		"Properties":   map[string]any{"SandboxId": "RETAIL", "UserTokens": []string{xbl.Token}},
		"RelyingParty": "rp://api.minecraftservices.com/", "TokenType": "JWT",
	}, nil, &xsts)
	switch xsts.XErr {
	case 2148916233:
		return MSAccount{}, errors.New("이 Microsoft 계정에 Xbox 프로필이 없습니다. minecraft.net에서 먼저 프로필을 만드세요")
	case 2148916235:
		return MSAccount{}, errors.New("이 지역에서는 Xbox Live를 쓸 수 없습니다")
	case 2148916236, 2148916237, 2148916238:
		return MSAccount{}, errors.New("청소년 계정은 보호자가 Microsoft 가족 설정에서 허용해야 합니다")
	}
	if err != nil || xsts.Token == "" || len(xsts.DisplayClaims.Xui) == 0 {
		return MSAccount{}, fmt.Errorf("XSTS 로그인 실패: %v", err)
	}
	uhs := xsts.DisplayClaims.Xui[0].Uhs

	var mc struct {
		AccessToken string `json:"access_token"`
		ExpiresIn   int64  `json:"expires_in"`
	}
	if err := postJSON("https://api.minecraftservices.com/authentication/login_with_xbox",
		map[string]any{"identityToken": "XBL3.0 x=" + uhs + ";" + xsts.Token}, nil, &mc); err != nil || mc.AccessToken == "" {
		if err != nil && strings.Contains(err.Error(), "403") {
			return MSAccount{}, errors.New("이 앱 ID는 아직 Minecraft API 사용 승인을 받지 않았습니다 (Mojang 신청 필요)")
		}
		return MSAccount{}, fmt.Errorf("Minecraft 로그인 실패: %v", err)
	}

	var prof struct {
		ID   string `json:"id"`
		Name string `json:"name"`
	}
	resp, err := get("https://api.minecraftservices.com/minecraft/profile", map[string]string{"Authorization": "Bearer " + mc.AccessToken})
	if err != nil {
		return MSAccount{}, err
	}
	defer resp.Body.Close()
	if resp.StatusCode == http.StatusNotFound {
		return MSAccount{}, errors.New("이 계정은 마인크래프트 자바 에디션을 갖고 있지 않습니다")
	}
	if resp.StatusCode != http.StatusOK || json.NewDecoder(resp.Body).Decode(&prof) != nil || prof.ID == "" {
		return MSAccount{}, fmt.Errorf("프로필을 불러오지 못했습니다 (HTTP %d)", resp.StatusCode)
	}
	return MSAccount{UUID: strings.ReplaceAll(prof.ID, "-", ""), Name: prof.Name, XUID: xsts.DisplayClaims.Xui[0].Xid,
		Refresh: seal(ms.RefreshToken), Token: seal(mc.AccessToken),
		Expires: time.Now().Add(time.Duration(mc.ExpiresIn) * time.Second)}, nil
}

func firstLine(s string) string {
	if i := strings.IndexAny(s, "\r\n"); i >= 0 {
		return s[:i]
	}
	return s
}

func postForm(u string, form url.Values, out any) error {
	req, _ := http.NewRequest(http.MethodPost, u, strings.NewReader(form.Encode()))
	req.Header.Set("Content-Type", "application/x-www-form-urlencoded")
	return doJSON(req, out)
}

func postJSON(u string, body any, header map[string]string, out any) error {
	raw, _ := json.Marshal(body)
	req, _ := http.NewRequest(http.MethodPost, u, bytes.NewReader(raw))
	req.Header.Set("Content-Type", "application/json")
	req.Header.Set("Accept", "application/json")
	for k, v := range header {
		req.Header.Set(k, v)
	}
	return doJSON(req, out)
}

// doJSON decodes the body into out even on an error status (error bodies carry the reason).
func doJSON(req *http.Request, out any) error {
	req.Header.Set("User-Agent", userAgent)
	resp, err := httpClient.Do(req)
	if err != nil {
		return err
	}
	defer resp.Body.Close()
	raw, _ := io.ReadAll(io.LimitReader(resp.Body, 1<<20))
	if len(raw) > 0 {
		json.Unmarshal(raw, out)
	}
	if resp.StatusCode/100 != 2 {
		return fmt.Errorf("HTTP %d", resp.StatusCode)
	}
	return nil
}

// validClientID: an Azure application (client) ID is a GUID.
func validClientID(s string) bool {
	if len(s) != 36 {
		return false
	}
	for i, r := range s {
		if i == 8 || i == 13 || i == 18 || i == 23 {
			if r != '-' {
				return false
			}
		} else if !(r >= '0' && r <= '9' || r >= 'a' && r <= 'f' || r >= 'A' && r <= 'F') {
			return false
		}
	}
	return true
}
