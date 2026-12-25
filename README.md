# Workouts

A private, offline Android app for logging a lifting split. No account, no server, no ads,
no INTERNET permission. Your data stays on your phone.

<!-- Screenshots use made-up demo data. -->
<p>
  <img src="docs/screenshots/today.png" width="160" alt="Today">
  <img src="docs/screenshots/session.png" width="160" alt="Session">
  <img src="docs/screenshots/training.png" width="160" alt="Your training">
  <img src="docs/screenshots/progress.png" width="160" alt="Progress">
  <img src="docs/screenshots/body.png" width="160" alt="Your body">
</p>

## Features

- **One day per screen.** Today shows the muscle you're training, a one-line coaching sentence
  from your own history, and your exercises pre-filled from last time.
- **Fast logging.** Weight and reps per set, a few taps. Pounds, machine level, or body weight.
- **Set tags.** easy · hard · drop set · a note, without clutter.
- **Edit freely.** Swap, add, reorder (long-press drag) or drag to the bin; plan future days.
- **Look back.** Per-exercise progress charts and a review page over 4 weeks to all time.
- **Your body (optional).** Steps, calories, distance, heart rate and sleep from Health Connect,
  read-only, set against your training.
- **Own your data.** JSON export/restore (replace or merge) and optional auto-backup to any folder
  you pick (for example a Google Drive folder), with dated copies.
- **Import from notes.** A script converts Google Keep / plain-text workout notes into a backup.
  See [docs/keep-import.md](docs/keep-import.md).

## Build

Requirements: JDK 17 and the Android SDK (platform 36, build-tools 35). Android Studio works,
or the command line:

```
# edit paths in scripts/env.sh for your machine first
source scripts/env.sh
./gradlew assembleDebug        # app/build/outputs/apk/debug/
```

### Release build and signing

Create your own signing key once (see [keys/README.md](keys/README.md)), then:

```
./gradlew assembleRelease      # app/build/outputs/apk/release/
```

Keep the key safe: Android only installs an update signed with the same key, so losing it means
uninstalling (and losing on-phone data unless you exported a backup).

### Try it with demo data

```
python3 -I scripts/make_demo_notes.py demo-notes
python3 -I scripts/keep_to_backup.py demo-notes demo-backup.json
```

Copy `demo-backup.json` to the phone (or emulator: `adb push demo-backup.json /sdcard/Download/`)
and restore it from More -> Restore -> Replace. For fake watch data on an emulator, see CLAUDE.md.

## Install on your phone

**Over Wi-Fi (no cable):** `./scripts/share-apk.sh` builds the signed release APK and serves it on
your local network. Open the printed `http://<your-mac-ip>:8080/...apk` address in the phone's
browser on the same Wi-Fi and allow the install.

**Over USB:** turn on USB debugging (Settings -> About phone -> tap Build number 7 times ->
Developer options), plug in, then `./scripts/install.sh`.

Install the **release** build on a phone you use. A debug build is debuggable (its database can be
read over USB) and is signed with a different key, so a later release build cannot update it
without an uninstall that wipes your data.

## Make it yours

- Package name: `com.example.workouts`. Change `namespace` and `applicationId` in
  `app/build.gradle.kts` (and the source folders) to your own.
- Default split and exercises: `DefaultProgram` in `app/src/main/java/com/example/workouts/data/AppDatabase.kt`.
- Daily step goal: `Bodies.STEP_GOAL` in `domain/Body.kt`.
- Colours and the glass look: `ui/theme/Glass.kt`.

## Docs

- [CLAUDE.md](CLAUDE.md): project context, requirements, stack and conventions (handy for AI
  coding assistants too).
- [docs/data-model.md](docs/data-model.md): tables and how logging works.
- [docs/decisions.md](docs/decisions.md): dated log of design and engineering decisions.

## Privacy

The app has no INTERNET permission. It reads Health Connect only if you allow it, per data type.
Android cloud backup is disabled (`allowBackup="false"`); backups go only where you put them.

## License

[MIT](LICENSE)
