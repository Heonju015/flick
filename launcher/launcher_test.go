package main

import (
	"encoding/json"
	"runtime"
	"testing"
	"time"
)

func TestOfflineUUIDMatchesVanilla(t *testing.T) {
	// UUID.nameUUIDFromBytes("OfflinePlayer:Notch")
	if got := offlineAccount("Notch").UUID; got != "b50ad385829d3141a2167e7d7539ba7f" {
		t.Fatalf("got %s", got)
	}
}

func TestMavenPath(t *testing.T) {
	cases := map[string]string{
		"net.fabricmc:fabric-loader:0.20.1":     "net/fabricmc/fabric-loader/0.20.1/fabric-loader-0.20.1.jar",
		"org.lwjgl:lwjgl:3.3.3:natives-windows": "org/lwjgl/lwjgl/3.3.3/lwjgl-3.3.3-natives-windows.jar",
		"org.ow2.asm:asm:9.8":                   "org/ow2/asm/asm/9.8/asm-9.8.jar",
	}
	for in, want := range cases {
		if got := mavenPath(in); got != want {
			t.Errorf("%s: got %s", in, got)
		}
	}
	if libraryKey("org.ow2.asm:asm:9.8") != libraryKey("org.ow2.asm:asm:9.6") {
		t.Error("versions must share a key")
	}
	if libraryKey("org.lwjgl:lwjgl:3.3.3") == libraryKey("org.lwjgl:lwjgl:3.3.3:natives-linux") {
		t.Error("classifiers must not share a key")
	}
}

func TestRules(t *testing.T) {
	if !allowed(nil) {
		t.Error("no rules = allowed")
	}
	other := "windows"
	if mojangOS() == "windows" {
		other = "linux"
	}
	if allowed([]Rule{{Action: "allow", OS: &RuleOS{Name: other}}}) {
		t.Error("other OS must be disallowed")
	}
	if !allowed([]Rule{{Action: "allow", OS: &RuleOS{Name: mojangOS()}}}) {
		t.Error("this OS must be allowed")
	}
	if allowed([]Rule{{Action: "allow"}, {Action: "disallow", OS: &RuleOS{Name: mojangOS()}}}) {
		t.Error("later disallow wins")
	}
	if allowed([]Rule{{Action: "allow", Features: map[string]bool{"is_demo_user": true}}}) {
		t.Error("features are off")
	}
	if runtime.GOARCH != "386" && allowed([]Rule{{Action: "allow", OS: &RuleOS{Arch: "x86"}}}) {
		t.Error("x86-only rule")
	}
}

func TestArgumentJSON(t *testing.T) {
	var args []Argument
	raw := `["--username", {"rules":[{"action":"allow","features":{"is_demo_user":true}}],"value":"--demo"},
	         {"rules":[{"action":"allow","os":{"name":"osx"}}],"value":["-XstartOnFirstThread","-x"]}]`
	if err := json.Unmarshal([]byte(raw), &args); err != nil {
		t.Fatal(err)
	}
	if len(args) != 3 || args[0].Values[0] != "--username" || args[1].Values[0] != "--demo" || len(args[2].Values) != 2 {
		t.Fatalf("%+v", args)
	}
}

func TestParseAccounts(t *testing.T) {
	official := `{"accounts":{"abc":{"accessToken":"tok1","accessTokenExpiresAt":"2030-01-02T03:04:05.000000Z",
		"minecraftProfile":{"id":"0123456789abcdef0123456789abcdef","name":"Steve"},"username":"x@example.com"}},
		"activeAccountLocalId":"abc"}`
	got := parseOfficial([]byte(official))
	if len(got) != 1 || got[0].Name != "Steve" || got[0].Token != "tok1" || got[0].Expires.Year() != 2030 {
		t.Fatalf("%+v", got)
	}

	prism := `{"accounts":[{"type":"MSA","profile":{"id":"0123456789abcdef0123456789abcdef","name":"Alex"},
		"ygg":{"token":"tok2","iat":1700000000}},{"type":"Offline","profile":{"name":"x"}}],"formatVersion":3}`
	got = parsePrism([]byte(prism))
	if len(got) != 1 || got[0].Name != "Alex" || got[0].Token != "tok2" ||
		!got[0].Expires.Equal(time.Unix(1700000000, 0).Add(24*time.Hour)) {
		t.Fatalf("%+v", got)
	}
}

func TestOfflineName(t *testing.T) {
	for _, n := range []string{"Steve", "a_b_9"} {
		if !validOfflineName(n) {
			t.Error(n)
		}
	}
	for _, n := range []string{"ab", "한글이름", "has space", "seventeen_chars_x"} {
		if validOfflineName(n) {
			t.Error(n)
		}
	}
}
