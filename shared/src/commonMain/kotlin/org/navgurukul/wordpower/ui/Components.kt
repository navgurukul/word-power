package org.navgurukul.wordpower.ui

import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

// ---------------------------------------------------------------- text

/** Text in one of Ella's styles. */
@Composable
fun Txt(
    text: String, style: TextStyle, modifier: Modifier = Modifier, color: Color = Color.Unspecified,
    align: TextAlign? = null, maxLines: Int = Int.MAX_VALUE, overflow: TextOverflow = TextOverflow.Clip,
) = BasicText(
    text, modifier,
    style.merge(TextStyle(color = color, textAlign = align ?: TextAlign.Unspecified)),
    overflow = overflow, maxLines = maxLines,
)

@Composable
fun Txt(
    text: AnnotatedString, style: TextStyle, modifier: Modifier = Modifier, color: Color = Color.Unspecified,
    align: TextAlign? = null, maxLines: Int = Int.MAX_VALUE,
) = BasicText(text, modifier, style.merge(TextStyle(color = color, textAlign = align ?: TextAlign.Unspecified)), maxLines = maxLines)

/** A small tracked-out label, upper case: "TODAY'S PRACTICE". */
@Composable
fun Label(text: String, modifier: Modifier = Modifier, color: Color = Ella.muted) = Txt(text.uppercase(), mono(color = color), modifier)

/** A screen's title, Baloo 2. */
@Composable
fun Title(text: String, modifier: Modifier = Modifier, size: Int = 30) = Txt(text, display(size.sp, lineHeight = (size * 1.1).sp), modifier)

/** Quiet secondary text under a title. */
@Composable
fun Note(text: String, modifier: Modifier = Modifier, color: Color = Ella.muted, align: TextAlign? = null, size: Float = 15f) =
    Txt(text, sans(size.sp, lineHeight = (size * 1.4f).sp), modifier, color = color, align = align)

// ---------------------------------------------------------------- press

/** Ella's press feedback: the control sinks 2 points (or shrinks a little, for round buttons). No ripple. */
@Composable
fun Modifier.press(enabled: Boolean = true, role: Role? = Role.Button, shrink: Boolean = false, onClick: () -> Unit): Modifier {
    val src = remember { MutableInteractionSource() }
    val down by src.collectIsPressedAsState()
    val on = down && enabled
    return this
        .graphicsLayer {
            if (shrink) { val s = if (on) 0.95f else 1f; scaleX = s; scaleY = s } else translationY = if (on) 2.dp.toPx() else 0f
        }
        .then(if (enabled) Modifier.pointerHoverIcon(PointerIcon.Hand) else Modifier)
        .clickable(src, indication = null, enabled = enabled, role = role, onClick = onClick)
}

/** A button fills a phone's width; on a wide window it stops at a comfortable size, in the middle. */
@Composable
private fun Modifier.buttonWidth() = if (wide) pane(Wide.button) else fillMaxWidth()

// ---------------------------------------------------------------- buttons

/** The full-width rounded button: Ella's purple, white Synonym bold. */
@Composable
fun PrimaryButton(
    text: String, modifier: Modifier = Modifier, color: Color = Ella.purple, textColor: Color = Ella.white,
    enabled: Boolean = true, icon: EllaIconData? = null, onClick: () -> Unit,
) {
    Row(
        modifier.buttonWidth().heightIn(min = Dims.pill).alpha(if (enabled) 1f else 0.4f)
            .press(enabled, onClick = onClick).clip(CircleShape).background(color).padding(horizontal = 20.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
    ) {
        icon?.let { EllaIcon(it, 20.dp, textColor); Spacer(Modifier.width(9.dp)) }
        Txt(text, sans(16.sp, FontWeight.Bold), color = textColor, align = TextAlign.Center)
    }
}

/** The quieter full-width button: white, with a hairline ring. */
@Composable
fun SecondaryButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, icon: EllaIconData? = null, iconColor: Color = Ella.ink, onClick: () -> Unit) {
    Row(
        modifier.buttonWidth().heightIn(min = 50.dp).alpha(if (enabled) 1f else 0.4f)
            .press(enabled, onClick = onClick).clip(CircleShape).background(Ella.white).border(1.5.dp, Ella.edge, CircleShape)
            .padding(horizontal = 20.dp, vertical = 11.dp),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
    ) {
        icon?.let { EllaIcon(it, 18.dp, iconColor); Spacer(Modifier.width(8.dp)) }
        Txt(text, sans(15.sp, FontWeight.Bold), align = TextAlign.Center)
    }
}

