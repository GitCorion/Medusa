package tv.medusa.app.ui.screens.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt
import tv.medusa.app.R
import tv.medusa.app.ui.theme.AbyssSurface
import tv.medusa.app.ui.theme.TextPrimary
import tv.medusa.app.ui.theme.TextSecondary
import tv.medusa.app.ui.theme.TvCornerRadius
import tv.medusa.app.ui.util.MotionPrefs
import tv.medusa.app.util.AutoFrameRateManager

/**
 * Minimal non-focusable HUD badge announcing an automatic display refresh-rate switch (AFR).
 * Uses Medusa's AbyssSurface & TvCornerRadius tokens (0% blur) and respects reduced motion.
 */
@Composable
fun DisplayModeOverlay(
    modeInfo: AutoFrameRateManager.DisplayModeInfo?,
    visible: Boolean,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    val reduceMotion = MotionPrefs.reduceMotion(LocalContext.current)
    val barProgress by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = tween(
            durationMillis = if (reduceMotion) 0 else 360,
            easing = FastOutSlowInEasing
        ),
        label = "afrBarProgress"
    )

    AnimatedVisibility(
        visible = visible && modeInfo != null,
        enter = if (reduceMotion) fadeIn(tween(0)) else fadeIn(tween(220)) + slideInHorizontally(tween(240)) { it / 4 },
        exit = if (reduceMotion) fadeOut(tween(0)) else fadeOut(tween(220)) + slideOutHorizontally(tween(220)) { it / 4 },
        modifier = modifier
    ) {
        val info = modeInfo ?: return@AnimatedVisibility
        val hzLabel = if (abs(info.refreshRate - info.refreshRate.roundToInt()) < 0.05f) {
            "${info.refreshRate.roundToInt()} Hz"
        } else {
            String.format(Locale.US, "%.2f Hz", info.refreshRate)
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .clip(RoundedCornerShape(TvCornerRadius.Card))
                .background(AbyssSurface.copy(alpha = 0.90f))
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .height(32.dp)
                    .graphicsLayer {
                        scaleY = barProgress
                        transformOrigin = TransformOrigin(0.5f, 0f)
                    }
                    .clip(RoundedCornerShape(TvCornerRadius.BadgeSmall))
                    .background(accentColor)
            )
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = stringResource(R.string.player_display_mode_label).uppercase(Locale.getDefault()),
                    style = MaterialTheme.typography.labelSmall.copy(
                        letterSpacing = 1.sp,
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = TextSecondary
                )
                Text(
                    text = "${info.width}×${info.height} · $hzLabel",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    color = TextPrimary
                )
            }
        }
    }
}
