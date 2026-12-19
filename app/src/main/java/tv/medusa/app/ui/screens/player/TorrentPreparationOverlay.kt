package tv.medusa.app.ui.screens.player

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import tv.medusa.app.data.remote.jellyfin.JellyfinDeviceProfileBuilder
import tv.medusa.app.data.remote.jellyfin.MediaVersionClassifier
import tv.medusa.app.ui.components.ClassifiedVersionList
import tv.medusa.app.ui.components.TvCinematicSceneOverlay
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Layers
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Border
import androidx.tv.material3.Button
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Icon
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import coil.compose.AsyncImage
import kotlinx.coroutines.delay
import tv.medusa.app.R
import tv.medusa.app.data.remote.jellyfin.TodFormatUtils
import tv.medusa.app.data.remote.jellyfin.JellyfinMediaSourceDto
import tv.medusa.app.data.remote.jellyfin.TorrentOverlayUiState
import tv.medusa.app.ui.theme.TvPill
import tv.medusa.app.ui.util.handleTouchClick
import tv.medusa.app.ui.theme.AbyssSurface
import tv.medusa.app.ui.theme.AbyssVoid
import tv.medusa.app.ui.theme.TextPrimary
import tv.medusa.app.ui.theme.TextSecondary
import tv.medusa.app.ui.theme.TvChipDefaults
import tv.medusa.app.ui.theme.TvCornerRadius
import tv.medusa.app.ui.theme.TvPalette
import tv.medusa.app.ui.theme.adaptiveDialogWidth

/**
 * Pantalla de búfer y preparación de torrent con diseño Anti-Slop cinemático:
 * - Backdrop inmersivo con viñeta oscura aterciopelada
 * - Superficie de tarjeta elevada sin bordes gruesos
 * - Medidores precisos de búfer contiguo, velocidad y ETA
 * - Selector integrado de versiones / releases si hay más de una fuente disponible
 */
