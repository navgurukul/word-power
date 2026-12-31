package org.navgurukul.wordpower.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.jetbrains.compose.resources.Font
import org.navgurukul.wordpower.resources.Res
import org.navgurukul.wordpower.resources.baloo2_bold
import org.navgurukul.wordpower.resources.baloo2_extrabold
import org.navgurukul.wordpower.resources.synonym_bold
import org.navgurukul.wordpower.resources.synonym_medium
import org.navgurukul.wordpower.resources.synonym_regular
import org.navgurukul.wordpower.resources.synonym_semibold

/**
 * Ella's design tokens (ella_mobile app/lib/theme.dart), so Word Power looks and feels like part of Ella.
 *
 * The principles, as the Ella team applies them:
 *  - One light look: Ella's purple and lilac on a pale green ground, ink for text. No dark theme.
 *  - Two faces: Baloo 2 for headings and numbers (Ella's voice), Synonym for everything the interface says.
 *  - Minimal: the value alone, the shortest words that say it, no decorative emoji or icons beside a value.
 *  - No stock grey snackbars, toasts or Material dialogs: Ella's own pills, cards and sheets carry every message.
 *  - Controls sink 2 points when pressed instead of rippling; round buttons shrink a little.
 *  - Never a CEFR code (A1, B2…) in front of a learner.
 */
object Ella {
    /** Ella herself, primary actions, the current tab. */
    val purple = Color(0xFF9347DD)
    val purpleDark = Color(0xFF7E3CBE)
    /** Quiet cards, chips. */
    val lilac = Color(0xFFEDE2FA)
    /** The ring of a tab's pill, a soft purple edge. */
    val ring = Color(0xFFDCC6F6)
    /** The accent that underlines the thing to learn. */
    val pink = Color(0xFFFF3181)
    /** Growth: progress, "done". */
    val green = Color(0xFF68B506)
    /** Warmth: streaks. */
    val orange = Color(0xFFFF7A00)
    /** Text and dark surfaces. */
    val ink = Color(0xFF262626)
    /** The app's ground. */
    val bg = Color(0xFFF3F9EB)
    val white = Color(0xFFFFFFFF)

    /** "Done" and a right answer: a green dark enough to read as text, and its wash. */
    val doneText = Color(0xFF3F7A00)
    val doneWash = Color(0xFFE7F4D6)
    /** A missed answer: Ella's pink, darkened to read as text, and its wash. Ella has no red. */
    val missText = Color(0xFFC4005A)
    val missWash = Color(0xFFFFE3EE)
    /** A locked or empty thing. */
    val lockedWash = Color(0xFFE6E8E0)
    /** The soft purple behind small facts. */
    val cardWash = Color(0xFFF4EEFC)
    /** The sun, for a highlight. */
    val sun = Color(0xFFFFB81C)
    val sunWash = Color(0xFFFFF1C9)
    val blue = Color(0xFF5B7DEF)
    val blueWash = Color(0xFFE4ECFB)
    val blueText = Color(0xFF3F5FD0)
    val orangeWash = Color(0xFFFFE9D4)
    val orangeText = Color(0xFFA34D00)

    fun inkA(a: Float) = ink.copy(alpha = a)
    fun whiteA(a: Float) = white.copy(alpha = a)

    /** Secondary text: ink at 62%, as Ella's quiet labels are. */
    val muted = inkA(0.62f)
    /** A card's hairline edge. */
    val hairline = inkA(0.08f)
    /** A pill's or a field's edge. */
    val edge = inkA(0.12f)
}

/** Each level's colour, wash and text colour, lowest first: Ella's level ladder. */
@Immutable
data class LevelLook(val color: Color, val tint: Color, val label: Color) {
    companion object {
        private val ladder = listOf(
            LevelLook(Ella.green, Ella.doneWash, Ella.doneText),
            LevelLook(Ella.purple, Ella.lilac, Ella.purpleDark),
            LevelLook(Ella.blue, Ella.blueWash, Ella.blueText),
            LevelLook(Ella.orange, Ella.orangeWash, Ella.orangeText),
            LevelLook(Ella.pink, Ella.missWash, Ella.missText),
            LevelLook(Ella.ink, Ella.lockedWash, Ella.ink),
        )

        /** The look of level [n], counted from 1. */
        fun of(n: Int) = ladder[(if (n < 1) 0 else n - 1) % ladder.size]
    }
}

/** Page gutter, card radius and the like, from Ella's screens. */
object Dims {
    val gutter = 22.dp
    val cardRadius = 24.dp
    val bigCardRadius = 28.dp
    val pill = 54.dp
    val round = 44.dp
}

@Immutable
class EllaFonts(val display: FontFamily, val body: FontFamily)

val LocalFonts = staticCompositionLocalOf { EllaFonts(FontFamily.Default, FontFamily.Default) }

/** CSS "normal" line boxes, as Ella's design sets them: no extra leading above the first line. */
private val Trim = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None)

/** Baloo 2: headings, numbers, Ella's own words. */
@Composable
fun display(size: TextUnit, weight: FontWeight = FontWeight.ExtraBold, color: Color = Ella.ink, lineHeight: TextUnit = TextUnit.Unspecified) =
    TextStyle(fontFamily = LocalFonts.current.display, fontSize = size, fontWeight = weight, color = color, lineHeight = lineHeight, lineHeightStyle = Trim)

/** Synonym: labels, buttons, prose. */
@Composable
fun sans(size: TextUnit, weight: FontWeight = FontWeight.Medium, color: Color = Ella.ink, lineHeight: TextUnit = TextUnit.Unspecified) =
    TextStyle(fontFamily = LocalFonts.current.body, fontSize = size, fontWeight = weight, color = color, lineHeight = lineHeight, lineHeightStyle = Trim)

/** The small tracked-out meta labels ("TODAY'S PRACTICE"). */
fun mono(size: TextUnit = 11.sp, color: Color = Ella.muted) =
    TextStyle(fontFamily = FontFamily.Monospace, fontSize = size, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp, color = color)

@Composable
fun WordPowerTheme(content: @Composable () -> Unit) {
    val baloo2Bold = Font(Res.font.baloo2_bold, FontWeight.Bold)
    val baloo2Extra = Font(Res.font.baloo2_extrabold, FontWeight.ExtraBold)
    val regular = Font(Res.font.synonym_regular, FontWeight.Normal)
    val medium = Font(Res.font.synonym_medium, FontWeight.Medium)
    val semibold = Font(Res.font.synonym_semibold, FontWeight.SemiBold)
    val bold = Font(Res.font.synonym_bold, FontWeight.Bold)
    val fonts = remember(baloo2Bold, baloo2Extra, regular, medium, semibold, bold) {
        EllaFonts(FontFamily(baloo2Bold, baloo2Extra), FontFamily(regular, medium, semibold, bold))
    }
    CompositionLocalProvider(LocalFonts provides fonts, content = content)
}
