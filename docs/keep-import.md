# Importing Google Keep notes

If you have logged workouts in Google Keep (or any plain-text notes), `scripts/keep_to_backup.py`
turns them into a backup JSON the app restores from More -> Restore (Add or Replace).

```
python3 -I scripts/keep_to_backup.py path/to/notes-folder keep-import.json
```

Put one `.md` or `.txt` file per muscle group in the folder (`Chest.md`, `Tricep.md`, `Back.md`,
`Biceps.md`, `Shoulders.md`, `Legs.md`). Each file is a list of sessions, newest first:

```
10/28/2026
Lat pulldown
1st set - 100 - 12 reps
2nd set - 110 - 10 reps
3rd set - 110 - 8 reps + 2 partial
Do the same next time
```

What the parser handles: `M/D/YYYY` dates (and common typos, trailing text like `(home)`); set
lines with or without the word "reps" ("12", "12 reps", "9 and half", "L 14, R 12"); typos in
"set"; sessions that omit the first exercise name (assumed to be the usual first exercise);
`bar + 10 p each side`; qualifiers kept as per-set notes ("+2 neutral", "was hard"); advice lines
kept as session notes ("Do the same"); spelling variants of exercise names folded into canonical
ones via `ALIASES`; machine-level exercises detected from the latest sessions' loads (small numbers
-> LEVEL). Lines it cannot parse are listed at the end, so nothing is silently dropped.

Adapt `ALIASES`, `SPLIT_BY_LOAD` and `GROUP_ORDER` at the top of the script to your own notes.

To import a single muscle later without touching days already logged in the app, run the script
on a folder holding only that note and use More -> Restore -> **Add** (merge).
