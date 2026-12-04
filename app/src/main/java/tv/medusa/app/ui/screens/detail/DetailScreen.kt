package tv.medusa.app.ui.screens.detail

import androidx.compose.foundation.layout.FlowRow
import androidx.compose.runtime.rememberCoroutineScope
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Tv
import java.util.Locale
import tv.medusa.app.ui.theme.AmberCinema
import androidx.compose.foundation.layout.statusBarsPadding
import tv.medusa.app.ui.util.adaptiveMarquee
import tv.medusa.app.ui.util.handleTouchClick
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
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
import tv.medusa.app.data.remote.jellyfin.VersionScope
import tv.medusa.app.domain.model.EpisodeItem
import tv.medusa.app.domain.model.SeriesStatusType
import tv.medusa.app.ui.components.EpisodeActionDialog
import tv.medusa.app.ui.components.EpisodeCard
import tv.medusa.app.ui.components.EpisodeVersionsModal
import tv.medusa.app.ui.components.InAppTrailerPlayer
import tv.medusa.app.ui.components.MediaCard
import tv.medusa.app.ui.components.TvBackButton
import tv.medusa.app.ui.components.cinema.MasterFilmTrigger
import tv.medusa.app.ui.components.cinema.CinemaOrbitDial
import tv.medusa.app.ui.theme.CinematicTypography
import tv.medusa.app.ui.theme.TextPrimary
import tv.medusa.app.ui.theme.TextSecondary
import tv.medusa.app.ui.theme.TvAccent
import tv.medusa.app.ui.theme.TvPill
import tv.medusa.app.ui.theme.TvRatingBadge
import tv.medusa.app.ui.theme.TvSpacing
import tv.medusa.app.util.DeviceUtils
import tv.medusa.app.util.ThemeSongPlayerManager

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun DetailScreen(
    itemId: String,
    onPlay: (String, String?) -> Unit,
    onNavigateToDetail: (String) -> Unit = {},
    onBack: () -> Unit,
    viewModel: DetailViewModel = hiltViewModel()
) {
    var isShowingTrailer by remember { mutableStateOf(false) }
    var isLaunchingPlayer by remember { mutableStateOf(false) }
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
    var focusedEpisodeId by remember(itemId) { mutableStateOf<String?>(null) }
    var contextMenuEpisode by remember { mutableStateOf<EpisodeItem?>(null) }
    var hasAnyFocus by remember { mutableStateOf(false) }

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

    // No usar todo `uiState` como clave: cada metadato que llega robaba el foco al episodio.
    val episodeSignature = (uiState as? DetailUiState.Success)
        ?.episodes?.joinToString { it.id }?.hashCode() ?: 0
    LaunchedEffect(lastPlayedEpisodeId, episodeSignature, resumeTick) {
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
            } else if (!hasAnyFocus) {
                // El botón puede no estar compuesto en el primer frame: reintenta antes de rendirse.
                repeat(6) {
                    if (runCatching { playButtonFocusRequester.requestFocus() }.isSuccess) {
                        return@LaunchedEffect
                    }
                    delay(80)
                }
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
                                onClick = { viewModel.loadDetail(itemId) },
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

                // Backdrop Image Background
                if (state.backdropUrl != null) {
                    AsyncImage(
                        model = state.backdropUrl,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else if (state.posterUrl != null) {
                    // Sin backdrop: el propio póster ocupa el lateral derecho para que la ficha
                    // no quede como texto sobre un vacío negro. El degradado horizontal existente
                    // lo funde con la columna de texto.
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
                    // Ni backdrop ni póster: placa de marca con gradiente estático.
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

                // Dark Gradient Overlays
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.horizontalGradient(
                                colors = listOf(
                                    Color(0xF506080D),
                                    Color(0xD806080D),
                                    Color(0x8806080D),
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
                                    Color(0x5506080D),
                                    Color(0xFF06080D)
                                )
                            )
                        )
                )

                val context = LocalContext.current
                val isTouchDevice = remember(context) { DeviceUtils.isTouchDevice(context) }
                val detailScrollState = rememberScrollState()
                val coroutineScope = rememberCoroutineScope()

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(detailScrollState)
                        .padding(top = 40.dp, bottom = 64.dp)
                ) {
                    // Hero Section: Poster + Metadata + Action Buttons + Synopsis
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .onFocusChanged { focusState ->
                                if (focusState.hasFocus && detailScrollState.value > 0) {
                                    coroutineScope.launch {
                                        detailScrollState.animateScrollTo(0)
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
                            val isEpisode = entity.type.equals("Episode", ignoreCase = true)
                            val sNum = entity.seasonNumber ?: 1
                            val eNum = entity.episodeNumber ?: 1
                            val sName = entity.seriesName ?: ""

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
                            val showIcons = state.buttonStyle != BUTTON_STYLE_TEXT_ONLY
                            val showText = state.buttonStyle != BUTTON_STYLE_ICONS_ONLY

                            val actionButtonPadding = if (!showText) {
                                PaddingValues(horizontal = 14.dp, vertical = 10.dp)
                            } else {
                                // Balance óptico: lado del icono con 2-4dp menos de padding que el lado del texto
                                if (showIcons) PaddingValues(start = 12.dp, end = 14.dp, top = 10.dp, bottom = 10.dp)
                                else PaddingValues(horizontal = 16.dp, vertical = 10.dp)
                            }

                            // Action Buttons Row (Adapts dynamically to buttonStyle)
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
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

                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    // 1. Master Film Trigger (Gatillo Principal de Proyección)
                                    MasterFilmTrigger(
                                        label = playLabel,
                                        technicalSpec = null,
                                        icon = playIcon,
                                        focusColor = focusColor,
                                        focusContentColor = focusContent,
                                        focusRequester = playButtonFocusRequester,
                                        buttonStyle = state.buttonStyle,
                                        onClick = {
                                            isLaunchingPlayer = true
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
                                    )

                                    // 2. Botón Ir a Serie (si es episodio)
                                    if (isEpisode && !entity.seriesId.isNullOrBlank()) {
                                        val goToSeriesLabel = if (sName.isNotBlank()) {
                                            stringResource(R.string.detail_go_to_series_name, sName)
                                        } else {
                                            stringResource(R.string.detail_go_to_series)
                                        }
                                        CinemaOrbitDial(
                                            icon = Icons.Rounded.Tv,
                                            contentDescription = goToSeriesLabel,
                                            onClick = { onNavigateToDetail(entity.seriesId) },
                                            focusColor = focusColor,
                                            focusContentColor = focusContent
                                        )
                                    }

                                    // 3. Pulsador de Favorito (Órbita)
                                    val favLabel = if (state.isFavorite) stringResource(R.string.detail_in_favorites) else stringResource(R.string.detail_add_favorites)
                                    CinemaOrbitDial(
                                        icon = if (state.isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                        contentDescription = favLabel,
                                        isActive = state.isFavorite,
                                        onClick = { viewModel.toggleFavorite() },
                                        focusColor = focusColor,
                                        focusContentColor = focusContent
                                    )

                                    // 4. Pulsador de Tráiler (Órbita)
                                    if (state.trailerUrl != null) {
                                        CinemaOrbitDial(
                                            icon = Icons.Rounded.Movie,
                                            contentDescription = stringResource(R.string.detail_watch_trailer),
                                            onClick = { isShowingTrailer = true },
                                            focusColor = focusColor,
                                            focusContentColor = focusContent
                                        )
                                    }

                                    // 5. Pulsador de Visto / Marcar Visto (Órbita)
                                    val watchedLabel = when {
                                        isTvSeries && state.isPlayed -> stringResource(R.string.detail_series_watched)
                                        isTvSeries -> stringResource(R.string.detail_mark_series_watched)
                                        state.isPlayed -> stringResource(R.string.detail_watched)
                                        else -> stringResource(R.string.detail_mark_watched)
                                    }
                                    CinemaOrbitDial(
                                        icon = if (state.isPlayed) Icons.Rounded.CheckCircle else Icons.Rounded.Check,
                                        contentDescription = watchedLabel,
                                        isActive = state.isPlayed,
                                        onClick = { viewModel.togglePlayed() },
                                        focusColor = focusColor,
                                        focusContentColor = focusContent
                                    )
                                }
                            }

                            // Las versiones directas en el Hero son solo para Películas o la ficha propia de un Episodio.
                            // En una Serie, cada capítulo gestiona sus versiones (Pack vs Capítulo) en la fila inferior.
                            if (!isTvSeries && state.availableVersions.size > 1) {
                                Spacer(modifier = Modifier.height(14.dp))
                                Text(
                                    text = stringResource(R.string.detail_versions_label),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = tv.medusa.app.ui.theme.TvPalette.TextSecondaryCool,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                val heroVersions = state.classifiedVersions
                                LazyRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    contentPadding = PaddingValues(vertical = 2.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    items(
                                        items = heroVersions,
                                        key = { it.mediaSource.id },
                                        contentType = { "version_chip" }
                                    ) { classified ->
                                        val version = classified.mediaSource
                                        val isSelected = version.id == (state.selectedVersionId ?: state.recommendedVersionId)
                                        val isRecommended = version.id == state.recommendedVersionId
                                        val rawName = classified.displayTitle
                                        val scopeTag = when (classified.scope) {
                                            VersionScope.AUTO -> stringResource(R.string.version_scope_auto)
                                            VersionScope.PACK -> stringResource(R.string.version_scope_pack)
                                            VersionScope.EPISODE -> stringResource(R.string.version_scope_episode)
                                            VersionScope.OTHER -> null
                                        }
                                        val prefixedName = if (scopeTag != null && isEpisode) "[$scopeTag] $rawName" else rawName
                                        val chipLabel = when {
                                            isRecommended -> stringResource(R.string.detail_version_recommended, prefixedName)
                                            !classified.isCompatible -> stringResource(R.string.detail_version_incompatible, prefixedName)
                                            else -> prefixedName
                                        }
                                        var isChipFocused by remember { mutableStateOf(false) }
                                        Button(
                                            onClick = { viewModel.selectVersion(version.id) },
                                            modifier = Modifier
                                                .height(tv.medusa.app.ui.theme.TvChipDefaults.Height)
                                                .onFocusChanged { isChipFocused = it.isFocused }
                                                .handleTouchClick { viewModel.selectVersion(version.id) },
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
                                            Text(
                                                text = chipLabel,
                                                style = tv.medusa.app.ui.theme.TvChipDefaults.textStyle,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.graphicsLayer {
                                                    alpha = if (!isChipFocused && !isSelected && !classified.isCompatible) 0.60f else 1f
                                                }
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
                                Text(
                                    text = overviewText,
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        lineHeight = 24.sp
                                    ),
                                    color = tv.medusa.app.ui.theme.TvPalette.TextMuted,
                                    maxLines = 5,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    // Seasons and Episodes Section for Series or Episodes with Series parent
                    if ((isTvSeries || isEpisode) && state.seasons.isNotEmpty()) {
                        val activeSeason = state.seasons.firstOrNull { it.id == state.selectedSeasonId }

                        if (state.seasons.size > 1) {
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
                                    val seasonChipText = when {
                                        season.isPlayed -> "✓ ${season.name}"
                                        season.playedEpisodeCount > 0 && season.episodeCount > 0 ->
                                            "${season.name} · ${season.playedEpisodeCount}/${season.episodeCount}"
                                        else -> season.name
                                    }
                                    Button(
                                        onClick = { viewModel.selectSeason(season.id) },
                                        modifier = Modifier
                                            .height(tv.medusa.app.ui.theme.TvChipDefaults.Height)
                                            .handleTouchClick { viewModel.selectSeason(season.id) },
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
                                        Text(
                                            text = seasonChipText,
                                            style = tv.medusa.app.ui.theme.TvChipDefaults.textStyle,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(32.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = TvSpacing.ScreenSafeHorizontal)
                        ) {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(
                                    text = stringResource(R.string.detail_episodes_count, state.episodes.size),
                                    style = CinematicTypography.SectionTitle,
                                    color = TextPrimary
                                )
                                if (state.episodes.isNotEmpty()) {
                                    Text(
                                        text = stringResource(R.string.detail_episode_hint_long_press),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = tv.medusa.app.ui.theme.TvPalette.TextSecondaryCool
                                    )
                                }
                            }

                            if (activeSeason != null) {
                                val isSeasonWatched = activeSeason.isPlayed
                                Button(
                                    onClick = { viewModel.toggleSeasonPlayed(activeSeason.id) },
                                    modifier = Modifier
                                        .height(tv.medusa.app.ui.theme.TvChipDefaults.Height)
                                        .handleTouchClick { viewModel.toggleSeasonPlayed(activeSeason.id) },
                                    scale = tv.medusa.app.ui.theme.TvChipDefaults.buttonScale(),
                                    contentPadding = tv.medusa.app.ui.theme.TvChipDefaults.ContentPadding,
                                    colors = tv.medusa.app.ui.theme.TvChipDefaults.buttonColors(
                                        isSelected = isSeasonWatched,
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
                                        Icon(
                                            imageVector = if (isSeasonWatched) Icons.Rounded.CheckCircle else Icons.Rounded.Check,
                                            contentDescription = null,
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Text(
                                            text = if (isSeasonWatched) {
                                                stringResource(R.string.detail_season_watched)
                                            } else {
                                                stringResource(R.string.detail_season_mark_watched)
                                            },
                                            style = tv.medusa.app.ui.theme.TvChipDefaults.textStyle,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }
                            }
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
                                    bottom = 14.dp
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
                                        onClick = {
                                            isLaunchingPlayer = true
                                            lastPlayedEpisodeId = episode.id
                                            val versionForEpisode = state.selectedEpisodeVersions[episode.id]
                                            onPlay(episode.id, versionForEpisode)
                                        },
                                        onLongClick = { contextMenuEpisode = episode },
                                        onFocus = { focusedEpisodeId = episode.id },
                                        accentColor = state.accentColor,
                                        modifier = if (isTarget) Modifier.focusRequester(episodeFocusRequester) else Modifier
                                    )
                                }
                            }

                            val activeEpisode = state.episodes.firstOrNull { it.id == focusedEpisodeId }
                                ?: state.nextUpEpisode?.takeIf { next -> state.episodes.any { it.id == next.id } }
                                ?: state.episodes.firstOrNull()

                            if (activeEpisode != null) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = TvSpacing.ScreenSafeHorizontal)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(Color(0x66121826))
                                        .border(0.5.dp, Color(0x1EFFFFFF), RoundedCornerShape(12.dp))
                                        .padding(horizontal = 16.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "${activeEpisode.displayCode} · ${activeEpisode.name}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = TextPrimary,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier
                                            .weight(1f)
                                            .padding(end = 16.dp)
                                    )

                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Button(
                                            onClick = { viewModel.openEpisodeVersions(activeEpisode) },
                                            modifier = Modifier
                                                .height(tv.medusa.app.ui.theme.TvChipDefaults.Height)
                                                .handleTouchClick { viewModel.openEpisodeVersions(activeEpisode) },
                                            scale = tv.medusa.app.ui.theme.TvChipDefaults.buttonScale(),
                                            contentPadding = tv.medusa.app.ui.theme.TvChipDefaults.ContentPadding,
                                            colors = tv.medusa.app.ui.theme.TvChipDefaults.buttonColors(
                                                isSelected = state.selectedEpisodeVersions.containsKey(activeEpisode.id),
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
                                                Icon(
                                                    imageVector = Icons.Rounded.Layers,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(15.dp)
                                                )
                                                Text(
                                                    text = stringResource(R.string.detail_episode_versions_short),
                                                    style = tv.medusa.app.ui.theme.TvChipDefaults.textStyle,
                                                    maxLines = 1,
                                                    softWrap = false
                                                )
                                            }
                                        }

                                        Button(
                                            onClick = { viewModel.toggleEpisodePlayed(activeEpisode) },
                                            modifier = Modifier
                                                .height(tv.medusa.app.ui.theme.TvChipDefaults.Height)
                                                .handleTouchClick { viewModel.toggleEpisodePlayed(activeEpisode) },
                                            scale = tv.medusa.app.ui.theme.TvChipDefaults.buttonScale(),
                                            contentPadding = tv.medusa.app.ui.theme.TvChipDefaults.ContentPadding,
                                            colors = tv.medusa.app.ui.theme.TvChipDefaults.buttonColors(
                                                isSelected = activeEpisode.isPlayed,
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
                                                Icon(
                                                    imageVector = if (activeEpisode.isPlayed) Icons.Rounded.CheckCircle else Icons.Rounded.Check,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(15.dp)
                                                )
                                                Text(
                                                    text = if (activeEpisode.isPlayed) stringResource(R.string.detail_watched) else stringResource(R.string.detail_mark_watched),
                                                    style = tv.medusa.app.ui.theme.TvChipDefaults.textStyle,
                                                    maxLines = 1,
                                                    softWrap = false
                                                )
                                            }
                                        }

                                        Button(
                                            onClick = { contextMenuEpisode = activeEpisode },
                                            modifier = Modifier
                                                .height(tv.medusa.app.ui.theme.TvChipDefaults.Height)
                                                .handleTouchClick { contextMenuEpisode = activeEpisode },
                                            scale = tv.medusa.app.ui.theme.TvChipDefaults.buttonScale(),
                                            contentPadding = PaddingValues(horizontal = 10.dp),
                                            colors = tv.medusa.app.ui.theme.TvChipDefaults.buttonColors(
                                                isSelected = false,
                                                isMonochrome = isMonochrome,
                                                focusColor = focusColor,
                                                focusContent = focusContent
                                            ),
                                            border = tv.medusa.app.ui.theme.TvChipDefaults.buttonBorder(),
                                            shape = ButtonDefaults.shape(shape = tv.medusa.app.ui.theme.TvChipDefaults.Shape)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.MoreHoriz,
                                                contentDescription = stringResource(R.string.detail_episode_open_detail),
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                }
                                Spacer(modifier = Modifier.height(10.dp))
                            }
                        }
                    }

                    // Collection Titles Section for Collections / BoxSets (Full-Width TV Carousel)
                    if (state.collectionItems.isNotEmpty()) {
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
                                        viewModel.loadDetail(item.id)
                                    }
                                )
                            }
                        }
                    }

                    // Discrete Recommendations Section (Full-Width TV Carousels with anti-collision spacing)
                    if (state.similarItems.isNotEmpty() || (state.genreItems.isNotEmpty() && !state.genreName.isNullOrBlank())) {
                        Spacer(modifier = Modifier.height(40.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = TvSpacing.ScreenSafeHorizontal)
                                .height(1.dp)
                                .background(tv.medusa.app.ui.theme.TvPalette.GlassIdle)
                        )
                        Spacer(modifier = Modifier.height(28.dp))

                        if (state.similarItems.isNotEmpty()) {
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
                                            viewModel.loadDetail(item.id)
                                        }
                                    )
                                }
                            }
                        }

                        if (state.genreItems.isNotEmpty() && !state.genreName.isNullOrBlank()) {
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
                                            viewModel.loadDetail(item.id)
                                        }
                                    )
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

                contextMenuEpisode?.let { ep ->
                    val latestEp = state.episodes.firstOrNull { it.id == ep.id } ?: ep
                    EpisodeActionDialog(
                        episode = latestEp,
                        focusColor = focusColor,
                        focusContent = focusContent,
                        onPlay = {
                            isLaunchingPlayer = true
                            lastPlayedEpisodeId = latestEp.id
                            onPlay(latestEp.id, state.selectedEpisodeVersions[latestEp.id])
                        },
                        onPlayFromBeginning = {
                            viewModel.clearEpisodeProgress(latestEp)
                            isLaunchingPlayer = true
                            lastPlayedEpisodeId = latestEp.id
                            onPlay(latestEp.id, state.selectedEpisodeVersions[latestEp.id])
                        },
                        onChooseVersion = { viewModel.openEpisodeVersions(latestEp) },
                        onTogglePlayed = { viewModel.toggleEpisodePlayed(latestEp) },
                        onResetProgress = { viewModel.clearEpisodeProgress(latestEp) },
                        onOpenDetail = { onNavigateToDetail(latestEp.id) },
                        onDismiss = { contextMenuEpisode = null }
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
                            lastPlayedEpisodeId = modal.episode.id
                            onPlay(modal.episode.id, mediaSourceId)
                        },
                        onClose = { viewModel.dismissEpisodeVersions() }
                    )
                }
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
