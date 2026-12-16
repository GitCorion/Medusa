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
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Movie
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
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.tv.material3.Button
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Icon
import androidx.tv.material3.Text
import coil.compose.AsyncImage
import kotlinx.coroutines.delay
import tv.medusa.app.R
import tv.medusa.app.domain.model.MediaItem
import tv.medusa.app.ui.theme.AbyssSurfaceElevated
import tv.medusa.app.ui.theme.AbyssVoid
import tv.medusa.app.ui.theme.AmberCinema
import tv.medusa.app.ui.theme.BorderSubtle
import tv.medusa.app.ui.theme.TextPrimary
import tv.medusa.app.ui.theme.TextSecondary
import tv.medusa.app.ui.theme.TvAccent
import tv.medusa.app.ui.theme.TvPalette
import tv.medusa.app.ui.theme.adaptiveDialogWidth
import tv.medusa.app.ui.util.handleTouchClick

/**
 * Aviso mostrado la primera vez que llegan recomendaciones nuevas para el usuario.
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

    LaunchedEffect(Unit) {
        delay(80)
        runCatching { primaryFocusRequester.requestFocus() }
    }

    BackHandler {
        onDismiss()
    }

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
                .background(Color(0xCC04060A))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss
                ),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier
                    .adaptiveDialogWidth(620.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(AbyssVoid.copy(alpha = 0.96f))
                    .border(BorderStroke(0.5.dp, Color(0x16FFFFFF)), RoundedCornerShape(24.dp))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    )
                    .padding(28.dp)
            ) {
                val single = items.singleOrNull()
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = if (isMonochrome) TextPrimary else AmberCinema,
                        modifier = Modifier.size(22.dp)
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
                        color = TextPrimary,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                Spacer(modifier = Modifier.height(18.dp))

                if (single != null) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(18.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Box(
                            modifier = Modifier
                                .width(200.dp)
                                .aspectRatio(16f / 9f)
                                .clip(RoundedCornerShape(12.dp))
                                .background(TvPalette.SurfaceCard)
                                .border(0.5.dp, Color(0x28FFFFFF), RoundedCornerShape(12.dp)),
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
                                    modifier = Modifier.size(32.dp)
                                )
                            }
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = single.title,
                                color = TextPrimary,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            single.year?.let { year ->
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = year.toString(),
                                    color = TextSecondary,
                                    fontSize = 13.sp
                                )
                            }
                            single.recommendationNote?.takeIf { it.isNotBlank() }?.let { note ->
                                Spacer(modifier = Modifier.height(10.dp))
                                Text(
                                    text = "«$note»",
                                    color = Color(0xFFE2E8F0),
                                    fontSize = 14.sp,
                                    fontStyle = FontStyle.Italic,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        val visibleItems = items.take(4)
                        visibleItems.forEachIndexed { idx, item ->
                            if (idx > 0) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(1.dp)
                                        .background(Color(0x12FFFFFF))
                                )
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 10.dp)
                            ) {
                                Text(
                                    text = item.recommendedBy?.takeIf { it.isNotBlank() }?.let {
                                        stringResource(R.string.recommendation_from_user, it)
                                    } ?: "",
                                    color = if (isMonochrome) TextSecondary else AmberCinema,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = item.title,
                                    color = TextPrimary,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                item.recommendationNote?.takeIf { it.isNotBlank() }?.let { note ->
                                    Text(
                                        text = "«$note»",
                                        color = TextSecondary,
                                        fontSize = 12.sp,
                                        fontStyle = FontStyle.Italic,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.width(170.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(22.dp))

                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    val primaryAction: () -> Unit = {
                        if (single != null) {
                            onOpenItem(single)
                        } else {
                            onGoToRow()
                        }
                    }
                    Button(
                        onClick = primaryAction,
                        colors = ButtonDefaults.colors(
                            containerColor = focusColor.copy(alpha = 0.24f),
                            contentColor = TextPrimary,
                            focusedContainerColor = focusColor,
                            focusedContentColor = focusContent
                        ),
                        shape = ButtonDefaults.shape(RoundedCornerShape(12.dp)),
                        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 11.dp),
                        modifier = Modifier
                            .weight(1f)
                            .handleTouchClick(onClick = primaryAction)
                            .focusRequester(primaryFocusRequester)
                    ) {
                        Text(
                            text = if (single != null) {
                                stringResource(R.string.recommendation_alert_open_detail)
                            } else {
                                stringResource(R.string.recommendation_alert_go_to_row)
                            },
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 14.sp
                        )
                    }

                    Button(
                        onClick = onDismiss,
                        colors = ButtonDefaults.colors(
                            containerColor = TvPalette.GlassIdle,
                            contentColor = TextPrimary,
                            focusedContainerColor = Color.White,
                            focusedContentColor = TvPalette.FocusInk
                        ),
                        shape = ButtonDefaults.shape(RoundedCornerShape(12.dp)),
                        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 11.dp),
                        modifier = Modifier
                            .weight(1f)
                            .handleTouchClick(onClick = onDismiss)
                    ) {
                        Text(
                            text = stringResource(R.string.recommendation_alert_later),
                            fontWeight = FontWeight.Medium,
                            fontSize = 14.sp
                        )
                    }
                }
            }
        }
    }
}
