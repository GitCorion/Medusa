package tv.medusa.app.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import tv.medusa.app.ui.util.MotionPrefs

/**
 * Editorial synopsis text with smooth automatic vertical scrolling when content exceeds [maxHeight].
 * Respects [MotionPrefs.reduceMotion] by falling back to ellipsis truncation without animation.
 */
@Composable
fun AutoScrollingSynopsis(
    text: String,
    color: Color,
    modifier: Modifier = Modifier,
    style: TextStyle = LocalTextStyle.current,
    maxHeight: Dp = 120.dp,
    initialDelayMs: Long = 3500L,
    endPauseMs: Long = 2800L,
    scrollSpeedPxPerSec: Float = 26f
) {
    val context = LocalContext.current
    val reduceMotion = MotionPrefs.reduceMotion(context)

    if (reduceMotion) {
        Text(
            text = text,
            style = style,
            color = color,
            maxLines = 5,
            overflow = TextOverflow.Ellipsis,
            modifier = modifier
        )
        return
    }

    val scrollState: ScrollState = rememberScrollState()

    LaunchedEffect(text, scrollState.maxValue) {
        scrollState.scrollTo(0)
        val maxScroll = scrollState.maxValue
        if (maxScroll <= 0) return@LaunchedEffect

        val durationMs = ((maxScroll / scrollSpeedPxPerSec) * 1000f)
            .toInt()
            .coerceIn(2000, 30000)

        while (true) {
            delay(initialDelayMs)
            scrollState.animateScrollTo(
                value = maxScroll,
                animationSpec = tween(durationMillis = durationMs, easing = LinearEasing)
            )
            delay(endPauseMs)
            scrollState.animateScrollTo(
                value = 0,
                animationSpec = tween(durationMillis = 900)
            )
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(max = maxHeight)
            .clipToBounds()
            .graphicsLayer {
                compositingStrategy = CompositingStrategy.Offscreen
            }
            .drawWithContent {
                drawContent()
                val hasOverflow = scrollState.maxValue > 0
                if (!hasOverflow) return@drawWithContent
                val edgeHeight = 16.dp.toPx().coerceAtMost(size.height * 0.2f)
                if (scrollState.value > 2) {
                    drawRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(Color.Transparent, Color.Black),
                            startY = 0f,
                            endY = edgeHeight
                        ),
                        blendMode = BlendMode.DstIn
                    )
                }
                if (scrollState.value < scrollState.maxValue - 2) {
                    drawRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(Color.Black, Color.Transparent),
                            startY = size.height - edgeHeight,
                            endY = size.height
                        ),
                        blendMode = BlendMode.DstIn
                    )
                }
            }
    ) {
        Text(
            text = text,
            style = style,
            color = color,
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(scrollState, enabled = false)
        )
    }
}
