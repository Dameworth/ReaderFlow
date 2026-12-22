# FlowReader Versioning Guidelines

FlowReader strictly uses **Semantic Versioning** (`MAJOR.MINOR.PATCH`, matching `^\d+\.\d+\.\d+$`) for user-facing releases.

## Single Source of Truth

- **`versionName`** is stored in **`version.properties`** at the project root (e.g., `versionName=1.5.1`).
  - `app/build.gradle.kts` reads `version.properties` and overrides `android.defaultConfig.versionName` at build time so automated build-number bumps (e.g., rewriting the literal inside `defaultConfig` to `"11.0"`) never break builds or overwrite the semantic version.
- **`versionCode`** lives in `app/build.gradle.kts` and increments monotonically by `1` for every build/bundle. Never decrease it.

## Rules

1. **Never use build numbers as `versionName`.**
   - `versionCode` (Android integer) and `versionName` (semantic string) are independent.
2. **Bump `versionName` in `version.properties` based on change scope:**
   - **MAJOR** (`X.0.0`): Major architecture overhaul, breaking data/storage migration, or complete product redesign.
   - **MINOR** (`1.X.0`): New user-facing features, new screens/workflows, new file format support, or notable renames/UX additions.
   - **PATCH** (`1.5.X`): Bug fixes, visual polish, copy updates, performance tweaks, or small scoped enhancements.
3. **Keep metadata in sync on every release:**
   - Update `versionName` in `version.properties`.
   - Mirror the same `versionName` string in `app/build.gradle.kts` (optional; `version.properties` is authoritative).
   - Add a matching top entry to `AppVersionInfo.releaseHistory` in `app/src/main/java/com/example/model/AppVersionInfo.kt` (newest first, unique version string).
   - Network `User-Agent` headers and Settings UI read dynamically from `BuildConfig.VERSION_NAME` / `AppVersionInfo`, so never hardcode version numbers elsewhere.

## Automated Enforcement

- **Gradle build guard**: The `verifySemanticVersion` task in `app/build.gradle.kts` runs before `preBuild` and validates that the effective `versionName` (from `version.properties`) matches `^\d+\.\d+\.\d+$`.
- **Unit test**: `FlowReaderUnitTest` verifies that `BuildConfig.VERSION_NAME` matches `^\d+\.\d+\.\d+$`, equals `AppVersionInfo.releaseHistory.first().version`, and that all history entries are unique and valid semantic versions.
