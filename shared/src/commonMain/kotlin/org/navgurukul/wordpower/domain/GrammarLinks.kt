package org.navgurukul.wordpower.domain

import org.navgurukul.wordpower.data.Word

/**
 * Grammar Power, NavGurukul's grammar app, and which of its lessons go with Word Power's topics and words, so the
 * app can say "Grammar for your feelings words: Bored or Boring?" instead of a general advert.
 *
 * Grammar Power opens a lesson from `grammarpower://lesson/<id>` (its lesson ids are the `id`s of its topics.csv);
 * a version too old for that link simply opens, and a phone without it goes to its Play page. Kept free of Android
 * classes so it can be unit tested.
 */
object GrammarLinks {
    const val PACKAGE = "org.navgurukul.grammarpower"
    const val SOURCE = "wordpower"

    /** One Grammar Power lesson: its id there, its title as Grammar Power shows it, its level there (1-8), and what it teaches, in a learner's words. */
    data class Lesson(val id: String, val title: String, val level: Int, val why: String)

    private fun l(id: String, title: String, level: Int, why: String) = id to Lesson(id, title, level, why)

    /** Every lesson Word Power points to. Titles and levels as in Grammar Power's topics.csv. */
    val lessons: Map<String, Lesson> = mapOf(
        l("possessive-s", "Riya's Bag: 's and of", 1, "Say whose it is: 'my sister's phone', 'Ravi's father'."),
        l("has-have", "Has, Have, Had", 1, "Say what people have: 'She has two brothers', 'I had a fever'."),
        l("there-is-are", "There Is, There Are", 1, "Say what is in a place: 'There is a fan in my room'."),
        l("some-any-much-many", "Some, Any, Much, Many", 1, "Say how much: 'some rice', 'many people', 'not much money'."),
        l("prepositions-place", "Prepositions of Place", 1, "Say where things are: 'in', 'on', 'under', 'next to'."),
        l("prepositions-time", "Prepositions of Time", 1, "Say when: 'at 6 o'clock', 'on Monday', 'in March'."),
        l("present-simple", "Present Simple", 2, "Talk about what always happens: 'Cows eat grass', 'She works in a bank'."),
        l("present-continuous", "Present Continuous", 2, "Say what is happening now: 'They are playing cricket'."),
        l("imperatives", "Instructions and Requests", 2, "Tell someone what to do: 'Boil the water', 'Please close the door'."),
        l("past-simple", "Past Simple", 2, "Say what happened: 'I cooked', 'She went', 'We didn't play'."),
        l("future-simple", "Future: Will and Going To", 2, "Talk about what comes next: 'It will rain tomorrow'."),
        l("questions", "Making Questions", 2, "Ask questions the right way: 'Where do you live?', 'Did you eat?'."),
        l("comparatives", "Comparatives and Superlatives", 2, "Compare things: 'bigger', 'the biggest', 'more useful'."),
        l("ed-ing-adjectives", "Bored or Boring?", 2, "Say how you feel and what made you feel it: 'I am bored', 'The film is boring'."),
        l("prepositions-movement", "To, Into, Across, Through", 2, "Say where you are going: 'across the road', 'into the bus'."),
        l("present-perfect", "Present Perfect", 3, "Talk about what has changed: 'Prices have gone up', 'I have finished'."),
        l("used-to", "Used To", 3, "Talk about how things were: 'I used to walk to school'."),
        l("modals", "Modals", 3, "Give advice and talk about rules: 'You should rest', 'You must wear a helmet'."),
        l("adverbs", "Adjectives vs Adverbs", 3, "Say how something is done: 'quick' or 'quickly', 'good' or 'well'."),
        l("too-enough", "Too and Enough", 3, "Say if it is right for you: 'too hot', 'not big enough'."),
        l("relative-clauses", "Who, Which, That, Where", 3, "Describe people: 'a friend who always helps me'."),
        l("future-continuous-perfect", "Future Continuous & Future Perfect", 4, "Plan ahead: 'This time tomorrow I will be travelling'."),
        l("active-passive", "Active and Passive Voice", 4, "Speak like the news: 'The bridge was built in 1990'."),
        l("causative", "Getting Things Done", 4, "Say what you get others to do: 'I got my fan repaired'."),
        l("direct-indirect", "Direct and Indirect Speech", 4, "Tell someone what another person said: 'She said that she was tired'."),
        l("conditionals", "If Sentences (Conditionals)", 4, "Talk about what might happen: 'If it rains, we will stay home'."),
        l("gerunds-infinitives", "Gerunds and Infinitives", 4, "Talk about what you like: 'I enjoy dancing', 'I want to learn'."),
        l("wishes", "I Wish and If Only", 5, "Say what you wish were different: 'I wish I had more time'."),
        l("phrasal-verbs", "Phrasal Verbs", 5, "Use everyday verbs like 'pick up', 'give up', 'turn off'."),
        l("polite-english", "Polite Requests and Offers", 6, "Ask politely at work: 'Could you send me the file?'."),
        l("confusing-pairs", "Say or Tell? Confusing Pairs", 6, "Choose the right word: 'say' or 'tell', 'speak' or 'talk'."),
        l("natural-english", "Natural English at Work", 6, "Sound natural at work: 'I'll get back to you', 'Let's touch base'."),
        l("embedded-questions", "Questions Inside Sentences", 7, "Ask the way politely: 'Can you tell me where the station is?'."),
        l("modals-deduction", "Must Be, Can't Be, Might Be", 7, "Say how sure you are: 'It must be true', 'He might be late'."),
        l("countable-uncountable", "Advice, Information, Luggage: Uncountable Nouns", 7, "Get tricky nouns right: 'some advice', not 'an advice'."),
        l("reporting-verbs", "Suggest, Advise, Refuse: Reporting Verbs", 7, "Report what people said: 'He suggested going', 'She refused to come'."),
        l("had-better-would-rather", "Had Better, Would Rather, It's Time", 7, "Give strong advice: 'You'd better see a doctor'."),
        l("mixed-conditionals", "Mixed If Sentences and Unless, In Case", 8, "Think through ideas: 'If I had studied, I would be a doctor now'."),
        l("advanced-passive", "It Is Said That: The Passive in Formal English", 8, "Write and speak formally: 'It is said that…', 'It is believed that…'."),
    )

