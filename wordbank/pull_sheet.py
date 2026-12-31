"""Copy the published Google Sheet into the app's bundled word lists (app/src/main/assets/content).

Run this before a release so that a fresh install, with no internet, has the same words as the sheet:

  python -I wordbank/pull_sheet.py "https://docs.google.com/spreadsheets/d/e/<id>/pub?gid=<levels gid>&single=true&output=csv"

The URL is the levels tab's "Publish to web" CSV link, the same value as the app's `contentUrl`. Each other tab is
found from the gid column of the levels tab. A tab that doesn't look like a word list (wrong columns, too few rows,
an HTML error page) stops the script before anything is written.
"""
import csv
import io
import os
import re
import sys
import urllib.request

HERE = os.path.dirname(os.path.abspath(__file__))
OUT = os.path.join(HERE, "..", "app", "src", "main", "assets", "content")
NEED = {"word", "definition", "example1", "example2"}
MIN_WORDS = 10


def fetch(url):
    with urllib.request.urlopen(urllib.request.Request(url, headers={"User-Agent": "word-power-pull"}), timeout=60) as r:
        return r.read().decode("utf-8-sig")


def rows(text):
    return list(csv.DictReader(io.StringIO(text)))


def url_for(manifest_url, row, name):
    if row.get("url", "").strip():
        return row["url"].strip()
    if row.get("gid", "").strip() and re.search(r"gid=\d+", manifest_url):
        return re.sub(r"gid=\d+", "gid=" + row["gid"].strip(), manifest_url)
    return urllib.request.urljoin(manifest_url, name)


def main():
    if len(sys.argv) != 2:
        sys.exit(__doc__)
    manifest_url = sys.argv[1]
    levels_text = fetch(manifest_url)
    levels = rows(levels_text)
    if not levels or "key" not in levels[0]:
        sys.exit("The levels tab has no 'key' column: is this the levels tab's CSV link?")

    files = {"levels.csv": levels_text}
    for row in levels:
        key = row["key"].strip()
        name = "placement.csv" if key == "placement" else f"level-{key}.csv"
        text = fetch(url_for(manifest_url, row, name))
        got = rows(text)
        cols = {c.strip().lower() for c in (got[0].keys() if got else [])}
        if not NEED <= cols or len(got) < MIN_WORDS:
            sys.exit(f"{name}: doesn't look like a word list ({len(got)} rows, columns {sorted(cols)}); nothing written")
        files[name] = text
        print(f"{name}: {len(got)} words")

    for name, text in files.items():
        with open(os.path.join(OUT, name), "w", encoding="utf-8", newline="") as f:
            f.write(text.replace("\r\n", "\n").rstrip("\n") + "\n")
    print("Wrote", len(files), "files to", os.path.normpath(OUT), "- run the unit tests next.")


if __name__ == "__main__":
    main()
