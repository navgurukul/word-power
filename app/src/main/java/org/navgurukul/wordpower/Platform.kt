package org.navgurukul.wordpower

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import org.navgurukul.wordpower.domain.DAY_MS
import org.navgurukul.wordpower.domain.Days
import org.navgurukul.wordpower.domain.EllaLink
import org.navgurukul.wordpower.domain.GrammarLinks
import org.navgurukul.wordpower.domain.LearnerState
import org.navgurukul.wordpower.domain.NudgeFacts
import org.navgurukul.wordpower.domain.Nudges
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import java.util.concurrent.TimeUnit
import java.util.Calendar

/** Opens Ella, NavGurukul's speaking app, ideally straight into a talk about [words]. */
object EllaApp {
    enum class Opened { PRACTICE, APP, STORE }

    fun open(ctx: Context, words: List<String>, lang: String?): Opened {
        val pm = ctx.packageManager
        val clean = EllaLink.clean(words)
        if (clean.isNotEmpty()) {
            val practice = Intent(Intent.ACTION_VIEW, Uri.parse(EllaLink.uri(clean, lang)))
                .setPackage(EllaLink.PACKAGE)
                .putStringArrayListExtra(EllaLink.EXTRA_WORDS, ArrayList(clean))
                .putExtra(EllaLink.EXTRA_SOURCE, EllaLink.SOURCE)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (practice.resolveActivity(pm) != null && runCatching { ctx.startActivity(practice) }.isSuccess) return Opened.PRACTICE
        }
        pm.getLaunchIntentForPackage(EllaLink.PACKAGE)?.let { launch ->
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (runCatching { ctx.startActivity(launch) }.isSuccess) return Opened.APP
        }
        val market = Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=${EllaLink.PACKAGE}$ELLA_REFERRER")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (runCatching { ctx.startActivity(market) }.isFailure) {
            runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=${EllaLink.PACKAGE}$ELLA_REFERRER")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        }
        return Opened.STORE
    }
}

/** Opens Grammar Power, NavGurukul's grammar app, ideally at one lesson. */
object GrammarPowerApp {
    fun installed(ctx: Context) = ctx.packageManager.getLaunchIntentForPackage(GrammarLinks.PACKAGE) != null

    /** "lesson" when Grammar Power opened at [lessonUri], "app" when only the app opened (a version without lesson links), null when it isn't installed. */
    fun open(ctx: Context, lessonUri: String?): String? {
        val pm = ctx.packageManager
        if (lessonUri != null) {
            val lesson = Intent(Intent.ACTION_VIEW, Uri.parse(lessonUri)).setPackage(GrammarLinks.PACKAGE).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (lesson.resolveActivity(pm) != null && runCatching { ctx.startActivity(lesson) }.isSuccess) return "lesson"
        }
        val launch = pm.getLaunchIntentForPackage(GrammarLinks.PACKAGE)?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) ?: return null
        return if (runCatching { ctx.startActivity(launch) }.isSuccess) "app" else null
    }
}

/**
 * A daily nudge at the learner's chosen hour, skipped on days they have already practised.
 *
 * Three things fire it, so it still arrives on phones that kill background apps:
 * a push from Firebase at the reminder time (see [Push]), a one-shot alarm set for the next reminder time (set again every time it fires, every time the
 * app opens, after a restart and after a clock change), and a WorkManager check every few hours
 * that shows any reminder the alarm missed. Either way it shows at most once a day.
 */
object Reminders {
    private const val CHANNEL = "daily"
    /** Intent extra on the reminder's tap: what showed it, so opens can be counted. */
    const val OPENED_FROM = "reminder_source"
    private const val REQ = 41
    private const val WORK = "daily-reminder-check"
    /** How long after the chosen time a late reminder may still show. */
    private const val LATE_MS = 5 * 60 * 60 * 1000L

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("reminders", Context.MODE_PRIVATE)

    fun canNotify(ctx: Context): Boolean =
        (Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) &&
            NotificationManagerCompat.from(ctx).areNotificationsEnabled()

    private fun pending(ctx: Context): PendingIntent = PendingIntent.getBroadcast(
        ctx, REQ, Intent(ctx, ReminderReceiver::class.java).setAction(ReminderReceiver.FIRE),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    /** Next time the clock shows [hour]:00, today if that is still ahead. */
    fun nextAt(hour: Int, now: Long): Long {
        val c = Calendar.getInstance().apply { timeInMillis = now; set(Calendar.HOUR_OF_DAY, hour); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) }
        if (c.timeInMillis <= now) c.add(Calendar.DAY_OF_YEAR, 1)
        return c.timeInMillis
    }

