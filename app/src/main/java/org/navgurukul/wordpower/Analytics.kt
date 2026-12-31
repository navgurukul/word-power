package org.navgurukul.wordpower

import android.content.Context
import android.os.Bundle
import com.google.firebase.analytics.FirebaseAnalytics

/**
 * Anonymous usage analytics (Google Analytics for Firebase), set up the same way as in Kagaz.
 *
 * Privacy rules for this file:
 *  - Never log what a learner typed or said, or which words they got wrong.
 *  - Only counts and coarse categories (e.g. "learned=5", "kind=badge", "source=push").
 *  - Advertising ID, Android ID and ad personalisation are disabled in the manifest.
 *  - Learners can switch collection off in Settings.
 *
 * Acquisition: Firebase records where each install came from (Play Store search, a campaign or a tagged
 * cross-promotion link) on its first_open event, using Google Play's install referrer. Share links are the plain
 * Play link, never tagged (Growth.PLAY_LINK), so those installs show up as Play Store traffic. That's why the install-referrer permission is kept, unlike in Kagaz.
 *
 * If google-services.json is absent (local dev), Firebase is not configured and every call is a no-op.
 */
object Analytics {
    private const val PREFS = "analytics"
    private var fa: FirebaseAnalytics? = null

    /** Safe to call many times, from the app or from a background receiver. */
    fun init(ctx: Context) {
        if (fa != null) return
        if (!Push.available(ctx)) return
        fa = runCatching { FirebaseAnalytics.getInstance(ctx.applicationContext) }.getOrNull()
        fa?.setAnalyticsCollectionEnabled(enabled(ctx))
    }

    fun enabled(ctx: Context): Boolean = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean("on", true)

    fun setEnabled(ctx: Context, on: Boolean) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean("on", on).apply()
        init(ctx)
        fa?.setAnalyticsCollectionEnabled(on)
    }

    fun screen(name: String) = event(FirebaseAnalytics.Event.SCREEN_VIEW, FirebaseAnalytics.Param.SCREEN_NAME to name)

    fun property(name: String, value: String?) { runCatching { fa?.setUserProperty(name, value?.take(36)) } }

    fun event(name: String, vararg params: Pair<String, Any>) {
        val f = fa ?: return
        val b = Bundle()
        params.forEach { (k, v) ->
            when (v) {
                is Int -> b.putLong(k, v.toLong())
                is Long -> b.putLong(k, v)
                is Boolean -> b.putString(k, v.toString())
                else -> b.putString(k, v.toString().take(100))
            }
        }
        runCatching { f.logEvent(name, b) }
    }

    /** For background code (alarm, push), which may run before the app has opened. */
    fun event(ctx: Context, name: String, vararg params: Pair<String, Any>) { init(ctx); event(name, *params) }
}
