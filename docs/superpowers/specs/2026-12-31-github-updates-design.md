# GitHub Updates Design

**Date:** 2026-12-31  
**Status:** approved

## Intent

Allow Book's Story fork users to discover, download and install new releases
published on `https://github.com/mesheni/book-story-fork/releases` from inside
the app, while preserving all existing library data, reading positions, notes,
bookmarks, settings and statistics.

## Goals

- Check the latest stable GitHub release (`releases/latest`) for a newer
  semantic version than `BuildConfig.VERSION_NAME`.
- Show the release notes and an update action in About.
- Download the matching `.apk` asset, verify its SHA-256 when GitHub provides a
  `digest`, and verify the downloaded APK identity before installation.
- Install strictly as an in-place Android update: same package name, higher
  `versionCode`, and the same signing certificate as the installed app. Never
  ask the user to uninstall or clear data.
- Fall back to the GitHub release page if the update cannot be downloaded,
  verified or installed automatically.
- Check silently at app startup at most once per 24 hours; manual checks are
  always allowed. Failures stay silent on startup and are visible on manual
  check.

## Non-goals

- Auto-updates without system installer confirmation.
- Beta/nightly channels or per-ABI asset selection.
- Background notifications for available updates.
- Changing the existing Room database or backup format.

## Constraints

- Android must confirm installation in the system package installer. The app
  must never invoke uninstall or clear app data.
- The release APK must have package `ua.acclorite.book_story`, a version code
  greater than the installed one, and the same signing certificate. Debug or
  `release-debug` builds have different application IDs and must show a clear
  message instead of offering an incompatible in-place install.
- API calls use HTTPS to GitHub with a `User-Agent`; no new dependencies.
- New UI strings go in `values/strings.xml` and `values-ru/strings.xml`.
- The update check timestamp is device-local and excluded from backups.

## Approaches considered

1. **Check + open GitHub page in browser** — simplest and permission-free, but
   requires the user to find and download the APK manually. Rejected for the
   primary path because the approved design includes in-app download/install.
2. **Download and install APK in place** — chosen. Add `INTERNET` and
   `REQUEST_INSTALL_PACKAGES`, download to app cache, validate hash and APK
   identity, launch the system installer with a `FileProvider` URI, and keep
   the GitHub page as fallback.
3. **PackageInstaller session API with silent update** — still requires user
   confirmation for non-system apps and adds complexity; rejected in favor of
   the standard installer intent.

## Design

- **Release client** (`GitHubReleaseClient`) fetches
  `https://api.github.com/repos/mesheni/book-story-fork/releases/latest` with
  `HttpURLConnection`, parses JSON with `kotlinx.serialization`, ignores
  drafts/prereleases and selects the first uploaded `.apk` asset. It exposes
  pure parsing/version helpers for tests.
- **Versioning**: parse tags like `v1.9.2`; compare numeric `major.minor.patch`
  against `BuildConfig.VERSION_NAME`.
- **UpdateManager** (Hilt singleton) serializes checks, stores in-memory status
  (`Idle`, `Checking`, `UpToDate`, `Available`, `Failed`), throttles automatic
  checks with the `update_last_check_millis` preference, and is invoked from
  `Application.onCreate` after settings initialization.
- **Downloader** writes to `cacheDir/apk-update/BookStory-<tag>.apk`, reports
  progress, verifies `sha256` when supplied, and cleans temp files.
- **APK validation**: read installed and downloaded package identities
  (`packageName`, `longVersionCode`, signer SHA-256 set) and require exact
  package/signer match plus a strictly higher version code. Invalid APK is
  deleted and never passed to the installer.
- **About UI**: a "Check for updates" row shows status and opens a dialog with
  release notes and actions: download and install, open on GitHub, retry or
  later. Downloads show progress. Install checks the unknown-sources permission
  and opens the corresponding system settings screen if needed, then launches
  the system installer via `FileProvider` (`cache/apk-update/`).
- **Data preservation**: normal Android in-place installation keeps all app
  data. Because the app validates package identity, version code and signing
  certificate first, it never lures users into an incompatible install that
  would force uninstalling and losing data.
