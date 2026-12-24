package tv.medusa.app.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import coil.compose.AsyncImage
import kotlinx.coroutines.launch
import tv.medusa.app.R
import tv.medusa.app.data.local.BUTTON_STYLE_TEXT_ONLY
import tv.medusa.app.ui.theme.AbyssSurface
import tv.medusa.app.ui.theme.AbyssVoid
import tv.medusa.app.ui.theme.AppWindowSize
import tv.medusa.app.ui.theme.LocalAppWindowSize
import tv.medusa.app.ui.theme.LocalButtonStyle
import tv.medusa.app.ui.theme.TextPrimary
import tv.medusa.app.ui.theme.TextSecondary
import tv.medusa.app.ui.theme.TvCornerRadius
import tv.medusa.app.ui.theme.TvPalette
import tv.medusa.app.ui.util.handleTouchClick
import tv.medusa.app.ui.util.tvOverlayKeyGuard
import tv.medusa.app.util.DeviceUtils

/**
 * Escena contextual TV-first a pantalla completa, alineada con DESIGN.md:
 * - Cero blur en tiempo real y cero cajas web flotantes centradas con bordes grises.
 * - Backdrop a sangre con doble gradiente abisal (#04060A) para máxima legibilidad a 3 metros.
 * - Columna izquierda de identidad/sinopsis y columna derecha de acciones limpias sin marcos.
 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun TvCinematicSceneOverlay(
    onDismiss: () -> Unit,
    backdropUrl: String? = null,
    suppressInitialSelectRelease: Boolean = true,
    actionsWidth: Dp = 400.dp,
    onPreviewKey: ((androidx.compose.ui.input.key.KeyEvent) -> Boolean)? = null,
    leftContent: @Composable ColumnScope.() -> Unit,
    rightContent: @Composable ColumnScope.() -> Unit
) {
    val context = LocalContext.current
    val isTouchDevice = remember(context) { DeviceUtils.isTouchDevice(context) }
    val windowSize = LocalAppWindowSize.current
    val isCompact = windowSize == AppWindowSize.COMPACT

    BackHandler(enabled = true) { onDismiss() }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            dismissOnBackPress = true,
            dismissOnClickOutside = true,
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(AbyssVoid.copy(alpha = 0.72f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) { onDismiss() }
                .tvOverlayKeyGuard(
                    suppressInitialSelectRelease = suppressInitialSelectRelease,
                    onBack = onDismiss
                )
                .then(
                    if (onPreviewKey != null) {
                        Modifier.onPreviewKeyEvent { onPreviewKey(it) }
                    } else {
                        Modifier
                    }
                ),
            contentAlignment = Alignment.Center
        ) {
            val sheetShape = RoundedCornerShape(TvCornerRadius.Dialog)
            val sheetModifier = Modifier
                .padding(horizontal = if (isCompact) 16.dp else 48.dp, vertical = if (isCompact) 20.dp else 36.dp)
                .widthIn(max = 1040.dp)
                .heightIn(max = 600.dp)
                .clip(sheetShape)
                .background(AbyssSurface.copy(alpha = 0.94f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) {}

            Box(modifier = sheetModifier) {
                if (!backdropUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = backdropUrl,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        alignment = Alignment.Center,
                        modifier = Modifier.matchParentSize()
                    )
                    // Subtle AbyssSurface veil preserving underlying sheet legibility (0% blur)
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .drawWithCache {
                                val horizontal = Brush.horizontalGradient(
                                    colorStops = arrayOf(
                                        0.00f to AbyssSurface.copy(alpha = 0.95f),
                                        0.52f to AbyssSurface.copy(alpha = 0.88f),
                                        1.00f to AbyssSurface.copy(alpha = 0.96f)
                                    )
                                )
                                val vertical = Brush.verticalGradient(
                                    colorStops = arrayOf(
                                        0.00f to AbyssSurface.copy(alpha = 0.65f),
                                        0.50f to AbyssSurface.copy(alpha = 0.25f),
                                        1.00f to AbyssSurface.copy(alpha = 0.88f)
                                    )
                                )
                                onDrawBehind {
                                    drawRect(brush = horizontal)
                                    drawRect(brush = vertical)
                                }
                            }
                    )
                }

                if (isCompact) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 24.dp, vertical = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(20.dp)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            content = leftContent
                        )
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            content = rightContent
                        )
                    }
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 40.dp, vertical = 34.dp),
                        horizontalArrangement = Arrangement.spacedBy(40.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                            content = leftContent
                        )

                        Column(
                            modifier = Modifier
                                .width(actionsWidth)
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            content = rightContent
                        )
                    }
                }

                if (isTouchDevice) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(start = 18.dp, top = 16.dp)
                            .size(36.dp)
                            .clip(RoundedCornerShape(TvCornerRadius.BadgeMedium))
                            .background(TvPalette.GlassIdle)
                            .focusProperties { canFocus = false }
                            .handleTouchClick { onDismiss() },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.common_back),
                            tint = TextPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

/**
 * Texto de sinopsis enfocable y desplazable con D-Pad arriba/abajo dentro de una escena contextual,
 * evitando truncar descripciones largas a 3 líneas como en un modal web.
 */
