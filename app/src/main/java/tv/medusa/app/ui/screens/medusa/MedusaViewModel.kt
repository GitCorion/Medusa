package tv.medusa.app.ui.screens.medusa

import tv.medusa.app.data.local.DEFAULT_TMDB_API_KEY
import tv.medusa.app.data.remote.tmdb.TmdbItemDto
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import tv.medusa.app.data.local.UserPreferencesRepository
import tv.medusa.app.data.local.db.JellyfinDao
import tv.medusa.app.data.local.db.JellyfinMediaEntity
import tv.medusa.app.data.repository.MediaRepository
import tv.medusa.app.domain.model.MediaItem
import tv.medusa.app.domain.usecase.FilterToLibraryUseCase
import tv.medusa.app.util.toOptimizedMediaItem
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

data class MedusaUiState(
    val mosaicTags: List<MedusaMosaicTag> = emptyList(),
    val activeChain: List<MedusaMosaicTag> = emptyList(),
    val matchingMovies: List<MediaItem> = emptyList(),
    val totalMatchingCount: Int = 0,
    val format: MediaFormat = MediaFormat.ALL,
    val hideWatched: Boolean = false,
    val showMoviesOverlay: Boolean = false,
    val totalCatalogCount: Int = 0,
    val isLoading: Boolean = true
)

private object MedusaCache {
    var matrixEngine: MedusaTagMatrixEngine? = null
    var uiState: MedusaUiState? = null
    var selectedMovie: MediaItem? = null

    fun clear() {
        matrixEngine = null
        uiState = null
        selectedMovie = null
    }
}

