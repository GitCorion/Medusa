package tv.medusa.app.ui.components.cinema

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Button
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Icon
import androidx.tv.material3.Text
import tv.medusa.app.data.local.BUTTON_STYLE_ICONS_ONLY
import tv.medusa.app.data.local.BUTTON_STYLE_TEXT_ONLY
import tv.medusa.app.ui.theme.LocalButtonStyle
import tv.medusa.app.ui.theme.AbyssGlassHighlight
import tv.medusa.app.ui.theme.CinematicTypography
import tv.medusa.app.ui.theme.TextPrimary
import tv.medusa.app.ui.theme.TextSecondary
import tv.medusa.app.ui.util.handleTouchClick

/**
 * Gatillo Maestro de Proyector (Master Film Trigger).
 *
 * Filosofía Anti-Slop:
 * - Sustituye el botón-píldora genérico de Material por un disparador cinemático de doble cámara.
 * - Cámara izquierda: Acción táctil de reproducción con glifo óptico compensado.
 * - Cámara derecha: Especificación técnica y metadato del celuloide (ej: 4K HDR • ATMOS o duración).
 * - En reposo: Obsidiana noble con micro-bisel superior especular de 0.75dp.
 * - En foco: No se convierte en una pegatina sólida de color fosforito; emite un halo atmosférico
 *   trasero (Cinema Bloom) mientras la superficie mantiene su cuerpo chiseled.
 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun MasterFilmTrigger(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    technicalSpec: String? = null,
    icon: ImageVector = Icons.Rounded.PlayArrow,
    focusColor: Color = TextPrimary,
    focusContentColor: Color = Color(0xFF070709),
    focusRequester: FocusRequester? = null,
    showIcon: Boolean = true,
    showText: Boolean = true,
    buttonStyle: String? = null,
    isActive: Boolean = false,
    compact: Boolean = false
) {
    var isFocused by remember { mutableStateOf(false) }

    val effectiveShowIcon = when {
        buttonStyle != null -> buttonStyle != BUTTON_STYLE_TEXT_ONLY
        LocalButtonStyle.current == BUTTON_STYLE_TEXT_ONLY -> false
        else -> showIcon
    }
    val effectiveShowText = if (buttonStyle != null) {
        buttonStyle != BUTTON_STYLE_ICONS_ONLY
    } else {
        showText
    }
    val (finalShowIcon, finalShowText) = if (!effectiveShowIcon && !effectiveShowText) {
        true to false
    } else {
        effectiveShowIcon to effectiveShowText
    }

    if (!tv.medusa.app.ui.theme.LocalIsAquaTheme.current) {
        val cornerRadius = 10.dp
        val shape = RoundedCornerShape(cornerRadius)
        Box(modifier = modifier) {
            Button(
                onClick = onClick,
                contentPadding = PaddingValues(0.dp),
                scale = ButtonDefaults.scale(scale = 1.0f, focusedScale = 1.0f),
                colors = ButtonDefaults.colors(
                    containerColor = if (isActive) focusColor.copy(alpha = 0.22f) else tv.medusa.app.ui.theme.AbyssSurface,
                    contentColor = if (isActive) focusColor else TextPrimary,
                    focusedContainerColor = focusColor,
                    focusedContentColor = focusContentColor
                ),
                shape = ButtonDefaults.shape(shape = shape),
                border = ButtonDefaults.border(
                    border = androidx.tv.material3.Border.None,
                    focusedBorder = androidx.tv.material3.Border.None
                ),
                modifier = Modifier
                    .height(if (compact) 42.dp else 46.dp)
                    .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
                    .onFocusChanged { isFocused = it.isFocused }
                    .handleTouchClick { onClick() }
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxHeight()
                        .height(IntrinsicSize.Min),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxHeight()
                            .padding(
                                horizontal = when {
                                    !finalShowText -> 14.dp
                                    compact -> 14.dp
                                    else -> 18.dp
                                }
                            ),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        if (finalShowIcon) {
                            Icon(
                                imageVector = icon,
                                contentDescription = if (!finalShowText) label else null,
                                modifier = Modifier
                                    .size(if (compact) 17.dp else 19.dp)
                                    .offset(x = if (icon == Icons.Rounded.PlayArrow && finalShowText) 1.dp else 0.dp)
                            )
                        }
                        if (finalShowText) {
                            if (finalShowIcon) {
                                Spacer(modifier = Modifier.width(if (compact) 6.dp else 8.dp))
                            }
                            Text(
                                text = label,
                                style = CinematicTypography.TriggerButton,
                                fontSize = if (compact) 12.sp else 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                                color = when {
                                    isFocused -> focusContentColor
                                    isActive -> focusColor
                                    else -> TextPrimary
                                }
                            )
                        }
                    }

                    if (!technicalSpec.isNullOrBlank()) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .width(1.dp)
                                .background(if (isFocused) focusContentColor.copy(alpha = 0.25f) else Color(0x30FFFFFF))
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxHeight()
                                .background(if (isFocused) focusColor.copy(alpha = 0.90f) else Color(0x24000000))
                                .padding(horizontal = 14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = technicalSpec.uppercase(),
                                style = CinematicTypography.FilmCodecBadge,
                                color = if (isFocused) focusContentColor.copy(alpha = 0.90f) else TextSecondary,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
        return
    }

    val targetHeight = if (compact) 42.dp else 46.dp
    val iconOnly = !finalShowText && technicalSpec.isNullOrBlank()

    tv.medusa.app.ui.components.LiquidLensSurface(
        onClick = onClick,
        isActive = isActive,
        activeColor = focusColor,
        height = targetHeight,
        width = if (iconOnly) targetHeight else null,
        contentPadding = if (iconOnly || !technicalSpec.isNullOrBlank()) PaddingValues(0.dp) else PaddingValues(horizontal = if (compact) 14.dp else 18.dp),
        focusRequester = focusRequester,
        onFocusChange = { isFocused = it },
        modifier = modifier.handleTouchClick { onClick() }
    ) { tint, focused ->
        if (technicalSpec.isNullOrBlank()) {
            if (finalShowIcon) {
                Icon(
                    imageVector = icon,
                    contentDescription = if (!finalShowText) label else null,
                    tint = tint,
                    modifier = Modifier.size(if (compact) 17.dp else 19.dp)
                )
            }
            if (finalShowText) {
                if (finalShowIcon) {
                    Spacer(modifier = Modifier.width(if (compact) 6.dp else 8.dp))
                }
                Text(
                    text = label,
                    style = CinematicTypography.TriggerButton,
                    fontSize = if (compact) 12.sp else 13.sp,
                    fontWeight = if (focused) FontWeight.Bold else FontWeight.SemiBold,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                    color = tint
                )
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxHeight()
                    .height(IntrinsicSize.Min),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxHeight()
                        .padding(horizontal = if (compact) 14.dp else 18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    if (finalShowIcon) {
                        Icon(
                            imageVector = icon,
                            contentDescription = if (!finalShowText) label else null,
                            tint = tint,
                            modifier = Modifier.size(if (compact) 17.dp else 19.dp)
                        )
                    }
                    if (finalShowText) {
                        if (finalShowIcon) Spacer(modifier = Modifier.width(if (compact) 6.dp else 8.dp))
                        Text(
                            text = label,
                            style = CinematicTypography.TriggerButton,
                            fontSize = if (compact) 12.sp else 13.sp,
                            fontWeight = if (focused) FontWeight.Bold else FontWeight.SemiBold,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                            color = tint
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .width(1.dp)
                        .background(Color(0x28FFFFFF))
                )
                Row(
                    modifier = Modifier
                        .fillMaxHeight()
                        .padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = technicalSpec.uppercase(),
                        style = CinematicTypography.FilmCodecBadge,
                        color = tint.copy(alpha = 0.85f),
                        maxLines = 1
                    )
                }
            }
        }
    }
}
