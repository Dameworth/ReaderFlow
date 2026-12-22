# Project Guidelines

## Versioning (Mandatory)

- **Always follow `VERSIONING.md`.**
- **`version.properties`** at the project root is the single source of truth for `versionName` (must match `MAJOR.MINOR.PATCH`, e.g., `versionName=1.5.1`).
- `app/build.gradle.kts` automatically applies `version.properties` over `android.defaultConfig.versionName` so external build-number bumps (e.g. `"11.0"`) never overwrite the semantic version or break builds.
- `versionCode` in `app/build.gradle.kts` increments monotonically by `1` per build and must never be decreased.
- Whenever shipping a change that bumps the app version:
  1. Update `versionName` in `version.properties` (`MAJOR` for breaking/major overhauls, `MINOR` for new features/formats, `PATCH` for fixes/polish/small enhancements).
  2. Add the matching release note at the top of `AppVersionInfo.releaseHistory` in `app/src/main/java/com/example/model/AppVersionInfo.kt`.
  3. Do not remove or bypass `version.properties` loading, the `verifySemanticVersion` Gradle task, or the semantic version checks in `FlowReaderUnitTest.kt`.
