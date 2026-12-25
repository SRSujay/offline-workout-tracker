#!/usr/bin/env python3
"""Convert Google Keep workout notes (one note per muscle group) into a Workouts backup JSON.

Usage:
    python3 -I scripts/keep_to_backup.py path/to/notes-folder keep-import.json

Input: one .md/.txt file per muscle group (Chest.md, Tricep.md, ...). Each file is a list of
sessions, newest first:

    10/28/2026
    Weight assisted pull ups
    1st set - 50p - 9 reps
    2nd set - 50p - 7 reps + 2 neutral
    ...
    Do the same            <- a note for next time

Output: a backup in the app's JSON format (formatVersion 2) that can be restored from
More -> Restore from backup. Everything that could not be parsed is listed at the end so
nothing is silently dropped.
"""
import difflib
import json
import re
import sys
from collections import Counter, defaultdict
from datetime import date, datetime, timezone
from pathlib import Path
from statistics import median

GROUP_ORDER = ["Chest", "Triceps", "Back", "Biceps", "Shoulders", "Legs"]
FILE_TO_GROUP = {"chest": "Chest", "tricep": "Triceps", "triceps": "Triceps", "back": "Back",
                 "biceps": "Biceps", "bicep": "Biceps", "shoulders": "Shoulders", "shoulder": "Shoulders",
                 "legs": "Legs", "leg": "Legs"}

# Canonical exercise names. Keys are lower-cased, punctuation-stripped variants seen in the notes.
ALIASES = {
    # chest
    "pec fly": "Pec fly", "pec flys": "Pec fly", "pec flies": "Pec fly",
    "chest press": "Chest press", "chest press machine": "Chest press", "chest presa": "Chest press",
    "flat machine press": "Chest press", "flat press": "Chest press",
    "flat barbell": "Flat barbell press",
    # back
    "weight assisted pull ups": "Weight assisted pull ups", "weight assisted pull up": "Weight assisted pull ups",
    "weight assisted chin ups": "Weight assisted chin ups", "weight assisted chin up": "Weight assisted chin ups",
    "dumbell rows": "Dumbbell rows", "dumbbell rows": "Dumbbell rows",
    "rows": "Back rows", "row": "Back rows", "back rows": "Back rows", "row machine": "Row machine",
    "chest supported row": "Chest supported row", "lat pulldown": "Lat pulldown",
    # legs
    "extension": "Leg extension", "leg extension": "Leg extension",
    "curl": "Leg curl", "curls": "Leg curl", "leg curl": "Leg curl",
    "dumbell squats": "Dumbbell squats", "dbell squats": "Dumbbell squats", "dumbbell squats": "Dumbbell squats",
    "squats": "Dumbbell squats", "squat machine": "Squat machine", "leg press": "Leg press",
    # shoulders
    "lateral raises": "Lateral raises", "side raises": "Lateral raises",
    "shoulder press": "Shoulder press", "dumbell shoulder press": "Shoulder press",
    "shoulder dumbell press": "Shoulder press", "dumbbell shoulder press": "Shoulder press",
    "face pulls": "Face pulls",
    # triceps
    "tricep pull down": "Tricep pull down", "tricep pull downs": "Tricep pull down", "tricep pulldown": "Tricep pull down",
    "tricep overhead pull up": "Overhead pull up", "tricep overhead pull ups": "Overhead pull up",
    "overhead pull up": "Overhead pull up", "overhead pull ups": "Overhead pull up",
    "tricep cable overhead pull ups": "Overhead pull up",
    "tricep overhead extension": "Overhead extension", "tricep overhead extention": "Overhead extension",
    "tricep extension machine": "Tricep extension machine", "tricep extnsion": "Tricep extension machine",
    "tricep extension": "Tricep extension machine", "dips": "Dips", "dip": "Dips",
    "pull downs": "Tricep pull down", "tricep pull downs both hands": "Tricep pull down",
    "tricep cable overhead pull down both hands": "Overhead pull up",
    "tricep hammer strength seated dip": "Seated dip machine", "tricep hammer seated dip": "Seated dip machine",
    "tricep seated dip": "Seated dip machine", "tricep seated dips": "Seated dip machine",
    # shoulders, more
    "rear deltoid machine": "Rear delt machine", "read deltoid": "Rear delt machine", "rear deltoids": "Rear delt machine",
    "rear dets": "Rear delt machine", "rear delts": "Rear delt machine", "shrugs": "Shrugs",
    "shoulder press with dumbles home": "Shoulder press", "shoulder press machine": "Shoulder press machine",
    # legs, more
    "kaff machine": "Calf machine", "calf machine": "Calf machine",
    # back, more
    "fixed pulldown": "Lat pulldown", "lat pulldown not fixed machine": "Lat pulldown",
    "back rows with machine": "Back rows", "back machine": "Back rows", "lower back machine": "Lower back machine",
    "lower back extension": "Lower back machine", "cable row": "Cable row",
    "cross body lat pull around": "Cross body lat pull around",
    # biceps (note re-pasted 2026-11-05). "Bicep curl" is a cable machine (levels
    # 4-5); the older dumbbell/machine entries in pounds are split off by load below.
    "hammer curls": "Hammer curl", "hamer curls": "Hammer curl", "hammer curl": "Hammer curl",
    "beigien bicep curls": "Bicep curl", "beigien cable curls": "Bicep curl", "bicep cable curls": "Bicep curl",
    "bicep curls": "Bicep curl", "bicep curl": "Bicep curl",
    "bicep dumbell curls": "Bicep dumbbell curl", "bicep dumbel curls": "Bicep dumbbell curl",
    "bicep dumber curls": "Bicep dumbbell curl", "bicep dumbbell curls": "Bicep dumbbell curl",
    "bicep machine curl": "Bicep machine curl", "bicep machine curls": "Bicep machine curl",
    "bicep ez bar": "EZ bar curl", "bicep ez bar curl": "EZ bar curl",
    "bicep extended curl": "Bicep extended curl", "bicep extended curls": "Bicep extended curl", "bicep extended curla": "Bicep extended curl",
    "bicep bench supported preacher curls": "Preacher curl", "cable back curls": "Cable back curl",
}
# Same name, two machines: when every set of "Bicep curl" in a session is over 10 it was the
# dumbbell/pin-loaded version in pounds, not the cable machine's level.
SPLIT_BY_LOAD = {("Biceps", "Bicep curl"): (10, "Bicep dumbbell curl")}
# Lines that are notes-to-self, never an exercise heading.
NOTE_LINE_RE = re.compile(r"^(do |make |increase|decrease|try |next time|same|keep|go |use |was |felt |reduce|stay)", re.IGNORECASE)

