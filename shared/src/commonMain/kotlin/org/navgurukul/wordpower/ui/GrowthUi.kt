package org.navgurukul.wordpower.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.navgurukul.wordpower.AppViewModel
import org.navgurukul.wordpower.domain.Growth
import org.navgurukul.wordpower.domain.Milestone

/** A badge's colours, by what it counts: words purple, streaks orange, answers green, mastered blue. */
internal data class BadgeLook(val color: Color, val wash: Color, val text: Color)

internal fun badgeLook(m: Milestone) = when {
    m.title.endsWith("streak") -> BadgeLook(Ella.orange, Ella.orangeWash, Ella.orangeText)
    m.title.endsWith("answers") -> BadgeLook(Ella.green, Ella.doneWash, Ella.doneText)
    m.title.endsWith("mastered") -> BadgeLook(Ella.blue, Ella.blueWash, Ella.blueText)
    else -> BadgeLook(Ella.purple, Ella.lilac, Ella.purpleDark)
}

/** A badge: its goal in Baloo 2 on a disc of its colour, grey until it is earned. */
@Composable
internal fun BadgeDisc(m: Milestone, size: Dp, modifier: Modifier = Modifier) {
    val look = badgeLook(m)
    Box(
        modifier.size(size).clip(CircleShape).background(if (m.earned) look.color else Ella.lockedWash)
            .border(size * 0.06f, if (m.earned) look.wash else Ella.white, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (m.title.endsWith("streak")) StreakFlame(size * 0.3f, Modifier.align(Alignment.TopCenter).padding(top = size * 0.1f), lit = m.earned)
        Txt("${m.goal}", display((size.value * if (m.goal >= 100) 0.3f else 0.4f).sp), Modifier.padding(top = if (m.title.endsWith("streak")) size * 0.22f else 0.dp), color = if (m.earned) Ella.white else Ella.inkA(0.35f))
    }
}

/** The badge large, with its name: in the badge sheet and when one is new. */
@Composable
internal fun BadgeHero(m: Milestone, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        BadgeDisc(m, 112.dp)
        Txt(m.title, display(26.sp), align = TextAlign.Center)
    }
}

/** "New badge" on the summary screen. */
@Composable
internal fun NewBadgesCard(vm: AppViewModel, badges: List<Milestone>) {
    val look = badgeLook(badges.last())
    Card(Modifier.fillMaxWidth().testTag("new_badges"), color = look.wash) {
        Label(if (badges.size == 1) "New badge" else "${badges.size} new badges", color = look.text)
        badges.forEach { m ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                BadgeDisc(m, 56.dp)
                Spacer(Modifier.width(14.dp))
                Txt(m.title, display(22.sp), Modifier.weight(1f))
            }
        }
        PrimaryButton("Share my badge", Modifier.testTag("share_badge"), icon = EllaIcons.share) { vm.share(Growth.badge(badges.last(), vm.state.cards.size)) }
    }
}

@Composable
internal fun BadgeSheet(vm: AppViewModel, m: Milestone, onClose: () -> Unit) {
    Sheet(onClose, Modifier.testTag("badge_dialog")) {
        Spacer(Modifier.height(6.dp))
        BadgeHero(m)
        if (m.earned) {
            Note("You earned this badge. Share it and invite a friend to learn with you.", Modifier.fillMaxWidth(), align = TextAlign.Center)
            PrimaryButton("Share badge", Modifier.testTag("dialog_share_badge"), icon = EllaIcons.share) { vm.share(Growth.badge(m, vm.state.cards.size)) }
        } else {
            Note("${m.value} of ${m.goal}. Keep practising to earn it.", Modifier.fillMaxWidth(), align = TextAlign.Center)
            Bar(m.fraction, color = badgeLook(m).color, height = 10.dp)
        }
        SecondaryButton("Close", Modifier.testTag("badge_close"), onClick = onClose)
    }
}

/** Ask friends to learn too. */
@Composable
internal fun InviteCard(vm: AppViewModel, modifier: Modifier = Modifier) {
    Card(modifier.fillMaxWidth().testTag("invite_card"), color = Ella.lilac, radius = Dims.bigCardRadius) {
        Label("Invite", color = Ella.purpleDark)
        Txt("Learn with a friend", display(22.sp))
        Txt("Practising together keeps you both going. Send Word Power to a friend or your class group.", sans(14.5.sp, lineHeight = 20.sp), color = Ella.inkA(0.75f))
        PrimaryButton("Invite friends", Modifier.testTag("invite_friends"), icon = EllaIcons.share) { vm.share(Growth.invite(vm.state.cards.size)) }
    }
}
