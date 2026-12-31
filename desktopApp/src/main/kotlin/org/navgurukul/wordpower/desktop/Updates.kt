package org.navgurukul.wordpower.desktop

import org.navgurukul.wordpower.data.httpGet

/** The update check: is there a release on GitHub newer than this copy? */
object Updates {
    data class Release(val version: String, val page: String)

    /** The newest release of [repo] ("owner/name") if it is newer than [current]; null if not, or on any failure. */
    fun newer(repo: String, current: String): Release? {
        if (repo.isBlank() || current == "dev") return null
        return runCatching { parse(httpGet("https://api.github.com/repos/$repo/releases/latest")) }.getOrNull()
            ?.takeIf { isNewer(it.version, current) }
    }

    /** The version ("v1.2.6" → "1.2.6") and web page of a GitHub "latest release" answer. */
    fun parse(json: String): Release? {
        fun field(name: String) = Regex("\"$name\"\\s*:\\s*\"([^\"]*)\"").find(json)?.groupValues?.get(1)
        val tag = field("tag_name") ?: return null
        val page = field("html_url") ?: return null
        return Release(tag.removePrefix("desktop-").removePrefix("v"), page)
    }

    /** Compares dotted versions number by number: 1.2.10 is newer than 1.2.9. */
    fun isNewer(candidate: String, current: String): Boolean {
        fun nums(v: String) = v.split('.', '-').map { it.toIntOrNull() ?: 0 }
        val a = nums(candidate); val b = nums(current)
        for (i in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrElse(i) { 0 }; val y = b.getOrElse(i) { 0 }
            if (x != y) return x > y
        }
        return false
    }
}
