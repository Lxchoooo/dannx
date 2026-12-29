# Roadmap

English | [Español](ROADMAP.es.md)

DannX is a small, privacy-first wallpaper app. This is a priority list, not a
promise of dates. Items move when they are tested and when there is time to
maintain them.

## Status legend

- **Done**: implemented in the repository.
- **Next**: the current focus.
- **Planned**: accepted, but not started.
- **Exploring**: needs a design decision first.

## 2.0.0

- [x] **Visually similar wallpapers** on the detail screen by perceptual
      hash, labelled "Similar" and topped up by tags or category.
- [x] **Widget redesign**: expressive silhouettes, real preview at
      placement, reconfigurable from the launcher, and the rendered
      image kept under the home-screen size budget.
- [x] **Update announcements** on launch on every screen, plus a
      background check every 12 hours with a postponable notification.
- [x] **Theme follows an applied wallpaper** from DannX to the home
      screen immediately, and the editor blur on a native Rust core.
- [x] Changelog, release notes and the `main` version fallback prepared
      for `v2.0.0`.
- [x] **Expressive motion pass**: spring shared flight, tab spring and
      scale, card corner morph, semantic haptics, and swipe navigation
      on the detail photo.
- [x] **Literary welcome**: random classic-quote pool per install with a
      long-press author reveal, plus a notification-permission page
      inside the setup.
- [x] **Home greeting**: rotating quote under the title by time of day,
      always on.
- [x] **New DX logo**: flat Material Expressive monogram (indigo with an
      amber Sol bevel) for adaptive/legacy/monochrome themed icons,
      splash and About.

## 1.9.7

- [x] **Expressive colour tray** under the search bar, shared edge fade
      on the category row, and a dominant-colour pill on the detail.
- [x] **Automatic rotation** by a periodic worker.
- [x] **Portable JSON backup** without session tokens.
- [x] **Widget source per instance** at placement time.
- [x] Theme following external wallpaper changes live.
- [x] Tag and publish `v1.9.7`.

## 1.9.0

- [x] **Update banner on launch**, with Download, Later and a shortcut to
      Settings, plus a setting to turn it off.
- [x] Offline cache fixes for archived wallpapers and pagination after a
      cached start.
- [x] Tag and publish `v1.9.0`.

## 1.8.0

- [x] **Lock screen preview** on the detail screen, with the time, the date and
      generic shortcuts, respecting Lite mode.
- [x] **Related wallpapers** by category and tags, capped at five and with
      navigation that replaces the current entry.
- [x] **Macrobenchmark module** with startup and scroll measurements, plus a
      first reference measurement.
- [x] Fixes for feed pagination, the download User-Agent and the Storage bucket
      in the migrations.
- [x] Tag and publish `v1.8.0`.

## 1.7.0

- [x] **Tag filters on Home**, with a single spelling for tags written in
      different case and a selection that survives navigation.
- [x] Stability and maintenance on the server and in the app.
- [x] Tag and publish `v1.7.0`.

## 1.6.0

- [x] **In-app updater** that checks the latest release, downloads the APK and
      opens the Android installer.
- [x] **Feed pagination and incremental cache**: 30 wallpapers per page,
      server-side search and filters, and a 400-wallpaper offline cache.
- [x] **Surprise me** button for a random wallpaper from the current filter.
- [x] **Accessibility pass**: TalkBack labels and states, larger touch targets
      and better large-font behaviour.
- [x] Release notes read from an English file under `docs/releases/`.
- [x] Green CI run for the release branch.
- [x] Tag and publish `v1.6.0`.

## 1.5.0

- [x] Full English translation and progressive blur in the editor.
- [x] About screen, privacy link in Settings and public project links.
- [x] Feed cache capped at 400 wallpapers and 100 collections.
- [x] CodeQL, dependency review, wrapper validation, checksums and build
      provenance attestations.
- [x] Atomic bulk actions with backend RPCs.
- [x] Trash with restore, permanent delete and automatic 30-day purge.
- [x] Home preview in the Studio content editor.
- [x] Tag and publish `v1.5.0`.

## Next

- [x] **Baseline profile and Macrobenchmark** to improve startup and scrolling
      on low-end devices.
  - [x] `:benchmark` module with startup and feed-scroll benchmarks, and a
        manual CI job that runs them on an emulator.
  - [x] First measurement: 757 ms median cold startup on the API 34 emulator,
        kept as the reference row in
        [`benchmarking.md`](../designs/benchmarking.md).
  - [x] Generate the profile against a non-minified variant and replace the
        handwritten `app/src/main/baseline-prof.txt`: cold startup went from
        973 ms to 729 ms on the same emulator
        ([`benchmarking.md`](../designs/benchmarking.md)).
- [x] **Internal audit**: navigation, state, accessibility and security fixes
      across feed, rotation, widget, backups and sharing.

## Product

- [x] **Web admin panel** for managing wallpapers without using the app
      (shipped as the private `dannx-admin` companion repository).
- [ ] **Signed release distributed outside GitHub**, with checksum and
      attestation verification.
- [x] **Daily wallpaper widget** on the home screen.
- [x] **Automatic rotation**: change the wallpaper every few hours on its
      own.
- [x] **More languages**, starting with Portuguese and French.

## Quality and CI

- [x] R8 mapping published as a CI artifact.
- [x] Instrumented tests for applying a wallpaper and for the favourites
      selection.
- [x] Instrumented tests for downloading, saving to the gallery, and
  applying from the editor.
- [x] Screenshot tests with Roborazzi: onboarding, About, decoy and states in
      the 4 languages and light/dark. They are excluded from the regular unit
      tests (they are the slowest) and only run with `-Pscreenshots`; the
      goldens are regenerated on demand with the `Record screenshots`
      workflow.
- [x] `actionlint` checks for workflows and `shellcheck` for scripts.
- [x] `zizmor` checks for GitHub Actions.
- [x] Release notes generated from a versioned English file.

## Backend and security

- [x] RLS tests that prove anonymous users cannot write.
- [x] Storage policies and cleanup of orphaned images from the trash.
- [x] Rate limiting: no write limiter (only the admin can write) and
      `statement_timeout` plus `pg_stat_statements` measurement.
- [x] Backend setup guide updated
      ([`docs/backend/README.md`](../backend/README.md)).
- [x] Secret scanning, push protection and private vulnerability reporting
      enabled in the GitHub settings.
- [x] Restrict the allowed GitHub Actions to GitHub-owned and verified
      creators, plus the two third parties in use.

## Not planned

- Analytics, advertising or tracking SDKs.
- Public registration on the backend.
- Putting the service key in the app or repository.

## How to help

Open an [issue](https://github.com/Lxchoooo/dannx/issues) with the idea or bug.
Read [CONTRIBUTING.md](../../CONTRIBUTING.md) before sending a pull request, and report
security issues through [SECURITY.md](../../SECURITY.md).
