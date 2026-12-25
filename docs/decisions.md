# Decisions log

## 2026-11-02 — Native Android, local-only
Chosen: Kotlin + Jetpack Compose + Room, no backend. Reason: user requires offline, private,
ad-free, paywall-free. A web or cross-platform app adds complexity without benefit for one user
on one Android phone.

## 2026-11-02 — Health Connect over Samsung Health SDK (future v3)
Samsung Health Data SDK requires partner approval. Health Connect is open to any app, on-device,
and Samsung Health syncs into it. Deferred to v3.

## 2026-11-02 — Set-level weight and reps
Each set stores its own weight and reps because the user varies both within an exercise
(80x12, 90x10, 90x7). Volume = sum(weight x reps) per exercise per session.
## 2026-11-02 — First build green
v1 compiles with AGP 8.7.3 / Kotlin 2.1.0 / Compose BOM 2024.12.01 / Room 2.6.1. Room schema
exported to app/schemas/ so future migrations can be tested.

## 2026-11-02 — Security review before first phone install
- `allowBackup="false"`: Android's cloud backup would otherwise copy the database to Google's
  servers. The JSON export in Settings is the only backup path, by design.
- Phone installs use the **signed release build** (`scripts/install.sh`). The debug APK is
  debuggable, which lets anyone with authorized adb access read the database via `run-as`, and it
  exports Compose's PreviewActivity.
- Release key lives in `keys/` (gitignored). See `keys/README.md` for why it must not be lost.
- Removed the unused DataStore dependency so the only non-Google/JetBrains library (okio) is gone.
- Minification stays off: obfuscation is not a security control for a local app and R8 can break
  Room and kotlinx.serialization reflection.
- Not done, judged unnecessary: SQLCipher database encryption. Android file-based encryption
  already protects app-private files with the device lock screen.

## 2026-11-02 — Full-codebase security review (second pass)
- Unique index on sessions(muscleGroupId, date): the database, not just code, guarantees one
  session per day per muscle group. History list is keyed by session id for the same reason.
- Export file write and restore run under NonCancellable so leaving the screen cannot truncate
  a backup or report a wrong result.
- Import reads at most 50 MB, streamed, so a wrong file cannot crash the app with an OOM.
- Gradle dependency verification enabled (sha256 for all 400+ artifacts).

## 2026-11-02 — Independent full-codebase review, all findings resolved
Reviewer confirmed: no path for data to leave the phone, nothing exploitable by another app or
remotely. Fixed from its findings:
- Session lookup+insert now inside one transaction; navigation ignores a second tap while the
  first is animating (double-tap used to be able to create two sessions, then crash on the index).
- Set edits are column-level UPDATEs (weight, reps, done separately); the done toggle re-reads
  the row. A stale UI snapshot can no longer overwrite a value typed a moment earlier.
- Backup import validates formatVersion, negative/non-finite numbers, dates, set counts.
- Every restore first writes a safety copy to app-private storage (last 3 kept) and Settings
  offers "Undo last restore".
- Startup prune only deletes sessions with no note, no confirmed set and no edited numbers.
- Export reads all tables inside one transaction.
- Only exported component is now MainActivity (profile-installer receiver removed).
- Gradle distribution SHA-256 pinned; coroutines DebugProbesKt.bin excluded from the APK.
- Weight field accepts comma decimals.
Accepted as-is: plaintext keystore password in keys/ (mode 600, gitignored, not iCloud-synced);
no SQLCipher; no FLAG_SECURE.
**Rule from here on:** the schema is frozen at version 1 the moment the app is on the phone.
Any entity change needs `version + 1` and a `Migration`; never add `fallbackToDestructiveMigration`.

## 2026-11-02 — v1 UI rejected; redesign before any more code
The user installed v1 and found the stock-Material look dated. New rule: every screen is mocked up
on a design canvas and approved before Compose code. Direction on the canvas: dark ground, lime accent, Sora for numbers/headings,
Inter for body, pill buttons, stepper-based set logging, bottom tab bar (Today / History /
Insights / More). A light alternative is on the canvas too.

Real Google Keep notes (one per muscle group, months of sessions) showed the app needs: per-set qualifiers (+2 neutral, to failure, was hard), a per-session "note for next
time", 2–3 exercises per day, machine-level weights (e.g. "3"), and exercise-name normalisation.
These are v1-schema changes to make before the importer.

## 2026-11-02 — Design round 2 (from the review of round 1)
Approved: Today screen as drawn (dark). Requested and added to the canvas:
- **Exercises change over time.** Tapping an exercise name on the log screen opens a picker
  sheet: search box, "Create <typed name>" row, then that day's past exercises with session
  count, last date and last load. Plus an "Add an exercise to today" row under the session.
  Data model: an exercise is a named thing with history; a day has a *current* list of
  exercises that can change per session without losing old history.
- **Load kinds.** Each exercise has one load kind: pounds (step 5, 2.5 for dumbbells),
  machine level (step 1), or body weight. Shown as "lb", "lvl" or "BW" everywhere; charts only
  ever compare an exercise with itself. Set once per exercise, in the picker.
- **Light and dark both.** More screen gets Appearance: System / Light / Dark. The log screen
  is drawn in both themes. Light palette: #F3F4F8 ground, white cards, #2F49D1 accent.

