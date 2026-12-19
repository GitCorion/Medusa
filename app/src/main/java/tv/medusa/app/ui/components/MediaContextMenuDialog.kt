package tv.medusa.app.ui.components

import android.view.SoundEffectConstants
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material.icons.rounded.VisibilityOff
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import coil.compose.AsyncImage
import kotlinx.coroutines.delay
import tv.medusa.app.R
import tv.medusa.app.data.remote.medusa.RecommendationCreateResponseDto
import tv.medusa.app.data.remote.medusa.RecommendationTargetsResponseDto
import tv.medusa.app.domain.model.MediaItem
import tv.medusa.app.ui.theme.TextPrimary
import tv.medusa.app.ui.theme.TextSecondary
import tv.medusa.app.ui.theme.TvAccent
import tv.medusa.app.ui.theme.TvPalette
import tv.medusa.app.ui.theme.TvPill
import tv.medusa.app.ui.theme.TvRatingBadge

private data class ContextActionItem(
    val id: String,
    val label: String,
    val icon: ImageVector,
    val iconTint: Color? = null,
    val action: () -> Unit
)

private enum class MediaContextPage {
    ACTIONS,
    RECOMMEND
}

@Composable
fun MediaContextMenuDialog(
    item: MediaItem,
    accentColorKey: String,
    isMonochrome: Boolean,
    isFromContinueWatching: Boolean = false,
    canRecommend: Boolean = false,
    onPlayMedia: (String) -> Unit,
    onPlayFromBeginning: (MediaItem) -> Unit,
    onDetailMedia: (String) -> Unit,
    onToggleFavorite: (MediaItem) -> Unit,
    onTogglePlayed: (MediaItem) -> Unit,
    onRemoveFromContinue: (MediaItem) -> Unit,
    onRecommend: ((MediaItem) -> Unit)? = null,
    onDismissRecommendation: ((MediaItem) -> Unit)? = null,
    onDismiss: () -> Unit,
    onLoadRecommendationTargets: (suspend () -> Result<RecommendationTargetsResponseDto>)? = null,
    onSendRecommendation: (suspend (toUserIds: List<String>, note: String?) -> Result<RecommendationCreateResponseDto>)? = null
) {
    val view = LocalView.current
    val focusColor = if (isMonochrome) TextPrimary else TvAccent.getColor(accentColorKey)
    val focusContent = if (isMonochrome) TvPalette.FocusInk else TvAccent.getFocusedContentColor(accentColorKey)

    val firstFocusRequester = remember(item.id) { FocusRequester() }
    var currentPage by remember(item.id) { mutableStateOf(MediaContextPage.ACTIONS) }
    val supportsInlineRecommend = onLoadRecommendationTargets != null && onSendRecommendation != null

    LaunchedEffect(item.id, currentPage) {
        if (currentPage == MediaContextPage.ACTIONS) {
            delay(60)
            runCatching { firstFocusRequester.requestFocus() }
        }
    }

    val stringResume = stringResource(R.string.context_menu_resume)
    val stringPlayFromStart = stringResource(R.string.context_menu_play_from_start)
    val stringPlay = stringResource(R.string.context_menu_play)
    val stringDetails = stringResource(R.string.context_menu_view_details)
    val stringGoToSeries = stringResource(R.string.context_menu_go_to_series)
    val stringMarkWatched = stringResource(R.string.context_menu_mark_watched)
    val stringMarkUnwatched = stringResource(R.string.context_menu_mark_unwatched)
    val stringAddFavorite = stringResource(R.string.context_menu_add_favorite)
    val stringRemoveFavorite = stringResource(R.string.context_menu_remove_favorite)
    val stringRemoveFromContinue = stringResource(R.string.context_menu_remove_from_continue)
    val stringRecommend = stringResource(R.string.context_menu_recommend)
    val stringDismissRecommendation = stringResource(R.string.context_menu_dismiss_recommendation)

    val actions = remember(item, isFromContinueWatching, canRecommend, supportsInlineRecommend) {
        val list = mutableListOf<ContextActionItem>()
        val hasProgress = item.playbackPositionTicks > 0
        val isEpisode = item.type.equals("Episode", ignoreCase = true)

        if (hasProgress) {
            list.add(
                ContextActionItem(
                    id = "resume",
                    label = stringResume,
                    icon = Icons.Rounded.PlayArrow,
                    action = { onPlayMedia(item.id) }
                )
            )
            list.add(
                ContextActionItem(
                    id = "start_from_beginning",
                    label = stringPlayFromStart,
                    icon = Icons.Rounded.Replay,
                    action = { onPlayFromBeginning(item) }
                )
            )
        } else {
            list.add(
                ContextActionItem(
                    id = "play",
                    label = stringPlay,
                    icon = Icons.Rounded.PlayArrow,
                    action = { onPlayMedia(item.id) }
                )
            )
        }

        list.add(
            ContextActionItem(
                id = "details",
                label = stringDetails,
                icon = Icons.Rounded.Info,
                action = { onDetailMedia(item.id) }
            )
        )

        if (isEpisode && !item.seriesId.isNullOrBlank()) {
            list.add(
                ContextActionItem(
                    id = "go_to_series",
                    label = stringGoToSeries,
                    icon = Icons.Rounded.Tv,
                    action = { onDetailMedia(item.seriesId) }
                )
            )
        }

        if (item.isPlayed) {
            list.add(
                ContextActionItem(
                    id = "mark_unwatched",
                    label = stringMarkUnwatched,
                    icon = Icons.Rounded.VisibilityOff,
                    action = { onTogglePlayed(item) }
                )
            )
        } else {
            list.add(
                ContextActionItem(
                    id = "mark_watched",
                    label = stringMarkWatched,
                    icon = Icons.Rounded.Check,
                    action = { onTogglePlayed(item) }
                )
            )
        }

        if (item.isFavorite) {
            list.add(
                ContextActionItem(
                    id = "remove_favorite",
                    label = stringRemoveFavorite,
                    icon = Icons.Rounded.Favorite,
                    iconTint = if (!isMonochrome) TvPalette.SemanticFavorite else null,
                    action = { onToggleFavorite(item) }
                )
            )
        } else {
            list.add(
                ContextActionItem(
                    id = "add_favorite",
                    label = stringAddFavorite,
                    icon = Icons.Rounded.FavoriteBorder,
                    action = { onToggleFavorite(item) }
                )
            )
        }

        val canRemoveFromContinue = isFromContinueWatching ||
            hasProgress ||
            isEpisode ||
            (item.playedEpisodes ?: 0) > 0

        if (canRemoveFromContinue) {
            list.add(
                ContextActionItem(
                    id = "remove_continue",
                    label = stringRemoveFromContinue,
                    icon = Icons.Rounded.DeleteOutline,
                    iconTint = if (!isMonochrome) TvPalette.SemanticError else null,
                    action = { onRemoveFromContinue(item) }
                )
            )
        }

        if (canRecommend && (supportsInlineRecommend || onRecommend != null)) {
            list.add(
                ContextActionItem(
                    id = "recommend",
                    label = stringRecommend,
                    icon = Icons.AutoMirrored.Rounded.Send,
                    action = {
                        if (supportsInlineRecommend) {
                            currentPage = MediaContextPage.RECOMMEND
                        } else {
                            onRecommend?.invoke(item)
                        }
                    }
                )
            )
        }

        if (!item.recommendationId.isNullOrBlank() && onDismissRecommendation != null) {
            list.add(
                ContextActionItem(
                    id = "dismiss_recommendation",
                    label = stringDismissRecommendation,
                    icon = Icons.Rounded.DeleteOutline,
                    iconTint = if (!isMonochrome) TvPalette.SemanticError else null,
                    action = { onDismissRecommendation(item) }
                )
            )
        }

        list
    }

    val handleDismissOrBack: () -> Unit = {
        if (currentPage == MediaContextPage.RECOMMEND) {
            currentPage = MediaContextPage.ACTIONS
        } else {
            onDismiss()
        }
    }

    TvCinematicSceneOverlay(
        onDismiss = handleDismissOrBack,
        backdropUrl = item.backdropUrl ?: item.posterUrl,
        suppressInitialSelectRelease = true,
        actionsWidth = 410.dp,
        leftContent = {
            MediaContextLeftIdentity(
                item = item,
                focusColor = focusColor,
                rightFocusRequester = if (currentPage == MediaContextPage.ACTIONS) firstFocusRequester else null
            )
        },
        rightContent = {
            AnimatedContent(
                targetState = currentPage,
                transitionSpec = {
                    val forward = targetState == MediaContextPage.RECOMMEND
                    val motion = spring<IntOffset>(
                        dampingRatio = 0.85f,
                        stiffness = Spring.StiffnessMediumLow
                    )
                    (slideInHorizontally(motion) { if (forward) it / 3 else -it / 3 } + fadeIn(tween(180))) togetherWith
                        (slideOutHorizontally(motion) { if (forward) -it / 3 else it / 3 } + fadeOut(tween(120))) using
                        SizeTransform(clip = false)
                },
                label = "media_context_right_page"
            ) { page ->
                if (page == MediaContextPage.RECOMMEND && supportsInlineRecommend) {
                    RecommendRightPanel(
                        itemId = item.id,
                        accentColorKey = accentColorKey,
                        isMonochrome = isMonochrome,
                        focusColor = focusColor,
                        focusContent = focusContent,
                        onLoadTargets = onLoadRecommendationTargets!!,
                        onSendRecommendation = onSendRecommendation!!,
                        onSuccess = onDismiss,
                        onBackStep = { currentPage = MediaContextPage.ACTIONS }
                    )
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 520.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.context_menu_options),
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.8.sp
                            ),
                            color = TvPalette.TextSecondaryCool
                        )
                        Spacer(modifier = Modifier.height(2.dp))

                        actions.forEachIndexed { index, actionItem ->
                            TvSceneActionRow(
                                label = actionItem.label,
                                icon = actionItem.icon,
                                iconTint = actionItem.iconTint,
                                focusColor = focusColor,
                                focusContent = focusContent,
                                modifier = if (index == 0) Modifier.focusRequester(firstFocusRequester) else Modifier,
                                onClick = {
                                    view.playSoundEffect(SoundEffectConstants.CLICK)
                                    actionItem.action()
                                }
                            )
                        }
                    }
                }
            }
        }
    )
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun MediaContextLeftIdentity(
    item: MediaItem,
    focusColor: Color,
    rightFocusRequester: FocusRequester?
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(22.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Box(
            modifier = Modifier
                .width(136.dp)
                .aspectRatio(2f / 3f)
                .clip(RoundedCornerShape(12.dp))
                .background(TvPalette.SurfaceCard),
            contentAlignment = Alignment.Center
        ) {
            if (!item.posterUrl.isNullOrBlank()) {
                AsyncImage(
                    model = item.posterUrl,
                    contentDescription = item.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Icon(
                    imageVector = if (item.type.equals("Series", true)) Icons.Rounded.Tv else Icons.Rounded.Movie,
                    contentDescription = null,
                    tint = TvPalette.Placeholder,
                    modifier = Modifier.size(40.dp)
                )
            }

            if (item.playbackPositionTicks > 0) {
                val progressFraction = computeContinueWatchingProgressFraction(item)
                    .takeIf { it > 0f } ?: 0.45f
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .align(Alignment.BottomCenter)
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
            if (!item.seriesName.isNullOrBlank() && item.type.equals("Episode", true)) {
                Text(
                    text = item.seriesName,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = focusColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            var logoFailed by remember(item.id, item.logoUrl) { mutableStateOf(false) }
            if (!item.logoUrl.isNullOrBlank() && !logoFailed) {
                AsyncImage(
                    model = item.logoUrl,
                    contentDescription = item.title,
                    contentScale = ContentScale.Fit,
                    alignment = Alignment.CenterStart,
                    onError = { logoFailed = true },
                    modifier = Modifier
                        .fillMaxWidth(0.9f)
                        .heightIn(max = 68.dp)
                )
            } else {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.headlineMedium.copy(
                        fontWeight = FontWeight.Bold,
                        lineHeight = 32.sp
                    ),
                    color = TextPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (item.year != null && item.year > 0) {
                    Text(
                        text = item.year.toString(),
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                        color = TextSecondary
                    )
                }
                if (item.rating != null && item.rating > 0f) {
                    TvRatingBadge(rating = item.rating, compact = false)
                }
                if (item.isPlayed) {
                    TvPill(
                        text = stringResource(R.string.detail_watched),
                        containerColor = Color(0x2E34D399),
                        textColor = Color(0xFF34D399)
                    )
                }
            }
        }
    }

    item.overview?.trim()?.takeIf { it.isNotBlank() }?.let { synopsis ->
        Spacer(modifier = Modifier.height(6.dp))
        TvSceneScrollableSynopsis(
            text = synopsis,
            rightFocusRequester = rightFocusRequester,
            focusColor = focusColor,
            modifier = Modifier.heightIn(max = 170.dp)
        )
    }
}
