package org.navgurukul.wordpower

import org.navgurukul.wordpower.data.ContentRepo
import org.navgurukul.wordpower.data.WordBank
import java.io.File
import java.nio.file.Files

/** Loads the word lists that ship in the app (app/src/main/assets/content) into [WordBank], once per test run. */
object TestContent {
    val assets: File = listOf(File("../app/src/main/assets/content"), File("app/src/main/assets/content")).first { it.isDirectory }
    fun read(name: String): String? = File(assets, name).takeIf { it.isFile }?.readText()

    val repo: ContentRepo by lazy { ContentRepo(FileDir(Files.createTempDirectory("wp").toFile()), ::read, "") }

    @Synchronized fun load() {
        if (WordBank.all.isEmpty()) repo.loadWordBank()
    }
}