    /** Today's reminder time, [hour]:00. */
    fun todayAt(hour: Int, now: Long): Long = Calendar.getInstance().apply {
        timeInMillis = now; set(Calendar.HOUR_OF_DAY, hour); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    /** Whether [now] is inside today's reminder window: from the chosen time until a few hours later, and not after 11:30 PM. */
    fun inWindow(hour: Int, now: Long): Boolean {
        val start = todayAt(hour, now)
        val lastCall = todayAt(23, now) + 30 * 60 * 1000L
        return now >= start && now <= minOf(start + LATE_MS, maxOf(lastCall, start + 30 * 60 * 1000L))
    }

    fun schedule(ctx: Context, on: Boolean, hour: Int) {
        val am = ctx.getSystemService(AlarmManager::class.java) ?: return
        am.cancel(pending(ctx))
        val wm = runCatching { WorkManager.getInstance(ctx) }.getOrNull()
        Push.sync(ctx, on, hour)
        if (!on) { wm?.cancelUniqueWork(WORK); return }
        val at = nextAt(hour, System.currentTimeMillis())
        // Allowed even in Doze. Exact if the phone lets us; otherwise Android may move it by a few minutes.
        val exact = Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()
        runCatching {
            if (exact) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending(ctx))
            else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending(ctx))
        }.onFailure { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending(ctx)) }
        wm?.enqueueUniquePeriodicWork(
            WORK, ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<ReminderWorker>(3, TimeUnit.HOURS).build(),
        )
    }

    /** Sets the reminder up again from what is saved: after a restart, an update, a clock change or opening the app. */
    fun rearm(ctx: Context) {
        val st = Store(ctx).load()
        schedule(ctx, st.reminderOn, st.reminderHour)
    }

    /**
     * Shows today's reminder if it is due and hasn't been shown yet. [source] is what woke us:
     * "alarm", or "push" / "backup", which only fill in for a missed alarm inside the reminder window.
     */
    fun maybeShow(ctx: Context, source: String) {
        val late = source != "alarm"
        val st = Store(ctx).load()
        if (!st.reminderOn) return
        val now = System.currentTimeMillis()
        val today = Days.key(now)
        if (late && !inWindow(st.reminderHour, now)) return
        if (prefs(ctx).getString("shownOn", null) == today) return
        if (st.streakLast == today) return // already practised today
        if (show(ctx, st, now, source)) prefs(ctx).edit().putString("shownOn", today).apply()
    }

    /** Builds the next message in the rotation and posts it. Returns false if notifications are off. */
    fun show(ctx: Context, st: LearnerState = Store(ctx).load(), now: Long = System.currentTimeMillis(), source: String = "test"): Boolean {
        if (!canNotify(ctx)) { Analytics.event(ctx, "reminder_blocked", "source" to source); return false }
        val today = Days.key(now)
        val facts = NudgeFacts(
            streak = st.currentStreak(today, Days.key(now - DAY_MS)),
            due = st.dueWords(now).size,
            word = st.wordOfTheDay(today),
            learned = st.cards.size,
        )
        val p = prefs(ctx)
        val (nudge, next) = Nudges.pick(p.getInt("next", 0), facts)
        Analytics.event(ctx, "reminder_shown", "source" to source, "streak" to facts.streak, "due" to facts.due)
        p.edit().putInt("next", next).apply()

        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL, "Daily reminder", NotificationManager.IMPORTANCE_DEFAULT))
        val open = PendingIntent.getActivity(ctx, 0, Intent(ctx, MainActivity::class.java).putExtra(OPENED_FROM, source).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val n = NotificationCompat.Builder(ctx, CHANNEL)
            .setSmallIcon(R.drawable.ic_notify)
            .setContentTitle(nudge.title).setContentText(nudge.body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(nudge.body))
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setContentIntent(open).setAutoCancel(true)
            .build()
        return runCatching { NotificationManagerCompat.from(ctx).notify(1, n) }.isSuccess
    }

    /** Opens this app's notification settings, so the learner can turn notifications back on. */
    fun openSettings(ctx: Context) {
        val i = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (runCatching { ctx.startActivity(i) }.isFailure) {
            runCatching { ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${ctx.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        }
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        when (intent.action) {
            FIRE -> { Reminders.maybeShow(ctx, "alarm"); Reminders.rearm(ctx) } // and set tomorrow's
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED -> Reminders.rearm(ctx)
        }
    }
    companion object { const val FIRE = "org.navgurukul.wordpower.REMIND" }
}

/** The backup check: shows a reminder the alarm missed, and sets the alarm again in case the phone cleared it. */
class ReminderWorker(ctx: Context, params: WorkerParameters) : Worker(ctx, params) {
    override fun doWork(): Result {
        Reminders.maybeShow(applicationContext, "backup")
        val st = Store(applicationContext).load()
        if (st.reminderOn) Reminders.schedule(applicationContext, true, st.reminderHour)
        return Result.success()
    }
}

/** Tags Ella's Play page so Play Console can credit installs that came from Word Power (like the Grammar Power links). */
private const val ELLA_REFERRER = "&referrer=utm_source%3Dwordpower%26utm_medium%3Dcross_promo%26utm_campaign%3Della"
