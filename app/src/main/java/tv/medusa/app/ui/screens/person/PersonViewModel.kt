package tv.medusa.app.ui.screens.person

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import tv.medusa.app.R
import tv.medusa.app.data.local.ACCENT_CYAN
import tv.medusa.app.data.local.UserPreferencesRepository
import tv.medusa.app.data.repository.PersonRepository
import tv.medusa.app.domain.model.PersonDetail
import javax.inject.Inject

sealed interface PersonUiState {
    data object Loading : PersonUiState
    data class Success(
        val detail: PersonDetail,
        val accentColor: String = ACCENT_CYAN,
        val buttonStyle: String = "ICONS_ONLY",
        val isMonochrome: Boolean = false
    ) : PersonUiState
    data class Error(val message: String) : PersonUiState
}

@HiltViewModel
class PersonViewModel @Inject constructor(
    private val personRepository: PersonRepository,
    private val userPreferencesRepository: UserPreferencesRepository,
    @ApplicationContext private val context: Context
) : ViewModel() {

    private val _uiState = MutableStateFlow<PersonUiState>(PersonUiState.Loading)
    val uiState: StateFlow<PersonUiState> = _uiState.asStateFlow()

    private var loadedPersonKey: String? = null

    init {
        viewModelScope.launch {
            personRepository.getFavoritePeopleFlow().collect { favs ->
                val current = _uiState.value as? PersonUiState.Success ?: return@collect
                val summary = current.detail.summary
                val favMatch = favs.firstOrNull {
                    it.id == summary.id ||
                        (summary.tmdbId != null && it.tmdbId == summary.tmdbId) ||
                        (!summary.jellyfinId.isNullOrBlank() && it.jellyfinId == summary.jellyfinId)
                }
                val nextFav = favMatch != null
                if (nextFav != summary.isFavorite) {
                    _uiState.value = current.copy(
                        detail = current.detail.copy(
                            summary = summary.copy(
                                isFavorite = nextFav,
                                favoritedAtMs = favMatch?.favoritedAtMs
                            )
                        )
                    )
                }
            }
        }
    }

    fun loadPerson(personKey: String, forceRefresh: Boolean = false) {
        if (!forceRefresh && loadedPersonKey == personKey && _uiState.value is PersonUiState.Success) {
            return
        }
        viewModelScope.launch {
            _uiState.value = PersonUiState.Loading
            try {
                val prefs = userPreferencesRepository.userPreferencesFlow.first()
                val detail = personRepository.getPersonDetail(personKey)
                if (detail == null) {
                    loadedPersonKey = null
                    _uiState.value = PersonUiState.Error(context.getString(R.string.person_not_found))
                    return@launch
                }
                loadedPersonKey = personKey
                _uiState.value = PersonUiState.Success(
                    detail = detail,
                    accentColor = prefs.accentColor,
                    buttonStyle = prefs.buttonStyle,
                    isMonochrome = prefs.isMonochrome
                )
            } catch (e: Exception) {
                loadedPersonKey = null
                _uiState.value = PersonUiState.Error(
                    e.localizedMessage ?: context.getString(R.string.person_error_loading)
                )
            }
        }
    }

    fun toggleFavorite() {
        val current = _uiState.value as? PersonUiState.Success ?: return
        val person = current.detail.summary
        val optimistic = !person.isFavorite
        _uiState.value = current.copy(
            detail = current.detail.copy(summary = person.copy(isFavorite = optimistic))
        )
        viewModelScope.launch {
            try {
                val actual = personRepository.toggleFavorite(person)
                val latest = _uiState.value as? PersonUiState.Success ?: return@launch
                _uiState.value = latest.copy(
                    detail = latest.detail.copy(
                        summary = latest.detail.summary.copy(isFavorite = actual)
                    )
                )
            } catch (_: Exception) {
                val latest = _uiState.value as? PersonUiState.Success ?: return@launch
                _uiState.value = latest.copy(
                    detail = latest.detail.copy(
                        summary = latest.detail.summary.copy(isFavorite = !optimistic)
                    )
                )
            }
        }
    }
}