@HiltViewModel
class MedusaViewModel @Inject constructor(
    private val userPreferencesRepository: UserPreferencesRepository,
    private val jellyfinDao: JellyfinDao,
    private val mediaRepository: MediaRepository,
    private val filterToLibraryUseCase: FilterToLibraryUseCase
) : ViewModel() {

    companion object {
        fun clearCache() = MedusaCache.clear()
    }

    private val matrixEngine = MedusaCache.matrixEngine ?: MedusaTagMatrixEngine()
    private var serverUrl: String = ""
    private var accessToken: String = ""

    private var filterJob: Job? = null
    private var pendingExternalFilter: Triple<MediaFormat?, List<String>, Boolean?>? = null
    private var externalHideWatched: Boolean? = null

    val accentColor: StateFlow<String> = userPreferencesRepository.accentColor
    val buttonStyle: StateFlow<String> = userPreferencesRepository.buttonStyle
    val isMonochrome: StateFlow<Boolean> = userPreferencesRepository.isMonochrome

    private val _uiState = MutableStateFlow(MedusaCache.uiState ?: MedusaUiState())
    val uiState: StateFlow<MedusaUiState> = _uiState.asStateFlow()

    // Foco y selección aislados del uiState: cambian con cada movimiento del D-pad y antes
    // forzaban recomponer toda la pantalla (raíl de etiquetas + LazyRow) en cada pulsación.
    private val _focusedTag = MutableStateFlow<MedusaMosaicTag?>(null)
    val focusedTag: StateFlow<MedusaMosaicTag?> = _focusedTag.asStateFlow()

    private val _selectedMovie = MutableStateFlow<MediaItem?>(MedusaCache.selectedMovie)
    val selectedMovie: StateFlow<MediaItem?> = _selectedMovie.asStateFlow()

    init {
        viewModelScope.launch {
            userPreferencesRepository.hideWatched.collect { hide ->
                if (_uiState.value.hideWatched != hide) {
                    _uiState.update { it.copy(hideWatched = hide) }
                    applyFilter(_uiState.value.activeChain, _uiState.value.format, hideWatched = hide)
                }
            }
        }
        loadData()
    }

    fun loadData() {
        filterJob?.cancel()
        viewModelScope.launch {
            val cachedState = MedusaCache.uiState
            val hasValidCache = cachedState != null && MedusaCache.matrixEngine?.isInitialized() == true

            if (hasValidCache) {
                _selectedMovie.value = MedusaCache.selectedMovie
                _uiState.value = cachedState.copy(isLoading = false)
            } else {
                _uiState.update { it.copy(isLoading = true) }
            }

            val prefs = userPreferencesRepository.userPreferencesFlow.first()
            serverUrl = prefs.jellyfinServerUrl
            accessToken = prefs.jellyfinAccessToken
            val hideWatched = externalHideWatched ?: prefs.hideWatched

            val (catalog, localTop) = coroutineScope {
                val catD = async(Dispatchers.IO) {
                    runCatching { jellyfinDao.getCatalogForMatrix() }.getOrDefault(emptyList())
                }
                val topD = async(Dispatchers.IO) {
                    runCatching { jellyfinDao.getTopRatedLocal(30) }.getOrDefault(emptyList())
                }
                Pair(catD.await(), topD.await())
            }

            val favorites = catalog.filter { it.isFavorite }
            val recentWatched = catalog.filter { it.isPlayed || it.playbackPositionTicks > 0 }

            val format = _uiState.value.format

            val (initialTags, initialMovies) = withContext(Dispatchers.Default) {
                matrixEngine.initialize(
                    catalog = catalog,
                    tmdbTopRated = localTop,
                    tmdbTrending = localTop,
                    recentWatched = recentWatched,
                    favorites = favorites
                )
                val tags = matrixEngine.generateMosaicTags(_uiState.value.activeChain, format, targetCapacity = 20, hideWatched = hideWatched)
                val movs = matrixEngine.getMatchingMovies(_uiState.value.activeChain, format, serverUrl, accessToken, hideWatched = hideWatched)
                Pair(tags, movs)
            }

            if (_selectedMovie.value == null || !hasValidCache) {
                _selectedMovie.value = initialMovies.firstOrNull()
            }

            val totalCount = withContext(Dispatchers.Default) {
                matrixEngine.getMatchingCount(_uiState.value.activeChain, format, hideWatched = hideWatched)
            }

            val newState = _uiState.value.copy(
                mosaicTags = initialTags,
                matchingMovies = initialMovies,
                totalMatchingCount = totalCount,
                totalCatalogCount = catalog.size,
                hideWatched = hideWatched,
                isLoading = false
            )
            _uiState.value = newState

            MedusaCache.matrixEngine = matrixEngine
            MedusaCache.uiState = newState
            MedusaCache.selectedMovie = _selectedMovie.value

            pendingExternalFilter?.let { (extFormat, extTags, extHideWatched) ->
                pendingExternalFilter = null
                applyExternalFilter(extFormat, extTags, extHideWatched)
            }

            // Enriquecer en segundo plano con TMDB si hay conexión sin bloquear la UI
            val tmdbKey = prefs.tmdbApiKey.takeIf { it.isNotBlank() } ?: DEFAULT_TMDB_API_KEY
            if (prefs.hasTmdbAccess) {
                withContext(Dispatchers.IO) {
                    val (matchedCanon, matchedTrending) = coroutineScope {
                        val cD = async {
                            val canonDto: List<TmdbItemDto> = runCatching {
                                mediaRepository.getTmdbTopRated(tmdbKey).getOrDefault(emptyList())
                            }.getOrDefault(emptyList())
                            runCatching { filterToLibraryUseCase.filterTmdbItems(canonDto, maxCandidates = 30) }.getOrDefault(emptyList())
                        }
                        val tD = async {
                            val trendingDto: List<TmdbItemDto> = runCatching {
                                mediaRepository.getTmdbTrendingDay(tmdbKey).getOrDefault(emptyList())
                            }.getOrDefault(emptyList())
                            runCatching { filterToLibraryUseCase.filterTmdbItems(trendingDto, maxCandidates = 30) }.getOrDefault(emptyList())
                        }
                        Pair(cD.await(), tD.await())
                    }

                    if (matchedCanon.isNotEmpty() || matchedTrending.isNotEmpty()) {
                        val updatedTags = withContext(Dispatchers.Default) {
                            // No se re-indexa el catálogo: solo se recalculan los bonus de prioridad
                            // (antes se repetía el initialize() completo sobre 33k filas aquí).
                            matrixEngine.updatePriorityTags(
                                tmdbTopRated = matchedCanon.ifEmpty { localTop },
                                tmdbTrending = matchedTrending.ifEmpty { localTop },
                                recentWatched = recentWatched,
                                favorites = favorites
                            )
                            matrixEngine.generateMosaicTags(_uiState.value.activeChain, _uiState.value.format, targetCapacity = 20)
                        }
                        _uiState.update { it.copy(mosaicTags = updatedTags) }
                    }
                }
            }
        }
    }

    /**
     * Aplica el filtrado de forma reactiva y totalmente asíncrona en Dispatchers.Default:
     * 1. Actualiza inmediatamente el estado de la cadena activa para que el mando TV responda a 60 FPS sin latencia.
     * 2. Cancela cualquier cálculo en vuelo previo para evitar saturar la CPU en ráfagas de clicks.
     * 3. Calcula en segundo plano las nuevas etiquetas supervivientes y las películas resultantes.
     */
    private fun applyFilter(
        newChain: List<MedusaMosaicTag>,
        format: MediaFormat,
        updateChainImmediately: Boolean = true,
        hideWatched: Boolean = _uiState.value.hideWatched
    ) {
        if (updateChainImmediately) {
            _uiState.update { it.copy(activeChain = newChain, format = format, hideWatched = hideWatched) }
        }
        filterJob?.cancel()
        filterJob = viewModelScope.launch(Dispatchers.Default) {
            val newTags = matrixEngine.generateMosaicTags(newChain, format, targetCapacity = 20, hideWatched = hideWatched)
            val newMovies = matrixEngine.getMatchingMovies(newChain, format, serverUrl, accessToken, limit = 120, hideWatched = hideWatched)
            val totalCount = matrixEngine.getMatchingCount(newChain, format, hideWatched = hideWatched)

            _selectedMovie.value = newMovies.firstOrNull()
            _uiState.update { current ->
                val nextState = current.copy(
                    activeChain = newChain,
                    format = format,
                    hideWatched = hideWatched,
                    mosaicTags = newTags,
                    matchingMovies = newMovies,
                    totalMatchingCount = totalCount
                )
                MedusaCache.uiState = nextState
                MedusaCache.selectedMovie = _selectedMovie.value
                nextState
            }
        }
    }

    fun toggleHideWatched() {
        externalHideWatched = null
        viewModelScope.launch {
            userPreferencesRepository.toggleHideWatched()
        }
    }

    /**
     * Alterna la selección de una etiqueta en el rail de Descubrir:
     * - Si la etiqueta ya estaba en la cadena activa: la desconecta junto con las posteriores.
     * - Si no estaba: la conecta como un filtro "AND" estricto.
     */
    fun toggleTag(tag: MedusaMosaicTag) {
        val currentChain = _uiState.value.activeChain.toMutableList()
        val index = currentChain.indexOfFirst { it.rawTag.equals(tag.rawTag, ignoreCase = true) }

        val newChain = if (index >= 0) {
            // Desconectar esta y las posteriores
            currentChain.take(index)
        } else {
            // Añadir a la cadena de temáticas
            currentChain + tag.copy(isSelected = true)
        }

        applyFilter(newChain, _uiState.value.format)
    }

    fun removeTagFromChain(tag: MedusaMosaicTag) {
        val currentChain = _uiState.value.activeChain
        val newChain = currentChain.filterNot { it.rawTag.equals(tag.rawTag, ignoreCase = true) }
        applyFilter(newChain, _uiState.value.format)
    }

    fun resetChain() {
        externalHideWatched = null
        _uiState.update { it.copy(showMoviesOverlay = false) }
        applyFilter(emptyList(), _uiState.value.format)
    }

    fun setFormat(format: MediaFormat) {
        if (_uiState.value.format == format) return
        applyFilter(_uiState.value.activeChain, format)
    }

    /**
     * Applies an external filter (e.g. `medusa://discover?format=movies&tags=humor,animales,fantasia`).
     * Keeps the manual chip rail visible (`showMoviesOverlay = false`). If the catalog matrix is
     * still initializing, defers application until `loadData()` completes.
     */
    fun applyExternalFilter(
        format: MediaFormat?,
        tagQueries: List<String>,
        hideWatched: Boolean?
    ) {
        if (!matrixEngine.isInitialized()) {
            pendingExternalFilter = Triple(format, tagQueries, hideWatched)
            return
        }
        val targetFormat = format ?: _uiState.value.format
        if (hideWatched != null) externalHideWatched = hideWatched
        val targetHideWatched = hideWatched ?: _uiState.value.hideWatched
        val resolvedChain = ArrayList<MedusaMosaicTag>(tagQueries.size)
        val seenRaw = HashSet<String>()
        for (q in tagQueries) {
            val match = matrixEngine.resolveTag(q) ?: continue
            if (seenRaw.add(match.rawTag.lowercase())) {
                resolvedChain.add(match)
            }
        }
        _uiState.update { it.copy(showMoviesOverlay = false) }
        applyFilter(
            newChain = resolvedChain,
            format = targetFormat,
            updateChainImmediately = true,
            hideWatched = targetHideWatched
        )
    }

    fun onTagFocused(tag: MedusaMosaicTag) {
        _focusedTag.value = tag
    }

    fun toggleMoviesOverlay() {
        if (_uiState.value.matchingMovies.isEmpty()) return
        val current = _uiState.value.showMoviesOverlay
        val next = !current
        _uiState.update { it.copy(showMoviesOverlay = next) }
        _selectedMovie.value = if (next) _uiState.value.matchingMovies.firstOrNull() else null
    }

    fun selectMovie(movie: MediaItem) {
        _selectedMovie.value = movie
    }

    fun dismissMovieSelection() {
        _selectedMovie.value = null
    }

    /**
     * Tecla ATRÁS:
     * 1. Si el visor overlay está abierto -> lo cierra.
     * 2. Si hay etiquetas activas conectadas -> desconecta la última (el rail se recalcula de forma asíncrona).
     * 3. Si la cadena está vacía -> devuelve false para volver al Home.
     */
    fun onBackPress(): Boolean {
        if (_uiState.value.showMoviesOverlay) {
            _uiState.update { it.copy(showMoviesOverlay = false) }
            return true
        }

        val chain = _uiState.value.activeChain
        if (chain.isNotEmpty()) {
            val newChain = chain.dropLast(1)
            applyFilter(newChain, _uiState.value.format)
            return true
        }

        return false
    }

    fun surpriseMe(): MediaItem? {
        val currentMatches = _uiState.value.matchingMovies
        if (currentMatches.isNotEmpty()) {
            return currentMatches.filter { !it.isPlayed }.randomOrNull() ?: currentMatches.randomOrNull()
        }
        return matrixEngine.pickRandomUnplayed()?.toOptimizedMediaItem(serverUrl, accessToken)
    }
}
