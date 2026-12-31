# Word entry spec (Word Power vocabulary app)

Learners: Indian school/college students and young job-seekers (age ~14-25) whose first language is Hindi. They know very basic English (house, eat, good, school) and want useful everyday and work vocabulary.

Output: a JSON array (UTF-8) of objects, one per word:
{"w": "borrow", "pos": "verb", "emoji": "📚", "def": "to take something and give it back later",
 "hi": "उधार लेना", "ex1": "Can I {borrow} your pen for a minute?", "ex2": "She {borrowed} money from her brother."}
Optional: "alt": ["neighbor","neighbors"] for American/British spelling variants of the word AND of inflected forms used in the examples.

Rules (every entry must pass all of them; a script checks most):
1. "w": one lowercase English headword (a single word, no spaces, no phrasal verbs). It must be genuinely useful and frequent: pick from roughly the 500-4000 most common English word families (NGSL / New General Service List range) or, for academic groups, the Academic Word List. Not too basic (no: go, eat, house, big, good, school, mother), not rare or literary.
2. "pos": exactly one of "noun", "verb", "adjective", "adverb".
3. "emoji": exactly one emoji that hints at the meaning.
4. "def": simple learner-dictionary English, at most 12 words, that does NOT contain the headword or an obvious form of it. Verbs start with "to ...".
5. "hi": the meaning in natural everyday Hindi in Devanagari script, 1-3 short equivalents separated by ", ". Use the words an ordinary Hindi speaker actually uses (common Urdu-origin words are fine, e.g. ज़रूरी). Must be accurate for THIS sense of the word. No English in Latin script, no transliteration.
6. "ex1" and "ex2": two different, natural, short sentences (6-14 words) about everyday Indian life (school, college, family, work, city, village, cricket, trains, phones, food, festivals). Each contains the target word EXACTLY ONCE, wrapped in {curly braces}. The braced text may be an inflected form (borrowed, borrows, neighbours) but must be the same word. Prefer that at least one example uses the exact base form. The braced word must NOT be the first word of the sentence (so it is never capitalised). Use straight ASCII apostrophes (') and normal punctuation. No other braces anywhere.
7. Use British/Indian spelling (colour, practise as verb, organise); add the American spelling to "alt".
8. No duplicates within your list, and NONE of the words in the exclusion list below or in existing_words.txt.
9. Keep the sense the learner most needs; the definition, Hindi and both examples must all use the same sense.
10. Mix of parts of speech roughly: 40% verbs, 30% nouns, 25% adjectives, 5% adverbs (adjust if the theme demands).
