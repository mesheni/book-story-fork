# GitHub Updates Implementation Plan

> **For agentic workers:** Execute inline with TDD. Steps use checkbox syntax.

**Goal:** Add in-app GitHub release checking, verified APK download and safe in-place installation that preserves all user data.

**Architecture:** Pure helpers in `data/update/UpdateModels.kt` own version comparison, release JSON parsing, digest verification and APK identity validation. `GitHubReleaseClient`, `UpdateDownloader` and `UpdateApkInspector` handle network, cache download and Android package metadata. `UpdateManager` (Hilt singleton) exposes status and download outcome to About UI; `Application` triggers a throttled startup check.

**Spec:** `docs/superpowers/specs/2026-12-31-github-updates-design.md`

**Constraints:** Same package + signing cert + higher versionCode; never uninstall/clear data; fallback GitHub page; new strings in en/ru.

---

### Task 1: Pure update model and validation helpers

**Files:**
- Create: `app/src/main/java/ua/acclorite/book_story/data/update/UpdateModels.kt`
- Test: `app/src/test/java/ua/acclorite/book_story/data/update/UpdateModelsTest.kt`

**Interfaces:**
- `data class AppVersion(major, minor, patch) : Comparable<AppVersion>`
- `parseAppVersion(raw: String?): AppVersion?`
- `parseSha256Digest(raw: String?): String?`
- `isUpdateCheckDue(lastCheckMillis: Long, nowMillis: Long, intervalMillis: Long = 24h): Boolean`
- `data class UpdateAsset(name, downloadUrl, size, sha256)`
- `data class UpdateRelease(tag, version, name, notes, htmlUrl, asset)`
- `parseReleaseJson(json: String): UpdateRelease?`
- `selectApkAsset(assets, version): UpdateAsset?`
- `computeSha256Hex(file: File): String` / `verifyFileSha256(file, expectedHex): Boolean`
- `data class UpdateApkIdentity(packageName, versionCode, signerSha256: Set<String>)`
- `enum class UpdateApkInvalidReason { PACKAGE_MISMATCH, VERSION_NOT_NEWER, SIGNER_MISMATCH, UNREADABLE }`
- `sealed interface UpdateApkValidation { Valid; Invalid(reason) }`
- `validateUpdateApk(downloaded, installed): UpdateApkValidation`

- [ ] Write failing tests for versions/tags, 24h throttle, digest parsing, GitHub JSON with multiple assets/digest, SHA-256, identity rules.
- [ ] Run tests RED; implement helpers; run GREEN.
- [ ] Commit.

### Task 2: GitHub client, downloader and APK inspector

**Files:**
- Create: `data/update/GitHubReleaseClient.kt`, `UpdateDownloader.kt`, `UpdateApkInspector.kt`, `UpdateManager.kt`
- Modify: `data/settings/SettingsManager.kt` (`updateLastCheckMillis`), `data/backup/BackupSnapshotReader.kt` (exclude timestamp), `Application.kt` (startup check), `AndroidManifest.xml` (`INTERNET`, `REQUEST_INSTALL_PACKAGES`), `res/xml/statistics_file_paths.xml` (`apk-update/`).
- Tests: `UpdateDownloader`/manager pure helpers already covered; add download SHA failure test where feasible.

**Interfaces:**
- `GitHubReleaseClient.fetchLatest(): Result<UpdateRelease>` via HTTPS API `repos/mesheni/book-story-fork/releases/latest`.
- `UpdateDownloader.download(url, destination, expectedSize, expectedSha256, onProgress)` follows redirects, streams, verifies hash.
- `UpdateApkInspector`: installed/archive identity, `canRequestPackageInstalls()`, `contentUri(file)`.
- `UpdateManager.status: StateFlow<UpdateStatus>`; `check(force)`, `checkIfDue()`, `download(release, onProgress): UpdateDownloadOutcome` (Ready/Invalid/HashMismatch/Failed), `canInstallPackages()`, `installerUri(file)`.
- `UpdateStatus`: Idle, Checking, UpToDate, Available(release), Failed.

- [ ] Implement and compile; run unit tests.
- [ ] Commit.

### Task 3: About update UI, events, effects and strings

**Files:**
- Create: `presentation/about/AboutState.kt`, `ui/about/AboutUpdateDialog.kt`
- Modify: `presentation/about/AboutModel.kt`, `AboutEvent.kt`, `AboutEffect.kt`, `AboutScreen.kt`, `ui/about/AboutContent.kt`, `AboutScaffold.kt`, `AboutLayout.kt`, `AboutEffects.kt`, `core/data/LinkData.kt` (fork releases), strings en/ru.
- Tests: existing tests plus pure model tests.

**Interfaces:** events `OnCheckUpdates`, `OnShowUpdateDialog`, `OnDismissUpdateDialog`, `OnDownloadUpdate`, `OnInstallUpdate`; effects `OnShowToast`, `OnRequestInstallPermission`, `OnInstallApk`; UI status row + dialog with notes, progress, install/open GitHub/retry.

- [ ] Implement UI wiring and strings; compile/tests.
- [ ] Commit.

### Task 4: Verification and review

- [ ] Run `:app:testDebugUnitTest :app:assembleDebug`.
- [ ] Confirm update cannot erase data: validation rejects package/version/signer mismatch; tests cover.
- [ ] Review diff, fix findings, commit.
