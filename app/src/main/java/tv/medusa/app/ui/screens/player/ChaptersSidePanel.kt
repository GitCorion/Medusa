package tv.medusa.app.ui.screens.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Surface
import coil.compose.AsyncImage
import java.util.Locale
import kotlinx.coroutines.delay
import tv.medusa.app.R
import tv.medusa.app.ui.theme.AbyssVoid
import tv.medusa.app.ui.theme.TextPrimary
import tv.medusa.app.ui.theme.TextSecondary
import tv.medusa.app.ui.theme.TvCornerRadius
import tv.medusa.app.ui.theme.TvPalette
import tv.medusa.app.ui.util.tvOverlayKeyGuard

/**
 * Integrated right-edge chapter selector matching PlayerCustomModalSheet:
 * soft directional gradient (0% blur), zero borders, scale 1.0f, contrast-safe focus text.
 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun ChaptersSidePanel(
    chapters: List<PlayerChapter>,
    currentPositionMs: Long,
    isMonochrome: Boolean,
    focusColor: Color,
    focusContent: Color,
    onSelectChapter: (PlayerChapter) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (chapters.isEmpty()) return

    val activeChapter = remember(chapters, currentPositionMs) {
        PlayerChapters.currentChapter(chapters, currentPositionMs)
    }
    val activeIdx = (activeChapter?.index ?: 0).coerceIn(0, chapters.lastIndex)
    val listState = rememberLazyListState()
    val activeFocusRequester = remember { FocusRequester() }

    LaunchedEffect(chapters, activeIdx) {
        listState.scrollToItem((activeIdx - 1).coerceAtLeast(0))
        delay(80L)
        runCatching { activeFocusRequester.requestFocus() }
    }

    val accent = if (isMonochrome) TextPrimary else focusColor
    val accentInk = if (isMonochrome) TvPalette.FocusInk else focusContent

    Box(
        modifier = modifier
            .fillMaxSize()
            .tvOverlayKeyGuard(onBack = onDismiss),
        contentAlignment = Alignment.CenterEnd
    ) {
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .width(420.dp)
                .background(
                    Brush.horizontalGradient(
                        colorStops = arrayOf(
                            0.00f to Color.Transparent,
                            0.22f to AbyssVoid.copy(alpha = 0.72f),
                            1.00f to AbyssVoid.copy(alpha = 0.92f)
                        )
                    )
                )
                .padding(start = 52.dp, end = 36.dp, top = 36.dp, bottom = 36.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = stringResource(R.string.player_chapters).uppercase(Locale.getDefault()),
                        style = MaterialTheme.typography.titleSmall.copy(
                            letterSpacing = 1.2.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = accent
                    )
                    Text(
                        text = "${activeIdx + 1} / ${chapters.size}",
                        style = MaterialTheme.typography.labelMedium,
                        color = TextSecondary
                    )
                }

                LazyColumn(
                    state = listState,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    contentPadding = PaddingValues(vertical = 4.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    itemsIndexed(chapters, key = { _, ch -> "${ch.index}_${ch.startMs}" }) { idx, chapter ->
                        val isCurrent = chapter.index == activeChapter?.index
                        val chapterTitle = chapter.name.ifBlank {
                            stringResource(R.string.player_chapter_fallback, idx + 1)
                        }
                        val progress = if (isCurrent) {
                            PlayerChapters.progressInChapter(chapter, currentPositionMs)
                        } else {
                            0f
                        }

                        var isFocused by remember { mutableStateOf(false) }
                        val titleColor = if (isFocused) accentInk else TextPrimary
                        val timeColor = if (isFocused) accentInk.copy(alpha = 0.80f) else TextSecondary

                        Surface(
                            onClick = { onSelectChapter(chapter) },
                            shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(10.dp)),
                            scale = ClickableSurfaceDefaults.scale(scale = 1.0f, focusedScale = 1.0f),
                            colors = ClickableSurfaceDefaults.colors(
                                containerColor = if (isCurrent) accent.copy(alpha = 0.16f) else Color.Transparent,
                                focusedContainerColor = accent,
                                contentColor = TextPrimary,
                                focusedContentColor = accentInk
                            ),
                            border = ClickableSurfaceDefaults.border(
                                border = Border.None,
                                focusedBorder = Border.None
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .onFocusChanged { isFocused = it.isFocused }
                                .then(if (isCurrent) Modifier.focusRequester(activeFocusRequester) else Modifier)
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    if (!chapter.thumbnailUrl.isNullOrBlank()) {
                                        Box(
                                            modifier = Modifier
                                                .width(92.dp)
                                                .height(52.dp)
                                                .clip(RoundedCornerShape(TvCornerRadius.BadgeMedium))
                                                .background(TvPalette.GlassRaised)
                                        ) {
                                            AsyncImage(
                                                model = chapter.thumbnailUrl,
                                                contentDescription = chapterTitle,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.fillMaxSize()
                                            )
                                        }
                                    }

                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Text(
                                            text = chapterTitle,
                                            style = MaterialTheme.typography.labelLarge.copy(
                                                fontWeight = if (isCurrent || isFocused) FontWeight.Bold else FontWeight.Medium
                                            ),
                                            color = titleColor,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = formatChapterTimestamp(chapter.startMs),
                                            style = MaterialTheme.typography.bodySmall.copy(
                                                fontFeatureSettings = "tnum"
                                            ),
                                            color = timeColor
                                        )
                                    }
                                }

                                if (isCurrent && progress > 0f) {
                                    LinearProgressIndicator(
                                        progress = { progress },
                                        color = if (isFocused) accentInk else accent,
                                        trackColor = if (isFocused) accentInk.copy(alpha = 0.25f) else TvPalette.GlassIdle,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(3.dp)
                                            .clip(RoundedCornerShape(TvCornerRadius.BadgeSmall))
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun formatChapterTimestamp(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val h = totalSec / 3600L
    val m = (totalSec % 3600L) / 60L
    val s = totalSec % 60L
    return if (h > 0) {
        String.format(Locale.US, "%d:%02d:%02d", h, m, s)
    } else {
        String.format(Locale.US, "%02d:%02d", m, s)
    }
}
