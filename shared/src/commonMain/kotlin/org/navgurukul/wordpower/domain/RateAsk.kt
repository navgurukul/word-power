package org.navgurukul.wordpower.domain

/**
 * When to show the quiet "Rate on Play" card on Home. Never a pop-up, never in the middle of practice.
 * Asks only after the app has been opened a few times and has really helped (practice sessions finished).
 * "Not now" waits a few more opens; after two "Not now"s, or once they tap Rate, it never asks again.
 * The same rule as every NavGurukul app (reference: navgurukul/photo-resizer core/RateAsk.kt).
 */
data class RateAsk(
    val opens: Int = 0,         // times the app was opened
    val done: Int = 0,          // practice sessions finished
    val rated: Boolean = false, // tapped "Rate on Play"
    val notNow: Int = 0,        // times they said "Not now"
    val nextAt: Int = 0,        // don't ask again before this many opens
) {
    val shouldAsk: Boolean
        get() = !rated && notNow < MAX_NOT_NOW && opens >= MIN_OPENS && done >= MIN_DONE && opens >= nextAt

    fun opened() = copy(opens = opens + 1)
    fun didSomething() = copy(done = done + 1)
    fun rate() = copy(rated = true)
    fun later() = copy(notNow = notNow + 1, nextAt = opens + WAIT_OPENS)

    companion object {
        const val MIN_OPENS = 3
        const val MIN_DONE = 2
        const val WAIT_OPENS = 5
        const val MAX_NOT_NOW = 2
    }
}
