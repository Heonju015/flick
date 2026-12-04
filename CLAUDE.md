# bambam

Visual / QoL Minecraft client shipped as a Windows launcher exe (Lunar / Badlion style).

- `src/` — the client: Fabric 1.21.11 mod (yarn mappings), `./gradlew build` (Java 21). Visual and QoL only; no combat modules.
- `launcher/` — Go launcher (`launcher/build.sh` builds the jar, embeds it, cross-compiles `dist/bambam-<version>.exe`).
  It installs Mojang's Java, Minecraft, Fabric, Fabric API, the embedded client and optional performance mods into
  `%APPDATA%\.bambam`, reuses the session of an already logged-in launcher (official / Prism), or offline mode.

## Versioning and releases

- Every change bumps the patch version in `gradle.properties` (`mod_version`): 1.0.1 → 1.0.2 → 1.0.3 …
- Pushing runs `.github/workflows/release.yml`, which builds, tests and publishes GitHub Release `v<mod_version>` with the exe attached.
- Keep `release/` holding only the latest exe (`release/bambam-<mod_version>.exe`).