    /**
     * For each Word Power topic, the Grammar Power lessons that use its words most. The learner gets the LAST one their
     * level allows ([cap]), so put the best lesson for each level band later than the ones it should replace.
     */
    val byGroup: Map<String, List<String>> = mapOf(
        "feelings" to listOf("ed-ing-adjectives", "wishes"),
        "character" to listOf("relative-clauses", "adverbs"),
        "family" to listOf("has-have", "present-continuous", "possessive-s", "relative-clauses"),
        "body" to listOf("has-have", "modals", "had-better-would-rather"),
        "food" to listOf("imperatives", "some-any-much-many", "countable-uncountable"),
        "home" to listOf("there-is-are", "prepositions-place", "causative"),
        "nature" to listOf("future-simple", "conditionals"),
        "animals" to listOf("present-simple", "comparatives"),
        "places" to listOf("prepositions-place", "prepositions-movement", "embedded-questions"),
        "school" to listOf("past-simple", "used-to", "present-perfect"),
        "work" to listOf("present-simple", "polite-english", "natural-english"),
        "money" to listOf("some-any-much-many", "comparatives", "countable-uncountable"),
        "talk" to listOf("questions", "direct-indirect", "confusing-pairs", "reporting-verbs"),
        "mind" to listOf("conditionals", "modals-deduction", "mixed-conditionals"),
        "change" to listOf("comparatives", "present-perfect", "active-passive"),
        "society" to listOf("past-simple", "active-passive", "advanced-passive"),
        "science" to listOf("present-simple", "active-passive", "advanced-passive"),
        "fun" to listOf("present-continuous", "gerunds-infinitives"),
        "time" to listOf("prepositions-time", "present-simple", "future-continuous-perfect"),
        "describe" to listOf("comparatives", "too-enough", "adverbs"),
        "actions" to listOf("imperatives", "past-simple", "phrasal-verbs"),
    )

    /** The hardest Grammar Power level that suits a learner at Word Power's [wordLevel] (1 Starter to 5 Advanced). */
    fun cap(wordLevel: Int): Int = when {
        wordLevel <= 1 -> 2
        wordLevel == 2 -> 3
        wordLevel == 3 -> 4
        wordLevel == 4 -> 6
        else -> 8
    }

