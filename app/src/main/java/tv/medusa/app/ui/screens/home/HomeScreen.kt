package tv.medusa.app.ui.screens.home

import android.app.Activity
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import java.util.Calendar
import kotlinx.coroutines.delay
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import tv.medusa.app.ui.components.JellyLoadingIndicator
import tv.medusa.app.ui.components.LiquidLensBackdrop
import tv.medusa.app.ui.components.LocalLiquidLensBackdrop
import tv.medusa.app.ui.components.TvNavTab
import tv.medusa.app.ui.components.TvTopBar
import androidx.compose.foundation.Image
import androidx.compose.ui.res.painterResource
import tv.medusa.app.ui.components.cinema.MasterFilmTrigger
import tv.medusa.app.ui.theme.CinematicTypography
import tv.medusa.app.ui.theme.TextPrimary
import tv.medusa.app.ui.theme.TextSecondary
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.runtime.derivedStateOf
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.zIndex
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import tv.medusa.app.ui.util.dpadVerticalFastScroll
import tv.medusa.app.ui.util.rememberSampledAmbientColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import coil.compose.AsyncImage
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.relocation.BringIntoViewResponder
import androidx.compose.foundation.relocation.bringIntoViewResponder
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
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
import tv.medusa.app.R
import tv.medusa.app.data.local.BUTTON_STYLE_ICONS_ONLY
import tv.medusa.app.data.local.BUTTON_STYLE_TEXT_ONLY
import tv.medusa.app.domain.BillboardPoolBuilder
import tv.medusa.app.domain.model.MediaItem
import tv.medusa.app.domain.model.ParticleType
import tv.medusa.app.domain.model.SeasonalEventsManager
import tv.medusa.app.ui.components.BrandTileRow
import tv.medusa.app.ui.components.GenreRow
import tv.medusa.app.ui.components.HeroBanner
import tv.medusa.app.ui.components.MediaContextMenuDialog
import tv.medusa.app.ui.components.MediaRow
import tv.medusa.app.ui.components.RecommendationNotificationDialog
import tv.medusa.app.ui.components.SeasonalParticles
import tv.medusa.app.ui.theme.TvAccent

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun HomeScreen(
    onPlayMedia: (String) -> Unit,
    onDetailMedia: (String) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenSearch: () -> Unit = {},
    onOpenFavorites: () -> Unit = {},
    onOpenBrand: (String) -> Unit = {},
    onOpenGenre: (String) -> Unit = {},
    onOpenMedusa: () -> Unit = {},
    onOpenSeasonal: (String) -> Unit = {},
    viewModel: HomeViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val accentColorKey by viewModel.accentColor.collectAsStateWithLifecycle()
    val isMonochrome by viewModel.isMonochrome.collectAsStateWithLifecycle()
    val buttonStyleKey by viewModel.buttonStyle.collectAsStateWithLifecycle()
    val selectedPlatforms by viewModel.selectedPlatforms.collectAsStateWithLifecycle()
    val seasonalAudioEnabled by viewModel.seasonalAudioEnabled.collectAsStateWithLifecycle()
    val particleScale by viewModel.particleScale.collectAsStateWithLifecycle()
    val watchRegion by viewModel.watchRegion.collectAsStateWithLifecycle()
    val hasDiscoverySource by viewModel.hasDiscoverySource.collectAsStateWithLifecycle()
    val showTopIcons = buttonStyleKey != BUTTON_STYLE_TEXT_ONLY
    val showTopText = buttonStyleKey != BUTTON_STYLE_ICONS_ONLY

    val focusColor = if (isMonochrome) TextPrimary else TvAccent.getColor(accentColorKey)
    val focusContent = if (isMonochrome) tv.medusa.app.ui.theme.TvPalette.FocusInk else TvAccent.getFocusedContentColor(accentColorKey)
    val listState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()
    val context = LocalContext.current
    val heroActionFocusRequester = remember { FocusRequester() }
    val topBarHomeFocusRequester = remember { FocusRequester() }
    val recRowFocusRequester = remember { FocusRequester() }
    var isHeroFocused by remember { mutableStateOf(false) }
    var isTopBarFocused by remember { mutableStateOf(false) }
    var backPressedOnce by remember { mutableStateOf(false) }

    val syncProgress by viewModel.syncProgress.collectAsStateWithLifecycle()
    val localMediaCount by viewModel.localMediaCount.collectAsStateWithLifecycle()
    val unreadRecommendationsCount by viewModel.unreadRecommendationsCount.collectAsStateWithLifecycle()
    val unnotifiedRecommendations by viewModel.unnotifiedRecommendations.collectAsStateWithLifecycle()
    val currentSuccess = uiState as? HomeUiState.Success

    val exitHintStr = stringResource(R.string.home_exit_hint)
    BackHandler(enabled = true) {
        val isScrolledOrBelowHero = listState.firstVisibleItemIndex > 0 ||
            listState.firstVisibleItemScrollOffset > 0 ||
            (currentSuccess != null && !isHeroFocused && !isTopBarFocused)
        if (isScrolledOrBelowHero) {
            backPressedOnce = false
            coroutineScope.launch {
                listState.animateScrollToItem(0, 0)
                delay(40)
                runCatching { heroActionFocusRequester.requestFocus() }
                    .onFailure { runCatching { topBarHomeFocusRequester.requestFocus() } }
            }
        } else if (!backPressedOnce) {
            backPressedOnce = true
            Toast.makeText(context, exitHintStr, Toast.LENGTH_SHORT).show()
            coroutineScope.launch {
                delay(2000L)
                backPressedOnce = false
            }
        } else {
            (context as? Activity)?.finish()
        }
    }
    val daySeed = remember { Calendar.getInstance().get(Calendar.DAY_OF_YEAR).toLong() }
    val activeSeasonalEvent = remember { SeasonalEventsManager.getActiveEvent() }
    // Estado del backdrop del carrusel aislado en un holder: se lee dentro de
    // HomeGlobalBackdrop, de modo que su cambio NO recompone HomeScreen (ni la LazyColumn).
    val backdropState = remember { HomeBackdropState() }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshContinueWatching()
                viewModel.refreshUserRecommendations()
                viewModel.checkLibraryChangesNow()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val featuredBillboardItems = remember(currentSuccess?.sections) {
        val sections = currentSuccess?.sections ?: emptyList()
        BillboardPoolBuilder.buildBillboardPool(sections, daySeed)
    }

    val defaultHeroBackdrop = remember(featuredBillboardItems) {
        featuredBillboardItems.firstOrNull()?.backdropUrl
    }

    val focusedItem by viewModel.focusedItem.collectAsStateWithLifecycle()
    val isBackdropEnabled by viewModel.isBackdropEnabled.collectAsStateWithLifecycle()

    val topBarBackdropLayer = rememberGraphicsLayer()
    val topBarBackdropState = remember(topBarBackdropLayer) { LiquidLensBackdrop(topBarBackdropLayer) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(tv.medusa.app.ui.components.medusaScreenBackgroundBrush())
    ) {
        // Global ambient backdrop crossfade (aislado en su propio composable)
        HomeGlobalBackdrop(
            focusedItemBackdrop = focusedItem?.backdropUrl,
            focusedItemPoster = focusedItem?.posterUrl,
            defaultBackdrop = defaultHeroBackdrop,
            backdropState = backdropState,
            isBackdropEnabled = isBackdropEnabled
        )

        val rowScrollStates = remember { mutableMapOf<String, androidx.compose.foundation.lazy.LazyListState>() }

        // Subtle living underwater rays & rising bioluminescent micro-bubbles
        tv.medusa.app.ui.components.MedusaWaterAtmosphere(
            intensity = 0.85f,
            showBubbles = true,
            showBaseGradient = false
        )

        when (val state = uiState) {
            is HomeUiState.Loading -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = 76.dp),
                    contentAlignment = Alignment.Center
                ) {
                    JellyLoadingIndicator(
                        size = 84.dp,
                        message = stringResource(R.string.home_loading),
                        isMonochrome = isMonochrome
                    )
                }
            }

            is HomeUiState.EmptySettings -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = 76.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        tv.medusa.app.ui.components.MedusaJellySymbol(
                            size = 68.dp,
                            contentDescription = null,
                            modifier = Modifier.alpha(0.90f)
                        )
                        Spacer(modifier = Modifier.height(18.dp))
                        Text(
                            text = stringResource(R.string.home_welcome),
                            style = CinematicTypography.HeroDisplay.copy(
                                fontSize = 26.sp,
                                lineHeight = 32.sp
                            ),
                            color = TextPrimary,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = stringResource(R.string.home_setup_desc),
                            style = MaterialTheme.typography.bodyMedium,
                            color = tv.medusa.app.ui.theme.TvPalette.TextSecondaryCool,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 32.dp)
                        )
                        Spacer(modifier = Modifier.height(26.dp))
                        MasterFilmTrigger(
                            label = stringResource(R.string.home_config_button),
                            icon = Icons.Rounded.Tune,
                            focusColor = focusColor,
                            focusContentColor = focusContent,
                            focusRequester = heroActionFocusRequester,
                            onClick = onOpenSettings
                        )
                    }
                }
            }

            is HomeUiState.EmptyLibrary -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        tv.medusa.app.ui.components.MedusaJellySymbol(
                            size = 68.dp,
                            contentDescription = null,
                            modifier = Modifier.alpha(0.90f)
                        )
                        Spacer(modifier = Modifier.height(18.dp))
                        Text(
                            text = stringResource(R.string.home_server_connected),
                            style = CinematicTypography.HeroDisplay.copy(
                                fontSize = 26.sp,
                                lineHeight = 32.sp
                            ),
                            color = TextPrimary,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = stringResource(R.string.home_empty_library),
                            style = MaterialTheme.typography.bodyMedium,
                            color = tv.medusa.app.ui.theme.TvPalette.TextSecondaryCool,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(26.dp))
                        MasterFilmTrigger(
                            label = stringResource(R.string.home_sync),
                            icon = Icons.Rounded.Refresh,
                            focusColor = focusColor,
                            focusContentColor = focusContent,
                            focusRequester = heroActionFocusRequester,
                            onClick = { viewModel.loadHomeFeed() }
                        )
                    }
                }
            }

            is HomeUiState.Error -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        tv.medusa.app.ui.components.MedusaJellySymbol(
                            size = 68.dp,
                            contentDescription = null,
                            modifier = Modifier.alpha(0.60f)
                        )
                        Spacer(modifier = Modifier.height(18.dp))
                        Text(
                            text = stringResource(R.string.home_error),
                            style = CinematicTypography.HeroDisplay.copy(
                                fontSize = 24.sp,
                                lineHeight = 30.sp
                            ),
                            color = TextPrimary,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = state.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = tv.medusa.app.ui.theme.TvPalette.TextSecondaryCool,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 40.dp)
                        )
                        Spacer(modifier = Modifier.height(24.dp))
                        MasterFilmTrigger(
                            label = stringResource(R.string.common_retry),
                            icon = Icons.Rounded.Refresh,
                            focusColor = focusColor,
                            focusContentColor = focusContent,
                            focusRequester = heroActionFocusRequester,
                            onClick = { viewModel.loadHomeFeed() }
                        )
                    }
                }
            }

            is HomeUiState.Success -> {
                val isAquaHome = tv.medusa.app.ui.theme.LocalIsAquaTheme.current
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .dpadVerticalFastScroll(listState)
                        .then(
                            if (isAquaHome) {
                                Modifier
                                    .onGloballyPositioned { topBarBackdropState.rootOffset = it.positionInRoot() }
                                    .drawWithContent {
                                        topBarBackdropLayer.record { this@drawWithContent.drawContent() }
                                        topBarBackdropState.hasContent = true
                                        drawLayer(topBarBackdropLayer)
                                    }
                            } else Modifier
                        )
                ) {
                    item(key = "home_hero_banner", contentType = "hero_banner") {
                        @OptIn(ExperimentalFoundationApi::class)
                        val heroBringIntoViewResponder = remember(listState) {
                            object : BringIntoViewResponder {
                                override fun calculateRectForParent(localRect: Rect): Rect {
                                    // Retornar Rect.Zero indica a la LazyColumn que el banner ya está 100% visible
                                    // y evita que haga scroll hacia arriba cortando la cabecera al hacer foco en sus botones.
                                    return Rect.Zero
                                }

                                override suspend fun bringChildIntoView(localRect: () -> Rect?) {
                                    listState.animateScrollToItem(0, 0)
                                }
                            }
                        }

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .bringIntoViewResponder(heroBringIntoViewResponder)
                                .onFocusChanged { focusState ->
                                    isHeroFocused = focusState.hasFocus
                                    if (focusState.hasFocus) {
                                        viewModel.setFocusedItem(null)
                                        coroutineScope.launch {
                                            listState.animateScrollToItem(0, 0)
                                        }
                                    }
                                }
                        ) {
                            HeroBanner(
                                // Solo se previsualiza en el hero un título con material completo;
                                // el resto no debe deformar la portada al recibir foco.
                                item = (focusedItem ?: state.focusedItem)
                                    ?.takeIf { tv.medusa.app.domain.HeroEligibility.isWorthy(it) },
                                featuredItems = featuredBillboardItems,
                                onPlayClick = { item -> onPlayMedia(item.id) },
                                onDetailClick = { item -> onDetailMedia(item.id) },
                                accentColor = accentColorKey,
                                buttonStyle = buttonStyleKey,
                                onActiveHeroChanged = { activeItem -> backdropState.carouselBackdrop = activeItem.backdropUrl },
                                seasonalEvent = activeSeasonalEvent,
                                seasonalAudioEnabled = seasonalAudioEnabled,
                                actionFocusRequester = heroActionFocusRequester,
                                onUpFromHero = {
                                    try {
                                        topBarHomeFocusRequester.requestFocus()
                                    } catch (_: Exception) {}
                                },
                                onExploreSeasonal = {
                                    if (activeSeasonalEvent != null) {
                                        onOpenSeasonal(activeSeasonalEvent.id)
                                    }
                                }
                            )
                        }
                    }

                    item(key = "home_genre_row", contentType = "genre_row") {
                        if (state.genres.isNotEmpty()) {
                            GenreRow(
                                genres = state.genres,
                                onSelectGenre = { genreName ->
                                    onOpenGenre(genreName)
                                },
                                modifier = Modifier.onFocusChanged { focusState ->
                                    if (focusState.hasFocus) {
                                        viewModel.setFocusedItem(null)
                                    }
                                }
                            )
                        }
                    }

                    // Sin clave TMDB (y sin catálogo remoto) las pantallas de plataforma no
                    // tienen contenido: ocultamos el acceso para no ofrecer un callejón sin salida.
                    if (hasDiscoverySource) {
                        item(key = "home_brand_row", contentType = "brand_row") {
                            BrandTileRow(
                                onSelectBrand = { brandId ->
                                    onOpenBrand(brandId)
                                },
                                title = stringResource(R.string.home_platforms_title),
                                visiblePlatforms = selectedPlatforms.takeIf { it.isNotEmpty() },
                                watchRegion = watchRegion,
                                modifier = Modifier.onFocusChanged { focusState ->
                                    if (focusState.hasFocus) {
                                        viewModel.setFocusedItem(null)
                                    }
                                }
                            )
                        }
                    }

                    items(
                        items = state.sections,
                        key = { section -> section.title },
                        contentType = { "media_row" }
                    ) { section ->
                        val sectionListState = remember(section.title) {
                            rowScrollStates.getOrPut(section.title) {
                                androidx.compose.foundation.lazy.LazyListState()
                            }
                        }
                        MediaRow(
                            section = section,
                            listState = sectionListState,
                            firstItemFocusRequester = if (section.kind == tv.medusa.app.domain.model.HomeSectionKind.USER_RECOMMENDATIONS) {
                                recRowFocusRequester
                            } else {
                                null
                            },
                            onItemClick = { item ->
                                if (item.recommendationId != null && item.recommendationUnread) {
                                    viewModel.markRecommendationRead(item)
                                }
                                if (section.title == "Continuar Viendo") {
                                    onPlayMedia(item.id)
                                } else {
                                    onDetailMedia(item.id)
                                }
                            },
                            onItemFocus = { item -> viewModel.setFocusedItem(item) }
                        )
                    }
                }
            }
        }

        // Universal Persistent TV TopBar flotando directamente sobre el HeroBanner (se oculta al hacer scroll)
        val topBarGradient = tv.medusa.app.ui.components.medusaTopBarScrimBrush()

        val isTopBarVisible by remember(listState) {
            derivedStateOf {
                listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset < 60
            }
        }

        AnimatedVisibility(
            visible = isTopBarVisible,
            enter = fadeIn(tween(250)) + slideInVertically(tween(250)) { -it },
            exit = fadeOut(tween(200)) + slideOutVertically(tween(200)) { -it },
            modifier = Modifier
                .align(Alignment.TopCenter)
                .zIndex(10f)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(topBarGradient)
            ) {
                androidx.compose.runtime.CompositionLocalProvider(LocalLiquidLensBackdrop provides topBarBackdropState) {
                    TvTopBar(
                    selectedTab = TvNavTab.HOME,
                    onNavigateHome = {
                        coroutineScope.launch {
                            if (listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 0) {
                                listState.animateScrollToItem(0, 0)
                            }
                            delay(40)
                            runCatching { heroActionFocusRequester.requestFocus() }
                        }
                        viewModel.loadHomeFeed(forceRefresh = false)
                        viewModel.refreshContinueWatching()
                        viewModel.refreshUserRecommendations()
                    },
                    onOpenMedusa = onOpenMedusa,
                    onOpenFavorites = onOpenFavorites,
                    onOpenSearch = onOpenSearch,
                    onOpenSettings = onOpenSettings,
                    accentColorKey = accentColorKey,
                    buttonStyleKey = buttonStyleKey,
                    isMonochrome = isMonochrome,
                    syncProgress = syncProgress,
                    localMediaCount = localMediaCount,
                    unreadRecommendationsCount = unreadRecommendationsCount,
                    homeFocusRequester = topBarHomeFocusRequester,
                    onDownNav = {
                        coroutineScope.launch {
                            if (listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 0) {
                                listState.animateScrollToItem(0, 0)
                            }
                            try {
                                heroActionFocusRequester.requestFocus()
                            } catch (_: Exception) {}
                        }
                    },
                    modifier = Modifier.onFocusChanged { focusState ->
                        isTopBarFocused = focusState.hasFocus
                        if (focusState.hasFocus) {
                            viewModel.setFocusedItem(null)
                        }
                    }
                )
                }
            }
        }

        if (currentSuccess != null && unnotifiedRecommendations.isNotEmpty()) {
            RecommendationNotificationDialog(
                items = unnotifiedRecommendations,
                accentColorKey = accentColorKey,
                isMonochrome = isMonochrome,
                onOpenItem = { item ->
                    viewModel.markUnnotifiedRecommendationsNotified()
                    viewModel.markRecommendationRead(item)
                    onDetailMedia(item.id)
                },
                onGoToRow = {
                    viewModel.markUnnotifiedRecommendationsNotified()
                    val recSectionIndex = currentSuccess.sections.indexOfFirst {
                        it.kind == tv.medusa.app.domain.model.HomeSectionKind.USER_RECOMMENDATIONS
                    }
                    if (recSectionIndex >= 0) {
                        val headerCount = 2 + if (hasDiscoverySource) 1 else 0
                        coroutineScope.launch {
                            listState.animateScrollToItem(headerCount + recSectionIndex)
                            delay(60)
                            runCatching { recRowFocusRequester.requestFocus() }
                        }
                    }
                },
                onDismiss = {
                    viewModel.markUnnotifiedRecommendationsNotified()
                }
            )
        }

    }
}

