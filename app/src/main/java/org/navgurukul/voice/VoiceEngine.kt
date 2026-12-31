package org.navgurukul.voice

/** One spoken line: samples from -1 to 1, one channel. */
class Sound(val samples: FloatArray, val rate: Int)

/**
 * What the on-demand module `:voice` (the speech engine and NavGurukul's voice) offers the app. The app itself never
 * names the module's class, because the module may not be on the phone: see [OwnEngine].
 */
interface VoiceEngine {
    fun say(text: String, speed: Float): Sound
}
