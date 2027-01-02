package tv.medusa.app.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import tv.medusa.app.R
import tv.medusa.app.data.local.ACCENT_AMBER
import tv.medusa.app.data.local.ACCENT_WHITE
import tv.medusa.app.ui.theme.LocalAccentColor
import tv.medusa.app.ui.theme.LocalIsAquaTheme
import tv.medusa.app.ui.theme.LocalIsMonochromeTheme

/**
 * Paleta óptica de cristal-agua para los logotipos de Medusa.
 *
 * Única fuente de verdad: todos los logotipos (`TvTopBar`, `PlatformSelectionScreen`,
 * `JellyLoadingIndicator`, estados vacíos/error) se colorean desde la misma matriz
 * monocromática de alfa (`*_mono.png`) con un degradado diagonal de 3 paradas, evitando
 * neones eléctricos y adaptándose automáticamente a cualquier tema presente o futuro.
 */
@Immutable
data class MedusaLogoPalette(
    val highlight: Color,
    val midtone: Color,
    val depth: Color
)

object MedusaLogoPalettes {
    // Aqua: cristal glaciar luminoso con alto contraste sobre los haces de luz de fondo
    val Aqua = MedusaLogoPalette(
        highlight = Color(0xFFF4FEFF),
        midtone = Color(0xFFA8ECF3),
        depth = Color(0xFF5DC0D0)
    )

    // Cian Medusa (original refinado): cian marino calmado sin halo eléctrico ni violeta
    val CalmCyan = MedusaLogoPalette(
        highlight = Color(0xFFECFAFF),
        midtone = Color(0xFF84D6EB),
        depth = Color(0xFF3E95B8)
    )

    // Ámbar Cine: vidrio soplado cálido / champán líquido / bronce luminoso
    val AmberGlass = MedusaLogoPalette(
        highlight = Color(0xFFFFF6E4),
        midtone = Color(0xFFF0C47C),
        depth = Color(0xFFBC8040)
    )

    // Monocromático: cristal escarchado puro / platino translúcido
    val Platinum = MedusaLogoPalette(
        highlight = Color(0xFFFFFFFF),
        midtone = Color(0xFFE6EEF4),
        depth = Color(0xFFAFBFCD)
    )

    fun resolve(
        isAqua: Boolean,
        isMonochrome: Boolean,
        accentColorKey: String
    ): MedusaLogoPalette = when {
        isMonochrome || accentColorKey == ACCENT_WHITE -> Platinum
        isAqua -> Aqua
        accentColorKey == ACCENT_AMBER -> AmberGlass
        else -> CalmCyan
    }
}

@Composable
fun rememberMedusaLogoPalette(
    isAqua: Boolean = LocalIsAquaTheme.current,
    isMonochrome: Boolean = LocalIsMonochromeTheme.current,
    accentColorKey: String = LocalAccentColor.current
): MedusaLogoPalette = remember(isAqua, isMonochrome, accentColorKey) {
    MedusaLogoPalettes.resolve(
        isAqua = isAqua,
        isMonochrome = isMonochrome,
        accentColorKey = accentColorKey
    )
}

/**
 * Aplica el degradado diagonal de cristal-agua sobre una imagen monocromática con alfa.
 * Mantiene `alpha` intacto (refracción interna y cáusticas de la medusa).
 */
fun Modifier.medusaGlassTint(palette: MedusaLogoPalette): Modifier = this
    .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
    .drawWithContent {
        drawContent()
        drawRect(
            brush = Brush.linearGradient(
                colorStops = arrayOf(
                    0.0f to palette.highlight,
                    0.48f to palette.midtone,
                    1.0f to palette.depth
                ),
                start = Offset.Zero,
                end = Offset(size.width * 0.18f, size.height)
            ),
            blendMode = BlendMode.SrcIn
        )
    }

@Composable
fun MedusaWaterGlassImage(
    @DrawableRes drawableRes: Int,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Fit,
    isAqua: Boolean = LocalIsAquaTheme.current,
    isMonochrome: Boolean = LocalIsMonochromeTheme.current,
    accentColorKey: String = LocalAccentColor.current
) {
    val palette = rememberMedusaLogoPalette(
        isAqua = isAqua,
        isMonochrome = isMonochrome,
        accentColorKey = accentColorKey
    )
    Image(
        painter = painterResource(id = drawableRes),
        contentDescription = contentDescription,
        contentScale = contentScale,
        modifier = modifier.medusaGlassTint(palette)
    )
}

@Composable
fun MedusaHeaderLogo(
    modifier: Modifier = Modifier,
    contentDescription: String? = stringResource(R.string.app_name),
    isAqua: Boolean = LocalIsAquaTheme.current,
    isMonochrome: Boolean = LocalIsMonochromeTheme.current,
    accentColorKey: String = LocalAccentColor.current
) {
    MedusaWaterGlassImage(
        drawableRes = R.drawable.ic_medusa_header_mono,
        contentDescription = contentDescription,
        modifier = modifier,
        contentScale = ContentScale.Fit,
        isAqua = isAqua,
        isMonochrome = isMonochrome,
        accentColorKey = accentColorKey
    )
}

@Composable
fun MedusaJellySymbol(
    modifier: Modifier = Modifier,
    size: Dp? = null,
    contentDescription: String? = null,
    isAqua: Boolean = LocalIsAquaTheme.current,
    isMonochrome: Boolean = LocalIsMonochromeTheme.current,
    accentColorKey: String = LocalAccentColor.current
) {
    val sizedModifier = if (size != null) modifier.size(size) else modifier
    MedusaWaterGlassImage(
        drawableRes = R.drawable.ic_jelly_symbol_mono,
        contentDescription = contentDescription,
        modifier = sizedModifier,
        contentScale = ContentScale.Fit,
        isAqua = isAqua,
        isMonochrome = isMonochrome,
        accentColorKey = accentColorKey
    )
}
