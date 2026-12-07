package io.github.saif64.bubble.design

import android.graphics.ImageDecoder
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import io.github.saif64.bubble.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException

/** A photo from a content URI, decoded off the main thread at about [width] pixels. A grey tile until then. */
@Composable
fun UriImage(
    uri: String,
    modifier: Modifier = Modifier,
    width: Int = 600,
    scale: ContentScale = ContentScale.Crop,
) {
    val resolver = LocalContext.current.contentResolver
    val image by produceState<ImageBitmap?>(null, uri, width) {
        value =
            withContext(Dispatchers.IO) {
                try {
                    ImageDecoder
                        .decodeBitmap(ImageDecoder.createSource(resolver, uri.toUri())) { decoder, info, _ ->
                            decoder.setTargetSampleSize((info.size.width / width).coerceAtLeast(1))
                        }.asImageBitmap()
                } catch (e: IOException) {
                    null
                } catch (e: SecurityException) {
                    null
                }
            }
    }
    val loaded = image
    val description = stringResource(R.string.photo)
    if (loaded != null) {
        Image(loaded, description, modifier, contentScale = scale)
    } else {
        Box(modifier.background(BubbleColors.Surface2), contentAlignment = Alignment.Center) {
            Icon(painterResource(BubbleIcons.Image), description, tint = BubbleColors.TextSecondary, modifier = Modifier.size(28.dp))
        }
    }
}

/** One photo, full screen. Back or the button closes it. */
@Composable
fun PhotoViewer(
    uri: String,
    onClose: () -> Unit,
) {
    BackHandler(onBack = onClose)
    val entrance = rememberEntrance()
    Box(
        Modifier
            .fillMaxSize()
            .popIn(entrance)
            .background(Color.Black)
            .clickable(onClick = {}),
    ) {
        UriImage(uri, Modifier.fillMaxSize(), width = 1600, scale = ContentScale.Fit)
        Box(Modifier.safeDrawingPadding().padding(8.dp)) {
            FloatingCircleButton(BubbleIcons.Close, stringResource(R.string.colour_close), onClose)
        }
    }
}
