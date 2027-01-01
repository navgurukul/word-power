package org.navgurukul.wordpower.domain

import org.navgurukul.wordpower.data.Language
import org.navgurukul.wordpower.data.WordBank
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

object Days {
    /** The calendar day of [ms] on this phone, as "2026-12-07". */
    fun key(ms: Long, zone: TimeZone = TimeZone.currentSystemDefault()): String =
        Instant.fromEpochMilliseconds(ms).toLocalDateTime(zone).date.toString()
}

/** Everything we remember about one learner. Saved with [Codec]. */
class LearnerState {
    var language: Language? = null
    val cards: MutableMap<String, Card> = linkedMapOf()
    var newPerDay = 7
    var day = ""
    var newDone = 0
    var reviewsToday = 0
    var streak = 0
    var streakLast = ""
    var placed = false
    /** The learner's level, 1 (Starter) to 5 (Advanced); 0 until the level test or a choice sets it. New words come from it. */
    var level = 0
    var bestStreak = 0
    /** The first-run picture tour has been shown (or skipped). */
    var tourSeen = false
    /** On by default: a nudge at [reminderHour] on days without practice. Off only if the learner turns it off. */
    var reminderOn = true
    var reminderHour = 19
    /** The learner has decided about the reminder (or Android's notification permission was asked); don't ask again. */
    var reminderAsked = false
    var autoPlay = true
    var slowSpeech = false
    /** The voice's accent picked in Settings ("en-IN", "en-US", "en-GB"); "" = the app's usual voice. */
    var accent = ""
    /** Practice sessions finished, and when we last asked for a Play rating (for growth prompts). */
    var sessionsDone = 0
    var reviewAsks = 0
    var reviewAskedAt = 0
    var shares = 0
    /** For the quiet "Rate on Play" card (see [RateAsk]): app opens, "Not now"s, the open it waits for, rated. */
    var opens = 0
    var rateNotNow = 0
    var rateNextAt = 0
    var rated = false
    val rateAsk: RateAsk get() = RateAsk(opens, sessionsDone, rated, rateNotNow, rateNextAt)
    /** Words the learner starred to keep, newest last (any level, learned or not). */
    val saved: LinkedHashSet<String> = linkedSetOf()
    /** Best speed-round score. */
    var speedBest = 0
    /** Answers given per day ("2026-12-07" → 23), kept for the last [HISTORY_DAYS] days. */
    val history: MutableMap<String, Int> = mutableMapOf()

    fun rollDay(today: String) {
        if (day != today) { day = today; newDone = 0; reviewsToday = 0 }
    }

    fun dueWords(now: Long): List<String> =
        cards.entries.filter { it.value.due <= now && WordBank.has(it.key) }.sortedBy { it.value.due }.map { it.key }

    /** The level new words come from (level 1 until one is chosen). */
    val activeLevel: Int get() = if (level > 0) level else WordBank.levelNumbers.firstOrNull() ?: 1

    /** New words in the learner's level, taking turns across topic groups (one from each, then the next round), so lessons stay mixed. */
    fun newOrder(): List<String> = interleaveTopics(WordBank.inLevel(activeLevel).map { it.word })

    /** The next [n] words to learn: from the whole level, or only from topic [group] when one is given. */
    fun nextNew(n: Int, group: String? = null): List<String> =
        newOrder().filter { it !in cards && (group == null || WordBank[it].group == group) }.take(n)

    /** Learned words in the learner's level, in word-bank order. Everything the app shows is from this level. */
    fun learnedInLevel(): List<String> = WordBank.inLevel(activeLevel).map { it.word }.filter { it in cards }

    /** Words learned (or known) in topic [group] of the learner's level, and how many the topic has there. */
    fun groupProgress(group: String): Pair<Int, Int> =
        WordBank.inLevel(activeLevel).filter { it.group == group }.let { ws -> ws.count { it.word in cards } to ws.size }

    /** New words still to learn on [today]. [newDone] is yesterday's count until the day's first practice, so it counts only on its own [day]. */
    fun newLeftToday(today: String): Int = minOf(maxOf(0, newPerDay - if (day == today) newDone else 0), nextNew(Int.MAX_VALUE).size)

