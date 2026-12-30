# Security hardening

Status: implemented in the repository. The GitHub settings below were checked
against the API on 2026-12-29; only the secret scanning extras are still
pending.

## In the repository

- **CodeQL** is configured to analyse `java-kotlin` with a real build
  (`assembleDebug`) on `main` and weekly (not on pull requests). Its Kotlin
  extractor still rejects Kotlin 2.5.0 (github/codeql#23167), so only the
  CodeQL runner downgrades Kotlin to a supported version in
  `gradle/libs.versions.toml`; the app build keeps the catalog version. The
  job is green again with this setup (verified on `main`, 2026-12-25).
- **Dependency review** blocks pull requests that introduce high-severity
  vulnerabilities and posts a summary in the PR.
- **Gradle wrapper validation** checks `gradle-wrapper.jar` in every job that
  runs Gradle.
- **SHA pinning**: every action is pinned to a 40-character commit SHA.
- **Least privilege**: the Android workflow starts with `contents: read`; the
  release job requests only the scopes it uses.
- **Pull requests never see the signing key**: the release keystore is only
  restored for `main`, tag builds and manual dispatches, so a PR checks out
  code that cannot read it. Debug builds use the standard debug signature in
  every environment; only release builds receive the release key.
- **Release integrity**: every tag release publishes `DannX.apk.sha256` and
  generates a build provenance attestation.
- **Private reporting**: `SECURITY.md` points to GitHub Security Advisories.
- **No account session in the app**: the legacy admin session and remote
  collection writes were removed in 2.0.2; the app ships only the public anon
  key for public reads, keeps collections on the device and clears any legacy
  session values left by older versions on startup.
- **No secrets in the repository**: signing material lives in GitHub secrets;
  the service-role key never ships in the app.

## GitHub settings

These are repository settings, not files, so they are applied once from the
GitHub UI or API. Verified with the API on 2026-12-29:

- **Secret scanning** and **push protection**: enabled, with no open alerts.
- **Private vulnerability reporting**: enabled.
- **Dependabot alerts** and **Dependabot security updates**: enabled, with no
  open alerts. Monthly dependency PRs cover Gradle, Cargo and GitHub Actions.
- **Fork pull requests**: workflows require approval for all external
  contributors before running.
- **SHA pinning**: required for every action; Actions are enabled.
- **Allowed actions**: only actions owned by GitHub or by a verified creator,
  plus two explicit patterns for the only third parties in use:
  `gradle/actions/*@*` and `reactivecircus/android-emulator-runner@*`.
- **Release immutability**: enabled; a published tag cannot be deleted or have
  its assets replaced. A tag ruleset also blocks updates and deletions of `v*`
  tags for non-admins.
- **Default `GITHUB_TOKEN`**: read-only, and workflows cannot approve pull
  requests.
- **Ruleset for `main`**: requires pull requests and the Android CI
  `lint` and `tests` jobs, blocks force-pushes and deletions, with an `always`
  bypass for the Admin role.
- **Repository hygiene**: wiki and projects disabled, automatic branch update
  and auto-merge enabled, and squash merges use the PR title with no body.

Still pending:

- **Secret scanning validity checks** and **non-provider patterns**: both
  disabled. The API accepts the request and returns the repository unchanged,
  so they look plan-gated rather than misconfigured; retry from the UI when the
  account has GitHub Secret Protection.

## Verification

```bash
# APK integrity
sha256sum -c DannX.apk.sha256
gh attestation verify DannX.apk --repo Lxchoooo/dannx

# Security alerts
gh api repos/Lxchoooo/dannx/code-scanning/alerts
gh api repos/Lxchoooo/dannx/secret-scanning/alerts
gh api repos/Lxchoooo/dannx/dependabot/alerts
```

## Notes

- CodeQL needs a real Kotlin build; `build-mode: none` does not analyse Kotlin.
- As of 2026-12-20, CodeQL's Kotlin extractor supports versions below 2.4.30,
  so the Kotlin 2.5.0 build cannot be analysed directly (the nightly bundle
  did not help either). The workflow therefore rewrites the catalog to
  Kotlin 2.4.21 in its own runner only, which keeps the job green; drop the
  rewrite when CodeQL 2.27.8 or newer ships Kotlin 2.5 support.
- Dependency review only runs on pull requests, so it does not add time to
  `main` releases.
- The attestation proves which repository, commit and workflow produced the APK;
  the checksum proves the downloaded file matches the published one. They cover
  different problems and are both kept.
