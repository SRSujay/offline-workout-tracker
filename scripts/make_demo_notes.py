#!/usr/bin/env python3
"""Write made-up workout notes (20 weeks, 6 muscle groups) for trying the app or taking screenshots.

Usage:
    python3 -I scripts/make_demo_notes.py demo-notes
    python3 -I scripts/keep_to_backup.py demo-notes demo-backup.json

Then restore demo-backup.json from More -> Restore. All numbers are invented.
"""
import random
import sys
from datetime import date, timedelta
from pathlib import Path

random.seed(7)
out = Path(sys.argv[1]); out.mkdir(parents=True, exist_ok=True)
# group: file, weekday offset, [(exercise, start load, step, every_n_weeks)]
plan = {
 "Chest":     ("Chest.md", 0, [("Chest press", 60, 5, 4), ("Pec fly", 50, 5, 5)]),
 "Triceps":   ("Tricep.md", 1, [("Tricep pull down", 2, 1, 7), ("Overhead pull up", 2, 1, 8)]),
 "Back":      ("Back.md", 2, [("Lat pulldown", 80, 5, 4), ("Back rows", 70, 5, 5)]),
 "Biceps":    ("Biceps.md", 3, [("Hammer curl", 20, 2.5, 6), ("Preacher curl", 30, 5, 6)]),
 "Shoulders": ("Shoulders.md", 4, [("Shoulder press", 40, 5, 5), ("Lateral raises", 10, 2.5, 7)]),
 "Legs":      ("Legs.md", 5, [("Leg press", 140, 10, 3), ("Leg extension", 70, 5, 4)]),
}
end = date.today() - timedelta(days=date.today().weekday() + 1)  # last Sunday
start = end - timedelta(weeks=20)
monday0 = start - timedelta(days=start.weekday())
notes = ["Do the same", "Go up next time", "Felt strong", ""]
for g, (fn, off, exs) in plan.items():
    sessions = []
    for w in range(21):
        d = monday0 + timedelta(weeks=w, days=off)
        if d > end or random.random() < 0.15: continue
        lines = [f"{d.month}/{d.day}/{d.year}"]
        for name, s0, step, every in exs:
            load = s0 + step * (w // every)
            lines.append(name)
            reps = [12, random.choice([10, 11, 12]), random.choice([8, 9, 10])]
            loads = [load, load + (step if step >= 5 else 0), load + (step if step >= 5 else 0)]
            for i, (l, r) in enumerate(zip(loads, reps)):
                ln = f"{['1st','2nd','3rd'][i]} set - {l:g} - {r} reps"
                if i == 2 and random.random() < 0.2: ln += " was hard"
                lines.append(ln)
        n = random.choice(notes)
        if n: lines.append(n)
        sessions.append("\n".join(lines))
    (out / fn).write_text("\n\n".join(reversed(sessions)) + "\n")