    /** Words learned (or known) in level [n], and how many it has. */
    fun levelProgress(n: Int): Pair<Int, Int> = WordBank.inLevel(n).let { ws -> ws.count { it.word in cards } to ws.size }

    /** Every word of the learner's level has been learned: time to offer the next level. */
    fun levelFinished(): Boolean = WordBank.inLevel(activeLevel).let { ws -> ws.isNotEmpty() && ws.all { it.word in cards } }

    /** Streak counts only if the learner practised today or yesterday. */
    fun currentStreak(today: String, yesterday: String): Int =
        if (streakLast == today || streakLast == yesterday) streak else 0

    fun recordPractice(today: String, yesterday: String) {
        if (streakLast == today) return
        streak = if (streakLast == yesterday) streak + 1 else 1
        streakLast = today
        bestStreak = maxOf(bestStreak, streak)
    }

    fun recordAnswer(today: String) {
        history[today] = (history[today] ?: 0) + 1
        while (history.size > HISTORY_DAYS) history.remove(history.keys.min())
    }

    fun mastered(): Int = cards.values.count { it.s >= 30 }

    /** Words in the learner's level they have missed before, or found hard: hardest first. */
    fun trickyWords(): List<String> = cards.entries
        .filter { WordBank.has(it.key) && WordBank[it.key].level == activeLevel && !it.value.known && (it.value.lapses > 0 || it.value.d >= 6.0) }
        .sortedWith(compareByDescending<Map.Entry<String, Card>> { it.value.lapses }.thenByDescending { it.value.d })
        .map { it.key }

    /** The words to talk about with Ella: the most recently practised first, words learned here before ones known from the level check. */
    fun recentWords(n: Int = 8): List<String> = cards.entries
        .filter { WordBank.has(it.key) }
        .sortedWith(compareBy<Map.Entry<String, Card>> { it.value.known }.thenByDescending { it.value.last })
        .take(n).map { it.key }

    /** One word to revisit today, the same all day: a learned word of the level not yet mastered, else the next new word. */
    fun wordOfTheDay(today: String): String? {
        val pool = learnedInLevel().filter { cards.getValue(it).s < 30 }.sorted()
        if (pool.isNotEmpty()) return pool[today.hashCode().mod(pool.size)]
        return nextNew(1).firstOrNull()
    }

    fun reset() {
        language = language // keep the chosen language
        cards.clear(); newPerDay = 7; day = ""; newDone = 0; reviewsToday = 0
        streak = 0; streakLast = ""; placed = false; level = 0
        bestStreak = 0; history.clear(); saved.clear(); speedBest = 0
    }

    companion object {
        const val HISTORY_DAYS = 120
        /** The level people who started before levels existed continue at. */
        const val LEGACY_LEVEL = 3
    }
}

/** Plain-text save format. Simple, versioned, and readable when debugging. */
object Codec {
    fun encode(st: LearnerState): String = buildString {
        appendLine("v1")
        st.language?.let { appendLine("lang=${it.code}") }
        appendLine("npd=${st.newPerDay}")
        appendLine("day=${st.day}|${st.newDone}|${st.reviewsToday}")
        appendLine("streak=${st.streak}|${st.streakLast}")
        appendLine("placed=${if (st.placed) 1 else 0}")
        appendLine("lvl=${st.level}")
        appendLine("best=${st.bestStreak}")
        appendLine("tour=${if (st.tourSeen) 1 else 0}")
        appendLine("rem=${if (st.reminderOn) 1 else 0}|${st.reminderHour}|${if (st.reminderAsked) 1 else 0}")
        appendLine("audio=${if (st.autoPlay) 1 else 0}|${if (st.slowSpeech) 1 else 0}")
        appendLine("g=${st.sessionsDone}|${st.reviewAsks}|${st.reviewAskedAt}|${st.shares}")
        appendLine("rate=${st.opens}|${st.rateNotNow}|${st.rateNextAt}|${if (st.rated) 1 else 0}")
        if (st.speedBest > 0) appendLine("speed=${st.speedBest}")
        if (st.accent.isNotEmpty()) appendLine("accent=${st.accent}")
        for (w in st.saved) appendLine("fav=$w")
        for (d in st.history.keys.sorted()) appendLine("h=$d|${st.history.getValue(d)}")
        for ((w, c) in st.cards) {
            appendLine("c=$w|${c.s}|${c.d}|${c.due}|${c.reps}|${c.lapses}|${c.last}|${if (c.known) 1 else 0}")
        }
    }

