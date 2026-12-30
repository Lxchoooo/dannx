# Threat model: DannX
<!-- threat-model-format: 1 -->

## System
DannX is an open-source Android wallpaper app (Kotlin/Compose) distributed
through GitHub Releases. It reads a public catalogue and images from a Supabase
backend; the maintainer manages the catalogue outside the app through the
Supabase dashboard or trusted tooling. `docs/migraciones/` holds the database
schema and RLS policies; `.github/workflows/` builds and publishes the signed
release APK. Tests, benchmark tooling and docs do not ship.

Deployment facts: the backend is a hosted Supabase project reachable over the
internet (assumed). The app ships only the public anon key and never signs in,
holds account tokens or writes to the catalogue. Collections edited in the app
live only on the device; public collections are read-only.

## Principals
- P1 Anonymous internet user: anyone who can reach the backend or the GitHub
  releases API. Controls: HTTP requests, crafted image files, GitHub release
  metadata if a release is compromised. Trusted for: nothing.
- P2 App user (device owner): the person running the app. Controls: shared
  images (`ACTION_SEND`), backup files they import, widget/live-wallpaper
  settings, search text, URLs they open. Trusted for: their own device data.
- P3 Other apps on the device: any app that can send a share intent, bind to
  exported components, or read world-readable files. Controls: intent extras,
  image URIs, widget update broadcasts. Trusted for: nothing.
- P4 Maintainer: manages the catalogue and release pipeline outside the app.
  Trusted for: catalogue integrity and release signing.
- P5 CI/release pipeline: GitHub Actions on this repository. Controls: release
  signing key (secret), release creation, provenance attestation. Trusted for:
  producing the published APK.

## Assets
- A1 Release integrity: a tampered APK or checksum installs as an update over
  the existing app.
- A2 Catalogue integrity: wallpapers/collections that every user sees.
- A3 User's local data: favourites, local collections, settings, downloaded
  images.
- A4 Device: wallpaper service and widget run with the app's permissions;
  a flaw there executes in the app process on the user's phone.
- A5 Backend administrator credentials and the service-role key: theft gives
  catalogue write access; they are never shipped in the app or repo.

## Wanted
- W1 A non-maintainer principal writes, deletes or republishes catalogue rows
  or storage objects. Where: S1. Why: defeats the only write control.
- W2 A backend credential or legacy session token leaks through the app,
  backup, logs, intents or shared files. Where: S1, S2, S4. Why: A5 is the keys
  to the catalogue.
- W3 A malicious or tampered update APK installs, or the checksum check is
  bypassed or compared against attacker-controlled data. Where: S3. Why: A1.
- W4 A malicious image (shared, downloaded or from the catalogue) crashes or
  compromises the editor, the live-wallpaper service or the widget path.
  Where: S4, S5. Why: A4.
- W5 An exported component (activity, receiver, service) acts on attacker
  extras without validation. Where: S5. Why: P3 is untrusted by design.
- W6 A backup import restores state the importer did not intend (arbitrary
  URLs, oversized or path-traversing entries). Where: S4. Why: A3.
- W7 CI/release misconfiguration lets a pull request or a compromised workflow
  publish an unsigned or untracked release. Where: S6. Why: A1/A2.

## Not wanted

## Validation
- V1 A finding names the principal, the request/intent/file path, and the
  handler to the sink.
- V2 Unit review proves from source only; no live backend, no deployed-endpoint
  probes. Missing deployment facts become `needs_validation`.
- V3 `./gradlew lintDebug testDebugUnitTest` is the local check (CI runs it);
  parser findings name the input bytes and the size check they pass.

## Surfaces
### S1 Backend catalogue and storage (Supabase REST/Storage)
- paths: `app/src/main/java/com/dannx/walls/data/WallsApi.kt`, `docs/migraciones/*.sql`
- reached by: P1, P2
- input: query/filter parameters, row JSON, storage object names and image
  bytes; the anon key is public by design.
- invariants:
  - I1 The app has no write or auth path: it ships only the anon key and calls
    public reads. Enforced: `data/WallsApi.kt` (`WallsApi`, `getList`)
  - I2 RLS restricts row writes to the maintainer's backend account and
    exposes only public collections through the anon role. Enforced:
    `docs/migraciones/*policies*.sql`
  - I3 `collections.is_public` exists and RLS is enabled on collections/items.
    Enforced: `docs/migraciones/*` (checked by the migration workflow)
  - I4 The service-role key never appears in the app or repo. Enforced:
    `SECURITY.md`, `data/WallsApi.kt` (`anonKey`)
- sinks: SQL read via PostgREST filters, public image fetch.

### S2 Device preferences and backups
- paths: `app/src/main/java/com/dannx/walls/data/Prefs.kt`,
  `app/src/main/res/xml/data_extraction_rules.xml`, `app/src/main/res/xml/backup_rules.xml`
