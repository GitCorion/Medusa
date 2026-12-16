package tv.medusa.app.ui.components.contextmenu

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import tv.medusa.app.data.local.UserPreferencesRepository
import tv.medusa.app.data.remote.medusa.RecommendationCreateResponseDto
import tv.medusa.app.data.remote.medusa.RecommendationTargetsResponseDto
import tv.medusa.app.data.repository.MediaRepository
import tv.medusa.app.data.repository.MedusaSyncRepository
import tv.medusa.app.domain.model.MediaItem
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Gestor centralizado de acciones de medios para toda la aplicación.
 * Permite ejecutar acciones contextuales (favoritos, visto, continuar viendo, reproducir)
 * desde cualquier pantalla sin duplicar lógica en cada ViewModel.
 */
@Singleton
class MediaActionHandler @Inject constructor(
    private val mediaRepository: MediaRepository,
    private val userPreferencesRepository: UserPreferencesRepository
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _onRemoveFromContinueWatching = MutableSharedFlow<MediaItem>(extraBufferCapacity = 64)
    val onRemoveFromContinueWatching = _onRemoveFromContinueWatching.asSharedFlow()

    private val _onMediaChanged = MutableSharedFlow<Unit>(extraBufferCapacity = 64)
    val onMediaChanged = _onMediaChanged.asSharedFlow()

    fun toggleFavorite(item: MediaItem) {
        val newFav = !item.isFavorite
        scope.launch {
            val prefs = userPreferencesRepository.userPreferencesFlow.first()
            mediaRepository.toggleFavorite(
                serverUrl = prefs.jellyfinServerUrl,
                userId = prefs.jellyfinUserId,
                token = prefs.jellyfinAccessToken,
                itemId = item.id,
                makeFavorite = newFav
            )
            _onMediaChanged.tryEmit(Unit)
        }
    }

    fun togglePlayed(item: MediaItem) {
        val newPlayed = !item.isPlayed
        scope.launch {
            val prefs = userPreferencesRepository.userPreferencesFlow.first()
            mediaRepository.togglePlayed(
                serverUrl = prefs.jellyfinServerUrl,
                userId = prefs.jellyfinUserId,
                token = prefs.jellyfinAccessToken,
                itemId = item.id,
                makePlayed = newPlayed
            )
            _onMediaChanged.tryEmit(Unit)
        }
    }

    fun removeFromContinueWatching(item: MediaItem) {
        _onRemoveFromContinueWatching.tryEmit(item)
        scope.launch {
            val prefs = userPreferencesRepository.userPreferencesFlow.first()
            mediaRepository.clearPlaybackPosition(
                serverUrl = prefs.jellyfinServerUrl,
                userId = prefs.jellyfinUserId,
                token = prefs.jellyfinAccessToken,
                itemId = item.id
            )
            if (!item.seriesId.isNullOrBlank()) {
                mediaRepository.clearPlaybackPosition(
                    serverUrl = prefs.jellyfinServerUrl,
                    userId = prefs.jellyfinUserId,
                    token = prefs.jellyfinAccessToken,
                    itemId = item.seriesId
                )
            }
            tv.medusa.app.data.repository.MediaCaches.serverContinueWatchingCache.clear()
            tv.medusa.app.domain.usecase.GetHomeFeedUseCase.invalidateFeedCache()
            MediaRepository.invalidateServerCaches()
            _onMediaChanged.tryEmit(Unit)
        }
    }

    fun playFromBeginning(item: MediaItem, onPlay: (String) -> Unit) {
        scope.launch {
            val prefs = userPreferencesRepository.userPreferencesFlow.first()
            mediaRepository.clearPlaybackPosition(
                serverUrl = prefs.jellyfinServerUrl,
                userId = prefs.jellyfinUserId,
                token = prefs.jellyfinAccessToken,
                itemId = item.id
            )
            withContext(Dispatchers.Main) {
                onPlay(item.id)
            }
        }
    }

    private suspend fun readServerAuth(): Pair<String, String>? {
        val prefs = userPreferencesRepository.userPreferencesFlow.first()
        val url = prefs.jellyfinServerUrl
        val token = prefs.jellyfinAccessToken
        return if (url.isNotBlank() && token.isNotBlank()) url to token else null
    }

    suspend fun canRecommend(item: MediaItem): Boolean {
        if (item.source != tv.medusa.app.domain.model.MediaSource.JELLYFIN) return false
        if (item.type.equals("BoxSet", ignoreCase = true)) return false
        val (url, _) = readServerAuth() ?: return false
        return MedusaSyncRepository.supportsRecommendations(url)
    }

    suspend fun loadRecommendationTargets(): Result<RecommendationTargetsResponseDto> {
        val (url, token) = readServerAuth()
            ?: return Result.failure(IllegalStateException("Missing server auth"))
        return MedusaSyncRepository.getRecommendationTargets(url, token)
    }

    suspend fun sendRecommendation(
        itemId: String,
        toUserIds: List<String>,
        note: String?
    ): Result<RecommendationCreateResponseDto> {
        val (url, token) = readServerAuth()
            ?: return Result.failure(IllegalStateException("Missing server auth"))
        return MedusaSyncRepository.createRecommendation(
            serverUrl = url,
            token = token,
            toUserIds = toUserIds,
            itemId = itemId,
            note = note
        )
    }

    fun dismissRecommendation(item: MediaItem) {
        val recId = item.recommendationId?.takeIf { it.isNotBlank() } ?: return
        scope.launch {
            val (url, token) = readServerAuth() ?: return@launch
            MedusaSyncRepository.deleteRecommendation(url, token, recId)
        }
    }
}
