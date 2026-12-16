package tv.medusa.app.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import kotlinx.coroutines.delay
import tv.medusa.app.R
import tv.medusa.app.data.remote.jellyfin.ClassifiedMediaVersion
import tv.medusa.app.data.remote.jellyfin.VersionAvailability
import tv.medusa.app.data.remote.jellyfin.VersionScope
import tv.medusa.app.domain.model.EpisodeItem
import tv.medusa.app.domain.model.SeasonItem
import tv.medusa.app.ui.theme.AbyssVoid
import tv.medusa.app.ui.theme.BorderSubtle
import tv.medusa.app.ui.theme.TextPrimary
import tv.medusa.app.ui.theme.TextSecondary
import tv.medusa.app.ui.theme.TvPalette
import tv.medusa.app.ui.theme.TvPill
import tv.medusa.app.ui.theme.adaptiveDialogWidth
import tv.medusa.app.ui.util.handleTouchClick

/**
 * Lista agrupada y uniforme de versiones clasificadas (`Auto`, `Pack`, `Capítulo`, `Otras`)
 * compartida entre el modal de detalle de episodio y el selector del reproductor.
 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun ClassifiedVersionList(
    versions: List<ClassifiedMediaVersion>,
    currentMediaSourceId: String?,
    focusColor: Color,
    focusContent: Color,
    onSelectVersion: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val firstItemFocusRequester = remember { FocusRequester() }
    val showGroups = remember(versions) {
        versions.any { it.scope == VersionScope.PACK || it.scope == VersionScope.EPISODE }
    }
    val grouped = remember(versions, showGroups) {
        if (!showGroups) {
            listOf(null to versions)
        } else {
            listOf(
                VersionScope.AUTO,
                VersionScope.PACK,
                VersionScope.EPISODE,
                VersionScope.OTHER
            ).mapNotNull { scope ->
                val items = versions.filter { it.scope == scope }
                if (items.isNotEmpty()) scope to items else null
            }
        }
    }

    LaunchedEffect(versions) {
        if (versions.isNotEmpty()) {
            delay(80)
            runCatching { firstItemFocusRequester.requestFocus() }
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        var globalIndex = 0
        grouped.forEach { (scope, items) ->
            val groupStartOffset = globalIndex
            if (scope != null) {
                item(key = "header_${scope.name}") {
                    val headerText = when (scope) {
                        VersionScope.AUTO -> stringResource(R.string.version_scope_group_auto)
                        VersionScope.PACK -> stringResource(R.string.version_scope_group_pack)
                        VersionScope.EPISODE -> stringResource(R.string.version_scope_group_episode)
                        VersionScope.OTHER -> stringResource(R.string.version_scope_group_other)
                    }
                    Text(
                        text = headerText.uppercase(),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.8.sp,
                        color = TvPalette.TextSecondaryCool,
                        modifier = Modifier.padding(top = if (groupStartOffset == 0) 0.dp else 6.dp, bottom = 2.dp)
                    )
                }
            }

            itemsIndexed(
                items = items,
                key = { idx, item -> "ver_${item.mediaSource.id}_${scope?.name ?: "flat"}_$idx" }
            ) { localIndex, item ->
                val isFirstOverall = groupStartOffset == 0 && localIndex == 0
                val isSelected = item.mediaSource.id == currentMediaSourceId ||
                    (currentMediaSourceId.isNullOrBlank() && isFirstOverall)
                val scopeBadge = when (item.scope) {
                    VersionScope.AUTO -> stringResource(R.string.version_scope_auto)
                    VersionScope.PACK -> stringResource(R.string.version_scope_pack)
                    VersionScope.EPISODE -> stringResource(R.string.version_scope_episode)
                    VersionScope.OTHER -> null
                }
                val scopeBadgeColor = when (item.scope) {
                    VersionScope.AUTO -> focusColor.copy(alpha = 0.22f)
                    VersionScope.PACK -> Color(0x33F59E0B)
                    VersionScope.EPISODE -> Color(0x2E38BDF8)
                    VersionScope.OTHER -> TvPalette.GlassRaised
                }
                val scopeBadgeTextColor = when (item.scope) {
                    VersionScope.AUTO -> TextPrimary
                    VersionScope.PACK -> Color(0xFFFBBF24)
                    VersionScope.EPISODE -> Color(0xFF7DD3FC)
                    VersionScope.OTHER -> TvPalette.TextMuted
                }
                val rowTitle = if (item.scope == VersionScope.AUTO && item.medusaVersion?.label.isNullOrBlank()) {
                    stringResource(R.string.version_auto_title)
                } else {
                    item.displayTitle
                }
                val readyText = stringResource(R.string.version_status_ready)
                val onDemandText = stringResource(R.string.version_status_on_demand)
                val availabilityNote = when {
                    !item.isCompatible && item.availability == VersionAvailability.READY_LOCAL -> readyText
                    !item.isCompatible && item.availability == VersionAvailability.ON_DEMAND -> onDemandText
                    else -> null
                }
                val secondaryInfo = if (item.scope == VersionScope.AUTO && item.technicalMeta.isNullOrBlank() && item.sizeText.isNullOrBlank()) {
                    stringResource(R.string.version_auto_subtitle)
                } else {
                    listOfNotNull(
                        item.technicalMeta?.takeIf { it.isNotBlank() },
                        item.sizeText?.takeIf { it.isNotBlank() },
                        availabilityNote
                    ).joinToString(" · ")
                }

                var isFocused by remember { mutableStateOf(false) }

                Surface(
                    onClick = { onSelectVersion(item.mediaSource.id) },
                    shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(10.dp)),
                    scale = ClickableSurfaceDefaults.scale(scale = 1.0f, focusedScale = 1.0f),
                    colors = ClickableSurfaceDefaults.colors(
                        containerColor = if (isSelected) focusColor.copy(alpha = 0.14f) else Color.Transparent,
                        contentColor = TextPrimary,
                        focusedContainerColor = focusColor,
                        focusedContentColor = focusContent
                    ),
                    border = ClickableSurfaceDefaults.border(
                        border = Border.None,
                        focusedBorder = Border.None
                    ),
                    modifier = Modifier
                        .handleTouchClick { onSelectVersion(item.mediaSource.id) }
                        .fillMaxWidth()
                        .onFocusChanged { isFocused = it.isFocused }
                        .then(if (isFirstOverall) Modifier.focusRequester(firstItemFocusRequester) else Modifier)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 11.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = null,
                                tint = when {
                                    !isSelected -> Color.Transparent
                                    isFocused -> focusContent
                                    else -> focusColor
                                },
                                modifier = Modifier.size(16.dp)
                            )
                            Column(
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(
                                    text = rowTitle,
                                    color = if (isFocused) focusContent else TextPrimary,
                                    fontSize = 14.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (secondaryInfo.isNotBlank()) {
                                    Text(
                                        text = secondaryInfo,
                                        fontSize = 11.sp,
                                        color = if (isFocused) focusContent.copy(alpha = 0.80f) else TextSecondary.copy(alpha = 0.88f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.width(10.dp))

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (scopeBadge != null) {
                                TvPill(
                                    text = scopeBadge,
                                    containerColor = if (isFocused) Color(0xD9060912) else scopeBadgeColor,
                                    textColor = if (isFocused) TextPrimary else scopeBadgeTextColor
                                )
                            }
                            when {
                                !item.isCompatible -> {
                                    TvPill(
                                        text = stringResource(R.string.version_status_transcode),
                                        containerColor = if (isFocused) Color(0xD9060912) else Color(0x2EF97316),
                                        textColor = if (isFocused) TextPrimary else Color(0xFFFDBA74)
                                    )
                                }
                                item.availability == VersionAvailability.READY_LOCAL -> {
                                    TvPill(
                                        text = readyText,
                                        containerColor = if (isFocused) Color(0xD9060912) else Color(0x2910B981),
                                        textColor = if (isFocused) TextPrimary else Color(0xFF6EE7B7)
                                    )
                                }
                                item.availability == VersionAvailability.ON_DEMAND -> {
                                    TvPill(
                                        text = onDemandText,
                                        containerColor = if (isFocused) Color(0xD9060912) else TvPalette.GlassRaised,
                                        textColor = if (isFocused) TextPrimary else TvPalette.TextSecondaryCool
                                    )
                                }
                            }
                        }
                    }
                }
            }
            globalIndex += items.size
        }
    }
}

/**
 * Menú contextual de episodio para gestión rápida desde la ficha de la serie:
 * reproducir, reanudar, elegir versión (Pack vs Capítulo), marcar visto o reiniciar progreso.
 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun EpisodeActionDialog(
    episode: EpisodeItem,
    focusColor: Color,
    focusContent: Color,
    onPlay: () -> Unit,
    onPlayFromBeginning: () -> Unit,
    onChooseVersion: () -> Unit,
    onTogglePlayed: () -> Unit,
    onResetProgress: () -> Unit,
    onOpenDetail: () -> Unit,
    onDismiss: () -> Unit
) {
    val firstFocusRequester = remember { FocusRequester() }
    val dialogOpenedTime = remember(episode.id) { android.os.SystemClock.uptimeMillis() }
    LaunchedEffect(episode.id) {
        delay(80)
        runCatching { firstFocusRequester.requestFocus() }
    }

    BackHandler { onDismiss() }

    val hasProgress = episode.playbackPositionTicks > 0L

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            dismissOnBackPress = true,
            dismissOnClickOutside = true,
            usePlatformDefaultWidth = false
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xCC06080E))
                .onPreviewKeyEvent { ev ->
                    val native = ev.nativeKeyEvent
                    if (ev.type == KeyEventType.KeyUp && (ev.key == Key.Back || ev.key == Key.Escape)) {
                        onDismiss()
                        return@onPreviewKeyEvent true
                    }
                    val isSelect = native.keyCode == android.view.KeyEvent.KEYCODE_DPAD_CENTER ||
                        native.keyCode == android.view.KeyEvent.KEYCODE_ENTER ||
                        native.keyCode == android.view.KeyEvent.KEYCODE_NUMPAD_ENTER ||
                        native.keyCode == android.view.KeyEvent.KEYCODE_BUTTON_A
                    if (isSelect && native.downTime <= dialogOpenedTime) {
                        return@onPreviewKeyEvent true
                    }
                    false
                }
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) { onDismiss() },
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .adaptiveDialogWidth(500.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(AbyssVoid.copy(alpha = 0.96f))
                    .border(BorderStroke(0.5.dp, BorderSubtle), RoundedCornerShape(18.dp))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) {}
                    .padding(24.dp)
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TvPill(
                            text = episode.displayCode,
                            containerColor = focusColor.copy(alpha = 0.22f),
                            textColor = TextPrimary
                        )
                        episode.formattedDuration?.let { duration ->
                            Text(
                                text = duration,
                                style = MaterialTheme.typography.labelMedium,
                                color = TextSecondary
                            )
                        }
                        if (episode.isPlayed) {
                            TvPill(
                                text = stringResource(R.string.detail_watched),
                                containerColor = Color(0x2E34D399),
                                textColor = Color(0xFF34D399)
                            )
                        }
                    }
                    Text(
                        text = episode.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    episode.overview?.trim()?.takeIf { it.isNotBlank() }?.let { synopsis ->
                        Text(
                            text = synopsis,
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                            lineHeight = 18.sp
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))

                    EpisodeActionRowButton(
                        label = if (hasProgress) stringResource(R.string.context_menu_resume) else stringResource(R.string.context_menu_play),
                        icon = Icons.Rounded.PlayArrow,
                        focusColor = focusColor,
                        focusContent = focusContent,
                        onClick = {
                            onDismiss()
                            onPlay()
                        },
                        modifier = Modifier.focusRequester(firstFocusRequester)
                    )

                    if (hasProgress) {
                        EpisodeActionRowButton(
                            label = stringResource(R.string.context_menu_play_from_start),
                            icon = Icons.Rounded.Replay,
                            focusColor = focusColor,
                            focusContent = focusContent,
                            onClick = {
                                onDismiss()
                                onPlayFromBeginning()
                            }
                        )
                    }

                    EpisodeActionRowButton(
                        label = stringResource(R.string.detail_episode_choose_version),
                        icon = Icons.Rounded.Layers,
                        focusColor = focusColor,
                        focusContent = focusContent,
                        onClick = {
                            onDismiss()
                            onChooseVersion()
                        }
                    )

                    EpisodeActionRowButton(
                        label = if (episode.isPlayed) stringResource(R.string.context_menu_mark_unwatched) else stringResource(R.string.context_menu_mark_watched),
                        icon = if (episode.isPlayed) Icons.Rounded.VisibilityOff else Icons.Rounded.Check,
                        focusColor = focusColor,
                        focusContent = focusContent,
                        onClick = {
                            onDismiss()
                            onTogglePlayed()
                        }
                    )

                    if (hasProgress && !episode.isPlayed) {
                        EpisodeActionRowButton(
                            label = stringResource(R.string.detail_episode_reset_progress),
                            icon = Icons.Rounded.RestartAlt,
                            focusColor = focusColor,
                            focusContent = focusContent,
                            onClick = {
                                onDismiss()
                                onResetProgress()
                            }
                        )
                    }

                    EpisodeActionRowButton(
                        label = stringResource(R.string.detail_episode_open_detail),
                        icon = Icons.Rounded.Info,
                        focusColor = focusColor,
                        focusContent = focusContent,
                        onClick = {
                            onDismiss()
                            onOpenDetail()
                        }
                    )
                }
            }
        }
    }
}

/**
 * Menú contextual de temporada abierto con pulsación larga sobre un chip de temporada:
 * permite marcarla completa como vista / no vista o mostrar sus capítulos.
 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun SeasonActionDialog(
    season: SeasonItem,
    isCurrentSeason: Boolean,
    focusColor: Color,
    focusContent: Color,
    onTogglePlayed: () -> Unit,
    onSelectSeason: () -> Unit,
    onDismiss: () -> Unit
) {
    val firstFocusRequester = remember { FocusRequester() }
    val dialogOpenedTime = remember(season.id) { android.os.SystemClock.uptimeMillis() }
    LaunchedEffect(season.id) {
        delay(80)
        runCatching { firstFocusRequester.requestFocus() }
    }

    BackHandler { onDismiss() }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            dismissOnBackPress = true,
            dismissOnClickOutside = true,
            usePlatformDefaultWidth = false
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xCC06080E))
                .onPreviewKeyEvent { ev ->
                    val native = ev.nativeKeyEvent
                    if (ev.type == KeyEventType.KeyUp && (ev.key == Key.Back || ev.key == Key.Escape)) {
                        onDismiss()
                        return@onPreviewKeyEvent true
                    }
                    val isSelect = native.keyCode == android.view.KeyEvent.KEYCODE_DPAD_CENTER ||
                        native.keyCode == android.view.KeyEvent.KEYCODE_ENTER ||
                        native.keyCode == android.view.KeyEvent.KEYCODE_NUMPAD_ENTER ||
                        native.keyCode == android.view.KeyEvent.KEYCODE_BUTTON_A
                    if (isSelect && native.downTime <= dialogOpenedTime) {
                        return@onPreviewKeyEvent true
                    }
                    false
                }
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) { onDismiss() },
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .adaptiveDialogWidth(440.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(AbyssVoid.copy(alpha = 0.96f))
                    .border(BorderStroke(0.5.dp, BorderSubtle), RoundedCornerShape(18.dp))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) {}
                    .padding(24.dp)
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = season.name,
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (season.isPlayed) {
                            TvPill(
                                text = stringResource(R.string.detail_season_watched),
                                containerColor = Color(0x2E34D399),
                                textColor = Color(0xFF34D399)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(2.dp))

                    EpisodeActionRowButton(
                        label = if (season.isPlayed) {
                            stringResource(R.string.detail_season_mark_unwatched)
                        } else {
                            stringResource(R.string.detail_season_mark_watched)
                        },
                        icon = if (season.isPlayed) Icons.Rounded.VisibilityOff else Icons.Rounded.Check,
                        focusColor = focusColor,
                        focusContent = focusContent,
                        onClick = {
                            onDismiss()
                            onTogglePlayed()
                        },
                        modifier = Modifier.focusRequester(firstFocusRequester)
                    )

                    if (!isCurrentSeason) {
                        EpisodeActionRowButton(
                            label = stringResource(R.string.detail_season_view_episodes),
                            icon = Icons.Rounded.PlayArrow,
                            focusColor = focusColor,
                            focusContent = focusContent,
                            onClick = {
                                onDismiss()
                                onSelectSeason()
                            }
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun EpisodeActionRowButton(
    label: String,
    icon: ImageVector,
    focusColor: Color,
    focusContent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(10.dp)),
        scale = ClickableSurfaceDefaults.scale(scale = 1.0f, focusedScale = 1.0f),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = Color.Transparent,
            contentColor = TextPrimary,
            focusedContainerColor = focusColor,
            focusedContentColor = focusContent
        ),
        border = ClickableSurfaceDefaults.border(
            border = Border.None,
            focusedBorder = Border.None
        ),
        modifier = modifier
            .fillMaxWidth()
            .handleTouchClick { onClick() }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = label,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Modal de selección de versiones para un episodio concreto de la serie,
 * mostrando packs de temporada y capítulos individuales claramente diferenciados.
 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun EpisodeVersionsModal(
    episode: EpisodeItem,
    isLoading: Boolean,
    versions: List<ClassifiedMediaVersion>,
    selectedVersionId: String?,
    errorMessage: String?,
    focusColor: Color,
    focusContent: Color,
    onSelectAndPlay: (String) -> Unit,
    onClose: () -> Unit
) {
    VersionsModalDialog(
        title = stringResource(R.string.detail_episode_versions_title, episode.displayCode),
        versions = versions,
        selectedVersionId = selectedVersionId,
        focusColor = focusColor,
        focusContent = focusContent,
        onSelectVersion = onSelectAndPlay,
        onClose = onClose,
        isLoading = isLoading,
        errorMessage = errorMessage,
        loadingText = stringResource(R.string.detail_episode_versions_loading),
        emptyText = stringResource(R.string.detail_episode_versions_empty)
    )
}

/**
 * Modal centrado para elegir versión de una película o ficha individual desde DetailScreen.
 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun MediaVersionsModal(
    versions: List<ClassifiedMediaVersion>,
    selectedVersionId: String?,
    focusColor: Color,
    focusContent: Color,
    onSelectVersion: (String) -> Unit,
    onClose: () -> Unit
) {
    VersionsModalDialog(
        title = stringResource(R.string.detail_versions_label),
        versions = versions,
        selectedVersionId = selectedVersionId,
        focusColor = focusColor,
        focusContent = focusContent,
        onSelectVersion = onSelectVersion,
        onClose = onClose,
        emptyText = stringResource(R.string.player_no_versions)
    )
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun VersionsModalDialog(
    title: String,
    versions: List<ClassifiedMediaVersion>,
    selectedVersionId: String?,
    focusColor: Color,
    focusContent: Color,
    onSelectVersion: (String) -> Unit,
    onClose: () -> Unit,
    isLoading: Boolean = false,
    errorMessage: String? = null,
    loadingText: String = "",
    emptyText: String = ""
) {
    BackHandler { onClose() }

    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(
            dismissOnBackPress = true,
            dismissOnClickOutside = true,
            usePlatformDefaultWidth = false
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.74f))
                .onPreviewKeyEvent { ev ->
                    if (ev.type == KeyEventType.KeyDown && (ev.key == Key.Back || ev.key == Key.Escape)) {
                        onClose()
                        true
                    } else false
                }
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) { onClose() },
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .adaptiveDialogWidth(640.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(Color(0xF6090D18))
                    .border(0.5.dp, Color(0x16FFFFFF), RoundedCornerShape(24.dp))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) {}
                    .padding(28.dp)
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Layers,
                                contentDescription = null,
                                tint = focusColor,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = title,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Bold,
                                color = TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        if (!isLoading && versions.isNotEmpty()) {
                            Text(
                                text = pluralStringResource(R.plurals.torrent_options_count, versions.size, versions.size),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                color = TvPalette.TextSecondaryCool
                            )
                        }
                    }

                    when {
                        isLoading -> {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 24.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                CircularProgressIndicator(
                                    color = focusColor,
                                    strokeWidth = 3.dp,
                                    modifier = Modifier.size(24.dp)
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Text(
                                    text = loadingText,
                                    color = TextSecondary,
                                    fontSize = 14.sp
                                )
                            }
                        }
                        !errorMessage.isNullOrBlank() || versions.isEmpty() -> {
                            Text(
                                text = errorMessage ?: emptyText,
                                color = TextSecondary,
                                fontSize = 14.sp,
                                modifier = Modifier.padding(vertical = 12.dp)
                            )
                        }
                        else -> {
                            ClassifiedVersionList(
                                versions = versions,
                                currentMediaSourceId = selectedVersionId,
                                focusColor = focusColor,
                                focusContent = focusContent,
                                onSelectVersion = onSelectVersion,
                                modifier = Modifier.heightIn(max = 360.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
