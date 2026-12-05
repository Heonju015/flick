#!/usr/bin/env bash
# Builds the client jar with Gradle, embeds it, and cross-compiles the launcher.
#   launcher/build.sh            -> launcher/dist/bambam-<version>.exe (+ linux binary)
#   SKIP_GRADLE=1 launcher/build.sh  reuse build/libs from an earlier Gradle build
set -euo pipefail
cd "$(dirname "$0")/.."

prop() { grep "^$1=" gradle.properties | cut -d= -f2 | tr -d '[:space:]'; }
VERSION="${VERSION:-$(prop mod_version)}"
[ -z "${SKIP_GRADLE:-}" ] && ./gradlew build --no-daemon -Pmod_version="$VERSION"

JAR="build/libs/bimbimbambam-$VERSION.jar"
[ -f "$JAR" ] || { echo "missing $JAR" >&2; exit 1; }
rm -f launcher/client/*.jar
cp "$JAR" launcher/client/
cat > launcher/client/info.json <<JSON
{
  "version": "$VERSION",
  "minecraft": "$(prop minecraft_version)",
  "fabricLoader": "$(prop loader_version)",
  "fabricApi": "$(prop fabric_version)",
  "clientJar": "$(basename "$JAR")"
}
JSON

# The launcher window uses the same font as the client.
cp src/main/resources/assets/bimbimbambam/font/pretendard-medium.ttf launcher/web/

cd launcher
mkdir -p dist
# Microsoft sign-in needs an Azure app ID approved for the Minecraft API (see msauth.go).
LDFLAGS="-s -w -X main.msClientID=${BAMBAM_MS_CLIENT_ID:-}"
go vet ./...
go test ./...
GOOS=windows GOARCH=amd64 CGO_ENABLED=0 go build -trimpath -ldflags "$LDFLAGS -H windowsgui" -o "dist/bambam-$VERSION.exe" .
GOOS=linux GOARCH=amd64 CGO_ENABLED=0 go build -trimpath -ldflags "$LDFLAGS" -o "dist/bambam-$VERSION-linux" .
ls -la dist
