package io.github.saif64.bubble.design

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Screen 28: a floating icon, what's missing, and how to fill it. */
@Composable
fun EmptyState(
    icon: Int,
    title: String,
    body: String,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier.fillMaxWidth().padding(top = 110.dp, start = 24.dp, end = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(84.dp).floatingSurface(CircleShape), contentAlignment = Alignment.Center) {
            Icon(painterResource(icon), null, tint = BubbleColors.Accent, modifier = Modifier.size(38.dp))
        }
        Spacer(Modifier.height(16.dp))
        Text(title, style = BubbleType.Default.copy(fontSize = 18.sp, fontWeight = FontWeight.Bold), color = BubbleColors.TextPrimary)
        Spacer(Modifier.height(4.dp))
        Text(
            body,
            style = BubbleType.Default.copy(fontSize = 13.sp, textAlign = TextAlign.Center),
            color = BubbleColors.TextSecondary,
        )
    }
}
