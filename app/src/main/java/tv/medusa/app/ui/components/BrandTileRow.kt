package tv.medusa.app.ui.components

import androidx.tv.material3.Text
import tv.medusa.app.data.local.INDICATOR_THEME_MONOCHROME
import tv.medusa.app.data.local.PLATFORM_LOGO_COLOR
import tv.medusa.app.data.local.PLATFORM_LOGO_MONOCHROME
import tv.medusa.app.data.model.StreamPlatform
import tv.medusa.app.ui.theme.LocalAccentColor
import tv.medusa.app.ui.theme.LocalIndicatorTheme
import tv.medusa.app.ui.theme.LocalIsMonochromeTheme
import tv.medusa.app.ui.theme.LocalPlatformLogoStyle
import tv.medusa.app.ui.theme.TvAccent
import tv.medusa.app.ui.theme.TvSpacing
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Card
import androidx.tv.material3.CardDefaults
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Text
import tv.medusa.app.ui.util.handleTouchClick
import tv.medusa.app.data.model.SUPPORTED_PLATFORMS
import tv.medusa.app.ui.theme.TextPrimary

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun BrandTileRow(
    onSelectBrand: (String) -> Unit,
    modifier: Modifier = Modifier,
    visiblePlatforms: Set<String>? = null,
    watchRegion: String? = null,
    title: String? = null
) {
    val platforms = remember(visiblePlatforms, watchRegion) {
        val base = if (visiblePlatforms != null) {
            SUPPORTED_PLATFORMS.filter { it.id in visiblePlatforms }
        } else {
            SUPPORTED_PLATFORMS
        }
        val region = watchRegion?.takeIf { it.isNotBlank() } ?: tv.medusa.app.data.remote.ApiConfig.TMDB_WATCH_REGION
        base.filter { it.isAvailableIn(region) }
    }

    var isRowFocused by remember { mutableStateOf(false) }
    var focusedIndex by remember { mutableIntStateOf(0) }
    val rowListState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()
    val firstFocusRequester = remember { FocusRequester() }

    BackHandler(
        enabled = isRowFocused && (
            rowListState.firstVisibleItemIndex > 0 ||
                rowListState.firstVisibleItemScrollOffset > 0 ||
                focusedIndex > 0
            )
    ) {
        coroutineScope.launch {
            rowListState.animateScrollToItem(0)
            delay(40)
            runCatching { firstFocusRequester.requestFocus() }
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp)
            .onFocusChanged { isRowFocused = it.hasFocus }
    ) {
        if (!title.isNullOrBlank()) {
            Text(
                text = title,
                style = tv.medusa.app.ui.theme.CinematicTypography.SectionTitle,
                color = tv.medusa.app.ui.theme.TextPrimary,
                modifier = Modifier.padding(
                    horizontal = TvSpacing.ScreenSafeHorizontal,
                    vertical = 6.dp
                )
            )
        }

        LazyRow(
            state = rowListState,
            modifier = Modifier
                .fillMaxWidth()
                .focusRestorer(),
            contentPadding = PaddingValues(horizontal = TvSpacing.ScreenSafeHorizontal),
            horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally)
        ) {
            itemsIndexed(
                items = platforms,
                key = { _, it -> it.id },
                contentType = { _, _ -> "brand_card" }
            ) { index, platform ->
                BrandCard(
                    brand = platform,
                    onClick = { onSelectBrand(platform.id) },
                    modifier = Modifier
                        .onFocusChanged { if (it.isFocused) focusedIndex = index }
                        .then(if (index == 0) Modifier.focusRequester(firstFocusRequester) else Modifier)
                )
            }
        }
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun BrandCard(
    brand: StreamPlatform,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var isFocused by remember { mutableStateOf(false) }
    val logoStyle = LocalPlatformLogoStyle.current
    val indicatorTheme = LocalIndicatorTheme.current
    val isMonochrome = LocalIsMonochromeTheme.current ||
            logoStyle == PLATFORM_LOGO_MONOCHROME ||
            (logoStyle == PLATFORM_LOGO_COLOR && indicatorTheme == INDICATOR_THEME_MONOCHROME)

    val iconRes = if (isMonochrome) brand.iconMonoRes else brand.iconRes

    val accentKey = LocalAccentColor.current
    val accentColor = TvAccent.getColor(accentKey)
    val focusColor = if (isMonochrome) TextPrimary else accentColor

    val isAqua = tv.medusa.app.ui.theme.LocalIsAquaTheme.current
    val cardShape = RoundedCornerShape(if (isAqua) 12.dp else 10.dp)
    val cardBg = if (isAqua) {
        if (isFocused) {
            androidx.compose.ui.graphics.Brush.verticalGradient(
                listOf(Color(0x9900B4D8), Color(0x99062C42))
            )
        } else {
            androidx.compose.ui.graphics.Brush.verticalGradient(
                listOf(Color(0xB80A263A), Color(0xC2051523))
            )
        }
    } else {
        val c = if (isFocused) tv.medusa.app.ui.theme.AbyssSurfaceElevated else tv.medusa.app.ui.theme.TvPalette.SurfaceCard
        androidx.compose.ui.graphics.Brush.verticalGradient(listOf(c, c))
    }
    val cardBorder = if (isAqua) {
        if (isFocused) {
            androidx.compose.ui.graphics.Brush.linearGradient(
                listOf(Color(0xF0FFFFFF), Color(0x5500D2FF), Color(0x778BFFFF))
            )
        } else {
            androidx.compose.ui.graphics.Brush.linearGradient(
                listOf(Color(0x368BFFFF), Color(0x0E00D2FF), Color(0x1C8BFFFF))
            )
        }
    } else {
        androidx.compose.ui.graphics.Brush.verticalGradient(
            listOf(if (isFocused) focusColor else Color.Transparent, if (isFocused) focusColor else Color.Transparent)
        )
    }

    Card(
        onClick = onClick,
        colors = CardDefaults.colors(
            containerColor = Color.Transparent,
            focusedContainerColor = Color.Transparent
        ),
        scale = CardDefaults.scale(scale = 1.0f, focusedScale = 1.0f),
        modifier = modifier
            .handleTouchClick { onClick() }
            .width(136.dp)
            .height(64.dp)
            .onFocusChanged { isFocused = it.isFocused }
            .clip(cardShape)
            .border(if (isFocused) 1.3.dp else 0.85.dp, cardBorder, cardShape)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(cardBg)
                .padding(horizontal = 14.dp, vertical = 8.dp)
        ) {
            Image(
                painter = painterResource(id = iconRes),
                contentDescription = brand.name,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .align(Alignment.Center)
            )
        }
    }
}