    fun decode(text: String?): LearnerState {
        val st = LearnerState()
        if (text.isNullOrBlank() || !text.startsWith("v1")) return st
        var sawTour = false; var sawBest = false; var sawGrowth = false; var sawLevel = false; var sawRate = false
        for (line in text.lineSequence()) {
            val i = line.indexOf('=')
            if (i < 0) continue
            val k = line.substring(0, i); val v = line.substring(i + 1)
            try {
                when (k) {
                    "lang" -> st.language = Language.fromCode(v)
                    "npd" -> st.newPerDay = v.toInt()
                    "day" -> v.split("|").let { st.day = it[0]; st.newDone = it[1].toInt(); st.reviewsToday = it[2].toInt() }
                    "streak" -> v.split("|").let { st.streak = it[0].toInt(); st.streakLast = it.getOrElse(1) { "" } }
                    "placed" -> st.placed = v == "1"
                    "lvl" -> { st.level = v.toInt().coerceIn(0, 9); sawLevel = true }
                    "best" -> { st.bestStreak = v.toInt(); sawBest = true }
                    "tour" -> { st.tourSeen = v == "1"; sawTour = true }
                    "rem" -> v.split("|").let {
                        st.reminderAsked = it.getOrElse(2) { "0" } == "1"
                        // Before 1.2.2 reminders started off; someone who never chose either way now gets them.
                        st.reminderOn = it[0] == "1" || !st.reminderAsked
                        st.reminderHour = it[1].toInt().coerceIn(0, 23)
                    }
                    "audio" -> v.split("|").let { st.autoPlay = it[0] == "1"; st.slowSpeech = it.getOrElse(1) { "0" } == "1" }
                    "g" -> v.split("|").let { sawGrowth = true; st.sessionsDone = it[0].toInt(); st.reviewAsks = it[1].toInt(); st.reviewAskedAt = it[2].toInt(); st.shares = it.getOrElse(3) { "0" }.toInt() }
                    "rate" -> v.split("|").let { sawRate = true; st.opens = it[0].toInt(); st.rateNotNow = it[1].toInt(); st.rateNextAt = it[2].toInt(); st.rated = it[3] == "1" }
                    "speed" -> st.speedBest = v.toInt()
                    "accent" -> st.accent = v.trim()
                    "fav" -> if (v.isNotBlank()) st.saved += v
                    "h" -> v.split("|").let { st.history[it[0]] = it[1].toInt() }
                    "c" -> v.split("|").let {
                        st.cards[it[0]] = Card(it[1].toDouble(), it[2].toDouble(), it[3].toLong(), it[4].toInt(), it[5].toInt(), it[6].toLong(), it[7] == "1")
                    }
                }
            } catch (e: Exception) { /* skip a damaged line, keep the rest */ }
        }
        // Saved by 1.0.x, which had no tour: people already learning skip it.
        if (!sawTour && (st.cards.isNotEmpty() || st.placed)) st.tourSeen = true
        if (!sawBest) st.bestStreak = st.streak
        // Saved before 1.1: count each practice day as one session.
        if (!sawGrowth) st.sessionsDone = st.history.size
        // Saved before the rating card (1.2.12 and older): each time Play's rating sheet was shown counts as a "Not now".
        if (!sawRate) st.rateNotNow = st.reviewAsks.coerceAtMost(RateAsk.MAX_NOT_NOW)
        // Saved before levels (1.1 and older): those words are now levels 3 and 4, so carry on at level 3.
        if (!sawLevel && (st.placed || st.cards.isNotEmpty())) { st.level = LearnerState.LEGACY_LEVEL; st.placed = true }
        return st
    }
}

/** Round-robin over topic groups, keeping each group's own order and the order in which groups first appear. */
fun interleaveTopics(words: List<String>): List<String> {
    val byGroup = LinkedHashMap<String, ArrayDeque<String>>()
    words.forEach { byGroup.getOrPut(WordBank[it].group) { ArrayDeque() }.addLast(it) }
    val out = ArrayList<String>(words.size)
    while (out.size < words.size) byGroup.values.forEach { q -> q.removeFirstOrNull()?.let(out::add) }
    return out
}
