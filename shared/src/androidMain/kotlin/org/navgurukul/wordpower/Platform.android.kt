package org.navgurukul.wordpower

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import org.navgurukul.wordpower.data.ContentDir
import java.io.File

internal actual val ioDispatcher: CoroutineDispatcher = Dispatchers.IO

/** The downloaded word lists, as files in a folder. */
class FileDir(private val dir: File) : ContentDir {
    override fun read(name: String): String? = File(dir, name).takeIf { it.isFile }?.readText()
    override fun write(name: String, text: String) { dir.mkdirs(); File(dir, name).writeText(text) }
    override fun exists(name: String) = File(dir, name).isFile
    override fun replace(from: String, to: String) {
        val src = File(dir, from); val dst = File(dir, to)
        if (!src.renameTo(dst)) { dst.delete(); src.renameTo(dst) }
    }
}
