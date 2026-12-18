package tv.medusa.app.ui.components

import android.view.SoundEffectConstants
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Person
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
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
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
import tv.medusa.app.domain.model.PersonSummary
import tv.medusa.app.ui.theme.TextPrimary
import tv.medusa.app.ui.theme.TvAccent
import tv.medusa.app.ui.theme.TvPalette

/**
 * Escena contextual TV-first para acciones rápidas sobre una [PersonCard] (Ver ficha / Favoritos).
 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun PersonContextMenuDialog(
    person: PersonSummary,
    accentColorKey: String,
    isMonochrome: Boolean,
    onOpenDetail: (PersonSummary) -> Unit,
    onToggleFavorite: (PersonSummary) -> Unit,
    onDismiss: () -> Unit
) {
    val view = LocalView.current
    val focusColor = if (isMonochrome) TextPrimary else TvAccent.getColor(accentColorKey)
    val focusContent = if (isMonochrome) TvPalette.FocusInk else TvAccent.getFocusedContentColor(accentColorKey)
    val firstFocusRequester = remember { FocusRequester() }

    LaunchedEffect(person.id) {
        delay(60)
        runCatching { firstFocusRequester.requestFocus() }
    }

    TvCinematicSceneOverlay(
        onDismiss = onDismiss,
        backdropUrl = person.profileUrl,
        suppressInitialSelectRelease = true,
        actionsWidth = 380.dp,
        leftContent = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(24.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .width(150.dp)
                        .aspectRatio(2f / 3f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(TvPalette.SurfaceCard),
                    contentAlignment = Alignment.Center
                ) {
                    if (!person.profileUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = person.profileUrl,
                            contentDescription = person.name,
                            contentScale = ContentScale.Crop,
                            alignment = Alignment.TopCenter,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Person,
                            contentDescription = null,
                            tint = Color.White.copy(alpha = 0.5f),
                            modifier = Modifier.size(44.dp)
                        )
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = person.name,
                        style = MaterialTheme.typography.headlineMedium.copy(
                            fontWeight = FontWeight.Bold,
                            lineHeight = 32.sp
                        ),
                        color = TextPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    person.role?.takeIf { it.isNotBlank() }?.let { role ->
                        Text(
                            text = role,
                            style = MaterialTheme.typography.bodyLarge,
                            color = TvPalette.TextSecondaryCool,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        },
        rightContent = {
            Text(
                text = stringResource(R.string.context_menu_options),
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.8.sp
                ),
                color = TvPalette.TextSecondaryCool
            )
            Spacer(modifier = Modifier.height(4.dp))

            TvSceneActionRow(
                label = stringResource(R.string.person_context_view_detail),
                icon = Icons.Rounded.Person,
                focusColor = focusColor,
                focusContent = focusContent,
                modifier = Modifier.focusRequester(firstFocusRequester),
                onClick = {
                    view.playSoundEffect(SoundEffectConstants.CLICK)
                    onOpenDetail(person)
                }
            )

            TvSceneActionRow(
                label = if (person.isFavorite) {
                    stringResource(R.string.context_menu_remove_favorite)
                } else {
                    stringResource(R.string.context_menu_add_favorite)
                },
                icon = if (person.isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                iconTint = if (person.isFavorite && !isMonochrome) TvPalette.SemanticFavorite else null,
                focusColor = focusColor,
                focusContent = focusContent,
                onClick = {
                    view.playSoundEffect(SoundEffectConstants.CLICK)
                    onToggleFavorite(person)
                }
            )
        }
    )
}