DATE_RE = re.compile(r"^\s*(\d{1,4})/(\d{1,2})/(\d{2,4})\b(.*)$")
# "1020/2026": the slash between month and day was dropped
DATE_NOSLASH_RE = re.compile(r"^\s*(\d{1,2})(\d{2})/(\d{4})\s*$")
# "1st set", "1 st set", "2ns set", "1st aet", "1st swt": the word after the ordinal is 3 letters
SET_RE = re.compile(r"^\s*(\d+)\s*(?:st|nd|rd|th|ns|s)?\s*(?:set|aet|swt|srt|sey|ser)s?\b[\s.:\-]*(.*)$", re.IGNORECASE)
# a set line that forgot the word "set": "0p - 12 reps"
BARE_SET_RE = re.compile(r"^\s*(\d+(?:\.\d+)?)\s*(?:p|pounds?|lbs?)?\s*-\s*\d+", re.IGNORECASE)
WEIGHT_RE = re.compile(r"^\s*(\d+(?:\.\d+)?)\s*(p|lb|lbs|pounds?)?\b", re.IGNORECASE)
BAR_RE = re.compile(r"^\s*bar\s*\+\s*(\d+(?:\.\d+)?)\s*p?\s*(?:each side|per side|a side)?", re.IGNORECASE)
REPS_RE = re.compile(r"(\d+)\s*(?:reps?|repa|rreps|resps|rwpa|eps|r)\b", re.IGNORECASE)
LEADING_NUM_RE = re.compile(r"^\s*[LR]?\s*(\d+)\b(.*)$", re.IGNORECASE)
CANONICAL = sorted(set(ALIASES.values()))


