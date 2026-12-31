# Word lists

The app's words live in a Google Sheet, **Word Power content**, with one tab per list:

| Tab | What it holds |
|---|---|
| `levels` | One row per level (name, description, sample words) plus a `placement` row. The `gid` column says which tab holds each list. |
| `placement` | The words for the level test: 8 per level, easy to hard. |
| `level-1` … `level-5` | The words for each level. |

Levels: 1 Starter (pre-A1, about 480 words), 2 Basic (A1, about 390), 3 Everyday (A2, 500), 4 Confident (B1, about 480), 5 Advanced (B2–C1, about 510).

## How the app gets the words

1. A copy of every tab is built into the app (`app/src/main/assets/content/*.csv`), so it works offline from the first launch.
2. If the app was built with `contentUrl` set, it downloads from the sheet:
   - the level test and the learner's level, when they choose a language;
   - the new level's tab, when they move up or down in Settings;
   - everything they have, when they tap **Update now** in Settings.
3. A download replaces the saved copy only if it looks like a word list (right columns, at least 10 rows). A failed download, an HTML error page or a broken tab leaves the old words in place.

Every tab carries all the meaning columns (`hinglish`, `hi`, `mr`, `gu`), so changing language needs no new word download.

Meanings are in simple English (the `definition` column) unless the learner picks another language on the first screen or later in Settings. English is picked by default. `hinglish` is the Hindi meaning in English letters, the way people type Hindi on their phones (`udhaar lena`); `hi` is the same in Devanagari (`उधार लेना`).

## Columns in a level tab

`word, level, topic, group, pos, emoji, definition, example1, example2, alt, hinglish, hi, mr, gu`

- `example1` and `example2` mark the word with braces, in the form used: `Two {cats} drink milk.`
- `group` is the word's topic group (`feelings`, `food`, `work`…; the list is in [GROUPS.md](GROUPS.md)). The app organises everything inside a level by it.
- `topic` is the older 0–9 theme (see `TOPIC_NAMES` in `data/Models.kt`), still read by app versions before 1.2.3; `pos` is noun, verb, adjective or adverb.
- `alt` holds other accepted answers, separated by `|`.
- `hinglish` uses plain English letters only (no accents), one or two meanings separated by ", ", kept in step with `hi`. An English loanword stays in English (`TV`, `bus`).
- A row with no word, definition or braced examples is skipped. The app also checks the lists in its unit tests (`WordBankTest`).

## Publishing the sheet (one-time)

1. In the sheet: **File → Share → Publish to web**. Choose **Entire document** and **Comma-separated values (.csv)**, then **Publish**.
2. Choose the `levels` tab in the same dialog and copy its link. It looks like
   `https://docs.google.com/spreadsheets/d/e/2PACX-…/pub?gid=1772681828&single=true&output=csv`.
3. Put it in `gradle.properties`:
   ```
   contentUrl=https://docs.google.com/spreadsheets/d/e/2PACX-…/pub?gid=1772681828&single=true&output=csv
   ```
   The app swaps the `gid` in that link for each tab's gid from the `levels` tab.

Published CSVs can be read by anyone with the link, and Google may take up to about 5 minutes to show an edit.

## Changing words

- Edit the sheet. Learners get the change the next time they change language or level, or tap **Update now**.
- Before a release, copy the sheet into the app and run the tests:
  ```
  python -I wordbank/pull_sheet.py "<the levels tab's CSV link>"
  ./gradlew testDebugUnitTest
  ```
- Adding a level means a new `level-6` tab, a row in `levels`, and a new `DEFAULT_LEVELS` entry in `data/Models.kt`.

## How the lists were first built

`build_levels.py` built the first version of the CSVs from the JSON files here (it needs `pip install wordfreq`):

- the original 1000 words (`existing_g*.json`, `new_g*.json`, `extra_g*.json` with Hindi), split into levels 3 and 4 by their CEFR level and how common they are; Marathi, Gujarati and the CEFR rating are in `levels/existing_tr_*.json`;
- new words for levels 1, 2 and 5 in `levels/l*_*.json`, written to `SPEC_LEVELS.md` and checked with `check_entries.py`.

Once the sheet is being edited, it is the source: running `build_levels.py` again would overwrite sheet edits in the bundled copy.

## Needs a native speaker's check

The Marathi and Gujarati meanings were machine-written and checked only for script and form. Before a wide release, ask a Marathi speaker and a Gujarati speaker to read the `mr` and `gu` columns, starting with levels 1 and 2. A few emoji are loose stand-ins for abstract words; replace any that don't fit.
