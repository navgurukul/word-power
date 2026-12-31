package org.navgurukul.voice

import android.content.Context
import com.google.android.gms.tasks.Tasks
import com.google.android.play.core.splitinstall.SplitInstallManager
import com.google.android.play.core.splitinstall.SplitInstallManagerFactory
import com.google.android.play.core.splitinstall.SplitInstallRequest
import com.google.android.play.core.splitinstall.SplitInstallSessionState
import com.google.android.play.core.splitinstall.SplitInstallStateUpdatedListener
import com.google.android.play.core.splitinstall.model.SplitInstallSessionStatus
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/** Brings the module `:voice` from Play, and takes it away. */
internal interface Delivery {
    /** It is on its way right now. Blocks: not on the main thread. */
    fun coming(): Boolean
    /** Brings it, or waits for one already on its way. [done] runs once; false when it won't come this time. */
    fun fetch(done: (Boolean) -> Unit)
    /** Play removes it later, when the phone is idle. */
    fun remove()
}

internal class PlayDelivery(app: Context) : Delivery {
    private val manager: SplitInstallManager? = runCatching { SplitInstallManagerFactory.create(app) }.getOrNull()

    override fun coming(): Boolean = moving() != null

    private fun moving(): SplitInstallSessionState? = runCatching {
        Tasks.await(manager!!.sessionStates, 5, TimeUnit.SECONDS).firstOrNull { MODULE in it.moduleNames() && it.status() in MOVING }
    }.getOrNull() // null too when the app isn't from Play

    override fun fetch(done: (Boolean) -> Unit) {
        val m = manager ?: return done(false)
        val over = AtomicBoolean()
        lateinit var listener: SplitInstallStateUpdatedListener
        fun end(ok: Boolean) {
            if (over.getAndSet(true)) return
            runCatching { m.unregisterListener(listener) }
            done(ok)
        }
        // Only this download's news: an older one that failed can still report while a new one starts.
        var session = 0
        fun news(s: SplitInstallSessionState) {
            if (session != 0 && s.sessionId() == session) when (s.status()) {
                SplitInstallSessionStatus.INSTALLED -> end(true)
                // Asking the learner to confirm a download would interrupt a lesson: the phone's voice reads instead.
                SplitInstallSessionStatus.FAILED, SplitInstallSessionStatus.CANCELED, SplitInstallSessionStatus.REQUIRES_USER_CONFIRMATION -> end(false)
                else -> {}
            }
        }
        fun follow(id: Int) {
            session = id
            m.getSessionState(id).addOnSuccessListener { it?.let(::news) } // what it reported before we knew its number
        }
        listener = SplitInstallStateUpdatedListener(::news)
        runCatching {
            m.registerListener(listener)
            moving()?.let { return follow(it.sessionId()) }
            m.startInstall(SplitInstallRequest.newBuilder().addModule(MODULE).build())
                .addOnSuccessListener { id -> if (id == 0) end(true) else follow(id) } // 0: it was already here
                .addOnFailureListener { end(false) }
        }.onFailure { end(false) }
    }

    override fun remove() { runCatching { manager?.deferredUninstall(listOf(MODULE)) } }

    private companion object {
        const val MODULE = "voice"
        val MOVING = setOf(
            SplitInstallSessionStatus.PENDING, SplitInstallSessionStatus.DOWNLOADING,
            SplitInstallSessionStatus.DOWNLOADED, SplitInstallSessionStatus.INSTALLING,
        )
    }
}
