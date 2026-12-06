package io.github.saif64.bubble.welcome

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.saif64.bubble.R
import io.github.saif64.bubble.design.BubbleColors
import io.github.saif64.bubble.design.BubbleIcons
import io.github.saif64.bubble.design.BubbleType

/** Screen 11 in `design/screens.html`: first launch, before Bubble is the default SMS app. */
@Composable
fun WelcomeScreen(
    onSetDefault: () -> Unit,
    modifier: Modifier = Modifier,
) {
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
                    .verticalScroll(rememberScrollState())
                    .heightIn(min = maxHeight)
                    .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Spacer(Modifier.height(70.dp))
                AppMark()
                Spacer(Modifier.height(18.dp))
                Text(stringResource(R.string.app_name), style = BubbleType.LargeTitle, color = BubbleColors.TextPrimary)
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
                SetDefaultButton(onSetDefault)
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

@Composable
private fun AppMark() {
    val shape = RoundedCornerShape(30.dp)
    Box(
        modifier =
            Modifier
                .size(96.dp)
                .shadow(24.dp, shape, ambientColor = BubbleColors.Accent, spotColor = BubbleColors.Accent)
                .background(BubbleColors.Accent, shape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(painterResource(BubbleIcons.Chat), contentDescription = null, tint = Color.White, modifier = Modifier.size(48.dp))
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

@Composable
private fun SetDefaultButton(onClick: () -> Unit) {
    Box(
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .clip(RoundedCornerShape(26.dp))
                .background(BubbleColors.Accent)
                .clickable(role = Role.Button, onClick = onClick)
                .padding(horizontal = 16.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            stringResource(R.string.welcome_set_default),
            color = BubbleColors.OnAccent,
            fontSize = 15.sp,
            fontWeight = FontWeight.ExtraBold,
            textAlign = TextAlign.Center,
        )
    }
}
