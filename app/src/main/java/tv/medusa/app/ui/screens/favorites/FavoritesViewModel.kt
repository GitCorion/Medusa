package tv.medusa.app.ui.screens.favorites

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import tv.medusa.app.data.local.UserPreferencesRepository
import tv.medusa.app.data.local.db.JellyfinMediaEntity
import tv.medusa.app.data.repository.MediaRepository
import tv.medusa.app.data.repository.PersonRepository
import tv.medusa.app.domain.model.MediaItem
import tv.medusa.app.domain.model.MediaSource
import tv.medusa.app.domain.model.PersonSummary
import tv.medusa.app.ui.components.sort.FavoriteGridItem
import tv.medusa.app.util.toOptimizedMediaItem
import javax.inject.Inject

enum class FavoriteFilter {
    ALL,
    MOVIES,
    SERIES,
    PEOPLE
}

sealed interface FavoritesUiState {
    data object Loading : FavoritesUiState
    data class Success(
        val allItems: List<FavoriteGridItem>,
        val filteredItems: List<FavoriteGridItem>,
        val activeFilter: FavoriteFilter,
        val hideWatched: Boolean = false,
        val isSyncing: Boolean = false
    ) : FavoritesUiState
    data class Error(val message: String) : FavoritesUiState
}

@HiltViewModel
class FavoritesViewModel @Inject constructor(
    private val userPreferencesRepository: UserPreferencesRepository,
    private val mediaRepository: MediaRepository,
    private val personRepository: PersonRepository
) : ViewModel() {

    val accentColor: StateFlow<String> = userPreferencesRepository.accentColor
    val buttonStyle: StateFlow<String> = userPreferencesRepository.buttonStyle
    val hideWatched: StateFlow<Boolean> = userPreferencesRepository.hideWatched

    private val _uiState = MutableStateFlow<FavoritesUiState>(FavoritesUiState.Loading)
    val uiState: StateFlow<FavoritesUiState> = _uiState.asStateFlow()

    private var currentFilter = FavoriteFilter.ALL

    init {
        // Observación reactiva continua de Room (películas/series favoritas + personas favoritas).
        viewModelScope.launch {
            combine(
                mediaRepository.getFavoritesFlow(),
                personRepository.getFavoritePeopleFlow(),
                userPreferencesRepository.userPreferencesFlow
            ) { entities, people, prefs ->
                val mediaItems = entities.map {
                    FavoriteGridItem.Media(it.toMediaItem(prefs.jellyfinServerUrl, prefs.jellyfinAccessToken))
                }
                val personItems = people.map { FavoriteGridItem.Person(it) }
                (mediaItems + personItems) to prefs.hideWatched
            }.collect { (items, hide) ->
                val isSyncing = (_uiState.value as? FavoritesUiState.Success)?.isSyncing ?: false
                _uiState.value = FavoritesUiState.Success(
                    allItems = items,
                    filteredItems = applyFavoritesFilter(items, currentFilter, hide),
                    activeFilter = currentFilter,
                    hideWatched = hide,
                    isSyncing = isSyncing
                )
            }
        }
        loadFavorites()
    }

    fun loadFavorites() {
        viewModelScope.launch {
            val currentState = _uiState.value
            if (currentState !is FavoritesUiState.Success) {
                _uiState.value = FavoritesUiState.Loading
            } else {
                _uiState.value = currentState.copy(isSyncing = true)
            }

            val prefs = userPreferencesRepository.userPreferencesFlow.first()
            val hide = prefs.hideWatched

            if (_uiState.value is FavoritesUiState.Loading) {
                val localMedia = mediaRepository.getFavoritesLocal().map {
                    FavoriteGridItem.Media(it.toMediaItem(prefs.jellyfinServerUrl, prefs.jellyfinAccessToken))
                }
                val localPeople = personRepository.getFavoritePeopleLocal().map {
                    FavoriteGridItem.Person(it)
                }
                val combined = localMedia + localPeople
                _uiState.value = FavoritesUiState.Success(
                    allItems = combined,
                    filteredItems = applyFavoritesFilter(combined, currentFilter, hide),
                    activeFilter = currentFilter,
                    hideWatched = hide,
                    isSyncing = true
                )
            }

            if (prefs.jellyfinServerUrl.isNotBlank() && prefs.jellyfinAccessToken.isNotBlank() && prefs.jellyfinUserId.isNotBlank()) {
                coroutineScope {
                    val mediaSync = async {
                        runCatching {
                            mediaRepository.getFavorites(
                                serverUrl = prefs.jellyfinServerUrl,
                                userId = prefs.jellyfinUserId,
                                token = prefs.jellyfinAccessToken
                            )
                        }
                    }
                    val peopleSync = async {
                        runCatching { personRepository.syncFavoritePeopleFromServer() }
                    }
                    mediaSync.await()
                    peopleSync.await()
                }
            }

            val state = _uiState.value as? FavoritesUiState.Success
            if (state != null) {
                _uiState.value = state.copy(isSyncing = false)
            }
        }
    }

    fun setFilter(filter: FavoriteFilter) {
        currentFilter = filter
        val state = _uiState.value as? FavoritesUiState.Success ?: return
        _uiState.value = state.copy(
            activeFilter = filter,
            filteredItems = applyFavoritesFilter(state.allItems, filter, state.hideWatched)
        )
    }

    fun toggleHideWatched() {
        viewModelScope.launch {
            userPreferencesRepository.toggleHideWatched()
        }
    }

    fun rememberPersonHint(person: PersonSummary) {
        personRepository.rememberHint(person)
    }

    fun togglePersonFavorite(person: PersonSummary) {
        viewModelScope.launch {
            runCatching { personRepository.toggleFavorite(person) }
        }
    }

    private fun JellyfinMediaEntity.toMediaItem(baseUrl: String, token: String): MediaItem {
        return toOptimizedMediaItem(baseUrl, token, MediaSource.JELLYFIN).copy(isFavorite = true)
    }
}

internal fun applyFavoritesFilter(
    items: List<FavoriteGridItem>,
    filter: FavoriteFilter,
    hideWatched: Boolean
): List<FavoriteGridItem> {
    val byFormat = when (filter) {
        FavoriteFilter.ALL -> items
        FavoriteFilter.MOVIES -> items.filter {
            it is FavoriteGridItem.Media && it.item.type.equals("Movie", ignoreCase = true)
        }
        FavoriteFilter.SERIES -> items.filter {
            it is FavoriteGridItem.Media && (
                it.item.type.equals("Series", ignoreCase = true) ||
                    it.item.type.equals("TvProgram", ignoreCase = true) ||
                    it.item.type.equals("Episode", ignoreCase = true) ||
                    it.item.type.equals("tvshow", ignoreCase = true) ||
                    it.item.type.equals("show", ignoreCase = true)
                )
        }
        FavoriteFilter.PEOPLE -> items.filterIsInstance<FavoriteGridItem.Person>()
    }
    return if (hideWatched && filter != FavoriteFilter.PEOPLE) {
        byFormat.filter { entry ->
            when (entry) {
                is FavoriteGridItem.Media -> !entry.item.isPlayed
                is FavoriteGridItem.Person -> true
            }
        }
    } else {
        byFormat
    }
}
