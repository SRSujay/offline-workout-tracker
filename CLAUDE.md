# Offline Workout Tracker

Context for AI coding assistants (and humans) working on this repo. Keep it current: when a
decision changes, update this file in the same change.

## What it is

A private, offline Android app for logging a muscle-group split (by default 6 days: Chest,
Triceps, Back, Biceps, Shoulders, Legs). It was built for one lifter replacing a set of Google Keep
notes, one note per muscle group, and that shape still drives the design.

## Non-negotiable requirements

- **Offline and private.** No server, no account, no analytics, no INTERNET permission. All data
  lives in a local database on the phone. The only other permissions are Health Connect READ
  types for the body page, granted per type by the user in Health Connect.
- **No ads, no paywalls.**
- **Clean look, blank space as a feature.** One idea per screen; never fill space; remove rather
  than shrink.
- **Fast logging.** Logging a set is a few taps, pre-filled from the previous session.
- **Own your data.** JSON export/import, plus optional auto-backup to a user-chosen folder.
- **No automatic progression.** The app shows history and plain-language coaching lines, but
  does not prescribe rep targets or progression schemes.

## Training structure (drives the data model)

- Muscle-group days in rotation; each day has a current list of exercises (default 2).
- Each exercise: default 3 sets. Each set records **load** and **reps** independently.
- An exercise is measured in pounds, machine level, or body weight (`Exercise.loadKind`).
  A 0-lb set reads as body weight. "Assist" exercises treat lower load as stronger.
- Exercises and set counts are defaults, not limits: swap, add, remove, reorder.
- A session's exercises are the exercises with a set row in it. The plan
  (`Exercise.archived = false`) only drives sessions nothing has been logged in yet.

## Design: "Glass"

Sources in `docs/design/glass-2026-11-02/`, logo in `docs/design/logo/`.
Near-black surface (#060609) lit by one soft coloured light per muscle day (Chest rose, Triceps
ember, Back blue, Biceps violet, Shoulders teal, Legs green). Controls are translucent glass
(white 8–10 %, 1 px 16 % edge, 1 px inner top highlight, radius 24–36 outer / 16–28 inner).
One bright white pill per screen is the only primary action; it sits in a floating glass bar.
Big tight headlines (800 weight); the app speaks in sentences ("Level 3 felt hard last time.
Hold it today."). Dark is primary; light is a setting (System / Light / Dark).
Never reuse recognisable stock iOS components (tab bar, grouped lists, wheel picker).

## Screens

Today (the day: headline, coaching line, week strip, exercise tiles; below the fold the muscle's
earlier sessions, then the watch panel), Session (number block, set pills, tags, up next), Days
grid, Progress (per exercise), Your training (review over 4 wk / 3 mo / 6 mo / All), Your body
(Health Connect), More (theme, backup folder, export/restore). Version history and the reasoning
behind each change: `docs/decisions.md`.

## Tech stack

- Kotlin, Jetpack Compose, Material 3, single-activity, Navigation Compose.
- Room (SQLite) for storage. kotlinx.serialization for JSON export/import.
- Health Connect client 1.1.0 (read only).
- Min SDK 26, target SDK 35, compile SDK 36, AGP 8.9.3, JDK 17.
- Gradle Kotlin DSL with a version catalog (`gradle/libs.versions.toml`).
- No third-party network or analytics libraries. Dependencies are AndroidX, Kotlin and Google
  only; check with `./gradlew app:dependencies --configuration releaseRuntimeClasspath`.
- `gradle/verification-metadata.xml` pins a SHA-256 for every dependency. After changing any
  version, regenerate it with `./gradlew --write-verification-metadata sha256 assembleRelease lintRelease`.
- `allowBackup="false"` stays false. Security notes in `docs/decisions.md` (2026-11-02).

## Repo layout

- `app/` — the Android app module (`com.example.workouts`).
  - `data/` Room entities, DAOs, repository, backup, Health Connect reads.
  - `domain/` pure logic: coaching lines, review findings, body findings, set tags.
  - `ui/` one package per screen, plus shared `components/` and `theme/`.
  - `src/debug/` a Health Connect seeder for the emulator; `src/release/` its no-op.
- `docs/` — data model, Keep import, decisions log, design notes.
- `scripts/` — env setup, install over USB, serve the APK on the LAN, Keep importer, demo data.

## Building

- `source scripts/env.sh` sets JAVA_HOME, ANDROID_HOME and PATH (edit it for your machine).
- `./gradlew assembleDebug` builds a debug APK.
- `./gradlew assembleRelease` builds a release APK, signed if `keys/keystore.properties` exists
  (see `keys/README.md`), unsigned otherwise.
- Fake watch data for the body page on an emulator: debug build, then
  `adb shell am start -n com.example.workouts/.MainActivity --ez seedHealth true`, allow writes.
- Emulator tip: `adb shell input draganddrop` may not fire the long-press drag; use raw
  `input motionevent DOWN … sleep 0.9 … MOVE … UP`.

## CI and releases

`.github/workflows/build.yml` builds, lints and tests every push on Linux. Publishing a GitHub
Release (tag like `v0.12.0`) also builds a signed APK and attaches it to the release. The signing
key comes from repo secrets `KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`.
Every public release must use the same key, or installed copies cannot update.

## Working conventions

- Small, reviewable changes. Build before declaring anything done.
- Keep `docs/decisions.md` updated with dated entries for any non-obvious choice.
- Before a release, walk each flow with odd inputs too: 0 / blank load, assisted exercises, a day
  planned after a session logged today, decimals and over-long numbers in the fields.
- **Database schema is at version 2.** Any entity change requires bumping `@Database(version)`
  and adding a `Migration` (see `MIGRATION_1_2` in `AppDatabase.kt`). Never use
  `fallbackToDestructiveMigration` (it silently wipes the user's data).
- Backup JSON format is 2 (`formatVersion`); the app reads 1 and 2.
- Release checks: `./gradlew assembleRelease lintRelease`; apkanalyzer shows debuggable false,
  no INTERNET, health READ permissions only; lint 0 errors.
- Prefer boring, well-supported libraries. This app should still build in five years.
