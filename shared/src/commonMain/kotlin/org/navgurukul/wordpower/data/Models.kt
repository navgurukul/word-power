package org.navgurukul.wordpower.data

import kotlin.concurrent.Volatile

/**
 * Languages a learner can see meanings in. [ENGLISH], the default, shows the simple English definition.
 * [HINGLISH] is Hindi written in English letters ("udhaar lena"); [HINDI] is the same in Devanagari ("उधार लेना").
 * A language is [available] once the word lists carry a column for it (see wordbank/README.md); [code] is that column.
 */
enum class Language(val code: String, val nativeName: String, val englishName: String, val available: Boolean) {
    ENGLISH("en", "English", "Simple English meanings", true),
    HINGLISH("hinglish", "Hinglish", "Hindi in English letters", true),
    HINDI("hi", "हिंदी", "Hindi", true),
    MARATHI("mr", "मराठी", "Marathi", true),
    GUJARATI("gu", "ગુજરાતી", "Gujarati", true),
    BENGALI("bn", "বাংলা", "Bengali", false),
    TAMIL("ta", "தமிழ்", "Tamil", false),
    TELUGU("te", "తెలుగు", "Telugu", false),
    KANNADA("kn", "ಕನ್ನಡ", "Kannada", false),
    ODIA("or", "ଓଡ଼ିଆ", "Odia", false);

    /** The label used in front of a meaning, e.g. "हिंदी: उधार लेना". English has no separate meaning line. */
    val showsSeparateMeaning: Boolean get() = this != ENGLISH

    /** The language code for other apps (Ella), which know Hindi but not Hinglish as a separate language. */
    val spokenCode: String get() = if (this == HINGLISH) HINDI.code else code

    companion object {
        fun fromCode(code: String?): Language? = entries.firstOrNull { it.code == code }
    }
}

data class Word(
    val word: String,
    val pos: String,
    val emoji: String,
    val definition: String,
    val meanings: Map<Language, String>,
    val examples: List<String>,
    val alt: List<String>,
    /** Difficulty level, 1 (Starter) to 5 (Advanced). */
    val level: Int,
    /** Old 10-way theme number (0-9), kept for app versions before topic groups. See [TOPIC_NAMES]. */
    val topic: Int = 0,
    /** Topic group slug ("feelings", "food"…), one of [Groups.all]. Lessons, home and My words are organised by it. */
    val group: String = Groups.fromTopic(topic).slug,
) {
    /** Meaning in the learner's language, falling back to the simple English definition. */
    fun meaningIn(lang: Language?): String = lang?.let { meanings[it] } ?: definition
}

val TOPIC_NAMES = listOf(
    "Everyday life", "Home, food & health", "People & relationships", "Feelings & character", "School & learning",
    "Work & money", "Talking & opinions", "Ideas, science & society", "Nature & animals", "Town & travel",
)

/** A topic group: what a learner browses and practises by, inside their level. The `group` column of the word lists. */
data class Group(val slug: String, val name: String, val emoji: String)

object Groups {
    /** In the order they are shown. Kept in step with wordbank/GROUPS.md. */
    val all = listOf(
        Group("feelings", "Feelings", "😊"),
        Group("character", "People & character", "🧑"),
        Group("family", "Family & friends", "👨‍👩‍👧"),
        Group("body", "Body & health", "💪"),
        Group("food", "Food & cooking", "🍲"),
        Group("home", "Home & things", "🏠"),
        Group("nature", "Nature & weather", "🌦️"),
        Group("animals", "Animals", "🐘"),
        Group("places", "Town & travel", "🚌"),
        Group("school", "School & study", "📚"),
        Group("work", "Work & jobs", "💼"),
        Group("money", "Money & shopping", "💰"),
        Group("talk", "Talking & opinions", "💬"),
        Group("mind", "Thinking & ideas", "💡"),
        Group("change", "Change & results", "📈"),
        Group("society", "Society & news", "📰"),
        Group("science", "Science & tech", "🔬"),
        Group("fun", "Sports & free time", "🏏"),
        Group("time", "Time & daily life", "⏰"),
        Group("describe", "Describing things", "🎨"),
        Group("actions", "Everyday actions", "🏃"),
    )
    private val bySlug = all.associateBy { it.slug }
    fun of(slug: String?): Group? = slug?.trim()?.lowercase()?.let(bySlug::get)
    operator fun get(slug: String): Group = bySlug[slug] ?: all.last()
    /** For a list with no group column: the closest group to the old theme number. */
    fun fromTopic(topic: Int): Group = this[listOf("time", "food", "family", "feelings", "school", "work", "talk", "mind", "nature", "places").getOrElse(topic) { "time" }]
    /** Position for sorting, so groups always show in the same order. */
    fun order(slug: String): Int = all.indexOfFirst { it.slug == slug }.let { if (it < 0) all.size else it }
}

