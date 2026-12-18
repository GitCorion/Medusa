package tv.medusa.app.ui.util

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.platform.LocalContext
import coil.imageLoader
import coil.request.ImageRequest
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged

private const val PREFETCH_DEBOUNCE_MS = 120L

/**
 * Look-ahead offscreen image prefetch for horizontal TV shelves.
 * Enqueues upcoming card images in Coil without duplicating work across scroll ticks.
 */
@OptIn(FlowPreview::class)
@Composable
fun PrefetchRowImages(
    listState: LazyListState,
    imageUrls: List<String?>,
    lookAhead: Int = 5,
    widthPx: Int = 300,
    heightPx: Int = 450
) {
    val context = LocalContext.current
    val prefetched = remember(imageUrls) { HashSet<String>(imageUrls.size.coerceAtLeast(8)) }
    val lowResource = remember(context) { tv.medusa.app.util.DeviceUtils.isLowResourceDevice(context) }

    LaunchedEffect(listState, imageUrls) {
        if (imageUrls.isEmpty()) return@LaunchedEffect
        snapshotFlow { listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1 }
            .distinctUntilChanged()
            .debounce(PREFETCH_DEBOUNCE_MS)
            .collect { lastVisible ->
                if (lastVisible < 0) return@collect
                val start = (lastVisible + 1).coerceAtLeast(0)
                val end = (lastVisible + lookAhead).coerceAtMost(imageUrls.lastIndex)
                if (start > end) return@collect

                val loader = context.imageLoader
                for (i in start..end) {
                    val url = imageUrls[i]?.takeIf { it.isNotBlank() } ?: continue
                    if (!prefetched.add(url)) continue
                    loader.enqueue(
                        ImageRequest.Builder(context)
                            .data(url)
                            .size(widthPx, heightPx)
                            .allowRgb565(lowResource)
                            .build()
                    )
                }
            }
    }
}

/**
 * Look-ahead offscreen image prefetch for vertical catalog grids.
 */
@OptIn(FlowPreview::class)
@Composable
fun PrefetchGridImages(
    gridState: LazyGridState,
    imageUrls: List<String?>,
    headerItemCount: Int = 2,
    lookAhead: Int = 10,
    widthPx: Int = 300,
    heightPx: Int = 450
) {
    val context = LocalContext.current
    val prefetched = remember(imageUrls) { HashSet<String>(imageUrls.size.coerceAtLeast(16)) }
    val lowResource = remember(context) { tv.medusa.app.util.DeviceUtils.isLowResourceDevice(context) }

    LaunchedEffect(gridState, imageUrls) {
        if (imageUrls.isEmpty()) return@LaunchedEffect
        snapshotFlow { gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1 }
            .distinctUntilChanged()
            .debounce(PREFETCH_DEBOUNCE_MS)
            .collect { lastVisible ->
                val adjustedLast = lastVisible - headerItemCount
                if (adjustedLast < -1) return@collect
                val start = (adjustedLast + 1).coerceAtLeast(0)
                val end = (adjustedLast + lookAhead).coerceAtMost(imageUrls.lastIndex)
                if (start > end) return@collect

                val loader = context.imageLoader
                for (i in start..end) {
                    val url = imageUrls[i]?.takeIf { it.isNotBlank() } ?: continue
                    if (!prefetched.add(url)) continue
                    loader.enqueue(
                        ImageRequest.Builder(context)
                            .data(url)
                            .size(widthPx, heightPx)
                            .allowRgb565(lowResource)
                            .build()
                    )
                }
            }
    }
}
