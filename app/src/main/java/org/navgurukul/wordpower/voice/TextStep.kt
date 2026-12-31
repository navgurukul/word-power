package org.navgurukul.wordpower.voice

/**
 * The text clean-up the NavGurukul voice needs before it speaks a line. The voice was trained on lines put through
 * exactly [rewrite] (`text_step_rewrite` in navgurukul/aarzoo-piper-fresh, train/text_step.py), so every line the app
 * speaks goes through it too, single words included: they get the end mark every training line had.
 *
 * [forSpeech] adds what the app itself must do first: numbers as English words (the voice reads a digit in Hindi),
 * no emoji or signs.
 */
object TextStep {
    /** App clean-up, then [rewrite]. Use this for everything the NavGurukul voice says. */
    fun forSpeech(text: String): String = rewrite(spellNumbers(stripSigns(text)))

    // ---- the voice's own text step (9 rules, in order) ----

    private val dotsRun = Regex("\u2026|\\.{2,}")
    private val dotsEnd = Regex("[\\s\u00A0]*\u2026[\\s\u00A0]*$")
    private val dotsBeforeMark = Regex("[\\s\u00A0]*\u2026[\\s\u00A0]*(?=[.?!,;:])")
    private val dotsElse = Regex("[\\s\u00A0]*\u2026[\\s\u00A0]*")
    private val quotesAndBrackets = Regex("[\"\u201C\u201D\u201E\u00AB\u00BB\u2018()\\[\\]{}]")
    // Python's str.split() splits on every Unicode space; these are the ones sheet text can carry.
    private val spaces = Regex("[\\s\u00A0\u2000-\u200A\u2028\u2029\u202F\u205F\u3000\u1680\u0085\u001C-\u001F]+")

    fun rewrite(input: String): String {
        var t = input.replace('\u0964', '.').replace('\u0965', '.')
        t = dotsRun.replace(t, "\u2026")
        t = dotsEnd.replace(t, ".")
        t = dotsBeforeMark.replace(t, "")
        t = dotsElse.replace(t, ", ")
        t = quotesAndBrackets.replace(t, "")
        t = t.replace('\u2019', '\'')
        t = t.split(spaces).filter { it.isNotEmpty() }.joinToString(" ")
        if (t.isNotEmpty() && t.last() !in ".?!") t = t.trimEnd(' ', ',', ';', ':', '-') + "."
        return t
    }

    // ---- what the app adds ----

    /** Emoji, pictographs and signs the voice would read oddly or as a pause. "&" becomes "and". */
    fun stripSigns(text: String): String {
        val sb = StringBuilder()
        var i = 0
        while (i < text.length) {
            val cp = text.codePointAt(i)
            i += Character.charCount(cp)
            when {
                cp == '&'.code -> sb.append(" and ")
                cp == '/'.code || cp == '_'.code -> sb.append(' ')
                cp in SIGNS -> {}
                isEmojiLike(cp) -> {}
                else -> sb.appendCodePoint(cp)
            }
        }
        return sb.toString()
    }

    private val SIGNS = "*#~^<>|@`=+\\".map { it.code }.toSet()

    private fun isEmojiLike(cp: Int): Boolean {
        if (cp == 0x200D || cp in 0xFE00..0xFE0F || cp == 0x20E3) return true // joiner, variation selectors, keycap
        if (cp in 0x1F000..0x1FAFF || cp in 0x2600..0x27BF || cp in 0x2B00..0x2BFF || cp in 0xE0020..0xE007F) return true
        val type = Character.getType(cp)
        return type == Character.OTHER_SYMBOL.toInt() || type == Character.SURROGATE.toInt()
    }

    private val number = Regex("(?<![\\d.])(\\d{1,3}(?:,\\d{3})+|\\d+)(?:\\.(\\d+))?")

    /** "2 guards" -> "two guards", "1,200" -> "one thousand two hundred", "3.5" -> "three point five". */
    fun spellNumbers(text: String): String = number.replace(text) { m ->
        val whole = m.groupValues[1].replace(",", "")
        val frac = m.groupValues[2]
        val head = if (whole.length <= 9) words(whole.toLong()) else whole.map { ONES[it - '0'] }.joinToString(" ")
        if (frac.isEmpty()) head else head + " point " + frac.map { ONES[it - '0'] }.joinToString(" ")
    }

    private val ONES = listOf(
        "zero", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten", "eleven", "twelve",
        "thirteen", "fourteen", "fifteen", "sixteen", "seventeen", "eighteen", "nineteen",
    )
    private val TENS = listOf("", "", "twenty", "thirty", "forty", "fifty", "sixty", "seventy", "eighty", "ninety")

    fun words(n: Long): String = when {
        n < 20 -> ONES[n.toInt()]
        n < 100 -> TENS[(n / 10).toInt()] + if (n % 10 != 0L) " " + ONES[(n % 10).toInt()] else ""
        n < 1000 -> ONES[(n / 100).toInt()] + " hundred" + if (n % 100 != 0L) " " + words(n % 100) else ""
        n < 1_000_000 -> words(n / 1000) + " thousand" + if (n % 1000 != 0L) " " + words(n % 1000) else ""
        else -> words(n / 1_000_000) + " million" + if (n % 1_000_000 != 0L) " " + words(n % 1_000_000) else ""
    }
}
