package org.navgurukul.wordpower.domain

import org.navgurukul.wordpower.data.Language

/** What a share card shows, and the text that goes with it. Pure Kotlin so it can be unit tested. */
data class Share(
    val kind: String,          // badge | session | streak | word | invite
    val emoji: String,
    val title: String,
    val subtitle: String,
    val text: String,
)

/** Sharing, inviting and asking for a rating: the parts that help Word Power spread. */
object Growth {
    const val APP_ID = "org.navgurukul.wordpower"

    /** The plain Play link every share ends with. Never tagged (no referrer or utm_): a long link is hard to read. */
    const val PLAY_LINK = "https://play.google.com/store/apps/details?id=$APP_ID"

    /** The line before the link for learners who read Hindi; Hinglish learners get it in English letters. */
    const val HINDI_LINE = "Word Power पर रोज़ कुछ अंग्रेज़ी शब्द सीखें, मुफ़्त और बिना विज्ञापन"
    const val HINGLISH_LINE = "Word Power par roz kuch English words seekhiye, free aur bina ads ke"

    /**
     * The share as this learner sends it: every text ends ": <Play link>"; for Hindi and Hinglish learners the
     * English sentence stays and a line in their language comes before the link, so friends on WhatsApp can read it.
     */
    fun forLearner(s: Share, lang: Language?): Share {
        val line = when (lang) { Language.HINDI -> HINDI_LINE; Language.HINGLISH -> HINGLISH_LINE; else -> return s }
        val tail = ": $PLAY_LINK"
        if (!s.text.endsWith(tail)) return s
        return s.copy(text = s.text.removeSuffix(tail) + ".\n$line$tail")
    }

    /** Titles of the badges earned right now. Compare before and after a session to find new ones. */
    fun earned(st: LearnerState): Set<String> = Milestones.of(st).filter { it.earned }.map { it.title }.toSet()

    fun newBadges(before: Set<String>, st: LearnerState): List<Milestone> =
        Milestones.of(st).filter { it.earned && it.title !in before }

    fun badge(m: Milestone, learned: Int) = Share(
        "badge", m.emoji, m.title, "Badge earned in Word Power",
        "I just earned the ${m.emoji} \"${m.title}\" badge in Word Power! I've learned $learned English words so far. Learn with me, free: $PLAY_LINK",
    )

    fun session(learned: Int, reviewed: Int, accuracy: Int, streak: Int): Share {
        val title = when {
            learned > 0 -> "+$learned new ${if (learned == 1) "word" else "words"} today"
            else -> "$reviewed words practised today"
        }
        val sub = buildList {
            add("$accuracy% correct")
            if (streak > 0) add("🔥 $streak-day streak")
        }.joinToString(" · ")
        return Share(
            "session", if (accuracy >= 80) "🎉" else "💪", title, sub,
            "I just finished my English practice in Word Power: $title, $accuracy% correct${if (streak > 1) ", $streak days in a row" else ""}. Try it, it's free: $PLAY_LINK",
        )
    }

    fun streak(days: Int, learned: Int) = Share(
        "streak", "🔥", "$days-day streak", "$learned English words learned",
        "$days days in a row learning English with Word Power 🔥 $learned words so far. Join me, it's free: $PLAY_LINK",
    )

    fun word(word: String, meaning: String?, example: String?) = Share(
        "word", "📖", word, meaning ?: "Word of the day",
        buildString {
            append("Today's English word: \"$word\"")
            if (!meaning.isNullOrBlank()) append(" ($meaning)")
            append('.')
            if (!example.isNullOrBlank()) append(" Example: $example")
            append(" Learn a few words a day with Word Power: $PLAY_LINK")
        },
    )

    fun invite(learned: Int) = Share(
        "invite", "📚", "Learn English words with me", "Free · 5 levels · no ads",
        (if (learned > 0) "I've learned $learned English words with Word Power. " else "") +
            "It's free: 5 levels from first words to advanced, simple English meanings or Hindi, Hinglish, Marathi and Gujarati, audio and short daily practice. Get it here: $PLAY_LINK",
    )
}
