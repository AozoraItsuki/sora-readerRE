# SoraReader Native

This directory is the root of the new standalone SoraReader Native Android
repository. It is intentionally copied from the current native Android
implementation, including the current UI and challenge-handling changes.

The legacy SoraReader app remains reference-only. This repository is not a
drop-in replacement yet: full feature and behavior parity is phased, and the
honest status is tracked in [`PARITY.md`](PARITY.md).

## Build policy

Official Gradle builds and unit tests run in GitHub Actions only. Do not rely
on local APK builds for this migration. The workflow runs from this repository
root and supports `debug` and signed `release` builds. Release builds require
the four configured signing secrets: `KEYSTORE_B64`, `KEYSTORE_PASSWORD`,
`KEY_ALIAS`, and `KEY_PASSWORD`.

Cloudflare/Turnstile challenges are **manual-verification only**. The native
app stops at a challenge and lets the user verify through the original HTTPS
page; it does not bypass the challenge, automate it, or transfer verification
cookies.

The source/plugin pass adds a persisted JSON-manifest registry with stable
identity, install, enable/disable, delete, and refresh actions. Remote JSON
sources support two declarative contracts:
1. Complete-payload JSON at the manifest URL: `{ "id", "name", "novels": [...] }`
   (legacy adapter).
2. Typed HTTPS endpoints in the manifest: `browse`/`search`/`novel`/
   `chapters`/`content` templates with `{q}`, `{page}`, `{url}` placeholders.
   Relative endpoints resolve against the manifest HTTPS base, responses are
   bounded, and Cloudflare challenges stop for manual verification.

Legacy JavaScript plugins are deliberately not executed; `customJS` and
`customCSS` remain unsupported. Downloads use unique WorkManager jobs,
process-recreated queue observation, cancellation tags, exponential retry,
and atomic temporary-file replacement.

The standalone version is kept in root `gradle.properties` as
`appVersionName`; it does not depend on the legacy monorepo's `package.json`.

## Local entrypoints (documentation only)

The following are the CI entrypoints and are not run as part of this copy:

```bash
./gradlew :app:testDebugUnitTest
./gradlew :app:assembleDebug
```

See [`PARITY.md`](PARITY.md) for the inherited implementation notes and
current parity checklist; the Gradle project itself is at this repo's root.
