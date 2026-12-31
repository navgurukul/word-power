#!/usr/bin/env python3
"""Builds the five level lists from the JSON sources in wordbank/, checks every entry, and writes them as CSV:

  app/src/main/assets/content/levels.csv     the levels (names, descriptions, sample words)
  app/src/main/assets/content/placement.csv  8 clear words per level for the level test
  app/src/main/assets/content/level-N.csv    every word of level N with hi / mr / gu meanings

These CSVs are the copy that ships inside the app, and the same files are what you import into the Google
Sheet (one tab each). Run from the repo root:

  python -I wordbank/build_levels.py            (needs `pip install wordfreq` for the level split and test words)

Sources: existing_g*.json + new_g*.json + extra_g*.json (the original 1000 words, Hindi) with
levels/existing_tr_*.json (their Marathi, Gujarati and CEFR rating), and levels/lN_*.json (new words for level N).
"""
import csv, glob, io, json, os, re, sys

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
from check_entries import check, emoji_problem  # noqa: E402

OUT = os.path.join(HERE, "..", "app", "src", "main", "assets", "content")
LEVELS = [
    (1, "Starter", "First words: short and easy to picture.", "cat, cup, run, hot"),
    (2, "Basic", "Common everyday words.", "kitchen, travel, angry, always"),
    (3, "Everyday", "Useful words for daily life.", "borrow, polite, deliver, habit"),
    (4, "Confident", "Words for study, work and opinions.", "negotiate, evidence, efficient"),
    (5, "Advanced", "Words from newspapers and college books.", "inevitable, mitigate, scrutinise"),
]
# Tab ids (gid) in the "Word Power content" Google Sheet, written into levels.csv so the app can find each tab
# from the published levels tab's URL. Change them only if the tabs are recreated.
SHEET_GIDS = {1: "1387162363", 2: "963404829", 3: "1465914098", 4: "392403412", 5: "1684665021",
              "placement": "250528829"}
COLUMNS = ["word", "level", "topic", "pos", "emoji", "definition", "example1", "example2", "alt", "hi", "mr", "gu"]
# Emoji 12 and later show as empty boxes on many older phones; the checker only knows some of them.
NEW_EMOJI = [(0x1F6D5, 0x1F6D7), (0x1F6FA, 0x1F6FC), (0x1F7E0, 0x1F7EB), (0x1F90C, 0x1F90F), (0x1F93F, 0x1F93F),
             (0x1F971, 0x1F972), (0x1F977, 0x1F978), (0x1F97B, 0x1F97B), (0x1F9A3, 0x1F9A4), (0x1F9A5, 0x1F9AF),
             (0x1F9BA, 0x1F9BF), (0x1F9C3, 0x1F9CB), (0x1F9CD, 0x1F9CF), (0x1FA70, 0x1FAFF)]
TOPIC_EMOJI = ["📘", "🏠", "👪", "😊", "📚", "💼", "💬", "💡", "🌳", "🏙️"]

try:
    from wordfreq import zipf_frequency
    def zipf(w, alts=()): return max([zipf_frequency(w, "en")] + [zipf_frequency(a, "en") for a in alts])
except ImportError:
    zipf = None


def old_fixes():
    """HINDI_FIX and EMOJI_FIX from the old build script: corrections made to the original 1000 words."""
    import ast
    src = open(os.path.join(HERE, "build_wordbank.py"), encoding="utf-8").read()
    def grab(name):
        m = re.search(name + r" = (\{.*?\n\})", src, re.S)
        return ast.literal_eval(m.group(1)) if m else {}
    return grab("HINDI_FIX"), grab("EMOJI_FIX")


def too_new(e):
    return any(lo <= ord(c) <= hi for c in e for lo, hi in NEW_EMOJI)


def load(path):
    return json.load(open(path, encoding="utf-8"))


