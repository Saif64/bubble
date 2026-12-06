package io.github.saif64.bubble.welcome

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.saif64.bubble.R
import io.github.saif64.bubble.design.BubbleColors
import io.github.saif64.bubble.design.BubbleIcons
import io.github.saif64.bubble.design.BubbleType
import io.github.saif64.bubble.design.PrimaryButton

/** Screen 29: another app became the SMS app. Nothing is deleted; one tap asks for the role again. */
@Composable
fun NotDefaultScreen(
    onMakeDefault: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier.fillMaxSize().background(BubbleColors.Background).safeDrawingPadding()) {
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
                Spacer(Modifier.height(120.dp))
                Box(
                    Modifier.size(96.dp).background(BubbleColors.Surface, RoundedCornerShape(30.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(painterResource(BubbleIcons.Chat), null, tint = BubbleColors.Accent, modifier = Modifier.size(48.dp))
                }
                Spacer(Modifier.height(20.dp))
                Text(
                    stringResource(R.string.not_default_title),
                    color = BubbleColors.TextPrimary,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.ExtraBold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    stringResource(R.string.not_default_body),
                    color = BubbleColors.TextSecondary,
                    style = BubbleType.Body.copy(lineHeight = 19.6.sp),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 10.dp),
                )
            }
            PrimaryButton(
                stringResource(R.string.not_default_action),
                onMakeDefault,
                Modifier.padding(top = 24.dp, bottom = 40.dp),
            )
        }
    }
}