/** One difficulty level, as described in the levels list (the first tab of the word sheet). */
data class Level(
    val n: Int,
    val name: String,
    val description: String,
    val examples: List<String> = emptyList(),
) {
    val title: String get() = "Level $n · $name"
}

/** Used when the levels list can't be read. Kept in step with LEVELS in wordbank/build_levels.py. */
val DEFAULT_LEVELS = listOf(
    Level(1, "Starter", "First words: short and easy to picture.", listOf("cat", "cup", "run", "hot")),
    Level(2, "Basic", "Common everyday words.", listOf("kitchen", "travel", "angry", "always")),
    Level(3, "Everyday", "Useful words for daily life.", listOf("borrow", "polite", "deliver", "habit")),
    Level(4, "Confident", "Words for study, work and opinions.", listOf("negotiate", "evidence", "efficient")),
    Level(5, "Advanced", "Words from newspapers and college books.", listOf("inevitable", "mitigate", "scrutinise")),
)

/** One example sentence split around the target word, e.g. "She {borrowed} money." */
data class Example(val pre: String, val form: String, val post: String) {
    val full: String get() = pre + form + post

    companion object {
        private val RX = Regex("""^(.*)\{(.+?)\}(.*)$""")
        fun parse(s: String): Example {
            val m = RX.matchEntire(s) ?: error("Example has no {word}: $s")
            return Example(m.groupValues[1], m.groupValues[2], m.groupValues[3])
        }
        fun isValid(s: String): Boolean = s.count { it == '{' } == 1 && s.count { it == '}' } == 1 && RX.matches(s) && !s.trimStart().startsWith("{")
    }
}

/**
 * The words the app knows right now, in the learner's meaning language: every level whose list is on the phone
 * (downloaded, or the copy that ships inside the app). Loaded by [ContentRepo]; tests load it with [load].
 */
object WordBank {
    @Volatile private var words: List<Word> = emptyList()
    @Volatile private var byWord: Map<String, Word> = emptyMap()
    @Volatile var levels: List<Level> = DEFAULT_LEVELS; private set

    val all: List<Word> get() = words
    operator fun get(w: String): Word = byWord.getValue(w)
    fun has(w: String) = w in byWord
    fun inLevel(n: Int): List<Word> = words.filter { it.level == n }
    /** The topic groups that have words in level [n], in display order, each with its words. */
    fun groupsIn(n: Int): List<Pair<Group, List<Word>>> =
        inLevel(n).groupBy { it.group }.toList().sortedBy { Groups.order(it.first) }.map { Groups[it.first] to it.second }
    val levelNumbers: List<Int> get() = levels.map { it.n }
    fun level(n: Int): Level = levels.firstOrNull { it.n == n } ?: DEFAULT_LEVELS.firstOrNull { it.n == n } ?: Level(n, "Level $n", "")
    val maxLevel: Int get() = levels.maxOfOrNull { it.n } ?: 5

    /** Replaces the word bank. A word listed twice keeps its first (lowest-level) entry. */
    fun load(list: List<Word>, levelList: List<Level> = levels) {
        val map = LinkedHashMap<String, Word>()
        list.forEach { w -> map.getOrPut(w.word) { w } }
        words = map.values.sortedBy { it.level }   // stable: keeps each level's own order
        byWord = map
        if (levelList.isNotEmpty()) levels = levelList.sortedBy { it.n }
    }
}
