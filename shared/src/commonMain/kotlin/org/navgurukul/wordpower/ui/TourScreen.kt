package org.navgurukul.wordpower.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.navgurukul.wordpower.AppViewModel

/** One page of the tour: its picture, what it says, and the research behind it (shown when the tour is reopened). */
internal data class HowItem(val art: Art, val title: String, val body: String, val cite: String? = null)

internal val HOW_ITEMS = listOf(
    HowItem(
        Art.FREQUENCY, "Useful words first",
        "A small set of words makes up most of what you read and hear. You learn those first.",
        "Nation & Waring 1997 · Coxhead, Academic Word List",
    ),
    HowItem(
        Art.SENSES, "Meaning, sound and sentences",
        "Every word comes with its meaning in your language, a simple English definition, and two sentences read aloud to you.",
        "Paivio, dual coding · Nation, form, meaning and use",
    ),
    HowItem(
        Art.PRACTICE, "Remember, don't reread",
        "You pull each word out of memory: pick it, fill a gap, type it, use it. It gets harder as the word gets stronger.",
        "Roediger & Karpicke 2006 · Nation 2013 · Bjork, desirable difficulties",
    ),
    HowItem(
        Art.SPACING, "Back just before you forget",
        "A word you miss comes back a few cards later. Then it returns after 1 day, 3 days, a week: just before you'd forget it.",
        "Rawson & Dunlosky 2011 · Ebbinghaus 1885 · Cepeda et al. 2006",
    ),
    HowItem(
        Art.SPEAK, "Then say them out loud",
        "After practice, Ella, NavGurukul's AI speaking partner, chats with you so you use your new words in your own sentences.",
    ),
)

/**
 * The picture tour: swipe through how Word Power teaches. Opened from Home and Settings, where each page also names the research behind it.
 */
@Composable
fun TourScreen(vm: AppViewModel, firstRun: Boolean) {
    val pages = HOW_ITEMS.size
    val pager = rememberPagerState { pages }
    val scope = rememberCoroutineScope()
    val page = pager.currentPage
    val last = page == pages - 1
    fun go(to: Int) { scope.launch { pager.animateScrollToPage(to) } }
    SystemBack { if (page > 0) go(page - 1) else vm.finishTour() }

    Column(Modifier.fillMaxSize().systemBarsPadding().pane(if (laptop) 1080.dp else 680.dp).padding(vertical = if (wide) 20.dp else 0.dp).testTag("tour")) {
        Row(Modifier.fillMaxWidth().padding(horizontal = Dims.gutter, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(Dims.round)) {
                if (page > 0) RoundButton(EllaIcons.back, "Back", Modifier.testTag("tour_back")) { go(page - 1) }
            }
            Steps(pages, page, Modifier.weight(1f).padding(horizontal = 14.dp))
            Box(Modifier.widthIn(min = 72.dp), contentAlignment = Alignment.CenterEnd) {
                if (!last) GhostButton(if (firstRun) "Skip" else "Close", Modifier.testTag("tour_skip")) { vm.finishTour() }
            }
        }
        // Every page's stage is the same size, so pictures and headlines stay put while the learner swipes.
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            val width = maxWidth - Dims.gutter * 2
            val stage = (maxHeight - (if (firstRun) 232.dp else 262.dp)).coerceIn(width * 0.55f, width)
            HorizontalPager(pager, Modifier.fillMaxSize()) { i ->
                val item = HOW_ITEMS[i]
                if (laptop) {
                    ArtBeside(item.art, Modifier.testTag("tour_page_$i")) {
                        ArtWords(item.title, item.body)
                        if (!firstRun && item.cite != null) { Spacer(Modifier.height(14.dp)); Txt(item.cite, mono(), align = TextAlign.Center) }
                    }
                    return@HorizontalPager
                }
                Column(
                    Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = Dims.gutter, vertical = 8.dp).testTag("tour_page_$i"),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    ArtStage(item.art, Modifier.fillMaxWidth().height(stage))
                    Spacer(Modifier.height(26.dp))
                    ArtWords(item.title, item.body)
                    if (!firstRun && item.cite != null) {
                        Spacer(Modifier.height(14.dp))
                        Txt(item.cite, mono(), align = TextAlign.Center)
                    }
                }
            }
        }
        Box(Modifier.padding(horizontal = Dims.gutter).padding(top = 8.dp, bottom = 14.dp)) {
            PrimaryButton(
                when { !last -> "Next"; firstRun -> "Let's start"; else -> "Done" },
                Modifier.testTag(if (last) "tour_done" else "tour_next"),
            ) { if (last) vm.finishTour() else go(page + 1) }
        }
    }
}

/** Where the learner is in the tour: one short bar per page, purple up to the page showing. */
@Composable
private fun Steps(count: Int, current: Int, modifier: Modifier = Modifier) {
    Row(modifier.semantics { contentDescription = "Page ${current + 1} of $count" }, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        repeat(count) { i ->
            val c by animateColorAsState(if (i <= current) Ella.purple else Ella.inkA(0.10f))
            Box(Modifier.weight(1f).height(6.dp).clip(CircleShape).background(c))
        }
    }
}
