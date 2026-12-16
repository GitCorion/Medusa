package tv.medusa.app.ui.components.contextmenu

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import kotlinx.coroutines.launch
import tv.medusa.app.domain.model.MediaItem
import tv.medusa.app.ui.components.MediaContextMenuDialog
import tv.medusa.app.ui.components.RecommendMediaDialog

/**
 * Controlador de estado para el menú contextual a nivel global.
 */
@Stable
class ContextMenuController {
    var activeItem by mutableStateOf<MediaItem?>(null)
        private set
    var isFromContinueWatching by mutableStateOf(false)
        private set

    fun showContextMenu(item: MediaItem, isContinueWatching: Boolean = false) {
        activeItem = item
        isFromContinueWatching = isContinueWatching
    }

    fun dismiss() {
        activeItem = null
        isFromContinueWatching = false
    }
}

val LocalContextMenuController = staticCompositionLocalOf<ContextMenuController?> { null }

/**
 * Host global del menú contextual.
 * Envuelve el árbol de navegación proveyendo [LocalContextMenuController],
 * permitiendo que cualquier [MediaCard] en cualquier pantalla (Inicio, Favoritos,
 * Ficha de detalle, Búsqueda, Géneros, Marcas) invoque el menú contextual automáticamente
 * al mantener pulsado el botón de selección del mando.
 */
@Composable
fun ContextMenuHost(
    controller: ContextMenuController,
    actionHandler: MediaActionHandler,
    accentColorKey: String,
    isMonochrome: Boolean,
    onPlayMedia: (String) -> Unit,
    onDetailMedia: (String) -> Unit,
    content: @Composable () -> Unit
) {
    CompositionLocalProvider(LocalContextMenuController provides controller) {
        content()

        val scope = rememberCoroutineScope()
        var recommendTarget by remember { mutableStateOf<Triple<MediaItem, String, String>?>(null) }
        var canRecommendActiveItem by remember { mutableStateOf(false) }

        val activeItem = controller.activeItem
        LaunchedEffect(activeItem?.id) {
            canRecommendActiveItem = if (activeItem != null) {
                actionHandler.canRecommend(activeItem)
            } else {
                false
            }
        }

        activeItem?.let { item ->
            MediaContextMenuDialog(
                item = item,
                accentColorKey = accentColorKey,
                isMonochrome = isMonochrome,
                isFromContinueWatching = controller.isFromContinueWatching,
                canRecommend = canRecommendActiveItem,
                onPlayMedia = { id ->
                    controller.dismiss()
                    onPlayMedia(id)
                },
                onPlayFromBeginning = { mediaItem ->
                    controller.dismiss()
                    actionHandler.playFromBeginning(mediaItem, onPlayMedia)
                },
                onDetailMedia = { id ->
                    controller.dismiss()
                    onDetailMedia(id)
                },
                onToggleFavorite = { mediaItem ->
                    actionHandler.toggleFavorite(mediaItem)
                    controller.dismiss()
                },
                onTogglePlayed = { mediaItem ->
                    actionHandler.togglePlayed(mediaItem)
                    controller.dismiss()
                },
                onRemoveFromContinue = { mediaItem ->
                    actionHandler.removeFromContinueWatching(mediaItem)
                    controller.dismiss()
                },
                onRecommend = { mediaItem ->
                    controller.dismiss()
                    scope.launch {
                        val auth = actionHandler.readServerAuth()
                        if (auth != null) {
                            recommendTarget = Triple(mediaItem, auth.first, auth.second)
                        }
                    }
                },
                onDismissRecommendation = { mediaItem ->
                    actionHandler.dismissRecommendation(mediaItem)
                    controller.dismiss()
                },
                onDismiss = { controller.dismiss() }
            )
        }

        recommendTarget?.let { (item, serverUrl, accessToken) ->
            RecommendMediaDialog(
                itemId = item.id,
                itemTitle = item.title,
                serverUrl = serverUrl,
                accessToken = accessToken,
                accentColorKey = accentColorKey,
                isMonochrome = isMonochrome,
                onDismiss = { recommendTarget = null }
            )
        }
    }
}
