# Security

English | [Español](docs/i18n/SECURITY.es.md)

## Reporting a vulnerability

If you find a security issue (data leaks, unauthorized access, etc.), **do not
open a public issue**. Report it privately through
[GitHub Security Advisories](https://github.com/Lxchoooo/dannx/security/advisories/new)
and include:

- The app version and phone model.
- The steps to reproduce it.
- The impact: which data or features are exposed.

You will get a response as soon as possible while the report is investigated and
a fix is prepared.

## Scope

- The DannX app and the builds published in Releases.

Out of scope: issues in third-party services, the Android system, or other apps.

## Practices already in place

- The backend service key is never used in the app or in the repository.
- Database writes are restricted by server rules to the maintainer's account;
  the app only reads public catalogue data with the public anon key.
- The release signing key lives as a GitHub secret, not in the repository.
- Public registration on the backend is disabled. The app does not create
  accounts, sign in or write to the server; collections edited in the app stay
  on the device.
- The schema and policies live in `docs/migraciones/`. The migration workflow
  verifies that `collections.is_public` exists, that RLS is enabled on
  collections and items, and that the policies use that column.
- `main` rejects deletions and force-pushes; pull requests require the `lint`
  and `tests` checks (with a bypass for the admin role). Actions are pinned to
  SHA and the repository enforces SHA pinning.
- There are no write deploy keys; pushes use GitHub tokens.
- Legacy session preferences left by versions before 2.0.2 are deleted on
  startup and excluded from device backups.
- The release APK does not include debug logs.
- CI runs dependency review and Gradle wrapper validation, and CodeQL
  analyzes the Kotlin sources on `main` and weekly. Its extractor still
  rejects Kotlin 2.5.0 (github/codeql#23167), so the CodeQL runner alone
  builds with a supported Kotlin while the app keeps the catalog version;
  the job is green again (verified 2026-12-25). Releases publish a
  SHA-256 checksum and a build provenance attestation.

The full checklist, including the GitHub settings that are applied outside the
repository, lives in
[`docs/designs/security-hardening.md`](docs/designs/security-hardening.md).
