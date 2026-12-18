package tv.medusa.app.ui.screens.player

import android.text.format.DateFormat
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import tv.medusa.app.domain.model.PersonDetail
import tv.medusa.app.domain.model.PersonSummary
import tv.medusa.app.ui.components.AutoScrollingSynopsis
import tv.medusa.app.ui.theme.TextPrimary
import tv.medusa.app.ui.theme.TextSecondary
import tv.medusa.app.ui.theme.TvPalette
import tv.medusa.app.ui.util.MotionPrefs

/**
 * Apple TV+ / X-Ray style editorial pause overlay shown when playback is paused cleanly
 * and player HUD controls are hidden. Keeps zero real-time blur and respects MotionPrefs.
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

    val animDuration = if (reduceMotion) 0 else 280

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(animDuration)),
        exit = fadeOut(tween(animDuration)),
        modifier = modifier.fillMaxSize()
    ) {
        val accent = if (isMonochrome) TextPrimary else focusColor
        val accentInk = if (isMonochrome) TvPalette.FocusInk else focusContent

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.horizontalGradient(
                        0.0f to Color(0xEB04060A),
                        0.56f to Color(0xB804060A),
                        1.0f to Color(0x4504060A)
                    )
                )
                .padding(horizontal = 56.dp, vertical = 40.dp)
        ) {
            // Top-right unobtrusive live wall-clock
            PauseOverlayClock(
                modifier = Modifier.align(Alignment.TopEnd)
            )

            val showPersonView = selectedPerson != null || isLoadingPerson

            LaunchedEffect(visible, showPersonView, selectedPerson?.summary?.id) {
                if (!visible) return@LaunchedEffect
                delay(80L)
                runCatching {
                    if (showPersonView) {
                        backFocusRequester.requestFocus()
                    } else {
                        resumeFocusRequester.requestFocus()
                    }
                }
            }

            AnimatedContent(
                targetState = showPersonView,
                transitionSpec = {
                    fadeIn(tween(if (reduceMotion) 0 else 200)) togetherWith
                        fadeOut(tween(if (reduceMotion) 0 else 160))
                },
                label = "pauseOverlayMode"
            ) { inspectingCast ->
                if (inspectingCast) {
                    PauseCastDetailView(
                        detail = selectedPerson,
                        isLoading = isLoadingPerson,
                        accent = accent,
                        accentInk = accentInk,
                        backFocusRequester = backFocusRequester,
                        onBack = onClearPerson
                    )
                } else {
                    PauseEditorialOverview(
                        info = info,
                        accent = accent,
                        accentInk = accentInk,
                        resumeFocusRequester = resumeFocusRequester,
                        onResume = onResume,
                        onSelectPerson = onSelectPerson
                    )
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
            fontSize = 22.sp,
            fontWeight = FontWeight.Medium,
            fontFeatureSettings = "tnum"
        ),
        color = TextPrimary.copy(alpha = 0.85f),
        modifier = modifier
    )
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun PauseEditorialOverview(
    info: PlayerStreamInfo,
    accent: Color,
    accentInk: Color,
    resumeFocusRequester: FocusRequester,
    onResume: () -> Unit,
    onSelectPerson: (PersonSummary) -> Unit
) {
    var logoFailed by remember(info.logoUrl) { mutableStateOf(false) }

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.62f)
                .weight(1f, fill = false),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = stringResource(R.string.player_pause_watching).uppercase(Locale.getDefault()),
                style = MaterialTheme.typography.labelLarge.copy(
                    letterSpacing = 1.4.sp,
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
                        .height(74.dp)
                        .widthIn(max = 360.dp)
                )
            } else {
                Text(
                    text = (info.seriesTitle?.takeIf { it.isNotBlank() } ?: info.title)
                        .ifBlank { stringResource(R.string.player_playing) },
                    style = MaterialTheme.typography.displayMedium.copy(
                        fontSize = 34.sp,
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
                    style = MaterialTheme.typography.titleMedium,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            val cleanOverview = info.overview?.trim()?.takeIf {
                it.isNotBlank() &&
                    !it.startsWith("Sin descripción disponible", ignoreCase = true) &&
                    !it.startsWith("No description available", ignoreCase = true)
            }
            if (!cleanOverview.isNullOrBlank()) {
                AutoScrollingSynopsis(
                    text = cleanOverview,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        lineHeight = 22.sp
                    ),
                    color = TvPalette.TextMuted,
                    maxHeight = 110.dp
                )
            }

            Spacer(modifier = Modifier.height(4.dp))

            Surface(
                onClick = onResume,
                shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(999.dp)),
                scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
                colors = ClickableSurfaceDefaults.colors(
                    containerColor = Color(0xCC161C28),
                    focusedContainerColor = accent,
                    contentColor = TextPrimary,
                    focusedContentColor = accentInk
                ),
                border = ClickableSurfaceDefaults.border(
                    border = Border(
                        border = BorderStroke(1.dp, Color(0x33FFFFFF)),
                        shape = RoundedCornerShape(999.dp)
                    ),
                    focusedBorder = Border(
                        border = BorderStroke(2.dp, Color.White.copy(alpha = 0.9f)),
                        shape = RoundedCornerShape(999.dp)
                    )
                ),
                modifier = Modifier.focusRequester(resumeFocusRequester)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(horizontal = 22.dp, vertical = 10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = stringResource(R.string.player_pause_resume),
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                    )
                }
            }
        }

        if (info.cast.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = stringResource(R.string.player_pause_cast).uppercase(Locale.getDefault()),
                    style = MaterialTheme.typography.labelMedium.copy(
                        letterSpacing = 1.sp,
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = TextSecondary
                )
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(end = 24.dp)
                ) {
                    items(info.cast, key = { it.id.ifBlank { it.name } }) { person ->
                        PauseCastChip(
                            person = person,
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

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun PauseCastChip(
    person: PersonSummary,
    accent: Color,
    accentInk: Color,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(999.dp)),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = Color(0xCC121722),
            focusedContainerColor = accent,
            contentColor = TextPrimary,
            focusedContentColor = accentInk
        ),
        border = ClickableSurfaceDefaults.border(
            border = Border(
                border = BorderStroke(1.dp, Color(0x26FFFFFF)),
                shape = RoundedCornerShape(999.dp)
            ),
            focusedBorder = Border(
                border = BorderStroke(2.dp, Color.White.copy(alpha = 0.85f)),
                shape = RoundedCornerShape(999.dp)
            )
        )
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(start = 6.dp, end = 16.dp, top = 6.dp, bottom = 6.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF1F2737))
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
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary
                    )
                }
            }
            Column(modifier = Modifier.widthIn(max = 170.dp)) {
                Text(
                    text = person.name,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!person.role.isNullOrBlank()) {
                    Text(
                        text = person.role,
                        style = MaterialTheme.typography.bodySmall,
                        color = TvPalette.TextMuted.copy(alpha = 0.78f),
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
private fun PauseCastDetailView(
    detail: PersonDetail?,
    isLoading: Boolean,
    accent: Color,
    accentInk: Color,
    backFocusRequester: FocusRequester,
    onBack: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(0.72f),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Surface(
                onClick = onBack,
                shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(999.dp)),
                scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
                colors = ClickableSurfaceDefaults.colors(
                    containerColor = Color(0xCC161C28),
                    focusedContainerColor = accent,
                    contentColor = TextPrimary,
                    focusedContentColor = accentInk
                ),
                modifier = Modifier.focusRequester(backFocusRequester)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 9.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = stringResource(R.string.player_pause_back_to_cast),
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
                    )
                }
            }

            if (isLoading && detail == null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.padding(top = 24.dp)
                ) {
                    CircularProgressIndicator(
                        color = accent,
                        strokeWidth = 2.5.dp,
                        modifier = Modifier.size(22.dp)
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
                    horizontalArrangement = Arrangement.spacedBy(20.dp)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(96.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF1F2737))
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
                                style = MaterialTheme.typography.headlineLarge,
                                color = TextPrimary
                            )
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = detail.summary.name,
                            style = MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.Bold),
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
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                val bio = detail.biography?.trim()?.takeIf { it.isNotBlank() }
                if (bio != null) {
                    AutoScrollingSynopsis(
                        text = bio,
                        style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 22.sp),
                        color = TvPalette.TextMuted,
                        maxHeight = 140.dp
                    )
                }

                if (detail.inLibraryCredits.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = stringResource(R.string.player_pause_in_library, detail.inLibraryCredits.size),
                            style = MaterialTheme.typography.labelLarge,
                            color = TextSecondary
                        )
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            items(detail.inLibraryCredits.take(8), key = { it.id }) { credit ->
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(Color(0x99121722))
                                        .padding(horizontal = 10.dp, vertical = 6.dp)
                                ) {
                                    if (!credit.posterUrl.isNullOrBlank()) {
                                        AsyncImage(
                                            model = credit.posterUrl,
                                            contentDescription = credit.title,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .width(28.dp)
                                                .height(40.dp)
                                                .clip(RoundedCornerShape(4.dp))
                                        )
                                    }
                                    Text(
                                        text = credit.title,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.widthIn(max = 150.dp)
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
