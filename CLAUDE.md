# bimbimbambam

Fabric 1.21.11 client mod (yarn mappings). Build: `./gradlew build` (Java 21).

## Versioning and releases

- Every change bumps the patch version in `gradle.properties` (`mod_version`): 1.0.1 → 1.0.2 → 1.0.3 …
- Pushing runs `.github/workflows/release.yml`, which builds, tests and publishes GitHub Release `v<mod_version>` with the jar attached.
- Keep `release/` holding only the latest jar (`release/bimbimbambam-<mod_version>.jar`).
