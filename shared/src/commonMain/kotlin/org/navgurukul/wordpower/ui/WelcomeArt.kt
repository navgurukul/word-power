package org.navgurukul.wordpower.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.ScaleFactor
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import org.navgurukul.wordpower.resources.Res
import org.navgurukul.wordpower.resources.art_frequency
import org.navgurukul.wordpower.resources.art_hello
import org.navgurukul.wordpower.resources.art_level
import org.navgurukul.wordpower.resources.art_practice
import org.navgurukul.wordpower.resources.art_senses
import org.navgurukul.wordpower.resources.art_spacing
import org.navgurukul.wordpower.resources.art_speak
import kotlin.math.max
import kotlin.math.min

/** Each transparent welcome illustration sits on its own [wash]. [anchor] keeps the edge Ella peeks over in view. */
internal enum class Art(val file: DrawableResource, val wash: Color, val anchor: Alignment, val description: String) {
    HELLO(Res.drawable.art_hello, Ella.lilac, Alignment.BottomCenter, "Ella peeks up between English word cards"),
    FREQUENCY(Res.drawable.art_frequency, Ella.sunWash, Alignment.Center, "Help, need and make stand out from a pile of word cards"),
    SENSES(Res.drawable.art_senses, Ella.blueWash, Alignment.Center, "The word grow with audio, its meaning, and the example Plants grow"),
    PRACTICE(Res.drawable.art_practice, Ella.doneWash, Alignment.Center, "Ella peeks over four steps: pick, fill, type, and use it"),
    SPACING(Res.drawable.art_spacing, Ella.orangeWash, Alignment.Center, "A word card bounces between reviews: now, one day, three days, and one week"),
    SPEAK(Res.drawable.art_speak, Ella.missWash, Alignment.BottomCenter, "Ella and a learner take turns speaking"),
    LEVEL(Res.drawable.art_level, Ella.lilac, Alignment.Center, "Five rising levels with a marker above the middle one"),
}

@Composable
internal fun ArtStage(art: Art, modifier: Modifier = Modifier) {
    Image(
        painterResource(art.file),
        contentDescription = art.description,
        modifier = modifier.clip(RoundedCornerShape(Dims.bigCardRadius)).background(art.wash),
        alignment = art.anchor,
        contentScale = TrimAQuarter,
    )
}

/**
 * Fills the stage as a crop does, but never trims more than a quarter of the picture's width or height (the
 * illustrators keep everything that matters inside that). On a stage shorter than that the picture shrinks
 * instead, and the stage's colour fills the sides without a seam.
 */
private object TrimAQuarter : ContentScale {
    override fun computeScaleFactor(srcSize: Size, dstSize: Size): ScaleFactor {
        val crop = max(dstSize.width / srcSize.width, dstSize.height / srcSize.height)
        val limit = min(dstSize.width / (srcSize.width * 0.75f), dstSize.height / (srcSize.height * 0.75f))
        return ScaleFactor(min(crop, limit), min(crop, limit))
    }
}

/** A welcome page's headline and the few words under it, centred. */
@Composable
internal fun ArtWords(title: String, body: String, label: String? = null) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        label?.let { Label(it, color = Ella.purple); Spacer(Modifier.height(10.dp)) }
        Txt(title, display(30.sp, lineHeight = 33.sp), align = TextAlign.Center)
        Spacer(Modifier.height(10.dp))
        Txt(body, sans(17.sp, lineHeight = 24.sp), align = TextAlign.Center)
    }
}

/** On a laptop: the picture on the left and its words beside it, both in the middle of the page's height. */
@Composable
internal fun ArtBeside(art: Art, modifier: Modifier = Modifier, words: @Composable ColumnScope.() -> Unit) {
    Row(modifier.fillMaxSize().padding(horizontal = 32.dp, vertical = 16.dp), horizontalArrangement = Arrangement.spacedBy(48.dp), verticalAlignment = Alignment.CenterVertically) {
        ArtStage(art, Modifier.weight(1.1f).heightIn(max = 460.dp).fillMaxHeight())
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally, content = words)
    }
}

/**
 * A welcome page that is not part of the tour: the picture's stage at the top, its words, and [actions] fixed at
 * the foot of the screen, as the tour's button is. The stage is [tallest] times as high as it is wide when there is
 * room, and shrinks to [shortest] on short phones, keeping [room] free for the words; below that, the words scroll.
 */
@Composable
internal fun ArtPage(
    art: Art, title: String, body: String, modifier: Modifier = Modifier,
    label: String? = null, tallest: Float = 1f, shortest: Float = 0.75f, room: Dp = 240.dp,
    actions: @Composable ColumnScope.() -> Unit,
) {
    if (laptop) {
        ArtBeside(art, modifier.systemBarsPadding().pane(1080.dp)) {
            ArtWords(title, body, label)
            Spacer(Modifier.height(28.dp))
            Column(verticalArrangement = Arrangement.spacedBy(10.dp), content = actions)
        }
        return
    }
    Column(modifier.fillMaxSize().systemBarsPadding().pane(680.dp)) {
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            val width = maxWidth - Dims.gutter * 2
            val stage = (maxHeight - room).coerceIn(width * shortest, width * tallest)
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = Dims.gutter).padding(top = 14.dp, bottom = 8.dp)) {
                ArtStage(art, Modifier.fillMaxWidth().height(stage))
                Spacer(Modifier.height(26.dp))
                ArtWords(title, body, label)
            }
        }
        Column(
            Modifier.padding(horizontal = Dims.gutter).padding(top = 8.dp, bottom = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp), content = actions,
        )
    }
}
