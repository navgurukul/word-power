package org.navgurukul.wordpower

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import org.navgurukul.wordpower.domain.Days
import org.navgurukul.wordpower.domain.WidgetDays

/**
 * Home-screen widget: today's word, its meaning in the learner's language and a sentence. The app writes this week's
 * words ([WidgetDays]) whenever it saves, so the widget changes word each day on its own. Tap: the word's sheet.
 *
 * A refresh just after midnight ([scheduleMidnight]) makes the new day's word appear within minutes, not after the
 * launcher's next periodic update (up to hours later).
 */
class WordWidget : AppWidgetProvider() {
    override fun onUpdate(ctx: Context, manager: AppWidgetManager, ids: IntArray) {
        ids.forEach { manager.updateAppWidget(it, views(ctx)) }
        scheduleMidnight(ctx)
    }

    override fun onReceive(ctx: Context, intent: Intent) {
        when (intent.action) {
            MIDNIGHT, Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED, Intent.ACTION_DATE_CHANGED -> redraw(ctx)
            else -> super.onReceive(ctx, intent)
        }
    }

    override fun onEnabled(ctx: Context) { Analytics.event(ctx, "widget_added"); scheduleMidnight(ctx) }

    override fun onDisabled(ctx: Context) {
        ctx.getSystemService(AlarmManager::class.java)?.cancel(midnightIntent(ctx))
    }

    companion object {
        const val OPEN_WORD = "org.navgurukul.wordpower.OPEN_WORD"
        private const val PREFS = "wordpower_widget"
        private const val KEY = "days"
        private const val MIDNIGHT = "org.navgurukul.wordpower.WIDGET_MIDNIGHT"
        /** The shortest window Android allows for an inexact alarm: the word changes by 00:10. */
        private const val WINDOW_MS = 10 * 60 * 1000L

        private fun midnightIntent(ctx: Context): PendingIntent = PendingIntent.getBroadcast(
            ctx, 1, Intent(ctx, WordWidget::class.java).setAction(MIDNIGHT),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        /** Asks to be woken just after the next local midnight (inexact: no special permission needed). */
        fun scheduleMidnight(ctx: Context, now: Long = System.currentTimeMillis()) {
            val am = ctx.getSystemService(AlarmManager::class.java) ?: return
            runCatching { am.setWindow(AlarmManager.RTC, nextMidnight(now) + 5_000, WINDOW_MS, midnightIntent(ctx)) }
        }

        /** The start of the next local day after [now], in epoch ms. */
        fun nextMidnight(now: Long, zone: java.util.TimeZone = java.util.TimeZone.getDefault()): Long =
            java.util.Calendar.getInstance(zone).apply {
                timeInMillis = now
                add(java.util.Calendar.DAY_OF_YEAR, 1)
                set(java.util.Calendar.HOUR_OF_DAY, 0); set(java.util.Calendar.MINUTE, 0)
                set(java.util.Calendar.SECOND, 0); set(java.util.Calendar.MILLISECOND, 0)
            }.timeInMillis

        /** Redraws every placed widget for today and arms the next midnight refresh. */
        private fun redraw(ctx: Context) {
            val manager = AppWidgetManager.getInstance(ctx)
            val ids = manager.getAppWidgetIds(ComponentName(ctx, WordWidget::class.java))
            if (ids.isEmpty()) return
            manager.updateAppWidget(ids, views(ctx))
            scheduleMidnight(ctx)
        }

        /** Stores the app's words for the widget and redraws every placed widget. */
        fun save(ctx: Context, text: String) {
            ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, text).apply()
            val manager = AppWidgetManager.getInstance(ctx)
            val ids = manager.getAppWidgetIds(ComponentName(ctx, WordWidget::class.java))
            if (ids.isNotEmpty()) { manager.updateAppWidget(ids, views(ctx)); scheduleMidnight(ctx) }
        }

        internal fun views(ctx: Context): RemoteViews {
            val text = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null)
            val day = WidgetDays.pick(WidgetDays.decode(text), Days.key(System.currentTimeMillis()))
            val v = RemoteViews(ctx.packageName, R.layout.widget_word)
            if (day == null) {
                v.setTextViewText(R.id.widget_word, ctx.getString(R.string.widget_empty_word))
                v.setTextViewText(R.id.widget_meaning, ctx.getString(R.string.widget_empty_meaning))
                v.setTextViewText(R.id.widget_example, "")
            } else {
                v.setTextViewText(R.id.widget_word, day.word)
                v.setTextViewText(R.id.widget_meaning, listOf(day.pos, day.meaning).filter { it.isNotBlank() }.joinToString(" · "))
                v.setTextViewText(R.id.widget_example, day.example)
            }
            val open = Intent(ctx, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                .apply { day?.let { putExtra(OPEN_WORD, it.word) } }
            val pending = PendingIntent.getActivity(ctx, 0, open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            v.setOnClickPendingIntent(R.id.widget_root, pending)
            return v
        }
    }
}
