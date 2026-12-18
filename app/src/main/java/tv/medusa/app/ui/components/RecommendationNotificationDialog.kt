package tv.medusa.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import coil.compose.AsyncImage
import kotlinx.coroutines.delay
import tv.medusa.app.R
import tv.medusa.app.domain.model.MediaItem
import tv.medusa.app.ui.theme.AmberCinema
import tv.medusa.app.ui.theme.TextPrimary
import tv.medusa.app.ui.theme.TextSecondary
import tv.medusa.app.ui.theme.TvAccent
import tv.medusa.app.ui.theme.TvPalette
import tv.medusa.app.ui.theme.TvPill

/**
 * Escena TV-first para las recomendaciones entrantes nuevas del usuario.
 * Al cerrarlo con cualquier botón, el llamador marca las recomendaciones como notificadas
 * en el servidor para no volver a mostrar el aviso en otros dispositivos.
 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun RecommendationNotificationDialog(
    items: List<MediaItem>,
    accentColorKey: String,
    isMonochrome: Boolean,
    onOpenItem: (MediaItem) -> Unit,
    onGoToRow: () -> Unit,
    onDismiss: () -> Unit
) {
    if (items.isEmpty()) return

    val focusColor = if (isMonochrome) TextPrimary else TvAccent.getColor(accentColorKey)
    val focusContent = if (isMonochrome) TvPalette.FocusInk else TvAccent.getFocusedContentColor(accentColorKey)
    val primaryFocusRequester = remember { FocusRequester() }
    val single = items.singleOrNull()
    val leadItem = single ?: items.first()

    LaunchedEffect(Unit) {
        delay(80)
        runCatching { primaryFocusRequester.requestFocus() }
    }

    TvCinematicSceneOverlay(
        onDismiss = onDismiss,
        backdropUrl = leadItem.backdropUrl ?: leadItem.posterUrl,
        suppressInitialSelectRelease = false,
        actionsWidth = 380.dp,
        leftContent = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = null,
                    tint = if (isMonochrome) TextPrimary else AmberCinema,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = if (single != null) {
                        stringResource(
                            R.string.recommendation_alert_title_single,
                            single.recommendedBy?.ifBlank { null } ?: "Jellyfin"
                        )
                    } else {
                        stringResource(R.string.recommendation_alert_title_plural, items.size)
                    },
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.4.sp
                    ),
                    color = if (isMonochrome) TextPrimary else AmberCinema
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            if (single != null) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(22.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(
                        modifier = Modifier
                            .width(240.dp)
                            .aspectRatio(16f / 9f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(TvPalette.SurfaceCard),
                        contentAlignment = Alignment.Center
                    ) {
                        val img = single.backdropUrl ?: single.posterUrl
                        if (!img.isNullOrBlank()) {
                            AsyncImage(
                                model = img,
                                contentDescription = single.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Icon(
                                imageVector = if (single.type.equals("Series", true)) Icons.Rounded.Tv else Icons.Rounded.Movie,
                                contentDescription = null,
                                tint = Color(0x66FFFFFF),
                                modifier = Modifier.size(34.dp)
                            )
                        }
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = single.title,
                            style = MaterialTheme.typography.headlineMedium.copy(
                                fontWeight = FontWeight.Bold,
                                lineHeight = 32.sp
                            ),
                            color = TextPrimary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        single.year?.let { year ->
                            Text(
                                text = year.toString(),
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary
                            )
                        }
                        single.recommendationNote?.takeIf { it.isNotBlank() }?.let { note ->
                            Text(
                                text = "«$note»",
                                style = MaterialTheme.typography.bodyLarge.copy(fontStyle = FontStyle.Italic),
                                color = TvPalette.TextSoft,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            } else {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items.take(4).forEach { item ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(TvPalette.GlassSubtle.copy(alpha = 0.7f))
                                .padding(horizontal = 14.dp, vertical = 10.dp)
                        ) {
                            item.recommendedBy?.takeIf { it.isNotBlank() }?.let { sender: String ->
                                TvPill(
                                    text = stringResource(R.string.recommendation_from_user, sender),
                                    containerColor = if (isMonochrome) TvPalette.GlassIdle else AmberCinema.copy(alpha = 0.20f),
                                    textColor = if (isMonochrome) TextPrimary else AmberCinema
                                )
                            }
                            Text(
                                text = item.title,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            item.recommendationNote?.takeIf { it.isNotBlank() }?.let { note ->
                                Text(
                                    text = "«$note»",
                                    style = MaterialTheme.typography.bodySmall.copy(fontStyle = FontStyle.Italic),
                                    color = TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.width(160.dp)
                                )
                            }
                        }
                    }
                }
            }
        },
        rightContent = {
            TvSceneActionRow(
                label = if (single != null) {
                    stringResource(R.string.recommendation_alert_open_detail)
                } else {
                    stringResource(R.string.recommendation_alert_go_to_row)
                },
                icon = Icons.AutoMirrored.Rounded.ArrowForward,
                focusColor = focusColor,
                focusContent = focusContent,
                isSelected = true,
                modifier = Modifier.focusRequester(primaryFocusRequester),
                onClick = {
                    if (single != null) {
                        onOpenItem(single)
                    } else {
                        onGoToRow()
                    }
                }
            )

            TvSceneActionRow(
                label = stringResource(R.string.recommendation_alert_later),
                icon = Icons.Rounded.Schedule,
                focusColor = focusColor,
                focusContent = focusContent,
                onClick = onDismiss
            )
        }
    )
}
