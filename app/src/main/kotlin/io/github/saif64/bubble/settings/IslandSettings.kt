package io.github.saif64.bubble.settings

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.saif64.bubble.R
import io.github.saif64.bubble.design.BottomSheet
import io.github.saif64.bubble.design.BubbleColors
import io.github.saif64.bubble.design.BubbleType
import io.github.saif64.bubble.design.Display
import io.github.saif64.bubble.design.PrimaryButton

/** Whether Android lets Bubble show the text island ("Display over other apps"). */
fun canShowIsland(context: Context): Boolean = Settings.canDrawOverlays(context)

/** Android's "Display over other apps" page, opened on Bubble. */
fun openOverlaySettings(context: Context) {
    try {
        context.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.fromParts("package", context.packageName, null)))
    } catch (e: ActivityNotFoundException) {
        // No such page on this phone: the island stays off and texts arrive as notifications.
    }
}

/**
 * The island's opt-in (fallback A of 16 Dec 2026), asked from Settings › Notifications only, never at first launch.
 * Saying no changes nothing: texts arrive as they did in 2.2.
 */
@Composable
fun BoxScope.IslandOptInSheet(
    onAllow: () -> Unit,
    onKeep: () -> Unit,
) {
    BottomSheet(onKeep) {
        Column(Modifier.padding(horizontal = 20.dp)) {
            IslandPicture()
            Spacer(Modifier.height(16.dp))
            Text(
                stringResource(R.string.island_optin_title),
                style = TextStyle(fontFamily = Display, fontWeight = FontWeight.ExtraBold, fontSize = 24.sp, lineHeight = 26.sp),
                color = BubbleColors.TextPrimary,
            )
            Text(
                stringResource(R.string.island_optin_body),
                style = BubbleType.Default.copy(fontSize = 14.sp, lineHeight = 19.6.sp),
                color = BubbleColors.TextSecondary,
                modifier = Modifier.padding(top = 8.dp),
            )
            Spacer(Modifier.height(16.dp))
            PrimaryButton(
                stringResource(R.string.island_optin_allow),
                onAllow,
                color = BubbleColors.TextPrimary,
                textColor = BubbleColors.Background,
            )
            Box(
                Modifier
                    .padding(top = 6.dp)
                    .fillMaxWidth()
                    .heightIn(min = 44.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .clickable(role = Role.Button, onClick = onKeep),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    stringResource(R.string.island_optin_keep),
                    style = BubbleType.Default.copy(fontSize = 15.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center),
                    color = BubbleColors.TextPrimary,
                )
            }
        }
    }
}

/** The island at a phone's camera, drawn small: a face on the left, a code's lime on the right. */
@Composable
private fun IslandPicture() {
    Box(
        Modifier
            .fillMaxWidth()
            .height(70.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(BubbleColors.Surface2),
    ) {
        Row(
            Modifier
                .align(Alignment.TopCenter)
                .padding(top = 10.dp)
                .size(170.dp, 30.dp)
                .clip(RoundedCornerShape(15.dp))
                .background(Color.Black)
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Box(
                Modifier
                    .size(22.dp)
                    .clip(RoundedCornerShape(topStartPercent = 50, topEndPercent = 50, bottomEndPercent = 50, bottomStartPercent = 15))
                    .background(Color(0xFFFFC2DC)),
            )
            Box(Modifier.size(22.dp).clip(CircleShape).background(Color(0xFFD4F54A)))
        }
    }
}
