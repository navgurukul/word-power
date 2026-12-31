# Topic groups

Every word has one `group`: the topic a learner finds it under. Inside their level, the app shows words by these
groups (Home's topic tiles, a topic's own page, My words) and teaches new words taking turns across them.
The slugs and names are in `Groups` in `shared/src/commonMain/kotlin/org/navgurukul/wordpower/data/Models.kt`; keep this list
in step with it. A word with a blank or unknown group falls back to the closest group for its old `topic` number.

When you add a word to the sheet, give it a group from this table.

Every word gets exactly ONE group slug: the group a learner would most naturally look in to find it,
judged from its definition and example (the sense taught), not other senses.

| slug | Name shown | What goes here |
|---|---|---|
| feelings | Feelings | emotions and moods, and words for having them: happy, angry, afraid, worry, proud, lonely, relief, anxious |
| character | People & character | describing what a person is like or how they behave: kind, lazy, honest, polite, brave, rude, stubborn, generous; also words for types of people (stranger, neighbour, guest, leader) |
| family | Family & friends | relatives, friendship, love, marriage, babies, relationships between people: mother, cousin, wedding, hug, quarrel, trust |
| body | Body & health | body parts, illness, medicine, doctors, fitness, sleep, senses: hand, fever, hospital, injury, breathe |
| food | Food & cooking | food, drink, meals, cooking, kitchen actions and tastes: rice, boil, sweet, hungry, recipe, spicy |
| home | Home & things | house, rooms, furniture, household objects, clothes, cleaning, daily chores: chair, soap, shirt, sweep, broom, bucket |
| nature | Nature & weather | weather, seasons, land, water, sky, plants, the environment and pollution: rain, river, tree, flood, climate |
| animals | Animals | animals, birds, insects and their parts/actions: cat, bird, bark, feather |
| places | Town & travel | places in town or village, buildings, transport, roads, directions, trips: bus, market, bridge, journey, map, left, abroad |
| school | School & study | school, learning, reading, writing, exams, subjects, books: teacher, exam, lesson, spell, revise, essay |
| work | Work & jobs | jobs, offices, tools of a trade, careers, business, meetings, farming as work: farmer, boss, deadline, hire, factory, negotiate |
| money | Money & shopping | money, buying and selling, prices, banks, saving, cost, economy: rupee, cheap, borrow, loan, budget, profit |
| talk | Talking & opinions | speaking, asking, telling, arguing, agreeing, persuading, giving views: say, explain, argue, suggest, opinion, apologise, complain |
| change | Change & results | making things more, less, better, worse or different, and causes and effects: increase, reduce, improve, damage, transform, mitigate, enhance, undermine |
| mind | Thinking & ideas | thinking, knowing, deciding, memory, ideas, reasons, logic, abstract nouns of thought: think, remember, idea, decide, assume, concept, theory, evidence, cause |
| society | Society & news | government, law, rules, crime, politics, rights, religion, festivals, history, news, media, war and peace: police, vote, law, festival, citizen, policy |
| science | Science & tech | science, technology, phones, computers, machines, numbers and measuring, space: phone, internet, engine, measure, experiment, planet |
| fun | Sports & free time | games, sport, music, art, films, hobbies, holidays, celebrating for fun: cricket, dance, song, picture, play, kite |
| time | Time & daily life | time words, frequency, sequence, everyday routine and very general actions or descriptions that fit no group above: morning, always, soon, begin, finish, wait, early, often, change |
| describe | Describing things | adjectives and adverbs describing size, shape, colour, quality, speed, amount, difficulty of THINGS (not people's character, not feelings): big, red, round, fast, heavy, empty, easy, important, enormous, efficient |
| actions | Everyday actions | general physical actions/motion verbs not tied to a group above: run, jump, push, carry, open, throw, fall, climb, hold |

Tie-break rules
- Prefer the most specific group. "boil" -> food (not actions). "doctor" -> body. "teacher" -> school. "farmer" -> work. "rupee" -> money.
- Describing a PERSON's nature -> character; a passing emotion -> feelings ("nervous" -> feelings, "shy" -> character).
- Use `time`, `describe`, `actions` only when no topical group fits.
- Abstract academic words (levels 4-5) usually go to mind, society, talk, work, money or science; use `describe` for evaluative adjectives (significant, crucial, obvious).
- Do not invent new slugs.


## How the first tags were made (December 2026)

The first 2,360 words were classified by reading each word's definition and example against this table (in batches,
by a language model), then checked by script (every word tagged once, only known slugs), with a random sample
read by hand and a few catch-all choices moved (abstract level-5 verbs into `change`). Expect a few borderline
calls; fix them in the sheet. The 302 words added in 1.2.9 (2,662 in all) were given their group in the sheet.

`WordBankTest` checks every bundled word on each build: its group must be exactly a slug from the table above,
and the table must match `Groups` in the app.