/** The outlined "End" / "Skip" button in a header: 36 high. */
@Composable
fun GhostButton(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier.heightIn(min = 36.dp).press(onClick = onClick).clip(CircleShape).border(1.5.dp, Ella.inkA(0.18f), CircleShape)
            .padding(horizontal = 16.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) { Txt(text, sans(13.sp, FontWeight.Bold), color = Ella.muted) }
}

/** A plain underlined text link, for the small "I don't know" choices. */
@Composable
fun TextLink(text: String, modifier: Modifier = Modifier, color: Color = Ella.muted, onClick: () -> Unit) {
    Box(modifier.heightIn(min = 36.dp).press(onClick = onClick), contentAlignment = Alignment.Center) {
        Txt(text, sans(14.sp, FontWeight.SemiBold).copy(textDecoration = TextDecoration.Underline), color = color)
    }
}

/** The 44-point round button: white with a hairline ring (back, settings, how it works). */
@Composable
fun RoundButton(icon: EllaIconData, desc: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier.size(Dims.round).semantics { contentDescription = desc }.press(shrink = true, onClick = onClick)
            .clip(CircleShape).background(Ella.white).border(1.5.dp, Ella.inkA(0.16f), CircleShape),
        contentAlignment = Alignment.Center,
    ) { EllaIcon(icon, 20.dp, Ella.ink) }
}

/** A back button and the screen's title beside it. */
@Composable
fun BackHeader(title: String, backTag: String, onBack: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        RoundButton(EllaIcons.back, "Back", Modifier.testTag(backTag), onClick = onBack)
        Spacer(Modifier.width(12.dp))
        Txt(title, display(26.sp), Modifier.weight(1f))
    }
}

/** A round lilac button with Ella's speaker: hear a word or a sentence. */
@Composable
fun SayButton(onClick: () -> Unit, modifier: Modifier = Modifier, desc: String = "Hear it", size: Dp = 42.dp, light: Boolean = false) {
    Box(
        modifier.size(size).semantics { contentDescription = desc }.press(shrink = true, onClick = onClick)
            .clip(CircleShape).background(if (light) Ella.white else Ella.lilac),
        contentAlignment = Alignment.Center,
    ) { EllaIcon(EllaIcons.speaker, size * 0.5f, Ella.purple) }
}

/** A round share button. */
@Composable
fun ShareButton(desc: String, modifier: Modifier = Modifier, light: Boolean = false, onClick: () -> Unit) {
    Box(
        modifier.size(42.dp).semantics { contentDescription = desc }.press(shrink = true, onClick = onClick)
            .clip(CircleShape).background(if (light) Ella.white else Ella.lilac),
        contentAlignment = Alignment.Center,
    ) { EllaIcon(EllaIcons.share, 20.dp, Ella.purple) }
}

// ---------------------------------------------------------------- surfaces

/** A white card: radius 24, a hairline edge, no shadow. */
@Composable
fun Card(
    modifier: Modifier = Modifier, color: Color = Ella.white, padding: Dp = 20.dp, radius: Dp = Dims.cardRadius,
    edge: Boolean = color == Ella.white, gap: Dp = 12.dp, content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(radius)
    Column(
        modifier.clip(shape).background(color).then(if (edge) Modifier.border(1.5.dp, Ella.hairline, shape) else Modifier).padding(padding),
        verticalArrangement = Arrangement.spacedBy(gap), content = content,
    )
}