def main():
    problems = []
    words = {}  # headword -> entry (first one wins: lower level)

    # --- the original 1000 words: Hindi from existing_g*.json, Marathi/Gujarati/CEFR from levels/existing_tr_*.json
    hindi_fix, emoji_fix = old_fixes()
    tr = {}
    for p in sorted(glob.glob(os.path.join(HERE, "levels", "existing_tr_*.json"))):
        for e in load(p):
            tr[e["w"]] = e
    old = []
    seen = set()
    for p in sorted(glob.glob(os.path.join(HERE, "*_g*.json"))):
        g = int(re.search(r"_g(\d+)", p).group(1))
        for e in load(p):
            if e["w"] in seen:
                continue
            seen.add(e["w"])
            t = tr.get(e["w"])
            if not t:
                problems.append(f"{e['w']}: no Marathi/Gujarati yet - left out"); continue
            e = dict(e, topic=g, mr=t["mr"], gu=t["gu"], hi=t.get("hi_fix", hindi_fix.get(e["w"], e["hi"])),
                     emoji=emoji_fix.get(e["w"], e["emoji"]))
            old.append((e, t["cefr"]))
    if zipf is None:
        sys.exit("pip install wordfreq first: it is needed to split the original words into levels 3 and 4")
    # Level: A1-A2 -> 3; B1 -> 3 if common, else 4; B2 -> 4; C1 -> 5. Aim for about 500 in level 3.
    b1 = sorted((e for e, c in old if c == "B1"), key=lambda e: -zipf(e["w"], e.get("alt", [])))
    easy = [e for e, c in old if c in ("A1", "A2")]
    b1_to_3 = {e["w"] for e in b1[:max(0, 500 - len(easy))]}
    for e, c in old:
        e["level"] = 3 if c in ("A1", "A2") or e["w"] in b1_to_3 else 5 if c == "C1" else 4

    # --- new words, by level, plus the original ones in level order
    new = {}
    for p in sorted(glob.glob(os.path.join(HERE, "levels", "l[0-9]_*.json"))):
        lv = int(os.path.basename(p)[1])
        for e in load(p):
            new.setdefault(lv, []).append(dict(e, level=lv))
    ordered = new.get(1, []) + new.get(2, []) + sorted((e for e, _ in old), key=lambda e: e["level"]) \
        + [e for lv in sorted(new) if lv >= 3 for e in new[lv]]
    for e in ordered:
        w = e["w"]
        if w in words:
            problems.append(f"{w}: in level {words[w]['level']} and level {e['level']} - kept level {words[w]['level']}"); continue
        # Not reasons to leave a word out: a too-new emoji is swapped below, and formal Marathi often is the Hindi word.
        skip = ("already in the word bank", "unknown field", "emoji", "mr identical to hi")
        bad = [x for x in check([e], e["level"]) if not any(k in x for k in skip)]
        # The original 1000 were written to the old spec: allow their longer definitions and examples.
        if e in [o for o, _ in old]:
            bad = [x for x in bad if "longer than" not in x and "example has" not in x]
        if bad:
            problems += [f"{x} - left out" for x in bad]; continue
        if too_new(e["emoji"]) or emoji_problem(e["emoji"]):
            problems.append(f"{w}: emoji {e['emoji']} too new for old phones - replaced")
            e["emoji"] = TOPIC_EMOJI[e["topic"]]
        words[w] = e

    by_level = {n: [e for e in words.values() if e["level"] == n] for n, *_ in LEVELS}
    os.makedirs(OUT, exist_ok=True)
    for n, rows in by_level.items():
        write(os.path.join(OUT, f"level-{n}.csv"), rows)

    # --- level test: per level, 8 words typical of that level, with a clear meaning to choose: nouns, verbs and
    # adjectives only (no adverbs like "also"), from the middle of the level's frequency range (not so common they
    # are known two levels down, not so rare that a learner at the level hasn't met them). Level 1 starts with
    # short concrete words (cat, cup, hot), since the test starts there.
    placement = []
    for n, rows in by_level.items():
        pool = sorted((e for e in rows if e["pos"] != "adverb"), key=lambda e: -zipf(e["w"], e.get("alt", [])))
        if n == 1:
            # Things you can picture (animals, food, home, nature) and simple adjectives, shortest first.
            pool = sorted((e for e in pool[:200] if len(e["w"]) <= 4 and (e["pos"] == "adjective" or e["topic"] in (1, 8))),
                          key=lambda e: (len(e["w"]), -zipf(e["w"])))
        else:
            pool = pool[len(pool) // 6: len(pool) * 3 // 5]
            step = max(1, len(pool) // 24)
            pool = pool[::step]
        quota = {"noun": 4, "verb": 3, "adjective": 3}
        pick, meanings = [], set()
        for e in pool:
            if e["hi"] in meanings or sum(p["pos"] == e["pos"] for p in pick) >= quota[e["pos"]]:
                continue
            pick.append(e); meanings.add(e["hi"])
            if len(pick) == 8:
                break
        placement += pick
    write(os.path.join(OUT, "placement.csv"), placement)

    with open(os.path.join(OUT, "levels.csv"), "w", encoding="utf-8", newline="") as f:
        w = csv.writer(f)
        w.writerow(["key", "name", "description", "examples", "gid", "url"])
        for n, name, desc, ex in LEVELS:
            w.writerow([n, name, desc, ex, SHEET_GIDS.get(n, ""), ""])
        w.writerow(["placement", "Level test", "Words for the level test", "", SHEET_GIDS["placement"], ""])

    print("words per level:", {n: len(r) for n, r in by_level.items()}, "total", len(words))
    print("placement:", {n: [e["w"] for e in placement if e["level"] == n] for n in by_level})
    for p in problems:
        print("  !", p)


def write(path, rows):
    with open(path, "w", encoding="utf-8", newline="") as f:
        w = csv.writer(f)
        w.writerow(COLUMNS)
        for e in rows:
            w.writerow([e["w"], e["level"], e["topic"], e["pos"], e["emoji"], e["def"], e["ex1"], e["ex2"],
                        "|".join(e.get("alt", [])), e["hi"], e["mr"], e["gu"]])


if __name__ == "__main__":
    sys.stdout.reconfigure(encoding="utf-8")
    main()
