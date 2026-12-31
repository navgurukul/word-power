package org.navgurukul.wordpower

import android.content.Context
import android.content.Intent
import android.speech.RecognizerIntent

/** Speaking practice uses the phone's own speech recogniser (usually Google's), through its standard screen. */
object Speech {
    fun intent(prompt: String): Intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
        .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-IN")
        .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
        .putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
        .putExtra(RecognizerIntent.EXTRA_PROMPT, prompt)

    fun available(ctx: Context): Boolean =
        runCatching { ctx.packageManager.queryIntentActivities(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH), 0).isNotEmpty() }.getOrDefault(false)

    /** The recogniser's guesses from its result. */
    fun results(data: Intent?): List<String> = data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS).orEmpty()
}