## 2026-11-02 — Design round 3: simplify
Feedback: round 2 "has too many options and cluttered, over complicated". Cut from the log screen:
rest timer, progress bar, per-set qualifier chips, big steppers, load-kind selector, dashed
add-exercise button, bottom status bar. What remains: exercise cards with three pre-filled rows
(weight × reps, tap the circle to confirm, tap a number to edit), a quiet "+ set" and
"+ exercise", one note field, one Finish button. Load is just a number with no unit; whether it
is pounds or a machine level is implicit, exactly like the Keep notes. The exercise picker is a
search box and a list. Keep this bar for every future screen: fewer things, bigger numbers.

## 2026-11-02 — Design round 4
- Home screen: round 1 version is final.
- Light theme: an app setting (More -> Appearance) only; never mocked up again. Dark is primary.
- Exercise swap + measured-in (pounds / machine level / body weight) live in one "Exercise
  options" sheet opened from the chevron on an exercise name: rename, measured in, swap for
  (search + past exercises), remove from today. Nothing about them appears on the log screen
  except the chevron.

## 2026-11-02 — Approved design frozen; "Orbit" future concept explored on a second canvas
Approved artboards saved to docs/design/approved-2026-11-02/. Concept on a separate canvas so
the approved one is untouched; see docs/design/future-concept/README.md.

## 2026-11-02 — Orbit rejected ("childish or funny"); three new directions on a third canvas
See docs/design/directions-2026-11-02/README.md. Rule learned: no neon glow, no playful
geometry, no gradients. Serious, typographic, restrained reads as premium.

## 2026-11-02 — Instrument / Monolith / Obsidian rejected; Apple-style direction requested
"Forget futuristic, modern, as if Apple did it." See docs/design/apple-style-2026-11-02/.

## 2026-11-02 — Apple-style reskin rejected; complete structural redesign on a fifth canvas
See docs/design/complete-redesign-2026-11-02/README.md. The lesson recorded for future
rounds: change navigation model and interaction, not palette and type.

## 2026-11-02 — Structural redesign rejected as "too Apple" (copied existing apps); Glass direction
See docs/design/glass-2026-11-02/README.md. Rule: evoke Apple's design *language* (materials,
depth, type), never its specific apps or stock components.

## 2026-11-02 — Glass direction accepted as "right direction"; round 2 pushed craft
Per-day colour system fixed: Chest rose, Triceps ember, Back blue, Biceps violet,
Shoulders teal, Legs green. Light sits behind glass, never on text.

## 2026-11-02/03 — v0.2.0 built in the Glass design
- Schema v2 (+ `exercises.loadKind`, `sets.note`) with an additive migration; tested by
  installing 0.2.0 over a 0.1.0 emulator with data.
- Glass rendered as translucent panels over a drawn radial light; no real backdrop blur (the
  background is smooth, so blur would be invisible and costs battery).
- Coaching sentences are simple rules over the user's own log (`domain/Coach.kt`,
  `domain/Findings.kt`); no model, no network.
- "Up next" = the day with the oldest last session; a never-trained day wins. Biceps shows
  first until its history is imported.
- Google Keep cannot be written to by third-party apps on a personal account (the Keep API is
  Workspace-only). Substitute: a user-chosen backup folder (SAF tree, e.g. Google Drive) gets
  the JSON backup and one Keep-style `.md` per muscle after every session. The app still has no
  INTERNET permission; the Drive app does the syncing.
- Security re-checked on 0.2.0: no permissions, not debuggable, only MainActivity exported,
  lint security 0, dependency checksums regenerated for the one new AndroidX library.

## 2026-11-03 — 0.2.1: the week strip selects days
Reported: "I can't seem to select another week day, it is stuck on Monday." The strip was display
only. Now every day is tappable: a past day with a session shows it (Open edits that dated
session), a past day without one offers "Log for <day>" (pick the muscle, then a session on
that date), a future day says "Not yet". Sessions are created for any date via
`getOrCreateSession(groupId, date)`; routes carry the epoch day. Tapping the date chip returns
to today.

## 2026-11-03 — 0.3.0: reorder exercises by drag; the app gets a logo
- **Reorder.** Request: "there are days I do one type of workout first and another next." On
  Today, hold an exercise tile (standard long-press, ~0.5 s, with a haptic) and drag it to its
  new place. The new order is written to `Exercise.sortOrder` for that muscle group, so the
  session screen, "up next" and every future day follow it. No schema change: sortOrder already
  existed. Implemented as `ui/components/Reorder.kt` (`ReorderableColumn`), a fixed-height
  column that animates rows to their slot; nothing third-party.
- **Logo.** A "W" drawn as one rising lift line (white, round caps) with a soft rose glow,
  on the app's near-black surface lit from the top-left in ember→rose: the same light and
  type weight as the Today screen. Sources in `docs/design/logo/`. Earlier candidates (a bare
  pill, three set bars, a glass ring, a glass "W", stacked plates) were rejected as flat or
  generic.