/** A small filled chip: lilac with purple words. */
@Composable
fun Chip(text: String, modifier: Modifier = Modifier, bg: Color = Ella.lilac, fg: Color = Ella.purpleDark) {
    Box(modifier.clip(CircleShape).background(bg).padding(horizontal = 12.dp, vertical = 7.dp)) {
        Txt(text, sans(12.5.sp, FontWeight.Bold), color = fg, maxLines = 1)
    }
}

/** The white outlined pill at the top of a practice: "Word practice". */
@Composable
fun TopicChip(text: String, modifier: Modifier = Modifier) {
    Box(modifier.clip(CircleShape).background(Ella.white).border(1.5.dp, Ella.edge, CircleShape).padding(horizontal = 14.dp, vertical = 8.dp)) {
        Txt(text, sans(12.5.sp, FontWeight.SemiBold), color = Ella.inkA(0.75f), maxLines = 1)
    }
}

/** A row of choice pills (new words per day, reminder hour): the chosen one purple. */
@Composable
fun ChoiceChips(options: List<Pair<String, Boolean>>, tagPrefix: String, onPick: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        options.forEachIndexed { i, (label, sel) ->
            Box(
                Modifier.weight(1f).height(40.dp).press(role = Role.RadioButton) { onPick(i) }.clip(CircleShape)
                    .background(if (sel) Ella.purple else Ella.white)
                    .then(if (sel) Modifier else Modifier.border(1.5.dp, Ella.edge, CircleShape)).testTag("${tagPrefix}_$i"),
                contentAlignment = Alignment.Center,
            ) { Txt(label, sans(13.sp, FontWeight.Bold), color = if (sel) Ella.white else Ella.ink, maxLines = 1) }
        }
    }
}

/** Ella's on/off switch. */
@Composable
fun Toggle(on: Boolean, modifier: Modifier = Modifier) {
    val x by animateFloatAsState(if (on) 1f else 0f, tween(180))
    Box(modifier.size(52.dp, 32.dp).clip(CircleShape).background(lerp(Ella.inkA(0.16f), Ella.purple, x)).padding(3.dp)) {
        Box(Modifier.offset(x = 20.dp * x).size(26.dp).shadow(2.dp, CircleShape).clip(CircleShape).background(Ella.white))
    }
}

private fun lerp(a: Color, b: Color, t: Float) = Color(
    a.red + (b.red - a.red) * t, a.green + (b.green - a.green) * t, a.blue + (b.blue - a.blue) * t, a.alpha + (b.alpha - a.alpha) * t,
)

/** A labelled on/off row for settings. */
@Composable
fun ToggleRow(title: String, body: String, on: Boolean, modifier: Modifier = Modifier, onChange: (Boolean) -> Unit) {
    Row(modifier.fillMaxWidth().press(role = Role.Switch) { onChange(!on) }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Txt(title, sans(16.sp, FontWeight.Bold))
            Txt(body, sans(13.5.sp, lineHeight = 18.sp), color = Ella.muted)
        }
        Spacer(Modifier.width(14.dp))
        Toggle(on)
    }
}

/** A rounded progress bar. */
@Composable
fun Bar(fraction: Float, modifier: Modifier = Modifier, color: Color = Ella.purple, track: Color = Ella.inkA(0.08f), height: Dp = 8.dp) {
    Box(modifier.fillMaxWidth().height(height).clip(CircleShape).background(track)) {
        if (fraction > 0f) Box(Modifier.fillMaxHeight().fillMaxWidth(fraction.coerceIn(0.04f, 1f)).clip(CircleShape).background(color))
    }
}

/** How strong a word is in memory: five short purple steps. */
@Composable
fun Meter(stage: Int, modifier: Modifier = Modifier) {
    Row(modifier.semantics { contentDescription = "Strength $stage of 5" }, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        for (i in 1..5) Box(Modifier.weight(1f).height(6.dp).clip(CircleShape).background(if (i <= stage) Ella.purple else Ella.inkA(0.1f)))
    }
}

/** A level's number on its colour: the badge every level wears. */
@Composable
fun LevelDisc(n: Int, modifier: Modifier = Modifier, size: Dp = 36.dp) {
    val look = LevelLook.of(n)
    Box(modifier.size(size).clip(CircleShape).background(look.color), contentAlignment = Alignment.Center) {
        Txt("$n", display((size.value * 0.5f).sp), color = Ella.white)
    }
}

