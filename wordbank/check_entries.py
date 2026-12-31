#!/usr/bin/env python3
"""Checks word entries against SPEC_LEVELS.md.

  python -I wordbank/check_entries.py FILE.json [--level N] [--exclude words.txt ...]

Prints one line per problem and a summary; exits 1 if anything is wrong.
Used by the content writers and by build_levels.py, so every published word passed the same checks.
"""
import json, re, sys

POS = {"noun", "verb", "adjective", "adverb"}
TOPICS = 10
DEVANAGARI = re.compile(r"[ऀ-ॿ]")
GUJARATI = re.compile(r"[઀-૿]")
LATIN = re.compile(r"[A-Za-z]")
NEWER_THAN_11 = {0x1F971, 0x1F972, 0x1F9A5, 0x1F9CD, 0x1F9C8, 0x1F9CA, 0x1F93F, 0x1F90F, 0x1F6D5}
FUNCTION_WORDS = set("""the a an of and or but if to in on at by for with from as is am are was were be been being
it its this that these those he she we they you i me him her us them my your his our their can could will would
shall should may might must do does did not no yes so than then there here what who whom which when where why how""".split())


def emoji_problem(e: str) -> str | None:
    if not e or not e.strip():
        return "emoji missing"
    cps = [ord(c) for c in e]
    if any(c >= 0x1FA70 or c in NEWER_THAN_11 for c in cps):
        return f"emoji {e} too new for old phones"
    if 0x200D in cps and any(c in (0x1F4AB, 0x1F4A8, 0x1F525, 0x1F9D1) for c in cps):
        return f"emoji sequence {e} too new"
    if any(0x41 <= c <= 0x7A for c in cps):
        return f"emoji {e} has letters"
    return None


def example_problems(w: str, s: str, level: int | None, alts: list[str]) -> list[str]:
    out = []
    if s.count("{") != 1 or s.count("}") != 1:
        return [f"needs exactly one {{word}}: {s}"]
    m = re.fullmatch(r"(.*)\{(.+?)\}(.*)", s)
    if not m:
        return [f"bad braces: {s}"]
    pre, form, _ = m.groups()
    if not pre.strip():
        out.append(f"braced word is first: {s}")
    if not re.fullmatch(r"[A-Za-z']+", form):
        out.append(f"braced text '{form}' is not one word")
    f = form.lower()
    if not (f.startswith(w[:3]) or any(f.startswith(a[:3]) for a in alts) or len(w) <= 3 or f in IRREGULAR.get(w, ())):
        out.append(f"braced '{form}' doesn't look like '{w}' (add it to IRREGULAR if it is an irregular form)")
    n = len(re.findall(r"[A-Za-z']+", s.replace("{", "").replace("}", "")))
    lo, hi = (3, 10) if level in (1, 2) else (5, 16)
    if not lo <= n <= hi:
        out.append(f"example has {n} words (want {lo}-{hi}): {s}")
    if "’" in s or "‘" in s or "“" in s:
        out.append(f"curly quotes: {s}")
    return out


IRREGULAR = {
    "run": {"ran"}, "sit": {"sat"}, "eat": {"ate", "eaten"}, "see": {"saw", "seen"}, "go": {"went", "gone"},
    "buy": {"bought"}, "fly": {"flew", "flies"}, "swim": {"swam"}, "sing": {"sang", "sung"}, "drink": {"drank"},
    "write": {"wrote", "written"}, "ride": {"rode"}, "drive": {"drove"}, "throw": {"threw"}, "catch": {"caught"},
    "teach": {"taught"}, "think": {"thought"}, "bring": {"brought"}, "fight": {"fought"}, "sell": {"sold"},
    "tell": {"told"}, "feel": {"felt"}, "keep": {"kept"}, "sleep": {"slept"}, "leave": {"left"}, "lose": {"lost"},
    "pay": {"paid"}, "say": {"said"}, "hear": {"heard"}, "stand": {"stood"}, "begin": {"began", "begun"},
    "fall": {"fell"}, "take": {"took"}, "give": {"gave"}, "come": {"came"}, "make": {"made"}, "find": {"found"},
    "hold": {"held"}, "draw": {"drew"}, "grow": {"grew"}, "blow": {"blew"}, "know": {"knew"}, "wake": {"woke"},
    "send": {"sent"}, "spend": {"spent"}, "build": {"built"}, "lend": {"lent"}, "meet": {"met"}, "feed": {"fed"},
    "hide": {"hid", "hidden"}, "bite": {"bit", "bitten"}, "shake": {"shook"}, "steal": {"stole"}, "wear": {"wore"},
    "tear": {"tore", "torn"}, "choose": {"chose"}, "freeze": {"froze", "frozen"}, "forget": {"forgot"},
    "lie": {"lay", "lying"}, "lay": {"laid"}, "shine": {"shone"}, "shoot": {"shot"}, "light": {"lit"},
    "lead": {"led"}, "seek": {"sought"}, "strike": {"struck"}, "stick": {"stuck"}, "swing": {"swung"},
    "withdraw": {"withdrew"}, "overcome": {"overcame"}, "undergo": {"underwent"}, "arise": {"arose"},
    "forgive": {"forgave"}, "understand": {"understood"}, "mean": {"meant"}, "deal": {"dealt"}, "dig": {"dug"},
    "hang": {"hung"}, "sink": {"sank"}, "spread": {"spread"}, "bleed": {"bled"}, "flee": {"fled"},
    "sweep": {"swept"}, "weep": {"wept"}, "bend": {"bent"}, "rise": {"rose", "risen"}, "beat": {"beaten"},
    "good": {"better", "best"}, "bad": {"worse", "worst"}, "mouse": {"mice"}, "child": {"children"},
    "foot": {"feet"}, "tooth": {"teeth"}, "man": {"men"}, "woman": {"women"}, "person": {"people"},
    "knife": {"knives"}, "leaf": {"leaves"}, "wife": {"wives"}, "thief": {"thieves"}, "shelf": {"shelves"},
    "mislead": {"misled"}, "foresee": {"foresaw"}, "undertake": {"undertook"}, "uphold": {"upheld"},
}


