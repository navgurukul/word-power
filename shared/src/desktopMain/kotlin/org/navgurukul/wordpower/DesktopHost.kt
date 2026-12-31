package org.navgurukul.wordpower

import org.navgurukul.wordpower.data.ContentDir
import org.navgurukul.wordpower.domain.Share
import java.awt.Desktop
import java.awt.Toolkit
import java.awt.datatransfer.StringSelection
import java.io.File
import java.net.URI
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/** Text files in one folder, each written to a temporary file first and then moved into place. */
class FileDir(private val dir: File) : ContentDir {
    init { dir.mkdirs() }
    private fun at(name: String) = File(dir, name)
    override fun read(name: String): String? = at(name).takeIf { it.isFile }?.readText()
    override fun write(name: String, text: String) {
        val tmp = File(dir, "$name.tmp")
        tmp.writeText(text)
        Files.move(tmp.toPath(), at(name).toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
    }
    override fun exists(name: String) = at(name).isFile
    override fun replace(from: String, to: String) {
        Files.move(at(from).toPath(), at(to).toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
    }
    fun delete(name: String) { at(name).delete() }
}

/**
 * Word Power on a Windows or Linux computer: what the shared app needs from it.
 *
 * Progress is a text file in the learner's own app-data folder. The word lists ship inside the app (the same files as
 * Android's, put on the classpath at build time under /content), and nothing is ever downloaded. A computer has no
 * reminders, store rating or speech recognition. Usage stats go to Google Analytics through [DesktopAnalytics], queued
 * on disk while the computer is offline, when the build carries the GA stream and secret (system properties
 * `wordpower.ga.stream` and `wordpower.ga.secret`); without them there are none and the setting is hidden.
 */
class DesktopHost(
    private val home: File = defaultHome(),
    override val versionName: String = System.getProperty("jpackage.app-version") ?: "dev",
    override val voice: Voice = DesktopVoice.forThisComputer(),
    gaStream: String = System.getProperty("wordpower.ga.stream").orEmpty(),
    gaSecret: String = System.getProperty("wordpower.ga.secret").orEmpty(),
    send: (String, String) -> Boolean = DesktopAnalytics::post,
    startAnalytics: Boolean = true,
) : Host {
    private val files = FileDir(home)
    private val settings = java.util.Properties().apply { files.read(SETTINGS)?.let { load(it.reader()) } }

    /** Who sent the stats: a random id made on first use, kept in settings. Never anything about the learner. */
    private val clientId: String by lazy {
        settings.getProperty(CLIENT_ID) ?: DesktopAnalytics.newId().also { settings.setProperty(CLIENT_ID, it); saveSettings() }
    }
    val analytics = DesktopAnalytics(
        home, gaStream, gaSecret,
        distribution = when { isStoreInstall -> "ms_store"; isMachineInstall -> "sama_rms"; else -> "download" },
        os = if (isWindows) "windows" else "linux",
        version = versionName,
        clientId = { clientId },
        send = send,
        startThread = startAnalytics,
    )

    override val storeName: String? = null

    override fun loadState(): String? = files.read(STATE)
    override fun saveState(text: String) = files.write(STATE, text)
    override fun wipeState() = files.delete(STATE)

    override val contentDir: ContentDir = FileDir(File(home, "content"))
    override fun bundled(name: String): String? =
        DesktopHost::class.java.getResourceAsStream("/content/$name")?.use { it.readBytes().toString(Charsets.UTF_8) }
    /** Empty: only the lists inside the app. */
    override val contentUrl: String = ""

    override val canRecognizeSpeech = false

    override val device = "computer"
    override val hasReminders = false
    override fun scheduleReminder(on: Boolean, hour: Int) {}
    override fun canNotify() = false
    override fun openNotificationSettings() {}
    override fun sendTestReminder() = false

    /** Called after a share was copied, so the window can say so. */
    var onCopied: () -> Unit = {}

    /** No share sheet on a computer: the text goes to the clipboard, ready to paste into a chat. */
    override fun share(s: Share): Boolean = runCatching {
        Toolkit.getDefaultToolkit().systemClipboard.setContents(StringSelection(s.text), null)
    }.isSuccess.also { if (it) onCopied() }
    override fun rateOnStore() {}
    override val canOpenElla = false
    override fun openElla(words: List<String>, lang: String?) = "none"

    override fun openUrl(url: String) {
        runCatching {
            val d = Desktop.getDesktop()
            if (url.startsWith("mailto:") && d.isSupported(Desktop.Action.MAIL)) d.mail(URI(url)) else d.browse(URI(url))
        }.onFailure {
            // Some Linux desktops lack AWT's Desktop support.
            runCatching { ProcessBuilder(if (isWindows) listOf("rundll32", "url.dll,FileProtocolHandler", url) else listOf("xdg-open", url)).start() }
        }
    }

    override val deviceLine: String
        get() = "Word Power $versionName · ${System.getProperty("os.name")} ${System.getProperty("os.version")} · ${Runtime.getRuntime().availableProcessors()} cores"

    override val hasAnalytics get() = analytics.configured
    override fun event(name: String, params: List<Pair<String, Any>>) { if (analyticsOn) analytics.event(name, params) }
    override fun property(name: String, value: String?) = analytics.property(name, value)
    override var analyticsOn: Boolean
        get() = settings.getProperty(ANALYTICS, "1") == "1"
        set(v) {
            settings.setProperty(ANALYTICS, if (v) "1" else "0")
            saveSettings()
            if (!v) analytics.clear()
        }

    @Synchronized private fun saveSettings() =
        files.write(SETTINGS, java.io.StringWriter().also { settings.store(it, null) }.toString())

    companion object {
        const val STATE = "state.txt"
        private const val SETTINGS = "settings.properties"
        private const val ANALYTICS = "analyticsOn"
        private const val CLIENT_ID = "analyticsId"

        /**
         * Installed for every user of the computer (the .msi that IT pushes to Sama laptops), not by one learner.
         * IT updates those copies, so they don't offer downloads either.
         */
        val isMachineInstall: Boolean = System.getProperty("wordpower.install") == "machine"

        /** Installed from the Microsoft Store (the MSIX, built with -PstoreBuild=true). The Store updates it. */
        val isStoreInstall: Boolean = System.getProperty("wordpower.install") == "store"
        val isWindows: Boolean = System.getProperty("os.name").orEmpty().startsWith("Windows", ignoreCase = true)

        /** %APPDATA%\Word Power on Windows; ~/.local/share/word-power elsewhere. */
        fun defaultHome(): File = if (isWindows) File(System.getenv("APPDATA") ?: System.getProperty("user.home"), "Word Power")
        else File(System.getenv("XDG_DATA_HOME") ?: (System.getProperty("user.home") + "/.local/share"), "word-power")
    }
}
