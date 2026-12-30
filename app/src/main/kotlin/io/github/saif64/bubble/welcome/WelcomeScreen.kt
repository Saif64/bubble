package io.github.saif64.bubble.welcome

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.saif64.bubble.R
import io.github.saif64.bubble.design.BubbleColors
import io.github.saif64.bubble.design.BubbleIcons
import io.github.saif64.bubble.design.BubbleType
import io.github.saif64.bubble.design.PrimaryButton
import kotlinx.coroutines.flow.collectLatest

/**
 * Screen 11 in `design/screens.html`: first launch, before Bubble is the default SMS app. [blocked] once a request
 * came back without the role: then a card explains Android's restricted settings.
 */
@Composable
fun WelcomeScreen(
    onSetDefault: () -> Unit,
    modifier: Modifier = Modifier,
    blocked: Boolean = false,
    onOpenAppInfo: () -> Unit = {},
) {
    val scroll = rememberScrollState()
    // On a short screen the help lands below the fold: follow it down as it opens.
    LaunchedEffect(blocked) { if (blocked) snapshotFlow { scroll.maxValue }.collectLatest { scroll.animateScrollTo(it) } }
    BoxWithConstraints(
        modifier
            .fillMaxSize()
            .background(BubbleColors.Background)
            .safeDrawingPadding(),
    ) {
        // Scrolls only when large fonts make the content taller than the screen; the button is never clipped.
        Column(
            modifier =
                Modifier
                    .verticalScroll(scroll)
                    .heightIn(min = maxHeight)
                    .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Spacer(Modifier.height(70.dp))
                AppMark()
                Spacer(Modifier.height(18.dp))
                Text(
                    stringResource(R.string.app_name),
                    style = BubbleType.Default.copy(fontSize = 32.sp, fontWeight = FontWeight.ExtraBold),
                    color = BubbleColors.TextPrimary,
                )
                Spacer(Modifier.height(4.dp))
                Text(stringResource(R.string.welcome_tagline), style = BubbleType.Body, color = BubbleColors.TextSecondary)
                Spacer(Modifier.height(34.dp))
                Column(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Promise(BubbleIcons.Lock, R.string.welcome_promise_offline)
                    Promise(BubbleIcons.Key, R.string.welcome_promise_sorted)
                    Promise(BubbleIcons.Palette, R.string.welcome_promise_yours)
                }
            }
            Column(
                modifier = Modifier.padding(top = 24.dp, bottom = 40.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                val motion = MaterialTheme.motionScheme
                AnimatedVisibility(
                    visible = blocked,
                    enter = expandVertically(motion.defaultSpatialSpec()) + fadeIn(motion.defaultEffectsSpec()),
                    exit = shrinkVertically(motion.defaultSpatialSpec()) + fadeOut(motion.defaultEffectsSpec()),
                ) {
                    BlockedHelp(onOpenAppInfo)
                }
                PrimaryButton(stringResource(R.string.welcome_set_default), onSetDefault)
                Spacer(Modifier.height(10.dp))
                Text(
                    stringResource(R.string.welcome_footnote),
                    style = BubbleType.Meta,
                    color = BubbleColors.TextSecondary,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

/** Android's restricted settings, step by step, with a way straight to the switch. */
@Composable
private fun BlockedHelp(onOpenAppInfo: () -> Unit) {
    Column(
        Modifier
            .padding(bottom = 16.dp)
            .fillMaxWidth()
            .background(BubbleColors.Surface, RoundedCornerShape(20.dp))
            .padding(16.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            stringResource(R.string.welcome_blocked_title),
            style = BubbleType.Default.copy(fontSize = 16.sp, fontWeight = FontWeight.Bold),
            color = BubbleColors.TextPrimary,
        )
        Text(stringResource(R.string.welcome_blocked_body), style = BubbleType.Body, color = BubbleColors.TextSecondary)
        listOf(R.string.welcome_blocked_step1, R.string.welcome_blocked_step2, R.string.welcome_blocked_step3).forEachIndexed { i, step ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    (i + 1).toString(),
                    style = BubbleType.Default.copy(fontWeight = FontWeight.Bold),
                    color = BubbleColors.Accent,
                )
                Text(stringResource(step), style = BubbleType.Body, color = BubbleColors.TextPrimary)
            }
        }
        PrimaryButton(
            stringResource(R.string.welcome_open_app_info),
            onOpenAppInfo,
            Modifier.padding(top = 4.dp),
            color = BubbleColors.Surface2,
            textColor = BubbleColors.TextPrimary,
        )
    }
}

@Composable
private fun AppMark() {
    val shape = RoundedCornerShape(30.dp)
    Box(
        modifier =
            Modifier
                .size(96.dp)
                .dropShadow(shape, Shadow(radius = 40.dp, color = BubbleColors.Accent, offset = DpOffset(0.dp, 12.dp), alpha = 0.35f))
                .background(BubbleColors.Accent, shape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(painterResource(BubbleIcons.Chat), contentDescription = null, tint = BubbleColors.OnAccent, modifier = Modifier.size(48.dp))
    }
}

@Composable
private fun Promise(
    @DrawableRes icon: Int,
    @StringRes text: Int,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(painterResource(icon), contentDescription = null, tint = BubbleColors.Accent, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(12.dp))
        Text(stringResource(text), style = BubbleType.Body, color = BubbleColors.TextPrimary)
    }
}
