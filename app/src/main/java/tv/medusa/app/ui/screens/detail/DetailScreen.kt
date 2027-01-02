package tv.medusa.app.ui.screens.detail

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.relocation.BringIntoViewResponder
import androidx.compose.foundation.relocation.bringIntoViewResponder
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.geometry.Rect
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.launch
import tv.medusa.app.ui.components.JellyLoadingIndicator
import tv.medusa.app.ui.theme.LocalIsMonochromeTheme
import tv.medusa.app.ui.theme.currentFocusColor
import tv.medusa.app.ui.theme.currentFocusContentColor
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Tv
import java.util.Locale
import tv.medusa.app.ui.theme.AmberCinema
import androidx.compose.foundation.layout.statusBarsPadding
import tv.medusa.app.ui.util.adaptiveMarquee
import tv.medusa.app.ui.util.handleTouchClick
import tv.medusa.app.ui.util.tvMenuShortcut
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import kotlinx.coroutines.delay
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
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
import tv.medusa.app.data.local.BUTTON_STYLE_ICONS_ONLY
import tv.medusa.app.data.local.BUTTON_STYLE_TEXT_ONLY
import tv.medusa.app.domain.model.EpisodeItem
import tv.medusa.app.domain.model.PersonSummary
import tv.medusa.app.domain.model.SeasonItem
import tv.medusa.app.domain.model.SeriesStatusType
import tv.medusa.app.ui.components.EpisodeActionDialog
import tv.medusa.app.ui.components.EpisodeCard
import tv.medusa.app.ui.components.EpisodeVersionsModal
import tv.medusa.app.ui.components.MediaVersionsModal
import tv.medusa.app.ui.components.PersonCastCard
import tv.medusa.app.ui.components.PersonContextMenuDialog
import tv.medusa.app.ui.components.RecommendMediaDialog
import tv.medusa.app.ui.components.SeasonActionDialog
import tv.medusa.app.ui.components.InAppTrailerPlayer
import tv.medusa.app.ui.components.MediaCard
import tv.medusa.app.ui.components.LiquidLensBackdropHost
import tv.medusa.app.ui.components.LiquidLensBar
import tv.medusa.app.ui.components.LiquidLensItem
import tv.medusa.app.ui.components.TvBackButton
import tv.medusa.app.ui.components.cinema.MasterFilmTrigger
import tv.medusa.app.ui.components.cinema.CinemaOrbitDial
import tv.medusa.app.ui.theme.CalmBringIntoViewSpec
import tv.medusa.app.ui.theme.CinematicTypography
import tv.medusa.app.ui.theme.TextPrimary
import tv.medusa.app.ui.theme.TextSecondary
import tv.medusa.app.ui.theme.TvAccent
import tv.medusa.app.ui.theme.TvPill
import tv.medusa.app.ui.theme.TvRatingBadge
import tv.medusa.app.ui.theme.TvSpacing
import tv.medusa.app.util.DeviceUtils
import tv.medusa.app.util.ThemeSongPlayerManager