/**
 * Holder del backdrop activo del carrusel. Se separa del scope de [HomeScreen] para que
 * cambiar de hero (D-pad sobre el carrusel) no recomponga toda la pantalla ni la LazyColumn.
 */
private class HomeBackdropState {
    var carouselBackdrop by mutableStateOf<String?>(null)
}

@Composable
private fun HomeGlobalBackdrop(
    focusedItemBackdrop: String?,
    focusedItemPoster: String? = null,
    defaultBackdrop: String?,
    backdropState: HomeBackdropState,
    isBackdropEnabled: Boolean = true
) {
    if (!isBackdropEnabled) return

    // La lectura del estado ocurre aquí dentro, así solo este composable se recompone.
    val focusedBackdrop = focusedItemBackdrop
        ?: backdropState.carouselBackdrop
        ?: defaultBackdrop

    val ambientPosterUrl = if (focusedBackdrop.isNullOrBlank()) focusedItemPoster else null
    val ambientColor = rememberSampledAmbientColor(
        imageUrl = ambientPosterUrl,
        fallbackColor = Color(0xFF07070B)
    )
    val backdropBrush = tv.medusa.app.ui.components.medusaHeroScrimBrush()

    Box(modifier = Modifier.fillMaxSize()) {
        if (!focusedBackdrop.isNullOrBlank()) {
            AsyncImage(
                model = focusedBackdrop,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                alignment = Alignment.TopCenter,
                modifier = Modifier
                    .fillMaxSize()
                    .alpha(0.32f)
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(backdropBrush)
            )
        } else if (!ambientPosterUrl.isNullOrBlank()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.radialGradient(
                            colors = listOf(
                                ambientColor.copy(alpha = 0.72f),
                                Color(0xFF07070B)
                            ),
                            center = Offset(x = 950f, y = 220f),
                            radius = 1250f
                        )
                    )
            )
        }
    }
}


