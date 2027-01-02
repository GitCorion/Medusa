package tv.medusa.app.ui.screens.seasonal

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import tv.medusa.app.ui.util.PrefetchGridImages
import tv.medusa.app.ui.util.dpadVerticalFastScroll
import androidx.compose.foundation.lazy.items as lazyItems
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.Border
import androidx.tv.material3.Button
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import tv.medusa.app.R
import tv.medusa.app.domain.model.MediaItem
import tv.medusa.app.ui.components.FormatFilterBar
import tv.medusa.app.ui.components.JellyLoadingIndicator
import tv.medusa.app.ui.components.LiquidLensBackdropHost
import tv.medusa.app.ui.components.MediaCard
import tv.medusa.app.ui.components.MediaRow
import tv.medusa.app.ui.components.TvBackButton
import tv.medusa.app.ui.components.SeasonalParticles
import tv.medusa.app.ui.components.sort.CatalogSortButton
import tv.medusa.app.ui.components.sort.CatalogSortOption
import tv.medusa.app.ui.components.TvNavTab
import tv.medusa.app.ui.components.TvTopBar
import tv.medusa.app.ui.theme.TvAccent
import tv.medusa.app.ui.util.handleTouchClick
import tv.medusa.app.util.DeviceUtils
import tv.medusa.app.ui.theme.TextPrimary

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun SeasonalScreen(
    eventId: String,
    onBack: () -> Unit,
    onPlayMedia: (String) -> Unit,
    onDetailMedia: (String) -> Unit,
    onNavigateHome: () -> Unit = onBack,
    onOpenMedusa: () -> Unit = {},
    onOpenFavorites: () -> Unit = {},
    onOpenSearch: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    viewModel: SeasonalViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val accentColorKey by viewModel.accentColor.collectAsStateWithLifecycle()
    val isMonochrome by viewModel.isMonochrome.collectAsStateWithLifecycle()
    val buttonStyleKey by viewModel.buttonStyle.collectAsStateWithLifecycle()
    val particleScale by viewModel.particleScale.collectAsStateWithLifecycle()
    val state = uiState as? SeasonalUiState.Success

    BackHandler {
        if (state?.showAll == true) viewModel.closeAll() else onBack()
    }

    LaunchedEffect(eventId) {
        viewModel.loadFeed(eventId)
    }

    when (val current = uiState) {
        is SeasonalUiState.Loading -> {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xFF090A0F)),
                contentAlignment = Alignment.Center
            ) {
                JellyLoadingIndicator(
                    size = 72.dp,
                    message = "Preparando tu selección especial...",
                    isMonochrome = isMonochrome
                )
            }
        }

        is SeasonalUiState.Error -> {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xFF090A0F)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = current.message,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyLarge
                )
            }
        }

        is SeasonalUiState.Success -> {
            val event = current.event
            val eventAccent = remember(event.accentHex) {
                runCatching { Color(android.graphics.Color.parseColor(event.accentHex)) }
                    .getOrDefault(Color(0xFFEA580C))
            }

            val isAquaSeasonal = tv.medusa.app.ui.theme.LocalIsAquaTheme.current
            val seasonalBase = if (isAquaSeasonal) Color(0xFF031220) else Color(0xFF090A0F)
            val seasonalDeep = if (isAquaSeasonal) Color(0xFF020913) else Color(0xFF090A0F)
            LiquidLensBackdropHost(
                modifier = Modifier
                    .fillMaxSize()
                    .background(if (isAquaSeasonal) tv.medusa.app.ui.components.MedusaWaterPalette.oceanBackgroundBrush else Brush.verticalGradient(listOf(Color(0xFF090A0F), Color(0xFF090A0F)))),
                backdrop = {
                    Image(
                        painter = painterResource(id = event.backdropResId),
                        contentDescription = null,
                        modifier = Modifier.fillMaxWidth().height(420.dp),
                        contentScale = ContentScale.Crop,
                        alignment = Alignment.TopCenter
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(420.dp)
                            .background(
                                Brush.verticalGradient(
                                    listOf(Color.Transparent, seasonalBase.copy(alpha = 0.58f), seasonalDeep)
                                )
                            )
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(420.dp)
                            .background(
                                Brush.horizontalGradient(
                                    listOf(seasonalBase.copy(alpha = 0.86f), seasonalBase.copy(alpha = 0.52f), Color.Transparent)
                                )
                            )
                    )
                    tv.medusa.app.ui.components.MedusaWaterAtmosphere(
                        intensity = 0.72f,
                        showBubbles = true,
                        showBaseGradient = false
                    )
                }
            ) {

                Column(modifier = Modifier.fillMaxSize()) {
                    TvTopBar(
                        selectedTab = TvNavTab.NONE,
                        onNavigateHome = onNavigateHome,
                        onOpenMedusa = onOpenMedusa,
                        onOpenFavorites = onOpenFavorites,
                        onOpenSearch = onOpenSearch,
                        onOpenSettings = onOpenSettings,
                        accentColorKey = accentColorKey,
                        buttonStyleKey = buttonStyleKey,
                        isMonochrome = isMonochrome
                    )

                    if (current.showAll) {
                        SeasonalAllGrid(
                            state = current,
                            eventAccent = eventAccent,
                            accentColorKey = accentColorKey,
                            buttonStyleKey = buttonStyleKey,
                            isMonochrome = isMonochrome,
                            onBackToLanding = viewModel::closeAll,
                            onLoadMore = viewModel::loadMore,
                            onFormat = viewModel::setFormat,
                            onToggleHideWatched = viewModel::toggleHideWatched,
                            onDetailMedia = onDetailMedia
                        )
                    } else {
                        SeasonalLanding(
                            state = current,
                            eventAccent = eventAccent,
                            accentColorKey = accentColorKey,
                            buttonStyleKey = buttonStyleKey,
                            isMonochrome = isMonochrome,
                            onOpenAll = viewModel::openAll,
                            onFormat = viewModel::setFormat,
                            onToggleHideWatched = viewModel::toggleHideWatched,
                            onDetailMedia = onDetailMedia
                        )
                    }
                }

                SeasonalParticles(
                    particleType = event.particleType,
                    modifier = Modifier.fillMaxSize(),
                    particleCount = 12,
                    particleScale = particleScale
                )
            }
        }
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun SeasonalHeading(
    state: SeasonalUiState.Success,
    eventAccent: Color,
    isMonochrome: Boolean
) {
    val event = state.event

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 48.dp, end = 48.dp, top = 16.dp, bottom = 8.dp)
    ) {
        Text(
            text = stringResource(R.string.seasonal_thematic_collection),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = if (isMonochrome) tv.medusa.app.ui.theme.TvPalette.TextSecondaryCool else eventAccent,
            letterSpacing = 1.4.sp
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = event.title,
            style = MaterialTheme.typography.headlineLarge.copy(
                fontWeight = FontWeight.Bold,
                fontSize = 32.sp,
                lineHeight = 38.sp,
                letterSpacing = (-0.5).sp,
                shadow = Shadow(
                    color = Color(0xCC000000),
                    blurRadius = 12f,
                    offset = Offset(0f, 2f)
                )
            ),
            color = TextPrimary
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = event.subtitle,
            style = MaterialTheme.typography.bodyMedium.copy(
                lineHeight = 22.sp
            ),
            fontSize = 14.sp,
            color = tv.medusa.app.ui.theme.TvPalette.TextMuted,
            modifier = Modifier.fillMaxWidth(0.75f)
        )
        Spacer(modifier = Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = pluralStringResource(R.plurals.seasonal_catalog_count, state.allCount, state.allCount),
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (isMonochrome) tv.medusa.app.ui.theme.TvPalette.TextSecondaryCool else eventAccent.copy(alpha = 0.9f)
            )
            if (state.isRefreshing) {
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    text = stringResource(R.string.seasonal_updating),
                    fontSize = 11.sp,
                    color = Color(0x99FFFFFF)
                )
            }
        }
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun SeasonalLanding(
    state: SeasonalUiState.Success,
    eventAccent: Color,
    accentColorKey: String,
    buttonStyleKey: String,
    isMonochrome: Boolean,
    onOpenAll: () -> Unit,
    onFormat: (tv.medusa.app.domain.model.MediaFormatFilter) -> Unit,
    onToggleHideWatched: () -> Unit,
    onDetailMedia: (String) -> Unit
) {
    LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 48.dp)) {
        item(key = "seasonal_heading") {
            SeasonalHeading(state = state, eventAccent = eventAccent, isMonochrome = isMonochrome)
        }
        item(key = "seasonal_filters") {
            FormatFilterBar(
                selected = state.format,
                onSelect = onFormat,
                accentColorKey = accentColorKey,
                buttonStyleKey = buttonStyleKey,
                isMonochrome = isMonochrome,
                hideWatched = state.hideWatched,
                onToggleHideWatched = onToggleHideWatched,
                modifier = Modifier.padding(bottom = 8.dp)
            )
        }
        lazyItems(state.sections, key = { it.title }) { section ->
            MediaRow(
                section = section,
                onItemClick = { item: MediaItem -> onDetailMedia(item.id) },
                onItemFocus = {}
            )
        }
        item(key = "seasonal_all_button") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 48.dp, end = 48.dp, top = 16.dp, bottom = 24.dp),
                horizontalArrangement = Arrangement.Center
            ) {
                Button(
                    onClick = onOpenAll,
                    scale = tv.medusa.app.ui.theme.TvChipDefaults.buttonScale(),
                    contentPadding = tv.medusa.app.ui.theme.TvChipDefaults.ContentPadding,
                    shape = ButtonDefaults.shape(tv.medusa.app.ui.theme.TvChipDefaults.Shape),
                    colors = ButtonDefaults.colors(
                        containerColor = if (isMonochrome) tv.medusa.app.ui.theme.TvPalette.GlassRaised else eventAccent.copy(alpha = 0.18f),
                        contentColor = TextPrimary,
                        focusedContainerColor = if (isMonochrome) TextPrimary else eventAccent,
                        focusedContentColor = tv.medusa.app.ui.theme.TvPalette.FocusInk
                    ),
                    border = tv.medusa.app.ui.theme.TvChipDefaults.buttonBorder(),
                    modifier = Modifier
                        .height(tv.medusa.app.ui.theme.TvChipDefaults.Height)
                        .handleTouchClick { onOpenAll() }
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Apps,
                        contentDescription = null,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.common_view_all_count, state.allCount),
                        style = tv.medusa.app.ui.theme.TvChipDefaults.textStyle
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun SeasonalAllGrid(
    state: SeasonalUiState.Success,
    eventAccent: Color,
    accentColorKey: String,
    buttonStyleKey: String,
    isMonochrome: Boolean,
    onBackToLanding: () -> Unit,
    onLoadMore: () -> Unit,
    onFormat: (tv.medusa.app.domain.model.MediaFormatFilter) -> Unit,
    onToggleHideWatched: () -> Unit,
    onDetailMedia: (String) -> Unit
) {
    val gridState = rememberLazyGridState()
    val context = LocalContext.current
    val isTouchDevice = remember(context) { DeviceUtils.isTouchDevice(context) }

    var sortOption by rememberSaveable { mutableStateOf(CatalogSortOption.DEFAULT) }
    val sortedItems = remember(state.items, sortOption) {
        sortOption.sort(state.items)
    }

    LaunchedEffect(sortOption) {
        try { gridState.scrollToItem(0) } catch (_: Exception) {}
    }

    val prefetchUrls = remember(sortedItems) { sortedItems.map { it.posterUrl } }
    PrefetchGridImages(gridState = gridState, imageUrls = prefetchUrls)

    LaunchedEffect(state.items.size, state.hasMoreAll, state.isLoadingAll) {
        snapshotFlow { gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0 }
            .collect { lastVisible ->
                if (!state.isLoadingAll && state.hasMoreAll && lastVisible >= state.items.size - 8) {
                    onLoadMore()
                }
            }
    }

    LazyVerticalGrid(
        state = gridState,
        columns = GridCells.Adaptive(minSize = 145.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        contentPadding = PaddingValues(start = 48.dp, end = 48.dp, bottom = 48.dp),
        modifier = Modifier
            .fillMaxSize()
            .dpadVerticalFastScroll(gridState)
    ) {
        item(key = "seasonal_heading_all", span = { GridItemSpan(maxLineSpan) }) {
            SeasonalHeading(state = state, eventAccent = eventAccent, isMonochrome = isMonochrome)
        }
        item(key = "seasonal_filters_all", span = { GridItemSpan(maxLineSpan) }) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                FormatFilterBar(
                    selected = state.format,
                    onSelect = onFormat,
                    accentColorKey = accentColorKey,
                    buttonStyleKey = buttonStyleKey,
                    isMonochrome = isMonochrome,
                    hideWatched = state.hideWatched,
                    onToggleHideWatched = onToggleHideWatched,
                    contentPadding = PaddingValues(vertical = 4.dp),
                    modifier = Modifier.weight(1f, fill = false)
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CatalogSortButton(
                        currentSort = sortOption,
                        onSortSelected = { sortOption = it },
                        accentColorKey = accentColorKey,
                        isMonochrome = isMonochrome
                    )
                    if (isTouchDevice) {
                        TvBackButton(
                            onClick = onBackToLanding,
                            isMonochrome = isMonochrome
                        )
                    }
                }
            }
        }

        if (state.items.isEmpty() && state.isLoadingAll) {
            items(10) { index ->
                Box(
                    modifier = Modifier
                        .height(240.dp)
                        .background(tv.medusa.app.ui.theme.TvPalette.GlassSubtle, RoundedCornerShape(10.dp))
                )
            }
        } else {
            gridItems(items = sortedItems, key = { it.id }, contentType = { "media_card" }) { item ->
                MediaCard(item = item, onClick = { onDetailMedia(item.id) })
            }
            if (state.isLoadingAll) {
                item(key = "seasonal_loading_more", span = { GridItemSpan(maxLineSpan) }) {
                    Box(
                        modifier = Modifier.fillMaxWidth().padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) { JellyLoadingIndicator(size = 42.dp) }
                }
            }
        }
    }
}