def norm_name(raw: str) -> str:
    key = re.sub(r"\(.*?\)", " ", raw.lower())          # drop "(home)", "(seperate)"
    key = re.sub(r"[^a-z0-9 ]+", " ", key)
    key = re.sub(r"\s+", " ", key).strip()
    if key in ALIASES:
        return ALIASES[key]
    # typo tolerance: "shpulder press" -> "shoulder press"
    close = difflib.get_close_matches(key, list(ALIASES.keys()), n=1, cutoff=0.8)
    if close:
        return ALIASES[close[0]]
    close = difflib.get_close_matches(key, [c.lower() for c in CANONICAL], n=1, cutoff=0.8)
    if close:
        return next(c for c in CANONICAL if c.lower() == close[0])
    return key.capitalize()


def parse_date(line: str):
    """Returns (date, trailing_note) or None."""
    m = DATE_RE.match(line)
    if not m:
        m2 = DATE_NOSLASH_RE.match(line)
        if not m2:
            return None
        mm, dd, yyyy, tail = m2.group(1), m2.group(2), m2.group(3), ""
    else:
        mm, dd, yyyy, tail = m.groups()
    if len(mm) == 4:          # "1020/2026" typo -> 10/20/2026
        mm, dd = mm[:2], mm[2:]
    if len(yyyy) == 2:
        yyyy = "20" + yyyy
    try:
        return date(int(yyyy), int(mm), int(dd)), tail.strip(" -:()")
    except ValueError:
        return None


def parse_set(rest: str):
    """'50p - 7 reps + 2 neutral' -> (50.0, 7, '+2 neutral').
    Returns (weight, reps, note); weight or reps may be None when the line does not say."""
    parts = [p.strip() for p in re.split(r"\s+-\s+|\s-\s|\s+–\s+|(?<=\dp)-(?=\d)", rest) if p.strip()]
    if not parts:
        return None, None, ""
    weight, note_bits = None, []
    bm = BAR_RE.match(parts[0])
    wm = WEIGHT_RE.match(parts[0])
    if bm:
        weight = float(bm.group(1)); note_bits.append("each side on bar")
        tail = " ".join(parts[1:])
    elif wm and not REPS_RE.match(parts[0]) and len(parts) > 1:
        weight = float(wm.group(1))
        tail = " ".join(parts[1:])
    elif wm and len(parts) == 1 and REPS_RE.search(parts[0]) is None and parts[0][wm.end():].strip() == "":
        weight = float(wm.group(1)); tail = ""          # "3rd set - 40p -"
    else:
        tail = " ".join(parts)                          # "1st set - 12 reps" (no weight written)
    reps = None
    rm = REPS_RE.search(tail)
    if rm:
        reps = int(rm.group(1))
        note = (tail[:rm.start()] + " " + tail[rm.end():]).strip()
    else:
        lm = LEADING_NUM_RE.match(tail)
        if lm:
            reps, note = int(lm.group(1)), lm.group(2).strip()
        else:
            note = tail.strip()
    note = " ".join(note_bits + [note]).strip()
    note = re.sub(r"^\s*(and|plus|\+)\s*", "+", note).strip(" -,")
    note = re.sub(r"\s+", " ", note)
    return weight, reps, note


