package org.navgurukul.wordpower

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** The GPL asks that the licence and the way to the source code reach everyone who gets the voice engine. */
class VoiceLicencesTest {
    private fun file(vararg paths: String) = paths.map(::File).first { it.exists() }
    private fun text(name: String) = file("src/main/assets/licences/$name.txt", "app/src/main/assets/licences/$name.txt").readText()

    @Test fun everyLicenceIsInTheAppInFull() {
        assertTrue("END OF TERMS AND CONDITIONS" in text("gpl-3.0") && "Version 3, 29 June 2007" in text("gpl-3.0"))
        assertTrue("END OF TERMS AND CONDITIONS" in text("apache-2.0"))
        assertTrue(text("mit").let { "Michael Hansen" in it && "Microsoft Corporation" in it })
    }

    @Test fun theNoticeNamesTheEngineVersionTheAppUses() {
        val version = Regex("sherpa-onnx-static-link-onnxruntime-([0-9.]+)\\.aar").find(file("../voice/build.gradle.kts", "voice/build.gradle.kts").readText())!!.groupValues[1]
        assertTrue("sherpa-onnx $version," in text("voice") && "sherpa-onnx/tree/v$version" in text("voice"))
        assertTrue("espeak-ng/tree/" in text("voice") && "CC BY 4.0" in text("voice"))
    }
}