- **Launcher quirk (keep the foreground a vector).** With a PNG/mipmap *foreground*, the
  Pixel launcher on the API 35 emulator painted a white disc behind the icon and ignored the
  background layer entirely; a vector foreground renders correctly. VectorDrawable has no blur,
  so the glow is 16 stacked translucent strokes of decreasing width. A `<monochrome>` layer
  (the plain W) supports themed icons.
- Debugging note: `adb install -r` of a debug build over the release-signed app fails with
  "signatures do not match" and the failure is easy to miss; uninstall first. The emulator's
  `input draganddrop x1 y1 x2 y2 ms` injects a real long-press drag; `input motionevent` and
  `sendevent` did not.
- Security unchanged on 0.3.0: not debuggable, no permissions beyond the self-defined
  receiver permission, only MainActivity exported, no INTERNET, lint security 0.

## 2026-11-03 — 0.4.0: drag to the bin, exercise picker, set editing
- **Drag to the bin.** While a tile (Today) or a set pill (Session) is held and dragged, the
  floating bar turns into a bin ("Drop here to remove…"); it tints red with a haptic when the
  finger is over it, and releasing there removes the item. Removing an exercise archives it
  (history kept, it reappears in the picker); deleting a set renumbers the rest. Shared pieces
  in `ui/components/Trash.kt` (`TrashState`, `TrashZone`, `Modifier.dragToTrash`), and
  `ReorderableColumn` takes a `trash` to combine reorder and remove in one gesture. The request
  was "double press and drag" on sets; it is the same hold-and-drag as tiles so one gesture
  means one thing (a double-tap would also collide with tap-to-select).
- **"+ exercise" is a picker.** A sheet lists everything the muscle has done before (not already
  on today) with how often and when, plus "Create <name>" for a typed name. Picking or typing an
  existing name revives that exercise instead of creating a duplicate
  (`addOrReviveExercise`), which is what produced the two "Tricep pull down"s seen in a bug report.
- **Six sets bug.** Adding an exercise seeded its sets from two places at once (the screen's
  collector and the add action); both saw zero sets and each inserted three. Seeding now runs
  in one transaction, always seeds `defaultSets` (3) regardless of how many sets the last
  session had, and `deleteDuplicateUndone` removes the leftovers on next open.
- **Edit any set.** Tapping a pill, logged or not, makes it the set in the number block.
  Edits save as you type (column writes, as before). For a logged set the primary pill reads
  "Save" (returns to the flow) and a line under the numbers offers "Unlog". Tapping a logged
  pill no longer unlogs it directly.
- Security unchanged on 0.4.0 (release checks re-run: not debuggable, no permissions beyond the
  self-defined receiver permission, only MainActivity exported, no INTERNET, lint security 0).
- Logging a set now keeps the screen on the same exercise while it has sets left (previously
  focus reset and the screen could jump to an earlier exercise with unlogged sets, which the
  picker and reordering made likely).

## 2026-11-03 — 0.4.1: tapping a tile opens that exercise
Reported: "When I click on a workout, it's always taking me to the active workout instead of the
one I clicked." The tile tap opened the session with no exercise, so it landed on the first
unfinished one. `SessionRoute` now carries an optional `exerciseId`, which becomes the
session's initial focus; the Begin/Open pill still passes none (first unfinished).

## 2026-11-03 — 0.5.0: what a set felt like, every week at a glance, planning a day
- **Set tags without clutter.** The user wanted to mark a set hard / easy / drop set and sometimes
  write more, "but I don't want to make it cluttered". The design is one quiet line of words
  under the number block: `easy · hard · drop set · + note`. Off, they are plain secondary text;
  on, the word sits in a small tinted pill. Nothing else is drawn. Easy/hard are exclusive, drop
  set is independent, "+ note" opens a dialog and the word is replaced by the text itself. The
  words show for whichever set is in the number block, so a set can be tagged before or after
  logging.
- **Storage stays one string.** Tags are written into `SetEntry.note` as tokens joined by " · "
  (`domain/SetNotes.kt`): no schema change, backup format 2 and the Keep-style export are
  untouched, and `Coach`/`Findings` keep working since they look for the word "hard". Notes
  imported from Keep ("was hard to do 7", "+ drop set till failure") are recognised by their
  words so the pill lights up, and are rewritten only if the user changes that tag.
- **History behind "Last time".** Tapping the "Last time …" line (it gained a chevron) opens a
  sheet with every earlier session of the exercise, newest first: date, "Last week / N weeks
  ago", each set with what it felt like, and the note left that day. "Progress chart" at the
  bottom goes to the existing Progress screen. `HistoryRow` now carries the session note.
- **Planning a future day (bug).** Selecting Wednesday, opening the days grid from the top
  right and picking Back put Back on *today*: the grid button always passed date 0. It now
  passes the selected date; on a future date the grid says "Pick what you'll train on …" and
  picking a tile pencils it in (`planSession`: creates the session, drops any other unstarted
  plan on that date) and returns to Today, which shows the planned group with last-time tiles,
  "Not yet" as the pill, and offers "Plan Wed 4" when nothing is planned. On the day itself,
  Today prefers the planned (unstarted) session over the least-rested rule.
- Security unchanged on 0.5.0 (release checks re-run: not debuggable, no permissions beyond the
  self-defined receiver permission, only MainActivity exported, no INTERNET, lint security 0).