// ---------------------------------------------------------------- sheet

private val SheetUp = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)

/** How many sheets are open, so the strip behind the clock dims with them. */
internal object OpenSheets { var count by mutableIntStateOf(0) }

/**
 * Ella's tall white sheet, rising over the whole app, tab bar included: a word, a badge, a question.
 * Tapping the scrim, the handle or Back closes it. On a wide window it is a card in the middle, with a close button.
 */
@Composable
fun Sheet(onDismiss: () -> Unit, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val shown = remember { MutableTransitionState(false) }.apply { targetState = true }
    SystemBack { onDismiss() }
    DisposableEffect(Unit) { OpenSheets.count++; onDispose { OpenSheets.count-- } }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val maxH = maxHeight * 0.92f
        AnimatedVisibility(shown, enter = fadeIn(tween(200))) {
            Box(Modifier.fillMaxSize().background(Ella.inkA(0.38f)).clickable(remember { MutableInteractionSource() }, null) { onDismiss() })
        }
        if (wide) AnimatedVisibility(shown, Modifier.align(Alignment.Center), enter = fadeIn(tween(200)) + slideInVertically(tween(320, easing = SheetUp)) { it / 12 }) {
            Box(
                modifier.padding(24.dp).widthIn(max = Wide.sheet).fillMaxWidth().heightIn(max = maxH).clip(RoundedCornerShape(30.dp)).background(Ella.white)
                    .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } },
            ) {
                Column(
                    Modifier.verticalScroll(rememberScrollState()).padding(start = 28.dp, end = 28.dp, top = 28.dp, bottom = 28.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp), content = content,
                )
                RoundButton(EllaIcons.close, "Close", Modifier.align(Alignment.TopEnd).padding(14.dp), onClick = onDismiss)
            }
        } else AnimatedVisibility(shown, Modifier.align(Alignment.BottomCenter), enter = slideInVertically(tween(320, easing = SheetUp)) { it }) {
            Column(
                modifier.fillMaxWidth().heightIn(max = maxH).clip(RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp)).background(Ella.white)
                    .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } },
            ) {
                Box(Modifier.fillMaxWidth().height(24.dp).clickable(remember { MutableInteractionSource() }, null) { onDismiss() }, contentAlignment = Alignment.TopCenter) {
                    Box(Modifier.padding(top = 10.dp).size(40.dp, 5.dp).clip(CircleShape).background(Ella.inkA(0.16f)))
                }
                Column(
                    Modifier.verticalScroll(rememberScrollState()).padding(horizontal = Dims.gutter).padding(top = 6.dp, bottom = 22.dp).navigationBarsPadding(),
                    verticalArrangement = Arrangement.spacedBy(14.dp), content = content,
                )
            }
        }
    }
}

// ---------------------------------------------------------------- icons

/** One of Ella's vector glyphs, from SVG path data on a 24-point grid. */
class EllaIconData(private val d: List<String>, val stroke: Float? = null, private val evenOdd: Boolean = false, val view: Float = 24f) {
    val paths: List<Path> by lazy {
        d.map { PathParser().parsePathString(it).toPath().also { p -> if (evenOdd) p.fillType = PathFillType.EvenOdd } }
    }
}

@Composable
fun EllaIcon(icon: EllaIconData, size: Dp, color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier.size(size)) {
        val k = this.size.minDimension / icon.view
        scale(k, k, pivot = Offset.Zero) {
            icon.paths.forEach { p ->
                if (icon.stroke != null) drawPath(p, color, style = Stroke(icon.stroke, cap = StrokeCap.Round, join = StrokeJoin.Round))
                else drawPath(p, color)
            }
        }
    }
}

