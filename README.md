# Offline Workout Tracker

A simple Android app to log your gym workouts. **No account, no ads, no internet.**
Everything stays on your phone.

<p>
  <img src="docs/screenshots/today.png" width="160" alt="Today">
  <img src="docs/screenshots/session.png" width="160" alt="Logging a set">
  <img src="docs/screenshots/training.png" width="160" alt="Your training">
  <img src="docs/screenshots/progress.png" width="160" alt="Progress">
  <img src="docs/screenshots/body.png" width="160" alt="Your body">
</p>

<sub>Screenshots use made-up demo data.</sub>

## What it does

- Shows today's muscle group and what you lifted last time.
- Log each set (weight and reps) in a couple of taps.
- See your progress per exercise, and how often you train.
- Optional: steps, heart rate and sleep from your watch (via Health Connect).
- Back up to a file or a folder you choose (Google Drive works).

## Install it (no building needed)

1. On your Android phone, open the [**latest release**](../../releases/latest).
2. Download the `.apk` file.
3. Open it and allow the install when Android asks.

Needs Android 8.0 or newer.

## Build it yourself

1. Install [Android Studio](https://developer.android.com/studio).
2. In Android Studio choose **File → Open** and select this folder (or **Clone Repository**
   with this repo's URL).
3. Wait for it to finish loading, then press **Run ▶** to start the app on an emulator or a
   phone connected by USB.

That's it. Android Studio installs everything else it needs.

<details>
<summary>Command line instead (optional)</summary>

Needs JDK 17 and the Android SDK (`ANDROID_HOME` set).

```
./gradlew assembleDebug
```

The APK is in `app/build/outputs/apk/debug/`.
</details>

## Make it yours

| To change | Edit |
|---|---|
| App name | `app/src/main/res/values/strings.xml` |
| Default muscle groups and exercises | `DefaultProgram` in `app/src/main/java/com/example/workouts/data/AppDatabase.kt` |
| Daily step goal | `STEP_GOAL` in `.../domain/Body.kt` |
| Colours | `.../ui/theme/Glass.kt` |
| Package name (needed to publish your own copy) | `namespace` and `applicationId` in `app/build.gradle.kts` |

## More

- **Try it with demo data:** run `python3 scripts/make_demo_notes.py demo` and then
  `python3 scripts/keep_to_backup.py demo demo.json`. Copy `demo.json` to the phone and restore it
  from **More → Restore**.
- **Coming from notes in Google Keep?** See [docs/keep-import.md](docs/keep-import.md).
- **Signing your own release builds:** [keys/README.md](keys/README.md).
- **How it works inside:** [CLAUDE.md](CLAUDE.md) (project guide, also handy for AI coding
  assistants), [docs/data-model.md](docs/data-model.md), [docs/decisions.md](docs/decisions.md).

## Privacy

The app has no internet permission, so it cannot send your data anywhere. It reads watch data
only if you allow it in Health Connect, and only reads.

## License

[MIT](LICENSE): free to use, change and share.
