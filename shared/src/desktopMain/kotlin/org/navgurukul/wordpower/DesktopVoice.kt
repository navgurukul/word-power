package org.navgurukul.wordpower

import java.io.BufferedWriter
import java.util.Base64

/** The computer's own text-to-speech: Windows' built-in voices, or espeak-ng on Linux; silent if there is none. */
object DesktopVoice {
    fun forThisComputer(): Voice = if (DesktopHost.isWindows) WindowsVoice() else EspeakVoice()
}

/**
 * Windows speech (SAPI) through one PowerShell process, started on first use and kept for the session, so a word
 * speaks at once. Each line sent to it is a command: S speak now (stopping what is playing), Q speak after,
 * X stop, R rate. An Indian English voice is chosen when the computer has one.
 */
class WindowsVoice : Voice {
    private var proc: Process? = null
    private var input: BufferedWriter? = null
    private var broken = false
    override val ready get() = !broken
    override var slow = false
        set(v) { field = v; send("R${if (v) -3 else 0}") }

    @Synchronized
    private fun send(line: String) {
        if (broken) return
        runCatching {
            if (proc?.isAlive != true) start()
            input!!.apply { write(line.replace('\r', ' ').replace('\n', ' ')); newLine(); flush() }
        }.onFailure { broken = true }
    }

    private fun start() {
        val encoded = Base64.getEncoder().encodeToString(SCRIPT.toByteArray(Charsets.UTF_16LE))
        val p = ProcessBuilder(
            "powershell.exe", "-NoLogo", "-NoProfile", "-NonInteractive", "-WindowStyle", "Hidden",
            "-ExecutionPolicy", "Bypass", "-EncodedCommand", encoded,
        ).redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start()
        proc = p
        input = p.outputStream.bufferedWriter(Charsets.UTF_8)
        if (slow) input!!.apply { write("R-3"); newLine(); flush() }
    }

    override fun say(text: String) = sayAll(listOf(text))
    override fun sayAll(lines: List<String>) {
        lines.filter { it.isNotBlank() }.forEachIndexed { i, t -> send((if (i == 0) "S" else "Q") + t) }
    }
    override fun stop() { if (proc?.isAlive == true) send("X") }
    override fun shutdown() { runCatching { input?.close() }; proc?.destroy() }

    private companion object {
        // Flags: 1 = speak asynchronously, 2 = stop what is playing first. Voice languages are hex LCIDs: 4009 is en-IN.
        val SCRIPT = """
            ${'$'}ErrorActionPreference = 'SilentlyContinue'
            [Console]::InputEncoding = [Text.Encoding]::UTF8
            ${'$'}v = New-Object -ComObject SAPI.SpVoice
            ${'$'}all = @(${'$'}v.GetVoices())
            try {
                ${'$'}c = New-Object -ComObject SAPI.SpObjectTokenCategory
                ${'$'}c.SetId('HKEY_LOCAL_MACHINE\SOFTWARE\Microsoft\Speech_OneCore\Voices', ${'$'}false)
                ${'$'}all += @(${'$'}c.EnumerateTokens())
            } catch {}
            foreach (${'$'}t in ${'$'}all) { if (${'$'}t.GetAttribute('Language') -match '(^|;)4009') { try { ${'$'}v.Voice = ${'$'}t; break } catch {} } }
            while (${'$'}true) {
                ${'$'}l = [Console]::In.ReadLine()
                if (${'$'}l -eq ${'$'}null) { break }
                if (${'$'}l.Length -lt 1) { continue }
                ${'$'}c = ${'$'}l.Substring(0, 1); ${'$'}x = ${'$'}l.Substring(1)
                switch (${'$'}c) {
                    'S' { [void]${'$'}v.Speak(${'$'}x, 3) }
                    'Q' { [void]${'$'}v.Speak(${'$'}x, 1) }
                    'X' { [void]${'$'}v.Speak('', 3) }
                    'R' { ${'$'}v.Rate = [int]${'$'}x }
                }
            }
        """.trimIndent()
    }
}

/** Linux: espeak-ng (or espeak) when installed, one process per line; silent otherwise. */
class EspeakVoice : Voice {
    private val exe = listOf("espeak-ng", "espeak").firstOrNull { cmd ->
        System.getenv("PATH").orEmpty().split(java.io.File.pathSeparator).any { java.io.File(it, cmd).canExecute() }
    }
    private var current: Process? = null
    override val ready = exe != null
    override var slow = false

    override fun say(text: String) = sayAll(listOf(text))
    override fun sayAll(lines: List<String>) {
        val e = exe ?: return
        stop()
        current = runCatching { ProcessBuilder(e, "-v", "en", "-s", if (slow) "120" else "160", lines.joinToString(". ")).start() }.getOrNull()
    }
    override fun stop() { current?.destroy(); current = null }
    override fun shutdown() = stop()
}
