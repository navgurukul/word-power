package org.navgurukul.wordpower.data

/**
 * The word lists are plain CSV, the format Google Sheets gives for "Publish to the web" (one tab per file):
 *
 *  levels.csv     key, name, description, examples, gid, url      (key is 1..5, or "placement")
 *  placement.csv  the same columns as a level, a few clear words from every level, for the level test
 *  level-N.csv    word, level, topic, group, pos, emoji, definition, example1, example2, alt, hi, mr, gu, ...
 *
 * Columns are found by name, so their order doesn't matter and new language columns (ta, bn...) can be added.
 * Rows that break the rules (no {word} in an example, a bad headword) are skipped, never shown to learners.
 */
object Csv {
    /** RFC 4180: commas, "quoted, fields", doubled "" quotes and line breaks inside quotes. */
    fun parse(text: String): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        var row = mutableListOf<String>()
        val cell = StringBuilder()
        var quoted = false
        var i = 0
        val s = text.removePrefix("﻿")
        while (i < s.length) {
            val c = s[i]
            if (quoted) {
                if (c == '"') {
                    if (i + 1 < s.length && s[i + 1] == '"') { cell.append('"'); i++ } else quoted = false
                } else cell.append(c)
            } else when (c) {
                '"' -> quoted = true
                ',' -> { row += cell.toString(); cell.clear() }
                '\r' -> {}
                '\n' -> { row += cell.toString(); cell.clear(); rows += row; row = mutableListOf() }
                else -> cell.append(c)
            }
            i++
        }
        if (cell.isNotEmpty() || row.isNotEmpty()) { row += cell.toString(); rows += row }
        return rows.filter { r -> r.any { it.isNotBlank() } }
    }

    /** Rows as maps from lower-case column name to trimmed value. */
    fun records(text: String): List<Map<String, String>> {
        val rows = parse(text)
        if (rows.isEmpty()) return emptyList()
        val head = rows[0].map { it.trim().lowercase() }
        return rows.drop(1).map { r -> head.indices.associate { head[it] to (r.getOrNull(it) ?: "").trim() } }
    }
}

/** A row in levels.csv: where to download one list from. */
data class ListSource(val key: String, val level: Level?, val gid: String, val url: String)

object ContentParser {
    private val HEADWORD = Regex("^[a-z]+$")
    private val POS = setOf("noun", "verb", "adjective", "adverb")

    fun sources(csv: String): List<ListSource> = Csv.records(csv).mapNotNull { r ->
        val key = r["key"].orEmpty().ifBlank { r["level"].orEmpty() }.lowercase()
        if (key.isBlank()) return@mapNotNull null
        val n = key.toIntOrNull()
        val level = n?.let {
            Level(
                it, r["name"].orEmpty().ifBlank { "Level $it" }, r["description"].orEmpty(),
                r["examples"].orEmpty().split(',', '|').map(String::trim).filter(String::isNotBlank),
            )
        }
        ListSource(key, level, r["gid"].orEmpty(), r["url"].orEmpty())
    }

    fun levels(csv: String): List<Level> = sources(csv).mapNotNull { it.level }.sortedBy { it.n }

    /**
     * Words from one list, with meanings in every language column present. [defaultLevel] is used when the
     * list has no level column (a sheet tab per level). [problems] collects skipped rows, for the build checks.
     */
    fun words(csv: String, defaultLevel: Int = 0, problems: MutableList<String>? = null): List<Word> =
        Csv.records(csv).mapNotNull { r -> word(r, defaultLevel, problems) }

    private fun word(r: Map<String, String>, defaultLevel: Int, problems: MutableList<String>?): Word? {
        val w = r["word"].orEmpty().lowercase()
        fun bad(why: String): Word? { problems?.add("$w: $why"); return null }
        if (!HEADWORD.matches(w)) return bad("headword")
        val pos = r["pos"].orEmpty().lowercase()
        if (pos !in POS) return bad("pos '$pos'")
        val def = r["definition"].orEmpty()
        if (def.isBlank()) return bad("no definition")
        val examples = listOf(r["example1"].orEmpty(), r["example2"].orEmpty())
        if (!examples.all(Example::isValid)) return bad("examples need one {word} each, not first")
        val level = r["level"]?.toIntOrNull() ?: defaultLevel
        if (level !in 1..9) return bad("level")
        val meanings = Language.entries.filter { it != Language.ENGLISH }
            .mapNotNull { lang -> r[lang.code]?.takeIf { it.isNotBlank() }?.let { lang to it } }.toMap()
        val topic = r["topic"]?.toIntOrNull()?.coerceIn(0, TOPIC_NAMES.lastIndex) ?: 0
        return Word(
            word = w, pos = pos, emoji = r["emoji"].orEmpty().ifBlank { "📘" }, definition = def,
            meanings = meanings, examples = examples,
            alt = r["alt"].orEmpty().split('|', ' ', ',').map { it.trim().lowercase() }.filter { it.isNotBlank() },
            level = level, topic = topic, group = (Groups.of(r["group"]) ?: Groups.fromTopic(topic)).slug,
        )
    }
}
