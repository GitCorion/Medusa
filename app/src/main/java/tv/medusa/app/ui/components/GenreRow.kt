package tv.medusa.app.ui.components

import androidx.compose.ui.graphics.Brush
import tv.medusa.app.ui.theme.CinematicTypography
import tv.medusa.app.ui.theme.TextPrimary
import tv.medusa.app.ui.theme.TextSecondary
import tv.medusa.app.ui.theme.LocalAccentColor
import tv.medusa.app.ui.theme.LocalIsMonochromeTheme
import tv.medusa.app.ui.theme.TvAccent
import tv.medusa.app.ui.theme.TvChipDefaults
import tv.medusa.app.ui.theme.TvCornerRadius
import tv.medusa.app.ui.theme.TvSpacing
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import tv.medusa.app.ui.util.handleTouchClick
import tv.medusa.app.R

@OptIn(ExperimentalTvMaterial3Api::class, ExperimentalComposeUiApi::class)
@Composable
fun GenreRow(
    genres: List<String>,
    onSelectGenre: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    if (genres.isEmpty()) return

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
            .padding(vertical = 10.dp)
            .onFocusChanged { isRowFocused = it.hasFocus }
    ) {
        val isMonochrome = LocalIsMonochromeTheme.current
        val accentKey = LocalAccentColor.current
        val focusColor = if (isMonochrome) TextPrimary else TvAccent.getColor(accentKey)

        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = TvSpacing.ScreenSafeHorizontal, vertical = 6.dp)
        ) {
            Text(
                text = stringResource(R.string.genre_favorites_title),
                style = CinematicTypography.SectionTitle,
                color = TextPrimary
            )
        }

        if (!tv.medusa.app.ui.theme.LocalIsAquaTheme.current) {
            LazyRow(
                state = rowListState,
                contentPadding = PaddingValues(horizontal = TvSpacing.ScreenSafeHorizontal, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.focusRestorer()
            ) {
                itemsIndexed(
                    items = genres,
                    key = { _, it -> it },
                    contentType = { _, _ -> "genre_chip" }
                ) { index, genre ->
                    GenreChip(
                        genreName = genre,
                        onClick = { onSelectGenre(genre) },
                        modifier = Modifier
                            .onFocusChanged { if (it.isFocused) focusedIndex = index }
                            .then(if (index == 0) Modifier.focusRequester(firstFocusRequester) else Modifier)
                    )
                }
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = TvSpacing.ScreenSafeHorizontal, vertical = 6.dp)
            ) {
                LiquidLensBar(
                    contentPadding = PaddingValues(4.dp),
                    horizontalSpacing = 3.dp
                ) {
                    genres.forEach { genre ->
                        LiquidLensItem(
                            key = genre,
                            activeColor = focusColor,
                            height = TvChipDefaults.Height,
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            modifier = Modifier.handleTouchClick { onSelectGenre(genre) },
                            onClick = { onSelectGenre(genre) }
                        ) { tint, focused ->
                            Text(
                                text = genre,
                                color = tint,
                                style = TvChipDefaults.textStyle.copy(
                                    fontSize = 12.sp,
                                    fontWeight = if (focused) FontWeight.Bold else FontWeight.SemiBold,
                                    letterSpacing = 0.2.sp
                                ),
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

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun GenreChip(
    genreName: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isMonochrome = LocalIsMonochromeTheme.current
    val accentKey = LocalAccentColor.current
    val focusColor = if (isMonochrome) TextPrimary else TvAccent.getColor(accentKey)
    val focusContent = if (isMonochrome) tv.medusa.app.ui.theme.TvPalette.FocusInk else TvAccent.getFocusedContentColor(accentKey)

    Surface(
        onClick = onClick,
        modifier = modifier.handleTouchClick { onClick() },
        shape = ClickableSurfaceDefaults.shape(shape = TvChipDefaults.Shape),
        scale = TvChipDefaults.scale(),
        colors = TvChipDefaults.colors(
            isSelected = false,
            isMonochrome = isMonochrome,
            focusColor = focusColor,
            focusContent = focusContent
        ),
        border = TvChipDefaults.border()
    ) {
        Box(
            modifier = Modifier
                .height(TvChipDefaults.Height)
                .padding(horizontal = TvChipDefaults.HorizontalPadding),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = genreName,
                style = TvChipDefaults.textStyle.copy(
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.2.sp
                )
            )
        }
    }
}
