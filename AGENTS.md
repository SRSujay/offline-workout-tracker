# Offline Workout Tracker

Instructions for AI coding agents (Claude Code, Codex, Cursor, Gemini CLI, Copilot, …) and for
humans working on this repo. `CLAUDE.md` just imports this file. Keep it current: when a decision
changes, update this file in the same change.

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

## Build and install from scratch (step by step, for agents)

Goal: a fresh clone builds an APK and installs it on the user's phone. Work through the steps in
order, check each one before moving on, and ask the user before installing system software.

1. **JDK 17 or 21.** Check `java -version`. If missing: macOS `brew install openjdk@17`;
   Debian/Ubuntu `sudo apt install openjdk-17-jdk`; Windows `winget install EclipseAdoptium.Temurin.17.JDK`.
   Make sure `JAVA_HOME` points at it.
2. **Android SDK.** If `ANDROID_HOME` is set and contains `platform-tools`, skip ahead. Otherwise
   either install Android Studio (it installs the SDK on first launch) or the command-line tools:
   macOS `brew install --cask android-commandlinetools`; Linux/Windows: the "Command line tools
   only" download at https://developer.android.com/studio, unpacked to
   `<sdk>/cmdline-tools/latest/`. Then:
   ```
   sdkmanager "platform-tools" "platforms;android-36" "build-tools;35.0.0"
   yes | sdkmanager --licenses
   ```
3. **Point Gradle at the SDK:** `export ANDROID_HOME=<sdk path>` or create `local.properties` in the
   repo root with `sdk.dir=<sdk path>` (on Windows escape it: `sdk.dir=C\:\\Users\\me\\AppData\\Local\\Android\\Sdk`).
4. **Build:** `./gradlew assembleDebug` (Windows: `gradlew.bat assembleDebug`). Output:
   `app/build/outputs/apk/debug/app-debug.apk`. The first build downloads Gradle and dependencies
   and can take several minutes.
5. **Install on a phone:** on the phone, Settings → About phone → tap *Build number* 7 times, then
   Developer options → *USB debugging* on. Connect by USB, accept the prompt on the phone, check
   `adb devices` lists it, then `adb install -r app/build/outputs/apk/debug/app-debug.apk`.
   No phone? Create an emulator in Android Studio (Device Manager) and install the same way.
6. **For daily use, prefer a signed release build:** create a key as in `keys/README.md`, then
   `./gradlew assembleRelease` → `app/build/outputs/apk/release/app-release.apk`. A debug build is
   debuggable, and a later release build cannot update it without uninstalling (which deletes
   the app's data; export a backup first from More → Export).
7. **Optional personalisation** the user may ask for: change `applicationId` and `namespace` in
   `app/build.gradle.kts` (and move the `com/example/workouts` source folders to match), the app
   name in `app/src/main/res/values/strings.xml`, the default split in `DefaultProgram`
   (`data/AppDatabase.kt`). Rebuild after each change.

**If something fails:**
- *Dependency verification failed*: do not turn verification off. If you did not change any
  dependency, report it to the user (it may be a new platform-specific artifact); if you did,
  regenerate with `./gradlew --write-verification-metadata sha256 assembleRelease lintRelease`.
- *SDK location not found*: step 3.
- *Unsupported class file major version* or a Java error: wrong JDK, step 1.
- *License not accepted*: `yes | sdkmanager --licenses`.
- *INSTALL_FAILED_UPDATE_INCOMPATIBLE*: the phone has a copy signed with another key. Ask the
  user to export a backup (More → Export) before uninstalling; uninstalling deletes their data.

**Never:** add the INTERNET permission or any analytics/network library, set
`allowBackup="true"`, use `fallbackToDestructiveMigration`, or commit anything in `keys/`.

### Other dev notes

- macOS shortcut: `source scripts/env.sh` sets JAVA_HOME, ANDROID_HOME and PATH (Homebrew paths);
  `./scripts/install.sh` builds the release APK and installs over USB; `./scripts/share-apk.sh`
  serves it on the local Wi-Fi.
- Fake watch data for the body page on an emulator: debug build, then
  `adb shell am start -n com.example.workouts/.MainActivity --ez seedHealth true`, allow writes.
- Demo workout history: `python3 scripts/make_demo_notes.py demo && python3 scripts/keep_to_backup.py demo demo.json`,
  `adb push demo.json /sdcard/Download/`, then More → Restore → Replace.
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
