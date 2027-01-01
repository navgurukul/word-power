package org.navgurukul.wordpower.web

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.platform.Font
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.ComposeViewport
import kotlinx.browser.document
import kotlinx.coroutines.async
import kotlinx.coroutines.await
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.ExperimentalResourceApi
import org.navgurukul.wordpower.AppViewModel
import org.navgurukul.wordpower.WebHost
import org.navgurukul.wordpower.ui.*
import org.navgurukul.wordpower.web.resources.Res
import kotlin.js.Promise

/**
 * Word Power on the web: fetches the word lists and the fonts for Indian scripts, then shows the shared app over the
 * whole page (its own layout follows the width: see Wide.kt).
 */
@OptIn(ExperimentalComposeUiApi::class)
fun main() {
    listenForBack { WebBack.press() }
    listenForKeys { LearnerKeys.press(it) }
    // Its own box: Compose empties the one it gets, and the loading screen has to stay until there is something to see.
    ComposeViewport(document.getElementById("app")!!) {
        var host by remember { mutableStateOf<WebHost?>(null) }
        val fonts = LocalFontFamilyResolver.current
        LaunchedEffect(Unit) {
            try {
                // Hindi, Marathi and Gujarati meanings: the browser's canvas has no fonts of its own for them.
                // Together with the word lists: one after the other, a slow network makes the learner wait for each.
                host = coroutineScope {
                    val script = async { preloadFonts(fonts, SCRIPT_FONTS) }
                    val version = async { fetchText("content/version.txt").trim() }
                    val names = fetchText("content/files.txt").lines().filter { it.isNotBlank() }
                    val lists = names.map { n -> async { n to fetchText("content/$n") } }.awaitAll().toMap()
                    script.await()
                    WebHost(lists, version.await())
                }
                repeat(2) { withFrameNanos { } } // the first screen is drawn now
                hideLoader()
                // The word pictures: big, so they come after the app is showing.
                preloadFonts(fonts, listOf("emoji.ttf"))
            } catch (e: Throwable) {
                stuck()
            }
        }
        val h = host
        when {
            h != null -> WebApp(h)
        }
    }
}

@Composable
private fun WebApp(host: WebHost) {
    val vm = remember { AppViewModel(host) }
    var copies by remember { mutableStateOf(0) }
    LaunchedEffect(Unit) {
        host.onCopied = { copies++ }
        // One event per visit, so a visit shows up even if nobody finishes a lesson.
        host.property("distribution", "web")
        host.event("web_open", listOf("phone" to isPhone(), "width" to screenWidth()))
    }
    WordPowerTheme {
        Box(Modifier.fillMaxSize().background(Ella.bg), contentAlignment = Alignment.TopCenter) {
            App(vm)
            CopiedBar(copies, Modifier.align(Alignment.BottomCenter))
        }
    }
}

/** "Copied": without a share sheet, shared text goes to the clipboard and this says so for a moment. */
@Composable
private fun CopiedBar(copies: Int, modifier: Modifier = Modifier) {
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(copies) { if (copies > 0) { shown = true; delay(3_500); shown = false } }
    if (!shown) return
    Box(modifier.padding(bottom = 96.dp).clip(RoundedCornerShape(20.dp)).background(Ella.ink).padding(horizontal = 18.dp, vertical = 10.dp)) {
        Txt("Copied. Paste it into any chat.", sans(14.sp, FontWeight.Bold), color = Ella.white)
    }
}

/** Noto Sans for the Indian scripts the meanings use (SIL Open Font License, files/OFL.txt). */
private val SCRIPT_FONTS = listOf(
    "NotoSansDevanagari-Regular.ttf", "NotoSansDevanagari-Bold.ttf", "NotoSansGujarati-Regular.ttf", "NotoSansGujarati-Bold.ttf",
)

/** Makes the fonts fallbacks for any text whose own font lacks a character. */
@OptIn(ExperimentalResourceApi::class)
private suspend fun preloadFonts(resolver: androidx.compose.ui.text.font.FontFamily.Resolver, files: List<String>) {
    coroutineScope {
        val fonts = files.map { f -> async { runCatching { Font(identity = f, data = Res.readBytes("files/$f")) }.getOrNull() } }.awaitAll()
        fonts.filterNotNull().forEach { runCatching { resolver.preload(FontFamily(it)) } }
    }
}

private suspend fun fetchText(url: String): String = jsFetchText(url).await<JsString>().toString()

/** app.html already started these downloads (appEarly) before this code was there; one that failed is asked for again. */
private fun jsFetchText(url: String): Promise<JsString> = js("""(function () {
    var again = function () { return fetch(url, { cache: 'no-cache' }); }, early = window.appEarly && window.appEarly[url];
    if (early) delete window.appEarly[url];
    return (early ? early.catch(again) : again()).then(function (r) { if (!r.ok) throw new Error('HTTP ' + r.status); return r.text(); });
})()""")

private fun isPhone(): Boolean = js("/Android|iPhone|iPad/i.test(navigator.userAgent)")
private fun screenWidth(): Int = js("window.innerWidth|0")

private fun hideLoader(): Unit = js("{ var l = document.getElementById('loading'); if (l) { l.className = 'done'; setTimeout(function () { l.remove(); }, 220); } }")

/** The loading screen says the app couldn't start, with a "Try again" button (app.html). */
private fun stuck(): Unit = js("window.appStuck('net')")

/**
 * The browser's Back button: one extra history entry keeps the learner on the page; each Back goes to the app
 * ([WebBack]), and only when the app has nothing to go back to does the browser leave. Esc does the same.
 */
private fun listenForBack(back: () -> Boolean): Unit = js("""{
    window.wordPowerBack = back;
    history.pushState({ wp: 1 }, '');
    window.addEventListener('popstate', function () {
        if (window.wordPowerBack && window.wordPowerBack()) history.pushState({ wp: 1 }, ''); else history.back();
    });
    window.addEventListener('keydown', function (e) { if (e.key === 'Escape' && window.wordPowerBack) window.wordPowerBack(); });
}""")

/**
 * A learner's keys (1 to 9, Enter): the app hears each new press before the focused control does, and only a key it
 * used stops there. So Enter never presses Continue twice, and typing an answer is left alone.
 */
private fun listenForKeys(press: (String) -> Boolean): Unit = js("""{
    var used = {}; // the keys that are down, and whether the app used them: repeats and the release go the same way
    var stop = function (e) { e.preventDefault(); e.stopImmediatePropagation(); };
    window.addEventListener('keydown', function (e) {
        if (e.isComposing || e.ctrlKey || e.metaKey || e.altKey || !(/^([1-9]|Enter|Tab)$/).test(e.key)) return;
        if (!e.repeat) used[e.key] = press(e.key);
        if (used[e.key]) stop(e);
    }, true);
    window.addEventListener('keyup', function (e) { if (used[e.key]) stop(e); delete used[e.key]; }, true);
    window.addEventListener('blur', function () { used = {}; });
}""")
