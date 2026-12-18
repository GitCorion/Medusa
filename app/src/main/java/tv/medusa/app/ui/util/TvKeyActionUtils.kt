package tv.medusa.app.ui.util

import android.view.KeyEvent as AndroidKeyEvent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.onPreviewKeyEvent

internal fun isTvSelectKeyCode(keyCode: Int): Boolean =
    keyCode == AndroidKeyEvent.KEYCODE_DPAD_CENTER ||
        keyCode == AndroidKeyEvent.KEYCODE_ENTER ||
        keyCode == AndroidKeyEvent.KEYCODE_NUMPAD_ENTER ||
        keyCode == AndroidKeyEvent.KEYCODE_BUTTON_A

internal fun isTvBackKeyCode(keyCode: Int): Boolean =
    keyCode == AndroidKeyEvent.KEYCODE_BACK ||
        keyCode == AndroidKeyEvent.KEYCODE_ESCAPE

/**
 * Abre un menú contextual al pulsar el botón físico MENU del mando Android TV,
 * sin interferir con el foco ni requerir pulsación larga.
 */
fun Modifier.tvMenuShortcut(
    enabled: Boolean = true,
    onMenu: (() -> Unit)?
): Modifier = if (enabled && onMenu != null) {
    this.onPreviewKeyEvent { keyEvent ->
        val native = keyEvent.nativeKeyEvent
        if (native.keyCode == AndroidKeyEvent.KEYCODE_MENU) {
            if (native.action == AndroidKeyEvent.ACTION_DOWN && native.repeatCount == 0) {
                onMenu()
            }
            true
        } else {
            false
        }
    }
} else {
    this
}

/**
 * Protege un overlay recién abierto contra el `ACTION_UP` residual de la pulsación larga
 * (OK/Enter/Menu) que lo invocó, y gestiona `BACK`/`ESCAPE` de forma consistente.
 */
@Composable
fun Modifier.tvOverlayKeyGuard(
    suppressInitialSelectRelease: Boolean = true,
    onBack: () -> Unit
): Modifier {
    var acceptsSelectKey by remember { mutableStateOf(!suppressInitialSelectRelease) }
    var backPressedInside by remember { mutableStateOf(false) }

    return this.onPreviewKeyEvent { keyEvent ->
        val native = keyEvent.nativeKeyEvent

        if (isTvBackKeyCode(native.keyCode)) {
            when (native.action) {
                AndroidKeyEvent.ACTION_DOWN -> {
                    if (native.repeatCount == 0) {
                        backPressedInside = true
                    }
                }
                AndroidKeyEvent.ACTION_UP -> {
                    if (backPressedInside) {
                        backPressedInside = false
                        onBack()
                    }
                }
            }
            return@onPreviewKeyEvent true
        }

        if (isTvSelectKeyCode(native.keyCode) || native.keyCode == AndroidKeyEvent.KEYCODE_MENU) {
            if (native.action == AndroidKeyEvent.ACTION_DOWN && native.repeatCount == 0) {
                acceptsSelectKey = true
            }
            if (!acceptsSelectKey) {
                return@onPreviewKeyEvent true
            }
        }

        false
    }
}
