package tv.medusa.app.ui.components

import android.view.KeyEvent
import android.view.SoundEffectConstants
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
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Person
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
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.tv.material3.Border
import androidx.tv.material3.Button
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import coil.compose.AsyncImage
import kotlinx.coroutines.delay
import tv.medusa.app.R
import tv.medusa.app.domain.model.PersonSummary
import tv.medusa.app.ui.theme.AbyssVoid
import tv.medusa.app.ui.theme.BorderSubtle
import tv.medusa.app.ui.theme.TextPrimary
import tv.medusa.app.ui.theme.TvAccent
import tv.medusa.app.ui.theme.TvPalette
import tv.medusa.app.ui.theme.adaptiveDialogWidth
import tv.medusa.app.ui.util.handleTouchClick

/**
 * Menú contextual ligero para acciones rápidas sobre una [PersonCard] (Ver ficha / Favoritos).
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
    val dialogOpenedTime = remember { android.os.SystemClock.uptimeMillis() }
    var hasReleasedInitialPress by remember { mutableStateOf(false) }
    val firstFocusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        delay(50)
        runCatching { firstFocusRequester.requestFocus() }
    }
    LaunchedEffect(hasReleasedInitialPress) {
        if (hasReleasedInitialPress) {
            delay(50)
            runCatching { firstFocusRequester.requestFocus() }
        }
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
                .onPreviewKeyEvent { keyEvent ->
                    val native = keyEvent.nativeKeyEvent
                    if (native.keyCode == KeyEvent.KEYCODE_BACK || native.keyCode == KeyEvent.KEYCODE_ESCAPE) {
                        if (native.action == KeyEvent.ACTION_UP) onDismiss()
                        return@onPreviewKeyEvent true
                    }
                    val isSelect = native.keyCode == KeyEvent.KEYCODE_DPAD_CENTER ||
                        native.keyCode == KeyEvent.KEYCODE_ENTER ||
                        native.keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER ||
                        native.keyCode == KeyEvent.KEYCODE_BUTTON_A
                    if (isSelect) {
                        val elapsed = android.os.SystemClock.uptimeMillis() - dialogOpenedTime
                        if (native.downTime <= dialogOpenedTime || elapsed < 350L) {
                            if (native.action == KeyEvent.ACTION_UP) hasReleasedInitialPress = true
                            return@onPreviewKeyEvent true
                        }
                    }
                    false
                }
                .background(Color(0xCC06080E))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) {
                    if (android.os.SystemClock.uptimeMillis() - dialogOpenedTime > 300L) onDismiss()
                },
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .adaptiveDialogWidth(520.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(AbyssVoid.copy(alpha = 0.96f))
                    .border(BorderStroke(0.5.dp, BorderSubtle), RoundedCornerShape(18.dp))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) {}
                    .padding(24.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .width(56.dp)
                                .aspectRatio(2f / 3f)
                                .clip(RoundedCornerShape(8.dp))
                                .background(TvPalette.SurfaceCard)
                                .border(0.75.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(8.dp)),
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
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = person.name,
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary,
                                fontWeight = FontWeight.Bold,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            person.role?.takeIf { it.isNotBlank() }?.let { role ->
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = role,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TvPalette.TextSecondaryCool,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        PersonDialogActionButton(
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

                        PersonDialogActionButton(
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
                }
            }
        }
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun PersonDialogActionButton(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    focusColor: Color,
    focusContent: Color,
    iconTint: Color? = null,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }
    val contentColor = if (isFocused) focusContent else TvPalette.TextSoft

    Button(
        onClick = onClick,
        contentPadding = PaddingValues(start = 14.dp, end = 16.dp, top = 11.dp, bottom = 11.dp),
        scale = ButtonDefaults.scale(scale = 1.0f, focusedScale = 1.0f),
        colors = ButtonDefaults.colors(
            containerColor = Color(0x10FFFFFF),
            contentColor = contentColor,
            focusedContainerColor = focusColor,
            focusedContentColor = focusContent
        ),
        border = ButtonDefaults.border(border = Border.None, focusedBorder = Border.None),
        shape = ButtonDefaults.shape(RoundedCornerShape(10.dp)),
        modifier = modifier
            .fillMaxWidth()
            .onFocusChanged { isFocused = it.isFocused }
            .handleTouchClick { onClick() }
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (isFocused) focusContent else (iconTint ?: contentColor),
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = contentColor
            )
        }
    }
}