def check(entries, level=None, exclude=()):
    problems, seen = [], set()
    for i, e in enumerate(entries):
        w = str(e.get("w", "")).strip()
        tag = w or f"#{i}"
        errs = []
        if not re.fullmatch(r"[a-z]+", w):
            errs.append("headword must be one lowercase word")
        if w in FUNCTION_WORDS:
            errs.append("function word")
        if w in seen:
            errs.append("duplicate in this file")
        if w in exclude:
            errs.append("already in the word bank (exclusion list)")
        seen.add(w)
        if e.get("pos") not in POS:
            errs.append(f"pos '{e.get('pos')}'")
        t = e.get("topic")
        if not isinstance(t, int) or not 0 <= t < TOPICS:
            errs.append(f"topic '{t}'")
        p = emoji_problem(str(e.get("emoji", "")))
        if p:
            errs.append(p)
        d = str(e.get("def", ""))
        if not d.strip():
            errs.append("def missing")
        elif w in re.split(r"[^a-z]+", d.lower()):
            errs.append(f"def contains the word: {d}")
        else:
            max_words = 8 if level in (1, 2) else 12
            if len(d.split()) > max_words:
                errs.append(f"def longer than {max_words} words: {d}")
        if e.get("pos") == "verb" and d and not d.lower().startswith("to "):
            errs.append(f"verb def should start with 'to': {d}")
        for lang, script in (("hi", DEVANAGARI), ("mr", DEVANAGARI), ("gu", GUJARATI)):
            v = str(e.get(lang, ""))
            if not v.strip():
                errs.append(f"{lang} missing")
            elif not script.search(v) or LATIN.search(v):
                errs.append(f"{lang} must be in its own script with no Latin letters: {v}")
        if e.get("hi") and e.get("mr") and e["hi"] == e["mr"] and len(e["hi"]) > 6:
            errs.append(f"mr identical to hi ({e['mr']}): check it is really Marathi")
        alts = [a.lower() for a in e.get("alt", [])]
        exs = [str(e.get("ex1", "")), str(e.get("ex2", ""))]
        for s in exs:
            errs += example_problems(w, s, level, alts)
        if exs[0] == exs[1]:
            errs.append("ex1 and ex2 identical")
        for k in e:
            if k not in {"w", "pos", "emoji", "topic", "def", "hi", "mr", "gu", "ex1", "ex2", "alt", "level"}:
                errs.append(f"unknown field '{k}'")
        problems += [f"{tag}: {x}" for x in errs]
    return problems


def main(argv):
    if not argv:
        print(__doc__); return 2
    path, level, exclude = argv[0], None, set()
    i = 1
    while i < len(argv):
        if argv[i] == "--level":
            level = int(argv[i + 1]); i += 2
        elif argv[i] == "--exclude":
            for line in open(argv[i + 1], encoding="utf-8"):
                exclude.update(x.strip() for x in line.split(",") if x.strip())
            i += 2
        else:
            print("unknown argument", argv[i]); return 2
    entries = json.load(open(path, encoding="utf-8"))
    problems = check(entries, level, exclude)
    for p in problems:
        print(p)
    print(f"{len(entries)} entries, {len(problems)} problems")
    return 1 if problems else 0


if __name__ == "__main__":
    sys.stdout.reconfigure(encoding="utf-8")
    sys.exit(main(sys.argv[1:]))
