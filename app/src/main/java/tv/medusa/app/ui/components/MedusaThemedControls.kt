package tv.medusa.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Border
import androidx.tv.material3.Button
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.ExperimentalTvMaterial3Api
import tv.medusa.app.ui.theme.LocalIsAquaTheme
import tv.medusa.app.ui.theme.TextPrimary

/**
 * Single-source-of-truth themed button adapter.
 *
 * Call sites declare `onClick`, `enabled`, `focusRequester`, and `content` ONCE.
 * Automatically renders:
 *  - Exact classic TV Material3 [Button] when `!LocalIsAquaTheme.current`
 *    (matching `deb439b` verbatim).
 *  - Submerged [LiquidLensSurface] water glass when `LocalIsAquaTheme.current`.
 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun MedusaThemedButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    isActive: Boolean = false,
    activeColor: Color = Color(0xFF8BFFFF),
    aquaHeight: Dp? = 42.dp,
    aquaWidth: Dp? = null,
    aquaShape: Shape = RoundedCornerShape(50),
    aquaPadding: PaddingValues = PaddingValues(horizontal = 18.dp),
    aquaArrangement: Arrangement.Horizontal = Arrangement.Center,
    classicContainerColor: Color = Color(0x18FFFFFF),
    classicContentColor: Color = TextPrimary,
    classicFocusedContainerColor: Color = activeColor,
    classicFocusedContentColor: Color = Color(0xFF04060A),
    classicDisabledContainerColor: Color = Color(0x14FFFFFF),
    classicDisabledContentColor: Color = Color(0xFFA1A1AA),
    classicShape: Shape = RoundedCornerShape(12.dp),
    classicPadding: PaddingValues = PaddingValues(horizontal = 18.dp, vertical = 11.dp),
    classicBorder: Border = Border.None,
    classicFocusedBorder: Border = Border.None,
    classicButtonBorder: androidx.tv.material3.ButtonBorder? = null,
    classicScale: Float = 1.0f,
    classicFocusedScale: Float = 1.0f,
    classicHeight: Dp? = null,
    classicFillMaxWidth: Boolean = false,
    classicHorizontalArrangement: Arrangement.Horizontal = Arrangement.Center,
    focusRequester: FocusRequester? = null,
    onFocusChange: ((Boolean) -> Unit)? = null,
    content: @Composable RowScope.(contentColor: Color, isFocused: Boolean, isAqua: Boolean) -> Unit
) {
    val isAqua = LocalIsAquaTheme.current
    if (isAqua) {
        LiquidLensSurface(
            onClick = onClick,
            enabled = enabled,
            isActive = isActive,
            activeColor = activeColor,
            height = aquaHeight,
            width = aquaWidth,
            shape = aquaShape,
            contentPadding = aquaPadding,
            horizontalArrangement = aquaArrangement,
            focusRequester = focusRequester,
            onFocusChange = onFocusChange,
            modifier = modifier
        ) { tint, focused ->
            content(if (focused) Color.White else tint, focused, true)
        }
    } else {
        var isFocused by remember { mutableStateOf(false) }
        val resolvedColor = when {
            !enabled -> classicDisabledContentColor
            isFocused -> classicFocusedContentColor
            else -> classicContentColor
        }
        val btnMod = modifier
            .then(if (classicHeight != null) Modifier.height(classicHeight) else Modifier)
            .then(if (classicFillMaxWidth) Modifier.fillMaxWidth() else Modifier)
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            .onFocusChanged {
                isFocused = it.isFocused
                onFocusChange?.invoke(it.isFocused)
            }

        Button(
            onClick = onClick,
            enabled = enabled,
            contentPadding = classicPadding,
            scale = ButtonDefaults.scale(scale = classicScale, focusedScale = classicFocusedScale),
            colors = ButtonDefaults.colors(
                containerColor = classicContainerColor,
                contentColor = classicContentColor,
                focusedContainerColor = classicFocusedContainerColor,
                focusedContentColor = classicFocusedContentColor,
                disabledContainerColor = classicDisabledContainerColor,
                disabledContentColor = classicDisabledContentColor
            ),
            border = classicButtonBorder ?: ButtonDefaults.border(
                border = classicBorder,
                focusedBorder = classicFocusedBorder
            ),
            shape = ButtonDefaults.shape(classicShape),
            modifier = btnMod
        ) {
            Row(
                modifier = if (classicFillMaxWidth) Modifier.fillMaxWidth() else Modifier,
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = classicHorizontalArrangement
            ) {
                content(resolvedColor, isFocused, false)
            }
        }
    }
}
