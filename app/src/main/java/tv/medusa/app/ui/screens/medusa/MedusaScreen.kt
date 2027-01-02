package tv.medusa.app.ui.screens.medusa

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.focus.FocusDirection
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.PlatformTextStyle
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Icon
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import coil.compose.AsyncImage
import tv.medusa.app.R
import tv.medusa.app.domain.model.MediaFormatFilter
import tv.medusa.app.domain.model.MediaItem
import tv.medusa.app.ui.components.FormatFilterBar
import tv.medusa.app.ui.components.JellyLoadingIndicator
import tv.medusa.app.ui.components.MediaCard
import tv.medusa.app.ui.components.TvNavTab
import tv.medusa.app.ui.components.TvTopBar
import tv.medusa.app.ui.theme.AbyssVoid
import tv.medusa.app.ui.theme.CinematicTypography
import tv.medusa.app.ui.theme.DmSansFamily
import tv.medusa.app.ui.theme.TextPrimary
import tv.medusa.app.ui.theme.TextSecondary
import tv.medusa.app.ui.theme.TextTertiary
import tv.medusa.app.ui.theme.TvChipDefaults
import tv.medusa.app.ui.theme.LocalAccentColor
import tv.medusa.app.ui.theme.LocalIsMonochromeTheme
import tv.medusa.app.ui.theme.TvAccent
import tv.medusa.app.ui.theme.TvRatingBadge
import kotlinx.coroutines.flow.StateFlow

