package org.navgurukul.wordpower

import android.content.Context
import com.google.firebase.FirebaseApp
import com.google.firebase.messaging.FirebaseMessaging
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import java.util.Calendar
import java.util.TimeZone

/**
 * Firebase Cloud Messaging, as a wake-up call for the daily reminder.
 *
 * The phone joins one topic named after the UTC half-hour when its reminder is due, such as
 * "remind-1330" for 7 PM in India. A scheduled job (.github/workflows/daily-reminders.yml) sends a
 * data-only message to each half-hour's topic. The message carries no text: the phone picks its own
 * reminder and skips days already practised, exactly as when the local alarm fires.
 *
 * Push reaches phones whose makers clear alarms of apps in the background. If the build has no
 * google-services.json, Firebase isn't set up and this does nothing; the local alarm still works.
 */
object Push {
    private const val PREFIX = "remind-"

    fun available(ctx: Context): Boolean = runCatching { FirebaseApp.getApps(ctx).isNotEmpty() }.getOrDefault(false)

    /** The topic for a reminder at local [hour], in the UTC half-hour at or just after it. */
    fun topic(hour: Int, now: Long, zone: TimeZone = TimeZone.getDefault()): String {
        val c = Calendar.getInstance(zone).apply {
            timeInMillis = now; set(Calendar.HOUR_OF_DAY, hour); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }
        val utcMin = Math.floorMod(c.timeInMillis / 60_000L, 24 * 60L).toInt()
        val slot = ((utcMin + 29) / 30 * 30) % (24 * 60)
        return PREFIX + "%02d%02d".format(slot / 60, slot % 60)
    }

    /** Joins the topic for the reminder time, leaving the old one, or leaves it when reminders are off. */
    fun sync(ctx: Context, on: Boolean, hour: Int) {
        if (!available(ctx)) return
        val prefs = ctx.getSharedPreferences("reminders", Context.MODE_PRIVATE)
        val old = prefs.getString("topic", null)
        val want = if (on) topic(hour, System.currentTimeMillis()) else null
        if (old == want) return
        val fm = runCatching { FirebaseMessaging.getInstance() }.getOrNull() ?: return
        if (old != null) fm.unsubscribeFromTopic(old)
        if (want == null) { prefs.edit().remove("topic").apply(); return }
        // Remember the topic only once Firebase confirms, so a failure is tried again next time.
        fm.subscribeToTopic(want).addOnSuccessListener { prefs.edit().putString("topic", want).apply() }
    }

    /** Forget the joined topic, so the next [sync] joins again (after Firebase issues a new token). */
    fun forget(ctx: Context) { ctx.getSharedPreferences("reminders", Context.MODE_PRIVATE).edit().remove("topic").apply() }
}

class PushService : FirebaseMessagingService() {
    override fun onMessageReceived(message: RemoteMessage) {
        if (message.data["type"] == "daily") Reminders.maybeShow(applicationContext, "push")
    }

    override fun onNewToken(token: String) {
        Push.forget(applicationContext)
        Reminders.rearm(applicationContext)
    }
}
