# SoraReader Native - Parity Checklist

Status: **in progress**. Honest parity tracker for this Kotlin+Compose Material 3 rebuild. **Not 100% parity** with the legacy RN app.

## Core
- [x] Native Android project (Kotlin, Compose, Material 3, Gradle Kotlin DSL)
- [x] Room schema: novels/chapters/categories/novel_categories/repositories/reading_history
- [~] Room migration safety: `exportSchema = false`; explicit migrations 2→3 (plugin_manifests), 3→4 (endpointsJson), and 4→5 (repositories manifestUrl/endpointsJson); future schema changes still require migrations and must not destructively delete data
- [x] DataStore settings foundation
- [x] Navigation suite: Library/Updates/History/Browse/More
- [~] Source system - demo + cached HTTPS JSON catalogs + persisted manifest registry with enable/disable/delete; supports both complete-payload JSON and typed declarative HTTPS endpoints (`browse`/`search`/`novel`/`chapters`/`content` with `{q}`/`{page}`/`{url}`); no JS plugin runtime parity
- [~] Repository management - add/delete UI with HTTPS-only validation and per-repository manifest URL/endpoints; remote fetch/install parity incomplete
- [~] Cloudflare/Turnstile handling: challenge responses are surfaced for manual HTTPS browser verification; legacy JS plugin/CDP automation is not ported

## Library / Browse / Novel
- [x] Library list/search/empty state
- [x] Add to library from browse
- [x] Novel detail refresh/fetch, library toggle, chapter list
- [x] Download unread chapters action (WorkManager MVP)
- [x] Category assignment dialog + persistence
- [~] Categories screen basic; no advanced library category UX parity
- [ ] Advanced filters/sort/display/global search/migration parity

## Reader
- [x] Native Compose reader with local content cache, progress/history save, and manual challenge fallback
- [ ] WebView JS/CSS bridge parity, page/scroll gestures
- [ ] TTS/translation/AI parity
- [ ] Custom reader themes/CSS/JS, volume/S-Pen, auto-scroll parity

## Downloads / Storage / Backup
- [~] WorkManager download manager/worker + Downloads screen with unique work tags, process-recreated queue observation, cancellation, exponential retry, and atomic cache writes (no FGS/parallel/Tor/proxy/notification parity)
- [~] Data extraction rules (API 31+) exclude the Room DB and DataStore prefs from cloud backup/device transfer; other data still eligible; no legacy `fullBackupContent` rules for API 26–30
- [~] Versioned JSON backup with SAF export/import, validation, transactional library replacement, repositories, and settings. Cross-store Room/DataStore rollback is not atomic (no ZIP/Drive/self-host parity)
- [ ] SAF/shared storage migration parity
- [ ] EPUB/PDF import/export parity
- [ ] Backup local ZIP/Drive/self-host parity

## Settings / More
- [x] Basic settings
- [x] Repositories, Downloads, Categories, Statistics, About screens
- [ ] Full settings parity, task queue detail, update checker, stats parity depth

## Build / CI
- [x] Release signing configured: Gradle reads `KEYSTORE_FILE`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD` and fails fast with `GradleException` when a release task lacks them; debug builds stay unsigned-by-release-key
- [x] CI workflow (`.github/workflows/native-android-build.yml`) decodes/verifies the keystore, runs unit tests, and builds signed release; no local release APK has been produced here
- [x] Version is sourced from the standalone root `gradle.properties`; `versionCode` includes `CI_BUILD_NUMBER` when present, safe fallback otherwise

## Verification
- [x] Kotlin static brace sanity check (local node script)
- [x] JVM unit tests for URL/helpers and challenge detection: SourceUrlHelpersTest, SourceVerificationTest (CI runs them)
- [x] CI unit-test step configured: `:app:testDebugUnitTest` (not executed locally — no Android SDK)
- [ ] `./gradlew :app:assembleDebug` (requires Android SDK/JDK)
- [ ] Unit/instrumented tests run locally or in this session
- [ ] Signed release APK built and install-verified
