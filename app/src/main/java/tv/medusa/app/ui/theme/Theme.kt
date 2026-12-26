package tv.medusa.app.ui.theme

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.MaterialTheme as TvMaterialTheme
import androidx.tv.material3.darkColorScheme as tvDarkColorScheme
import androidx.compose.material3.MaterialTheme as M3MaterialTheme
import androidx.compose.material3.darkColorScheme as m3DarkColorScheme

import tv.medusa.app.data.local.ACCENT_CYAN
import tv.medusa.app.ui.theme.TextPrimary

private val DeepBackground = AbyssVoid
private val SurfaceDark = AbyssSurface
private val TextWhite = TextPrimary
private val TextMuted = TextSecondary

@OptIn(ExperimentalTvMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun MedusaTheme(
    accentColorKey: String = ACCENT_CYAN,
    isMonochrome: Boolean = false,
    content: @Composable () -> Unit,
) {
    val primaryColor = if (isMonochrome) TextPrimary else TvAccent.getColor(accentColorKey)
    val onPrimaryColor = if (isMonochrome) tv.medusa.app.ui.theme.TvPalette.FocusInk else TvAccent.getFocusedContentColor(accentColorKey)
    val secondaryColor = if (isMonochrome) tv.medusa.app.ui.theme.TvPalette.TextMuted else primaryColor.copy(alpha = 0.75f)

    val tvColorScheme = tvDarkColorScheme(
        primary = primaryColor,
        secondary = secondaryColor,
        background = DeepBackground,
        surface = SurfaceDark,
        onPrimary = onPrimaryColor,
        onSecondary = TextPrimary,
        onBackground = TextWhite,
        onSurface = TextWhite,
        onSurfaceVariant = TextMuted
    )

    val m3ColorScheme = m3DarkColorScheme(
        primary = primaryColor,
        secondary = secondaryColor,
        background = DeepBackground,
        surface = SurfaceDark,
        onPrimary = onPrimaryColor,
        onSecondary = TextPrimary,
        onBackground = TextWhite,
        onSurface = TextWhite,
        onSurfaceVariant = TextMuted
    )

    TvMaterialTheme(
        colorScheme = tvColorScheme,
        typography = Typography
    ) {
        M3MaterialTheme(
            colorScheme = m3ColorScheme,
            typography = M3Typography
        ) {
            CompositionLocalProvider(
                LocalBringIntoViewSpec provides CalmBringIntoViewSpec,
                content = content
            )
        }
    }
}