def parse_file(path: Path, group: str, report: list):
    sessions = []          # dicts: date, exercises: [(name, [(w, r, note)])], note
    current = None
    current_ex = None
    usual_first = None     # the exercise the note usually starts with; used when a session omits the heading
    pending_note_lines = []   # notes seen before the first date belong to the first session
    for lineno, raw in enumerate(path.read_text(encoding="utf-8", errors="replace").splitlines(), 1):
        line = raw.replace("\u00a0", " ").strip()
        if not line:
            continue
        d = parse_date(line)
        if d:
            if current is not None and current["exercises"] and current["exercises"][0][1]:
                usual_first = current["exercises"][0][0]
            current = {"date": d[0], "exercises": [], "note": d[1]}
            if pending_note_lines and not sessions:
                current["note"] = " ".join(pending_note_lines + ([d[1]] if d[1] else []))
                pending_note_lines = []
            sessions.append(current)
            current_ex = None
            continue
        if re.match(r"^\s*\d{1,4}/\d{1,2}/\d{2,4}", line):
            report.append(f"{path.name}:{lineno}: unreadable date '{line}'")
            current = None
            continue
        sm = SET_RE.match(line)
        bare = BARE_SET_RE.match(line) if (sm is None and current_ex is not None) else None
        if (sm or bare) and current is not None:
            if current_ex is None:
                name = usual_first or "Unnamed exercise"
                report.append(f"{path.name}:{lineno}: sets with no exercise name, assumed '{name}'")
                current_ex = (name, [])
                current["exercises"].append(current_ex)
            w, r, note = parse_set(sm.group(2) if sm else line)
            if r is None:
                report.append(f"{path.name}:{lineno}: set without reps, skipped '{line}'")
                continue
            if w is None:
                w = 0.0
                note = (note + " (no weight written)").strip()
            current_ex[1].append((w, r, note))
            continue
        # An exercise heading or a note. Headings are followed by set lines; anything that
        # ends up with no sets is demoted to a session note below.
        if current is None:
            pending_note_lines.append(line)
            continue
        if NOTE_LINE_RE.match(line):
            current["note"] = (current["note"] + " " + line).strip()
            continue
        current_ex = (norm_name(line), [])
        current["exercises"].append(current_ex)
    today = date.today()
    for i, s in enumerate(sessions):
        if s["date"] > today:
            # A typo'd year ("2206", "2027"). Borrow the year of the newer neighbour in the file,
            # or of the older one; the notes are only loosely ordered, so touch nothing else.
            ref = sessions[i - 1]["date"] if i > 0 else next((x["date"] for x in sessions[i + 1:] if x["date"] <= today), today)
            fixed = s["date"].replace(year=ref.year)
            if fixed > today:
                fixed = fixed.replace(year=ref.year - 1)
            report.append(f"{path.name}: date {s['date']} is in the future, read as {fixed}")
            s["date"] = fixed
    for s in sessions:
        kept, notes = [], []
        for name, sets in s["exercises"]:
            (kept if sets else notes).append((name, sets))
        s["exercises"] = kept
        if notes:
            s["note"] = (" ".join([s["note"]] + [n for n, _ in notes])).strip()
    return sessions