## 2026-11-03 — 0.5.1: a planned day opens
The user planned Back for Wednesday and could not open it: 0.5.0 made planned days read-only
("Not yet"). Intentional, but wrong: they want to get into the workout ahead of time. A planned
day now shows "Open" and its tiles open the session for that date (header "BACK · NOV 4"), the
same as a past day. Rested-day counts are clamped at 0 in case sets get logged ahead of the day.
Security checks unchanged (re-run on the 0.5.1 release build).

## 2026-11-03 — 0.6.0: "Your training", one page for looking back
Request: "I want to look at historical data via graph, go into it, get insights, and pick the
time frame, all on one separate page." The Insights screen became `ui/training/TrainingScreen.kt`
(same bar icon on Today, same `InsightsRoute`):
- A glass segmented pill at the top picks the stretch: 4 wk · 3 mo · 6 mo · All
  (`domain/Review.kt` `Frame`). Everything below follows it.
- Headline is the session count with two sentences ("About 4.8 a week. Chest leads.").
- Bars: sessions a week, or a month once the stretch is longer than 26 weeks (147 weekly
  hairlines were unreadable), the latest bar in the page tint.
- Exercises: every exercise done in the stretch, grouped under its muscle, with a sparkline of
  its top set in the day's colour and the change first→last ("+10 lb", "steady", "−20 assist").
  Tapping opens Progress, which now takes `days` so its chart and list cover the same stretch.
- "What it says": findings computed over the stretch in one pure pass (`Reviews.build`):
  biggest gain, personal bests set in the stretch, an exercise stuck at one load for 4+
  sessions, the exercise marked hard most often, weeks with 5+ days, and the muscle with the
  fewest sessions. Replaces `domain/Findings.kt`.
- Data: one query (`observeAllDone`, ~2k rows for a few years of logs) and everything is derived in
  memory, so the frame switch is instant and the review is easy to test.
- Security unchanged on 0.6.0 (release checks re-run: not debuggable, no permissions beyond the
  self-defined receiver permission, only MainActivity exported, no INTERNET, lint security 0).

## 2026-11-04 — 0.6.1: Today keeps showing the session you just finished
Reported: "I hit Finish on Wednesday's Back and the Biceps workout replaced my whole Back workout."
Nothing was lost (the Back session and its sets were in the database), but Finish pops to
Today, and Today's "today" branch skipped every muscle already done today and showed the
least-rested one with a Begin pill, so a finished day read as the next muscle.
- `TodayViewModel`: if a session on today already has logged sets (the requested muscle when
  Today was opened from the days grid, else the first), Today shows that session as it was
  done, one row per exercise, "Done for today. Rest well." or "In progress. Open it to carry
  on." when sets are still open, with an Open pill. Same `logged(...)` builder as a past day,
  so drag-to-bin and reorder are off (mode PAST_LOGGED). A second muscle on the same day is
  still started from the days grid, which lands on Today for that muscle with Begin.
- `Nav`: Finish now pops to the topmost `TodayRoute` by class rather than by `TodayRoute()`
  with default arguments, so finishing a session opened via Days → Today(group) also lands on
  Today instead of silently failing to pop.
- Verified on the emulator with a full imported history restored: Back logged and finished → Today
  "Back · Wednesday · 6 sets · Done for today"; Chest started from the grid, backed out after
  one set → "In progress … · also Back"; finished → "Chest · 6 sets · also Back".
- Security unchanged (release checks re-run: not debuggable, no permissions beyond the
  self-defined receiver permission, only MainActivity exported, no INTERNET, lint security 0,
  same signing certificate as 0.6.0).

## 2026-11-05 — 0.6.2: "Add" restore (merge) and the Biceps history
Thursday's Biceps opened with blank numbers. Not a logic bug: one Keep note in the export was
an empty file, so the first import had no Biceps sessions and the two Biceps exercises were
empty placeholders. The note was exported again and imported on its own.
- Restore used to be replace-only, which would have wiped the days already logged in the app
  since the first import. `WorkoutRepository.mergeBackup` adds the backup's sessions this phone does not
  have (matched by muscle name + date), matches exercises by name within the muscle (creating
  or reviving as needed), skips days already present, and takes the same safety copy so
  "Undo last restore" covers it. An exercise with no logged sets yet takes the backup's load
  kind, so the cable curl placeholder (LB) became LEVEL instead of showing "5 lb".
- The restore dialog now offers Add and Replace side by side; the More row reads
  "Add the days you're missing, or replace everything". Snackbar: "Added N days" or
  "Added 0 days, N already here".
- Importer: Biceps aliases fold 17 spellings into 8 exercises; "Bicep curl" is the cable
  machine (levels 4–5) and a session of it with every load over 10 is split off as
  "Bicep dumbbell curl" (`SPLIT_BY_LOAD`); bare "50 pounds - 10 reps" lines now count as sets.
  Outputs: a full import JSON and a Biceps-only one (for Add on the phone).
- Verified on the emulator: Undo, Add → "Added N days", Biceps Today pre-fills
  "Level 5 felt hard last time", Bicep curl 10 · 10 · 8 · Oct 29, unit LVL; no duplicate
  exercises since the names match the placeholders.
