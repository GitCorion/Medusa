package tv.medusa.app.ui.screens.player

import android.text.format.DateFormat
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Surface
import coil.compose.AsyncImage
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.delay
import tv.medusa.app.R
import tv.medusa.app.data.local.BUTTON_STYLE_ICONS_ONLY
import tv.medusa.app.data.local.BUTTON_STYLE_TEXT_ONLY
import tv.medusa.app.domain.model.PersonDetail
import tv.medusa.app.domain.model.PersonSummary
import tv.medusa.app.ui.components.AutoScrollingSynopsis
import tv.medusa.app.ui.theme.AbyssSurface
import tv.medusa.app.ui.theme.AbyssVoid
import tv.medusa.app.ui.theme.LocalButtonStyle
import tv.medusa.app.ui.theme.TextPrimary
import tv.medusa.app.ui.theme.TextSecondary
import tv.medusa.app.ui.theme.TvChipDefaults
import tv.medusa.app.ui.theme.TvCornerRadius
import tv.medusa.app.ui.theme.TvPalette
import tv.medusa.app.ui.util.MotionPrefs

/**
 * Integrated Apple TV+ style pause overlay aligned with Medusa's exact tokens:
 * - Soft directional gradient keeping the paused video frame clearly alive (0% blur).
 * - Zero idle borders, zero white outer focus rings, scale 1.0f, exact focusColor/focusContent contrast.
 * - Inline expandable cast detail right above the cast strip instead of replacing the whole screen.
 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun PlayerPauseOverlay(
    visible: Boolean,
    info: PlayerStreamInfo,
    selectedPerson: PersonDetail?,
    isLoadingPerson: Boolean,
    isMonochrome: Boolean,
    focusColor: Color,
    focusContent: Color,
    onResume: () -> Unit,
    onSelectPerson: (PersonSummary) -> Unit,
    onClearPerson: () -> Unit,
    modifier: Modifier = Modifier
) {
    val reduceMotion = MotionPrefs.reduceMotion(LocalContext.current)
    val resumeFocusRequester = remember { FocusRequester() }
    val backFocusRequester = remember { FocusRequester() }
    val animDuration = if (reduceMotion) 0 else 260

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(animDuration)),
        exit = fadeOut(tween(animDuration)),
        modifier = modifier.fillMaxSize()
    ) {
        val accent = if (isMonochrome) TextPrimary else focusColor
        val accentInk = if (isMonochrome) TvPalette.FocusInk else focusContent
        val inspectingCast = selectedPerson != null || isLoadingPerson

        LaunchedEffect(visible, inspectingCast, selectedPerson?.summary?.id) {
            if (!visible) return@LaunchedEffect
            delay(80L)
            runCatching {
                if (inspectingCast) {
                    backFocusRequester.requestFocus()
                } else {
                    resumeFocusRequester.requestFocus()
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.0f to AbyssVoid.copy(alpha = 0.28f),
                        0.45f to AbyssVoid.copy(alpha = 0.42f),
                        1.0f to AbyssVoid.copy(alpha = 0.88f)
                    )
                )
                .background(
                    Brush.horizontalGradient(
                        0.0f to AbyssVoid.copy(alpha = 0.80f),
                        0.55f to AbyssVoid.copy(alpha = 0.34f),
                        1.0f to Color.Transparent
                    )
                )
                .padding(horizontal = 48.dp, vertical = 36.dp)
        ) {
            PauseOverlayClock(modifier = Modifier.align(Alignment.TopEnd))

            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                // Top-left editorial identity (remains visible even when inspecting cast!)
                PauseEditorialIdentity(
                    info = info,
                    accent = accent,
                    accentInk = accentInk,
                    resumeFocusRequester = resumeFocusRequester,
                    onResume = onResume,
                    compact = inspectingCast
                )

                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    // Inline expandable cast detail card above the cast strip
                    AnimatedVisibility(
                        visible = inspectingCast,
                        enter = fadeIn(tween(if (reduceMotion) 0 else 200)) +
                            expandVertically(tween(if (reduceMotion) 0 else 220)),
                        exit = fadeOut(tween(if (reduceMotion) 0 else 160)) +
                            shrinkVertically(tween(if (reduceMotion) 0 else 180))
                    ) {
                        InlineCastDetailCard(
                            detail = selectedPerson,
                            isLoading = isLoadingPerson,
                            accent = accent,
                            accentInk = accentInk,
                            backFocusRequester = backFocusRequester,
                            onBack = onClearPerson
                        )
                    }

                    if (info.cast.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = stringResource(R.string.player_pause_cast).uppercase(Locale.getDefault()),
                                style = MaterialTheme.typography.labelMedium.copy(
                                    letterSpacing = 1.sp,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = TextSecondary
                            )
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                contentPadding = PaddingValues(end = 24.dp)
                            ) {
                                items(info.cast, key = { it.id.ifBlank { it.name } }) { person ->
                                    val isSelected = selectedPerson?.summary?.id == person.id
                                    PauseCastChip(
                                        person = person,
                                        isSelected = isSelected,
                                        accent = accent,
                                        accentInk = accentInk,
                                        onClick = { onSelectPerson(person) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PauseOverlayClock(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var formattedTime by remember {
        mutableStateOf(DateFormat.getTimeFormat(context).format(Date()))
    }
    LaunchedEffect(Unit) {
        while (true) {
            formattedTime = DateFormat.getTimeFormat(context).format(Date())
            delay(15_000L)
        }
    }
    Text(
        text = formattedTime,
        style = MaterialTheme.typography.titleLarge.copy(
            fontSize = 20.sp,
            fontWeight = FontWeight.Medium,
            fontFeatureSettings = "tnum"
        ),
        color = TextPrimary.copy(alpha = 0.88f),
        modifier = modifier
    )
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun PauseEditorialIdentity(
    info: PlayerStreamInfo,
    accent: Color,
    accentInk: Color,
    resumeFocusRequester: FocusRequester,
    onResume: () -> Unit,
    compact: Boolean
) {
    var logoFailed by remember(info.logoUrl) { mutableStateOf(false) }

    Column(
        modifier = Modifier.fillMaxWidth(0.58f),
        verticalArrangement = Arrangement.spacedBy(if (compact) 6.dp else 10.dp)
    ) {
        Text(
            text = stringResource(R.string.player_pause_watching).uppercase(Locale.getDefault()),
            style = MaterialTheme.typography.labelMedium.copy(
                letterSpacing = 1.2.sp,
                fontWeight = FontWeight.SemiBold
            ),
            color = accent
        )

        if (!info.logoUrl.isNullOrBlank() && !logoFailed) {
            AsyncImage(
                model = info.logoUrl,
                contentDescription = info.seriesTitle ?: info.title,
                contentScale = ContentScale.Fit,
                alignment = Alignment.CenterStart,
                onError = { logoFailed = true },
                modifier = Modifier
                    .height(if (compact) 48.dp else 68.dp)
                    .widthIn(max = 340.dp)
            )
        } else {
            Text(
                text = (info.seriesTitle?.takeIf { it.isNotBlank() } ?: info.title)
                    .ifBlank { stringResource(R.string.player_playing) },
                style = MaterialTheme.typography.displayMedium.copy(
                    fontSize = if (compact) 26.sp else 32.sp,
                    fontWeight = FontWeight.Bold
                ),
                color = TextPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }

        val subtitleParts = buildList {
            if (info.seasonNumber != null && info.episodeNumber != null) {
                add(String.format(Locale.US, "T%02d · E%02d", info.seasonNumber, info.episodeNumber))
            }
            if (!info.seriesTitle.isNullOrBlank() && info.title.isNotBlank() && info.title != info.seriesTitle) {
                add(info.title)
            }
            if (info.year != null && info.year > 0) {
                add(info.year.toString())
            }
            if (info.currentVersionName.isNotBlank()) {
                add(info.currentVersionName)
            }
        }
        if (subtitleParts.isNotEmpty()) {
            Text(
                text = subtitleParts.joinToString("  •  "),
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        if (!compact) {
            val cleanOverview = info.overview?.trim()?.takeIf {
                it.isNotBlank() &&
                    !it.startsWith("Sin descripción disponible", ignoreCase = true) &&
                    !it.startsWith("No description available", ignoreCase = true)
            }
            if (!cleanOverview.isNullOrBlank()) {
                AutoScrollingSynopsis(
                    text = cleanOverview,
                    style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 22.sp),
                    color = TvPalette.TextMuted,
                    maxHeight = 96.dp
                )
            }

            var isResumeFocused by remember { mutableStateOf(false) }
            val buttonStyle = LocalButtonStyle.current
            val showIcons = buttonStyle != BUTTON_STYLE_TEXT_ONLY
            val showText = buttonStyle != BUTTON_STYLE_ICONS_ONLY
            Surface(
                onClick = onResume,
                shape = ClickableSurfaceDefaults.shape(TvChipDefaults.Shape),
                scale = ClickableSurfaceDefaults.scale(scale = 1.0f, focusedScale = 1.0f),
                colors = ClickableSurfaceDefaults.colors(
                    containerColor = TvPalette.SurfaceChip,
                    focusedContainerColor = accent,
                    contentColor = TextPrimary,
                    focusedContentColor = accentInk
                ),
                border = ClickableSurfaceDefaults.border(
                    border = Border.None,
                    focusedBorder = Border.None
                ),
                modifier = Modifier
                    .padding(top = 4.dp)
                    .focusRequester(resumeFocusRequester)
                    .onFocusChanged { isResumeFocused = it.isFocused }
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(
                        horizontal = if (showText) 20.dp else 14.dp,
                        vertical = 10.dp
                    )
                ) {
                    if (showIcons) {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = stringResource(R.string.player_pause_resume),
                            tint = if (isResumeFocused) accentInk else TextPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    if (showText) {
                        Text(
                            text = stringResource(R.string.player_pause_resume),
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = if (isResumeFocused) accentInk else TextPrimary
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun PauseCastChip(
    person: PersonSummary,
    isSelected: Boolean,
    accent: Color,
    accentInk: Color,
    onClick: () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }
    val primaryTextColor = if (isFocused) accentInk else TextPrimary
    val secondaryTextColor = if (isFocused) accentInk.copy(alpha = 0.78f) else TextSecondary

    Surface(
        onClick = onClick,
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(TvCornerRadius.Card)),
        scale = ClickableSurfaceDefaults.scale(scale = 1.0f, focusedScale = 1.0f),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = if (isSelected) accent.copy(alpha = 0.22f) else AbyssSurface.copy(alpha = 0.80f),
            focusedContainerColor = accent,
            contentColor = TextPrimary,
            focusedContentColor = accentInk
        ),
        border = ClickableSurfaceDefaults.border(
            border = Border.None,
            focusedBorder = Border.None
        ),
        modifier = Modifier.onFocusChanged { isFocused = it.isFocused }
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(start = 8.dp, end = 16.dp, top = 7.dp, bottom = 7.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(if (isFocused) accentInk.copy(alpha = 0.16f) else TvPalette.GlassRaised)
            ) {
                if (!person.profileUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = person.profileUrl,
                        contentDescription = person.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Text(
                        text = person.name.take(1).uppercase(Locale.getDefault()),
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = primaryTextColor
                    )
                }
            }
            Column(modifier = Modifier.widthIn(max = 170.dp)) {
                Text(
                    text = person.name,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = primaryTextColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!person.role.isNullOrBlank()) {
                    Text(
                        text = person.role,
                        style = MaterialTheme.typography.bodySmall,
                        color = secondaryTextColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun InlineCastDetailCard(
    detail: PersonDetail?,
    isLoading: Boolean,
    accent: Color,
    accentInk: Color,
    backFocusRequester: FocusRequester,
    onBack: () -> Unit
) {
    var isBackFocused by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth(0.76f)
            .clip(RoundedCornerShape(TvCornerRadius.Card))
            .background(AbyssSurface.copy(alpha = 0.90f))
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            if (isLoading && detail == null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CircularProgressIndicator(
                        color = accent,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = stringResource(R.string.player_pause_loading_person),
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                }
            } else if (detail != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(56.dp)
                            .clip(CircleShape)
                            .background(TvPalette.GlassRaised)
                    ) {
                        if (!detail.summary.profileUrl.isNullOrBlank()) {
                            AsyncImage(
                                model = detail.summary.profileUrl,
                                contentDescription = detail.summary.name,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Text(
                                text = detail.summary.name.take(1).uppercase(Locale.getDefault()),
                                style = MaterialTheme.typography.titleLarge,
                                color = TextPrimary
                            )
                        }
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = detail.summary.name,
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val metaLine = listOfNotNull(
                            detail.knownForDepartment?.takeIf { it.isNotBlank() },
                            detail.birthday?.takeIf { it.isNotBlank() },
                            detail.placeOfBirth?.takeIf { it.isNotBlank() }
                        ).joinToString("  •  ")
                        if (metaLine.isNotBlank()) {
                            Text(
                                text = metaLine,
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            Surface(
                onClick = onBack,
                shape = ClickableSurfaceDefaults.shape(TvChipDefaults.Shape),
                scale = ClickableSurfaceDefaults.scale(scale = 1.0f, focusedScale = 1.0f),
                colors = ClickableSurfaceDefaults.colors(
                    containerColor = TvPalette.SurfaceChip,
                    focusedContainerColor = accent,
                    contentColor = TextPrimary,
                    focusedContentColor = accentInk
                ),
                border = ClickableSurfaceDefaults.border(
                    border = Border.None,
                    focusedBorder = Border.None
                ),
                modifier = Modifier
                    .focusRequester(backFocusRequester)
                    .onFocusChanged { isBackFocused = it.isFocused }
            ) {
                val backStyle = LocalButtonStyle.current
                val showBackIcons = backStyle != BUTTON_STYLE_TEXT_ONLY
                val showBackText = backStyle != BUTTON_STYLE_ICONS_ONLY
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(
                        horizontal = if (showBackText) 14.dp else 10.dp,
                        vertical = 8.dp
                    )
                ) {
                    if (showBackIcons) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.player_pause_back_to_cast),
                            tint = if (isBackFocused) accentInk else TextPrimary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    if (showBackText) {
                        Text(
                            text = stringResource(R.string.player_pause_back_to_cast),
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = if (isBackFocused) accentInk else TextPrimary
                        )
                    }
                }
            }
        }

        if (detail != null) {
            val bio = detail.biography?.trim()?.takeIf { it.isNotBlank() }
            if (bio != null) {
                AutoScrollingSynopsis(
                    text = bio,
                    style = MaterialTheme.typography.bodySmall.copy(lineHeight = 19.sp),
                    color = TvPalette.TextMuted,
                    maxHeight = 76.dp
                )
            }

            if (detail.inLibraryCredits.isNotEmpty()) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(detail.inLibraryCredits.take(8), key = { it.id }) { credit ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .clip(RoundedCornerShape(TvCornerRadius.BadgeMedium))
                                .background(TvPalette.GlassSubtle)
                                .padding(horizontal = 8.dp, vertical = 5.dp)
                        ) {
                            if (!credit.posterUrl.isNullOrBlank()) {
                                AsyncImage(
                                    model = credit.posterUrl,
                                    contentDescription = credit.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .width(24.dp)
                                        .height(34.dp)
                                        .clip(RoundedCornerShape(4.dp))
                                )
                            }
                            Text(
                                text = credit.title,
                                style = MaterialTheme.typography.labelSmall,
                                color = TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.widthIn(max = 140.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
