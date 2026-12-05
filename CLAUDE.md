# bambam

Visual / QoL Minecraft client shipped as a Windows launcher exe (Lunar / Badlion style).

- `src/` — the client: Fabric 1.21.11 mod (yarn mappings), `./gradlew build` (Java 21). Visual and QoL only; no combat modules.
- `launcher/` — Go launcher (`launcher/build.sh` builds the jar, embeds it, cross-compiles `dist/bambam-<version>.exe`).
  It installs Mojang's Java, Minecraft, Fabric, Fabric API, the embedded client and optional performance mods into
  `%APPDATA%\.bambam`.
  - Launcher window: `gui.go` serves `launcher/web/` on 127.0.0.1 (per-run token) and opens it as an Edge `--app` window.
    `--cli` keeps the console mode. Test the page headless with `--no-window` and `BAMBAM_MODRINTH_API` pointing at a mock.
  - Modpacks = profiles (`profiles.go`, own game folder each); Modrinth mods / resource packs / `.mrpack` modpacks (`modrinth.go`).
  - Accounts: Microsoft sign-in (`msauth.go`, needs repo variable `BAMBAM_MS_CLIENT_ID` = Azure app approved for the
    Minecraft API, or `msClientId` in bambam.json), sessions of the official launcher / Prism, or offline.

## Versioning and releases

- Every change bumps the patch version in `gradle.properties` (`mod_version`): 1.0.1 → 1.0.2 → 1.0.3 …
- Pushing runs `.github/workflows/release.yml`, which builds, tests and publishes GitHub Release `v<mod_version>` with the exe attached.
- Keep `release/` holding only the latest exe (`release/bambam-<mod_version>.exe`).
