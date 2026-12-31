package org.navgurukul.wordpower

import org.junit.Assert.*
import org.junit.Test
import org.navgurukul.wordpower.data.*
import java.io.File
import java.nio.file.Files

/** The word lists: reading the sheet's CSV, downloading, and never losing a good list to a bad download. */
class ContentTest {
    init { TestContent.load() }

    private val sheet = "https://docs.google.com/spreadsheets/d/e/2PACX-abc/pub?gid=0&single=true&output=csv"
    private fun dir(): File = Files.createTempDirectory("content").toFile()
    private fun levels(gid: Boolean = true) = "key,name,description,examples,gid,url\n" +
        (1..5).joinToString("\n") { "$it,Name $it,Desc $it,\"a, b\",${if (gid) 100 + it else ""}," } + "\nplacement,Level test,,,${if (gid) 99 else ""},\n"
    private val bundled = TestContent::read

    @Test fun csvHandlesQuotesCommasAndLineBreaks() {
        val rows = Csv.parse("a,b,c\r\n\"x, y\",\"he said \"\"hi\"\"\",\"two\nlines\"\n\n")
        assertEquals(listOf(listOf("a", "b", "c"), listOf("x, y", "he said \"hi\"", "two\nlines")), rows)
        assertEquals("x, y", Csv.records("a,b\n\"x, y\",2")[0]["a"])
        assertEquals("1", Csv.records("﻿A ,B\n1,2")[0]["a"]) // Excel's BOM and stray spaces in headers
    }

    @Test fun wordRowsAreReadByColumnNameAndBadRowsAreSkipped() {
        val csv = "gu,word,definition,pos,example1,example2,hi,topic,alt\n" +
            "ઉછીનું લેવું,borrow,to take and give back,verb,Can I {borrow} it?,She {borrowed} money.,उधार लेना,5,borrowed|borrows\n" +
            "x,Bad Word,def,verb,A {b} c.,A {b} c.,x,1,\n" +
            "x,nobraces,def,verb,No braces here.,A {nobraces} c.,x,1,\n" +
            "x,first,def,noun,{First} is first.,A {first} c.,x,1,\n"
        val problems = mutableListOf<String>()
        val ws = ContentParser.words(csv, defaultLevel = 3, problems = problems)
        assertEquals(listOf("borrow"), ws.map { it.word })
        val w = ws.single()
        assertEquals(3, w.level); assertEquals(5, w.topic); assertEquals("📘", w.emoji)
        assertEquals("work", w.group) // no group column: the closest group to the old topic number
        assertEquals("उधार लेना", w.meanings[Language.HINDI]); assertEquals("ઉછીનું લેવું", w.meanings[Language.GUJARATI])
        assertNull(w.meanings[Language.MARATHI])
        assertEquals("to take and give back", w.meaningIn(Language.MARATHI)) // no Marathi yet: English instead
        assertEquals(listOf("borrowed", "borrows"), w.alt)
        assertEquals(3, problems.size)
    }

    @Test fun bundledListsLoadWithoutInternet() {
        val repo = ContentRepo(FileDir(dir()), bundled, "")
        assertFalse(repo.configured)
        assertEquals(SyncResult.NotConfigured, repo.sync(listOf("level-1.csv"), "hi"))
        repo.loadWordBank()
        assertEquals(listOf("Starter", "Basic", "Everyday", "Confident", "Advanced"), WordBank.levels.map { it.name })
        assertTrue(WordBank.all.size > 2000)
    }

    @Test fun sheetTabsAreFoundByGid() {
        val repo = ContentRepo(FileDir(dir()), bundled, sheet)
        val src = ContentParser.sources(levels()).first { it.key == "3" }
        assertEquals(sheet.replace("gid=0", "gid=103"), repo.urlFor(src, "level-3.csv"))
        val direct = src.copy(url = "https://example.org/x.csv")
        assertEquals("https://example.org/x.csv", repo.urlFor(direct, "level-3.csv"))
        val plain = ContentRepo(FileDir(dir()), bundled, "https://example.org/words/levels.csv")
        assertEquals("https://example.org/words/level-3.csv", plain.urlFor(ContentParser.sources(levels(gid = false)).first { it.key == "3" }, "level-3.csv"))
    }

    @Test fun syncDownloadsOnlyWhatIsAskedAndTheAppThenUsesIt() {
        val fetched = mutableListOf<String>()
        val edited = TestContent.read("level-2.csv")!!.trimEnd() +
            "\nzebrafish,2,8,animals,noun,🐟,a small striped fish,I see a {zebrafish} in the tank.,The {zebrafish} swims fast.,,ज़ेब्राफ़िश,झेब्राफिश,ઝીબ્રાફિશ\n"
        val net = mapOf(
            sheet to levels(),
            sheet.replace("gid=0", "gid=102") to edited,
            sheet.replace("gid=0", "gid=99") to TestContent.read("placement.csv")!!,
        )
        val d = dir()
        val repo = ContentRepo(FileDir(d), bundled, sheet, fetch = { fetched += it; net.getValue(it) }, clock = { 42L })
        val r = repo.sync(listOf("placement.csv", "level-2.csv"), "mr")
        assertEquals(SyncResult.Updated(listOf("levels.csv", "placement.csv", "level-2.csv")), r)
        assertEquals(3, fetched.size) // levels 1, 3, 4, 5 were not downloaded
        assertTrue(File(d, "level-2.csv").isFile); assertFalse(File(d, "level-3.csv").exists())
        assertEquals(42L to "mr", repo.lastSync())
        repo.loadWordBank()
        assertTrue(WordBank.has("zebrafish"))
        assertEquals("Name 2", WordBank.level(2).name)
        assertTrue(WordBank.inLevel(3).size > 400) // still read from the copy inside the app
        TestContent.repo.loadWordBank() // put the shipped lists back for other tests
    }

    @Test fun aBadDownloadNeverReplacesAGoodList() {
        val d = dir()
        val good = ContentRepo(FileDir(d), bundled, sheet, fetch = { url -> if (url == sheet) levels() else TestContent.read("level-1.csv")!! })
        assertTrue(good.sync(listOf("level-1.csv"), "hi") is SyncResult.Updated)
        val before = File(d, "level-1.csv").readText()
        // Someone breaks the sheet: the tab comes back as an error page, or with the columns renamed.
        for (broken in listOf("<html>Sorry, unable to open the file</html>", "w,meaning\ncat,बिल्ली\n")) {
            val bad = ContentRepo(FileDir(d), bundled, sheet, fetch = { url -> if (url == sheet) levels() else broken })
            assertTrue(bad.sync(listOf("level-1.csv"), "hi") is SyncResult.Failed)
            assertEquals(before, File(d, "level-1.csv").readText())
        }
        // No internet at all.
        val offline = ContentRepo(FileDir(d), bundled, sheet, fetch = { throw java.io.IOException("Unable to resolve host") })
        val r = offline.sync(listOf("level-1.csv"), "hi")
        assertTrue(r is SyncResult.Failed && r.reason.contains("resolve"))
        assertEquals(before, File(d, "level-1.csv").readText())
    }
}