@OptIn(ExperimentalTvMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TorrentPreparationOverlay(
    state: TorrentOverlayUiState,
    focusColor: Color,
    focusContent: Color,
    onCancel: () -> Unit,
    onRetry: () -> Unit,
    onSelectVersion: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    var showVersionSelector by remember { mutableStateOf(false) }
    var versionSelectionInFlight by remember(state.itemId, state.currentMediaSourceId) { mutableStateOf(false) }
    val primaryButtonFocusRequester = remember { FocusRequester() }
    val cancelButtonFocusRequester = remember { FocusRequester() }
    val versionsButtonFocusRequester = remember { FocusRequester() }

    val hasAlternative = shouldOfferQuickAlternative(
        isError = state.isError,
        isUnavailable = state.isUnavailable,
        isZeroProgressFor10s = state.isZeroProgressFor10s,
        recommendedMediaSourceId = state.recommendedMediaSourceId
    )

    val safeSelectVersion: (String) -> Unit = { versionId ->
        if (!versionSelectionInFlight && versionId != state.currentMediaSourceId) {
            versionSelectionInFlight = true
            onSelectVersion(versionId)
        }
    }

    // Manejo de tecla Atrás: si el selector de versión está abierto, cerrarlo; si no, cancelar
    BackHandler(enabled = true) {
        if (showVersionSelector) {
            showVersionSelector = false
        } else {
            onCancel()
        }
    }

    // Foco seguro: durante la carga normal el foco recae en Cancelar para evitar que pulsaciones
    // rápidas cambien de versión y disparen múltiples descargas en el servidor.
    LaunchedEffect(state.isError, state.isUnavailable, hasAlternative) {
        delay(120)
        try {
            if (state.isError || state.isUnavailable || hasAlternative) {
                primaryButtonFocusRequester.requestFocus()
            } else {
                cancelButtonFocusRequester.requestFocus()
            }
        } catch (_: Exception) {}
    }

    val animatedProgress by animateFloatAsState(
        targetValue = state.progress.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 350),
        label = "torrentBufferProgress"
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(AbyssVoid),
        contentAlignment = Alignment.Center
    ) {
        // 1. Fondo y scrim cinematográfico
        if (!state.backdropUrl.isNullOrBlank()) {
            AsyncImage(
                model = state.backdropUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
                alpha = 0.24f
            )
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            AbyssVoid.copy(alpha = 0.88f),
                            AbyssVoid.copy(alpha = 0.94f),
                            AbyssVoid
                        )
                    )
                )
        )

        // 2. Bloque central amplio para no comprimir texto ni botones
        Column(
            modifier = Modifier
                .fillMaxWidth(0.76f)
                .widthIn(max = 760.dp)
                .padding(horizontal = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(modifier = Modifier.height(8.dp))

            if (state.title.isNotBlank()) {
                Text(
                    text = state.title,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(8.dp))
            }

            val metaParts = buildList {
                if (!state.quality.isNullOrBlank()) add(state.quality.uppercase())
                if (!state.audio.isNullOrBlank()) add(state.audio.replaceFirstChar { it.uppercase() })
            }
            if (metaParts.isNotEmpty()) {
                Text(
                    text = metaParts.joinToString("  ·  "),
                    fontSize = 13.sp,
                    color = TextSecondary,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.height(24.dp))

            if (!state.isError && !state.isUnavailable) {
                val pct = (animatedProgress * 100).toInt().coerceIn(0, 100)
                val speedText = if (state.speedBps > 0) {
                    TodFormatUtils.formatSpeed(state.speedBps)
                } else {
                    null
                }
                val etaFormatted = TodFormatUtils.formatEta(state.etaSeconds)
                val etaText = if (state.speedBps > 0 && etaFormatted.isNotBlank()) {
                    stringResource(R.string.torrent_eta_remaining, etaFormatted)
                } else {
                    null
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 560.dp)
                        .clip(RoundedCornerShape(TvCornerRadius.Card))
                        .background(AbyssSurface.copy(alpha = 0.86f))
                        .padding(horizontal = 24.dp, vertical = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = state.statusText,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = TextPrimary,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(16.dp))

                    Text(
                        text = stringResource(R.string.torrent_preparation_progress, pct),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = focusColor,
                        textAlign = TextAlign.Center
                    )

                    Spacer(modifier = Modifier.height(8.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(5.dp)
                            .clip(RoundedCornerShape(TvCornerRadius.BadgeSmall))
                            .background(TvPalette.GlassIdle)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(animatedProgress)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(TvCornerRadius.BadgeSmall))
                                .background(focusColor)
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))

                    if (speedText != null || etaText != null) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (speedText != null) {
                                Text(
                                    text = speedText,
                                    fontSize = 12.sp,
                                    color = TextSecondary
                                )
                            }
                            if (etaText != null) {
                                Text(
                                    text = etaText,
                                    fontSize = 12.sp,
                                    color = TextSecondary
                                )
                            }
                        }
                    }
                }
            }

            if (state.isError || state.isUnavailable) {
                val statusAccent = if (state.isUnavailable) tv.medusa.app.ui.theme.AmberCinema else TvPalette.SemanticError
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 560.dp)
                        .clip(RoundedCornerShape(TvCornerRadius.Card))
                        .background(statusAccent.copy(alpha = 0.10f))
                        .padding(horizontal = 24.dp, vertical = 18.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = state.errorMessage ?: state.statusText.takeIf { it.isNotBlank() }
                            ?: stringResource(R.string.torrent_prepare_failed),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        color = statusAccent,
                        textAlign = TextAlign.Center,
                        lineHeight = 20.sp
                    )
                }
            }

            Spacer(modifier = Modifier.height(26.dp))

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (hasAlternative) {
                    val altText = state.recommendedVersionLabel?.takeIf { it.isNotBlank() }?.let { label ->
                        stringResource(R.string.torrent_use_alternative_label, label)
                    } ?: stringResource(R.string.torrent_use_alternative)
                    TorrentTextButton(
                        text = altText,
                        onClick = { safeSelectVersion(state.recommendedMediaSourceId!!) },
                        focusColor = focusColor,
                        focusContent = focusContent,
                        focusRequester = primaryButtonFocusRequester,
                        isPrimary = true,
                        modifier = Modifier.widthIn(max = 340.dp)
                    )
                }
                if (state.isError) {
                    TorrentTextButton(
                        text = stringResource(R.string.torrent_retry),
                        onClick = onRetry,
                        focusColor = focusColor,
                        focusContent = focusContent,
                        focusRequester = if (!hasAlternative) primaryButtonFocusRequester else null,
                        isPrimary = !hasAlternative
                    )
                }
                if (state.availableVersions.size > 1) {
                    TorrentTextButton(
                        text = stringResource(R.string.torrent_versions_count, state.availableVersions.size),
                        onClick = { showVersionSelector = true },
                        focusColor = focusColor,
                        focusContent = focusContent,
                        focusRequester = versionsButtonFocusRequester
                    )
                }
                TorrentTextButton(
                    text = stringResource(R.string.torrent_cancel),
                    onClick = onCancel,
                    focusColor = focusColor,
                    focusContent = focusContent,
                    focusRequester = cancelButtonFocusRequester
                )
            }
        }

        // 4. Modal / Diálogo de selección de versión disponible
        if (showVersionSelector) {
            VersionSelectorModal(
                versions = state.availableVersions,
                currentMediaSourceId = state.currentMediaSourceId,
                focusColor = focusColor,
                focusContent = focusContent,
                onSelectVersion = { versionId ->
                    showVersionSelector = false
                    safeSelectVersion(versionId)
                },
                onClose = { showVersionSelector = false }
            )
        }
    }
}

