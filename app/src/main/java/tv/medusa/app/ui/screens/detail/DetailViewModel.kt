package tv.medusa.app.ui.screens.detail

import tv.medusa.app.data.local.ACCENT_CYAN
import tv.medusa.app.data.local.DEFAULT_TMDB_API_KEY
import tv.medusa.app.data.remote.NetworkClientFactory
import tv.medusa.app.data.remote.jellyfin.ClassifiedMediaVersion
import tv.medusa.app.data.remote.jellyfin.JellyfinApiService
import tv.medusa.app.data.remote.jellyfin.JellyfinDeviceProfileBuilder
import tv.medusa.app.data.remote.jellyfin.JellyfinMediaSourceDto
import tv.medusa.app.data.remote.jellyfin.JellyfinPlaybackSourceResolver
import tv.medusa.app.data.remote.jellyfin.MediaVersionClassifier
import tv.medusa.app.data.remote.jellyfin.MedusaVersionDto
import tv.medusa.app.data.remote.jellyfin.MedusaVersionNegotiation
import tv.medusa.app.domain.usecase.GetHomeFeedUseCase
import tv.medusa.app.data.remote.medusa.RecommendationCreateResponseDto
import tv.medusa.app.data.remote.medusa.RecommendationTargetsResponseDto
import tv.medusa.app.data.remote.tmdb.TmdbApiService
import tv.medusa.app.data.remote.ApiConfig
import tv.medusa.app.data.repository.buildJellyfinAuthHeader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import tv.medusa.app.R
import tv.medusa.app.data.local.UserPreferencesRepository
import tv.medusa.app.data.local.db.JellyfinDao
import tv.medusa.app.data.local.db.JellyfinMediaEntity
import tv.medusa.app.data.local.db.preserveKnownLastPlayedDate
import tv.medusa.app.data.repository.MediaCaches
import tv.medusa.app.data.repository.MediaRepository
import tv.medusa.app.data.repository.MedusaSyncRepository
import tv.medusa.app.data.repository.PersonRepository
import tv.medusa.app.domain.model.EpisodeItem
import tv.medusa.app.domain.model.MediaItem
import tv.medusa.app.domain.model.MediaSource
import tv.medusa.app.domain.model.PersonSummary
import tv.medusa.app.domain.model.SeasonItem
import tv.medusa.app.domain.model.SeriesStatus
import tv.medusa.app.domain.model.withFavoriteFlags
import tv.medusa.app.domain.usecase.FilterToLibraryUseCase
import tv.medusa.app.util.JellyfinImageUtils
import tv.medusa.app.util.toOptimizedMediaItem
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import javax.inject.Inject

data class EpisodeVersionsUiState(
    val episode: EpisodeItem,
    val isLoading: Boolean = true,
    val versions: List<ClassifiedMediaVersion> = emptyList(),
    val selectedVersionId: String? = null,
    val errorMessage: String? = null
)

sealed interface DetailUiState {
    data object Loading : DetailUiState
    data class Success(
        val entity: JellyfinMediaEntity,
        val posterUrl: String?,
        val backdropUrl: String?,
        val logoUrl: String? = null,
        val trailerUrl: String? = null,
        val themeSongUrl: String? = null,
        val baseUrl: String? = null,
        val canRecommend: Boolean = false,
        val isFavorite: Boolean = false,
        val isPlayed: Boolean = false,
        val buttonStyle: String = "ICONS_ONLY",
        val accentColor: String = ACCENT_CYAN,
        val seriesStatus: SeriesStatus? = null,
        val seasons: List<SeasonItem> = emptyList(),
        val episodes: List<EpisodeItem> = emptyList(),
        val selectedSeasonId: String? = null,
        val nextUpEpisode: EpisodeItem? = null,
        val isLoadingEpisodes: Boolean = false,
        val similarItems: List<MediaItem> = emptyList(),
        val genreItems: List<MediaItem> = emptyList(),
        val genreName: String? = null,
        val credits: List<PersonSummary> = emptyList(),
        val collectionItems: List<MediaItem> = emptyList(),
        val isCollection: Boolean = false,
        val playedEpisodes: Int? = null,
        val availableVersions: List<JellyfinMediaSourceDto> = emptyList(),
        val classifiedVersions: List<ClassifiedMediaVersion> = emptyList(),
        val medusaVersions: List<MedusaVersionDto> = emptyList(),
        val selectedVersionId: String? = null,
        val recommendedVersionId: String? = null,
        val selectedEpisodeVersions: Map<String, String> = emptyMap(),
        val episodeVersionsModal: EpisodeVersionsUiState? = null
    ) : DetailUiState
    data class Error(val message: String) : DetailUiState
}