/** Ella's icon set (ella_mobile widgets/icons.dart), plus a few drawn the same way for Word Power. */
object EllaIcons {
    val home = EllaIconData(listOf(
        "M11 3.2a1.6 1.6 0 012 0l7.6 6.2c.5.4.2 1.3-.6 1.3H19v6.1a3.2 3.2 0 01-3.2 3.2H8.2A3.2 3.2 0 015 16.8v-6.1H4c-.8 0-1.1-.9-.6-1.3L11 3.2zm-.6 16.8v-3.2a1.6 1.6 0 013.2 0V20h-3.2z",
    ), evenOdd = true)
    /** My words: an open book, drawn as Ella's nav glyphs are (filled, a cut for the spine). */
    val book = EllaIconData(listOf(
        "M2.5 6.3c0-1 .8-1.8 1.8-1.7 2.7.2 5 1 6.8 2.4V20c-1.8-1.3-4.1-2-6.8-2.2-1 0-1.8-.8-1.8-1.8z",
        "M21.5 6.3c0-1-.8-1.8-1.8-1.7-2.7.2-5 1-6.8 2.4V20c1.8-1.3 4.1-2 6.8-2.2 1 0 1.8-.8 1.8-1.8z",
    ))
    /** Progress: three rising bars. */
    val progress = EllaIconData(listOf(
        "M3.5 14a2 2 0 012-2h1a2 2 0 012 2v5a2 2 0 01-2 2h-1a2 2 0 01-2-2z",
        "M9.5 9a2 2 0 012-2h1a2 2 0 012 2v10a2 2 0 01-2 2h-1a2 2 0 01-2-2z",
        "M15.5 4a2 2 0 012-2h1a2 2 0 012 2v15a2 2 0 01-2 2h-1a2 2 0 01-2-2z",
    ))
    val back = EllaIconData(listOf("M15 5l-7 7 7 7"), stroke = 2.4f)
    val chevron = EllaIconData(listOf("M9 5l7 7-7 7"), stroke = 3f)
    val close = EllaIconData(listOf("M6 6l12 12M18 6L6 18"), stroke = 2.6f)
    val tick = EllaIconData(listOf("M5 12.5l4.5 4.5L19 7.5"), stroke = 3.4f)
    val speaker = EllaIconData(listOf("M4 9.5h3.2L12 5.5v13l-4.8-4H4z", "M15.5 9a4 4 0 010 6", "M18.2 6.3a8 8 0 010 11.4"), stroke = 2.4f)
    val share = EllaIconData(listOf(
        "M15.5 5.5a2.5 2.5 0 105 0a2.5 2.5 0 10-5 0", "M3.5 12a2.5 2.5 0 105 0a2.5 2.5 0 10-5 0",
        "M15.5 18.5a2.5 2.5 0 105 0a2.5 2.5 0 10-5 0", "M8.2 10.8l7.6-4.1", "M8.2 13.2l7.6 4.1",
    ), stroke = 2.2f)
    val mic = EllaIconData(listOf("M12 3a3 3 0 013 3v5a3 3 0 01-6 0V6a3 3 0 013-3z", "M6 11a6 6 0 0012 0h2a8 8 0 01-7 7.94V21h-2v-2.06A8 8 0 014 11z"))
    val lock = EllaIconData(listOf(
        "M7 10V7.5a5 5 0 0110 0V10h.5c.8 0 1.5.7 1.5 1.5v8c0 .8-.7 1.5-1.5 1.5h-11c-.8 0-1.5-.7-1.5-1.5v-8c0-.8.7-1.5 1.5-1.5zm2.2 0h5.6V7.5a2.8 2.8 0 00-5.6 0z",
    ), evenOdd = true)
    val star = EllaIconData(listOf("M12 2.8l2.8 5.7 6.2.9-4.5 4.4 1.1 6.2L12 17.1 6.4 20l1.1-6.2L3 9.4l6.2-.9z"), evenOdd = true)
    /** Speed round: a lightning bolt. */
    val bolt = EllaIconData(listOf("M13.6 2.2c.6-.8 1.8-.2 1.6.7L13.9 10h4.6c.8 0 1.3 1 .8 1.6l-8.9 10.2c-.6.8-1.8.2-1.6-.7l1.3-7.1H5.5c-.8 0-1.3-1-.8-1.6z"))
    val flag = EllaIconData(listOf(
        "M5.5 3c.6 0 1.1.5 1.1 1.1v.5c1.6-.8 3.3-.9 5.3-.2 1.9.7 3.8.8 6-.1.6-.2 1.3.2 1.3.9v8.3c0 .4-.2.8-.6.9-2.4 1-4.6.9-6.8.1-1.8-.6-3.5-.6-5.2.3v6.1c0 .6-.5 1.1-1.1 1.1s-1.1-.5-1.1-1.1V4.1c0-.6.5-1.1 1.1-1.1z",
    ), evenOdd = true)
    val again = EllaIconData(listOf("M3 12a9 9 0 1 0 9-9 9.75 9.75 0 0 0-6.74 2.74L3 8", "M3 3v5h5"), stroke = 2.8f)
    val info = EllaIconData(listOf("M12 3.5a8.5 8.5 0 1 0 0 17a8.5 8.5 0 1 0 0-17z", "M12 11v5.2", "M12 7.7v.1"), stroke = 2.2f)
    /** Settings: two sliders. */
    val settings = EllaIconData(listOf(
        "M4 7.5h9", "M19.2 7.5h.8", "M4 16.5h2.8", "M13.2 16.5H20",
        "M13.4 7.5a2.6 2.6 0 105.2 0a2.6 2.6 0 10-5.2 0", "M7.4 16.5a2.6 2.6 0 105.2 0a2.6 2.6 0 10-5.2 0",
    ), stroke = 2.2f)
    val search = EllaIconData(listOf("M10.5 4a6.5 6.5 0 1 0 0 13a6.5 6.5 0 1 0 0-13z", "M15.5 15.5l4.5 4.5"), stroke = 2.4f)
    val bubble = EllaIconData(listOf(
        "M12 2.9c5.3 0 9.6 3.5 9.6 7.8 0 4.3-4.3 7.8-9.6 7.8-.86 0-1.7-.09-2.5-.26l-3.9 1.86c-.9.43-1.86-.46-1.5-1.4l.94-2.5C3.4 14.9 2.4 13 2.4 10.7c0-4.3 4.3-7.8 9.6-7.8z",
    ), evenOdd = true)
}