    /** Of [ids], the last lesson at or below the learner's [cap]; the first if all are harder. */
    private fun pick(ids: List<String>, wordLevel: Int): Lesson? {
        val ls = ids.mapNotNull { lessons[it] }
        return ls.lastOrNull { it.level <= cap(wordLevel) } ?: ls.firstOrNull()
    }

    /** The lesson for a Word Power topic, at the learner's level. */
    fun forGroup(group: String, wordLevel: Int): Lesson? = byGroup[group]?.let { pick(it, wordLevel) }

    /**
     * The lesson for one word, when its part of speech points to one more clearly than its topic does
     * ("bored" → Bored or Boring?, "quickly" → Adjectives vs Adverbs); else its topic's.
     */
    fun forWord(w: Word, wordLevel: Int): Lesson? {
        val word = w.word.lowercase()
        return when (w.pos) {
            "adverb" -> lessons["adverbs"]
            "adjective" ->
                if ((word.endsWith("ed") || word.endsWith("ing")) && w.group in setOf("feelings", "character", "describe")) lessons["ed-ing-adjectives"]
                else if (w.group == "feelings") forGroup(w.group, wordLevel)
                else pick(listOf("comparatives", "too-enough", "adverbs"), wordLevel)
            "verb" -> if (cap(wordLevel) <= 3) lessons["past-simple"] else forGroup(w.group, wordLevel)
            else -> forGroup(w.group, wordLevel)
        }
    }

    /** The topic most of [groups] belong to (the first, on a tie), for a lesson that suits a whole session. */
    fun mainGroup(groups: List<String>): String? {
        val counts = groups.groupingBy { it }.eachCount()
        val most = counts.values.maxOrNull() ?: return null
        return groups.first { counts[it] == most }
    }

    /** The link that opens [lesson] in Grammar Power. */
    fun uri(lesson: Lesson): String = "grammarpower://lesson/${lesson.id}?src=$SOURCE"

    /** Grammar Power on Google Play, tagged so installs show which card in Word Power they came from. */
    fun storeUrl(place: String): String =
        "https://play.google.com/store/apps/details?id=$PACKAGE&referrer=utm_source%3D$SOURCE%26utm_medium%3Dcross_promo%26utm_campaign%3D$place"
}

/**
 * Links other NavGurukul apps (Grammar Power) open Word Power with: `wordpower://topic/<group>` opens a topic of the
 * learner's level, `wordpower://word/<word>` a word's sheet. Anything else is ignored.
 */
object AppLinks {
    sealed interface Target
    data class Topic(val group: String) : Target
    data class OneWord(val word: String) : Target

    private val SLUG = Regex("^[a-z]{2,20}$")
    private val WORD = Regex("^[a-z][a-z' -]{0,23}$")

    fun parse(uri: String?): Target? {
        if (uri == null) return null
        val m = Regex("^wordpower://(topic|word)/([^?#]+)").find(uri.trim()) ?: return null
        val value = decode(m.groupValues[2]).trim().lowercase()
        return when (m.groupValues[1]) {
            "topic" -> value.takeIf { SLUG.matches(it) }?.let(::Topic)
            else -> value.takeIf { WORD.matches(it) }?.let(::OneWord)
        }
    }

    /** The app that sent a link (`src`), for analytics: a short plain name, or "other". */
    fun source(uri: String?): String =
        uri?.let { Regex("[?&]src=([a-z]{1,20})(&|$)").find(it)?.groupValues?.get(1) } ?: "other"

    /** Undoes percent-encoding (UTF-8). */
    private fun decode(s: String): String {
        val bytes = ArrayList<Byte>()
        var i = 0
        while (i < s.length) {
            val c = s[i]
            if (c == '%' && i + 2 < s.length) {
                val h = s.substring(i + 1, i + 3).toIntOrNull(16)
                if (h != null) { bytes.add(h.toByte()); i += 3; continue }
            }
            if (c == '+') bytes.add(' '.code.toByte()) else c.toString().encodeToByteArray().forEach { bytes.add(it) }
            i++
        }
        return bytes.toByteArray().decodeToString()
    }
}
