# Word entry spec, version 2: levels and three meaning languages

Word Power now has five difficulty levels. A short placement test puts each learner on one level, and the
app teaches new words only from that level. Learners pick the language they see meanings in:
English (simple English definitions), Hindi, Marathi or Gujarati.

| Level | Name      | Who it is for                                                  | Roughly |
|-------|-----------|----------------------------------------------------------------|---------|
| 1     | Starter   | Brand-new to English, or young children. First words: cat, cup, sun, run, hot. | pre-A1 |
| 2     | Basic     | Knows a few words. Common everyday words: kitchen, travel, happy, finish.       | A1     |
| 3     | Everyday  | Can read simple English. Useful daily words: borrow, polite, deliver.           | A2     |
| 4     | Confident | Studies or works in English. Work, study, opinions: negotiate, evidence.        | B1     |
| 5     | Advanced  | Reads newspapers and college books: inevitable, mitigate, scrutinise.           | B2-C1  |

## One entry (JSON object, UTF-8)

```json
{"w": "borrow", "pos": "verb", "emoji": "📚", "topic": 5,
 "def": "to take something and give it back later",
 "hi": "उधार लेना", "mr": "उसने घेणे", "gu": "ઉછીનું લેવું",
 "ex1": "Can I {borrow} your pen for a minute?", "ex2": "She {borrowed} money from her brother."}
```

Optional: `"alt": ["color", "colors"]` for American spellings of the word and of the forms used in the examples.

## Rules (the checker `python -I wordbank/check_entries.py FILE --level N` tests most of them)

1. `w`: one lowercase English headword, letters only (no spaces, hyphens or phrasal verbs). It must suit the
   level (table above). Not a name, brand, number word, or function word (the, of, and, it, can, will...).
2. `pos`: exactly one of `noun`, `verb`, `adjective`, `adverb`. Use the sense a learner meets first.
3. `emoji`: exactly one classic emoji (Emoji 11 or older, so it shows on old Android phones) that hints at
   the meaning. Nothing from U+1FA70 upwards; avoid 🥱 🥲 🦥 🧍 🧈 🧊 🤿 🤏 🛕.
4. `topic`: one number from this list:
   0 Everyday life · 1 Home, food & health · 2 People & relationships · 3 Feelings & character ·
   4 School & learning · 5 Work & money · 6 Talking & opinions · 7 Ideas, science & society ·
   8 Nature & animals · 9 Town & travel
5. `def`: simple learner-dictionary English, at most 12 words (at most 8 for levels 1-2), that does NOT contain
   the headword or an obvious form of it. Verbs start with "to ...". Use only words easier than the headword.
6. `hi`, `mr`, `gu`: the meaning in natural everyday Hindi (Devanagari), Marathi (Devanagari) and Gujarati
   (Gujarati script). 1-3 short equivalents separated by ", ". Use the words an ordinary speaker actually
   says at home; a common English loanword written in the native script is fine where that is what people say
   (बस, ટ્રેન). Must be accurate for THIS sense. No Latin letters, no transliteration in brackets.
   Marathi must be real Marathi, not Hindi (e.g. "मोठा" not "बड़ा", "घर" fine, "आहे" style forms).
7. `ex1`, `ex2`: two different, natural sentences about everyday Indian life (home, school, family, work,
   village, city, cricket, trains, phones, food, festivals). Length: levels 1-2: 4-9 words, very simple,
   present tense where possible; levels 3-5: 6-14 words. Each contains the target word EXACTLY ONCE wrapped
   in {curly braces}. The braced text may be an inflected form (borrowed, cats, bigger) of the same word.
   At least one example should use the exact base form. The braced word is never the first word of the
   sentence. Straight ASCII apostrophes ('). No other braces.
8. British/Indian spelling (colour, practise as a verb, organise); put American spellings in `alt`.
9. No duplicates within your file, and none of the words in the exclusion files you are given.
10. One sense per entry: the definition, the three meanings and both examples all use the same sense.