// ---------------------------------------------------------------- Ella's art

/** Ella's streak flame (widgets/streak_flame.dart), lit or grey, in a 5:6 box. */
@Composable
fun StreakFlame(height: Dp, modifier: Modifier = Modifier, lit: Boolean = true) {
    val body = if (lit) Color(0xFFFF7300) else Color(0xFFA8A19B)
    val core = if (lit) Color(0xFFFFD547) else Color(0xFFE2DED7)
    Canvas(modifier.size(height * 5 / 6, height)) {
        val k = minOf(size.width / 60f, size.height / 72f)
        translate((size.width - 60f * k) / 2, (size.height - 72f * k) / 2) {
            scale(k, k, pivot = Offset.Zero) {
                drawPath(FlameSilhouette, body)
                drawPath(FlameEmber, core)
            }
        }
    }
}

private val FlameSilhouette = Path().apply {
    moveTo(23.7f, 4.1f); cubicTo(25.1f, 2.4f, 27.6f, 3.0f, 28.1f, 5.3f); cubicTo(29.8f, 13.6f, 31.2f, 22.6f, 39.0f, 28.8f)
    cubicTo(41.1f, 26.8f, 42.0f, 23.5f, 42.7f, 20.9f); cubicTo(43.5f, 18.1f, 46.0f, 17.6f, 47.7f, 19.7f)
    cubicTo(53.6f, 26.8f, 57.0f, 35.0f, 57.0f, 44.5f); cubicTo(57.0f, 59.9f, 46.0f, 69.0f, 30.0f, 69.0f)
    cubicTo(14.2f, 69.0f, 3.0f, 59.3f, 3.0f, 45.3f); cubicTo(3.0f, 32.8f, 11.8f, 18.6f, 23.7f, 4.1f); close()
}
private val FlameEmber = Path().apply {
    moveTo(26.2f, 33.6f); cubicTo(27.6f, 32.0f, 29.7f, 32.5f, 30.4f, 34.6f); cubicTo(32.2f, 39.7f, 35.9f, 43.3f, 39.3f, 46.9f)
    cubicTo(42.0f, 49.7f, 43.3f, 51.7f, 43.3f, 54.5f); cubicTo(43.3f, 60.0f, 38.6f, 63.1f, 30.6f, 63.1f)
    cubicTo(22.5f, 63.1f, 17.0f, 59.2f, 17.0f, 53.1f); cubicTo(17.0f, 46.3f, 21.0f, 39.6f, 26.2f, 33.6f); close()
}

