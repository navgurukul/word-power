package org.navgurukul.voice

import android.annotation.SuppressLint
import android.content.Context
import android.util.Log
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * NavGurukul's own Hindi + English voice, one copy for all our apps on a phone, offline.
 *
 * The first app that needs it downloads it (the on-demand module `:voice`: engine and voice, about 57 MB on the
 * phone). Every other app of ours asks that one to speak, through [VoiceProvider], and downloads nothing. If that app
 * is removed, the next one that needs the voice downloads it. Until the voice is ready, or when anything fails, [say]
 * gives null and the caller reads with the phone's voice: nothing is ever shown as an error.
 *
 * This folder (org/navgurukul/voice) and the module `voice/` are the same in every app that has the voice: change them
 * in all of them. How to add it to another app: docs/shared-voice.md.
 */
class SharedVoice internal constructor(
    private val app: Context,
    private val delivery: Delivery,
    private val neighbours: () -> List<Neighbour>,
    internal val own: OwnVoice,
    private val clock: ScheduledExecutorService,
) {
    enum class State { DOWNLOADING, READY, MISSING }

    /** This app's own copy; [OwnEngine] outside tests. */
    internal interface OwnVoice {
        fun here(): Boolean
        fun say(text: String, speed: Float): Sound?
    }

    @Volatile var state = State.DOWNLOADING
        private set
    val ready: Boolean get() = state == State.READY

    /** The application id of the app that speaks: this one, or the one that has the voice. Null until [ready]. */
    @Volatile var speaker: String? = null
        private set

    private val started = AtomicBoolean()
    @Volatile private var neighbour: Neighbour? = null
    @Volatile private var misses = 0 // lines in a row the other app didn't say
    private var waits = 0
    private var failures = 0 // downloads in a row that didn't come

    // Tied to this install, so a phone restored from a backup starts fresh.
    private val since = InstalledNeighbour.firstInstalled(app, app.packageName)
    private val prefs = app.getSharedPreferences("shared_voice", Context.MODE_PRIVATE)
    /** Starts in a row in which another app had the voice but this phone didn't let it speak. */
    private var silentStarts: Int
        get() = prefs.getInt("silent_$since", 0)
        set(v) = prefs.edit().putInt("silent_$since", v).apply()
    /** Sharing doesn't work on this phone (some close apps in the background): this app keeps its own copy. */
    private val alone: Boolean get() = silentStarts >= SILENT_STARTS

    /** Gets the voice ready. Call it only when the learner's voice is this one: nobody else needs the download. */
    fun start() {
        if (!started.getAndSet(true)) clock.execute(::find)
    }

    /** What this app can do for the others. */
    internal fun offer(): Offer = when {
        own.here() -> Offer.HERE
        delivery.coming() -> Offer.COMING
        else -> Offer.NOTHING
    }

    /** Says [text] at [speed]; null when the caller should use the phone's voice. Blocks: not on the main thread. */
    fun say(text: String, speed: Float): Sound? {
        if (!ready || text.isBlank()) return null
        val n = neighbour ?: return own.say(text, speed)
        val sound = n.say(text, speed)
        if (sound != null) misses = 0
        else if (++misses >= MISSES) { // it was updated or removed: look again
            misses = 0
            state = State.DOWNLOADING
            clock.schedule(::find, 5, TimeUnit.SECONDS)
        }
        return sound
    }

    private fun find() {
        try {
            val offers = neighbours().map { Near(it, it.offer()) }
            val plan = plan(own.here(), since, app.packageName, offers, delivery.coming(), alone, waits < WAITS)
            Log.i(TAG, "$plan; others: ${offers.joinToString { "${it.app.pkg} ${it.offer}" }}")
            offers.forEach { if ((plan as? Plan.Neighbour)?.app !== it.app) it.app.close() }
            when (plan) {
                Plan.Own -> if (own.say(HELLO, 1f) != null) speakWith(null) else state = State.MISSING
                is Plan.Neighbour -> askToSpeak(plan)
                Plan.Wait -> { waits++; clock.schedule(::find, WAIT_SECONDS, TimeUnit.SECONDS) }
                Plan.Download -> delivery.fetch { ok ->
                    // Look again: another of our apps may have brought it at the same moment, and one copy is enough.
                    clock.execute { if (ok && own.here()) find() else later() }
                }
                Plan.Silent -> missed()
            }
        } catch (e: Exception) {
            Log.w(TAG, "Could not find the voice", e)
            state = State.MISSING
        }
    }

    private fun askToSpeak(plan: Plan.Neighbour) {
        if (plan.app.say(HELLO, 1f) == null) { // also loads its voice, so the learner's first tap doesn't wait
            if (own.here() && own.say(HELLO, 1f) != null) speakWith(null) else missed()
            return
        }
        silentStarts = 0
        if (plan.dropOwn) delivery.remove()
        speakWith(plan.app)
    }

    /** The download didn't come, often because the phone is offline: try again by itself, less and less often. */
    private fun later() {
        state = State.MISSING
        clock.schedule(::find, minOf(RETRY_SECONDS shl minOf(failures++, 5), RETRY_MOST_SECONDS), TimeUnit.SECONDS)
    }

    /** Another app has the voice but didn't speak. Once can be chance; the second time this app gets its own. */
    private fun missed() {
        silentStarts++
        if (alone) find() else state = State.MISSING
    }

    private fun speakWith(n: Neighbour?) {
        neighbour = n
        speaker = n?.pkg ?: app.packageName
        failures = 0
        state = State.READY
    }

    companion object {
        private const val TAG = "SharedVoice"
        private const val HELLO = "Hello."
        private const val MISSES = 2
        private const val SILENT_STARTS = 2
        private const val WAIT_SECONDS = 15L
        private const val WAITS = 40 // ten minutes
        private const val RETRY_SECONDS = 30L
        private const val RETRY_MOST_SECONDS = 600L

        @SuppressLint("StaticFieldLeak") // the application context
        @Volatile private var one: SharedVoice? = null

        /** One for the whole app, so the app and those it speaks for share one engine. */
        fun of(ctx: Context): SharedVoice = one ?: synchronized(this) {
            one ?: run {
                val app = ctx.applicationContext ?: ctx
                val engine = OwnEngine(app)
                val known = HashMap<String, Neighbour>()
                SharedVoice(
                    app, PlayDelivery(app), { OurApps.others(app).map { known.getOrPut(it) { InstalledNeighbour(app, it) } } },
                    object : OwnVoice {
                        override fun here() = engine.here()
                        override fun say(text: String, speed: Float) = engine.say(text, speed)
                    },
                    Executors.newSingleThreadScheduledExecutor { r -> Thread(r, "navgurukul-voice").apply { isDaemon = true } },
                ).also { one = it }
            }
        }

        /** Where the voice comes from. */
        internal fun plan(ownHere: Boolean, since: Long, pkg: String, near: List<Near>, ownComing: Boolean, alone: Boolean, mayWait: Boolean): Plan {
            val order = compareBy<Near>({ it.app.since }, { it.app.pkg })
            val holder = near.filter { it.offer == Offer.HERE }.minWithOrNull(order).takeUnless { alone }
            if (ownHere) {
                val older = holder != null && (holder.app.since < since || (holder.app.since == since && holder.app.pkg < pkg))
                return if (older) Plan.Neighbour(holder!!.app, dropOwn = true) else Plan.Own
            }
            return when {
                holder != null -> Plan.Neighbour(holder.app, dropOwn = false)
                ownComing || alone -> Plan.Download
                near.any { it.offer == Offer.COMING } && mayWait -> Plan.Wait
                near.any { it.offer == Offer.SILENT } -> Plan.Silent
                else -> Plan.Download
            }
        }
    }

    internal class Near(val app: Neighbour, val offer: Offer)

    internal sealed interface Plan {
        data object Own : Plan
        data class Neighbour(val app: org.navgurukul.voice.Neighbour, val dropOwn: Boolean) : Plan
        /** Another app is downloading it. */
        data object Wait : Plan
        data object Download : Plan
        /** Another app may have it, but the phone didn't let it answer. */
        data object Silent : Plan
    }
}
