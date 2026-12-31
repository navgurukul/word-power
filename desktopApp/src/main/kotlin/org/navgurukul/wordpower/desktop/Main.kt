package org.navgurukul.wordpower.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.navgurukul.wordpower.AppViewModel
import org.navgurukul.wordpower.DesktopHost
import org.navgurukul.wordpower.ui.*
import java.awt.Dimension
import java.awt.Toolkit
import javax.imageio.ImageIO

/** Word Power for Windows and Linux: the shared app in a window, phone-width in the middle of a wide one. */
fun main() {
    // One copy at a time: two would overwrite each other's progress. A second start (a double click on a slow laptop)
    // just ends.
    if (!SingleCopy.claim(DesktopHost.defaultHome())) return
    val host = DesktopHost()
    val vm = AppViewModel(host)
    // One event per start, so a laptop that is used shows up even if nobody finishes a lesson.
    val ramGb = runCatching {
        val os = java.lang.management.ManagementFactory.getOperatingSystemMXBean() as com.sun.management.OperatingSystemMXBean
        ((os.totalMemorySize + (1L shl 29)) shr 30).toInt()
    }.getOrDefault(0)
    host.event("desktop_open", listOf("cores" to Runtime.getRuntime().availableProcessors(), "ram_gb" to ramGb))
    // Sends what is still queued while the window closes, if it can within a second or two.
    Runtime.getRuntime().addShutdownHook(Thread { runCatching { host.analytics.flushSoon() } })
    val screen = Toolkit.getDefaultToolkit().screenSize
    // A landscape window, like other laptop apps: nearly the whole screen of a 1366 × 768 laptop above its taskbar, at
    // most 1280 × 800 on bigger screens. The screens stay a readable column in the middle.
    val width = minOf(1280, screen.width - 40).coerceAtLeast(720)
    val height = minOf(800, screen.height - 90).coerceAtLeast(520)
    val icon = AppViewModel::class.java.getResourceAsStream("/icon.png")?.use { BitmapPainter(ImageIO.read(it).toComposeImageBitmap()) }

    application {
        val state = rememberWindowState(size = DpSize(width.dp, height.dp), position = WindowPosition(Alignment.Center))
        Window(
            onCloseRequest = { host.voice.shutdown(); exitApplication() },
            state = state,
            title = "Word Power",
            icon = icon,
            onPreviewKeyEvent = { e -> e.key == Key.Escape && e.type == KeyEventType.KeyDown && DesktopBack.press() },
        ) {
            LaunchedEffect(Unit) { window.minimumSize = Dimension(360, 560) }
            // Hindi, Marathi and Gujarati, before the first screen draws (in-memory fonts load at once).
            val fonts = LocalFontFamilyResolver.current
            remember(fonts) { runBlocking { preloadScriptFonts(fonts) } }
            var copies by remember { mutableStateOf(0) }
            LaunchedEffect(Unit) { host.onCopied = { copies++ } }
            WordPowerTheme {
                Box(Modifier.fillMaxSize().background(Ella.bg), contentAlignment = Alignment.TopCenter) {
                    Box(Modifier.fillMaxHeight().widthIn(max = 560.dp)) { App(vm) }
                    // IT keeps all-users copies (Sama laptops) up to date, and learners there can't install anyway.
                    if (!DesktopHost.isMachineInstall) UpdateBar(host.versionName, Modifier.align(Alignment.BottomCenter)) { host.openUrl(it) }
                    CopiedBar(copies, Modifier.align(Alignment.BottomCenter))
                }
            }
        }
    }
}

/** Holds a lock file in the app's data folder for as long as this copy runs. */
private object SingleCopy {
    private var lock: java.nio.channels.FileLock? = null
    fun claim(home: java.io.File): Boolean = runCatching {
        home.mkdirs()
        val ch = java.io.RandomAccessFile(java.io.File(home, "running.lock"), "rw").channel
        lock = ch.tryLock()
        lock != null
    }.getOrDefault(true) // if locking itself fails, still start
}

/** "Copied": a computer has no share sheet, so shared text goes to the clipboard and this says so for a moment. */
@Composable
private fun CopiedBar(copies: Int, modifier: Modifier = Modifier) {
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(copies) { if (copies > 0) { shown = true; delay(3_500); shown = false } }
    if (!shown) return
    Box(modifier.padding(bottom = 96.dp).clip(RoundedCornerShape(20.dp)).background(Ella.ink).padding(horizontal = 18.dp, vertical = 10.dp)) {
        Txt("Copied. Paste it into any chat.", sans(14.sp, FontWeight.Bold), color = Ella.white)
    }
}

/**
 * "A new version is ready": shown when GitHub has a newer release than this copy. Looks once, a minute after start,
 * and stays silent when offline or when anything goes wrong.
 */
@Composable
private fun UpdateBar(version: String, modifier: Modifier = Modifier, open: (String) -> Unit) {
    var update by remember { mutableStateOf<Updates.Release?>(null) }
    var hidden by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(60_000)
        update = withContext(Dispatchers.IO) { Updates.newer(System.getProperty("wordpower.releases").orEmpty(), version) }
    }
    val u = update ?: return
    if (hidden) return
    Row(
        modifier.padding(12.dp).widthIn(max = 520.dp).fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Ella.ink)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Txt("Word Power ${u.version} is ready.", sans(14.sp, FontWeight.Bold), Modifier.weight(1f), color = Ella.white)
        GhostButton("Later") { hidden = true }
        Spacer(Modifier.width(8.dp))
        PrimaryButton("Download", Modifier.width(130.dp)) { open(u.page) }
    }
}