/**
 * Ella herself, as the Ella app draws her (widgets/mascot, the "welcome" placement): a purple dome with
 * two capsule ears, round ink eyes with a glint, and a U smile. Her flat base meets whatever she peeks over.
 * The box is 1100 × 640 design units, ears included; give it a width and it keeps that shape.
 */
@Composable
fun EllaMascot(modifier: Modifier = Modifier, color: Color = Ella.purple) {
    Canvas(modifier.aspectRatio(1100f / 640f).semantics { contentDescription = "Ella" }) {
        val k = size.width / 1100f
        scale(k, k, pivot = Offset.Zero) {
            translate(0f, 70f) {
                fun ear(left: Float, top: Float, w: Float, h: Float, deg: Float) =
                    rotate(deg, Offset(left + w / 2, top + h / 2)) { drawRoundRect(color, Offset(left, top), Size(w, h), CornerRadius(w / 2)) }
                ear(468f, -64f, 52f, 120f, -14f)
                ear(578f, -58f, 52f, 112f, 12f)
                val dome = Path().apply {
                    addRoundRect(RoundRect(0f, 0f, 1100f, 570f, topLeftCornerRadius = CornerRadius(550f, 342f), topRightCornerRadius = CornerRadius(550f, 342f)))
                }
                drawPath(dome, color)
                listOf(460f, 606f).forEach { x ->
                    drawCircle(Ella.ink, 16f, Offset(x + 16f, 132f + 16f))
                    drawCircle(Ella.white, 5.5f, Offset(x + 6f + 5.5f, 132f + 6f + 5.5f))
                }
                val smile = Path().apply { moveTo(519f, 188f); cubicTo(521f, 216f, 577f, 216f, 579f, 188f) }
                drawPath(smile, Ella.ink, style = Stroke(6f, cap = StrokeCap.Round))
            }
        }
    }
}

/** A short burst of confetti in Ella's colours for a good practice. Draws only; never takes touches. */
@Composable
fun Confetti(modifier: Modifier = Modifier) {
    val t = remember { Animatable(0f) }
    LaunchedEffect(Unit) { t.animateTo(1f, tween(2800, easing = LinearEasing)) }
    val colors = listOf(Ella.purple, Ella.orange, Ella.pink, Ella.green, Ella.blue, Ella.sun)
    val pieces = remember { val r = Random(7); List(70) { floatArrayOf(r.nextFloat(), r.nextFloat() * .6f, .6f + r.nextFloat() * .8f, r.nextFloat() * 360f, r.nextInt(colors.size).toFloat(), r.nextInt(2).toFloat()) } }
    if (t.value >= 1f) return
    Canvas(modifier) {
        val p = t.value
        val alpha = if (p > .8f) (1f - p) / .2f else 1f
        pieces.forEach { (x0, delay, speed, rot, ci, dot) ->
            val tp = (p - delay * .3f).coerceAtLeast(0f)
            val y = -18f + tp * speed * size.height * 1.3f
            val x = x0 * size.width + sin((tp * 6 + x0 * 10) * PI).toFloat() * 18f
            val c = colors[ci.toInt()].copy(alpha = alpha)
            if (dot > 0f) drawCircle(c, 6f, Offset(x, y))
            else rotate(rot + tp * 540f, Offset(x, y)) { drawRoundRect(c, Offset(x - 5f, y - 9f), Size(10f, 18f), CornerRadius(2f)) }
        }
    }
}

private operator fun FloatArray.component6() = this[5]
