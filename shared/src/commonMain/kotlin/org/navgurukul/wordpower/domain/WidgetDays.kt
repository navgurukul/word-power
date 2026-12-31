package org.navgurukul.wordpower.domain

import org.navgurukul.wordpower.data.Example
import org.navgurukul.wordpower.data.WordBank

/** One day's word for the home-screen widget. [day] is a [Days.key] like "2026-12-11". */
data class WidgetDay(val day: String, val word: String, val pos: String, val meaning: String, val example: String)

/**
 * The widget's words for today and the next days, worked out by the app whenever it saves, so the widget stays right
 * for a week without the app being opened. Stored as plain text: one day per line, fields split by tabs.
 */
object WidgetDays {
    const val DAYS = 7
    private const val DAY_MS = 86_400_000L

    fun build(st: LearnerState, now: Long, days: Int = DAYS): List<WidgetDay> = (0 until days).mapNotNull { i ->
        val day = Days.key(now + i * DAY_MS)
        val w = st.wordOfTheDay(day)?.takeIf(WordBank::has)?.let { WordBank[it] } ?: return@mapNotNull null
        WidgetDay(day, w.word, w.pos, w.meaningIn(st.language), w.examples.firstOrNull()?.let { Example.parse(it).full }.orEmpty())
    }

    fun encode(list: List<WidgetDay>): String = list.joinToString("\n") { d ->
        listOf(d.day, d.word, d.pos, d.meaning, d.example).joinToString("\t") { it.replace('\t', ' ').replace('\n', ' ') }
    }

    fun decode(text: String?): List<WidgetDay> = text.orEmpty().lineSequence().mapNotNull { line ->
        val f = line.split('\t')
        if (f.size < 5 || f[1].isBlank()) null else WidgetDay(f[0], f[1], f[2], f[3], f[4])
    }.toList()

    /** Today's entry; if the list has run out (the app not opened for a week), the last one. Days sort as text. */
    fun pick(list: List<WidgetDay>, today: String): WidgetDay? =
        list.firstOrNull { it.day == today } ?: list.lastOrNull { it.day <= today } ?: list.firstOrNull()
}