@Composable
fun TvSceneScrollableSynopsis(
    text: String,
    rightFocusRequester: FocusRequester? = null,
    focusColor: Color = TextPrimary,
    maxHeight: Dp = 190.dp,
    modifier: Modifier = Modifier
) {
    val scrollState = rememberScrollState()
    val scope = rememberCoroutineScope()
    var isFocused by remember { mutableStateOf(false) }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(max = maxHeight)
            .then(
                if (rightFocusRequester != null) {
                    Modifier.focusProperties { right = rightFocusRequester }
                } else {
                    Modifier
                }
            )
            .clip(RoundedCornerShape(10.dp))
            .then(
                if (isFocused) {
                    Modifier
                        .background(TvPalette.GlassSubtle)
                        .border(1.dp, focusColor.copy(alpha = 0.55f), RoundedCornerShape(10.dp))
                } else {
                    Modifier
                }
            )
            .focusable()
            .onFocusChanged { isFocused = it.isFocused }
            .onPreviewKeyEvent { ev ->
                if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when {
                    ev.key == Key.DirectionDown && scrollState.value < scrollState.maxValue -> {
                        scope.launch {
                            scrollState.animateScrollTo(
                                (scrollState.value + 180).coerceAtMost(scrollState.maxValue)
                            )
                        }
                        true
                    }
                    ev.key == Key.DirectionUp && scrollState.value > 0 -> {
                        scope.launch {
                            scrollState.animateScrollTo((scrollState.value - 180).coerceAtLeast(0))
                        }
                        true
                    }
                    else -> false
                }
            }
            .padding(if (isFocused) 10.dp else 0.dp)
            .verticalScroll(scrollState)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium.copy(
                lineHeight = 22.sp
            ),
            color = TvPalette.TextMuted
        )
    }
}

/**
 * Fila de acción TV-first sin bordes en reposo: relleno sólido del acento al recibir foco,
 * escala 1.0f fija y soporte táctil integrado.
 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun TvSceneActionRow(
    label: String,
    icon: ImageVector,
    focusColor: Color,
    focusContent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    isSelected: Boolean = false,
    enabled: Boolean = true,
    iconTint: Color? = null,
    trailingIcon: ImageVector? = null,
    trailingBadge: String? = null
) {
    var isFocused by remember { mutableStateOf(false) }
    val showIcons = LocalButtonStyle.current != BUTTON_STYLE_TEXT_ONLY

    val containerColor = when {
        isSelected -> focusColor.copy(alpha = 0.16f)
        else -> TvPalette.GlassSubtle
    }
    val activeIconTint = when {
        !enabled -> TextSecondary.copy(alpha = 0.45f)
        isFocused -> focusContent
        iconTint != null -> iconTint
        isSelected -> focusColor
        else -> TextPrimary
    }
    val activeTextColor = when {
        !enabled -> TextSecondary.copy(alpha = 0.45f)
        isFocused -> focusContent
        else -> TextPrimary
    }
    val activeSubColor = when {
        !enabled -> TextSecondary.copy(alpha = 0.35f)
        isFocused -> focusContent.copy(alpha = 0.80f)
        else -> TextSecondary
    }

    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(10.dp)),
        scale = ClickableSurfaceDefaults.scale(scale = 1.0f, focusedScale = 1.0f),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = containerColor,
            contentColor = TextPrimary,
            focusedContainerColor = focusColor,
            focusedContentColor = focusContent,
            disabledContainerColor = Color(0x0AFFFFFF),
            disabledContentColor = TextSecondary.copy(alpha = 0.45f)
        ),
        border = ClickableSurfaceDefaults.border(
            border = Border.None,
            focusedBorder = Border.None
        ),
        modifier = modifier
            .fillMaxWidth()
            .onFocusChanged { isFocused = it.isFocused }
            .handleTouchClick(enabled = enabled, onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (showIcons) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = activeIconTint,
                    modifier = Modifier.size(19.dp)
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontWeight = if (isSelected || isFocused) FontWeight.Bold else FontWeight.SemiBold,
                        fontSize = 14.sp
                    ),
                    color = activeTextColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = activeSubColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (!trailingBadge.isNullOrBlank()) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(
                            if (isFocused) focusContent.copy(alpha = 0.16f) else TvPalette.GlassIdle
                        )
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = trailingBadge,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = if (isFocused) focusContent else TextSecondary,
                        maxLines = 1
                    )
                }
            }

            val resolvedTrailing = trailingIcon ?: if (isSelected) Icons.Rounded.Check else null
            if (resolvedTrailing != null) {
                Icon(
                    imageVector = resolvedTrailing,
                    contentDescription = null,
                    tint = if (isFocused) focusContent else focusColor,
                    modifier = Modifier.size(17.dp)
                )
            }
        }
    }
}