- Security unchanged (release checks re-run: not debuggable, no permissions beyond the
  self-defined receiver permission, only MainActivity exported, no INTERNET, lint security 0,
  same signing certificate).

## 2026-11-05 — 0.6.3: a session opened before its history arrived re-seeds itself
Reported: after adding the Biceps history, Thursday showed the numbers on Today but the session
itself was blank. Thursday's Biceps had been opened before the merge, so the session already
existed with three 0 × 0 placeholder sets per exercise, and `ensureSetsForExercises` only
seeds an exercise that has no sets at all.
- `ensureSetsForExercises` now also replaces an exercise's sets when every one of them is an
  untouched placeholder (not done, 0 lb, 0 reps, no note) and the exercise has history before
  the session's date: the placeholders are deleted and re-seeded from the previous session.
  Anything the user typed or logged is never touched.
- Verified on the emulator: open Biceps with no history (blank), merge the Biceps file, reopen
  → "Last time 5 × 10", number block 5 / 10.
- Security unchanged (release checks re-run, same signing certificate).

## 2026-11-05 — 0.7.0: dated backup copies (History/)
The user asked why the backup folder is rewritten whole each time, then whether a mirror is safe:
"if a month of data is removed or corrupted in the app, that reaches the backup". Agreed
design: keep the mirror as the live file (old days change: edits, merges, undo; whole-file
writes are atomic and the only mode every document provider supports; Drive uploads small
files whole anyway, and the app has no network access, the Drive app does the syncing), and
add dated copies as the guard. A "shrink guard" (refuse to overwrite when the phone has fewer
sets than the file) was discussed and rejected: it interrupts legitimate deletions and only
covers a case the copies already cover.
- `AutoBackup` now also writes `History/Workouts YYYY-MM-DD.json` (the same JSON as the live
  file, overwritten within the day so each copy is that day's final state). Pruning keeps every
  copy from the last 60 days and the last copy of each older month, for good; files that do
  not match the name pattern are never touched. About 400–550 KB a copy for a few years of logs.
- Any dated copy restores through More → Restore (Add or Replace), nothing new to learn.
- Verified on the emulator: folder picked through the system picker, History created with
  today's copy; planted old copies for Jun 10/25, Jul 3, Aug 20/28, Sep 10 plus notes.txt →
  after Back up now, Jun 10 and Aug 20 were removed, the rest and notes.txt kept.
- Security unchanged (release checks re-run: not debuggable, no permissions beyond the
  self-defined receiver permission, only MainActivity exported, no INTERNET, lint security 0,
  same signing certificate).

## 2026-11-05 — 0.8.0: "Your body", the watch's numbers from Health Connect
Request: "my watch tracks a lot… I want to see all that data in one place, but I don't want the
app cluttered." Same pattern as Your training: one more icon in the Today bar, one separate
page, Today itself untouched.
- Source: Health Connect (`androidx.health.connect:connect-client` 1.1.0), the on-device store
  Samsung Health syncs into. Samsung's own SDK stays out (partner-only). Read only, and only
  the types the page shows: steps, active calories, distance, heart rate, resting heart rate,
  sleep, plus `READ_HEALTH_DATA_HISTORY` so the stretch can go further back than 30 days.
  Health Connect's own sheet grants them per type and can revoke them any time.
- Security changes, deliberately: the manifest now carries those read permissions (still no
  INTERNET), the main screen answers Health Connect's "why do you read this" intent, and an
  `activity-alias` (`ViewPermissionUsageActivity`) is exported for Android 14+ but protected by
  the signature permission `START_VIEW_PERMISSION_USAGE`, so only the system can open it. The
  release checks now expect: not debuggable, health READ permissions + the self-defined
  receiver permission and nothing else, MainActivity + that alias exported, no INTERNET.
- Build: the client needs compileSdk 36, so compileSdk is 36 (targetSdk stays 35) and AGP is
  8.9.3 (first to support 36 on Gradle 8.11.1). Platform 36 installed via sdkmanager.
  Verification metadata regenerated. Lint went 29 → 34 warnings, all "newer version available"
  nags from the newer lint plus three style notes; errors 0, security 0.
- Page (`ui/body/BodyScreen.kt`, `domain/Body.kt`): the frame pill, big average steps a day,
  a second line with resting heart rate (or calories), steps bars (per day on 4 wk, per week,
  per month past half a year, floor 10,000), a "From the watch" panel (resting heart rate and
  sleep with weekly sparklines, active calories, distance), and findings that cross the watch
  with the log: lift days vs rest days steps, days over 10,000 and the longest run, best day,
  sleep before hard-tagged sets vs other lift days, quietest weekday, calories on lift days.
  Sleep rows and findings simply don't appear when nothing was recorded (not everyone wears the
  watch to bed). Three states before data: no Health Connect, update needed, not yet allowed
  (an Allow pill opens the system sheet).
- Testing: the emulator has no Samsung Health, so the debug build (only) carries a seeder
  (`src/debug/.../DebugHooks.kt`, write permissions in `src/debug/AndroidManifest.xml`) started
  with `--ez seedHealth true`; release has a no-op `DebugHooks`. Verified: seed 610 records,
  3 mo / 4 wk / All frames, findings, Allow flow (two sheets: types, then past data), the
  release build reading the same data, and the rationale intent opening the page.