@OptIn(ExperimentalTvMaterial3Api::class, ExperimentalComposeUiApi::class)
@Composable
fun MedusaScreen(
    onNavigateHome: () -> Unit,
    onOpenFavorites: () -> Unit,
    onOpenSearch: () -> Unit,
    onOpenSettings: () -> Unit,
    onPlayMedia: (String) -> Unit,
    onDetailMedia: (String) -> Unit,
    pendingDiscoverFilter: tv.medusa.app.util.MedusaDeepLink.Discover? = null,
    onDiscoverFilterConsumed: () -> Unit = {},
    viewModel: MedusaViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val buttonStyleKey by viewModel.buttonStyle.collectAsStateWithLifecycle()

    // Respetar estrictamente la temática adoptada en Ajustes (LocalIsMonochromeTheme y LocalAccentColor)
    val isMonochromeByVm by viewModel.isMonochrome.collectAsStateWithLifecycle()
    val isMonochrome = LocalIsMonochromeTheme.current || isMonochromeByVm
    val accentColorKey = LocalAccentColor.current
    val accentColor = remember(accentColorKey, isMonochrome) {
        if (isMonochrome) TextPrimary else TvAccent.getColor(accentColorKey)
    }

    val headerCount = if (uiState.activeChain.isNotEmpty()) uiState.totalMatchingCount else uiState.matchingMovies.size
    val headerCountText = when (uiState.format) {
        MediaFormat.ALL -> pluralStringResource(R.plurals.medusa_header_count_titles, headerCount, headerCount)
        MediaFormat.MOVIES -> pluralStringResource(R.plurals.medusa_header_count_movies, headerCount, headerCount)
        MediaFormat.SERIES -> pluralStringResource(R.plurals.medusa_header_count_series, headerCount, headerCount)
    }.uppercase()

    val topBarMedusaFocusRequester = remember { FocusRequester() }
    val tagRailFocusRequester = remember { FocusRequester() }

    var isFocusedOnMoviesRow by remember { mutableStateOf(false) }
    var isFocusedOnTagRail by remember { mutableStateOf(false) }
    var isFocusedOnActiveChain by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        topBarMedusaFocusRequester.requestFocus()
    }

    LaunchedEffect(pendingDiscoverFilter) {
        val filter = pendingDiscoverFilter ?: return@LaunchedEffect
        viewModel.applyExternalFilter(
            format = filter.format,
            tagQueries = filter.tags,
            hideWatched = filter.hideWatched
        )
        onDiscoverFilterConsumed()
    }

    // Manejo de la tecla ATRÁS (Back) para mando de TV
    BackHandler {
        if (isFocusedOnMoviesRow) {
            isFocusedOnMoviesRow = false
            isFocusedOnTagRail = true
            try {
                tagRailFocusRequester.requestFocus()
            } catch (_: Exception) {}
        } else if (isFocusedOnActiveChain) {
            isFocusedOnActiveChain = false
            isFocusedOnTagRail = true
            try {
                tagRailFocusRequester.requestFocus()
            } catch (_: Exception) {}
        } else if (!viewModel.onBackPress()) {
            onNavigateHome()
        }
    }

    // Candidatas que no están ya seleccionadas
    val candidateTags = remember(uiState.mosaicTags) {
        uiState.mosaicTags.filterNot { it.isSelected }
    }

    val isAqua = tv.medusa.app.ui.theme.LocalIsAquaTheme.current
    tv.medusa.app.ui.components.LiquidLensBackdropHost(
        modifier = Modifier
            .fillMaxSize()
            .background(tv.medusa.app.ui.components.medusaScreenBackgroundBrush()),
        backdrop = {
            if (uiState.matchingMovies.isNotEmpty()) {
                MedusaBackdrop(
                    selectedMovieFlow = viewModel.selectedMovie,
                    fallbackBackdropUrl = uiState.matchingMovies.firstOrNull()?.backdropUrl
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.radialGradient(
                            colors = if (isAqua) {
                                listOf(
                                    if (isMonochrome) Color(0x14FFFFFF) else accentColor.copy(alpha = 0.14f),
                                    Color(0xDC041423),
                                    Color(0xF5020913)
                                )
                            } else {
                                listOf(
                                    if (isMonochrome) Color(0x10FFFFFF) else accentColor.copy(alpha = 0.08f),
                                    AbyssVoid.copy(alpha = 0.93f),
                                    AbyssVoid
                                )
                            },
                            radius = 1250f
                        )
                    )
            )

            tv.medusa.app.ui.components.MedusaWaterAtmosphere(
                intensity = 1.0f,
                showBubbles = true,
                showBaseGradient = false
            )
        }
    ) {

        Column(modifier = Modifier.fillMaxSize()) {
            // =========================================================================
            // 1. CABECERA UNIVERSAL DE NAVEGACIÓN (TvTopBar)
            // =========================================================================
            TvTopBar(
                selectedTab = TvNavTab.MEDUSA,
                onNavigateHome = onNavigateHome,
                onOpenMedusa = { /* Ya en Medusa */ },
                onOpenFavorites = onOpenFavorites,
                onOpenSearch = onOpenSearch,
                onOpenSettings = onOpenSettings,
                accentColorKey = accentColorKey,
                buttonStyleKey = buttonStyleKey,
                isMonochrome = isMonochrome,
                localMediaCount = uiState.totalCatalogCount,
                medusaFocusRequester = topBarMedusaFocusRequester,
                modifier = Modifier
                    .onFocusChanged {
                        if (it.hasFocus) {
                            isFocusedOnTagRail = false
                            isFocusedOnMoviesRow = false
                        }
                    }
                    .focusProperties {
                        onEnter = {
                            if (isFocusedOnTagRail && requestedFocusDirection != FocusDirection.Up) {
                                tagRailFocusRequester
                            } else {
                                FocusRequester.Default
                            }
                        }
                    }
            )

            // =========================================================================
            // 2. FILTRO DE FORMATO (TODOS / PELÍCULAS / SERIES)
            // =========================================================================
            FormatFilterBar(
                selected = when (uiState.format) {
                    MediaFormat.ALL -> MediaFormatFilter.ALL
                    MediaFormat.MOVIES -> MediaFormatFilter.MOVIES
                    MediaFormat.SERIES -> MediaFormatFilter.SERIES
                },
                onSelect = { filter ->
                    viewModel.setFormat(
                        when (filter) {
                            MediaFormatFilter.ALL -> MediaFormat.ALL
                            MediaFormatFilter.MOVIES -> MediaFormat.MOVIES
                            MediaFormatFilter.SERIES -> MediaFormat.SERIES
                        }
                    )
                },
                accentColorKey = accentColorKey,
                buttonStyleKey = buttonStyleKey,
                isMonochrome = isMonochrome,
                hideWatched = uiState.hideWatched,
                onToggleHideWatched = { viewModel.toggleHideWatched() },
                contentPadding = PaddingValues(horizontal = 48.dp, vertical = 6.dp),
                modifier = Modifier
                    .onFocusChanged {
                        if (it.hasFocus) {
                            isFocusedOnTagRail = false
                            isFocusedOnMoviesRow = false
                        }
                    }
                    .focusProperties {
                        onEnter = {
                            if (isFocusedOnTagRail && requestedFocusDirection != FocusDirection.Up) {
                                tagRailFocusRequester
                            } else {
                                FocusRequester.Default
                            }
                        }
                    }
            )

            if (uiState.isLoading) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    JellyLoadingIndicator(
                        size = 84.dp,
                        message = stringResource(R.string.medusa_loading),
                        isMonochrome = isMonochrome
                    )
                }
            } else {
                Spacer(modifier = Modifier.height(4.dp))

                // =========================================================================
                // 3. ETIQUETAS ACTIVAS SELECCIONADAS (Navegables con mando TV para borrar)
                // =========================================================================
                if (uiState.activeChain.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 48.dp, vertical = 2.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        uiState.activeChain.forEach { tag ->
                            SelectedTagBadge(
                                tag = tag,
                                onRemove = {
                                    viewModel.removeTagFromChain(tag)
                                    try {
                                        tagRailFocusRequester.requestFocus()
                                    } catch (_: Exception) {}
                                },
                                isMonochrome = isMonochrome,
                                accentColor = accentColor,
                                onFocusChange = { focused ->
                                    if (focused) {
                                        isFocusedOnActiveChain = true
                                        isFocusedOnTagRail = false
                                        isFocusedOnMoviesRow = false
                                    } else {
                                        isFocusedOnActiveChain = false
                                    }
                                }
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                }

                // =========================================================================
                // 4. RAIL HORIZONTAL DE TEMÁTICAS
                // =========================================================================
                MedusaTagRail(
                    tags = candidateTags,
                    onTagClick = { tag ->
                        viewModel.toggleTag(tag)
                    },
                    firstPillFocusRequester = tagRailFocusRequester,
                    isMonochrome = isMonochrome,
                    accentColor = accentColor,
                    onTagFocused = { tag ->
                        isFocusedOnTagRail = true
                        isFocusedOnMoviesRow = false
                        viewModel.onTagFocused(tag)
                    },
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(6.dp))

                // =========================================================================
                // 5. SECCIÓN PROTAGONISTA: PELÍCULAS DESCUBIERTAS
                // =========================================================================
                if (uiState.matchingMovies.isNotEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 48.dp, vertical = 2.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            MedusaMoviesHeader(
                                countText = headerCountText,
                                selectedMovieFlow = viewModel.selectedMovie,
                                fallbackMovie = uiState.matchingMovies.firstOrNull(),
                                accentColor = accentColor,
                                isMonochrome = isMonochrome
                            )

                            Text(
                                text = if (isFocusedOnMoviesRow) stringResource(R.string.medusa_hint_movies_short) else stringResource(R.string.medusa_hint_nav_movies_short),
                                color = TextTertiary,
                                fontSize = 11.sp,
                                fontFamily = DmSansFamily
                            )
                        }

                        Spacer(modifier = Modifier.height(6.dp))

                        LazyRow(
                            modifier = Modifier
                                .fillMaxWidth()
                                .onFocusChanged {
                                    if (it.hasFocus) {
                                        isFocusedOnMoviesRow = true
                                    }
                                },
                            contentPadding = PaddingValues(start = 48.dp, end = 48.dp, top = 6.dp, bottom = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            itemsIndexed(
                                items = uiState.matchingMovies,
                                key = { _, movie -> movie.id },
                                contentType = { _, _ -> "media_card" }
                            ) { _, movie ->
                                MediaCard(
                                    item = movie,
                                    cardWidth = 120.dp,
                                    onClick = {
                                        onDetailMedia(movie.id)
                                    },
                                    onFocus = {
                                        isFocusedOnTagRail = false
                                        isFocusedOnMoviesRow = true
                                        viewModel.selectMovie(movie)
                                    }
                                )
                            }
                        }
                    }
                } else {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

/**
 * Backdrop de Medusa. Recibe la selección como flujo y la colecciona aquí para que mover el
 * foco entre tarjetas recomponga sólo este nodo, no toda la pantalla.
 */
@Composable
private fun MedusaBackdrop(
    selectedMovieFlow: StateFlow<MediaItem?>,
    fallbackBackdropUrl: String?
) {
    val selectedMovie by selectedMovieFlow.collectAsStateWithLifecycle()
    val backdropUrl = selectedMovie?.backdropUrl ?: fallbackBackdropUrl
    if (!backdropUrl.isNullOrBlank()) {
        AsyncImage(
            model = backdropUrl,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxSize()
                .alpha(0.18f)
        )
    }
}

/**
 * Cabecera con el recuento de resultados y los datos de la película enfocada. Aísla la lectura
 * de `selectedMovie` para no recomponer raíl ni LazyRow en cada movimiento del D-pad.
 */
@Composable
private fun MedusaMoviesHeader(
    countText: String,
    selectedMovieFlow: StateFlow<MediaItem?>,
    fallbackMovie: MediaItem?,
    accentColor: Color,
    isMonochrome: Boolean
) {
    val selectedMovie by selectedMovieFlow.collectAsStateWithLifecycle()
    val focusedMovie = selectedMovie ?: fallbackMovie

    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = countText,
            style = CinematicTypography.SectionTitle.copy(fontSize = 14.sp),
            color = TextPrimary
        )

        if (focusedMovie != null) {
            Spacer(modifier = Modifier.width(16.dp))
            Text(
                text = focusedMovie.title,
                color = TextPrimary,
                fontSize = 13.sp,
                fontFamily = DmSansFamily,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (focusedMovie.year != null) {
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "${focusedMovie.year}",
                    color = tv.medusa.app.ui.theme.TvPalette.TextSecondaryCool,
                    fontSize = 11.sp,
                    fontFamily = DmSansFamily,
                    fontWeight = FontWeight.SemiBold
                )
            }
            if (focusedMovie.rating != null && focusedMovie.rating > 0f) {
                Spacer(modifier = Modifier.width(8.dp))
                TvRatingBadge(rating = focusedMovie.rating, compact = true)
            }
        }
    }
}

/**
 * Píldora de temática seleccionada en la cadena activa.
 * Enfocable con mando TV, resalte bioluminiscente nítido y tecla [OK] para eliminar.
 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun SelectedTagBadge(
    tag: MedusaMosaicTag,
    onRemove: () -> Unit,
    isMonochrome: Boolean,
    accentColor: Color,
    onFocusChange: (Boolean) -> Unit = {}
) {
    Surface(
        onClick = onRemove,
        shape = ClickableSurfaceDefaults.shape(shape = TvChipDefaults.Shape),
        scale = TvChipDefaults.scale(),
        colors = TvChipDefaults.colors(
            isSelected = true,
            isMonochrome = isMonochrome,
            focusColor = accentColor,
            focusContent = tv.medusa.app.ui.theme.TvPalette.FocusInk
        ),
        border = TvChipDefaults.border(),
        modifier = Modifier
            .onFocusChanged { onFocusChange(it.isFocused) }
    ) {
        Box(
            modifier = Modifier
                .height(TvChipDefaults.Height)
                .padding(horizontal = TvChipDefaults.HorizontalPadding),
            contentAlignment = Alignment.Center
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = null,
                    modifier = Modifier.size(13.dp)
                )
                Text(
                    text = tag.label,
                    style = TvChipDefaults.textStyle,
                    fontWeight = FontWeight.SemiBold
                )
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = stringResource(R.string.medusa_remove_active_filter),
                    modifier = Modifier.size(13.dp)
                )
            }
        }
    }
}
