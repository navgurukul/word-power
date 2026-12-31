package org.navgurukul.voice

import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Runs calls that may never come back (into the voice's native engine, or into another app) on one thread of its own,
 * and gives up on them after [seconds]. So a call that hangs costs one thread, not the learner's sound: the caller gets
 * null and the phone's voice reads.
 */
internal class Patient(name: String, private val seconds: Long = 25) {
    private val thread = Executors.newSingleThreadExecutor { r -> Thread(r, name).apply { isDaemon = true } }
    @Volatile private var late: AtomicBoolean? = null

    /** A call that was given up on is still running. */
    val stuck: Boolean get() = late?.get() == false

    /** Null when [what] fails, gives null or takes too long. */
    fun <T> run(what: () -> T?): T? {
        val given = AtomicBoolean() // nobody waits for it any more
        val over = AtomicBoolean()
        val call = thread.submit(Callable { try { if (given.get()) null else what() } finally { over.set(true) } })
        return try {
            call.get(seconds, TimeUnit.SECONDS)
        } catch (e: TimeoutException) {
            given.set(true)
            if (!stuck) late = over
            null
        } catch (e: Exception) {
            null
        }
    }
}