- Samsung's sync itself can only be verified on a real phone: Samsung Health → Settings →
  Health Connect → sync on, then Allow on the page.
- Dependency audit for 0.8.0: the client exports a library service, `HealthDataSdkService`,
  bound by the Health Connect app itself; its stub (checked with javap) resolves the calling uid
  and throws SecurityException for any package other than `com.google.android.apps.healthdata`,
  so it is exported but not open. Transitive annotation-only groups `org.checkerframework` and
  `org.jspecify` (via Guava) are excluded in `app/build.gradle.kts` to keep the runtime classpath
  to AndroidX / Kotlin / Google. The security-check routine in memory and CLAUDE.md carries the
  new baseline.

## 2026-11-05 — 0.9.0: the day is the unit; watch numbers on the home screen

Feedback on 0.8.0: steps and calories are a per-day game ("I'm trying to beat 10,000
steps, for the day"), a three-month average says little; and the app should not open as
"just a workout app" now that it knows more. Also a bug: a real phone showed "No steps recorded
in the last 4 weeks" after every permission was allowed.

**Home = the day.** Under the exercise tiles the Today screen now carries a panel with the
selected day's watch numbers: steps against the 10,000 target (`Bodies.STEP_GOAL`) with a thin
bar that takes the day's colour and glows once over, then one cell each for active calories,
distance, resting heart rate and sleep (only what the watch recorded). The week strip already
picks the day, so "yesterday" and any day this week show that day's lifting *and* that day's
body, rest days included. Future days get no panel. Tapping it opens Your body. When Health
Connect is there but not yet allowed, one quiet clickable line sits in its place. The panel is
read in `TodayViewModel.withBody` on IO and refreshed on every resume, since today's steps move.
Considered and not done: a horizontal pager with "Train" and "Move" panes. It would still open
on the workout, and hides the body behind a swipe; the combined day shows both at once and
keeps one idea per screen (the day).

**Your body leads with the target**: "19 of 28 days over 10,000 steps in the last four weeks",
then the average and resting heart rate. The "N of M over 10,000" finding became that headline;
the longest run stays as a finding.

**The read is no longer a black box.** `HealthRepository.read` returns a `HealthReading`: the
days, a `problem` string if Health Connect threw (shown on the page verbatim instead of
"No steps recorded"), and `stepSources` (records per writing app, from a raw `readRecords`
pass over StepsRecord). If the aggregate call fails or returns no steps while raw records exist,
the raw records fill in the steps (per day, the busiest app's count, so two apps never add up).
The page's empty state now distinguishes "Health Connect holds no steps from any app" (Samsung
Health is not syncing into it) from a failed read, and the footer names the apps that wrote the
steps ("Steps written by Samsung Health (412 records)"). The seeder clears its earlier records
before inserting and includes a part-day for today.

Security: nothing new in the manifest. Release checks: debuggable false, no INTERNET, health READ
permissions only, same signing certificate, lint 0 errors, runtime classpath still androidx /
com.google / org.jetbrains.

## 2026-11-09 — 0.10.0: a session is its own record; the number fields; a full pass over every screen

After a week of real use away from the usual gym: "there are so many bugs". A new exercise had
been added to a Triceps day (different machine on the road), logged it, and then Today and the session
screen disagreed about what the day contained. Typing a weight also put the
second digit on the *left* ("5" then "0" read 05). The request: every feature to be tested
end to end before another build. This release is that pass, done on the API 35 emulator over
a full imported Keep history (restored through More → Restore).

**Root cause of the mismatch: two definitions of "the day's exercises".** The session screen
listed the muscle group's *active* exercises (the plan); Today's logged view listed the
exercises with *logged sets*. Add an exercise, remove one, or swap one and the two drifted:
Today showed only what was logged (the two usual exercises vanished), the session showed the
plan (an archived exercise with logged sets vanished there). Fix: **a session is defined by its
own set rows.** `ExerciseDao.observeInSession` / `inSession` and
`WorkoutRepository.observeSessionExercises` feed the session screen; Today's logged view reads
every set of the session (`allSets`) and shows each exercise on the day, logged ones with their
numbers and the rest as "Not logged" (a partly logged one says "12 · 12 reps · 1 left").
`ensureSetsForExercises` became `syncSession`: while nothing has been logged in a session (and
it is today or later) the plan is still in charge, so exercises added to the plan get their
suggestion sets and exercises taken off it lose their placeholders; once anything is logged the
session is its own record and only its rows are tidied (duplicate cleanup, 0 × 0 placeholder
re-seed). `addExerciseToSession` adds to the session *and* the plan in one transaction.

**The session screen never jumps backwards.** After the last set of an exercise, focus moves to
the next exercise *after* it with sets left (wrapping round), and stays put when nothing is
left; it used to jump to the first unfinished exercise, which read as "a different exercise
opened". The list under "Up next" now shows *every* other exercise of the day with its state
("not logged", "1 of 3 logged", or the sets), so nothing on the day is out of reach; it used
to show only fully done ones, leaving a third exercise invisible.

**Number fields.** Every keystroke was saved, the screen then re-read the stored value a moment
later and overwrote the field with the stale one, and the external reset put the cursor at the
front. So the first digit was wiped and the next landed on the left: "40" became "04" → 4.
This affected every fresh (0) set and every new exercise. Now what is typed is the truth while
typing; the stored value replaces the text only when it changes to something we did not type
(− / +), and `BigNumberField` owns a `TextFieldValue` whose cursor goes to the end on any
external change. Emptying a field stores 0 (it used to snap back to the last digit).

**Smaller fixes from the pass.** "Pounds / Level ⌄" on the number block opens the Measured-in
switch (the Lateral raises complaint: the switch was hidden behind the exercise name). The
options sheet's remove line reads "Remove from Triceps" with one line saying it leaves the plan
and how to bring it back. Body-weight exercises show reps only everywhere (Last time, Up next,
pills; Dips said "70 × 12"). The swap list leaves out exercises already on the day. Dates from
another year carry the year ("Dec 30 2025", not a seemingly future "Dec 30"). "1 sessions" →
"1 session". The week strip swipes between weeks (on a Monday, yesterday was unreachable). The
Keep importer judges machine level by the latest three sessions, not the all-time median
(Lateral raises: dumbbells for months, cable level 2 now). Health Connect: the phone's own step
counter is named "this phone's step counter"; Your body says "Watch data starts <date>" when
the first recorded day is inside the stretch.

**Tested on the emulator** (uiautomator, real history): fresh install → restore (Replace);
Begin → + exercise (create) → type and log 3 sets → Done → Today lists all three exercises →
tapping the new tile opens exactly it; typing 50 / 15 as bursts, + then a digit appends on the
right; edit a logged set, Save, Unlog; Remove from Triceps → gone, + exercise shows it under
Done before → re-added with its sets; Swap for Dips; plan Sunday from the strip → Days → Back →
planned → Open; swipe strip back a week → Sunday 8 Nov "Nothing logged" → Log for Sun 8 → Legs
→ log 2 sets with a hard tag → Done → "Sunday · 2 sets"; Days grid; Chest as today: long-press
reorder, drag to bin, Begin shows the one exercise, re-add; Your training (3 mo / All) →
Progress; Your body: seed 616 records, Allow (both sheets), page and Today's watch panel;
More: backup folder (Workouts backup.json, Keep/*.md, History/), light theme. Release checks:
debuggable false, health READ permissions only, same certificate, lint 0 errors, runtime
classpath androidx / com.google / org.jetbrains.

Emulator note: `adb shell input draganddrop` no longer triggers the long-press drag on this
image; raw `input motionevent DOWN … sleep 0.9 … MOVE … UP` does.

## 2026-11-10 — 0.10.1: a set at 0 lb is a set

Reported: doing pull-ups at body weight on an exercise usually done with the assist belt, setting
0 lb and the app would not log it ("Log set" stayed grey). The button and `logSet` required
`weightLb > 0` on every exercise that was not marked body weight. Only reps make a set now;
the load may be 0.

A 0-lb set reads as body weight wherever a load is shown, instead of "0 lb" or "0 LB":
`setLabel` gives "BW × 9" (pills, Last time, Up next, Progress sessions), `Coach.loadLabel`
gives "body weight" for 0 whatever the kind (Today's coach line, Days tiles, Your training
findings), Today's load column shows "BW" with no unit. Progress already treated "assist"
exercises as lower-is-stronger, so a BW pull-up session is the new best there.

Related edge cases found while testing this:
- A day planned later in the week previewed "last time" relative to today, so a session logged
  today did not count; now relative to the planned date. Each exercise's date on a planned day
  is its own last session, not the group's (Back rows skipped today no longer says "Nov 10").
- Coach's "12 on every set twice — try N" went up by 5 lb on assisted exercises, which is more
  help; it now goes down, and makes no suggestion at 0 (reps are the progress).
- The weight field accepted text it would not store ("5.5.5", "5.55" shown as 5.6, five
  digits); it now accepts only up to four digits and one decimal place, so what is on screen is
  always what gets logged.

Tested on the emulator with a full imported history: Back day → pull-ups → clear weight, type 0 → pill
"BW × 9" → log; blank weight logs as BW too; edit a logged 40 × 3 to BW → Save; Done → Today
"9 · 7 · 3 reps · BW"; next Tuesday planned → "Nov 10 · BW" for pull-ups, "Oct 28 · 40 LB"
for Back rows; Progress "-70 lb less assist since August", chart to 0, "BW × 9   BW × 7   BW
× 3"; typing "12.5.5" → 12.5, clear then 5, 0 → 50. Release checks as before (0.10.1, code 17).

## 2026-11-10 — 0.10.2: two muscles on one day

Request: "there are days I might do 2 exercises" (two muscle groups), and picking the second
from the days grid seemed to overlap the first. The data already allowed one session per
group per day; the screens did not show it. Tapping a grid tile pushed a second Today for
that group, Done returned to *that* Today, and the home Today only ever showed the first
session with "· also Biceps" in the rested line.

Now the home screen shows every session of the day: the first as before, each further one
as its own block below (group name in its tint, "3 sets", its exercise rows, every row and
the name opening that session). The same block appears under a muscle's preview when it is
picked from the grid before it is begun, so what is already logged stays in view. A quiet
"+ another muscle" under a logged day opens the grid (today or a past day). Done pops to the
root Today (`popBackStack(TodayRoute(), inclusive = false)` — by route value, since every
Today shares one destination), so a pushed Today(group) can never linger as the home screen
and greet the next morning with yesterday's muscle.

Tested on the emulator with a full imported history: Back logged → "+ another muscle" → Biceps → preview
shows the Back block → Begin, 2 sets, Done → home: Back, then Biceps block → tap Hammer curl in
the block → session opens at it → log set 3 → Done → home → back exits the app; All days →
Shoulders → Begin → Done → home shows Back, Biceps 3 sets, Shoulders 1 set. Release checks as
before (0.10.2, code 18).

## 2026-11-18 — 0.10.3: the bin works on a started day

Reported mid-Triceps on a Tuesday: Today listed four exercises (the regular two plus two
added last week) and long-press did nothing, so there was no way to drop last week's two. Two causes:
- `ReorderableColumn(enabled = ui.mode == DayMode.TODAY)`: drag (reorder and bin) only worked
  before Begin. Once a set is logged Today is in PAST_LOGGED mode (also for today), so a started
  day could never be tidied. Since 0.10.0 the session screen has no way to drop an exercise
  either, except the options sheet, which is easy to miss.
- "+ exercise" adds to the group's plan for good, and last week's day could not be tidied
  (same bug), so the plan grew to four. Not a regression in seeding; a new session is the plan.

Now dragging works on every day that shows tiles (today before or after Begin, past days,
planned days). What a drop does (`removeExerciseFromDay`):
- the exercise's sets in that day's session go, logged ones too; the bin says
  "Drop to delete N logged sets" before the finger lifts when there are any
  (`ExerciseRow.logged`), so a deletion is never silent; other days are untouched;
- on today or a coming day it also leaves the plan (archived; history kept, revivable from
  "+ exercise"); on a past day the plan is left alone, so tidying history never changes
  what next week brings.

Tested on the emulator with a full imported history restored (Replace): Triceps → Begin → + Dips →
log 1 set → Done → home lists 3 (two "Not logged") → drag Overhead pull up to bin → gone,
session screen lists pull down + Dips, Thursday plan lists pull down + Dips; lift Dips (1
logged) → bin reads "Drop to delete 1 logged set", released elsewhere → stays; Oct 27 → drop
Tricep pull down (3 logged) → day reads 3 sets, plan still has pull down, its last time now
Oct 20; planned Thursday → drop Dips → off the preview and the opened session. Release checks
as before (0.10.3, code 19).

## 2026-11-18 — 0.11.0: the muscle's history, below the fold

The user wants every earlier session of the muscle on screen (about a month), but not cluttering
the day: "it should feel like it's the end, but if you drag it, there's more", below the steps.

- The day (everything down to the watch panel) sits in a column with a minimum height of exactly
  one screen (`BoxWithConstraints` maxHeight − status bar − top padding), so the history starts
  just under the bottom edge whatever the day's content. No hint, chevron or handle: the request
  was for it to look absent. On a long day (two muscles) it simply follows the content.
- Content (`WorkoutRepository.pastSessions`, `TodayViewModel.withPast`): the shown muscle's
  logged sessions before the selected day, newest first; all of the last 35 days, at least 3
  when it was trained less, at most 10. Each: "Tue 27 Oct" + "3 weeks ago", then one row per
  exercise with every confirmed set ("40 × 12 · 45 × 10 · 45 × 8  lb", "BW × 9", level sets
  with "lvl"), in plan order; archived exercises still appear by name. Eyebrow "Triceps before"
  in the day's tint. Tapping a day opens that session.
- Only the headline muscle; a second muscle's history is on its own preview. Days with no muscle
  (rest, nothing logged) show nothing below.

Tested on the emulator with a full imported history: Triceps logged today → screen unchanged, drag up →
Oct 27, 20, 13 with level sets; Back preview → lb sets incl. assisted pull-ups; tap Wed 28 Oct →
Back · Oct 28 session; bin on home still works with the new layout. Release checks as before
(0.11.0, code 20). Supersedes 0.10.3.

## 2026-12-22 — 0.12.0: the watch panel moves below the fold

After weeks of use the user said they never once looked at the steps on Today: "it's a waste of
information", and it crowded the space where the day ends and the history begins. They still
want the numbers kept, "in the background", reachable the same way as the history.

- `DayBodyPanel` and the Health Connect hint left the one-screen day column; they now come last,
  after "<Muscle> before" (40 dp above, same as the history). The day above the fold is only
  the headline, sentence, week strip and exercise tiles.
- History stays first below the fold: it is the thing people scroll for. A day with no history
  (rest day, a new muscle) shows the watch panel straight under the fold.
- Nothing else changed: same data, tapping the panel still opens Your body.

Tested on the emulator with a full imported history restored (Replace): Triceps today → first screen
ends at the tiles, drag up → Oct 27, 20, 13, then the watch hint last. Not re-tested with seeded
watch data (needs a debug install, which wipes the restored history); the panel's code is
unchanged, only its position. Release checks as before (0.12.0, code 21), same certificate.
