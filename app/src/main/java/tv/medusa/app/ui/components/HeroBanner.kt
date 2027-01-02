package tv.medusa.app.ui.components

import tv.medusa.app.data.local.INDICATOR_THEME_MONOCHROME
import tv.medusa.app.ui.components.cinema.CinemaOrbitDial
import tv.medusa.app.ui.components.cinema.MasterFilmTrigger
import tv.medusa.app.ui.theme.AbyssSurface
import tv.medusa.app.ui.theme.AbyssVoid
import tv.medusa.app.ui.theme.CinematicTypography
import tv.medusa.app.ui.theme.TextPrimary
import tv.medusa.app.ui.theme.TextSecondary
import tv.medusa.app.ui.theme.AmberCinema
import java.util.Locale
import androidx.compose.material.icons.rounded.Star
import tv.medusa.app.ui.theme.LocalIndicatorTheme
import tv.medusa.app.ui.theme.LocalIsMonochromeTheme
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import tv.medusa.app.util.SeasonalAudioManager
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Border
import androidx.tv.material3.Button
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import tv.medusa.app.ui.util.handleTouchClick
import coil.compose.AsyncImage
import tv.medusa.app.R
import tv.medusa.app.data.local.ACCENT_CYAN
import tv.medusa.app.data.local.BUTTON_STYLE_ICONS_ONLY
import tv.medusa.app.data.local.BUTTON_STYLE_TEXT_ONLY
import tv.medusa.app.domain.model.MediaItem
import tv.medusa.app.domain.model.MediaSource
import tv.medusa.app.domain.model.SeasonalEvent
import tv.medusa.app.ui.theme.TvAccent
import tv.medusa.app.ui.theme.TvCornerRadius
import tv.medusa.app.ui.theme.TvPill
import tv.medusa.app.ui.theme.TvRatingBadge
import tv.medusa.app.ui.theme.TvSpacing
import kotlinx.coroutines.delay

