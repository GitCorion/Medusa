package tv.medusa.app.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Person
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.tv.material3.Border
import androidx.tv.material3.Card
import androidx.tv.material3.CardDefaults
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import coil.compose.AsyncImage
import tv.medusa.app.R
import tv.medusa.app.data.local.INDICATOR_THEME_MONOCHROME
import tv.medusa.app.domain.model.PersonSummary
import tv.medusa.app.ui.theme.AbyssSurfaceElevated
import tv.medusa.app.ui.theme.DmSansFamily
import tv.medusa.app.ui.theme.LocalAccentColor
import tv.medusa.app.ui.theme.LocalIndicatorTheme
import tv.medusa.app.ui.theme.LocalIsMonochromeTheme
import tv.medusa.app.ui.theme.TextPrimary
import tv.medusa.app.ui.theme.TextSecondary
import tv.medusa.app.ui.theme.TvAccent
import tv.medusa.app.ui.theme.TvMotion
import tv.medusa.app.ui.theme.TvPalette
import tv.medusa.app.ui.util.adaptiveMarquee
import tv.medusa.app.ui.util.handleTouchClick
import tv.medusa.app.ui.util.tvMenuShortcut

/**
 * Tarjeta vertical (2:3) para personas (reparto, dirección, favoritos).
 * Aplica la misma geometría que [MediaCard] para alinear cuadrículas mixtas, con recorte
 * superior de retrato (`Alignment.TopCenter`) y contorno puro al 10 % en reposo.
 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun PersonCard(
    person: PersonSummary,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    onFocus: () -> Unit = {},
    cardWidth: Dp = 150.dp,
    fillWidth: Boolean = false,
    modifier: Modifier = Modifier
) {
    var isFocused by remember { mutableStateOf(false) }

    val accentKey = LocalAccentColor.current
    val accentColor = TvAccent.getColor(accentKey)
    val isMonochrome = LocalIsMonochromeTheme.current ||
        LocalIndicatorTheme.current == INDICATOR_THEME_MONOCHROME
    val focusColor = if (isMonochrome) TextPrimary else accentColor

    val view = androidx.compose.ui.platform.LocalView.current
    var lastLongClickTimestamp by remember { mutableStateOf(0L) }
    var isLongPressConsumed by remember { mutableStateOf(false) }

    val effectiveLongClick: (() -> Unit)? = onLongClick?.let { handler ->
        {
            isLongPressConsumed = true
            lastLongClickTimestamp = android.os.SystemClock.uptimeMillis()
            view.playSoundEffect(android.view.SoundEffectConstants.CLICK)
            handler()
        }
    }

    val safeOnClick: () -> Unit = {
        val now = android.os.SystemClock.uptimeMillis()
        if (isLongPressConsumed || now - lastLongClickTimestamp < 1200L) {
            isLongPressConsumed = false
        } else {
            onClick()
        }
    }

    val textAlpha by animateFloatAsState(
        targetValue = if (isFocused) 1.0f else 0.75f,
        animationSpec = tween(durationMillis = TvMotion.DurationFadeMs),
        label = "personTextAlpha"
    )

    val portraitShape = remember { RoundedCornerShape(10.dp) }

    Card(
        onClick = safeOnClick,
        onLongClick = effectiveLongClick,
        colors = CardDefaults.colors(
            containerColor = Color.Transparent,
            focusedContainerColor = Color.Transparent
        ),
        scale = CardDefaults.scale(scale = 1.0f, focusedScale = 1.0f),
        border = CardDefaults.border(border = Border.None, focusedBorder = Border.None),
        shape = CardDefaults.shape(shape = RoundedCornerShape(0.dp)),
        modifier = modifier
            .then(if (fillWidth) Modifier.fillMaxWidth() else Modifier.width(cardWidth))
            .zIndex(if (isFocused) 10f else 0f)
            .onFocusChanged {
                isFocused = it.isFocused
                if (it.isFocused) onFocus()
            }
            .handleTouchClick(onLongClick = effectiveLongClick, onClick = safeOnClick)
            .tvMenuShortcut(onMenu = effectiveLongClick)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(2f / 3f)
                    .clip(portraitShape)
                    .background(TvPalette.SurfaceCard)
                    .border(
                        width = if (isFocused) 1.5.dp else 0.75.dp,
                        color = if (isFocused) focusColor else Color.White.copy(alpha = 0.10f),
                        shape = portraitShape
                    )
            ) {
                var isImageError by remember(person.id, person.profileUrl) { mutableStateOf(false) }

                if (!isImageError && !person.profileUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = person.profileUrl,
                        contentDescription = person.name,
                        contentScale = ContentScale.Crop,
                        alignment = Alignment.TopCenter,
                        modifier = Modifier.fillMaxSize(),
                        onError = { isImageError = true }
                    )
                } else {
                    PersonPortraitFallback(name = person.name)
                }

                if (person.isFavorite) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(top = 10.dp, start = 10.dp)
                            .size(22.dp)
                            .background(TvPalette.BadgeBackdrop, CircleShape)
                            .zIndex(2f),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Favorite,
                            contentDescription = stringResource(R.string.common_favorite),
                            tint = focusColor,
                            modifier = Modifier.size(12.dp)
                        )
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp, start = 2.dp, end = 2.dp)
                    .graphicsLayer { alpha = textAlpha }
            ) {
                Text(
                    text = person.name,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontFamily = DmSansFamily,
                        platformStyle = PlatformTextStyle(includeFontPadding = false)
                    ),
                    color = if (isFocused) TextPrimary else TvPalette.TextSoft,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.adaptiveMarquee(isFocused)
                )

                val subtitle = person.role?.takeIf { it.isNotBlank() }
                if (subtitle != null) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = DmSansFamily,
                            platformStyle = PlatformTextStyle(includeFontPadding = false)
                        ),
                        color = TextSecondary,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.adaptiveMarquee(isFocused)
                    )
                }
            }
        }
    }
}

/**
 * Tarjeta circular compacta para la fila de «Reparto y equipo» en la ficha de detalle.
 * Mucho más contenida que las tarjetas 2:3 de recomendaciones para diferenciar visualmente
 * personas de títulos y dejar ver los carruseles inferiores.
 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun PersonCastCard(
    person: PersonSummary,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    onFocus: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var isFocused by remember { mutableStateOf(false) }

    val accentKey = LocalAccentColor.current
    val accentColor = TvAccent.getColor(accentKey)
    val isMonochrome = LocalIsMonochromeTheme.current ||
        LocalIndicatorTheme.current == INDICATOR_THEME_MONOCHROME
    val focusColor = if (isMonochrome) TextPrimary else accentColor

    val view = androidx.compose.ui.platform.LocalView.current
    var lastLongClickTimestamp by remember { mutableStateOf(0L) }
    var isLongPressConsumed by remember { mutableStateOf(false) }

    val effectiveLongClick: (() -> Unit)? = onLongClick?.let { handler ->
        {
            isLongPressConsumed = true
            lastLongClickTimestamp = android.os.SystemClock.uptimeMillis()
            view.playSoundEffect(android.view.SoundEffectConstants.CLICK)
            handler()
        }
    }

    val safeOnClick: () -> Unit = {
        val now = android.os.SystemClock.uptimeMillis()
        if (isLongPressConsumed || now - lastLongClickTimestamp < 1200L) {
            isLongPressConsumed = false
        } else {
            onClick()
        }
    }

    val textAlpha by animateFloatAsState(
        targetValue = if (isFocused) 1.0f else 0.78f,
        animationSpec = tween(durationMillis = TvMotion.DurationFadeMs),
        label = "personCastTextAlpha"
    )

    Card(
        onClick = safeOnClick,
        onLongClick = effectiveLongClick,
        colors = CardDefaults.colors(
            containerColor = Color.Transparent,
            focusedContainerColor = Color.Transparent
        ),
        scale = CardDefaults.scale(scale = 1.0f, focusedScale = 1.0f),
        border = CardDefaults.border(border = Border.None, focusedBorder = Border.None),
        shape = CardDefaults.shape(shape = RoundedCornerShape(0.dp)),
        modifier = modifier
            .width(108.dp)
            .zIndex(if (isFocused) 10f else 0f)
            .onFocusChanged {
                isFocused = it.isFocused
                if (it.isFocused) onFocus()
            }
            .handleTouchClick(onLongClick = effectiveLongClick, onClick = safeOnClick)
            .tvMenuShortcut(onMenu = effectiveLongClick)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier.size(84.dp),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(CircleShape)
                        .background(TvPalette.SurfaceCard)
                        .border(
                            width = if (isFocused) 2.dp else 0.75.dp,
                            color = if (isFocused) focusColor else Color.White.copy(alpha = 0.10f),
                            shape = CircleShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    var isImageError by remember(person.id, person.profileUrl) { mutableStateOf(false) }
                    if (!isImageError && !person.profileUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = person.profileUrl,
                            contentDescription = person.name,
                            contentScale = ContentScale.Crop,
                            alignment = Alignment.TopCenter,
                            modifier = Modifier.fillMaxSize(),
                            onError = { isImageError = true }
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        listOf(TvPalette.FallbackGradientTop, TvPalette.FallbackGradientBottom)
                                    )
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            val initials = remember(person.name) { extractPersonInitials(person.name) }
                            if (initials.isNotEmpty()) {
                                Text(
                                    text = initials,
                                    color = Color.White.copy(alpha = 0.70f),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 20.sp
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.Person,
                                    contentDescription = null,
                                    tint = Color.White.copy(alpha = 0.45f),
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                        }
                    }
                }

                if (person.isFavorite) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .size(20.dp)
                            .background(TvPalette.BadgeBackdrop, CircleShape)
                            .zIndex(2f),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Favorite,
                            contentDescription = stringResource(R.string.common_favorite),
                            tint = focusColor,
                            modifier = Modifier.size(11.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer { alpha = textAlpha },
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = person.name,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontFamily = DmSansFamily,
                        platformStyle = PlatformTextStyle(includeFontPadding = false)
                    ),
                    color = if (isFocused) TextPrimary else TvPalette.TextSoft,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 12.sp,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.adaptiveMarquee(isFocused)
                )

                val subtitle = person.role?.takeIf { it.isNotBlank() }
                if (subtitle != null) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = DmSansFamily,
                            platformStyle = PlatformTextStyle(includeFontPadding = false)
                        ),
                        color = TextSecondary,
                        fontSize = 11.sp,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.adaptiveMarquee(isFocused)
                    )
                }
            }
        }
    }
}

/**
 * Tarjeta compacta horizontal para el carrusel de Personas en el Buscador (`68.dp` de altura),
 * optimizada para mostrar Personas y la cuadrícula de Películas/Series simultáneamente.
 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun PersonCompactCard(
    person: PersonSummary,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    onFocus: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var isFocused by remember { mutableStateOf(false) }

    val accentKey = LocalAccentColor.current
    val accentColor = TvAccent.getColor(accentKey)
    val isMonochrome = LocalIsMonochromeTheme.current ||
        LocalIndicatorTheme.current == INDICATOR_THEME_MONOCHROME
    val focusColor = if (isMonochrome) TextPrimary else accentColor

    val view = androidx.compose.ui.platform.LocalView.current
    var lastLongClickTimestamp by remember { mutableStateOf(0L) }
    var isLongPressConsumed by remember { mutableStateOf(false) }

    val effectiveLongClick: (() -> Unit)? = onLongClick?.let { handler ->
        {
            isLongPressConsumed = true
            lastLongClickTimestamp = android.os.SystemClock.uptimeMillis()
            view.playSoundEffect(android.view.SoundEffectConstants.CLICK)
            handler()
        }
    }

    val safeOnClick: () -> Unit = {
        val now = android.os.SystemClock.uptimeMillis()
        if (isLongPressConsumed || now - lastLongClickTimestamp < 1200L) {
            isLongPressConsumed = false
        } else {
            onClick()
        }
    }

    val cardShape = remember { RoundedCornerShape(12.dp) }

    Card(
        onClick = safeOnClick,
        onLongClick = effectiveLongClick,
        colors = CardDefaults.colors(
            containerColor = TvPalette.SurfaceCard,
            focusedContainerColor = TvPalette.GlassRaised
        ),
        scale = CardDefaults.scale(scale = 1.0f, focusedScale = 1.0f),
        shape = CardDefaults.shape(shape = cardShape),
        border = CardDefaults.border(
            border = Border(
                border = BorderStroke(0.75.dp, Color.White.copy(alpha = 0.08f)),
                shape = cardShape
            ),
            focusedBorder = Border(
                border = BorderStroke(1.5.dp, focusColor),
                shape = cardShape
            )
        ),
        modifier = modifier
            .width(224.dp)
            .height(68.dp)
            .zIndex(if (isFocused) 10f else 0f)
            .onFocusChanged {
                isFocused = it.isFocused
                if (it.isFocused) onFocus()
            }
            .handleTouchClick(onLongClick = effectiveLongClick, onClick = safeOnClick)
            .tvMenuShortcut(onMenu = effectiveLongClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(AbyssSurfaceElevated)
                    .border(0.75.dp, Color.White.copy(alpha = 0.10f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                var isImageError by remember(person.id, person.profileUrl) { mutableStateOf(false) }
                if (!isImageError && !person.profileUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = person.profileUrl,
                        contentDescription = person.name,
                        contentScale = ContentScale.Crop,
                        alignment = Alignment.TopCenter,
                        modifier = Modifier.fillMaxSize(),
                        onError = { isImageError = true }
                    )
                } else {
                    Text(
                        text = extractPersonInitials(person.name),
                        color = TextPrimary.copy(alpha = 0.78f),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Spacer(modifier = Modifier.width(10.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = person.name,
                    color = if (isFocused) TextPrimary else TvPalette.TextSoft,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.adaptiveMarquee(isFocused)
                )
                person.role?.takeIf { it.isNotBlank() }?.let { role ->
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = role,
                        color = TextSecondary,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (person.isFavorite) {
                Spacer(modifier = Modifier.width(6.dp))
                Icon(
                    imageVector = Icons.Rounded.Favorite,
                    contentDescription = stringResource(R.string.common_favorite),
                    tint = focusColor,
                    modifier = Modifier.size(14.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun PersonPortraitFallback(name: String) {
    val fallbackGradient = remember {
        Brush.verticalGradient(
            colors = listOf(
                TvPalette.FallbackGradientTop,
                TvPalette.FallbackGradientBottom
            )
        )
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(fallbackGradient)
            .padding(10.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            val initials = remember(name) { extractPersonInitials(name) }
            if (initials.isNotEmpty()) {
                Text(
                    text = initials,
                    color = Color.White.copy(alpha = 0.65f),
                    fontWeight = FontWeight.Bold,
                    fontSize = 24.sp
                )
                Spacer(modifier = Modifier.height(6.dp))
            } else {
                Icon(
                    imageVector = Icons.Rounded.Person,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.40f),
                    modifier = Modifier.size(30.dp)
                )
                Spacer(modifier = Modifier.height(6.dp))
            }
            Text(
                text = name,
                color = TextPrimary,
                fontWeight = FontWeight.SemiBold,
                fontSize = 11.sp,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                lineHeight = 14.sp
            )
        }
    }
}

internal fun extractPersonInitials(name: String): String {
    val parts = name.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
    if (parts.isEmpty()) return ""
    return when (parts.size) {
        1 -> parts[0].take(2).uppercase()
        else -> "${parts.first().first().uppercaseChar()}${parts.last().first().uppercaseChar()}"
    }
}
