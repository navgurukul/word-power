package org.navgurukul.voice

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.net.Uri
import android.os.Bundle
import android.os.ParcelFileDescriptor
import java.io.DataInputStream
import java.io.FileNotFoundException
import java.io.InputStream
import java.nio.ByteBuffer
import kotlin.concurrent.thread

/**
 * Speaks for NavGurukul's other apps on this phone, so that only one of them has to keep the voice (about 57 MB).
 * In the manifest as "(application id).voice". [Neighbour] is the other end.
 *
 * Apps update at different times: never change what a method answers, only add.
 */
class VoiceProvider : ContentProvider() {
    override fun onCreate() = true

    /** What this app can do now. */
    override fun call(method: String, arg: String?, extras: Bundle?): Bundle? {
        val voice = voiceFor(callingPackage) ?: return null
        return if (method == HAVE) Bundle().apply { putString(HAVE, voice.offer().name) } else null
    }

    /**
     * Says a line ([line] is its address): the sample rate, the number of samples, and the samples as 16-bit numbers,
     * through a pipe, because a sentence is too big for an ordinary answer between two apps. Android closes this app's
     * end of a file it hands over; it doesn't for one inside a Bundle.
     */
    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        val voice = voiceFor(callingPackage) ?: throw FileNotFoundException()
        val text = uri.getQueryParameter(TEXT)?.takeIf { it.isNotBlank() && it.length <= MOST_TEXT } ?: throw FileNotFoundException("No text")
        val speed = (uri.getQueryParameter(SPEED)?.toFloatOrNull()?.takeIf { it.isFinite() } ?: 1f).coerceIn(0.5f, 2f)
        return send(voice.own.say(text, speed) ?: throw FileNotFoundException("The voice isn't here"))
    }

    private fun voiceFor(caller: String?): SharedVoice? {
        val ctx = context ?: return null
        if (!OurApps.trusted(ctx, caller)) throw SecurityException("Not a NavGurukul app")
        return SharedVoice.of(ctx)
    }

    override fun query(uri: Uri, columns: Array<String>?, selection: String?, args: Array<String>?, order: String?): Cursor? = null
    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, args: Array<String>?) = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, args: Array<String>?) = 0

    internal companion object {
        const val SUFFIX = ".voice"
        const val HAVE = "have"
        private const val TEXT = "text"
        private const val SPEED = "speed"
        private const val MOST_TEXT = 1000
        private const val MOST_SAMPLES = 22050 * 120

        fun address(pkg: String): Uri = Uri.parse("content://$pkg$SUFFIX")
        fun line(pkg: String, text: String, speed: Float): Uri =
            address(pkg).buildUpon().appendPath("say").appendQueryParameter(TEXT, text).appendQueryParameter(SPEED, "$speed").build()

        fun send(sound: Sound): ParcelFileDescriptor {
            val (read, write) = ParcelFileDescriptor.createPipe()
            val bytes = pack(sound)
            thread(name = "voice-send", isDaemon = true) {
                // The other app may be gone, or may not want the line any more.
                runCatching { ParcelFileDescriptor.AutoCloseOutputStream(write).use { it.write(bytes) } }
            }
            return read
        }

        fun receive(from: ParcelFileDescriptor): Sound = unpack(ParcelFileDescriptor.AutoCloseInputStream(from))

        fun pack(sound: Sound): ByteArray {
            val bytes = ByteBuffer.allocate(8 + sound.samples.size * 2).putInt(sound.rate).putInt(sound.samples.size)
            for (s in sound.samples) bytes.putShort((s.coerceIn(-1f, 1f) * 32767f).toInt().toShort())
            return bytes.array()
        }

        fun unpack(from: InputStream): Sound = DataInputStream(from).use {
            val rate = it.readInt()
            val count = it.readInt()
            require(rate in 8000..48000 && count in 1..MOST_SAMPLES) { "$count samples at $rate" }
            val shorts = ByteBuffer.wrap(ByteArray(count * 2).also(it::readFully)).asShortBuffer()
            Sound(FloatArray(count) { i -> shorts.get(i) / 32767f }, rate)
        }
    }
}
