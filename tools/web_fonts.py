"""Builds the fonts the web app needs (webApp/src/wasmJsMain/composeResources/files).

A browser canvas has no fonts of its own for Indian scripts or emoji, so the web app carries them:
  NotoSansDevanagari-{Regular,Bold}.ttf, NotoSansGujarati-{Regular,Bold}.ttf: static instances of Google Fonts'
    variable Noto Sans (Hindi and Marathi share Devanagari).
  emoji.ttf: Noto Color Emoji (COLRv1), cut down to exactly the emoji the app shows (word lists and screens): the text
    is shaped with HarfBuzz and only the glyphs it uses are kept, so ZWJ sequences the app never shows (families,
    skin tones, professions) stay out and the file stays small.
All are under the SIL Open Font License (OFL.txt beside them).

Run again when new emoji appear in the lists or screens:
  python -m pip install fonttools brotli uharfbuzz
  python tools/web_fonts.py <folder with the downloaded fonts>
To re-cut only the emoji font (from the full download or from the current emoji.ttf, which holds every glyph needed):
  python tools/web_fonts.py --emoji <emoji font>
The folder needs NotoSansDevanagari[wdth,wght].ttf, NotoSansGujarati[wdth,wght].ttf and NotoColorEmoji-Regular.ttf
from github.com/google/fonts (ofl/notosansdevanagari, ofl/notosansgujarati, ofl/notocoloremoji).
"""
import pathlib
import re
import sys

from fontTools import subset
from fontTools.ttLib import TTFont
from fontTools.varLib import instancer
import uharfbuzz as hb

ROOT = pathlib.Path(__file__).resolve().parent.parent
OUT = ROOT / "webApp/src/wasmJsMain/composeResources/files"
# Where the app's text comes from: the bundled lists and every screen's source.
SOURCES = [ROOT / "app/src/main/assets", ROOT / "shared/src/commonMain"]


def used_chars() -> set[int]:
    chars: set[int] = set()
    for base in SOURCES:
        for p in base.rglob("*"):
            if p.suffix in (".csv", ".kt", ".xml", ".txt") and p.is_file():
                chars.update(ord(c) for c in p.read_text(encoding="utf-8", errors="ignore") if ord(c) > 0x7F)
    return chars


def static(src: pathlib.Path, name: str) -> None:
    for weight, style in ((400, "Regular"), (700, "Bold")):
        f = instancer.instantiateVariableFont(TTFont(src), {"wght": weight, "wdth": 100})
        f.save(OUT / f"{name}-{style}.ttf")


# Characters that only build an emoji sequence: joiner, variation selector, keycap, skin tones, flag tags.
JOINERS = {0x200D, 0xFE0F, 0x20E3, *range(0x1F3FB, 0x1F400), *range(0xE0020, 0xE0080)}


def emoji_runs(cmap: dict[int, str]) -> set[str]:
    """Every run of emoji in the app's text, as written (so sequences such as 🧑‍🍳 stay whole)."""
    def emoji(c: str) -> bool:
        return (ord(c) > 0x7F and ord(c) in cmap) or ord(c) in JOINERS
    runs: set[str] = set()
    for base in SOURCES:
        for p in base.rglob("*"):
            if p.suffix in (".csv", ".kt", ".xml", ".txt") and p.is_file():
                text = p.read_text(encoding="utf-8", errors="ignore")
                runs.update(m.group(0) for m in re.finditer(r"[0-9#*]\ufe0f?\u20e3", text))
                run = ""
                for c in text + "\n":
                    if emoji(c):
                        run += c
                    elif run:
                        if any(ord(x) not in JOINERS for x in run):
                            runs.add(run)
                        run = ""
    return runs


def cut_emoji(src: pathlib.Path) -> None:
    font = TTFont(src)
    cmap = font.getBestCmap()
    runs = emoji_runs(cmap)
    # Shape each run as a browser would and keep the glyphs it draws with, nothing more.
    blob = hb.Blob.from_file_path(str(src))
    hbfont = hb.Font(hb.Face(blob))
    order = font.getGlyphOrder()
    glyphs: set[str] = set()
    # Every prefix too: a sequence such as 1️⃣ or 👩‍⚕️ is built in steps, through glyphs the finished text doesn't show.
    for run in runs:
        for end in range(1, len(run) + 1):
            buf = hb.Buffer()
            buf.add_str(run[:end])
            buf.guess_segment_properties()
            hb.shape(hbfont, buf)
            glyphs.update(order[i.codepoint] for i in buf.glyph_infos)
    glyphs.discard(".notdef")
    if "SVG " in font:
        del font["SVG "]  # the COLRv1 table draws them; the SVG copy only adds size
    opts = subset.Options()
    opts.layout_features = ["*"]
    opts.layout_closure = False  # no sequences beyond the shaped ones
    s = subset.Subsetter(opts)
    s.populate(glyphs=sorted(glyphs), unicodes=sorted(c for r in runs for c in map(ord, r) if c in cmap))
    s.subset(font)
    font.save(OUT / "emoji.ttf")
    print(f"emoji.ttf: {len(runs)} emoji runs, {len(glyphs)} glyphs")


def main(folder: str) -> None:
    src = pathlib.Path(folder)
    OUT.mkdir(parents=True, exist_ok=True)
    static(src / "NotoSansDevanagari[wdth,wght].ttf", "NotoSansDevanagari")
    static(src / "NotoSansGujarati[wdth,wght].ttf", "NotoSansGujarati")
    cut_emoji(src / "NotoColorEmoji-Regular.ttf")
    for p in sorted(OUT.glob("*.ttf")):
        print(f"{p.name}: {p.stat().st_size // 1024} KB")


if __name__ == "__main__":
    if sys.argv[1] == "--emoji":
        src = pathlib.Path(sys.argv[2]).resolve()
        cut_emoji(src)
        print(f"emoji.ttf: {(OUT / 'emoji.ttf').stat().st_size // 1024} KB")
    else:
        main(sys.argv[1])