- reached by: P2 (device), P3 (backup extraction)
- input: local preferences, backup archives produced by the OS.
- invariants:
  - I1 Legacy session keys and the `dannx_session` preferences file are never
    read and are deleted on startup. Enforced: `data/Prefs.kt`
    `clearLegacySession`
  - I2 legacy `dannx_session.xml`, `dannx_updates.xml`, live-wallpaper files
    and crash reports are excluded from device backups; local collections are
    backed up. Enforced: `res/xml/data_extraction_rules.xml`,
    `res/xml/backup_rules.xml`
- sinks: SharedPreferences writes, backup extraction.

### S3 In-app updater (GitHub releases)
- paths: `app/src/main/java/com/dannx/walls/data/update/*.kt`
- reached by: P1 (release assets), P2 (installs)
- input: release list JSON, `DannX.apk`, `DannX.apk.sha256`, version asset.
- invariants:
  - I1 The APK's SHA-256 must match the published checksum before install is
    offered. Enforced: `data/update/GitHubUpdateRepository.kt`
    `downloadVerified`
  - I2 Only the highest non-draft/non-prerelease version is offered; a missing
    required asset is an error, never a fallback to an older release.
    Enforced: `data/update/GitHubUpdateRepository.kt` `latestRelease`
  - I3 Downloads are size-capped while streaming. Enforced:
    `data/update/GitHubUpdateRepository.kt` `MAX_APK_BYTES`
- sinks: APK download to cache, system installer intent.

### S4 User-supplied files: share intents and backup import
- paths:   `app/src/main/java/com/dannx/walls/SharedImageActivity.kt`,
  `app/src/main/java/com/dannx/walls/BackupController.kt`,
  `app/src/main/java/com/dannx/walls/data/Backup.kt`,
  `app/src/main/java/com/dannx/walls/util/WallpaperFiles.kt`
- reached by: P2, P3
- input: image URIs and bytes from other apps, backup JSON the user imports.
- invariants:
  - I1 Shared images are copied and bounded before processing; batch size is
    limited. Enforced: `SharedImageActivity` `sharedImageUris`
  - I2 Backups carry only local collections, favourites, settings and search
    text; legacy session values are never imported and are cleared at startup.
    Enforced: `data/Backup.kt`, `data/Prefs.kt`
- sinks: file copies, image decode, backup restore writes.

### S5 Exported components and wallpaper/widget processes
- paths: `app/src/main/AndroidManifest.xml`,
  `app/src/main/java/com/dannx/walls/wallpaper/*.kt`,
  `app/src/main/java/com/dannx/walls/widget/*.kt`
- reached by: P3, the launcher, the system wallpaper service
- input: intent extras, widget update broadcasts, system wallpaper lifecycle.
- invariants:
  - I1 The live-wallpaper service requires `BIND_WALLPAPER`. Enforced:
    `AndroidManifest.xml` `DannXWallpaperService`
  - I2 The FileProvider is non-exported and rooted to `shared/`/`updates/`.
    Enforced: `res/xml/file_paths.xml`
  - I3 Cleartext traffic is disabled. Enforced: `AndroidManifest.xml`
    `usesCleartextTraffic="false"`
- sinks: image decode in service/widget processes, URI grants.

### S6 CI and release pipeline
- paths: `.github/workflows/*.yml`, `app/build.gradle.kts`
- reached by: P5, P4 (tags), PR authors (untrusted code in checks)
- input: workflow triggers, secrets, tag names, build inputs.
- invariants:
  - I1 Workflows pin actions to SHA and run with least-privilege `permissions:`.
    Enforced: `.github/workflows/*.yml`
  - I2 The release signing key is a GitHub secret, never in the repo; release
    builds fail without `VERSION_CODE`. Enforced: `app/build.gradle.kts`,
    `SECURITY.md`
  - I3 `main` rejects force-pushes; PRs require `lint` and `tests` green.
    Enforced: branch ruleset (assumed: GitHub settings, see `SECURITY.md`)
- note: CodeQL is configured (`.github/workflows/codeql.yml`) and green on
  `main` (verified 2026-12-25). Its Kotlin extractor rejects Kotlin 2.5.0
  (github/codeql#23167), so only the CodeQL runner downgrades the catalog
  to a supported Kotlin during its build; the app keeps building with the
  catalog version. Re-check and drop the rewrite when CodeQL 2.27.8+
  ships Kotlin 2.5 support.
- sinks: signed APK publication, provenance attestation, rolling release.

## Global invariants
- G1 The service-role key never appears in the app, the repo, or logs.
  Enforced: `SECURITY.md` practices; check `data/WallsApi.kt` `anonKey` usage.
- G2 Release APKs ship no debug logs. Enforced: `app/build.gradle.kts` release
  build type (assumed: verify in audit).
