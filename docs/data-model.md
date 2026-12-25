# Data model

Four tables in a local Room (SQLite) database, `workouts.db`.

| Table | One row is | Key columns |
|---|---|---|
| `muscle_groups` | A training day (Chest, Triceps, Back, Biceps, Shoulders, Legs) | name, sortOrder |
| `exercises` | An exercise that belongs to one day | muscleGroupId, name, sortOrder, defaultSets, archived |
| `sessions` | One visit to the gym for one day | muscleGroupId, date (epoch day), note |
| `sets` | One set | sessionId, exerciseId, setIndex, weightLb, reps, done |

## How logging works

- Opening a day creates today's session if none exists. For every active exercise it inserts
  "suggestion" rows (`done = 0`) copied from the last time that exercise was confirmed.
  If an exercise has never been done, it inserts `defaultSets` empty rows.
- Typing a weight or rep count updates the row immediately. Tapping the check marks `done = 1`.
- Only `done = 1` rows count anywhere else: home-screen "last done", history, exports.
- Sessions from earlier days with zero confirmed sets are deleted at app start.

## Why archive, not delete, exercises

Deleting an exercise would cascade-delete its sets and destroy history. Archiving hides it from
the day screen but keeps every past set.

## Export format

`Backup` in `data/Backup.kt`. Plain JSON with one array per table, ISO dates, only confirmed sets.
Importing replaces the whole database inside a transaction and keeps the original ids.
