package tv.medusa.app.ui.util

import android.os.SystemClock
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type

/**
 * Throttles sustained D-Pad UP/DOWN repeat bursts on long vertical TV lists and grids so
 * focus traversal does not queue excessive layout/focus passes on entry-level Android TV sticks.
 */
fun Modifier.dpadVerticalFastScroll(
    gridState: LazyGridState,
    repeatIntervalMs: Long = 70L
): Modifier = composed {
    var lastVerticalRepeatMs by remember(gridState) { mutableLongStateOf(0L) }
    this.onPreviewKeyEvent { event ->
        if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
        val isVertical = event.key == Key.DirectionUp || event.key == Key.DirectionDown
        if (!isVertical) return@onPreviewKeyEvent false

        val repeatCount = event.nativeKeyEvent.repeatCount
        if (repeatCount == 0) {
            lastVerticalRepeatMs = SystemClock.uptimeMillis()
            return@onPreviewKeyEvent false
        }

        val now = SystemClock.uptimeMillis()
        if (now - lastVerticalRepeatMs < repeatIntervalMs) {
            return@onPreviewKeyEvent true
        }
        lastVerticalRepeatMs = now
        false
    }
}

fun Modifier.dpadVerticalFastScroll(
    listState: LazyListState,
    repeatIntervalMs: Long = 70L
): Modifier = composed {
    var lastVerticalRepeatMs by remember(listState) { mutableLongStateOf(0L) }
    this.onPreviewKeyEvent { event ->
        if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
        val isVertical = event.key == Key.DirectionUp || event.key == Key.DirectionDown
        if (!isVertical) return@onPreviewKeyEvent false

        val repeatCount = event.nativeKeyEvent.repeatCount
        if (repeatCount == 0) {
            lastVerticalRepeatMs = SystemClock.uptimeMillis()
            return@onPreviewKeyEvent false
        }

        val now = SystemClock.uptimeMillis()
        if (now - lastVerticalRepeatMs < repeatIntervalMs) {
            return@onPreviewKeyEvent true
        }
        lastVerticalRepeatMs = now
        false
    }
}
