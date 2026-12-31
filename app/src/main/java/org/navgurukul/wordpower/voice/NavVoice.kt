package org.navgurukul.wordpower.voice

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.util.Log
import org.navgurukul.voice.SharedVoice
import java.util.concurrent.CompletableFuture
import java.util.concurrent.Executors
import java.util.concurrent.Future

/**
 * The NavGurukul voice (Hindi + English), all on the phone. The voice itself, one copy for all our apps on a phone, is
 * [SharedVoice]; this class prepares lines ahead and plays them. Until it is ready, or if anything fails, the caller uses
 * the phone's voice instead; nothing is shown as an error. Every line is made on one background thread.
 */
class NavVoice(ctx: Context) {
    private val worker = Executors.newSingleThreadExecutor { r -> Thread(r, "voice-lines").apply { isDaemon = true } }
    private val voice = SharedVoice.of(ctx)
    @Volatile private var started = false

    /** Gets the voice ready. Call it only when the learner's voice is this one: nobody else needs it. */
    fun start() { started = true; voice.start() }

    /** Lines can be spoken with it. */
    val ready: Boolean get() = voice.ready

    /** Still on its way from Play (shown as a short note in Settings). */
    val downloading: Boolean get() = started && voice.state == SharedVoice.State.DOWNLOADING

    private val cache = object : LinkedHashMap<String, Clip>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Clip>?) = size > 24
    }

    /**
     * Starts speaking [text] into samples (22,050 Hz mono) on the voice's thread; lines queue in order, so a list can
     * be prepared ahead while an earlier line plays. The result is null on any failure. Cancel what is no longer needed.
     */
    fun synthAsync(text: String, speed: Float): Future<Clip?> {
        val said = TextStep.forSpeech(text)
        val key = "$speed|$said"
        if (!ready || said.isEmpty()) return CompletableFuture.completedFuture(null)
        synchronized(cache) { cache[key] }?.let { return CompletableFuture.completedFuture(it) }
        return worker.submit<Clip?> {
            try {
                voice.say(said, speed)?.let { Clip(it.samples, it.rate) }?.also { c -> synchronized(cache) { cache[key] = c } }
            } catch (t: Throwable) {
                Log.w(TAG, "synthesis failed", t); null
            }
        }
    }

    class Clip(val samples: FloatArray, val sampleRate: Int)

    companion object {
        private const val TAG = "NavVoice"

        /** Plays a clip to the end (blocking), unless [stopped] turns true; returns false if it was stopped. */
        fun play(clip: Clip, stopped: () -> Boolean): Boolean {
            val pcm = ShortArray(clip.samples.size) { i -> (clip.samples[i].coerceIn(-1f, 1f) * 32767f).toInt().toShort() }
            val min = AudioTrack.getMinBufferSize(clip.sampleRate, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
            val track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()
                )
                .setAudioFormat(
                    AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(clip.sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build()
                )
                .setBufferSizeInBytes(maxOf(min, 8192))
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
            try {
                track.play()
                var off = 0
                val step = 2048
                while (off < pcm.size) {
                    if (stopped()) { track.pause(); track.flush(); return false }
                    val n = track.write(pcm, off, minOf(step, pcm.size - off))
                    if (n <= 0) break
                    off += n
                }
                // Let the buffered tail play out.
                val frames = pcm.size
                val deadline = System.currentTimeMillis() + 2000
                while (track.playbackHeadPosition < frames && System.currentTimeMillis() < deadline) {
                    if (stopped()) { track.pause(); track.flush(); return false }
                    Thread.sleep(15)
                }
                return true
            } finally {
                runCatching { track.stop() }
                track.release()
            }
        }
    }
}
