package tv.medusa.app.ui.components

import android.view.KeyEvent as AndroidKeyEvent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Tv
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Border
import androidx.tv.material3.Button
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import coil.compose.AsyncImage
import kotlinx.coroutines.delay
import tv.medusa.app.R
import tv.medusa.app.data.local.BUTTON_STYLE_TEXT_ONLY
import tv.medusa.app.data.remote.jellyfin.ClassifiedMediaVersion
import tv.medusa.app.data.remote.jellyfin.VersionAvailability
import tv.medusa.app.data.remote.jellyfin.VersionScope
import tv.medusa.app.domain.model.EpisodeItem
import tv.medusa.app.domain.model.SeasonItem
import tv.medusa.app.ui.theme.LocalButtonStyle
import tv.medusa.app.ui.theme.TextPrimary
import tv.medusa.app.ui.theme.TextSecondary
import tv.medusa.app.ui.theme.TvChipDefaults
import tv.medusa.app.ui.theme.TvPalette
import tv.medusa.app.ui.theme.TvPill
import tv.medusa.app.ui.util.handleTouchClick

/**
 * Lista agrupada y uniforme de versiones clasificadas (`Auto`, `Pack`, `Capítulo`, `Otras`)
 * compartida entre el selector de detalle de episodio y el reproductor.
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
                        containerColor = if (isSelected) focusColor.copy(alpha = 0.14f) else TvPalette.GlassSubtle,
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
 * Escena contextual de episodio para gestión rápida desde la ficha de la serie:
 * reproducir, reanudar, elegir versión manual (Pack vs Capítulo), marcar visto,
 * reiniciar progreso y navegar entre episodios adyacentes sin cerrar el overlay.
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
    onDismiss: () -> Unit,
    seriesBackdropUrl: String? = null,
    canNavigatePrev: Boolean = false,
    canNavigateNext: Boolean = false,
    onNavigateEpisode: ((Int) -> Unit)? = null
) {
    val firstFocusRequester = remember { FocusRequester() }
    LaunchedEffect(episode.id) {
        delay(60)
        runCatching { firstFocusRequester.requestFocus() }
    }

    val hasProgress = episode.playbackPositionTicks > 0L

    TvCinematicSceneOverlay(
        onDismiss = onDismiss,
        backdropUrl = episode.imageUrl ?: seriesBackdropUrl,
        suppressInitialSelectRelease = true,
        actionsWidth = 400.dp,
        onPreviewKey = { keyEvent ->
            val native = keyEvent.nativeKeyEvent
            if (native.action == AndroidKeyEvent.ACTION_DOWN && onNavigateEpisode != null) {
                when (native.keyCode) {
                    AndroidKeyEvent.KEYCODE_CHANNEL_UP,
                    AndroidKeyEvent.KEYCODE_MEDIA_NEXT -> {
                        if (canNavigateNext) {
                            onNavigateEpisode(1)
                            true
                        } else false
                    }
                    AndroidKeyEvent.KEYCODE_CHANNEL_DOWN,
                    AndroidKeyEvent.KEYCODE_MEDIA_PREVIOUS -> {
                        if (canNavigatePrev) {
                            onNavigateEpisode(-1)
                            true
                        } else false
                    }
                    else -> false
                }
            } else {
                false
            }
        },
        leftContent = {
            Row(
                horizontalArrangement = Arrangement.spacedBy(20.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .width(230.dp)
                        .aspectRatio(16f / 9f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(TvPalette.SurfaceCard),
                    contentAlignment = Alignment.Center
                ) {
                    if (!episode.imageUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = episode.imageUrl,
                            contentDescription = episode.name,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Tv,
                            contentDescription = null,
                            tint = Color(0x66FFFFFF),
                            modifier = Modifier.size(34.dp)
                        )
                    }

                    if (!episode.isPlayed && hasProgress) {
                        val durationTicks = episode.runTimeTicks?.takeIf { it > 0L }
                            ?: episode.durationMinutes?.let { it.toLong() * 600_000_000L }
                        val progressFraction = if (durationTicks != null && durationTicks > 0L) {
                            (episode.playbackPositionTicks.toFloat() / durationTicks.toFloat()).coerceIn(0.05f, 0.98f)
                        } else 0.40f
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .fillMaxWidth()
                                .height(4.dp)
                                .background(Color(0x88000000))
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(progressFraction)
                                    .fillMaxHeight()
                                    .background(focusColor)
                            )
                        }
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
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
                                style = MaterialTheme.typography.labelLarge,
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
                        style = MaterialTheme.typography.headlineMedium.copy(
                            fontWeight = FontWeight.Bold,
                            lineHeight = 32.sp
                        ),
                        color = TextPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            episode.overview?.trim()?.takeIf { it.isNotBlank() }?.let { synopsis ->
                Spacer(modifier = Modifier.height(6.dp))
                TvSceneScrollableSynopsis(
                    text = synopsis,
                    rightFocusRequester = firstFocusRequester,
                    focusColor = focusColor,
                    modifier = Modifier.heightIn(max = 190.dp)
                )
            }
        },
        rightContent = {
            if (onNavigateEpisode != null && (canNavigatePrev || canNavigateNext)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    EpisodeNavChip(
                        label = stringResource(R.string.detail_episode_prev),
                        icon = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                        iconFirst = true,
                        enabled = canNavigatePrev,
                        focusColor = focusColor,
                        focusContent = focusContent,
                        onClick = { onNavigateEpisode(-1) },
                        modifier = Modifier.weight(1f)
                    )
                    EpisodeNavChip(
                        label = stringResource(R.string.detail_episode_next),
                        icon = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        iconFirst = false,
                        enabled = canNavigateNext,
                        focusColor = focusColor,
                        focusContent = focusContent,
                        onClick = { onNavigateEpisode(1) },
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TvSceneActionRow(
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
                    TvSceneActionRow(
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

                TvSceneActionRow(
                    label = stringResource(R.string.detail_episode_choose_version),
                    icon = Icons.Rounded.Layers,
                    focusColor = focusColor,
                    focusContent = focusContent,
                    onClick = {
                        onDismiss()
                        onChooseVersion()
                    }
                )

                TvSceneActionRow(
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
                    TvSceneActionRow(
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

                TvSceneActionRow(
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
    )
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun EpisodeNavChip(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    iconFirst: Boolean,
    enabled: Boolean,
    focusColor: Color,
    focusContent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        colors = TvChipDefaults.buttonColors(
            isSelected = false,
            isMonochrome = focusColor == TextPrimary,
            focusColor = focusColor,
            focusContent = focusContent
        ),
        border = TvChipDefaults.buttonBorder(),
        shape = ButtonDefaults.shape(TvChipDefaults.Shape),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
        scale = TvChipDefaults.buttonScale(),
        modifier = modifier
            .height(TvChipDefaults.Height)
            .handleTouchClick(enabled = enabled, onClick = onClick)
    ) {
        val showIcons = LocalButtonStyle.current != BUTTON_STYLE_TEXT_ONLY
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
            modifier = Modifier.fillMaxWidth()
        ) {
            if (showIcons && iconFirst) {
                Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(16.dp))
            }
            Text(
                text = label,
                style = TvChipDefaults.textStyle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (showIcons && !iconFirst) {
                Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(16.dp))
            }
        }
    }
}

/**
 * Escena contextual de temporada abierta con pulsación larga o tecla MENU sobre un chip
 * de temporada: permite marcarla completa como vista / no vista o mostrar sus capítulos.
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
    onDismiss: () -> Unit,
    backdropUrl: String? = null
) {
    val firstFocusRequester = remember { FocusRequester() }
    LaunchedEffect(season.id) {
        delay(60)
        runCatching { firstFocusRequester.requestFocus() }
    }

    TvCinematicSceneOverlay(
        onDismiss = onDismiss,
        backdropUrl = backdropUrl,
        suppressInitialSelectRelease = true,
        actionsWidth = 380.dp,
        leftContent = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                if (season.isPlayed) {
                    TvPill(
                        text = stringResource(R.string.detail_season_watched),
                        containerColor = Color(0x2E34D399),
                        textColor = Color(0xFF34D399)
                    )
                }
                Text(
                    text = season.name,
                    style = MaterialTheme.typography.displaySmall.copy(
                        fontWeight = FontWeight.Bold
                    ),
                    color = TextPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        },
        rightContent = {
            TvSceneActionRow(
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
                TvSceneActionRow(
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
    )
}

/**
 * Selector escénico de versiones para un episodio concreto de la serie,
 * mostrando packs de temporada y capítulos individuales claramente diferenciados.
 */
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
    onClose: () -> Unit,
    seriesBackdropUrl: String? = null
) {
    VersionsModalDialog(
        title = stringResource(R.string.detail_episode_versions_title, episode.displayCode),
        subtitle = episode.name,
        overview = episode.overview,
        thumbnailUrl = episode.imageUrl,
        backdropUrl = episode.imageUrl ?: seriesBackdropUrl,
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
 * Selector escénico integrado para elegir versión manual de una película o ficha individual
 * desde DetailScreen cuando hay múltiples versiones disponibles.
 */
@Composable
fun MediaVersionsModal(
    versions: List<ClassifiedMediaVersion>,
    selectedVersionId: String?,
    focusColor: Color,
    focusContent: Color,
    onSelectVersion: (String) -> Unit,
    onClose: () -> Unit,
    title: String? = null,
    backdropUrl: String? = null,
    overview: String? = null
) {
    VersionsModalDialog(
        title = stringResource(R.string.detail_versions_label),
        subtitle = title,
        overview = overview,
        thumbnailUrl = null,
        backdropUrl = backdropUrl,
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
    subtitle: String?,
    overview: String?,
    thumbnailUrl: String?,
    backdropUrl: String?,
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
    TvCinematicSceneOverlay(
        onDismiss = onClose,
        backdropUrl = backdropUrl,
        suppressInitialSelectRelease = false,
        actionsWidth = 500.dp,
        leftContent = {
            if (!thumbnailUrl.isNullOrBlank()) {
                Box(
                    modifier = Modifier
                        .width(240.dp)
                        .aspectRatio(16f / 9f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(TvPalette.SurfaceCard)
                ) {
                    AsyncImage(
                        model = thumbnailUrl,
                        contentDescription = subtitle ?: title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Layers,
                    contentDescription = null,
                    tint = focusColor,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = focusColor
                )
                if (!isLoading && versions.isNotEmpty()) {
                    TvPill(
                        text = pluralStringResource(R.plurals.torrent_options_count, versions.size, versions.size),
                        containerColor = TvPalette.GlassIdle,
                        textColor = TvPalette.TextSoft
                    )
                }
            }

            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.headlineMedium.copy(
                        fontWeight = FontWeight.Bold,
                        lineHeight = 32.sp
                    ),
                    color = TextPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            overview?.trim()?.takeIf { it.isNotBlank() }?.let { cleanOverview ->
                Text(
                    text = cleanOverview,
                    style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 22.sp),
                    color = TvPalette.TextMuted,
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis
                )
            }
        },
        rightContent = {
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
                        modifier = Modifier.heightIn(max = 460.dp)
                    )
                }
            }
        }
    )
}