@OptIn(ExperimentalTvMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun DetailScreen(
    itemId: String,
    onPlay: (String, String?) -> Unit,
    onNavigateToDetail: (String) -> Unit = {},
    onOpenPerson: (String) -> Unit = {},
    onBack: () -> Unit,
    viewModel: DetailViewModel = hiltViewModel()
) {
    var isShowingTrailer by remember { mutableStateOf(false) }
    var showRecommendDialog by remember { mutableStateOf(false) }
    var showVersionsDialog by remember { mutableStateOf(false) }
    var isLaunchingPlayer by remember { mutableStateOf(false) }
    var returnedFromPlayer by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val isMonochromeFlow by viewModel.isMonochrome.collectAsStateWithLifecycle()
    val isMonochrome = LocalIsMonochromeTheme.current || isMonochromeFlow

    val currentThemeSongUrl = (uiState as? DetailUiState.Success)?.themeSongUrl
    val shouldPlayThemeSong = !currentThemeSongUrl.isNullOrBlank() && !isShowingTrailer && !isLaunchingPlayer

    LaunchedEffect(shouldPlayThemeSong, currentThemeSongUrl) {
        if (shouldPlayThemeSong) {
            currentThemeSongUrl?.let { ThemeSongPlayerManager.playThemeSong(context, it) }
        } else {
            ThemeSongPlayerManager.stop()
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            isLaunchingPlayer = false
            ThemeSongPlayerManager.release()
        }
    }

    LaunchedEffect(itemId) {
        viewModel.loadDetail(itemId)
    }

    val playButtonFocusRequester = remember { FocusRequester() }
    val episodeFocusRequester = remember { FocusRequester() }
    val episodesLazyListState = rememberLazyListState()
    var lastPlayedEpisodeId by rememberSaveable { mutableStateOf<String?>(null) }
    var contextMenuEpisode by remember { mutableStateOf<EpisodeItem?>(null) }
    var contextMenuSeason by remember { mutableStateOf<SeasonItem?>(null) }
    var contextMenuPerson by remember { mutableStateOf<PersonSummary?>(null) }
    var hasAnyFocus by remember { mutableStateOf(false) }
    var isPlayButtonAttached by remember { mutableStateOf(false) }

    // Al volver del reproductor la pantalla puede quedar sin foco visible hasta moverse.
    var resumeTick by remember { mutableStateOf(0) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) resumeTick++
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(resumeTick) {
        if (resumeTick > 0 && returnedFromPlayer) {
            returnedFromPlayer = false
            isLaunchingPlayer = false
            viewModel.refreshPlaybackState()
        }
    }

    // No usar todo `uiState` como clave: cada metadato que llega robaba el foco al episodio.
    val episodeSignature = (uiState as? DetailUiState.Success)
        ?.episodes?.joinToString { it.id }?.hashCode() ?: 0
    LaunchedEffect(lastPlayedEpisodeId, episodeSignature, resumeTick, isPlayButtonAttached) {
        if (uiState is DetailUiState.Success) {
            val success = uiState as DetailUiState.Success
            val targetEpisodeIndex = if (lastPlayedEpisodeId != null) {
                success.episodes.indexOfFirst { it.id == lastPlayedEpisodeId }
            } else -1

            if (targetEpisodeIndex >= 0) {
                delay(150)
                runCatching {
                    episodesLazyListState.scrollToItem(targetEpisodeIndex)
                    episodeFocusRequester.requestFocus()
                }
            } else if (!hasAnyFocus && isPlayButtonAttached) {
                delay(60)
                runCatching { playButtonFocusRequester.requestFocus() }
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onFocusChanged { hasAnyFocus = it.hasFocus }
            .background(Color(0xFF06080D))
    ) {
        when (val state = uiState) {
            is DetailUiState.Loading -> {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    JellyLoadingIndicator(
                        size = 84.dp,
                        message = stringResource(R.string.detail_loading),
                        isMonochrome = isMonochrome
                    )
                }
            }

            is DetailUiState.Error -> {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = state.message,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.titleMedium
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        val errFocusColor = currentFocusColor(isMonochrome)
                        val errFocusContent = currentFocusContentColor(isMonochrome)
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Button(
                                onClick = { viewModel.loadDetail(itemId, forceRefresh = true) },
                                colors = ButtonDefaults.colors(
                                    containerColor = tv.medusa.app.ui.theme.TvPalette.GlassRaised,
                                    contentColor = TextPrimary,
                                    focusedContainerColor = errFocusColor,
                                    focusedContentColor = errFocusContent
                                )
                            ) {
                                Text(stringResource(R.string.common_retry), fontWeight = FontWeight.Bold)
                            }
                            Button(
                                onClick = onBack,
                                colors = ButtonDefaults.colors(
                                    containerColor = tv.medusa.app.ui.theme.TvPalette.GlassRaised,
                                    contentColor = TextPrimary,
                                    focusedContainerColor = errFocusColor,
                                    focusedContentColor = errFocusContent
                                )
                            ) {
                                Text(stringResource(R.string.common_back), fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            is DetailUiState.Success -> {
                val entity = state.entity
                val focusColor = if (isMonochrome) TextPrimary else TvAccent.getColor(state.accentColor)
                val focusContent = if (isMonochrome) tv.medusa.app.ui.theme.TvPalette.FocusInk else TvAccent.getFocusedContentColor(state.accentColor)
                val isTv = entity.type.equals("Series", ignoreCase = true) || entity.type.equals("Episode", ignoreCase = true)
                val isTvSeries = entity.type.equals("Series", ignoreCase = true)
                val isEpisode = entity.type.equals("Episode", ignoreCase = true)

                LiquidLensBackdropHost(
                    modifier = Modifier.fillMaxSize(),
                    backdrop = {
                        // Backdrop Image Background
                        if (state.backdropUrl != null) {
                            AsyncImage(
                                model = state.backdropUrl,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else if (state.posterUrl != null) {
                            AsyncImage(
                                model = state.posterUrl,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                alignment = Alignment.CenterEnd,
                                alpha = 0.55f,
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .fillMaxWidth(0.55f)
                                    .align(Alignment.CenterEnd)
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .fillMaxWidth(0.55f)
                                    .align(Alignment.CenterEnd)
                                    .background(
                                        Brush.linearGradient(
                                            listOf(Color.Transparent, Color(0xFF10162A), Color(0xFF0A0F1D))
                                        )
                                    )
                            ) {
                                Box(
                                    modifier = Modifier
                                        .matchParentSize()
                                        .background(
                                            Brush.radialGradient(
                                                listOf(Color(0x380B5EFF), Color.Transparent)
                                            )
                                        )
                                )
                            }
                        }

                        // Gradient Overlays (pelagic ocean in Aqua, neutral dark OLED otherwise)
                        val isAquaOverlay = tv.medusa.app.ui.theme.LocalIsAquaTheme.current
                        val scrimColor = if (isAquaOverlay) Color(0xFF031220) else Color(0xFF06080D)
                        val bottomColor = if (isAquaOverlay) Color(0xFA020913) else Color(0xFF06080D)
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.horizontalGradient(
                                        colors = listOf(
                                            scrimColor.copy(alpha = if (isAquaOverlay) 0.94f else 0.96f),
                                            scrimColor.copy(alpha = if (isAquaOverlay) 0.80f else 0.85f),
                                            scrimColor.copy(alpha = 0.48f),
                                            Color.Transparent
                                        ),
                                        startX = 0f,
                                        endX = 1400f
                                    )
                                )
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        colors = listOf(
                                            Color.Transparent,
                                            scrimColor.copy(alpha = 0.34f),
                                            bottomColor
                                        )
                                    )
                                )
                        )
                        tv.medusa.app.ui.components.MedusaWaterAtmosphere(
                            intensity = 0.80f,
                            showBubbles = true,
                            showBaseGradient = false
                        )
                    }
                ) {

                val context = LocalContext.current
                val isTouchDevice = remember(context) { DeviceUtils.isTouchDevice(context) }
                val detailListState = rememberLazyListState()
                val coroutineScope = rememberCoroutineScope()
                var wasHeroFocused by remember { mutableStateOf(false) }
                val sNum = entity.seasonNumber ?: 1
                val eNum = entity.episodeNumber ?: 1
                val sName = entity.seriesName ?: ""

                @OptIn(ExperimentalFoundationApi::class)
                val heroBringIntoViewResponder = remember(detailListState) {
                    object : BringIntoViewResponder {
                        override fun calculateRectForParent(localRect: Rect): Rect = Rect.Zero
                        override suspend fun bringChildIntoView(localRect: () -> Rect?) {
                            if (detailListState.firstVisibleItemIndex > 0 || detailListState.firstVisibleItemScrollOffset > 0) {
                                detailListState.scrollToItem(0, 0)
                            }
                        }
                    }
                }

                CompositionLocalProvider(LocalBringIntoViewSpec provides CalmBringIntoViewSpec) {
                LazyColumn(
                    state = detailListState,
                    contentPadding = PaddingValues(top = 40.dp, bottom = 64.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    // Hero Section: Poster + Metadata + Action Buttons + Synopsis
                    item(key = "detail_hero", contentType = "detail_hero") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .bringIntoViewResponder(heroBringIntoViewResponder)
                            .onFocusChanged { focusState ->
                                val enteringFromBelow = focusState.hasFocus && !wasHeroFocused
                                wasHeroFocused = focusState.hasFocus
                                if (enteringFromBelow &&
                                    (detailListState.firstVisibleItemIndex > 0 || detailListState.firstVisibleItemScrollOffset > 0)
                                ) {
                                    coroutineScope.launch {
                                        detailListState.animateScrollToItem(0, 0)
                                    }
                                }
                            }
                            .padding(horizontal = TvSpacing.ScreenSafeHorizontal),
                        verticalAlignment = Alignment.Top
                    ) {
                        // Poster Card
                        if (state.posterUrl != null) {
                            Box(
                                modifier = Modifier
                                    .width(210.dp)
                                    .aspectRatio(2f / 3f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Color(0xFF141B26))
                            ) {
                                AsyncImage(
                                    model = state.posterUrl,
                                    contentDescription = entity.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                            Spacer(modifier = Modifier.width(36.dp))
                        }

                        Column(
                            modifier = if (state.posterUrl != null) Modifier.weight(1f) else Modifier.fillMaxWidth()
                        ) {

                            if (isEpisode && sName.isNotBlank()) {
                                Text(
                                    text = sName,
                                    color = if (isMonochrome) TextPrimary else focusColor,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.2.sp
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                            }

                            // ClearLogo transparent vector with high-contrast typography fallback
                            var isLogoLoaded by remember(entity.id) { mutableStateOf(false) }

                            if (!state.logoUrl.isNullOrBlank()) {
                                AsyncImage(
                                    model = state.logoUrl,
                                    contentDescription = entity.title,
                                    contentScale = ContentScale.Fit,
                                    alignment = Alignment.CenterStart,
                                    modifier = Modifier
                                        .heightIn(max = 75.dp)
                                        .widthIn(max = 380.dp)
                                        .graphicsLayer { alpha = if (isLogoLoaded) 1f else 0f },
                                    onSuccess = { isLogoLoaded = true },
                                    onError = { isLogoLoaded = false }
                                )
                            }

                            if (state.logoUrl.isNullOrBlank() || !isLogoLoaded) {
                                Text(
                                    text = entity.title,
                                    style = CinematicTypography.HeroDisplay,
                                    color = TextPrimary,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.adaptiveMarquee(
                                        enabled = true,
                                        initialDelayMillis = 1500,
                                        repeatDelayMillis = 2000
                                    )
                                )
                            }

                            if (isEpisode) {
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = stringResource(R.string.detail_season_episode, sNum, eNum),
                                    color = TextSecondary,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    letterSpacing = 0.5.sp
                                )
                            }

                            Spacer(modifier = Modifier.height(14.dp))

                            // Línea de metadatos cinematográficos limpia (Zero AI box slop)
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                // 1. Puntuación / Rating
                                if (entity.communityRating != null && entity.communityRating > 0f) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = Icons.Rounded.Star,
                                            contentDescription = null,
                                            tint = AmberCinema,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = String.format(Locale.US, "%.1f", entity.communityRating),
                                            color = TextPrimary,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 13.sp
                                        )
                                    }
                                }

                                // 2. Año de producción
                                if (entity.productionYear != null) {
                                    Text(
                                        text = "${entity.productionYear}",
                                        color = TextSecondary,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                }

                                // 3. Tipo (Película / Serie / Episodio)
                                val typeLabel = when {
                                    state.isCollection -> stringResource(R.string.detail_collection)
                                    isEpisode -> stringResource(R.string.detail_type_episode, sNum, eNum)
                                    isTvSeries -> stringResource(R.string.detail_type_series)
                                    else -> stringResource(R.string.detail_type_movie)
                                }
                                Text(
                                    text = typeLabel,
                                    color = TextSecondary,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium
                                )

                                // 4. Calificación por edad (OfficialRating: PG-13, 16+, R, etc.)
                                if (!entity.officialRating.isNullOrBlank()) {
                                    Box(
                                        modifier = Modifier
                                            .border(0.8.dp, TextSecondary.copy(alpha = 0.45f), RoundedCornerShape(3.dp))
                                            .padding(horizontal = 5.dp, vertical = 1.dp)
                                    ) {
                                        Text(
                                            text = entity.officialRating,
                                            color = TextSecondary,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            letterSpacing = 0.5.sp
                                        )
                                    }
                                }

                                // 5. Estado de serie (si aplica)
                                if (state.seriesStatus != null && state.seriesStatus.type != SeriesStatusType.UNKNOWN) {
                                    val statusLabel = when (state.seriesStatus.type) {
                                        SeriesStatusType.CANCELED -> stringResource(R.string.series_status_canceled)
                                        SeriesStatusType.ENDED -> stringResource(R.string.series_status_ended)
                                        SeriesStatusType.CONTINUING -> stringResource(R.string.series_status_continuing)
                                        SeriesStatusType.UNKNOWN -> ""
                                    }
                                    if (statusLabel.isNotBlank()) {
                                        Text(
                                            text = statusLabel,
                                            color = if (state.seriesStatus.type == SeriesStatusType.CONTINUING) Color(0xFF34D399) else TextSecondary,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Medium
                                        )
                                    }
                                }

                                // 6. Progreso / Visto
                                val totalEps = entity.totalItemCount
                                val unplayedEps = entity.unplayedItemCount
                                val playedEps = state.playedEpisodes ?: if (totalEps != null && unplayedEps != null) (totalEps - unplayedEps).coerceAtLeast(0) else 0
                                val isSeriesFinished = if (isTvSeries && unplayedEps != null) unplayedEps == 0 && (totalEps ?: 0) > 0 else entity.isPlayed
                                val hasSeriesProgress = !isSeriesFinished && isTvSeries && totalEps != null && totalEps > 0 && playedEps > 0
                                val hasItemProgress = !isTvSeries && entity.playbackPositionTicks > 0 && !entity.isPlayed

                                if (hasSeriesProgress) {
                                    Text(
                                        text = stringResource(R.string.detail_progress, playedEps, totalEps ?: 0),
                                        color = focusColor,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                } else if (hasItemProgress) {
                                    Text(
                                        text = stringResource(R.string.badge_in_progress),
                                        color = focusColor,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                } else if (isSeriesFinished || state.isPlayed) {
                                    Text(
                                        text = stringResource(R.string.badge_watched),
                                        color = Color(0xFF34D399),
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }

                            // Géneros cinematográficos en línea tipográfica limpia (sin cajas)
                            val genreList = entity.genres
                                ?.split(",", ";")
                                ?.map { it.trim() }
                                ?.filter { it.isNotBlank() }
                                ?: emptyList()

                            if (genreList.isNotEmpty()) {
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = genreList.joinToString("     "),
                                    color = TextSecondary.copy(alpha = 0.85f),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Normal,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            Spacer(modifier = Modifier.height(16.dp))

                            // Action Buttons Row (Adapts dynamically to buttonStyle: ICONS_ONLY / TEXT_ONLY / ICONS_AND_TEXT)
                            run {
                                val playTargetId = when {
                                    state.isCollection && state.collectionItems.isNotEmpty() -> state.collectionItems.first().id
                                    isTvSeries && state.nextUpEpisode != null -> state.nextUpEpisode.id
                                    isTvSeries && state.episodes.isNotEmpty() -> state.episodes.first().id
                                    else -> entity.id
                                }
                                val isResume = (state.nextUpEpisode != null && (state.nextUpEpisode.isPlayed || state.nextUpEpisode.playbackPositionTicks > 0)) ||
                                        (!isTvSeries && entity.playbackPositionTicks > 0)
                                val playLabel = when {
                                    state.isCollection -> if (state.collectionItems.isNotEmpty()) stringResource(R.string.detail_play_collection) else stringResource(R.string.detail_play)
                                    isTvSeries && state.nextUpEpisode != null && isResume -> stringResource(R.string.detail_resume_episode, state.nextUpEpisode.displayCode)
                                    isTvSeries && state.nextUpEpisode != null -> stringResource(R.string.detail_play_episode, state.nextUpEpisode.displayCode)
                                    isTvSeries && state.episodes.isNotEmpty() -> stringResource(R.string.detail_play_first_episode)
                                    isTvSeries -> stringResource(R.string.detail_play)
                                    !isTvSeries && entity.playbackPositionTicks > 0 -> stringResource(R.string.detail_continue)
                                    else -> stringResource(R.string.detail_play)
                                }
                                val playIcon = Icons.Rounded.PlayArrow

                                val showActionIcons = state.buttonStyle != BUTTON_STYLE_TEXT_ONLY
                                val showActionText = state.buttonStyle != BUTTON_STYLE_ICONS_ONLY
                                val effectiveShowIcons = if (!showActionIcons && !showActionText) true else showActionIcons
                                val iconOnly = effectiveShowIcons && !showActionText
                                val canPlaySeries = !isTvSeries || state.episodes.isNotEmpty()

                                // Single source of truth for Detail hero actions.
                                // Add, remove, or reorder an action ONCE here and all 4 themes stay in sync.
                                val onPlayAction: () -> Unit = {
                                    if (!canPlaySeries) {
                                        Toast.makeText(
                                            context,
                                            context.getString(R.string.detail_no_episodes),
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    } else {
                                        isLaunchingPlayer = true
                                        returnedFromPlayer = true
                                        if (isTvSeries && state.nextUpEpisode != null) {
                                            lastPlayedEpisodeId = state.nextUpEpisode.id
                                        }
                                        val versionForPlay = if (isTvSeries) {
                                            state.selectedEpisodeVersions[playTargetId]
                                        } else {
                                            state.selectedVersionId
                                        }
                                        onPlay(playTargetId, versionForPlay)
                                    }
                                }
                                val secondaryActions = buildList {
                                    if (isEpisode && !entity.seriesId.isNullOrBlank()) {
                                        val goToSeriesLabel = if (sName.isNotBlank()) {
                                            stringResource(R.string.detail_go_to_series_name, sName)
                                        } else {
                                            stringResource(R.string.detail_go_to_series)
                                        }
                                        add(
                                            DetailActionSpec(
                                                key = "series",
                                                label = goToSeriesLabel,
                                                icon = Icons.Rounded.Tv,
                                                isActive = false,
                                                classicColor = focusColor,
                                                aquaActiveColor = focusColor,
                                                onClick = { onNavigateToDetail(entity.seriesId) }
                                            )
                                        )
                                    }
                                    add(
                                        DetailActionSpec(
                                            key = "fav",
                                            label = if (state.isFavorite) stringResource(R.string.detail_in_favorites) else stringResource(R.string.detail_add_favorites),
                                            icon = if (state.isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                            isActive = state.isFavorite,
                                            classicColor = focusColor,
                                            aquaActiveColor = AmberCinema,
                                            onClick = { viewModel.toggleFavorite() }
                                        )
                                    )
                                    if (state.trailerUrl != null) {
                                        add(
                                            DetailActionSpec(
                                                key = "trailer",
                                                label = stringResource(R.string.detail_watch_trailer),
                                                icon = Icons.Rounded.Movie,
                                                isActive = false,
                                                classicColor = focusColor,
                                                aquaActiveColor = focusColor,
                                                onClick = { isShowingTrailer = true }
                                            )
                                        )
                                    }
                                    val watchedLabel = when {
                                        isTvSeries && state.isPlayed -> stringResource(R.string.detail_series_watched)
                                        isTvSeries -> stringResource(R.string.detail_mark_series_watched)
                                        state.isPlayed -> stringResource(R.string.detail_watched)
                                        else -> stringResource(R.string.detail_mark_watched)
                                    }
                                    add(
                                        DetailActionSpec(
                                            key = "watched",
                                            label = watchedLabel,
                                            icon = if (state.isPlayed) Icons.Rounded.CheckCircle else Icons.Rounded.Check,
                                            isActive = state.isPlayed,
                                            classicColor = focusColor,
                                            aquaActiveColor = tv.medusa.app.ui.theme.GoldNitrate,
                                            onClick = { viewModel.togglePlayed() }
                                        )
                                    )
                                    if (state.canRecommend) {
                                        add(
                                            DetailActionSpec(
                                                key = "recommend",
                                                label = stringResource(R.string.detail_recommend),
                                                icon = Icons.AutoMirrored.Rounded.Send,
                                                isActive = false,
                                                classicColor = focusColor,
                                                aquaActiveColor = focusColor,
                                                onClick = { showRecommendDialog = true }
                                            )
                                        )
                                    }
                                    if (!isTvSeries && state.availableVersions.size > 1) {
                                        val hasCustomVersion = !state.selectedVersionId.isNullOrBlank() &&
                                            state.selectedVersionId != state.recommendedVersionId
                                        add(
                                            DetailActionSpec(
                                                key = "versions",
                                                label = stringResource(R.string.detail_episode_versions_short),
                                                icon = Icons.Rounded.Layers,
                                                isActive = hasCustomVersion,
                                                classicColor = focusColor,
                                                aquaActiveColor = focusColor,
                                                onClick = { showVersionsDialog = true }
                                            )
                                        )
                                    }
                                }

                                if (!tv.medusa.app.ui.theme.LocalIsAquaTheme.current) {
                                    // Exact classic FlowRow + tvMenuShortcut from origin/main
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        verticalArrangement = Arrangement.spacedBy(10.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        MasterFilmTrigger(
                                            label = playLabel,
                                            technicalSpec = null,
                                            icon = playIcon,
                                            focusColor = focusColor,
                                            focusContentColor = focusContent,
                                            focusRequester = playButtonFocusRequester,
                                            buttonStyle = state.buttonStyle,
                                            modifier = Modifier
                                                .onGloballyPositioned { isPlayButtonAttached = true }
                                                .tvMenuShortcut(
                                                    enabled = !isTvSeries && state.availableVersions.size > 1,
                                                    onMenu = { showVersionsDialog = true }
                                                ),
                                            onClick = onPlayAction
                                        )
                                        secondaryActions.forEach { action ->
                                            DetailHeroSecondaryAction(
                                                label = action.label,
                                                icon = action.icon,
                                                buttonStyle = state.buttonStyle,
                                                isActive = action.isActive,
                                                focusColor = action.classicColor,
                                                focusContentColor = focusContent,
                                                onClick = action.onClick
                                            )
                                        }
                                    }
                                } else {
                                    LiquidLensBar(
                                        contentPadding = PaddingValues(5.dp),
                                        horizontalSpacing = 4.dp
                                    ) {
                                        LiquidLensItem(
                                            key = "play",
                                            activeColor = focusColor,
                                            height = 44.dp,
                                            width = if (iconOnly) 44.dp else null,
                                            contentPadding = if (iconOnly) PaddingValues(0.dp) else PaddingValues(horizontal = 18.dp),
                                            modifier = Modifier
                                                .focusRequester(playButtonFocusRequester)
                                                .onGloballyPositioned { isPlayButtonAttached = true }
                                                .tvMenuShortcut(
                                                    enabled = !isTvSeries && state.availableVersions.size > 1,
                                                    onMenu = { showVersionsDialog = true }
                                                ),
                                            onClick = onPlayAction
                                        ) { tint, focused ->
                                            if (effectiveShowIcons) {
                                                Icon(
                                                    imageVector = playIcon,
                                                    contentDescription = if (!showActionText) playLabel else null,
                                                    tint = tint,
                                                    modifier = Modifier.size(21.dp)
                                                )
                                            }
                                            if (showActionText) {
                                                if (effectiveShowIcons) Spacer(modifier = Modifier.width(7.dp))
                                                Text(
                                                    text = playLabel,
                                                    color = tint,
                                                    fontSize = 13.sp,
                                                    fontWeight = if (focused) FontWeight.Bold else FontWeight.SemiBold,
                                                    maxLines = 1,
                                                    softWrap = false,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                        secondaryActions.forEach { action ->
                                            DetailLensAction(
                                                key = action.key,
                                                label = action.label,
                                                icon = action.icon,
                                                showIcon = effectiveShowIcons,
                                                showText = showActionText,
                                                isActive = action.isActive,
                                                activeColor = action.aquaActiveColor,
                                                onClick = action.onClick
                                            )
                                        }
                                    }
                                }
                            }

                            // Overview Synopsis - Clean editorial typography (Zero SaaS box slop)
                            // Los placeholders antiguos del enriquecedor no son sinopsis: se
                            // muestran como "sin sinopsis" en lugar de repetir el relleno.
                            val overviewText = entity.overview?.trim()?.takeIf {
                                it.isNotBlank() &&
                                    !it.startsWith("Sin descripción disponible", ignoreCase = true) &&
                                    !it.startsWith("No description available", ignoreCase = true)
                            }
                            if (!overviewText.isNullOrBlank()) {
                                Spacer(modifier = Modifier.height(18.dp))
                                tv.medusa.app.ui.components.AutoScrollingSynopsis(
                                    text = overviewText,
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        lineHeight = 24.sp
                                    ),
                                    color = tv.medusa.app.ui.theme.TvPalette.TextMuted,
                                    maxHeight = 120.dp
                                )
                            }
                        }
                    }
                    }

                    // Seasons and Episodes Section for Series or Episodes with Series parent
                    if ((isTvSeries || isEpisode) && state.seasons.isNotEmpty()) {
                        if (state.seasons.size > 1) {
                            item(key = "detail_seasons", contentType = "detail_seasons") {
                                Column {
                                    Spacer(modifier = Modifier.height(36.dp))
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(horizontal = TvSpacing.ScreenSafeHorizontal)
                                    ) {
                                        Text(
                                            text = stringResource(R.string.detail_seasons),
                                            style = CinematicTypography.SectionTitle,
                                            color = TextPrimary
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(12.dp))
                                    LazyRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        contentPadding = PaddingValues(horizontal = TvSpacing.ScreenSafeHorizontal, vertical = 6.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        items(
                                            items = state.seasons,
                                            key = { it.id },
                                            contentType = { "season_chip" }
                                        ) { season ->
                                            val isSelected = season.id == state.selectedSeasonId
                                            Button(
                                                onClick = { viewModel.selectSeason(season.id) },
                                                onLongClick = { contextMenuSeason = season },
                                                modifier = Modifier
                                                    .height(tv.medusa.app.ui.theme.TvChipDefaults.Height)
                                                    .handleTouchClick(
                                                        onLongClick = { contextMenuSeason = season },
                                                        onClick = { viewModel.selectSeason(season.id) }
                                                    )
                                                    .tvMenuShortcut(onMenu = { contextMenuSeason = season }),
                                                scale = tv.medusa.app.ui.theme.TvChipDefaults.buttonScale(),
                                                contentPadding = tv.medusa.app.ui.theme.TvChipDefaults.ContentPadding,
                                                colors = tv.medusa.app.ui.theme.TvChipDefaults.buttonColors(
                                                    isSelected = isSelected,
                                                    isMonochrome = isMonochrome,
                                                    focusColor = focusColor,
                                                    focusContent = focusContent
                                                ),
                                                border = tv.medusa.app.ui.theme.TvChipDefaults.buttonBorder(),
                                                shape = ButtonDefaults.shape(shape = tv.medusa.app.ui.theme.TvChipDefaults.Shape)
                                            ) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                ) {
                                                    if (season.isPlayed) {
                                                        Icon(
                                                            imageVector = Icons.Rounded.Check,
                                                            contentDescription = null,
                                                            modifier = Modifier.size(14.dp)
                                                        )
                                                    }
                                                    Text(
                                                        text = season.name,
                                                        style = tv.medusa.app.ui.theme.TvChipDefaults.textStyle,
                                                        maxLines = 1,
                                                        softWrap = false
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        item(key = "detail_episodes", contentType = "detail_episodes") {
                            Column {
                                Spacer(modifier = Modifier.height(32.dp))
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = TvSpacing.ScreenSafeHorizontal)
                                ) {
                                    Text(
                                        text = stringResource(R.string.detail_episodes_title),
                                        style = CinematicTypography.SectionTitle,
                                        color = TextPrimary
                                    )
                                }
                                Spacer(modifier = Modifier.height(12.dp))

                                if (state.isLoadingEpisodes) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(120.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = stringResource(R.string.detail_loading_episodes),
                                            color = tv.medusa.app.ui.theme.TvPalette.TextSecondaryCool,
                                            fontSize = 13.sp
                                        )
                                    }
                                } else if (state.episodes.isEmpty()) {
                                    Text(
                                        text = stringResource(R.string.detail_no_episodes),
                                        color = tv.medusa.app.ui.theme.TvPalette.Placeholder,
                                        fontSize = 13.sp,
                                        modifier = Modifier.padding(horizontal = TvSpacing.ScreenSafeHorizontal)
                                    )
                                } else {
                                    LazyRow(
                                        state = episodesLazyListState,
                                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                                        contentPadding = PaddingValues(
                                            start = TvSpacing.ScreenSafeHorizontal,
                                            end = TvSpacing.ScreenSafeHorizontal,
                                            top = 16.dp,
                                            bottom = 24.dp
                                        ),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        items(
                                            items = state.episodes,
                                            key = { it.id },
                                            contentType = { "episode_card" }
                                        ) { episode ->
                                            val isTarget = episode.id == lastPlayedEpisodeId
                                            EpisodeCard(
                                                episode = episode,
                                                onClick = { contextMenuEpisode = episode },
                                                onLongClick = { contextMenuEpisode = episode },
                                                accentColor = state.accentColor,
                                                modifier = if (isTarget) Modifier.focusRequester(episodeFocusRequester) else Modifier
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Collection Titles Section for Collections / BoxSets (Full-Width TV Carousel)
                    if (state.collectionItems.isNotEmpty()) {
                        item(key = "detail_collection", contentType = "detail_collection") {
                            Column {
                                Spacer(modifier = Modifier.height(36.dp))
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = TvSpacing.ScreenSafeHorizontal)
                                ) {
                                    Text(
                                        text = stringResource(R.string.detail_collection_titles, state.collectionItems.size),
                                        style = CinematicTypography.SectionTitle,
                                        color = TextPrimary
                                    )
                                }
                                Spacer(modifier = Modifier.height(12.dp))
                                LazyRow(
                                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                                    contentPadding = PaddingValues(
                                        start = TvSpacing.ScreenSafeHorizontal,
                                        end = TvSpacing.ScreenSafeHorizontal,
                                        top = 18.dp,
                                        bottom = 24.dp
                                    ),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    items(
                                        items = state.collectionItems,
                                        key = { it.id },
                                        contentType = { "media_card" }
                                    ) { item ->
                                        MediaCard(
                                            item = item,
                                            onClick = {
                                                onNavigateToDetail(item.id)
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Reparto y dirección (entre episodios/colección y las recomendaciones)
                    if (state.credits.isNotEmpty()) {
                        item(key = "detail_credits", contentType = "detail_credits") {
                            Column {
                                Spacer(modifier = Modifier.height(32.dp))
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = TvSpacing.ScreenSafeHorizontal)
                                ) {
                                    Text(
                                        text = stringResource(R.string.detail_cast_and_crew),
                                        style = CinematicTypography.SectionTitle,
                                        color = TextPrimary
                                    )
                                }
                                Spacer(modifier = Modifier.height(10.dp))
                                LazyRow(
                                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                                    contentPadding = PaddingValues(
                                        start = TvSpacing.ScreenSafeHorizontal,
                                        end = TvSpacing.ScreenSafeHorizontal,
                                        top = 8.dp,
                                        bottom = 16.dp
                                    ),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    items(
                                        items = state.credits,
                                        key = { "credit_${it.id}" },
                                        contentType = { "person_cast_card" }
                                    ) { person ->
                                        PersonCastCard(
                                            person = person,
                                            onClick = {
                                                viewModel.rememberPersonHint(person)
                                                onOpenPerson(person.id)
                                            },
                                            onLongClick = { contextMenuPerson = person }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Discrete Recommendations Section (Full-Width TV Carousels with anti-collision spacing)
                    if (state.similarItems.isNotEmpty() || (state.genreItems.isNotEmpty() && !state.genreName.isNullOrBlank())) {
                        item(key = "detail_rec_divider", contentType = "detail_divider") {
                            Column {
                                Spacer(modifier = Modifier.height(40.dp))
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = TvSpacing.ScreenSafeHorizontal)
                                        .height(1.dp)
                                        .background(tv.medusa.app.ui.theme.TvPalette.GlassIdle)
                                )
                                Spacer(modifier = Modifier.height(28.dp))
                            }
                        }

                        if (state.similarItems.isNotEmpty()) {
                            item(key = "detail_similar", contentType = "detail_similar") {
                                Column {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(horizontal = TvSpacing.ScreenSafeHorizontal)
                                    ) {
                                        Text(
                                            text = stringResource(R.string.detail_similar_titles),
                                            style = CinematicTypography.SectionTitle,
                                            color = TextPrimary
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(12.dp))
                                    LazyRow(
                                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                                        contentPadding = PaddingValues(
                                            start = TvSpacing.ScreenSafeHorizontal,
                                            end = TvSpacing.ScreenSafeHorizontal,
                                            top = 18.dp,
                                            bottom = 24.dp
                                        ),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        items(
                                            items = state.similarItems,
                                            key = { it.id },
                                            contentType = { "media_card" }
                                        ) { item ->
                                            MediaCard(
                                                item = item,
                                                onClick = {
                                                    onNavigateToDetail(item.id)
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        if (state.genreItems.isNotEmpty() && !state.genreName.isNullOrBlank()) {
                            item(key = "detail_genre", contentType = "detail_genre") {
                                Column {
                                    Spacer(modifier = Modifier.height(36.dp))
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(horizontal = TvSpacing.ScreenSafeHorizontal)
                                    ) {
                                        Text(
                                            text = stringResource(R.string.detail_more_from_genre, state.genreName!!.uppercase()),
                                            style = CinematicTypography.SectionTitle,
                                            color = TextPrimary
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(12.dp))
                                    LazyRow(
                                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                                        contentPadding = PaddingValues(
                                            start = TvSpacing.ScreenSafeHorizontal,
                                            end = TvSpacing.ScreenSafeHorizontal,
                                            top = 18.dp,
                                            bottom = 24.dp
                                        ),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        items(
                                            items = state.genreItems,
                                            key = { it.id },
                                            contentType = { "media_card" }
                                        ) { item ->
                                            MediaCard(
                                                item = item,
                                                onClick = {
                                                    onNavigateToDetail(item.id)
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                }

                // Top scrim gradient para máxima legibilidad de botón volver y status bar
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(90.dp)
                        .align(Alignment.TopCenter)
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color(0xD906080D),
                                    Color(0x6006080D),
                                    Color.Transparent
                                )
                            )
                        )
                )

                // Botón Volver táctil ultra-elegante (solo en tablets / pantallas táctiles; en TV se usa la tecla BACK física)
                if (isTouchDevice) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .statusBarsPadding()
                            .padding(start = 28.dp, top = 22.dp)
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(Color(0x40000000))
                            .focusProperties { canFocus = false }
                            .handleTouchClick { onBack() },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.common_back),
                            tint = TextPrimary.copy(alpha = 0.90f),
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }

                if (isShowingTrailer && state.trailerUrl != null) {
                    InAppTrailerPlayer(
                        trailerUrl = state.trailerUrl,
                        onClose = { isShowingTrailer = false }
                    )
                }

                if (showRecommendDialog && state.canRecommend) {
                    RecommendMediaDialog(
                        itemId = entity.id,
                        itemTitle = entity.title,
                        accentColorKey = state.accentColor,
                        isMonochrome = isMonochrome,
                        onLoadTargets = { viewModel.loadRecommendationTargets() },
                        onSendRecommendation = { toUserIds, note ->
                            viewModel.sendRecommendation(entity.id, toUserIds, note)
                        },
                        onDismiss = { showRecommendDialog = false },
                        backdropUrl = state.backdropUrl,
                        posterUrl = state.posterUrl,
                        overview = entity.overview
                    )
                }

                if (showVersionsDialog && !isTvSeries && state.availableVersions.size > 1) {
                    MediaVersionsModal(
                        versions = state.classifiedVersions,
                        selectedVersionId = state.selectedVersionId ?: state.recommendedVersionId,
                        focusColor = focusColor,
                        focusContent = focusContent,
                        onSelectVersion = { mediaSourceId ->
                            viewModel.selectVersion(mediaSourceId)
                            showVersionsDialog = false
                        },
                        onClose = { showVersionsDialog = false },
                        title = entity.title,
                        backdropUrl = state.backdropUrl,
                        overview = entity.overview
                    )
                }

                contextMenuPerson?.let { person ->
                    val latestPerson = state.credits.firstOrNull { it.id == person.id } ?: person
                    PersonContextMenuDialog(
                        person = latestPerson,
                        accentColorKey = state.accentColor,
                        isMonochrome = isMonochrome,
                        onOpenDetail = { p ->
                            contextMenuPerson = null
                            viewModel.rememberPersonHint(p)
                            onOpenPerson(p.id)
                        },
                        onToggleFavorite = { p ->
                            contextMenuPerson = null
                            viewModel.togglePersonFavorite(p)
                        },
                        onDismiss = { contextMenuPerson = null }
                    )
                }

                contextMenuSeason?.let { season ->
                    val latestSeason = state.seasons.firstOrNull { it.id == season.id } ?: season
                    SeasonActionDialog(
                        season = latestSeason,
                        isCurrentSeason = latestSeason.id == state.selectedSeasonId,
                        focusColor = focusColor,
                        focusContent = focusContent,
                        onTogglePlayed = { viewModel.toggleSeasonPlayed(latestSeason.id) },
                        onSelectSeason = { viewModel.selectSeason(latestSeason.id) },
                        onDismiss = { contextMenuSeason = null },
                        backdropUrl = state.backdropUrl
                    )
                }

                contextMenuEpisode?.let { ep ->
                    val currentIdx = state.episodes.indexOfFirst { it.id == ep.id }
                    val latestEp = if (currentIdx >= 0) state.episodes[currentIdx] else ep
                    EpisodeActionDialog(
                        episode = latestEp,
                        focusColor = focusColor,
                        focusContent = focusContent,
                        onPlay = {
                            isLaunchingPlayer = true
                            returnedFromPlayer = true
                            lastPlayedEpisodeId = latestEp.id
                            onPlay(latestEp.id, state.selectedEpisodeVersions[latestEp.id])
                        },
                        onPlayFromBeginning = {
                            viewModel.clearEpisodeProgress(latestEp)
                            isLaunchingPlayer = true
                            returnedFromPlayer = true
                            lastPlayedEpisodeId = latestEp.id
                            onPlay(latestEp.id, state.selectedEpisodeVersions[latestEp.id])
                        },
                        onChooseVersion = { viewModel.openEpisodeVersions(latestEp) },
                        onTogglePlayed = { viewModel.toggleEpisodePlayed(latestEp) },
                        onResetProgress = { viewModel.clearEpisodeProgress(latestEp) },
                        onOpenDetail = { onNavigateToDetail(latestEp.id) },
                        onDismiss = { contextMenuEpisode = null },
                        seriesBackdropUrl = state.backdropUrl,
                        canNavigatePrev = currentIdx > 0,
                        canNavigateNext = currentIdx >= 0 && currentIdx < state.episodes.lastIndex,
                        onNavigateEpisode = if (currentIdx >= 0) {
                            { delta ->
                                val target = state.episodes.getOrNull(currentIdx + delta)
                                if (target != null) {
                                    contextMenuEpisode = target
                                }
                            }
                        } else null
                    )
                }

                state.episodeVersionsModal?.let { modal ->
                    EpisodeVersionsModal(
                        episode = modal.episode,
                        isLoading = modal.isLoading,
                        versions = modal.versions,
                        selectedVersionId = modal.selectedVersionId,
                        errorMessage = modal.errorMessage,
                        focusColor = focusColor,
                        focusContent = focusContent,
                        onSelectAndPlay = { mediaSourceId ->
                            viewModel.selectEpisodeVersion(modal.episode.id, mediaSourceId)
                            viewModel.dismissEpisodeVersions()
                            isLaunchingPlayer = true
                            returnedFromPlayer = true
                            lastPlayedEpisodeId = modal.episode.id
                            onPlay(modal.episode.id, mediaSourceId)
                        },
                        onClose = { viewModel.dismissEpisodeVersions() },
                        seriesBackdropUrl = state.backdropUrl
                    )
                }
                } // LiquidLensBackdropHost
            }
        }

        // Overlay when launching player
        if (isLaunchingPlayer) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.7f)),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    CircularProgressIndicator(
                        color = if (isMonochrome) TextPrimary else Color(0xFF38BDF8),
                        strokeWidth = 3.5.dp,
                        modifier = Modifier.size(50.dp)
                    )
                    Text(
                        text = stringResource(R.string.detail_starting_player),
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

private data class DetailActionSpec(
    val key: String,
    val label: String,
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
    val isActive: Boolean,
    val classicColor: Color,
    val aquaActiveColor: Color,
    val onClick: () -> Unit
)

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun DetailLensAction(
    key: Any,
    label: String,
    icon: ImageVector,
    showIcon: Boolean,
    showText: Boolean,
    isActive: Boolean,
    activeColor: Color,
    onClick: () -> Unit
) {
    val iconOnly = showIcon && !showText
    LiquidLensItem(
        key = key,
        isActive = isActive,
        activeColor = activeColor,
        height = 44.dp,
        width = if (iconOnly) 44.dp else null,
        contentPadding = if (iconOnly) PaddingValues(0.dp) else PaddingValues(horizontal = 15.dp),
        modifier = if (showText) Modifier.widthIn(max = 200.dp) else Modifier,
        onClick = onClick
    ) { tint, focused ->
        if (showIcon) {
            Icon(
                imageVector = icon,
                contentDescription = if (!showText) label else null,
                tint = tint,
                modifier = Modifier.size(19.dp)
            )
        }
        if (showText) {
            if (showIcon) Spacer(modifier = Modifier.width(7.dp))
            Text(
                text = label,
                color = tint,
                fontSize = 13.sp,
                fontWeight = if (focused) FontWeight.Bold else FontWeight.SemiBold,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun DetailHeroSecondaryAction(
    label: String,
    icon: ImageVector,
    buttonStyle: String,
    isActive: Boolean,
    focusColor: Color,
    focusContentColor: Color,
    onClick: () -> Unit
) {
    val showText = buttonStyle != BUTTON_STYLE_ICONS_ONLY
    if (!showText) {
        CinemaOrbitDial(
            icon = icon,
            contentDescription = label,
            isActive = isActive,
            onClick = onClick,
            focusColor = focusColor,
            focusContentColor = focusContentColor
        )
    } else {
        MasterFilmTrigger(
            label = label,
            technicalSpec = null,
            icon = icon,
            focusColor = focusColor,
            focusContentColor = focusContentColor,
            buttonStyle = buttonStyle,
            isActive = isActive,
            compact = true,
            modifier = Modifier.widthIn(max = 220.dp),
            onClick = onClick
        )
    }
}
