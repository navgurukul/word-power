package org.navgurukul.wordpower.data

import kotlin.time.Clock

/** What happened when the app tried to download word lists. */
sealed interface SyncResult {
    /** Every list asked for was downloaded, checked and saved. */
    data class Updated(val lists: List<String>) : SyncResult
    /** No download address is set in this build: the lists inside the app are used. */
    data object NotConfigured : SyncResult
    /** The download failed (no internet, or a list didn't pass the checks): the lists already on the phone are kept. */
    data class Failed(val reason: String) : SyncResult
}

/**
 * Keeps the word lists on the phone and refreshes them from the published sheet.
 *
 * Reading never touches the network: each list comes from the last good download in [dir], or else from the
 * copy that ships inside the app ([bundled]), so the app always works offline. [sync] downloads only the lists
 * asked for (the learner's level and the level test), checks them, and swaps them in atomically, so a bad edit
 * in the sheet or a dropped connection can never leave the learner with a broken list.
 *
 * [manifestUrl] is the published levels tab. Each list's address comes from its row there: an absolute `url`,
 * else the same published sheet with that row's `gid`, else `level-N.csv` next to the levels file (any static host).
 */
class ContentRepo(
    private val dir: ContentDir,
    private val bundled: (String) -> String?,
    private val manifestUrl: String,
    private val fetch: (String) -> String = ::httpGet,
    private val clock: () -> Long = { Clock.System.now().toEpochMilliseconds() },
) {

    val configured: Boolean get() = manifestUrl.isNotBlank()

    fun read(name: String): String? = runCatching { dir.read(name) }.getOrNull() ?: bundled(name)

    fun levels(): List<Level> = read(LEVELS)?.let(ContentParser::levels)?.takeIf { it.isNotEmpty() } ?: DEFAULT_LEVELS

    /** Loads every level list on the phone into [WordBank]. Call after a sync, and at start-up. */
    fun loadWordBank() {
        val levels = levels()
        val words = levels.flatMap { lv -> read(levelFile(lv.n))?.let { ContentParser.words(it, lv.n) }.orEmpty() }
        WordBank.load(words, levels)
    }

    /** Words for the level test, by level. Falls back to the first words of each level list. */
    fun placementWords(): Map<Int, List<Word>> {
        val fromList = read(PLACEMENT)?.let { ContentParser.words(it) }.orEmpty().filter { WordBank.has(it.word) }
        val byLevel = fromList.groupBy { it.level }
        return WordBank.levelNumbers.associateWith { n ->
            byLevel[n]?.takeIf { it.size >= 4 }?.map { WordBank[it.word] } ?: WordBank.inLevel(n).take(12)
        }.filterValues { it.isNotEmpty() }
    }

    /** When the lists were last downloaded (0 = never), and for which meaning language. */
    fun lastSync(): Pair<Long, String> = dir.read(STAMP)?.split('|')
        ?.let { (it.getOrNull(0)?.toLongOrNull() ?: 0L) to it.getOrElse(1) { "" } } ?: (0L to "")

    fun hasDownloaded(name: String) = dir.exists(name)

    /**
     * Downloads the levels list and then [names] (e.g. "placement.csv", "level-3.csv"). Blocking: call it off the
     * main thread. [lang] is only recorded, since each list carries every language.
     */
    fun sync(names: List<String>, lang: String): SyncResult {
        if (!configured) return SyncResult.NotConfigured
        return try {
            val manifest = fetch(manifestUrl)
            val sources = ContentParser.sources(manifest)
            if (sources.none { it.level != null }) return SyncResult.Failed("The levels list is empty or has no 'key' column.")
            save(LEVELS, manifest)
            val done = mutableListOf(LEVELS)
            for (name in names.distinct().filter { it != LEVELS }) {
                val key = keyOf(name)
                val src = sources.firstOrNull { it.key == key }
                val text = fetch(urlFor(src, name))
                val words = ContentParser.words(text, key.toIntOrNull() ?: 0)
                if (words.size < MIN_WORDS) return SyncResult.Failed("$name has only ${words.size} usable words.")
                save(name, text); done += name
            }
            dir.write(STAMP, "${clock()}|$lang")
            SyncResult.Updated(done)
        } catch (e: Exception) {
            SyncResult.Failed(e.message ?: e::class.simpleName ?: "error")
        }
    }

    internal fun urlFor(src: ListSource?, name: String): String = when {
        src != null && src.url.isNotBlank() -> src.url
        src != null && src.gid.isNotBlank() && GID.containsMatchIn(manifestUrl) -> manifestUrl.replace(GID, "gid=${src.gid}")
        else -> sibling(manifestUrl, name)
    }

    /** Writes a list next to the others only once it is complete, so a dropped write never leaves half a list. */
    private fun save(name: String, text: String) {
        dir.write("$name.tmp", text)
        dir.replace("$name.tmp", name)
    }

    companion object {
        const val LEVELS = "levels.csv"
        const val PLACEMENT = "placement.csv"
        private const val STAMP = "synced.txt"
        /** A downloaded list with fewer good rows than this is treated as a mistake and not used. */
        const val MIN_WORDS = 10
        private val GID = Regex("gid=[0-9]+")
        fun levelFile(n: Int) = "level-$n.csv"
        private fun keyOf(name: String) = name.removeSuffix(".csv").removePrefix("level-")

        /** [name] in the same folder as the address [base], as a browser resolves a relative link. */
        internal fun sibling(base: String, name: String): String {
            val path = base.substringBefore('#').substringBefore('?')
            val origin = Regex("^[a-zA-Z][a-zA-Z0-9+.-]*://[^/]*").find(path)?.value ?: ""
            val rest = path.removePrefix(origin)
            return origin + rest.substringBeforeLast('/', "") + "/" + name
        }
    }
}

/** The folder on the phone that keeps the downloaded word lists. */
interface ContentDir {
    /** The file's text, or null if there is no such file. */
    fun read(name: String): String?
    fun write(name: String, text: String)
    fun exists(name: String): Boolean
    /** Moves [from] onto [to], replacing it. */
    fun replace(from: String, to: String)
}

/** Downloads [url] as text, following redirects. Blocking: call it off the main thread. */
expect fun httpGet(url: String): String