private sealed interface HeroSlideState {
    data class Seasonal(val event: SeasonalEvent) : HeroSlideState
    data class Movie(val item: MediaItem) : HeroSlideState
    data object Empty : HeroSlideState
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun HeroBanner(
    item: MediaItem?,
    onPlayClick: (MediaItem) -> Unit,
    onDetailClick: (MediaItem) -> Unit,
    modifier: Modifier = Modifier,
    featuredItems: List<MediaItem> = emptyList(),
    accentColor: String = ACCENT_CYAN,
    buttonStyle: String = BUTTON_STYLE_ICONS_ONLY,
    seasonalEvent: SeasonalEvent? = null,
    onExploreSeasonal: (() -> Unit)? = null,
    onActiveHeroChanged: ((MediaItem) -> Unit)? = null,
    seasonalAudioEnabled: Boolean = true,
    actionFocusRequester: FocusRequester? = null,
    onUpFromHero: (() -> Unit)? = null
) {
    val indicatorTheme = LocalIndicatorTheme.current
    val isMonochrome = LocalIsMonochromeTheme.current ||
            indicatorTheme == INDICATOR_THEME_MONOCHROME

    // 1. Carrusel de destacados con rotación reposada (12s) que se pausa cuando el usuario interactúa.
    // Solo entran títulos con backdrop real y sinopsis real (HeroEligibility).
    val eligibleFeatured = remember(featuredItems) {
        featuredItems.filter { tv.medusa.app.domain.HeroEligibility.isWorthy(it) }.take(6)
    }

    // Un backdrop puede existir como URL y devolver 404: al fallar, la slide sale de la portada.
    var failedBackdrops by remember { mutableStateOf<Set<String>>(emptySet()) }
    val cleanFeatured = remember(eligibleFeatured, failedBackdrops) {
        eligibleFeatured.filterNot { it.backdropUrl in failedBackdrops }
    }
    val previewItem = item?.takeIf {
        tv.medusa.app.domain.HeroEligibility.isWorthy(it) && it.backdropUrl !in failedBackdrops
    }

    var carouselIndex by remember { mutableIntStateOf(0) }
    var isHeroFocused by remember { mutableStateOf(false) }
    val internalActionButtonFocusRequester = remember { FocusRequester() }
    val effectiveActionFocusRequester = actionFocusRequester ?: internalActionButtonFocusRequester

    val hasSeasonalSlide = seasonalEvent != null
    val totalSlides = cleanFeatured.size + (if (hasSeasonalSlide) 1 else 0)

    // WCAG 2.2.2: la rotación automática se detiene en cuanto el usuario enfoca
    // los botones de acción del hero. El foco actúa como pausa explícita.
    LaunchedEffect(previewItem, totalSlides, isHeroFocused, carouselIndex) {
        if (previewItem == null && !isHeroFocused && totalSlides > 1) {
            delay(12000L)
            carouselIndex = (carouselIndex + 1) % totalSlides
        }
    }

    val currentSlideIndex = if (totalSlides > 0) carouselIndex % totalSlides else 0
    val isSeasonalSlide = previewItem == null && hasSeasonalSlide && currentSlideIndex == 0
    val movieSlideIndex = if (hasSeasonalSlide) currentSlideIndex - 1 else currentSlideIndex
    val effectiveItem = previewItem ?: if (!isSeasonalSlide && cleanFeatured.isNotEmpty() && movieSlideIndex in cleanFeatured.indices) cleanFeatured[movieSlideIndex] else null

    // Notificar al contenedor principal para sincronizar el ambient backlight
    LaunchedEffect(effectiveItem?.id) {
        effectiveItem?.let { onActiveHeroChanged?.invoke(it) }
    }

    val currentSlideState: HeroSlideState = when {
        isSeasonalSlide -> HeroSlideState.Seasonal(seasonalEvent!!)
        effectiveItem != null -> HeroSlideState.Movie(effectiveItem)
        else -> HeroSlideState.Empty
    }

    // Sin material completo no hay portada: las filas suben y no se reserva un panel negro.
    if (currentSlideState is HeroSlideState.Empty) return

    LiquidLensBackdropHost(
        modifier = modifier
            .fillMaxWidth()
            .height(430.dp)
            .onFocusChanged { isHeroFocused = it.hasFocus }
            .pointerInput(totalSlides) {
                if (totalSlides > 1) {
                    var dragAccumulator = 0f
                    detectHorizontalDragGestures(
                        onDragStart = { dragAccumulator = 0f },
                        onHorizontalDrag = { _, dragAmount -> dragAccumulator += dragAmount },
                        onDragEnd = {
                            if (dragAccumulator > 50f) {
                                carouselIndex = if (carouselIndex > 0) carouselIndex - 1 else totalSlides - 1
                            } else if (dragAccumulator < -50f) {
                                carouselIndex = (carouselIndex + 1) % totalSlides
                            }
                        }
                    )
                }
            },
        backdrop = {
            // Crossfade cinematográfico de la imagen de fondo con proporción nativa (16:9 sin recortes de cabezas ni bordes)
            Crossfade(
                targetState = currentSlideState,
                animationSpec = tween(durationMillis = 400),
                label = "heroBackdropCrossfade"
            ) { slideState ->
                Box(modifier = Modifier.fillMaxSize()) {
                when (slideState) {
                    is HeroSlideState.Seasonal -> {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .aspectRatio(16f / 9f, matchHeightConstraintsFirst = true)
                                .align(Alignment.CenterEnd)
                                .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                                .drawWithContent {
                                    drawContent()
                                    // Seamless left fade into living ocean backdrop (zero vertical seam)
                                    drawRect(
                                        brush = Brush.horizontalGradient(
                                            0.00f to Color.Transparent,
                                            0.20f to Color.Black.copy(alpha = 0.55f),
                                            0.44f to Color.Black,
                                            1.00f to Color.Black
                                        ),
                                        blendMode = BlendMode.DstIn
                                    )
                                    // Seamless bottom fade into ocean depth below hero
                                    drawRect(
                                        brush = Brush.verticalGradient(
                                            0.00f to Color.Black,
                                            0.68f to Color.Black,
                                            0.90f to Color.Black.copy(alpha = 0.35f),
                                            1.00f to Color.Transparent
                                        ),
                                        blendMode = BlendMode.DstIn
                                    )
                                }
                        ) {
                            Image(
                                painter = painterResource(slideState.event.backdropResId),
                                contentDescription = slideState.event.title,
                                contentScale = ContentScale.Crop,
                                alignment = Alignment.Center,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }
                    is HeroSlideState.Movie -> {
                        val currentItem = slideState.item
                        val backdrop = currentItem.backdropUrl

                        // El pool de la portada garantiza backdrop 16:9 y sinopsis (ver
                        // BillboardPoolBuilder): el hero nunca recorta un póster 2:3 ni rellena
                        // con un fondo inventado. El else es solo una red de seguridad.
                        if (!backdrop.isNullOrBlank()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .aspectRatio(16f / 9f, matchHeightConstraintsFirst = true)
                                    .align(Alignment.CenterEnd)
                                    .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                                    .drawWithContent {
                                        drawContent()
                                        // Seamless left fade into living ocean backdrop (zero vertical seam)
                                        drawRect(
                                            brush = Brush.horizontalGradient(
                                                0.00f to Color.Transparent,
                                                0.20f to Color.Black.copy(alpha = 0.55f),
                                                0.44f to Color.Black,
                                                1.00f to Color.Black
                                            ),
                                            blendMode = BlendMode.DstIn
                                        )
                                        // Seamless bottom fade into ocean depth below hero
                                        drawRect(
                                            brush = Brush.verticalGradient(
                                                0.00f to Color.Black,
                                                0.68f to Color.Black,
                                                0.90f to Color.Black.copy(alpha = 0.35f),
                                                1.00f to Color.Transparent
                                            ),
                                            blendMode = BlendMode.DstIn
                                        )
                                    }
                            ) {
                                AsyncImage(
                                    model = backdrop,
                                    contentDescription = currentItem.title,
                                    contentScale = ContentScale.Crop,
                                    alignment = Alignment.Center,
                                    onError = {
                                        failedBackdrops = failedBackdrops + backdrop
                                    },
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        } else {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(Color.Transparent)
                            )
                        }
                    }
                    HeroSlideState.Empty -> {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color.Transparent)
                        )
                    }
                }
            }
        }

        // Soft translucent left readability veil (no hard edge; neutral dark when classic, pelagic blue in Aqua)
        val isAquaHero = tv.medusa.app.ui.theme.LocalIsAquaTheme.current
        val veilBase = if (isAquaHero) Color(0xFF031220) else AbyssVoid
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .fillMaxWidth(0.62f)
                .background(
                    Brush.horizontalGradient(
                        colorStops = arrayOf(
                            0.00f to veilBase.copy(alpha = if (isAquaHero) 0.72f else 0.90f),
                            0.48f to veilBase.copy(alpha = if (isAquaHero) 0.54f else 0.72f),
                            0.80f to veilBase.copy(alpha = if (isAquaHero) 0.18f else 0.25f),
                            1.00f to Color.Transparent
                        )
                    )
                )
        )
        },
        content = {


        if (currentSlideState !is HeroSlideState.Empty) {
            val isMonochrome = LocalIsMonochromeTheme.current
            val focusColor = if (isMonochrome) TextPrimary else TvAccent.getColor(accentColor)
            val focusContent = if (isMonochrome) tv.medusa.app.ui.theme.TvPalette.FocusInk else TvAccent.getFocusedContentColor(accentColor)

            Column(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(start = TvSpacing.ScreenSafeHorizontal, end = 24.dp, top = 104.dp, bottom = 14.dp)
                    .fillMaxWidth(0.55f)
            ) {

                // Title / ClearLogo
                when (currentSlideState) {
                    is HeroSlideState.Seasonal -> {
                        val event = currentSlideState.event
                        Column {
                            Text(
                                text = stringResource(R.string.seasonal_thematic_collection),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (isMonochrome) tv.medusa.app.ui.theme.TvPalette.TextSecondaryCool else Color(0xFFFDBA74),
                                letterSpacing = 0.2.sp
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = event.title,
                                style = CinematicTypography.HeroDisplay.copy(
                                    fontSize = 30.sp,
                                    lineHeight = 36.sp,
                                    shadow = Shadow(
                                        color = Color(0xCC000000),
                                        blurRadius = 14f,
                                        offset = Offset(0f, 2f)
                                    )
                                ),
                                color = TextPrimary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    is HeroSlideState.Movie -> {
                        val effectiveItem = currentSlideState.item
                        var isLogoLoaded by remember(effectiveItem.id, effectiveItem.logoUrl) { mutableStateOf(false) }

                        if (!effectiveItem.logoUrl.isNullOrBlank()) {
                            Box(
                                modifier = Modifier
                                    .heightIn(max = 64.dp)
                                    .padding(bottom = 6.dp)
                            ) {
                                AsyncImage(
                                    model = effectiveItem.logoUrl,
                                    contentDescription = effectiveItem.title,
                                    contentScale = ContentScale.Fit,
                                    alignment = Alignment.CenterStart,
                                    modifier = Modifier
                                        .heightIn(max = 64.dp)
                                        .widthIn(max = 340.dp),
                                    onSuccess = { isLogoLoaded = true },
                                    onError = { isLogoLoaded = false }
                                )

                                if (!isLogoLoaded) {
                                    Text(
                                        text = effectiveItem.title,
                                        style = CinematicTypography.HeroDisplay.copy(
                                            fontSize = 30.sp,
                                            lineHeight = 36.sp,
                                            shadow = Shadow(
                                                color = Color.Black,
                                                blurRadius = 18f,
                                                offset = Offset(2f, 3f)
                                            )
                                        ),
                                        color = TextPrimary,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        } else {
                            Text(
                                text = effectiveItem.title,
                                style = CinematicTypography.HeroDisplay.copy(
                                    fontSize = 30.sp,
                                    lineHeight = 36.sp,
                                    shadow = Shadow(
                                        color = Color.Black,
                                        blurRadius = 18f,
                                        offset = Offset(2f, 3f)
                                    )
                                ),
                                color = TextPrimary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    HeroSlideState.Empty -> {}
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Metadata or Subtitle
                when (currentSlideState) {
                    is HeroSlideState.Seasonal -> {
                        val event = currentSlideState.event
                        Text(
                            text = event.subtitle,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontSize = 14.sp,
                                lineHeight = 21.sp,
                                letterSpacing = 0.2.sp
                            ),
                            color = tv.medusa.app.ui.theme.TvPalette.TextMuted,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    is HeroSlideState.Movie -> {
                        val effectiveItem = currentSlideState.item
                        // Metadata Row (Typographic hierarchy with clean delimiters, Zero AI box slop)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (effectiveItem.rating != null && effectiveItem.rating > 0f) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Rounded.Star,
                                        contentDescription = null,
                                        tint = AmberCinema,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Spacer(modifier = Modifier.width(3.dp))
                                    Text(
                                        text = String.format(Locale.US, "%.1f", effectiveItem.rating),
                                        color = TextPrimary,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp
                                    )
                                }
                            }

                            if (effectiveItem.year != null) {
                                Text(
                                    text = "${effectiveItem.year}",
                                    color = TextSecondary,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }

                            val isTv = effectiveItem.type.equals("Series", ignoreCase = true) ||
                                    effectiveItem.type.equals("TvProgram", ignoreCase = true) ||
                                    effectiveItem.type.equals("Episode", ignoreCase = true)
                            val typeText = stringResource(if (isTv) R.string.type_series else R.string.type_movie)
                            Text(
                                text = typeText,
                                color = TextSecondary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium
                            )

                            val hasEpisodeProgress = !effectiveItem.isPlayed &&
                                    isTv &&
                                    effectiveItem.playedEpisodes != null &&
                                    effectiveItem.playedEpisodes > 0
                            val hasMovieProgress = !effectiveItem.isPlayed &&
                                    !isTv &&
                                    effectiveItem.playbackPositionTicks > 0

                            if (hasEpisodeProgress) {
                                val progressText = if (effectiveItem.totalEpisodes != null && effectiveItem.totalEpisodes > 0) {
                                    "${effectiveItem.playedEpisodes}/${effectiveItem.totalEpisodes} CAPS"
                                } else {
                                    "${effectiveItem.playedEpisodes} CAPS"
                                }
                                Text(
                                    text = progressText,
                                    color = focusColor,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            } else if (hasMovieProgress) {
                                Text(
                                    text = stringResource(R.string.badge_in_progress),
                                    color = focusColor,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            } else if (effectiveItem.isPlayed) {
                                Text(
                                    text = stringResource(R.string.badge_watched),
                                    color = Color(0xFF34D399),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            } else if (effectiveItem.isFavorite) {
                                Text(
                                    text = stringResource(R.string.badge_favorite),
                                    color = if (isMonochrome) TextPrimary else Color(0xFFFDA4AF),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }

                        // Synopsis
                        if (!effectiveItem.overview.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = effectiveItem.overview,
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontSize = 14.sp,
                                    lineHeight = 22.sp
                                ),
                                color = tv.medusa.app.ui.theme.TvPalette.TextMuted,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                    HeroSlideState.Empty -> {}
                }

                Spacer(modifier = Modifier.height(18.dp))

                val isSeasonalActive = currentSlideState is HeroSlideState.Seasonal
                val showHeroIcons = buttonStyle != BUTTON_STYLE_TEXT_ONLY
                val showHeroText = buttonStyle != BUTTON_STYLE_ICONS_ONLY
                val effectiveShowIcons = if (!showHeroIcons && !showHeroText) true else showHeroIcons
                val iconOnly = effectiveShowIcons && !showHeroText
                val playLabel = if (isSeasonalActive) {
                    stringResource(R.string.seasonal_view_collection)
                } else {
                    stringResource(R.string.detail_play)
                }
                val hasInfoButton = currentSlideState is HeroSlideState.Movie
                val actionIcon = if (isSeasonalActive) Icons.AutoMirrored.Rounded.PlaylistPlay else Icons.Rounded.PlayArrow

                val onPlayAction: () -> Unit = {
                    when (currentSlideState) {
                        is HeroSlideState.Seasonal -> onExploreSeasonal?.invoke()
                        is HeroSlideState.Movie -> onPlayClick(currentSlideState.item)
                        HeroSlideState.Empty -> {}
                    }
                }
                val playKeyMod = Modifier.onPreviewKeyEvent { keyEvent ->
                    if (keyEvent.type == KeyEventType.KeyDown) {
                        if (keyEvent.key == Key.DirectionUp && onUpFromHero != null) {
                            onUpFromHero(); true
                        } else if (keyEvent.key == Key.DirectionLeft && totalSlides > 1) {
                            carouselIndex = if (carouselIndex > 0) carouselIndex - 1 else totalSlides - 1
                            effectiveActionFocusRequester.requestFocus(); true
                        } else if (keyEvent.key == Key.DirectionRight && !hasInfoButton && totalSlides > 1) {
                            carouselIndex = (carouselIndex + 1) % totalSlides
                            effectiveActionFocusRequester.requestFocus(); true
                        } else false
                    } else false
                }
                val detailsKeyMod = Modifier.onPreviewKeyEvent { keyEvent ->
                    if (keyEvent.type == KeyEventType.KeyDown) {
                        if (keyEvent.key == Key.DirectionUp && onUpFromHero != null) {
                            onUpFromHero(); true
                        } else if (keyEvent.key == Key.DirectionRight && totalSlides > 1) {
                            carouselIndex = (carouselIndex + 1) % totalSlides
                            effectiveActionFocusRequester.requestFocus(); true
                        } else false
                    } else false
                }
                val onDetailsAction: () -> Unit = {
                    onDetailClick((currentSlideState as HeroSlideState.Movie).item)
                }

                if (!tv.medusa.app.ui.theme.LocalIsAquaTheme.current) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        MasterFilmTrigger(
                            label = playLabel,
                            technicalSpec = null,
                            icon = actionIcon,
                            focusColor = focusColor,
                            focusContentColor = focusContent,
                            focusRequester = effectiveActionFocusRequester,
                            buttonStyle = buttonStyle,
                            modifier = playKeyMod,
                            onClick = onPlayAction
                        )

                        if (hasInfoButton) {
                            val showDetailsText = buttonStyle != BUTTON_STYLE_ICONS_ONLY
                            if (!showDetailsText) {
                                CinemaOrbitDial(
                                    icon = Icons.Rounded.Info,
                                    contentDescription = stringResource(R.string.common_details),
                                    focusColor = focusColor,
                                    focusContentColor = focusContent,
                                    modifier = detailsKeyMod,
                                    onClick = onDetailsAction
                                )
                            } else {
                                MasterFilmTrigger(
                                    label = stringResource(R.string.common_details),
                                    icon = Icons.Rounded.Info,
                                    focusColor = focusColor,
                                    focusContentColor = focusContent,
                                    buttonStyle = buttonStyle,
                                    modifier = detailsKeyMod,
                                    onClick = onDetailsAction
                                )
                            }
                        }
                    }
                } else LiquidLensBar(
                    contentPadding = PaddingValues(5.dp),
                    horizontalSpacing = 4.dp
                ) {
                    LiquidLensItem(
                        key = "hero_play",
                        activeColor = focusColor,
                        height = 44.dp,
                        width = if (iconOnly) 44.dp else null,
                        contentPadding = if (iconOnly) PaddingValues(0.dp) else PaddingValues(horizontal = 20.dp),
                        modifier = Modifier
                            .focusRequester(effectiveActionFocusRequester)
                            .then(playKeyMod),
                        onClick = onPlayAction
                    ) { tint, focused ->
                        if (effectiveShowIcons) {
                            Icon(
                                imageVector = actionIcon,
                                contentDescription = if (!showHeroText) playLabel else null,
                                tint = tint,
                                modifier = Modifier.size(21.dp)
                            )
                        }
                        if (showHeroText) {
                            if (effectiveShowIcons) Spacer(modifier = Modifier.width(7.dp))
                            Text(
                                text = playLabel,
                                color = tint,
                                fontSize = 13.sp,
                                fontWeight = if (focused) FontWeight.Bold else FontWeight.SemiBold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }

                    if (hasInfoButton) {
                        val detailsLabel = stringResource(R.string.common_details)
                        LiquidLensItem(
                            key = "hero_details",
                            activeColor = focusColor,
                            height = 44.dp,
                            width = if (iconOnly) 44.dp else null,
                            contentPadding = if (iconOnly) PaddingValues(0.dp) else PaddingValues(horizontal = 16.dp),
                            modifier = detailsKeyMod,
                            onClick = onDetailsAction
                        ) { tint, focused ->
                            if (effectiveShowIcons) {
                                Icon(
                                    imageVector = Icons.Rounded.Info,
                                    contentDescription = if (!showHeroText) detailsLabel else null,
                                    tint = tint,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                            if (showHeroText) {
                                if (effectiveShowIcons) Spacer(modifier = Modifier.width(7.dp))
                                Text(
                                    text = detailsLabel,
                                    color = tint,
                                    fontSize = 13.sp,
                                    fontWeight = if (focused) FontWeight.Bold else FontWeight.SemiBold,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }
            }
        }

        // Indicador de posición visual del carrusel (esquina inferior derecha, sin foco ni flechas)
        if (item == null && totalSlides > 1) {
            val focusColor = TvAccent.getColor(accentColor)
            val currentActiveIdx = if (totalSlides > 0) carouselIndex % totalSlides else 0

            Row(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = TvSpacing.ScreenSafeHorizontal, bottom = 24.dp)
                    .background(
                        color = Color(0x66000000),
                        shape = RoundedCornerShape(12.dp)
                    )
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                repeat(totalSlides) { idx ->
                    val isActive = idx == currentActiveIdx
                    val isEventSlide = hasSeasonalSlide && idx == 0
                    val eventAccent = if (isEventSlide) {
                        runCatching { Color(android.graphics.Color.parseColor(seasonalEvent!!.accentHex)) }
                            .getOrDefault(Color(0xFFEA580C))
                    } else {
                        focusColor
                    }
                    val activeColor = if (isMonochrome) TextPrimary else eventAccent
                    val indicatorWidth by animateDpAsState(
                        targetValue = if (isActive) 24.dp else 6.dp,
                        animationSpec = tween(durationMillis = 350),
                        label = "carouselIndicatorWidth"
                    )
                    Box(
                        modifier = Modifier
                            .height(3.dp)
                            .width(indicatorWidth)
                            .clip(RoundedCornerShape(1.5.dp))
                            .background(
                                if (isActive) activeColor else Color(0x40FFFFFF)
                            )
                    )
                }
            }
        }
        } // content
    )
}
