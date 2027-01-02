package tv.medusa.app.ui.screens.medusa

import kotlinx.coroutines.yield
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import tv.medusa.app.ui.theme.CyanBioluminescent
import tv.medusa.app.ui.theme.DmSansFamily
import tv.medusa.app.ui.theme.TvChipDefaults
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Surface
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Icon
import androidx.tv.material3.Text

/**
 * Rail horizontal minimalista y sobrio de temáticas para TV.
 * Sin cabeceras redundantes ("temáticas afines sobra"), sin puntos de colores ni números.
 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun MedusaTagRail(
    tags: List<MedusaMosaicTag>,
    onTagClick: (MedusaMosaicTag) -> Unit,
    modifier: Modifier = Modifier,
    firstPillFocusRequester: FocusRequester? = null,
    isMonochrome: Boolean = false,
    accentColor: Color = CyanBioluminescent,
    onTagFocused: (MedusaMosaicTag) -> Unit = {}
) {
    val listState = rememberLazyListState()
    val focusRequesters = remember { mutableMapOf<String, FocusRequester>() }

    var focusedTagId by remember { mutableStateOf<String?>(null) }
    var focusedIndex by remember { mutableIntStateOf(0) }
    var isRailFocused by remember { mutableStateOf(false) }
    var clickCount by remember { mutableIntStateOf(0) }
    var userJustClickedTag by remember { mutableStateOf(false) }

    // Red de seguridad de foco: cuando la lista de candidatas cambia tras pulsar un tag,
    // asegurar que el foco permanece en el rail sobre la etiqueta que ocupa la siguiente posición disponible,
    // sin escapar jamás a TvTopBar ni a otros contenedores.
    LaunchedEffect(tags, clickCount) {
        if (tags.isNotEmpty() && (isRailFocused || userJustClickedTag)) {
            userJustClickedTag = false
            isRailFocused = true
            val targetIndex = focusedIndex.coerceIn(0, tags.lastIndex)
            val targetTag = tags[targetIndex]
            focusedTagId = targetTag.id
            focusedIndex = targetIndex

            // Intento 1: Inmediato si el nodo ya está compuesto
            try {
                firstPillFocusRequester?.requestFocus()
            } catch (_: Exception) {}

            // Intento 2: Ceder un ciclo de despacho para que Compose termine el layout
            // y vincule los modificadores a los nuevos nodos de la LazyRow
            yield()

            try {
                firstPillFocusRequester?.requestFocus()
            } catch (_: Exception) {
                try {
                    focusRequesters[targetTag.id]?.requestFocus()
                } catch (_: Exception) {}
            }

            try {
                listState.animateScrollToItem(targetIndex)
            } catch (_: Exception) {}
        }
    }

    LazyRow(
        state = listState,
        modifier = modifier
            .fillMaxWidth()
            .height(44.dp)
            .onFocusChanged {
                isRailFocused = it.hasFocus
            },
        contentPadding = PaddingValues(horizontal = 48.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        itemsIndexed(
            items = tags,
            key = { _, tag -> tag.id },
            contentType = { _, _ -> "tag_pill" }
        ) { index, tag ->
            val itemRequester = focusRequesters.getOrPut(tag.id) { FocusRequester() }

            val targetFocusIndex = focusedIndex.coerceIn(0, (tags.size - 1).coerceAtLeast(0))
            val pillModifier = Modifier
                .focusRequester(itemRequester)
                .then(
                    if (index == targetFocusIndex && firstPillFocusRequester != null) {
                        Modifier.focusRequester(firstPillFocusRequester)
                    } else Modifier
                )

            MedusaTagPill(
                tag = tag,
                onClick = {
                    userJustClickedTag = true
                    clickCount++
                    val nextIndex = if (index < tags.size - 1) index else (index - 1).coerceAtLeast(0)
                    focusedIndex = nextIndex
                    val nextTag = tags.getOrNull(nextIndex)
                    if (nextTag != null) {
                        focusedTagId = nextTag.id
                    }
                    onTagClick(tag)
                },
                modifier = pillModifier,
                isMonochrome = isMonochrome,
                accentColor = accentColor,
                onFocusChange = { focused ->
                    if (focused) {
                        isRailFocused = true
                        focusedTagId = tag.id
                        focusedIndex = index
                        onTagFocused(tag)
                    }
                }
            )
        }
    }
}

/**
 * Píldora de temática sobria, minimalista y elegante para Android TV.
 * Cero puntos de colores, cero números: pura tipografía y cristal obsidian.
 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun MedusaTagPill(
    tag: MedusaMosaicTag,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isMonochrome: Boolean = false,
    accentColor: Color = CyanBioluminescent,
    onFocusChange: (Boolean) -> Unit = {}
) {
    if (!tv.medusa.app.ui.theme.LocalIsAquaTheme.current) {
        Surface(
            onClick = onClick,
            shape = ClickableSurfaceDefaults.shape(shape = TvChipDefaults.Shape),
            scale = TvChipDefaults.scale(),
            colors = TvChipDefaults.colors(
                isSelected = tag.isSelected,
                isMonochrome = isMonochrome,
                focusColor = accentColor,
                focusContent = tv.medusa.app.ui.theme.TvPalette.FocusInk
            ),
            border = TvChipDefaults.border(),
            modifier = modifier.onFocusChanged { onFocusChange(it.isFocused) }
        ) {
            Box(
                modifier = Modifier
                    .height(TvChipDefaults.Height)
                    .padding(horizontal = TvChipDefaults.HorizontalPadding),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    if (tag.isSelected) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = null,
                            modifier = Modifier.size(13.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                    }
                    Text(
                        text = tag.label,
                        style = TvChipDefaults.textStyle,
                        fontWeight = if (tag.isSelected) FontWeight.Bold else FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
        return
    }

    tv.medusa.app.ui.components.LiquidLensSurface(
        onClick = onClick,
        isActive = tag.isSelected,
        activeColor = accentColor,
        height = TvChipDefaults.Height,
        contentPadding = PaddingValues(horizontal = 16.dp),
        onFocusChange = onFocusChange,
        modifier = modifier
    ) { tint, focused ->
        if (tag.isSelected) {
            Icon(
                imageVector = Icons.Rounded.Check,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(13.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
        }
        Text(
            text = tag.label,
            color = tint,
            style = TvChipDefaults.textStyle,
            fontWeight = if (tag.isSelected || focused) FontWeight.Bold else FontWeight.SemiBold,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}