def main(src_dir: str, out_path: str):
    src = Path(src_dir)
    report = []
    groups = {g: [] for g in GROUP_ORDER}
    for f in sorted(src.iterdir()):
        if f.suffix.lower() not in (".md", ".txt"):
            continue
        key = f.stem.lower()
        group = FILE_TO_GROUP.get(key)
        if not group:
            report.append(f"{f.name}: unknown muscle group, skipped")
            continue
        if f.stat().st_size == 0:
            report.append(f"{f.name}: file is empty")
            continue
        groups[group] = parse_file(f, group, report)

    # ---- build backup ----
    now = datetime.now(timezone.utc).isoformat().replace("+00:00", "Z")
    muscle_groups, exercises, sessions, sets = [], [], [], []
    ex_ids = {}                      # (group, name) -> id
    ex_weights = defaultdict(list)   # id -> weights, for the load-kind guess
    next_group, next_ex, next_session, next_set = 1, 1, 1, 1
    for gi, g in enumerate(GROUP_ORDER):
        gid = next_group; next_group += 1
        muscle_groups.append({"id": gid, "name": g, "sortOrder": gi})
        merged = {}
        for s_ in groups[g]:
            if s_["date"] in merged:
                merged[s_["date"]]["exercises"] += s_["exercises"]
                merged[s_["date"]]["note"] = (merged[s_["date"]]["note"] + " " + s_["note"]).strip()
                report.append(f"{g}: two entries dated {s_['date']}, merged into one session")
            else:
                merged[s_["date"]] = s_
        g_sessions = sorted(merged.values(), key=lambda s: s["date"])
        latest_names = [n for n, _ in groups[g][0]["exercises"]] if groups[g] else []
        for s in g_sessions:
            sid = next_session; next_session += 1
            sessions.append({"id": sid, "muscleGroupId": gid, "date": s["date"].isoformat(),
                             "createdAt": int(datetime(s["date"].year, s["date"].month, s["date"].day).timestamp() * 1000),
                             "note": s["note"]})
            by_name = defaultdict(list)
            for name, ex_sets in s["exercises"]:
                split = SPLIT_BY_LOAD.get((g, name))
                if split and ex_sets and all(w > split[0] for w, _, _ in ex_sets):
                    name = split[1]
                by_name[name] += ex_sets
            for name, ex_sets in by_name.items():
                key = (g, name)
                if key not in ex_ids:
                    ex_ids[key] = next_ex; next_ex += 1
                    exercises.append({"id": ex_ids[key], "muscleGroupId": gid, "name": name,
                                      "sortOrder": len([e for e in exercises if e["muscleGroupId"] == gid]),
                                      "defaultSets": 3, "archived": True, "loadKind": "LB"})
                eid = ex_ids[key]
                for i, (w, r, note) in enumerate(ex_sets):
                    ex_weights[eid].append((s["date"], w))
                    sets.append({"id": next_set, "sessionId": sid, "exerciseId": eid, "setIndex": i,
                                 "weightLb": w, "reps": r, "note": note})
                    next_set += 1
        # The exercises used in the most recent session stay active; everything else is archived.
        for e in exercises:
            if e["muscleGroupId"] == gid and e["name"] in latest_names:
                e["archived"] = False
        if not groups[g]:
            # No notes for this group: seed the v1 defaults so the day is not empty.
            for i, name in enumerate(["Bicep curl", "Hammer curl"] if g == "Biceps" else []):
                exercises.append({"id": next_ex, "muscleGroupId": gid, "name": name, "sortOrder": i,
                                  "defaultSets": 3, "archived": False, "loadKind": "LB"})
                next_ex += 1
    for e in exercises:
        # Judge by how the exercise is done *now*: the loads of its latest three sessions. Lateral
        # raises were 12.5-17.5 lb dumbbells for months and are level 2 on a cable machine today;
        # a median over all time called that pounds.
        dated = sorted(ex_weights.get(e["id"], []), key=lambda dw: dw[0])
        recent_dates = sorted({d for d, _ in dated})[-3:]
        ws = [w for d, w in dated if d in recent_dates and w > 0]
        if ws and median(ws) <= 10:
            e["loadKind"] = "LEVEL"
        if e["name"] == "Dips":
            e["loadKind"] = "BODYWEIGHT"

    backup = {"formatVersion": 2, "exportedAt": now, "muscleGroups": muscle_groups,
              "exercises": exercises, "sessions": sessions, "sets": sets}
    Path(out_path).parent.mkdir(parents=True, exist_ok=True)
    Path(out_path).write_text(json.dumps(backup, indent=2), encoding="utf-8")

    # ---- summary ----
    per_group = Counter(s["muscleGroupId"] for s in sessions)
    print(f"Wrote {out_path}")
    print(f"  sessions: {len(sessions)}   sets: {len(sets)}   exercises: {len(exercises)}")
    for mg in muscle_groups:
        names = [f"{e['name']}{'' if not e['archived'] else ' (archived)'} [{e['loadKind']}]"
                 for e in exercises if e["muscleGroupId"] == mg["id"]]
        print(f"  {mg['name']:<10} {per_group[mg['id']]:>3} sessions   " + "; ".join(names))
    if report:
        print(f"\n{len(report)} lines need a look:")
        for r in report:
            print("  " + r)
    return 0


if __name__ == "__main__":
    if len(sys.argv) != 3:
        print(__doc__)
        sys.exit(2)
    sys.exit(main(sys.argv[1], sys.argv[2]))