@HiltViewModel
class DetailViewModel @Inject constructor(
    private val userPreferencesRepository: UserPreferencesRepository,
    private val jellyfinDao: JellyfinDao,
    private val mediaRepository: MediaRepository,
    private val personRepository: PersonRepository,
    private val filterToLibraryUseCase: FilterToLibraryUseCase,
    @ApplicationContext private val context: Context
) : ViewModel() {

    private val _uiState = MutableStateFlow<DetailUiState>(DetailUiState.Loading)
    val uiState: StateFlow<DetailUiState> = _uiState.asStateFlow()

    val isMonochrome: StateFlow<Boolean> = userPreferencesRepository.isMonochrome

    private var loadedRequestKey: String? = null

    init {
        viewModelScope.launch {
            personRepository.getFavoritePeopleFlow().collect { favs ->
                val state = _uiState.value as? DetailUiState.Success ?: return@collect
                if (state.credits.isEmpty()) return@collect
                _uiState.value = state.copy(credits = state.credits.withFavoriteFlags(favs))
            }
        }
    }

    fun loadDetail(itemId: String, forceRefresh: Boolean = false) {
        if (!forceRefresh && loadedRequestKey == itemId && _uiState.value is DetailUiState.Success) {
            return
        }
        loadedRequestKey = itemId
        viewModelScope.launch {
            try {
                val prefs = userPreferencesRepository.userPreferencesFlow.first()
                val baseUrl = prefs.jellyfinServerUrl
                val token = prefs.jellyfinAccessToken
                val local = jellyfinDao.getItemById(itemId)

                // 1. Si está en BD local, pintar de INMEDIATO (0 ms) sin pantalla de carga
                var initialEntity = local
                if (initialEntity != null) {
                    var backdropUrl = JellyfinImageUtils.getDetailBackdropUrl(
                        baseUrl = baseUrl,
                        itemId = initialEntity.id,
                        imageTag = initialEntity.backdropImageTag,
                        token = token
                    )
                    // Si es episodio, resolver serie y backdrop del padre
                    if (initialEntity.type.equals("Episode", ignoreCase = true) && !initialEntity.seriesId.isNullOrBlank()) {
                        val parentSeries = jellyfinDao.getItemById(initialEntity.seriesId)
                        if (parentSeries != null) {
                            if (initialEntity.seriesName.isNullOrBlank()) {
                                initialEntity = initialEntity.copy(seriesName = parentSeries.title)
                            }
                            if (backdropUrl == null && !parentSeries.backdropImageTag.isNullOrBlank()) {
                                backdropUrl = JellyfinImageUtils.getDetailBackdropUrl(
                                    baseUrl = baseUrl,
                                    itemId = parentSeries.id,
                                    imageTag = parentSeries.backdropImageTag,
                                    token = token
                                )
                            }
                        }
                    }

                    val posterUrl = JellyfinImageUtils.getPosterUrl(
                        baseUrl = baseUrl,
                        itemId = initialEntity.id,
                        imageTag = initialEntity.primaryImageTag,
                        token = token
                    )
                    val logoUrl = JellyfinImageUtils.getLogoUrl(
                        baseUrl = baseUrl,
                        itemId = initialEntity.id,
                        token = token
                    )
                    val isTv = initialEntity.type.equals("Series", ignoreCase = true) || initialEntity.type.equals("Episode", ignoreCase = true)

                    _uiState.value = DetailUiState.Success(
                        entity = initialEntity,
                        posterUrl = posterUrl,
                        backdropUrl = backdropUrl,
                        logoUrl = logoUrl,
                        baseUrl = baseUrl,
                        isFavorite = initialEntity.isFavorite,
                        isPlayed = initialEntity.isEffectiveSeriesPlayed(),
                        buttonStyle = prefs.buttonStyle,
                        accentColor = prefs.accentColor,
                        isLoadingEpisodes = isTv
                    )
                } else {
                    _uiState.value = DetailUiState.Loading
                }

                // 1.5. Si no está por ID directo pero tiene prefijo tmdb-, comprobar si existe localmente
                if (initialEntity == null && itemId.startsWith("tmdb-")) {
                    val tmdbIdStr = itemId.removePrefix("tmdb-")
                    initialEntity = mediaRepository.findLocal(tmdbId = tmdbIdStr, imdbId = null)
                }

                // 2. Resolver entidad: si no estaba en local ni resuelto, obtener de red de Jellyfin
                val entity: JellyfinMediaEntity = if (initialEntity != null) {
                    initialEntity
                } else {
                    // Sin límite, un servidor lento dejaba la ficha en "Cargando…" para siempre.
                    val remoteResult = withTimeoutOrNull(20_000L) {
                        mediaRepository.getItemDetail(
                            serverUrl = baseUrl,
                            userId = prefs.jellyfinUserId,
                            token = token,
                            itemId = itemId
                        )
                    }
                    if (remoteResult == null) {
                        loadedRequestKey = null
                        _uiState.value = DetailUiState.Error(context.getString(R.string.detail_load_timeout))
                        return@launch
                    }
                    val remote = remoteResult.getOrNull()
                    remote ?: run {
                        loadedRequestKey = null
                        _uiState.value = DetailUiState.Error(context.getString(R.string.detail_not_found))
                        return@launch
                    }
                }

                var finalEntity = entity
                val isTv = finalEntity.type.equals("Series", ignoreCase = true) || finalEntity.type.equals("Episode", ignoreCase = true)
                val tmdbLong = finalEntity.tmdbId?.toLongOrNull()

                // Si no teníamos entidad local previa, pintar Success con la entidad remota ahora
                if (initialEntity == null) {
                    val posterUrl = JellyfinImageUtils.getPosterUrl(
                        baseUrl = baseUrl,
                        itemId = finalEntity.id,
                        imageTag = finalEntity.primaryImageTag,
                        token = token
                    )
                    var backdropUrl = JellyfinImageUtils.getDetailBackdropUrl(
                        baseUrl = baseUrl,
                        itemId = finalEntity.id,
                        imageTag = finalEntity.backdropImageTag,
                        token = token
                    )
                    if (finalEntity.type.equals("Episode", ignoreCase = true) && !finalEntity.seriesId.isNullOrBlank()) {
                        val parentSeries = jellyfinDao.getItemById(finalEntity.seriesId)
                        if (parentSeries != null) {
                            if (finalEntity.seriesName.isNullOrBlank()) {
                                finalEntity = finalEntity.copy(seriesName = parentSeries.title)
                            }
                            if (backdropUrl == null && !parentSeries.backdropImageTag.isNullOrBlank()) {
                                backdropUrl = JellyfinImageUtils.getDetailBackdropUrl(
                                    baseUrl = baseUrl,
                                    itemId = parentSeries.id,
                                    imageTag = parentSeries.backdropImageTag,
                                    token = token
                                )
                            }
                        }
                    }
                    val logoUrl = JellyfinImageUtils.getLogoUrl(
                        baseUrl = baseUrl,
                        itemId = finalEntity.id,
                        token = token
                    )

                    _uiState.value = DetailUiState.Success(
                        entity = finalEntity,
                        posterUrl = posterUrl,
                        backdropUrl = backdropUrl,
                        logoUrl = logoUrl,
                        baseUrl = baseUrl,
                        isFavorite = finalEntity.isFavorite,
                        isPlayed = finalEntity.isEffectiveSeriesPlayed(),
                        buttonStyle = prefs.buttonStyle,
                        accentColor = prefs.accentColor,
                        isLoadingEpisodes = isTv
                    )
                }

                // 2.5 Enriquecer overview en segundo plano SIN BLOQUEAR la UI ni los demás loaders
                if (baseUrl.isNotBlank() && token.isNotBlank() && !finalEntity.id.startsWith("tmdb-")) {
                    launch {
                        val supported = MedusaSyncRepository.supportsRecommendations(baseUrl)
                        if (supported && !finalEntity.type.equals("BoxSet", ignoreCase = true)) {
                            (_uiState.value as? DetailUiState.Success)?.let { curr ->
                                if (curr.entity.id == finalEntity.id) {
                                    _uiState.value = curr.copy(canRecommend = true)
                                }
                            }
                        }
                        if (supported) {
                            MedusaSyncRepository.markRecommendationsReadForItem(
                                serverUrl = baseUrl,
                                token = token,
                                itemId = finalEntity.id
                            )
                        }
                    }
                }
                launch {
                    try {
                        var enrichedEntity = finalEntity
                        var updated = false

                        // Si falta overview en local, pedir a Jellyfin
                        if (enrichedEntity.overview.isNullOrBlank()) {
                            val remoteDetail = mediaRepository.getItemDetail(
                                serverUrl = baseUrl,
                                userId = prefs.jellyfinUserId,
                                token = token,
                                itemId = itemId
                            ).getOrNull()
                            if (remoteDetail != null && !remoteDetail.overview.isNullOrBlank()) {
                                enrichedEntity = enrichedEntity.copy(
                                    overview = remoteDetail.overview,
                                    genres = if (enrichedEntity.genres.isNullOrBlank()) remoteDetail.genres else enrichedEntity.genres
                                )
                                updated = true
                            }
                        }

                        // Si aún falta overview, intentar con TMDB
                        if (enrichedEntity.overview.isNullOrBlank() && tmdbLong != null && prefs.hasTmdbAccess) {
                            val tmdbOverview: String? = if (isTv) {
                                mediaRepository.getTmdbTvDetail(prefs.tmdbApiKey, tmdbLong)?.overview
                            } else {
                                mediaRepository.getTmdbMovieDetail(prefs.tmdbApiKey, tmdbLong)?.overview
                            }
                            if (!tmdbOverview.isNullOrBlank()) {
                                enrichedEntity = enrichedEntity.copy(overview = tmdbOverview)
                                updated = true
                            }
                        }

                        if (updated) {
                            val preserved = jellyfinDao.preserveKnownLastPlayedDate(enrichedEntity)
                            jellyfinDao.insertOrUpdate(preserved)
                            (_uiState.value as? DetailUiState.Success)?.let { curr ->
                                _uiState.value = curr.copy(entity = preserved)
                            }
                        }
                    } catch (_: Exception) {}
                }

                // 3. Cargar en paralelo sin bloquear la pantalla: Trailer, Series/Episodios, Recomendaciones, Colecciones
                // Trailer
                if (tmdbLong != null && prefs.hasTmdbAccess) {
                    launch {
                        val trailer = mediaRepository.getTmdbTrailerUrl(prefs.tmdbApiKey, tmdbLong, isTv = isTv)
                        if (trailer != null) {
                            (_uiState.value as? DetailUiState.Success)?.let { curr ->
                                _uiState.value = curr.copy(trailerUrl = trailer)
                            }
                        }
                    }
                }

                // Tema de audio (Banda sonora de la serie o película)
                if (prefs.themeSongsAudioEnabled && baseUrl.isNotBlank()) {
                    launch {
                        try {
                            val queryItemId = if (finalEntity.type.equals("Episode", ignoreCase = true) || finalEntity.type.equals("Season", ignoreCase = true)) {
                                finalEntity.seriesId ?: finalEntity.id
                            } else {
                                finalEntity.id
                            }
                            val themeSong = mediaRepository.getThemeSongUrl(
                                serverUrl = baseUrl,
                                token = token,
                                itemId = queryItemId,
                                inheritFromParent = true
                            )
                            if (themeSong != null) {
                                (_uiState.value as? DetailUiState.Success)?.let { curr ->
                                    if (curr.entity.id == finalEntity.id) {
                                        _uiState.value = curr.copy(themeSongUrl = themeSong)
                                    }
                                }
                            }
                        } catch (_: Exception) {}
                    }
                }

                // Series / Temporadas / Episodios
                if (isTv && finalEntity.type.equals("Series", ignoreCase = true)) {
                    launch {
                        val statusDeferred = async {
                            mediaRepository.getSeriesStatus(prefs.tmdbApiKey, tmdbLong, null)
                        }
                        val seasonsDeferred = async {
                            mediaRepository.getSeasons(baseUrl, prefs.jellyfinUserId, token, finalEntity.id)
                        }
                        val nextUpDeferred = async {
                            mediaRepository.getNextUpEpisode(baseUrl, prefs.jellyfinUserId, token, finalEntity.id)
                        }
                        val episodeStatsDeferred = async {
                            mediaRepository.getSeriesEpisodeStats(baseUrl, prefs.jellyfinUserId, token, finalEntity.id)
                        }

                        val seasons = seasonsDeferred.await()
                        val nextUp = nextUpDeferred.await()
                        val selectedSeasonId = if (nextUp != null) {
                            seasons.firstOrNull { it.seasonNumber == nextUp.seasonNumber }?.id
                        } else null ?: (seasons.firstOrNull { it.seasonNumber >= 1 }?.id ?: seasons.firstOrNull()?.id)

                        val episodes = if (selectedSeasonId != null) {
                            mediaRepository.getEpisodes(baseUrl, prefs.jellyfinUserId, token, finalEntity.id, selectedSeasonId)
                        } else emptyList()
                        val syncedSeasons = SeriesDetailStateHelper.syncSeasonCountsFromEpisodes(
                            seasons = seasons,
                            seasonId = selectedSeasonId,
                            episodes = episodes
                        )
                        val nextUpEpisode = nextUp ?: episodes.firstOrNull()
                        val episodeStats = episodeStatsDeferred.await()
                        val seriesStatus = statusDeferred.await()

                        (_uiState.value as? DetailUiState.Success)?.let { curr ->
                            val playedCount = episodeStats?.playedUniqueEpisodes ?: 0
                            val updatedEntity = if (episodeStats != null) {
                                curr.entity.copy(
                                    totalItemCount = episodeStats.totalUniqueEpisodes,
                                    unplayedItemCount = episodeStats.unplayedUniqueEpisodes,
                                    isPlayed = episodeStats.unplayedUniqueEpisodes == 0 && episodeStats.totalUniqueEpisodes > 0
                                )
                            } else curr.entity
                            _uiState.value = curr.copy(
                                entity = updatedEntity,
                                playedEpisodes = playedCount,
                                seriesStatus = seriesStatus,
                                seasons = syncedSeasons,
                                episodes = episodes,
                                selectedSeasonId = selectedSeasonId,
                                nextUpEpisode = nextUpEpisode,
                                isLoadingEpisodes = false,
                                isPlayed = updatedEntity.isEffectiveSeriesPlayed()
                            )
                        }
                    }
                } else if (isTv && finalEntity.type.equals("Episode", ignoreCase = true) && !finalEntity.seriesId.isNullOrBlank()) {
                    launch {
                        loadPlayableVersions(
                            targetItemId = finalEntity.id,
                            baseUrl = baseUrl,
                            userId = prefs.jellyfinUserId,
                            token = token,
                            isSeriesContext = true
                        )
                    }
                    launch {
                        val sId = finalEntity.seriesId
                        val seasons = mediaRepository.getSeasons(baseUrl, prefs.jellyfinUserId, token, sId)
                        val epSeasonNum = finalEntity.seasonNumber ?: 1
                        val selectedSeasonId = seasons.firstOrNull { it.seasonNumber == epSeasonNum }?.id ?: seasons.firstOrNull()?.id
                        val episodes = if (selectedSeasonId != null) {
                            mediaRepository.getEpisodes(baseUrl, prefs.jellyfinUserId, token, sId, selectedSeasonId)
                        } else emptyList()
                        val syncedSeasons = SeriesDetailStateHelper.syncSeasonCountsFromEpisodes(
                            seasons = seasons,
                            seasonId = selectedSeasonId,
                            episodes = episodes
                        )
                        (_uiState.value as? DetailUiState.Success)?.let { curr ->
                            _uiState.value = curr.copy(
                                seasons = syncedSeasons,
                                episodes = episodes,
                                selectedSeasonId = selectedSeasonId,
                                isLoadingEpisodes = false
                            )
                        }
                    }
                } else {
                    launch {
                        loadPlayableVersions(
                            targetItemId = finalEntity.id,
                            baseUrl = baseUrl,
                            userId = prefs.jellyfinUserId,
                            token = token,
                            isSeriesContext = false
                        )
                    }
                }

                // Recomendaciones y género
                launch {
                    try {
                        var similarItems: List<MediaItem> = emptyList()
                        val effectiveTmdbKey = prefs.tmdbApiKey.takeIf { it.isNotBlank() } ?: DEFAULT_TMDB_API_KEY
                        if (tmdbLong != null && prefs.hasTmdbAccess) {
                            val tmdbRecs = mediaRepository.getTmdbRecommendations(effectiveTmdbKey, tmdbLong, isTv).getOrDefault(emptyList())
                            if (tmdbRecs.isNotEmpty()) {
                                val matchedRecs = filterToLibraryUseCase.filterTmdbItems(
                                    tmdbItems = tmdbRecs,
                                    serverUrl = baseUrl,
                                    userId = prefs.jellyfinUserId,
                                    token = token,
                                    maxCandidates = 30
                                ).filter { it.id != finalEntity.id }
                                similarItems = matchedRecs.take(15).map {
                                    it.toMediaItem(baseUrl, token, MediaSource.TMDB_RECOMMENDATION)
                                }
                            }
                        }

                        val firstGenre = finalEntity.genres?.split(",", ";")?.firstOrNull()?.trim()
                        var genreItems: List<MediaItem> = emptyList()
                        if (!firstGenre.isNullOrBlank()) {
                            val sameGenreEntities = (if (isTv) mediaRepository.getSeriesByGenre(firstGenre, 30) else mediaRepository.getMoviesByGenre(firstGenre, 30))
                                .filter { candidate ->
                                    candidate.id != finalEntity.id &&
                                            similarItems.none { s -> s.id == candidate.id } &&
                                            (!candidate.backdropImageTag.isNullOrEmpty() || !candidate.overview.isNullOrBlank())
                                }
                                .take(15)
                            genreItems = sameGenreEntities.map {
                                it.toMediaItem(baseUrl, token, MediaSource.JELLYFIN)
                            }
                        }

                        (_uiState.value as? DetailUiState.Success)?.let { curr ->
                            _uiState.value = curr.copy(
                                similarItems = similarItems,
                                genreItems = genreItems,
                                genreName = firstGenre
                            )
                        }
                    } catch (_: Exception) {}
                }

                // Reparto y dirección
                launch {
                    try {
                        val credits = personRepository.getCreditsForItem(finalEntity)
                        if (credits.isNotEmpty()) {
                            (_uiState.value as? DetailUiState.Success)?.let { curr ->
                                if (curr.entity.id == finalEntity.id) {
                                    _uiState.value = curr.copy(credits = credits)
                                }
                            }
                        }
                    } catch (_: Exception) {}
                }

                // Colecciones / BoxSets
                val isCollection = finalEntity.type.equals("BoxSet", ignoreCase = true) ||
                        finalEntity.type.equals("CollectionFolder", ignoreCase = true) ||
                        finalEntity.type.equals("Playlist", ignoreCase = true) ||
                        finalEntity.title.contains("Colección", ignoreCase = true) ||
                        finalEntity.title.contains("Collection", ignoreCase = true)

                if (isCollection) {
                    launch {
                        var colEntities = mediaRepository.getCollectionItems(baseUrl, prefs.jellyfinUserId, token, finalEntity.id)
                        if (colEntities.isEmpty()) {
                            val cleanName = finalEntity.title
                                .replace(" - Colección", "", ignoreCase = true)
                                .replace(" Colección", "", ignoreCase = true)
                                .replace(" Collection", "", ignoreCase = true)
                                .trim()
                            if (cleanName.isNotBlank()) {
                                colEntities = mediaRepository.searchLocalMedia(cleanName, limit = 20)
                                    .filter { it.id != finalEntity.id && !it.type.equals("BoxSet", ignoreCase = true) }
                            }
                        }
                        val collectionItems = colEntities.map { it.toMediaItem(baseUrl, token, MediaSource.JELLYFIN) }
                        (_uiState.value as? DetailUiState.Success)?.let { curr ->
                            _uiState.value = curr.copy(
                                collectionItems = collectionItems,
                                isCollection = true
                            )
                        }
                    }
                }

            } catch (e: Exception) {
                if (_uiState.value !is DetailUiState.Success) {
                    loadedRequestKey = null
                    _uiState.value = DetailUiState.Error(e.localizedMessage ?: context.getString(R.string.detail_error_loading))
                }
            }
        }
    }

    private data class PlayableVersionsPayload(
        val availableVersions: List<JellyfinMediaSourceDto>,
        val classifiedVersions: List<ClassifiedMediaVersion>,
        val medusaVersions: List<MedusaVersionDto>,
        val recommendedVersionId: String?,
        val defaultVersionId: String?
    )

    private val episodeVersionsCache = mutableMapOf<String, PlayableVersionsPayload>()

    fun selectVersion(mediaSourceId: String) {
        val curr = _uiState.value as? DetailUiState.Success ?: return
        if (curr.availableVersions.none { it.id == mediaSourceId }) return
        _uiState.value = curr.copy(selectedVersionId = mediaSourceId)
    }

    fun selectEpisodeVersion(episodeId: String, mediaSourceId: String) {
        val curr = _uiState.value as? DetailUiState.Success ?: return
        _uiState.value = curr.copy(
            selectedEpisodeVersions = curr.selectedEpisodeVersions + (episodeId to mediaSourceId),
            episodeVersionsModal = curr.episodeVersionsModal?.takeIf { it.episode.id == episodeId }
                ?.copy(selectedVersionId = mediaSourceId)
        )
    }

    fun openEpisodeVersions(episode: EpisodeItem) {
        val curr = _uiState.value as? DetailUiState.Success ?: return
        val existingSelection = curr.selectedEpisodeVersions[episode.id]
        val cached = episodeVersionsCache[episode.id]
        if (cached != null) {
            _uiState.value = curr.copy(
                episodeVersionsModal = EpisodeVersionsUiState(
                    episode = episode,
                    isLoading = false,
                    versions = cached.classifiedVersions,
                    selectedVersionId = existingSelection ?: cached.defaultVersionId ?: cached.recommendedVersionId
                )
            )
            return
        }

        _uiState.value = curr.copy(
            episodeVersionsModal = EpisodeVersionsUiState(
                episode = episode,
                isLoading = true,
                selectedVersionId = existingSelection
            )
        )

        viewModelScope.launch {
            val prefs = userPreferencesRepository.userPreferencesFlow.first()
            val payload = fetchPlayableVersions(
                targetItemId = episode.id,
                baseUrl = prefs.jellyfinServerUrl,
                userId = prefs.jellyfinUserId,
                token = prefs.jellyfinAccessToken,
                isSeriesContext = true
            )
            (_uiState.value as? DetailUiState.Success)?.let { latest ->
                if (latest.episodeVersionsModal?.episode?.id != episode.id) return@let
                if (payload != null) {
                    episodeVersionsCache[episode.id] = payload
                    val selectedId = latest.selectedEpisodeVersions[episode.id]
                        ?: payload.defaultVersionId
                        ?: payload.recommendedVersionId
                    _uiState.value = latest.copy(
                        episodeVersionsModal = latest.episodeVersionsModal.copy(
                            isLoading = false,
                            versions = payload.classifiedVersions,
                            selectedVersionId = selectedId,
                            errorMessage = null
                        )
                    )
                } else {
                    _uiState.value = latest.copy(
                        episodeVersionsModal = latest.episodeVersionsModal.copy(
                            isLoading = false,
                            errorMessage = context.getString(R.string.detail_episode_versions_empty)
                        )
                    )
                }
            }
        }
    }

    fun dismissEpisodeVersions() {
        val curr = _uiState.value as? DetailUiState.Success ?: return
        if (curr.episodeVersionsModal == null) return
        _uiState.value = curr.copy(episodeVersionsModal = null)
    }

    private suspend fun loadPlayableVersions(
        targetItemId: String,
        baseUrl: String,
        userId: String,
        token: String,
        isSeriesContext: Boolean
    ) {
        val payload = fetchPlayableVersions(
            targetItemId = targetItemId,
            baseUrl = baseUrl,
            userId = userId,
            token = token,
            isSeriesContext = isSeriesContext
        ) ?: return

        (_uiState.value as? DetailUiState.Success)?.let { curr ->
            val keptSelection = curr.selectedVersionId?.takeIf { sel ->
                payload.availableVersions.any { it.id == sel }
            }
            _uiState.value = curr.copy(
                availableVersions = payload.availableVersions,
                classifiedVersions = payload.classifiedVersions,
                medusaVersions = payload.medusaVersions,
                recommendedVersionId = payload.recommendedVersionId,
                selectedVersionId = keptSelection ?: payload.defaultVersionId
            )
        }
    }

    private suspend fun fetchPlayableVersions(
        targetItemId: String,
        baseUrl: String,
        userId: String,
        token: String,
        isSeriesContext: Boolean
    ): PlayableVersionsPayload? {
        if (targetItemId.isBlank() || baseUrl.isBlank() || userId.isBlank()) return null
        return runCatching {
            coroutineScope {
                val api = NetworkClientFactory.createJellyfinService(baseUrl, JellyfinApiService::class.java)
                val authHeader = buildJellyfinAuthHeader(token = token)

                val detailDeferred = async {
                    api.getItemDetail(authHeader = authHeader, userId = userId, itemId = targetItemId)
                }

                val audioCacheKey = "${baseUrl.trimEnd('/')}|$userId"
                val cachedAudio = MediaCaches.userPreferredAudioCache.get(audioCacheKey)
                val audioDeferred = if (cachedAudio == null) {
                    async<List<String>> {
                        runCatching {
                            api.getUserConfiguration(authHeader = authHeader, userId = userId).effectiveAudioLanguage
                        }.getOrNull()?.let { listOf(it) } ?: emptyList()
                    }
                } else {
                    null
                }

                val capsCacheKey = baseUrl.trimEnd('/')
                val cachedCaps = MediaCaches.serverMedusaSupportedCache.get(capsCacheKey)
                val capsDeferred = if (cachedCaps == null) {
                    async<Boolean> {
                        runCatching { api.getMedusaCapabilities().body()?.isSupported == true }.getOrDefault(false)
                    }
                } else {
                    null
                }

                val supports4K = withContext(Dispatchers.Default) { JellyfinDeviceProfileBuilder.supportsDevice4kHevc() }
                val supportsDv = withContext(Dispatchers.Default) { JellyfinDeviceProfileBuilder.supportsDeviceDolbyVision() }
                val maxWidth = if (supports4K) 3840 else 1920
                val preferredAudio = cachedAudio ?: audioDeferred!!.await().also {
                    MediaCaches.userPreferredAudioCache.put(audioCacheKey, it)
                }
                val isMedusaSupported = cachedCaps ?: capsDeferred!!.await().also {
                    MediaCaches.serverMedusaSupportedCache.put(capsCacheKey, it)
                }
                val device = withContext(Dispatchers.Default) {
                    JellyfinDeviceProfileBuilder.createDeviceCapabilities(
                        context = context,
                        audioPassthroughMode = userPreferencesRepository.audioPassthroughMode.value,
                        preferredAudio = preferredAudio
                    ).toQueryJson()
                }

                val statusDeferred = if (isMedusaSupported) {
                    async {
                        runCatching {
                            api.getMedusaStatus(
                                authHeader = authHeader,
                                itemId = targetItemId,
                                maxWidth = maxWidth,
                                supports4k = supports4K,
                                supportsDv = supportsDv,
                                device = device
                            ).body()
                        }.getOrNull()
                    }
                } else null

                val detail = detailDeferred.await()
                val sources = detail.mediaSources
                if (sources.isEmpty()) return@coroutineScope null
                val medusaStatus = statusDeferred?.await()

                val orderedSources = JellyfinPlaybackSourceResolver.orderVersionsForUi(sources)
                val isCatalog = medusaStatus?.isCatalog == true
                val mainStrmId = orderedSources.firstOrNull {
                    JellyfinPlaybackSourceResolver.isMultiVersionSource(it)
                }?.id
                // En el catálogo la opción por defecto es SIEMPRE el .strm
                // multiversión: TOD decide en cada /play según capacidades y
                // disponibilidad. La recomendación del addon es solo informativa,
                // no se muestra como "Recomendada" ni se preselecciona.
                val recommendedId = if (isCatalog) null else
                    MedusaVersionNegotiation.resolveRecommendation(medusaStatus, orderedSources)
                        .mediaSourceId
                        ?.takeIf { recId -> orderedSources.any { it.id == recId } }
                        ?: JellyfinPlaybackSourceResolver.selectPreferredMediaSource(
                            mediaSources = orderedSources,
                            preferredMediaSourceId = null,
                            supports4K = supports4K,
                            supportsDolbyVision = supportsDv
                        )?.id
                val defaultId = if (isCatalog) mainStrmId else recommendedId
                val classified = MediaVersionClassifier.classifyAndOrderVersions(
                    sources = orderedSources,
                    medusaVersions = medusaStatus?.versions ?: emptyList(),
                    recommendedVersionId = recommendedId,
                    supports4K = supports4K,
                    supportsDolbyVision = supportsDv,
                    isSeriesContext = isSeriesContext
                )

                PlayableVersionsPayload(
                    availableVersions = orderedSources,
                    classifiedVersions = classified,
                    medusaVersions = medusaStatus?.versions ?: emptyList(),
                    recommendedVersionId = recommendedId,
                    defaultVersionId = defaultId
                )
            }
        }.getOrNull()
    }

    fun selectSeason(seasonId: String) {
        val state = _uiState.value as? DetailUiState.Success ?: return
        if (state.selectedSeasonId == seasonId) return

        val seriesTargetId = if (state.entity.type.equals("Episode", ignoreCase = true) && !state.entity.seriesId.isNullOrBlank()) {
            state.entity.seriesId
        } else state.entity.id

        _uiState.value = state.copy(selectedSeasonId = seasonId, isLoadingEpisodes = true)
        viewModelScope.launch {
            try {
                val prefs = userPreferencesRepository.userPreferencesFlow.first()
                val episodes = mediaRepository.getEpisodes(
                    serverUrl = prefs.jellyfinServerUrl,
                    userId = prefs.jellyfinUserId,
                    token = prefs.jellyfinAccessToken,
                    seriesId = seriesTargetId,
                    seasonId = seasonId
                )
                (_uiState.value as? DetailUiState.Success)?.let { curr ->
                    val syncedSeasons = SeriesDetailStateHelper.syncSeasonCountsFromEpisodes(
                        seasons = curr.seasons,
                        seasonId = seasonId,
                        episodes = episodes
                    )
                    _uiState.value = curr.copy(
                        seasons = syncedSeasons,
                        episodes = episodes,
                        isLoadingEpisodes = false
                    )
                }
            } catch (e: Exception) {
                _uiState.value = (_uiState.value as? DetailUiState.Success)?.copy(isLoadingEpisodes = false) ?: _uiState.value
            }
        }
    }

    fun toggleFavorite() {
        val state = _uiState.value as? DetailUiState.Success ?: return
        val newFavStatus = !state.isFavorite
        _uiState.value = state.copy(isFavorite = newFavStatus)

        viewModelScope.launch {
            try {
                val prefs = userPreferencesRepository.userPreferencesFlow.first()
                mediaRepository.toggleFavorite(
                    serverUrl = prefs.jellyfinServerUrl,
                    userId = prefs.jellyfinUserId,
                    token = prefs.jellyfinAccessToken,
                    itemId = state.entity.id,
                    makeFavorite = newFavStatus
                )
                if (state.entity.type.equals("Episode", ignoreCase = true) && !state.entity.seriesId.isNullOrBlank()) {
                    mediaRepository.toggleFavorite(
                        serverUrl = prefs.jellyfinServerUrl,
                        userId = prefs.jellyfinUserId,
                        token = prefs.jellyfinAccessToken,
                        itemId = state.entity.seriesId!!,
                        makeFavorite = newFavStatus
                    )
                }
            } catch (e: Exception) {
                // Revert on error
                _uiState.value = state.copy(isFavorite = !newFavStatus)
            }
        }
    }

    fun rememberPersonHint(person: PersonSummary) {
        val sourceMediaId = (_uiState.value as? DetailUiState.Success)?.entity?.id
        personRepository.rememberHint(person, sourceMediaId = sourceMediaId)
    }

    fun togglePersonFavorite(person: PersonSummary) {
        val state = _uiState.value as? DetailUiState.Success ?: return
        val optimistic = !person.isFavorite
        _uiState.value = state.copy(
            credits = state.credits.map { if (it.id == person.id) it.copy(isFavorite = optimistic) else it }
        )
        viewModelScope.launch {
            runCatching { personRepository.toggleFavorite(person) }
                .onSuccess { actual ->
                    val latest = _uiState.value as? DetailUiState.Success ?: return@onSuccess
                    _uiState.value = latest.copy(
                        credits = latest.credits.map { if (it.id == person.id) it.copy(isFavorite = actual) else it }
                    )
                }
                .onFailure {
                    val latest = _uiState.value as? DetailUiState.Success ?: return@onFailure
                    _uiState.value = latest.copy(
                        credits = latest.credits.map { if (it.id == person.id) it.copy(isFavorite = !optimistic) else it }
                    )
                }
        }
    }

    fun togglePlayed() {
        val state = _uiState.value as? DetailUiState.Success ?: return
        val newPlayedStatus = !state.isPlayed
        val isSeries = state.entity.type.equals("Series", ignoreCase = true)
        val optimisticState = if (isSeries) {
            SeriesDetailStateHelper.applySeriesPlayed(state, newPlayedStatus)
        } else {
            val updatedEntity = state.entity.copy(
                isPlayed = newPlayedStatus,
                playbackPositionTicks = 0L,
                unplayedItemCount = if (newPlayedStatus) 0 else state.entity.totalItemCount
            )
            state.copy(isPlayed = newPlayedStatus, entity = updatedEntity)
        }
        _uiState.value = optimisticState

        viewModelScope.launch {
            try {
                val prefs = userPreferencesRepository.userPreferencesFlow.first()
                val episodeIdsInView = if (isSeries) state.episodes.flatMap { it.duplicateIds } else emptyList()
                mediaRepository.toggleItemsPlayed(
                    serverUrl = prefs.jellyfinServerUrl,
                    userId = prefs.jellyfinUserId,
                    token = prefs.jellyfinAccessToken,
                    remoteIds = listOf(state.entity.id),
                    localIdsToSync = listOf(state.entity.id) + episodeIdsInView,
                    makePlayed = newPlayedStatus
                ).getOrThrow()
                if (isSeries) {
                    refreshSeriesProgressFromServer(state.entity.id, state.selectedSeasonId)
                } else {
                    invalidateHomeCaches()
                }
            } catch (e: Exception) {
                _uiState.value = state
            }
        }
    }

    fun toggleSeasonPlayed(seasonId: String) {
        val state = _uiState.value as? DetailUiState.Success ?: return
        val targetSeason = state.seasons.firstOrNull { it.id == seasonId } ?: return
        val makePlayed = !targetSeason.isPlayed
        _uiState.value = SeriesDetailStateHelper.applySeasonPlayed(state, seasonId, makePlayed)

        val seriesTargetId = if (state.entity.type.equals("Episode", ignoreCase = true) && !state.entity.seriesId.isNullOrBlank()) {
            state.entity.seriesId
        } else state.entity.id

        viewModelScope.launch {
            try {
                val prefs = userPreferencesRepository.userPreferencesFlow.first()
                val episodeIdsInSeason = if (state.selectedSeasonId == seasonId) {
                    state.episodes.flatMap { it.duplicateIds }
                } else emptyList()
                mediaRepository.toggleItemsPlayed(
                    serverUrl = prefs.jellyfinServerUrl,
                    userId = prefs.jellyfinUserId,
                    token = prefs.jellyfinAccessToken,
                    remoteIds = listOf(seasonId),
                    localIdsToSync = listOf(seasonId) + episodeIdsInSeason,
                    makePlayed = makePlayed
                ).getOrThrow()
                refreshSeriesProgressFromServer(seriesTargetId, state.selectedSeasonId)
            } catch (e: Exception) {
                _uiState.value = state
            }
        }
    }

    fun toggleEpisodePlayed(episode: EpisodeItem) {
        val state = _uiState.value as? DetailUiState.Success ?: return
        val makePlayed = !episode.isPlayed
        _uiState.value = SeriesDetailStateHelper.applyEpisodePlayed(state, episode, makePlayed)

        val seriesTargetId = if (state.entity.type.equals("Episode", ignoreCase = true) && !state.entity.seriesId.isNullOrBlank()) {
            state.entity.seriesId
        } else state.entity.id

        viewModelScope.launch {
            try {
                val prefs = userPreferencesRepository.userPreferencesFlow.first()
                val targetIds = episode.duplicateIds.ifEmpty { listOf(episode.id) }
                mediaRepository.toggleItemsPlayed(
                    serverUrl = prefs.jellyfinServerUrl,
                    userId = prefs.jellyfinUserId,
                    token = prefs.jellyfinAccessToken,
                    remoteIds = targetIds,
                    localIdsToSync = targetIds,
                    makePlayed = makePlayed
                ).getOrThrow()
                refreshSeriesProgressFromServer(seriesTargetId, state.selectedSeasonId)
            } catch (e: Exception) {
                _uiState.value = state
            }
        }
    }

    fun clearEpisodeProgress(episode: EpisodeItem) {
        val state = _uiState.value as? DetailUiState.Success ?: return
        _uiState.value = SeriesDetailStateHelper.applyEpisodeProgressCleared(state, episode)

        val seriesTargetId = if (state.entity.type.equals("Episode", ignoreCase = true) && !state.entity.seriesId.isNullOrBlank()) {
            state.entity.seriesId
        } else state.entity.id

        viewModelScope.launch {
            try {
                val prefs = userPreferencesRepository.userPreferencesFlow.first()
                for (epId in episode.duplicateIds.ifEmpty { listOf(episode.id) }) {
                    mediaRepository.clearPlaybackPosition(
                        serverUrl = prefs.jellyfinServerUrl,
                        userId = prefs.jellyfinUserId,
                        token = prefs.jellyfinAccessToken,
                        itemId = epId
                    )
                }
                refreshSeriesProgressFromServer(seriesTargetId, state.selectedSeasonId)
            } catch (e: Exception) {
                _uiState.value = state
            }
        }
    }

    fun refreshPlaybackState() {
        val current = _uiState.value as? DetailUiState.Success ?: return
        viewModelScope.launch {
            val isSeries = current.entity.type.equals("Series", ignoreCase = true)
            val seriesId = if (current.entity.type.equals("Episode", ignoreCase = true)) {
                current.entity.seriesId
            } else if (isSeries) {
                current.entity.id
            } else null

            if (!seriesId.isNullOrBlank()) {
                refreshSeriesProgressFromServer(seriesId, current.selectedSeasonId)
            } else {
                val updated = jellyfinDao.getItemById(current.entity.id) ?: return@launch
                (_uiState.value as? DetailUiState.Success)?.let { latest ->
                    if (latest.entity.id == updated.id) {
                        _uiState.value = latest.copy(
                            entity = updated,
                            isPlayed = updated.isEffectiveSeriesPlayed(),
                            isFavorite = updated.isFavorite
                        )
                    }
                }
            }
        }
    }

    private suspend fun refreshSeriesProgressFromServer(seriesId: String, selectedSeasonId: String?) {
        invalidateHomeCaches()
        val prefs = userPreferencesRepository.userPreferencesFlow.first()
        val baseUrl = prefs.jellyfinServerUrl
        val userId = prefs.jellyfinUserId
        val token = prefs.jellyfinAccessToken
        if (baseUrl.isBlank() || userId.isBlank() || token.isBlank()) return

        runCatching {
            val seasonsDeferred = viewModelScope.async {
                mediaRepository.getSeasons(baseUrl, userId, token, seriesId)
            }
            val statsDeferred = viewModelScope.async {
                mediaRepository.getSeriesEpisodeStats(baseUrl, userId, token, seriesId)
            }
            val nextUpDeferred = viewModelScope.async {
                mediaRepository.getNextUpEpisode(baseUrl, userId, token, seriesId)
            }
            val episodesDeferred = viewModelScope.async {
                if (!selectedSeasonId.isNullOrBlank()) {
                    mediaRepository.getEpisodes(baseUrl, userId, token, seriesId, selectedSeasonId)
                } else null
            }

            val seasons = seasonsDeferred.await()
            val stats = statsDeferred.await()
            val nextUp = nextUpDeferred.await()
            val episodes = episodesDeferred.await()

            (_uiState.value as? DetailUiState.Success)?.let { curr ->
                val resolvedEpisodes = episodes ?: curr.episodes
                val syncedSeasons = SeriesDetailStateHelper.syncSeasonCountsFromEpisodes(
                    seasons = seasons.ifEmpty { curr.seasons },
                    seasonId = curr.selectedSeasonId,
                    episodes = resolvedEpisodes
                )
                val isSeries = curr.entity.type.equals("Series", ignoreCase = true)
                val updatedEntity = if (isSeries && stats != null) {
                    curr.entity.copy(
                        totalItemCount = stats.totalUniqueEpisodes,
                        unplayedItemCount = stats.unplayedUniqueEpisodes,
                        isPlayed = stats.unplayedUniqueEpisodes == 0 && stats.totalUniqueEpisodes > 0
                    )
                } else curr.entity

                _uiState.value = curr.copy(
                    entity = updatedEntity,
                    playedEpisodes = if (isSeries && stats != null) stats.playedUniqueEpisodes else curr.playedEpisodes,
                    seasons = syncedSeasons,
                    episodes = resolvedEpisodes,
                    nextUpEpisode = nextUp ?: if (!updatedEntity.isPlayed) resolvedEpisodes.firstOrNull { !it.isPlayed } else null,
                    isPlayed = if (isSeries) updatedEntity.isEffectiveSeriesPlayed() else curr.isPlayed
                )
            }
        }
    }

    suspend fun loadRecommendationTargets(): Result<RecommendationTargetsResponseDto> {
        val prefs = userPreferencesRepository.userPreferencesFlow.first()
        if (prefs.jellyfinServerUrl.isBlank() || prefs.jellyfinAccessToken.isBlank()) {
            return Result.failure(IllegalStateException("Missing server auth"))
        }
        return MedusaSyncRepository.getRecommendationTargets(
            serverUrl = prefs.jellyfinServerUrl,
            token = prefs.jellyfinAccessToken
        )
    }

    suspend fun sendRecommendation(
        itemId: String,
        toUserIds: List<String>,
        note: String?
    ): Result<RecommendationCreateResponseDto> {
        val prefs = userPreferencesRepository.userPreferencesFlow.first()
        if (prefs.jellyfinServerUrl.isBlank() || prefs.jellyfinAccessToken.isBlank()) {
            return Result.failure(IllegalStateException("Missing server auth"))
        }
        return MedusaSyncRepository.createRecommendation(
            serverUrl = prefs.jellyfinServerUrl,
            token = prefs.jellyfinAccessToken,
            toUserIds = toUserIds,
            itemId = itemId,
            note = note
        )
    }

    private fun invalidateHomeCaches() {
        GetHomeFeedUseCase.invalidateFeedCache()
        MediaRepository.invalidateServerCaches()
    }

    private fun JellyfinMediaEntity.toMediaItem(baseUrl: String, token: String, source: MediaSource): MediaItem {
        return toOptimizedMediaItem(baseUrl, token, source)
    }

    private fun JellyfinMediaEntity.isEffectiveSeriesPlayed(): Boolean {
        if (type.equals("Series", ignoreCase = true) && totalItemCount != null && totalItemCount <= 0) {
            return false
        }
        return isPlayed || (unplayedItemCount == 0 && (totalItemCount ?: 0) > 0)
    }
}