/**
 * Botón de acción en una sola línea (nunca envuelve texto en vertical) con superficie sutil
 * en reposo y cápsula de acento al enfocar.
 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun TorrentTextButton(
    text: String,
    onClick: () -> Unit,
    focusColor: Color,
    focusContent: Color,
    focusRequester: FocusRequester? = null,
    isPrimary: Boolean = false,
    modifier: Modifier = Modifier
) {
    Button(
        onClick = onClick,
        modifier = modifier
            .widthIn(min = 112.dp)
            .handleTouchClick { onClick() }
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier),
        colors = ButtonDefaults.colors(
            containerColor = if (isPrimary) focusColor.copy(alpha = 0.22f) else TvPalette.SurfaceChip,
            contentColor = if (isPrimary) TextPrimary else TextSecondary,
            focusedContainerColor = focusColor,
            focusedContentColor = focusContent
        ),
        scale = ButtonDefaults.scale(scale = 1.0f, focusedScale = 1.0f),
        shape = ButtonDefaults.shape(TvChipDefaults.Shape),
        border = ButtonDefaults.border(
            border = Border.None,
            focusedBorder = Border.None
        ),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp)
    ) {
        Text(
            text = text,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Modal centrado para elegir entre las versiones/releases disponibles del contenido.
 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun VersionSelectorModal(
    versions: List<JellyfinMediaSourceDto>,
    currentMediaSourceId: String?,
    focusColor: Color,
    focusContent: Color,
    onSelectVersion: (String) -> Unit,
    onClose: () -> Unit
) {
    val classifiedVersions = remember(versions) {
        MediaVersionClassifier.classifyAndOrderVersions(
            sources = versions,
            supports4K = JellyfinDeviceProfileBuilder.supportsDevice4kHevc(),
            supportsDolbyVision = JellyfinDeviceProfileBuilder.supportsDeviceDolbyVision(),
            isSeriesContext = true
        )
    }

    TvCinematicSceneOverlay(
        onDismiss = onClose,
        backdropUrl = null,
        suppressInitialSelectRelease = false,
        actionsWidth = 460.dp,
        leftContent = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Layers,
                    contentDescription = null,
                    tint = focusColor,
                    modifier = Modifier.size(22.dp)
                )
                Text(
                    text = stringResource(R.string.torrent_choose_version),
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary
                )
            }
            Text(
                text = pluralStringResource(R.plurals.torrent_options_count, versions.size, versions.size),
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                color = TextSecondary
            )
        },
        rightContent = {
            ClassifiedVersionList(
                versions = classifiedVersions,
                currentMediaSourceId = currentMediaSourceId,
                focusColor = focusColor,
                focusContent = focusContent,
                onSelectVersion = onSelectVersion,
                modifier = Modifier.heightIn(max = 380.dp)
            )
        }
    )
}
