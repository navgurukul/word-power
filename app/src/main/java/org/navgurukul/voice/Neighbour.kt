package org.navgurukul.voice

import android.content.ContentProviderClient
import android.content.Context
import java.io.FileNotFoundException

/** What an app can do for the others right now. */
internal enum class Offer { HERE, COMING, NOTHING, SILENT }

/** Another of our apps on this phone, asked through its [VoiceProvider]. All calls block: not on the main thread. */
internal interface Neighbour {
    val pkg: String
    /** When it was first installed: of two apps that both have the voice, the older one keeps it. */
    val since: Long
    fun offer(): Offer
    /** Null when it can't speak now. */
    fun say(text: String, speed: Float): Sound?
    /** Lets the other app go; the next call asks for it again. */
    fun close() {}
}

/** Keep one of these per app: a call that hangs then holds up only the calls to that app. */
internal class InstalledNeighbour(private val app: Context, override val pkg: String) : Neighbour {
    override val since get() = firstInstalled(app, pkg)
    private val patient = Patient("voice-neighbour")
    private var client: ContentProviderClient? = null

    override fun offer(): Offer = patient.run {
        try {
            val name = ask { it.call(VoiceProvider.HAVE, null, null)?.getString(VoiceProvider.HAVE) }
            if (name == null) Offer.SILENT else runCatching { Offer.valueOf(name) }.getOrDefault(Offer.NOTHING)
        } catch (e: SecurityException) {
            Offer.NOTHING // an older version that doesn't know this app yet
        }
    } ?: Offer.SILENT // the phone didn't let it start, or it hangs

    override fun say(text: String, speed: Float): Sound? =
        if (patient.stuck) null
        else patient.run { ask { c -> c.openFile(VoiceProvider.line(pkg, text, speed), "r")?.let(VoiceProvider::receive) } }

    /**
     * An "unstable" client on purpose: if the other app crashes, a normal one would take this app down with it.
     * It is kept open, so the other app isn't started again, with its voice to load, for every line.
     */
    private fun <T> ask(what: (ContentProviderClient) -> T?): T? {
        val c = synchronized(this) {
            client ?: app.contentResolver.acquireUnstableContentProviderClient(VoiceProvider.address(pkg))?.also { client = it }
        } ?: return null
        try {
            return what(c)
        } catch (e: SecurityException) {
            throw e
        } catch (e: FileNotFoundException) { // it can't say this line
            return null
        } catch (e: Exception) { // it crashed, was updated or removed: the next call starts afresh
            close()
            throw e
        }
    }

    override fun close() {
        val c = synchronized(this) { client.also { client = null } }
        runCatching { c?.close() }
    }

    companion object {
        fun firstInstalled(ctx: Context, pkg: String): Long =
            runCatching { ctx.packageManager.getPackageInfo(pkg, 0).firstInstallTime }.getOrDefault(Long.MAX_VALUE)
    }
}
