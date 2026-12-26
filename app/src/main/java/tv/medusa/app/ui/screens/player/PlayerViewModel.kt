package tv.medusa.app.ui.screens.player

import android.media.MediaCodecList
import tv.medusa.app.data.remote.jellyfin.TodFormatUtils
import tv.medusa.app.data.remote.jellyfin.MedusaHttpException
import tv.medusa.app.data.remote.jellyfin.TodTorrentStatusDto
import tv.medusa.app.data.remote.jellyfin.medusaErrorMessage
import tv.medusa.app.data.remote.jellyfin.JellyfinAuthRequest
import tv.medusa.app.data.remote.jellyfin.JellyfinDeviceProfile
import tv.medusa.app.data.remote.jellyfin.JellyfinDeviceProfileBuilder
import tv.medusa.app.data.remote.jellyfin.JellyfinIntroTimestamps
import tv.medusa.app.data.remote.jellyfin.JellyfinItemDto
import tv.medusa.app.data.remote.jellyfin.JellyfinMediaSourceDto
import tv.medusa.app.data.remote.jellyfin.JellyfinPlaybackInfoRequest
import tv.medusa.app.data.remote.jellyfin.JellyfinPlaybackSourceResolver
import tv.medusa.app.data.remote.jellyfin.MedusaVersionNegotiation
import tv.medusa.app.data.remote.jellyfin.TorrentOverlayUiState
import tv.medusa.app.data.remote.jellyfin.resolveRecommendedAlternative
import tv.medusa.app.util.DeviceUtils
import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.isActive
import kotlin.coroutines.coroutineContext
import tv.medusa.app.R
import tv.medusa.app.data.local.UserPreferencesRepository
import tv.medusa.app.data.remote.NetworkClientFactory
import tv.medusa.app.data.remote.jellyfin.JellyfinApiService
import tv.medusa.app.data.remote.jellyfin.JellyfinPlaybackProgressRequest
import tv.medusa.app.data.remote.jellyfin.NextEpisodeInfo
import tv.medusa.app.data.remote.jellyfin.SkipMarker
import tv.medusa.app.data.local.db.AppDatabase
import tv.medusa.app.data.repository.MediaRepository
import tv.medusa.app.data.repository.PersonRepository
import tv.medusa.app.data.repository.buildJellyfinAuthHeader
import tv.medusa.app.domain.model.MediaItem
import tv.medusa.app.domain.model.MediaSource
import tv.medusa.app.domain.model.PersonDetail
import tv.medusa.app.domain.model.PersonSummary
import tv.medusa.app.domain.model.buildCanonicalPersonId
import tv.medusa.app.domain.usecase.GetHomeFeedUseCase
import tv.medusa.app.util.JellyfinImageUtils
import tv.medusa.app.util.TvChannelManager
import tv.medusa.app.util.toOptimizedMediaItem
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class SubtitleTrackInfo(
    val url: String,
    val language: String,
    val title: String,
    val codec: String,
    val isDefault: Boolean,
    val index: Int = -1
)

data class AudioTrackInfo(
    val index: Int,
    val language: String,
    val title: String,
    val codec: String,
    val isDefault: Boolean,
    val channels: Int? = null,
    val channelLayout: String? = null
)

data class PlayerStreamInfo(
    val playableId: String,
    val primaryStreamUrl: String,
    val candidateUrls: List<String> = emptyList(),
    val subtitles: List<SubtitleTrackInfo> = emptyList(),
    val audioTracks: List<AudioTrackInfo> = emptyList(),
    val title: String = "",
    val startPositionMs: Long = 0L,
    val durationMs: Long = 0L,
    val token: String = "",
    val authHeader: String = "",
    val availableVersions: List<JellyfinMediaSourceDto> = emptyList(),
    val currentVersionName: String = "",
    val seriesId: String? = null,
    val playSessionId: String = "",
    val mediaSourceId: String = "",
    val isStrm: Boolean = false,
    val isOnDemand: Boolean = false,
    val reloadNonce: Long = 0L,
    val isAutoResume: Boolean = false,
    val seasonNumber: Int? = null,
    val episodeNumber: Int? = null,
    val seriesTitle: String? = null,
    val year: Int? = null,
    val overview: String? = null,
    val logoUrl: String? = null,
    val cast: List<PersonSummary> = emptyList(),
    val chapters: List<PlayerChapter> = emptyList()
)

internal const val TORRENT_PREP_TIMEOUT_MS = 15L * 60 * 1000L

@HiltViewModel
class PlayerViewModel @Inject constructor(
    @ApplicationContext private val appContext: Context,
    private val userPreferencesRepository: UserPreferencesRepository,
    private val database: AppDatabase,
    private val personRepository: PersonRepository
) : ViewModel() {

    private val _streamInfo = MutableStateFlow<PlayerStreamInfo?>(null)
    val streamInfo: StateFlow<PlayerStreamInfo?> = _streamInfo.asStateFlow()

    val buttonStyle: StateFlow<String> = userPreferencesRepository.buttonStyle
    val isMonochrome: StateFlow<Boolean> = userPreferencesRepository.isMonochrome
    val accentColor: StateFlow<String> = userPreferencesRepository.accentColor
    val nightModeAudio: StateFlow<Int> = userPreferencesRepository.nightModeAudio
    private val _audioVolumeBoostDb = MutableStateFlow(userPreferencesRepository.audioVolumeBoostDb.value)
    val audioVolumeBoostDb: StateFlow<Int> = _audioVolumeBoostDb.asStateFlow()
    private var volumeBoostPersistJob: Job? = null

    init {
        viewModelScope.launch {
            userPreferencesRepository.audioVolumeBoostDb.collect { db ->
                if (volumeBoostPersistJob == null || !volumeBoostPersistJob!!.isActive) {
                    _audioVolumeBoostDb.value = db
                }
            }
        }
    }
    val subtitleSize: StateFlow<String> = userPreferencesRepository.subtitleSize
    val subtitleBackground: StateFlow<Boolean> = userPreferencesRepository.subtitleBackground
    val autoFrameRateEnabled: StateFlow<Boolean> = userPreferencesRepository.autoFrameRateEnabled
    val audioPassthroughMode: StateFlow<Int> = userPreferencesRepository.audioPassthroughMode
    val autoPlayNextEpisodeEnabled: StateFlow<Boolean> = userPreferencesRepository.userPreferences
        .map { it.autoPlayNextEpisodeEnabled }
        .stateIn(viewModelScope, SharingStarted.Eagerly, true)
    val autoPlayNextMovieEnabled: StateFlow<Boolean> = userPreferencesRepository.userPreferences
        .map { it.autoPlayNextMovieEnabled }
        .stateIn(viewModelScope, SharingStarted.Eagerly, true)

    fun setAudioPassthroughMode(mode: Int) {
        viewModelScope.launch {
            userPreferencesRepository.setAudioPassthroughMode(mode)
        }
    }

    fun setNightModeAudio(level: Int) {
        viewModelScope.launch {
            userPreferencesRepository.setNightModeAudio(level)
        }
    }

    fun setAudioVolumeBoostDb(db: Int) {
        val clamped = db.coerceIn(0, 20)
        _audioVolumeBoostDb.value = clamped
        volumeBoostPersistJob?.cancel()
        volumeBoostPersistJob = viewModelScope.launch {
            delay(350L)
            userPreferencesRepository.setAudioVolumeBoostDb(clamped)
        }
    }

    fun setSubtitleSize(size: String) {
        viewModelScope.launch {
            userPreferencesRepository.updateSubtitleSize(size)
        }
    }

    fun setSubtitleBackground(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.updateSubtitleBackground(enabled)
        }
    }

    fun setAutoFrameRateEnabled(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.updateAutoFrameRate(enabled)
        }
    }

    private var currentPlayableId: String = ""
    private var jellyfinBaseUrl: String = ""
    private var jellyfinAuthHeader: String = ""

    @Volatile
    private var activePlaySessionId: String = ""
    @Volatile
    private var activeMediaSourceId: String = ""
    @Volatile
    private var activeAudioStreamIndex: Int? = null
    @Volatile
    private var activeSubtitleStreamIndex: Int? = null
    @Volatile
    private var activePlayMethod: String = "DirectPlay"

    /**
     * Scope independiente del ViewModel para que el PlaybackStopped final sobreviva a la
     * destrucción del player. No se cancela nunca: cada petición es corta y termina sola.
     */
    private val reportScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @Volatile
    private var hasReportedStart = false
    @Volatile
    private var sessionFinished = false
    @Volatile
    private var lastReportedPositionMs = 0L
    @Volatile
    private var lastDispatchedPositionMs = -1L
    @Volatile
    private var progressJob: Job? = null
    @Volatile
    private var lastDurationMs = 0L

    private var audioFallbackAttempts = 0
    private var fullTranscodeAttempts = 0
    private var onDemandRecoveryAttempts = 0
    private val attemptedMediaSourceIds = linkedSetOf<String>()
    @Volatile
    private var retryInFlight = false
    @Volatile
    private var onDemandRecoveryInFlight = false
    private var streamReloadNonce = 0L

    private val _fatalPlaybackError = MutableStateFlow<String?>(null)
    val fatalPlaybackError: StateFlow<String?> = _fatalPlaybackError.asStateFlow()

    private val _torrentOverlayState = MutableStateFlow<TorrentOverlayUiState?>(null)
    val torrentOverlayState: StateFlow<TorrentOverlayUiState?> = _torrentOverlayState.asStateFlow()

    /**
     * Progreso guardado leído al instante desde Room (<5 ms) para mostrar el diálogo
     * "Reanudar / Empezar de nuevo" sin esperar a las peticiones de red ni a TOD/PlaybackInfo.
     */
    private val _earlyResumePromptMs = MutableStateFlow<Long?>(null)
    val earlyResumePromptMs: StateFlow<Long?> = _earlyResumePromptMs.asStateFlow()

    @Volatile
    private var earlyResumeDecisionStartMs: Long? = null

    fun setEarlyResumeDecision(startMs: Long) {
        val safeStart = startMs.coerceAtLeast(0L)
        earlyResumeDecisionStartMs = safeStart
        _streamInfo.value?.let { current ->
            _streamInfo.value = current.copy(
                startPositionMs = safeStart,
                isAutoResume = true
            )
        }
    }

    private var loadStreamJob: Job? = null
    private var torrentZeroProgressStartMs: Long? = null
    private var onDemandStreamGeneration: Long? = null
    private var generationJob: Job? = null
    private var segmentRefreshJob: Job? = null
    private var introAndNextJob: Job? = null
    private var isCurrentItemOnDemand: Boolean = false
    private var hasCatalogLease: Boolean = false
    private var medusaLeaseSupported: Boolean = false
    private var medusaSegmentScanSupported: Boolean? = null
    private var segmentScanTriggeredForItemId: String? = null
    private var segmentScanTriggeredSuccessfully: Boolean = false
    private var activeOnDemandReleaseId: Long? = null
    private var audioTrackRetryUsed: Boolean = false
    /** JSON de capacidades enviado en todas las consultas Medusa de la sesión actual. */
    @Volatile
    private var activeDeviceCapabilitiesJson: String? = null
    /** El usuario cambió de versión: hay que descartar cualquier generación/stream_ready previo. */
    @Volatile
    private var manualVersionSelectionPending: Boolean = false
    @Volatile
    private var cachedPreferredAudio: List<String>? = null
    private var currentPlayableTitle: String = ""
    private var currentPlayableBackdropUrl: String? = null

    companion object {
        const val BINGE_GUARD_THRESHOLD = 2

        @Volatile
        private var pendingStopJob: kotlinx.coroutines.Job? = null

        /**
         * Espera brevemente a que termine el último `PlaybackStopped` / guardado local antes de
         * refrescar "Continuar viendo" en la Home, evitando leer el estado previo del servidor.
         */
        suspend fun awaitPendingPlaybackStop(timeoutMs: Long = 3_500L) {
            val job = pendingStopJob ?: return
            if (job.isActive) {
                kotlinx.coroutines.withTimeoutOrNull(timeoutMs) { job.join() }
            }
        }
    }

    private val _consecutiveUnattendedAutoPlays = MutableStateFlow(0)
    val requiresBingeConfirmation: StateFlow<Boolean> = _consecutiveUnattendedAutoPlays
        .map { it >= BINGE_GUARD_THRESHOLD }
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    fun recordUnattendedAutoPlay() {
        _consecutiveUnattendedAutoPlays.value += 1
    }

    fun resetBingeGuard() {
        _consecutiveUnattendedAutoPlays.value = 0
    }

    fun cancelTorrentPreparation() {
        Log.i("PlayerViewModel", "Torrent preparation cancelled by user")
        loadStreamJob?.cancel()
        generationJob?.cancel()
        generationJob = null
        releaseMedusaLeaseAsync()
        _torrentOverlayState.value = null
    }

    private fun releaseMedusaLeaseAsync(
        itemId: String = currentPlayableId,
        baseUrl: String = jellyfinBaseUrl,
        authHeader: String = jellyfinAuthHeader,
        hasLease: Boolean = hasCatalogLease
    ) {
        if (!hasLease || !medusaLeaseSupported) return
        if (itemId.isBlank() || baseUrl.isBlank() || authHeader.isBlank()) return
        val deviceId = DeviceUtils.cachedDeviceId ?: "MedusaTV"
        reportScope.launch {
            runCatching {
                val api = NetworkClientFactory.createJellyfinService(baseUrl, JellyfinApiService::class.java)
                api.releaseMedusaLease(authHeader = authHeader, deviceId = deviceId, itemId = itemId)
            }
        }
    }

    fun retryTorrentPreparation() {
        val id = currentPlayableId.takeIf { it.isNotBlank() } ?: return
        Log.i("PlayerViewModel", "Torrent preparation retry requested for $id")
        loadStreamUrl(id, preferredMediaSourceId = activeMediaSourceId.takeIf { it.isNotBlank() }, reuseSessionId = true)
    }

    fun updateActiveAudioStreamIndex(index: Int) {
        activeAudioStreamIndex = index
    }

    /**
     * Error de audio al reanudar: antes de pedir transcodificación, soltamos
     * el índice de pista arrastrado de otra sesión y renegociamos DirectPlay
     * en la misma posición. El fichero local (h264+AAC) no necesita ffmpeg.
     */
    fun retryDirectPlayWithoutForcedAudio(resumePositionMs: Long): Boolean {
        val id = currentPlayableId.takeIf { it.isNotBlank() } ?: return false
        if (audioTrackRetryUsed) return false
        audioTrackRetryUsed = true
        Log.i(
            "PlayerViewModel",
            "Audio track init failed; retrying direct play without forced AudioStreamIndex at $resumePositionMs"
        )
        activeAudioStreamIndex = null
        loadStreamUrl(
            itemId = id,
            preferredMediaSourceId = activeMediaSourceId.takeIf { it.isNotBlank() },
            reuseSessionId = true,
            resumePositionMs = resumePositionMs
        )
        return true
    }

    fun updateActiveSubtitleStreamIndex(index: Int?) {
        activeSubtitleStreamIndex = index
    }

    /** Item actual para publicar en la fila "Continuar viendo" (Watch Next) del launcher. */
    @Volatile
    private var nowPlaying: MediaItem? = null

    // Perfil de dispositivo adaptativo y soporte 4K HEVC delegados al builder universal
    private val cachedDeviceProfile: JellyfinDeviceProfile
        get() = tv.medusa.app.data.remote.jellyfin.JellyfinDeviceProfileBuilder.createDeviceProfile(
            appContext,
            userPreferencesRepository.audioPassthroughMode.value
        )
    private val cachedDevice4kHevc: Boolean
        get() = JellyfinDeviceProfileBuilder.supportsDevice4kHevc()
    private val cachedDeviceDolbyVision: Boolean
        get() = JellyfinDeviceProfileBuilder.supportsDeviceDolbyVision()

    // ─── Skip markers ──────────────────────────────────────────────────
    // Cada campo de SkipMarker viene directamente del plugin/API, sin valores inventados.
    /** Marcador de intro. Campos: showAt=ShowSkipPromptAt, hideAt=HideSkipPromptAt, skipTo=IntroEnd */
    private val _introMarker = MutableStateFlow<SkipMarker?>(null)
    val introMarker: StateFlow<SkipMarker?> = _introMarker.asStateFlow()

    /** Marcador de outro/créditos. Campos: showAt=StartTicks, hideAt=EndTicks, skipTo=EndTicks */
    private val _creditsMarker = MutableStateFlow<SkipMarker?>(null)
    val creditsMarker: StateFlow<SkipMarker?> = _creditsMarker.asStateFlow()

    /** TheIntroDB / MediaSegments: resumen del episodio anterior. */
    private val _recapMarker = MutableStateFlow<SkipMarker?>(null)
    val recapMarker: StateFlow<SkipMarker?> = _recapMarker.asStateFlow()

    /** TheIntroDB / MediaSegments: avance del siguiente episodio. */
    private val _previewMarker = MutableStateFlow<SkipMarker?>(null)
    val previewMarker: StateFlow<SkipMarker?> = _previewMarker.asStateFlow()

    // ─── Next episode / media info & recommended list ────────────────────
    private val _nextEpisode = MutableStateFlow<NextEpisodeInfo?>(null)
    val nextEpisode: StateFlow<NextEpisodeInfo?> = _nextEpisode.asStateFlow()

    private val _recommendedList = MutableStateFlow<List<NextEpisodeInfo>>(emptyList())
    val recommendedList: StateFlow<List<NextEpisodeInfo>> = _recommendedList.asStateFlow()

    // ─── Pause overlay person X-Ray inspection ───────────────────────────
    private val _selectedPausePerson = MutableStateFlow<PersonDetail?>(null)
    val selectedPausePerson: StateFlow<PersonDetail?> = _selectedPausePerson.asStateFlow()

    private val _isLoadingPausePerson = MutableStateFlow(false)
    val isLoadingPausePerson: StateFlow<Boolean> = _isLoadingPausePerson.asStateFlow()

    private var pausePersonJob: Job? = null

    fun inspectPausePerson(person: PersonSummary) {
        pausePersonJob?.cancel()
        _isLoadingPausePerson.value = true
        _selectedPausePerson.value = null
        personRepository.rememberHint(person)
        pausePersonJob = viewModelScope.launch {
            val detail = runCatching { personRepository.getPersonDetail(person.id) }.getOrNull()
            if (_isLoadingPausePerson.value) {
                _selectedPausePerson.value = detail ?: PersonDetail(summary = person)
                _isLoadingPausePerson.value = false
            }
        }
    }

    fun clearPausePerson() {
        pausePersonJob?.cancel()
        _isLoadingPausePerson.value = false
        _selectedPausePerson.value = null
    }

    /**
     * Si el decodificador de vídeo falla y existen otras versiones sin intentar (p. ej. 1080p
     * frente a 4K/Dolby Vision), cambia de versión manteniendo la sesión y posición actual.
     */
    fun tryFallbackToCompatibleVersion(resumePositionMs: Long = 0L): Boolean {
        if (sessionFinished) return false
        val stream = _streamInfo.value ?: return false
        if (currentPlayableId.isBlank() || stream.availableVersions.size <= 1) return false

        val snapshot = synchronized(attemptedMediaSourceIds) { attemptedMediaSourceIds.toSet() }
        val fallback = JellyfinPlaybackSourceResolver.selectFallbackMediaSource(
            availableVersions = stream.availableVersions,
            attemptedIds = snapshot,
            supports4K = cachedDevice4kHevc,
            supportsDolbyVision = cachedDeviceDolbyVision
        ) ?: return false

        synchronized(attemptedMediaSourceIds) {
            attemptedMediaSourceIds.add(fallback.id)
        }
        Log.w(
            "PlayerViewModel",
            "Video decoder fallback: switching from mediaSource=$activeMediaSourceId to ${fallback.id} (${fallback.name})"
        )
        loadStreamUrl(
            itemId = currentPlayableId,
            preferredMediaSourceId = fallback.id,
            reuseSessionId = true,
            resumePositionMs = resumePositionMs,
            isAutoResume = true
        )
        return true
    }

    fun selectVersion(mediaSourceId: String) {
        if (currentPlayableId.isBlank()) return
        if (manualVersionSelectionPending && activeMediaSourceId == mediaSourceId) return
        // Una elección manual invalida el estado de la versión anterior: si no limpiamos la
        // generación, el watcher interpretaría el stream_ready viejo como si ya sirviera a la
        // versión recién elegida y el overlay desaparecería antes de prepararla.
        manualVersionSelectionPending = true
        onDemandStreamGeneration = null
        onDemandRecoveryAttempts = 0
        loadStreamUrl(currentPlayableId, preferredMediaSourceId = mediaSourceId, reuseSessionId = true)
    }

    /**
     * Idioma de audio preferido del usuario según Jellyfin. Si el servidor no lo expone, se
     * envía una lista vacía en lugar de inventar una preferencia.
     */
    private suspend fun preferredAudioLanguages(
        api: JellyfinApiService,
        authHeader: String,
        userId: String
    ): List<String> {
        cachedPreferredAudio?.let { return it }
        if (authHeader.isBlank() || userId.isBlank()) return emptyList()
        val language = runCatching {
            api.getUserConfiguration(authHeader = authHeader, userId = userId).effectiveAudioLanguage
        }.getOrNull()
        val result = language?.let { listOf(it) } ?: emptyList()
        cachedPreferredAudio = result
        return result
    }

    fun loadStreamUrl(
        itemId: String,
        preferredMediaSourceId: String? = null,
        reuseSessionId: Boolean = false,
        resumePositionMs: Long? = null,
        isAutoResume: Boolean = false
    ) {
        loadStreamJob?.cancel()
        loadStreamJob = viewModelScope.launch {
            Log.i("PlayerViewModel", "loadStreamUrl START for itemId=$itemId preferredMediaSourceId=$preferredMediaSourceId reuseSessionId=$reuseSessionId")
            val isManualVersionChange = manualVersionSelectionPending && !preferredMediaSourceId.isNullOrBlank()
            manualVersionSelectionPending = false
            if (isManualVersionChange) {
                onDemandStreamGeneration = null
                onDemandRecoveryAttempts = 0
            }
            if (!reuseSessionId || activePlaySessionId.isBlank()) {
                activePlaySessionId = java.util.UUID.randomUUID().toString().replace("-", "")
            }
            // En una reproducción nueva no arrastramos la pista de audio del ítem anterior.
            // Al cambiar de versión (reuseSessionId=true) se conserva la pista elegida.
            if (!reuseSessionId) {
                audioTrackRetryUsed = false
                activeAudioStreamIndex = null
                activeSubtitleStreamIndex = null
                activeMediaSourceId = ""
                synchronized(attemptedMediaSourceIds) { attemptedMediaSourceIds.clear() }
                onDemandStreamGeneration = null
                onDemandRecoveryAttempts = 0
            }
            generationJob?.cancel()
            generationJob = null
            segmentRefreshJob?.cancel()
            segmentRefreshJob = null
            introAndNextJob?.cancel()
            introAndNextJob = null
            isCurrentItemOnDemand = false
            hasCatalogLease = false
            medusaLeaseSupported = false
            segmentScanTriggeredForItemId = null
            segmentScanTriggeredSuccessfully = false
            activeOnDemandReleaseId = null
            // Nueva carga de reproducción: la sesión anterior ya no está activa.
            sessionFinished = false
            hasReportedStart = false
            audioFallbackAttempts = 0
            fullTranscodeAttempts = 0
            retryInFlight = false
            onDemandRecoveryInFlight = false
            _fatalPlaybackError.value = null
            _streamInfo.value = null
            _torrentOverlayState.value = null
            _earlyResumePromptMs.value = null
            if (!reuseSessionId && !isManualVersionChange) {
                earlyResumeDecisionStartMs = null
            }
            torrentZeroProgressStartMs = null
            _introMarker.value = null
            _creditsMarker.value = null
            _recapMarker.value = null
            _previewMarker.value = null
            _nextEpisode.value = null
            clearPausePerson()
            val prefs = userPreferencesRepository.userPreferencesFlow.first()
            val baseUrl = prefs.jellyfinServerUrl
            val token = prefs.jellyfinAccessToken
            val userId = prefs.jellyfinUserId

            if (jellyfinBaseUrl != baseUrl) {
                medusaSegmentScanSupported = null
            }
            jellyfinBaseUrl = baseUrl
            jellyfinAuthHeader = buildJellyfinAuthHeader(token = token)

            val entity = database.jellyfinDao().getItemById(itemId)
            val entityTicks = entity?.playbackPositionTicks ?: 0L
            val isContainerItem = isContainerMediaType(entity?.type)
            val entityStartMs = entityTicks / 10_000L
            if (
                resumePositionMs == null &&
                !isAutoResume &&
                !isManualVersionChange &&
                !isContainerItem &&
                entityStartMs >= 10_000L
            ) {
                // Mostrar "Reanudar / Empezar" al instante mientras el resto carga en paralelo.
                _earlyResumePromptMs.value = entityStartMs
            }

            val api = NetworkClientFactory.createJellyfinService(baseUrl, JellyfinApiService::class.java)
            val initialTarget = resolveInitialPlayableTarget(
                api = api,
                authHeader = jellyfinAuthHeader,
                userId = userId,
                itemId = itemId,
                entity = entity
            )
            var playableId = initialTarget.first
            var resolvedStartTicks = initialTarget.second

            currentPlayableId = playableId
            // Metadatos para Watch Next (título/póster). Si el ítem no está en Room, se omite.
            nowPlaying = entity?.toOptimizedMediaItem(baseUrl, token, MediaSource.JELLYFIN)

            var effectiveToken = token
            var effectiveUserId = userId
            var effectiveAuthHeader = jellyfinAuthHeader

            // PlaySessionId único y persistente: si renegociamos o cambiamos versión, mantenemos la sesión.
            val androidTvProfile = withContext(Dispatchers.Default) { cachedDeviceProfile }

            // Registrar capacidades en segundo plano sin bloquear el arranque ni el diálogo de reanudación.
            val capsAuthHeader = effectiveAuthHeader
            viewModelScope.launch {
                runCatching {
                    val caps = tv.medusa.app.data.remote.jellyfin.JellyfinDeviceProfileBuilder.createDefaultCapabilities(
                        appContext,
                        userPreferencesRepository.audioPassthroughMode.value
                    )
                    api.postCapabilities(authHeader = capsAuthHeader, capabilities = caps)
                    Log.i("PlayerViewModel", "Session capabilities registered with Jellyfin")
                }
            }

            var pbRequest = JellyfinPlaybackInfoRequest(
                userId = effectiveUserId,
                playSessionId = activePlaySessionId,
                startTimeTicks = resolvedStartTicks,
                enableDirectPlay = true,
                enableDirectStream = true,
                // Modo todoterreno: nunca pedimos HLS a Jellyfin. Si el
                // dispositivo no puede con un codec, se elige otra versión
                // o se cae al reproductor, pero el N150 no transcodifica.
                enableTranscoding = false,
                allowVideoStreamCopy = true,
                allowAudioStreamCopy = true,
                enableSubtitleExtraction = false,
                maxStreamingBitrate = 120_000_000L,
                audioStreamIndex = activeAudioStreamIndex,
                deviceProfile = androidTvProfile
            )

            // Lanzar idioma preferido e ItemDetail en paralelo para recortar un round-trip HTTP.
            val (preferredAudio, itemDetailResult) = coroutineScope {
                val prefAudioDeferred = async { preferredAudioLanguages(api, jellyfinAuthHeader, userId) }
                val detailDeferred = async {
                    runCatching { api.getItemDetail(authHeader = effectiveAuthHeader, userId = effectiveUserId, itemId = playableId) }
                }
                prefAudioDeferred.await() to detailDeferred.await()
            }

            activeDeviceCapabilitiesJson = withContext(Dispatchers.Default) {
                JellyfinDeviceProfileBuilder.createDeviceCapabilities(
                    context = appContext,
                    audioPassthroughMode = userPreferencesRepository.audioPassthroughMode.value,
                    preferredAudio = preferredAudio
                ).toQueryJson()
            }

            val is401 = (itemDetailResult.exceptionOrNull() as? retrofit2.HttpException)?.code() == 401 ||
                    (itemDetailResult.isFailure && prefs.jellyfinPassword.isNotBlank())

            var effectiveItemDetailResult = itemDetailResult
            if (is401 && prefs.jellyfinUsername.isNotBlank() && prefs.jellyfinPassword.isNotBlank()) {
                Log.i("PlayerViewModel", "ItemDetail token 401 challenged/revoked. Re-authenticating with Jellyfin credentials...")
                try {
                    val authResp = api.authenticateByName(
                        authHeader = buildJellyfinAuthHeader(token = ""),
                        request = JellyfinAuthRequest(
                            username = prefs.jellyfinUsername,
                            pw = prefs.jellyfinPassword
                        )
                    )
                    effectiveToken = authResp.effectiveToken
                    effectiveUserId = authResp.effectiveUser.effectiveId
                    effectiveAuthHeader = buildJellyfinAuthHeader(token = effectiveToken)
                    jellyfinAuthHeader = effectiveAuthHeader
                    userPreferencesRepository.updateJellyfinConfig(
                        serverUrl = baseUrl,
                        userId = effectiveUserId,
                        accessToken = effectiveToken,
                        username = prefs.jellyfinUsername,
                        password = prefs.jellyfinPassword
                    )
                    effectiveItemDetailResult = runCatching {
                        api.getItemDetail(authHeader = effectiveAuthHeader, userId = effectiveUserId, itemId = playableId)
                    }
                    Log.i("PlayerViewModel", "Re-authentication succeeded! New token saved: ${effectiveToken.take(6)}...")
                } catch (e: Exception) {
                    Log.w("PlayerViewModel", "Re-authentication attempt failed: ${e.message}")
                }
            }

            val detailTarget = ensurePlayableDetail(
                api = api,
                authHeader = effectiveAuthHeader,
                userId = effectiveUserId,
                playableId = playableId,
                startTicks = resolvedStartTicks,
                itemDto = effectiveItemDetailResult.getOrNull()
            )
            playableId = detailTarget.playableId
            resolvedStartTicks = detailTarget.startTicks
            currentPlayableId = playableId
            pbRequest = pbRequest.copy(startTimeTicks = resolvedStartTicks)
            val itemDto = detailTarget.itemDto

            val isStrm = (itemDto?.mediaSources?.any { JellyfinPlaybackSourceResolver.isStrm(it) } == true)

            // Detección y preparación de torrent de Catálogo ANTES de solicitar PlaybackInfo.
            // Si el torrent está frío (stream_ready=false), solicitar PlaybackInfo a Jellyfin bloquearía
            // su motor de análisis multimedia (ffprobe) congelando la petición durante 120s.
            var negotiatedMediaSourceId: String? = null
            if (isStrm) {
                val backdropUrl = nowPlaying?.backdropUrl ?: entity?.backdropImageTag?.let { tag ->
                    tv.medusa.app.util.JellyfinImageUtils.getBackdropUrl(baseUrl, playableId, tag, token = effectiveToken)
                }
                currentPlayableTitle = itemDto?.name ?: entity?.title ?: ""
                currentPlayableBackdropUrl = backdropUrl
                val allSources = itemDto?.mediaSources ?: emptyList()
                val supports4KForPrep = withContext(Dispatchers.Default) { cachedDevice4kHevc }
                val supportsDvForPrep = withContext(Dispatchers.Default) { cachedDeviceDolbyVision }
                val chosenMsForPrep = JellyfinPlaybackSourceResolver.selectPreferredMediaSource(
                    mediaSources = allSources,
                    preferredMediaSourceId = preferredMediaSourceId,
                    supports4K = supports4KForPrep,
                    supportsDolbyVision = supportsDvForPrep
                )
                val manualMediaSourceId = preferredMediaSourceId.takeUnless { it.isNullOrBlank() }
                val releaseIdFromPath = MedusaVersionNegotiation.releaseFromPath(chosenMsForPrep?.path)
                    .takeIf { manualMediaSourceId != null }
                val isMultiVersionStrm = manualMediaSourceId == null &&
                    releaseIdFromPath == null &&
                    chosenMsForPrep?.path?.contains("/play?") == true
                val (isReady, addonRecommendedMsId) = handleOnDemandPreparation(
                    api = api,
                    effectiveAuthHeader = effectiveAuthHeader,
                    playableId = playableId,
                    title = itemDto?.name ?: entity?.title ?: "",
                    backdropUrl = backdropUrl,
                    releaseId = releaseIdFromPath,
                    availableVersions = allSources,
                    currentMediaSourceId = chosenMsForPrep?.id,
                    allowVersionNegotiation = manualMediaSourceId == null,
                    supports4K = supports4KForPrep,
                    supportsDolbyVision = supportsDvForPrep,
                    resumePositionMs = resumePositionMs,
                    device = activeDeviceCapabilitiesJson,
                    isManualVersionChange = isManualVersionChange,
                    manualMediaSourceId = manualMediaSourceId,
                    manualMediaSourcePath = chosenMsForPrep?.path,
                    isMultiVersionStrm = isMultiVersionStrm
                )
                if (!isReady) {
                    Log.i("PlayerViewModel", "Medusa preparation halted or cancelled for $playableId")
                    return@launch
                }
                negotiatedMediaSourceId = addonRecommendedMsId
            }

            val effectivePreferredMediaSourceId = preferredMediaSourceId ?: negotiatedMediaSourceId

            val hasFallbackSources = itemDto?.mediaSources?.isNotEmpty() == true
            val initialPlaybackFetch = fetchPlaybackInfoBounded(
                api = api,
                authHeader = effectiveAuthHeader,
                itemId = playableId,
                userId = effectiveUserId,
                startTimeTicks = resolvedStartTicks,
                enableDirectPlay = true,
                enableDirectStream = true,
                enableTranscoding = false,
                request = pbRequest,
                hasFallbackSources = hasFallbackSources
            )
            var playbackInfoResult = initialPlaybackFetch.result
            val playbackInfoTimedOut = initialPlaybackFetch.timedOut

            val isPb401 = !playbackInfoTimedOut && (
                (playbackInfoResult.exceptionOrNull() as? retrofit2.HttpException)?.code() == 401 ||
                    (playbackInfoResult.isFailure && prefs.jellyfinPassword.isNotBlank())
                )

            if (isPb401 && prefs.jellyfinUsername.isNotBlank() && prefs.jellyfinPassword.isNotBlank()) {
                Log.i("PlayerViewModel", "Playback token 401 challenged/revoked. Re-authenticating with Jellyfin credentials...")
                try {
                    val authResp = api.authenticateByName(
                        authHeader = buildJellyfinAuthHeader(token = ""),
                        request = JellyfinAuthRequest(
                            username = prefs.jellyfinUsername,
                            pw = prefs.jellyfinPassword
                        )
                    )
                    effectiveToken = authResp.effectiveToken
                    effectiveUserId = authResp.effectiveUser.effectiveId
                    effectiveAuthHeader = buildJellyfinAuthHeader(token = effectiveToken)
                    jellyfinAuthHeader = effectiveAuthHeader
                    userPreferencesRepository.updateJellyfinConfig(
                        serverUrl = baseUrl,
                        userId = effectiveUserId,
                        accessToken = effectiveToken,
                        username = prefs.jellyfinUsername,
                        password = prefs.jellyfinPassword
                    )
                    val updatedPbRequest = pbRequest.copy(userId = effectiveUserId)
                    playbackInfoResult = runCatching {
                        api.getPlaybackInfo(authHeader = effectiveAuthHeader, itemId = playableId, userId = effectiveUserId, request = updatedPbRequest)
                    }
                    Log.i("PlayerViewModel", "Re-authentication succeeded! New token saved: ${effectiveToken.take(6)}...")
                } catch (e: Exception) {
                    Log.w("PlayerViewModel", "Re-authentication attempt failed: ${e.message}")
                }
            }

            var playbackInfo = playbackInfoResult.getOrNull()

            // Si Jellyfin devolvió un PlaySessionId, usarlo; de lo contrario mantenemos el UUID generado
            playbackInfo?.playSessionId?.takeIf { it.isNotBlank() }?.let { serverSessionId ->
                activePlaySessionId = serverSessionId
            }

            var mediaSources = playbackInfo?.mediaSources?.ifEmpty { null } ?: itemDto?.mediaSources
            // El .strm multiversión (sin release=) es siempre la primera
            // opción en la UI y la elegida por defecto; las variantes van
            // detrás y solo se usan si el usuario las elige.
            mediaSources = mediaSources?.let {
                JellyfinPlaybackSourceResolver.orderVersionsForUi(it)
            }

            val supports4K = withContext(Dispatchers.Default) { cachedDevice4kHevc }
            val supportsDolbyVision = withContext(Dispatchers.Default) { cachedDeviceDolbyVision }
            Log.i("PlayerViewModel", "Device capabilities: 4K HEVC=$supports4K, DolbyVision=$supportsDolbyVision")

            var chosenMediaSource = JellyfinPlaybackSourceResolver.selectPreferredMediaSource(
                mediaSources = mediaSources,
                preferredMediaSourceId = effectivePreferredMediaSourceId,
                supports4K = supports4K,
                supportsDolbyVision = supportsDolbyVision
            )

            // Selección inteligente de pista de audio:
            // Si la pista por defecto no está soportada (ej. DTS-HD en una TV sin soporte HDMI) y existe una
            // pista compatible (ej. AC3 o AAC), forzamos dicha pista y re-negociamos PlaybackInfo para
            // habilitar DirectPlay/DirectStream en lugar de forzar transcodificación completa.
            chosenMediaSource?.let { ms ->
                val audioStreams = ms.mediaStreams.filter { it.type.equals("Audio", ignoreCase = true) }
                val defaultOrFirst = audioStreams.firstOrNull { it.isDefault } ?: audioStreams.firstOrNull()
                val isDefaultSupported = defaultOrFirst != null &&
                        tv.medusa.app.data.remote.jellyfin.JellyfinDeviceProfileBuilder.isAudioCodecSupported(defaultOrFirst.codec, androidTvProfile)
                val compatibleStream = if (isDefaultSupported) {
                    defaultOrFirst
                } else {
                    audioStreams.firstOrNull {
                        tv.medusa.app.data.remote.jellyfin.JellyfinDeviceProfileBuilder.isAudioCodecSupported(it.codec, androidTvProfile)
                    } ?: defaultOrFirst
                }
                activeAudioStreamIndex = compatibleStream?.index

                if (!playbackInfoTimedOut && compatibleStream != null && compatibleStream != defaultOrFirst && !ms.supportsDirectPlay) {
                    runCatching {
                        Log.i("PlayerViewModel", "Default audio (${defaultOrFirst?.codec}) not supported. Requesting PlaybackInfo with compatible audio track ${compatibleStream.index} (${compatibleStream.codec})")
                        val audioPbReq = pbRequest.copy(
                            audioStreamIndex = compatibleStream.index,
                            mediaSourceId = ms.id
                        )
                        val renegotiatedPb = api.getPlaybackInfo(
                            authHeader = effectiveAuthHeader,
                            itemId = playableId,
                            userId = effectiveUserId,
                            audioStreamIndex = compatibleStream.index,
                            mediaSourceId = ms.id,
                            request = audioPbReq
                        )
                        val renegotiatedMs = renegotiatedPb.mediaSources.firstOrNull { it.id == ms.id } ?: renegotiatedPb.mediaSources.firstOrNull()
                        if (renegotiatedMs != null) {
                            chosenMediaSource = renegotiatedMs
                            renegotiatedPb.playSessionId?.takeIf { it.isNotBlank() }?.let { activePlaySessionId = it }
                            Log.i("PlayerViewModel", "Renegotiated PlayMethod: supportsDirectPlay=${renegotiatedMs.supportsDirectPlay} supportsDirectStream=${renegotiatedMs.supportsDirectStream}")
                        }
                    }
                }
            }

            val candidateUrls = mutableListOf<String>()
            val subtitles = mutableListOf<SubtitleTrackInfo>()
            val audioTracks = mutableListOf<AudioTrackInfo>()

            chosenMediaSource?.let { mediaSource ->
                val mediaSourceId = mediaSource.id
                val container = mediaSource.container?.lowercase()?.trim() ?: "mkv"
                activeMediaSourceId = mediaSourceId
                if (mediaSourceId.isNotBlank()) {
                    synchronized(attemptedMediaSourceIds) { attemptedMediaSourceIds.add(mediaSourceId) }
                }
                activePlayMethod = when {
                    mediaSource.supportsDirectPlay -> "DirectPlay"
                    mediaSource.supportsDirectStream -> "DirectStream"
                    else -> "Transcode"
                }

                val isStrmMediaSource = JellyfinPlaybackSourceResolver.isStrm(mediaSource)
                Log.i("PlayerViewModel", "Chosen MediaSource: id=$mediaSourceId container=$container isStrm=$isStrmMediaSource PlayMethod=$activePlayMethod playSessionId=$activePlaySessionId")

                candidateUrls += JellyfinPlaybackSourceResolver.buildCandidates(
                    baseUrl = baseUrl,
                    playableId = playableId,
                    token = effectiveToken,
                    playSessionId = activePlaySessionId,
                    audioStreamIndex = activeAudioStreamIndex,
                    mediaSource = mediaSource,
                    alternativeMediaSources = mediaSources ?: emptyList(),
                    // Modo todoterreno: nunca añadimos TranscodingUrl en el
                    // arranque normal. Solo el escape manual la usa.
                    allowServerTranscode = false
                )

                if (candidateUrls.isEmpty()) {
                    Log.e("PlayerViewModel", "No playable URL from Jellyfin for itemId=$playableId source=$mediaSourceId")
                    failFatalPlayback()
                    return@launch
                }

                // Parse Subtitles & Audio streams
                for (stream in mediaSource.mediaStreams) {
                    if (stream.type.equals("Subtitle", ignoreCase = true)) {
                        val subUrl = JellyfinPlaybackSourceResolver.buildSubtitleUrl(
                            baseUrl = baseUrl,
                            playableId = playableId,
                            mediaSourceId = mediaSourceId,
                            stream = stream,
                            token = effectiveToken
                        )
                        subtitles.add(
                            SubtitleTrackInfo(
                                url = subUrl,
                                language = stream.language ?: "es",
                                title = stream.displayTitle ?: stream.language ?: appContext.getString(R.string.player_subtitle_default),
                                codec = stream.codec ?: "srt",
                                isDefault = stream.isDefault || stream.isForced,
                                index = stream.index
                            )
                        )
                    } else if (stream.type.equals("Audio", ignoreCase = true)) {
                        audioTracks.add(
                            AudioTrackInfo(
                                index = stream.index,
                                language = stream.language ?: "und",
                                title = stream.displayTitle ?: stream.language ?: appContext.getString(R.string.player_audio_track_default, stream.index),
                                codec = stream.codec ?: "aac",
                                isDefault = (stream.index == activeAudioStreamIndex),
                                channels = stream.channels,
                                channelLayout = stream.channelLayout
                            )
                        )
                    }
                }
            }

            if (candidateUrls.isEmpty()) {
                Log.e("PlayerViewModel", "No playable URL from Jellyfin for itemId=$playableId")
                failFatalPlayback()
                return@launch
            }

            val finalCandidates = applyLanFallback(
                candidates = candidateUrls,
                baseUrl = baseUrl,
                lanUrl = prefs.jellyfinLanServerUrl
            )
            val primaryStreamUrl = finalCandidates.first()

            val rawTicks = itemDto?.userData?.playbackPositionTicks ?: entity?.playbackPositionTicks ?: 0L
            val startPositionMs = (resumePositionMs ?: (rawTicks / 10_000L)).coerceAtLeast(0L)

            val durationTicks = itemDto?.runTimeTicks?.takeIf { it > 0 }
                ?: chosenMediaSource?.runTimeTicks?.takeIf { it > 0 }
                ?: mediaSources?.firstNotNullOfOrNull { it.runTimeTicks?.takeIf { t -> t > 0 } }
                ?: 0L
            val durationMs = (durationTicks / 10_000L).coerceAtLeast(0L)

            val sanitizedPrimary = JellyfinDeviceProfileBuilder.sanitizeUrlForLog(primaryStreamUrl)
            val sanitizedCandidates = finalCandidates.map { JellyfinDeviceProfileBuilder.sanitizeUrlForLog(it) }
            Log.i("PlayerViewModel", "Resolved ${finalCandidates.size} candidate URLs for $playableId. Primary: $sanitizedPrimary, durationMs=$durationMs")
            Log.i("PlayerViewModel", "Candidate URLs: $sanitizedCandidates")

            val seriesId = itemDto?.seriesId ?: entity?.seriesId
            isCurrentItemOnDemand = isEffectiveOnDemand(hasCatalogLease, chosenMediaSource?.protocol)

            val resolvedCast = itemDto?.people
                ?.asSequence()
                ?.filter { person ->
                    val name = person.name?.trim().orEmpty()
                    name.isNotBlank() && person.id.isNotBlank()
                }
                ?.sortedBy { person ->
                    when (person.type?.lowercase()) {
                        "actor" -> 0
                        "director" -> 1
                        "writer" -> 2
                        "gueststar" -> 3
                        else -> 4
                    }
                }
                ?.take(12)
                ?.map { person ->
                    PersonSummary(
                        id = buildCanonicalPersonId(tmdbId = null, jellyfinId = person.id),
                        jellyfinId = person.id,
                        name = person.name!!.trim(),
                        role = person.role?.trim()?.takeIf { it.isNotBlank() },
                        department = person.type,
                        profileUrl = JellyfinImageUtils.getPosterUrl(
                            baseUrl = baseUrl,
                            itemId = person.id,
                            imageTag = person.primaryImageTag,
                            token = effectiveToken,
                            width = 240,
                            height = 360
                        )
                    )
                }
                ?.toList()
                .orEmpty()

            val logoTargetId = seriesId ?: playableId
            val resolvedLogoUrl = nowPlaying?.logoUrl ?: JellyfinImageUtils.getLogoUrl(
                baseUrl = baseUrl,
                itemId = logoTargetId,
                token = effectiveToken
            )

            val resolvedChapters = PlayerChapters.fromJellyfin(
                chapters = itemDto?.chapters,
                durationMs = durationMs,
                baseUrl = baseUrl,
                itemId = playableId,
                token = effectiveToken
            )

            val decidedStartMs = earlyResumeDecisionStartMs
            val finalStartPositionMs = decidedStartMs ?: startPositionMs
            val finalIsAutoResume = decidedStartMs != null || isAutoResume

            _streamInfo.value = PlayerStreamInfo(
                playableId = playableId,
                primaryStreamUrl = primaryStreamUrl,
                candidateUrls = finalCandidates,
                subtitles = subtitles,
                audioTracks = audioTracks,
                title = itemDto?.name ?: entity?.title ?: "",
                startPositionMs = finalStartPositionMs,
                durationMs = durationMs,
                token = effectiveToken,
                authHeader = effectiveAuthHeader,
                availableVersions = mediaSources ?: emptyList(),
                currentVersionName = chosenMediaSource?.name ?: "",
                seriesId = seriesId,
                playSessionId = activePlaySessionId,
                mediaSourceId = activeMediaSourceId,
                isStrm = chosenMediaSource?.let { JellyfinPlaybackSourceResolver.isStrm(it) } ?: false,
                isOnDemand = isCurrentItemOnDemand,
                reloadNonce = ++streamReloadNonce,
                isAutoResume = finalIsAutoResume,
                seasonNumber = itemDto?.parentIndexNumber,
                episodeNumber = itemDto?.indexNumber,
                seriesTitle = itemDto?.seriesName ?: nowPlaying?.seriesName,
                year = itemDto?.productionYear ?: nowPlaying?.year,
                overview = itemDto?.overview?.takeIf { it.isNotBlank() } ?: nowPlaying?.overview,
                logoUrl = resolvedLogoUrl,
                cast = resolvedCast,
                chapters = resolvedChapters
            )

            if (resolvedCast.isEmpty()) {
                val targetCreditsEntity = entity ?: seriesId?.let { database.jellyfinDao().getItemById(it) }
                if (targetCreditsEntity != null) {
                    viewModelScope.launch {
                        val fallbackCast = runCatching { personRepository.getCreditsForItem(targetCreditsEntity) }
                            .getOrDefault(emptyList())
                            .take(12)
                        if (fallbackCast.isNotEmpty() && currentPlayableId == playableId && !sessionFinished) {
                            _streamInfo.value = _streamInfo.value?.copy(cast = fallbackCast)
                        }
                    }
                }
            }
            if (hasCatalogLease) {
                startOnDemandGenerationWatch(
                    playableId = playableId,
                    releaseId = activeOnDemandReleaseId,
                    watchGeneration = isCurrentItemOnDemand
                )
            }
        }
    }

    /**
     * Fallback dinámico de transcodificación en tiempo de ejecución.
     * Si ExoPlayer falla por códec de audio o vídeo no soportado localmente por la TV,
     * renegocia con Jellyfin forzando transcode en el servidor manteniendo el mismo PlaySessionId.
     */
    /**
     * Cambio manual de pista de audio. Renegocia PlaybackInfo con el MediaStream.Index de
     * Jellyfin, mantiene el mismo PlaySessionId y reanuda en la posición actual.
     */
    fun selectAudioStream(streamIndex: Int, resumePositionMs: Long) {
        if (streamIndex <= 0) return
        activeAudioStreamIndex = streamIndex
        retryWithTranscoding(
            forceAudioTranscodeOnly = false,
            forceFullTranscode = false,
            resumePositionMs = resumePositionMs,
            consumeRetryBudget = false
        )
    }

    fun retryWithTranscoding(
        forceAudioTranscodeOnly: Boolean = false,
        forceFullTranscode: Boolean = false,
        resumePositionMs: Long = 0L,
        consumeRetryBudget: Boolean = true
    ) {
        if (sessionFinished || currentPlayableId.isBlank() || jellyfinBaseUrl.isBlank()) return
        if (retryInFlight) return
        val targetPlayableId = currentPlayableId
        if (consumeRetryBudget) {
            if (forceFullTranscode) {
                if (fullTranscodeAttempts >= 1) {
                    Log.e("PlayerViewModel", "Retry budget exhausted: full transcode already attempted")
                    failFatalPlayback()
                    return
                }
                fullTranscodeAttempts++
            } else {
                if (audioFallbackAttempts >= 1) {
                    Log.e("PlayerViewModel", "Retry budget exhausted: audio fallback already attempted")
                    failFatalPlayback()
                    return
                }
                audioFallbackAttempts++
            }
        }
        retryInFlight = true
        _fatalPlaybackError.value = null
        viewModelScope.launch {
            try {
            Log.i("PlayerViewModel", "retryWithTranscoding START: forceAudioOnly=$forceAudioTranscodeOnly forceFull=$forceFullTranscode resumePosMs=$resumePositionMs session=$activePlaySessionId")
            val prefs = userPreferencesRepository.userPreferencesFlow.first()
            val baseUrl = jellyfinBaseUrl
            val token = prefs.jellyfinAccessToken
            val userId = prefs.jellyfinUserId
            val api = NetworkClientFactory.createJellyfinService(baseUrl, JellyfinApiService::class.java)

            val androidTvProfile = withContext(Dispatchers.Default) { cachedDeviceProfile }
            val resumeTicks = resumePositionMs * 10_000L

            val transcodeRequest = JellyfinPlaybackInfoRequest(
                userId = userId,
                playSessionId = activePlaySessionId,
                // Un fallo de decoder de audio reintenta siempre en el servidor:
                // DirectPlay/DirectStream desactivados y sin copiar el audio.
                enableDirectPlay = !forceFullTranscode && !forceAudioTranscodeOnly,
                enableDirectStream = !forceFullTranscode && !forceAudioTranscodeOnly,
                enableTranscoding = true,
                allowVideoStreamCopy = !forceFullTranscode,
                allowAudioStreamCopy = !(forceAudioTranscodeOnly || forceFullTranscode),
                enableSubtitleExtraction = false,
                maxStreamingBitrate = 120_000_000L,
                startTimeTicks = resumeTicks,
                audioStreamIndex = activeAudioStreamIndex,
                mediaSourceId = activeMediaSourceId.takeIf { it.isNotBlank() },
                deviceProfile = androidTvProfile
            )

            val pbResult = runCatching {
                api.getPlaybackInfo(
                    authHeader = jellyfinAuthHeader,
                    itemId = currentPlayableId,
                    userId = userId,
                    startTimeTicks = resumeTicks,
                    audioStreamIndex = activeAudioStreamIndex,
                    mediaSourceId = activeMediaSourceId.takeIf { it.isNotBlank() },
                    enableDirectPlay = !forceFullTranscode && !forceAudioTranscodeOnly,
                    enableDirectStream = !forceFullTranscode && !forceAudioTranscodeOnly,
                    enableTranscoding = true,
                    request = transcodeRequest
                )
            }

            val pb = pbResult.getOrNull()
            if (sessionFinished || currentPlayableId != targetPlayableId) {
                return@launch
            }
            if (pb == null) {
                Log.e("PlayerViewModel", "retryWithTranscoding failed to obtain PlaybackInfo: ${pbResult.exceptionOrNull()?.message}")
                failFatalPlayback()
                return@launch
            }

            pb.playSessionId?.takeIf { it.isNotBlank() }?.let { activePlaySessionId = it }

            val msList = pb.mediaSources
            val chosenMs = if (activeMediaSourceId.isNotBlank()) {
                msList.firstOrNull { it.id == activeMediaSourceId } ?: msList.firstOrNull()
            } else {
                msList.firstOrNull()
            }

            if (chosenMs == null) {
                Log.e("PlayerViewModel", "retryWithTranscoding: no MediaSource returned")
                failFatalPlayback()
                return@launch
            }

            val candidates: List<String> = if (forceFullTranscode || forceAudioTranscodeOnly) {
                JellyfinPlaybackSourceResolver.buildTranscodeOnlyCandidates(
                    baseUrl = baseUrl,
                    playableId = currentPlayableId,
                    token = token,
                    playSessionId = activePlaySessionId,
                    audioStreamIndex = activeAudioStreamIndex,
                    mediaSource = chosenMs
                )
            } else {
                JellyfinPlaybackSourceResolver.buildCandidates(
                    baseUrl = baseUrl,
                    playableId = currentPlayableId,
                    token = token,
                    playSessionId = activePlaySessionId,
                    audioStreamIndex = activeAudioStreamIndex,
                    mediaSource = chosenMs,
                    alternativeMediaSources = msList
                )
            }

            if (candidates.isEmpty()) {
                Log.w("PlayerViewModel", "retryWithTranscoding produced 0 candidates")
                failFatalPlayback()
                return@launch
            }

            val finalCandidates = applyLanFallback(
                candidates = candidates,
                baseUrl = baseUrl,
                lanUrl = prefs.jellyfinLanServerUrl
            )

            activePlayMethod = when {
                forceFullTranscode || forceAudioTranscodeOnly -> "Transcode"
                chosenMs.supportsDirectPlay -> "DirectPlay"
                chosenMs.supportsDirectStream -> "DirectStream"
                else -> "Transcode"
            }

            val isStrmSource = JellyfinPlaybackSourceResolver.isStrm(chosenMs)
            isCurrentItemOnDemand = isEffectiveOnDemand(hasCatalogLease, chosenMs.protocol)
            val currentStream = _streamInfo.value
            _streamInfo.value = currentStream?.copy(
                primaryStreamUrl = finalCandidates.first(),
                candidateUrls = finalCandidates,
                startPositionMs = resumePositionMs,
                playSessionId = activePlaySessionId,
                mediaSourceId = chosenMs.id,
                isStrm = isStrmSource,
                isOnDemand = isCurrentItemOnDemand,
                reloadNonce = ++streamReloadNonce,
                isAutoResume = true
            ) ?: PlayerStreamInfo(
                playableId = currentPlayableId,
                primaryStreamUrl = finalCandidates.first(),
                candidateUrls = finalCandidates,
                title = "",
                startPositionMs = resumePositionMs,
                durationMs = (chosenMs.runTimeTicks ?: 0L) / 10_000L,
                token = token,
                authHeader = jellyfinAuthHeader,
                availableVersions = msList,
                currentVersionName = chosenMs.name ?: "",
                playSessionId = activePlaySessionId,
                mediaSourceId = chosenMs.id,
                isStrm = isStrmSource,
                isOnDemand = isCurrentItemOnDemand,
                reloadNonce = ++streamReloadNonce,
                isAutoResume = true
            )
            hasReportedStart = false
            val sanitizedNew = JellyfinDeviceProfileBuilder.sanitizeUrlForLog(finalCandidates.first())
            val sanitizedRetryCandidates = finalCandidates.map { JellyfinDeviceProfileBuilder.sanitizeUrlForLog(it) }
            Log.i("PlayerViewModel", "retryWithTranscoding resolved ${finalCandidates.size} URLs, primary: $sanitizedNew")
            Log.i("PlayerViewModel", "retryWithTranscoding candidates: $sanitizedRetryCandidates")
            } finally {
                retryInFlight = false
            }
        }
    }

    /**
     * Si el usuario configuró una URL LAN distinta de la principal, se antepone esa variante
     * para cada candidato del mismo servidor. El resto de URLs (CDN, .strm público) se deja
     * intacto.
     */
    private fun applyLanFallback(
        candidates: List<String>,
        baseUrl: String,
        lanUrl: String
    ): List<String> {
        val cleanLan = lanUrl.trimEnd('/')
        val cleanBase = baseUrl.trimEnd('/')
        if (cleanLan.isBlank() || cleanLan == cleanBase) return candidates

        val result = linkedSetOf<String>()
        candidates.forEach { url ->
            if (url.startsWith(cleanBase)) {
                result += url.replaceFirst(cleanBase, cleanLan)
            }
            result += url
        }
        return result.toList()
    }

    fun failFatalPlayback() {
        if (_fatalPlaybackError.value == null) {
            _fatalPlaybackError.value = appContext.getString(R.string.player_cannot_play_file)
        }
    }

    /**
     * Reinicia el estado de error y el presupuesto de reintentos cuando el usuario pulsa
     * "Reintentar". Sin esto, el siguiente fallo volvía a ser fatal de inmediato porque el
     * contador seguía agotado y el Flow de error no emitía de nuevo.
     */
    fun clearPlaybackError() {
        _fatalPlaybackError.value = null
        audioFallbackAttempts = 0
        fullTranscodeAttempts = 0
        onDemandRecoveryAttempts = 0
        retryInFlight = false
        onDemandRecoveryInFlight = false
    }

    fun currentOnDemandRecoveryAttempts(): Int = onDemandRecoveryAttempts

    /**
     * Ante HTTP 503 o bloqueo inicial/rebuffer en TOD, consulta `/Medusa/Status/{itemId}`
     * antes de fallar o consumir presupuesto de audio: detecta cambios de generación,
     * vuelta a preparación (`stream_ready=false`) o reconecta sin tocar codecs.
     */
    fun tryRecoverOnDemandPlayback(
        resumePositionMs: Long,
        httpCode: Int = 0,
        isTimeoutOrSeekError: Boolean = false
    ): Boolean {
        if (currentPlayableId.isBlank() || jellyfinBaseUrl.isBlank() || onDemandRecoveryInFlight) {
            return false
        }
        if (onDemandRecoveryAttempts >= MAX_ON_DEMAND_RECOVERY_ATTEMPTS) {
            return false
        }
        onDemandRecoveryAttempts++
        onDemandRecoveryInFlight = true
        val targetItemId = currentPlayableId
        viewModelScope.launch {
            try {
                if (httpCode == 503 || isTimeoutOrSeekError) {
                    delay(1_500L)
                }
                if (currentPlayableId != targetItemId || sessionFinished || jellyfinBaseUrl.isBlank() || jellyfinAuthHeader.isBlank()) {
                    return@launch
                }
                val api = NetworkClientFactory.createJellyfinService(jellyfinBaseUrl, JellyfinApiService::class.java)
                val statusRes = runCatching {
                    api.getMedusaStatus(
                        authHeader = jellyfinAuthHeader,
                        itemId = targetItemId,
                        releaseId = activeOnDemandReleaseId,
                        device = activeDeviceCapabilitiesJson
                    )
                }.getOrNull()
                val status = if (statusRes?.isSuccessful == true) statusRes.body()?.status else null
                if (status != null) {
                    val gen = status.streamGeneration
                    if (gen != null && onDemandStreamGeneration != null && gen != onDemandStreamGeneration) {
                        onDemandRecoveryAttempts = 0
                        restartOnDemandPlayback(status, resumePositionMs = resumePositionMs)
                        return@launch
                    }
                    if (status.state.equals("ERROR", ignoreCase = true) ||
                        status.state.equals("UNAVAILABLE", ignoreCase = true)
                    ) {
                        generationJob?.cancel()
                        generationJob = null
                        val cachedVersions = _streamInfo.value?.availableVersions ?: emptyList()
                        _streamInfo.value = null
                        val isUnavail = status.state.equals("UNAVAILABLE", ignoreCase = true)
                        val errMsg = if (isUnavail) {
                            unavailableOverlayMessage(status.reason, null)
                        } else {
                            appContext.getString(R.string.torrent_prepare_failed)
                        }
                        applyTorrentOverlayError(
                            playableId = targetItemId,
                            title = currentPlayableTitle.ifBlank { nowPlaying?.title ?: "" },
                            backdropUrl = currentPlayableBackdropUrl ?: nowPlaying?.backdropUrl,
                            message = errMsg,
                            unavailable = isUnavail,
                            availableVersions = cachedVersions,
                            currentMediaSourceId = activeMediaSourceId.takeIf { it.isNotBlank() }
                        )
                        return@launch
                    }
                    if (!status.streamReady) {
                        loadStreamUrl(
                            itemId = targetItemId,
                            preferredMediaSourceId = activeMediaSourceId.takeIf { it.isNotBlank() },
                            reuseSessionId = true,
                            resumePositionMs = resumePositionMs,
                            isAutoResume = true
                        )
                        return@launch
                    }
                }
                retryWithTranscoding(
                    forceAudioTranscodeOnly = false,
                    forceFullTranscode = false,
                    resumePositionMs = resumePositionMs,
                    consumeRetryBudget = false
                )
            } finally {
                onDemandRecoveryInFlight = false
            }
        }
        return true
    }

    fun reportStart(positionMs: Long) {
        if (currentPlayableId.isBlank() || jellyfinBaseUrl.isBlank() || sessionFinished) return
        if (hasReportedStart) {
            // Pausa -> reanudar no es un nuevo "PlaybackStart"; Jellyfin recibiría eventos
            // duplicados. En su lugar se envía un progreso normal.
            reportProgress(positionMs, isPaused = false, durationMs = lastDurationMs)
            return
        }
        val sessionId = activePlaySessionId
        val msId = activeMediaSourceId
        val audioIdx = activeAudioStreamIndex
        val subIdx = activeSubtitleStreamIndex
        val method = activePlayMethod

        val reportedItemId = currentPlayableId
        val baseUrl = jellyfinBaseUrl
        val authHeader = jellyfinAuthHeader
        val recToken = _streamInfo.value?.token.orEmpty()
        val recSeriesId = _streamInfo.value?.seriesId

        hasReportedStart = true
        lastReportedPositionMs = positionMs

        reportScope.launch {
            runCatching {
                tv.medusa.app.data.repository.MedusaSyncRepository.consumeRecommendationsForMedia(
                    serverUrl = baseUrl,
                    token = recToken,
                    itemId = reportedItemId,
                    seriesId = recSeriesId
                )
            }
            runCatching {
                val api = NetworkClientFactory.createJellyfinService(baseUrl, JellyfinApiService::class.java)
                val ticks = positionMs * 10_000L
                api.reportPlaybackStart(
                    authHeader = authHeader,
                    request = JellyfinPlaybackProgressRequest(
                        itemId = reportedItemId,
                        playSessionId = sessionId.takeIf { it.isNotBlank() },
                        mediaSourceId = msId.takeIf { it.isNotBlank() },
                        audioStreamIndex = audioIdx,
                        subtitleStreamIndex = subIdx,
                        positionTicks = ticks,
                        isPaused = false,
                        playMethod = method,
                        canSeek = true
                    )
                )
                Log.i("PlayerViewModel", "Reported PlaybackStart: itemId=$reportedItemId playSessionId=$sessionId playMethod=$method posMs=$positionMs")
                if (!sessionFinished && currentPlayableId == reportedItemId && !hasAllPrimarySegments()) {
                    val delays = if (segmentScanTriggeredSuccessfully && segmentScanTriggeredForItemId == reportedItemId) {
                        listOf(2_500L, 4_000L, 6_000L)
                    } else {
                        listOf(2_500L, 4_000L)
                    }
                    schedulePostStartSegmentsRefresh(
                        itemId = reportedItemId,
                        baseUrl = baseUrl,
                        authHeader = authHeader,
                        delaysMs = delays
                    )
                }
            }.onFailure { e ->
                Log.w("PlayerViewModel", "Failed to report PlaybackStart: ${e.message}")
            }
        }
    }

    fun reportProgress(positionMs: Long, isPaused: Boolean, durationMs: Long = 0L) {
        if (currentPlayableId.isBlank() || jellyfinBaseUrl.isBlank() || sessionFinished) return
        val sessionId = activePlaySessionId
        val msId = activeMediaSourceId
        val audioIdx = activeAudioStreamIndex
        val subIdx = activeSubtitleStreamIndex
        val method = activePlayMethod

        lastReportedPositionMs = positionMs
        if (durationMs > 0L) lastDurationMs = durationMs
        // Coalescencia: en servidores lentos varios reportes podían terminar fuera de orden y
        // hacer que Jellyfin retrocediera el punto de reanudación. position=0 es un reinicio
        // legítimo (por ejemplo al cambiar de fuente del addon Medusa) y nunca se descarta.
        if (positionMs > 0L && lastDispatchedPositionMs >= 0L && positionMs < lastDispatchedPositionMs) return
        progressJob?.cancel()
        lastDispatchedPositionMs = positionMs

        progressJob = reportScope.launch {
            if (durationMs >= MIN_COMPLETABLE_DURATION_MS) {
                runCatching {
                    database.jellyfinDao().updateRunTimeTicksIfMissing(currentPlayableId, durationMs * 10_000L)
                }
            }
            nowPlaying?.let { item ->
                if (positionMs > 0L && durationMs > 0L) {
                    runCatching { TvChannelManager.publishToWatchNext(appContext, item, positionMs, durationMs) }
                }
            }
            runCatching {
                val api = NetworkClientFactory.createJellyfinService(jellyfinBaseUrl, JellyfinApiService::class.java)
                val ticks = positionMs * 10_000L
                api.reportPlaybackProgress(
                    authHeader = jellyfinAuthHeader,
                    request = JellyfinPlaybackProgressRequest(
                        itemId = currentPlayableId,
                        playSessionId = sessionId.takeIf { it.isNotBlank() },
                        mediaSourceId = msId.takeIf { it.isNotBlank() },
                        audioStreamIndex = audioIdx,
                        subtitleStreamIndex = subIdx,
                        positionTicks = ticks,
                        isPaused = isPaused,
                        playMethod = method,
                        eventName = "timeupdate",
                        canSeek = true
                    )
                )
            }.onFailure { e ->
                Log.w("PlayerViewModel", "Failed to report PlaybackProgress: ${e.message}")
            }
        }
    }

    /** Pausa explícita con el mando: Jellyfin debe verla aunque sigamos dentro de la app. */
    fun reportPaused(positionMs: Long) {
        reportProgress(positionMs, isPaused = true, durationMs = lastDurationMs)
    }

    /**
     * Detiene la sesión de reproducción una sola vez. Es idempotente: las llamadas
     * posteriores (onDispose, onCleared, STATE_ENDED) no duplican el Stopped.
     */
    fun reportStopped(positionMs: Long, durationMs: Long = 0L, allowCompletion: Boolean = true) {
        finishPlayback(positionMs, durationMs, allowCompletion)
    }

    /**
     * Al volver del segundo plano se reabre la misma sesión (mismo PlaySessionId), de modo
     * que la URL del stream y los reportes sigan usando el identificador que ya tenía.
     */
    fun resumeSessionAfterBackground() {
        if (!sessionFinished) return
        sessionFinished = false
        hasReportedStart = false
    }

    /**
     * Se llama cuando ExoPlayer se libera porque se recrea (fallback, cambio de versión o
     * de modo de audio). No cierra la sesión: solo guarda el progreso.
     */
    fun onPlayerReleased(positionMs: Long, durationMs: Long = 0L) {
        if (currentPlayableId.isBlank() || jellyfinBaseUrl.isBlank() || sessionFinished) return
        if (durationMs > 0L) lastDurationMs = durationMs
        lastReportedPositionMs = positionMs
        if (hasReportedStart) {
            reportProgress(positionMs, isPaused = true, durationMs = durationMs)
        }
    }

    fun finishPlayback(positionMs: Long, durationMs: Long = 0L, allowCompletion: Boolean = true) {
        generationJob?.cancel()
        generationJob = null
        segmentRefreshJob?.cancel()
        segmentRefreshJob = null
        // Que ningún progreso en vuelo llegue DESPUÉS del Stopped y reescriba la posición final.
        progressJob?.cancel()
        progressJob = null
        if (sessionFinished) return
        releaseMedusaLeaseAsync()
        val itemId = currentPlayableId
        if (itemId.isBlank()) return
        // No crear una sesión fantasma ni sobrescribir progreso si el usuario sale antes de reproducir.
        if (!hasReportedStart && lastReportedPositionMs <= 0L && (!allowCompletion || positionMs <= 0L)) return

        sessionFinished = true
        hasReportedStart = false
        lastReportedPositionMs = positionMs
        if (durationMs > 0L) lastDurationMs = durationMs

        // Invalidar cachés síncronamente antes de volver a Home para evitar servir el orden previo.
        GetHomeFeedUseCase.invalidateFeedCache()
        MediaRepository.invalidateServerCaches()

        val effectiveAllowCompletion = allowCompletion && _fatalPlaybackError.value == null
        val baseUrl = jellyfinBaseUrl
        val authHeader = jellyfinAuthHeader
        val sessionId = activePlaySessionId
        val msId = activeMediaSourceId

        val stopJob = reportScope.launch {
            val stopDecision = evaluatePlaybackStop(
                positionMs = positionMs,
                durationMs = durationMs,
                allowCompletion = effectiveAllowCompletion
            )
            val isCompleted = stopDecision.isCompleted
            val isTooShort = stopDecision.isTooShort
            val finalTicks = stopDecision.finalTicks
            val isPlayed = isCompleted
            val nowMs = System.currentTimeMillis()

            // 1. Actualizar Room localmente de inmediato
            runCatching {
                val existing = database.jellyfinDao().getItemById(itemId)
                val updatedLastPlayed = if (isTooShort) existing?.lastPlayedTicks ?: 0L else nowMs
                database.jellyfinDao().updatePlaybackPosition(
                    itemId = itemId,
                    positionTicks = finalTicks,
                    isPlayed = isPlayed,
                    lastPlayedTicks = updatedLastPlayed
                )
                if (durationMs >= MIN_COMPLETABLE_DURATION_MS) {
                    database.jellyfinDao().updateRunTimeTicksIfMissing(itemId, durationMs * 10_000L)
                }
            }

            if (isCompleted) {
                val nextEpInfo = _nextEpisode.value
                if (nextEpInfo != null) {
                    runCatching {
                        val existingNext = database.jellyfinDao().getItemById(nextEpInfo.itemId)
                        if (existingNext != null) {
                            database.jellyfinDao().updatePlaybackPosition(
                                itemId = nextEpInfo.itemId,
                                positionTicks = 0L,
                                isPlayed = false,
                                lastPlayedTicks = nowMs + 1000L
                            )
                        }
                    }
                }
            }

            // 2. Invalidar cachés de Home para reflejar el estado de inmediato
            GetHomeFeedUseCase.invalidateFeedCache()
            MediaRepository.invalidateServerCaches()

            // 3. Notificar al servidor Jellyfin con PlaySessionId
            if (baseUrl.isNotBlank() && authHeader.isNotBlank()) {
                runCatching {
                    val api = NetworkClientFactory.createJellyfinService(baseUrl, JellyfinApiService::class.java)
                    api.reportPlaybackStopped(
                        authHeader = authHeader,
                        request = JellyfinPlaybackProgressRequest(
                            itemId = itemId,
                            playSessionId = sessionId.takeIf { it.isNotBlank() },
                            mediaSourceId = msId.takeIf { it.isNotBlank() },
                            positionTicks = finalTicks
                        )
                    )
                    Log.i("PlayerViewModel", "Reported PlaybackStopped: itemId=$itemId playSessionId=$sessionId posMs=$positionMs")
                    if (isCompleted) {
                        val prefs = userPreferencesRepository.userPreferencesFlow.first()
                        if (prefs.jellyfinUserId.isNotBlank()) {
                            api.markPlayed(authHeader = authHeader, userId = prefs.jellyfinUserId, itemId = itemId)
                        }
                    }
                }.onFailure { e ->
                    Log.w("PlayerViewModel", "Failed to report PlaybackStopped: ${e.message}")
                }
            }
        }
        pendingStopJob = stopJob
    }

    override fun onCleared() {
        super.onCleared()
        generationJob?.cancel()
        generationJob = null
        segmentRefreshJob?.cancel()
        segmentRefreshJob = null
        introAndNextJob?.cancel()
        introAndNextJob = null
        progressJob?.cancel()
        progressJob = null
        if (!sessionFinished && hasReportedStart && currentPlayableId.isNotBlank() && jellyfinBaseUrl.isNotBlank()) {
            finishPlayback(
                positionMs = lastReportedPositionMs,
                durationMs = lastDurationMs,
                allowCompletion = _fatalPlaybackError.value == null
            )
        }
    }

    // ─── Intro Skipper + Next Episode ─────────────────────────────────────────

    /**
     * Loads intro/credits markers and next-episode info for the currently playing item.
     * Priority: Jellyfin 10.10+ MediaSegments API → Intro Skipper plugin legacy endpoint.
     * Call this after [loadStreamUrl] resolves successfully.
     *
     * @param itemId  The Jellyfin ID of the currently playing episode.
     * @param seriesId  The series ID, needed to fetch next-up episode.
     */
    private fun hasAllPrimarySegments(): Boolean =
        _introMarker.value != null && _creditsMarker.value != null

    private fun currentMediaSegmentCandidateIds(itemId: String): List<String> =
        collectMediaSegmentCandidateIds(
            primaryItemId = itemId,
            availableMediaSourceIds = _streamInfo.value?.availableVersions?.map { it.id }.orEmpty(),
            mediaSourceId = activeMediaSourceId
        )

    private suspend fun fetchAndApplyMediaSegments(
        api: JellyfinApiService,
        authHeader: String,
        itemId: String
    ): Boolean {
        var applied = false
        val candidateIds = currentMediaSegmentCandidateIds(itemId)
        for (candidateId in candidateIds) {
            if (hasAllPrimarySegments()) break
            runCatching {
                val segmentsResponse = api.getMediaSegments(
                    authHeader = authHeader,
                    itemId = candidateId
                )
                if (segmentsResponse.items.isNotEmpty()) {
                    for (seg in segmentsResponse.items) {
                        // MediaSegments usa ticks; StartTicks/EndTicks (o los alias legacy).
                        val startMs = seg.effectiveStartTicks / 10_000L
                        val endMs = seg.effectiveEndTicks / 10_000L
                        if (endMs <= startMs || startMs < 0) continue

                        when (seg.type.trim().lowercase()) {
                            "intro", "opening" -> {
                                // Para intro nativo: showAt=start, hideAt=end, skipTo=end
                                if (_introMarker.value == null) {
                                    _introMarker.value = SkipMarker(
                                        showAtMs = startMs,
                                        hideAtMs = endMs,
                                        skipToMs = endMs
                                    )
                                    applied = true
                                    Log.i("PlayerViewModel", "MediaSegments Intro ($candidateId): ${startMs}ms → ${endMs}ms")
                                }
                            }
                            "outro", "credits", "credit", "ending" -> {
                                // Para outro: showAt=start (aquí aparece el card), hideAt=end, skipTo=end
                                if (_creditsMarker.value == null) {
                                    _creditsMarker.value = SkipMarker(
                                        showAtMs = startMs,
                                        hideAtMs = endMs,
                                        skipToMs = endMs
                                    )
                                    applied = true
                                    Log.i("PlayerViewModel", "MediaSegments Outro ($candidateId): ${startMs}ms → ${endMs}ms")
                                }
                            }
                            "recap" -> {
                                // TheIntroDB: resumen del episodio anterior. Mismo contrato que intro.
                                if (_recapMarker.value == null) {
                                    _recapMarker.value = SkipMarker(
                                        showAtMs = startMs,
                                        hideAtMs = endMs,
                                        skipToMs = endMs
                                    )
                                    applied = true
                                    Log.i("PlayerViewModel", "MediaSegments Recap ($candidateId): ${startMs}ms → ${endMs}ms")
                                }
                            }
                            "preview" -> {
                                // TheIntroDB: avance del siguiente episodio.
                                if (_previewMarker.value == null) {
                                    _previewMarker.value = SkipMarker(
                                        showAtMs = startMs,
                                        hideAtMs = endMs,
                                        skipToMs = endMs
                                    )
                                    applied = true
                                    Log.i("PlayerViewModel", "MediaSegments Preview ($candidateId): ${startMs}ms → ${endMs}ms")
                                }
                            }
                            else -> Log.d("PlayerViewModel", "MediaSegments segment type '${seg.type}' ignored")
                        }
                    }
                }
            }.onFailure { e ->
                Log.d("PlayerViewModel", "MediaSegments API not available for $candidateId (${e.message}), trying fallback…")
            }
        }
        return applied
    }

    /**
     * TheIntroDB con EnableOnDemandFetch obtiene los segmentos al recibir PlaybackStart;
     * reintentamos brevemente tras reportStart() para recogerlos ya en la primera reproducción
     * mientras falte Intro u Outro (p. ej. si uno llega después que el otro).
     */
    private fun schedulePostStartSegmentsRefresh(
        itemId: String,
        baseUrl: String,
        authHeader: String,
        delaysMs: List<Long> = listOf(2_500L, 4_000L)
    ) {
        segmentRefreshJob?.cancel()
        segmentRefreshJob = viewModelScope.launch {
            val api = NetworkClientFactory.createJellyfinService(baseUrl, JellyfinApiService::class.java)
            for (delayMs in delaysMs) {
                delay(delayMs)
                if (!isActive || sessionFinished || currentPlayableId != itemId || hasAllPrimarySegments()) {
                    return@launch
                }
                fetchAndApplyMediaSegments(api = api, authHeader = authHeader, itemId = itemId)
                if (hasAllPrimarySegments()) {
                    return@launch
                }
            }
        }
    }

    private suspend fun maybeTriggerOnDemandSegmentScan(
        api: JellyfinApiService,
        authHeader: String,
        itemId: String
    ) {
        if (hasAllPrimarySegments() || segmentScanTriggeredForItemId == itemId) return

        val supported = medusaSegmentScanSupported ?: run {
            val capsRes = runCatching { api.getMedusaCapabilities() }.getOrNull()
            val isSupported = capsRes?.isSuccessful == true && capsRes.body()?.supportsSegmentScan == true
            if (capsRes != null) {
                medusaSegmentScanSupported = isSupported
            }
            isSupported
        }
        if (!supported) return

        segmentScanTriggeredForItemId = itemId
        val scanRes = runCatching {
            api.scanMedusaSegments(authHeader = authHeader, itemId = itemId)
        }.onFailure { e ->
            Log.d("PlayerViewModel", "Medusa segment scan request failed for $itemId: ${e.message}")
        }.getOrNull()

        if (scanRes?.isSuccessful == true) {
            val body = scanRes.body()
            Log.i(
                "PlayerViewModel",
                "Medusa segment scan ($itemId): status=${body?.status} triggered=${body?.triggered} count=${body?.count}"
            )
            if (body?.triggered == true && !sessionFinished && currentPlayableId == itemId && !hasAllPrimarySegments()) {
                segmentScanTriggeredSuccessfully = true
                schedulePostStartSegmentsRefresh(
                    itemId = itemId,
                    baseUrl = jellyfinBaseUrl,
                    authHeader = authHeader,
                    delaysMs = listOf(2_500L, 4_000L, 6_000L)
                )
            }
        } else if (scanRes != null) {
            Log.d("PlayerViewModel", "Medusa segment scan HTTP ${scanRes.code()} for $itemId")
        }
    }

    fun loadIntroAndNextEpisode(itemId: String, seriesId: String?) {
        if (jellyfinBaseUrl.isBlank() || jellyfinAuthHeader.isBlank()) return
        introAndNextJob?.cancel()
        introAndNextJob = viewModelScope.launch {
            val api = NetworkClientFactory.createJellyfinService(jellyfinBaseUrl, JellyfinApiService::class.java)
            val prefs = userPreferencesRepository.userPreferencesFlow.first()
            val userId = prefs.jellyfinUserId

            // Reset previous state
            _introMarker.value = null
            _creditsMarker.value = null
            _recapMarker.value = null
            _previewMarker.value = null
            _nextEpisode.value = null
            clearPausePerson()
            _recommendedList.value = emptyList()

            // 1️⃣ Try native MediaSegments (Jellyfin 10.10+) across playable + merged sibling IDs
            fetchAndApplyMediaSegments(api = api, authHeader = jellyfinAuthHeader, itemId = itemId)

            // 1️⃣b If Intro or Outro is missing, ask Medusa companion plugin to scan this item directly
            // so TheIntroDB/segment markers get stored server-side for all users.
            if (!hasAllPrimarySegments()) {
                maybeTriggerOnDemandSegmentScan(
                    api = api,
                    authHeader = jellyfinAuthHeader,
                    itemId = itemId
                )
            }

            // 2️⃣ Fallback: Intro Skipper plugin — si todavía no tenemos marcador de intro, consultar plugin
            if (_introMarker.value == null) {
                var introLoaded = false

                fun applyIntroSkipperResult(ts: JellyfinIntroTimestamps) {
                    if (!ts.valid || ts.introEnd <= ts.introStart) return
                    val showPrompt = (ts.showSkipPromptAt?.takeIf { it > 0 } ?: ts.introStart).times(1000).toLong()
                    val hidePrompt = (ts.hideSkipPromptAt?.takeIf { it > showPrompt / 1000.0 } ?: ts.introEnd).times(1000).toLong()
                    val skipTarget = ts.introEnd.times(1000).toLong()
                    if (skipTarget <= showPrompt) return

                    _introMarker.value = SkipMarker(
                        showAtMs = showPrompt,
                        hideAtMs = hidePrompt,
                        skipToMs = skipTarget
                    )
                }

                for (candidateId in currentMediaSegmentCandidateIds(itemId)) {
                    if (introLoaded) break
                    // Probar ruta v1 primero (builds recientes del plugin)
                    runCatching {
                        val ts = api.getIntroTimestampsV1(authHeader = jellyfinAuthHeader, itemId = candidateId)
                        if (ts.valid && ts.introEnd > ts.introStart) {
                            applyIntroSkipperResult(ts)
                            introLoaded = true
                            Log.i("PlayerViewModel", "IntroSkipper v1 ($candidateId): show=${ts.showSkipPromptAt}s hide=${ts.hideSkipPromptAt}s skipTo=${ts.introEnd}s")
                        }
                    }
                    if (!introLoaded) {
                        runCatching {
                            val ts = api.getIntroTimestamps(authHeader = jellyfinAuthHeader, itemId = candidateId)
                            if (ts.valid && ts.introEnd > ts.introStart) {
                                applyIntroSkipperResult(ts)
                                introLoaded = true
                                Log.i("PlayerViewModel", "IntroSkipper base ($candidateId): show=${ts.showSkipPromptAt}s hide=${ts.hideSkipPromptAt}s skipTo=${ts.introEnd}s")
                            }
                        }.onFailure { e ->
                            Log.d("PlayerViewModel", "Intro Skipper plugin not available ($candidateId): ${e.message}")
                        }
                    }
                }
            }

            // 3️⃣ Next episode via NextUp (series) OR Next movie recommendation (movies)
            if (!seriesId.isNullOrBlank()) {
                fetchNextEpisode(
                    api = api,
                    authHeader = jellyfinAuthHeader,
                    userId = userId,
                    seriesId = seriesId,
                    currentItemId = itemId,
                    logLabel = "NextEpisode loaded"
                )
            } else {
                fetchNextMovieSuggestion(
                    api = api,
                    authHeader = jellyfinAuthHeader,
                    userId = userId,
                    currentItemId = itemId
                )
            }
        }
    }

    private fun buildNextEpisodeInfo(nextDto: JellyfinItemDto): NextEpisodeInfo {
        val season = nextDto.parentIndexNumber ?: 0
        val episode = nextDto.indexNumber ?: 0
        val thumbUrl = if (nextDto.imageTags?.containsKey("Primary") == true) {
            "$jellyfinBaseUrl/Items/${nextDto.id}/Images/Primary?fillWidth=300"
        } else if (!nextDto.seriesId.isNullOrBlank() && !nextDto.seriesPrimaryImageTag.isNullOrBlank()) {
            "$jellyfinBaseUrl/Items/${nextDto.seriesId}/Images/Primary?fillWidth=300"
        } else null

        return NextEpisodeInfo(
            itemId = nextDto.id,
            title = nextDto.name ?: appContext.getString(R.string.player_next_episode),
            episodeCode = "T$season E$episode",
            thumbUrl = thumbUrl,
            overview = nextDto.overview,
            isMovie = false
        )
    }

    private suspend fun fetchNextEpisode(
        api: JellyfinApiService,
        authHeader: String,
        userId: String,
        seriesId: String?,
        currentItemId: String,
        logLabel: String
    ): NextEpisodeInfo? {
        if (seriesId.isNullOrBlank()) return null
        return runCatching {
            val stream = _streamInfo.value
            val currentEpisodeIds = collectNormalizedEpisodeVersionIds(
                currentItemId = currentItemId,
                availableMediaSourceIds = stream?.availableVersions?.map { it.id }.orEmpty(),
                mediaSourceId = activeMediaSourceId
            )
            val currentSeasonEpisode = stream?.seasonNumber?.let { season ->
                stream.episodeNumber?.let { ep -> season to ep }
            }

            val nextUp = api.getNextUpItems(
                authHeader = authHeader,
                userId = userId,
                seriesId = seriesId
            )
            // NextUp puede devolver el episodio actual (u otra versión fusionada del mismo)
            // si sigue en curso o si markPlayed aún no terminó: filtramos por versiones y T/E.
            var nextDto = selectNextEpisodeCandidate(
                nextUpItems = nextUp.items,
                currentEpisodeIds = currentEpisodeIds,
                currentSeasonEpisode = currentSeasonEpisode
            )
            if (nextDto == null) {
                val episodes = runCatching {
                    api.getEpisodesForSeries(
                        authHeader = authHeader,
                        seriesId = seriesId,
                        userId = userId
                    )
                }.getOrNull()
                if (episodes != null) {
                    nextDto = selectNextEpisodeCandidate(
                        nextUpItems = nextUp.items,
                        seriesEpisodes = episodes.items,
                        currentEpisodeIds = currentEpisodeIds,
                        currentSeasonEpisode = currentSeasonEpisode
                    )
                }
            }
            nextDto?.let { buildNextEpisodeInfo(it) }?.also { info ->
                _nextEpisode.value = info
                Log.i("PlayerViewModel", "$logLabel: ${nextDto.id} ${nextDto.name}")
            }
        }.onFailure { e ->
            Log.d("PlayerViewModel", "$logLabel failed: ${e.message}")
        }.getOrNull()
    }

    private suspend fun fetchNextMovieSuggestion(
        api: JellyfinApiService,
        authHeader: String,
        userId: String,
        currentItemId: String
    ): NextEpisodeInfo? {
        return runCatching {
            val candidateDtos = mutableListOf<JellyfinItemDto>()
            val codeText = appContext.getString(R.string.player_recommended_movie)

            // A) Consultar películas similares vía API
            val similarRes = runCatching {
                api.getSimilarItems(
                    authHeader = authHeader,
                    itemId = currentItemId,
                    userId = userId,
                    limit = 10
                )
            }.getOrNull()

            if (similarRes?.items != null) {
                candidateDtos.addAll(similarRes.items.filter { it.id != currentItemId })
            }

            // B) Fallback / complemento: buscar películas de la biblioteca
            if (candidateDtos.size < 5) {
                val libraryRes = runCatching {
                    api.getLibraryItems(
                        authHeader = authHeader,
                        userId = userId,
                        includeItemTypes = "Movie",
                        filters = "IsUnplayed",
                        limit = 10,
                        sortBy = "DateCreated",
                        sortOrder = "Descending"
                    )
                }.getOrNull()

                libraryRes?.items?.filter { it.id != currentItemId }?.let { items ->
                    for (item in items) {
                        if (candidateDtos.none { it.id == item.id }) {
                            candidateDtos.add(item)
                        }
                    }
                }
            }

            val mappedInfoList = candidateDtos.take(5).map { dto ->
                val year = dto.productionYear?.let { "   $it" } ?: ""
                val thumbUrl = if (dto.imageTags?.containsKey("Primary") == true) {
                    "$jellyfinBaseUrl/Items/${dto.id}/Images/Primary?fillWidth=400"
                } else null

                val backdropUrl = if (!dto.backdropImageTags.isNullOrEmpty()) {
                    "$jellyfinBaseUrl/Items/${dto.id}/Images/Backdrop/0?fillWidth=800"
                } else null

                NextEpisodeInfo(
                    itemId = dto.id,
                    title = dto.name ?: appContext.getString(R.string.player_next_movie),
                    episodeCode = "$codeText$year",
                    thumbUrl = thumbUrl,
                    overview = dto.overview,
                    isMovie = true,
                    backdropUrl = backdropUrl
                )
            }

            _recommendedList.value = mappedInfoList
            val primary = mappedInfoList.firstOrNull()
            if (primary != null) {
                _nextEpisode.value = primary
                Log.i("PlayerViewModel", "NextMovie suggestions loaded: ${mappedInfoList.size} items (primary=${primary.title})")
            }
            primary
        }.getOrNull()
    }

    /**
     * Reintenta resolver el siguiente episodio/película al terminar la reproducción.
     */
    suspend fun refreshNextEpisode(itemId: String, seriesId: String?): NextEpisodeInfo? {
        if (jellyfinBaseUrl.isBlank() || jellyfinAuthHeader.isBlank()) return null
        awaitPendingPlaybackStop(timeoutMs = 2_000L)
        val prefs = userPreferencesRepository.userPreferencesFlow.first()
        val api = NetworkClientFactory.createJellyfinService(jellyfinBaseUrl, JellyfinApiService::class.java)
        return if (!seriesId.isNullOrBlank()) {
            fetchNextEpisode(
                api = api,
                authHeader = jellyfinAuthHeader,
                userId = prefs.jellyfinUserId,
                seriesId = seriesId,
                currentItemId = itemId,
                logLabel = "NextEpisode refreshed"
            )
        } else {
            fetchNextMovieSuggestion(
                api = api,
                authHeader = jellyfinAuthHeader,
                userId = prefs.jellyfinUserId,
                currentItemId = itemId
            )
        }
    }

    /** Seek the current player to [positionMs]. Used for Skip Intro / Skip Credits. */
    fun seekToMs(positionMs: Long, exoPlayerSeek: (Long) -> Unit) {
        exoPlayerSeek(positionMs)
        Log.i("PlayerViewModel", "Seeked to ${positionMs}ms via user action")
    }

    /**
     * Gestiona la detección y preparación de torrents bajo demanda a través del plugin Medusa.
     * Devuelve true si el ítem ya está listo para reproducir (o si el plugin no aplica/falla en modo fail-open).
     * Devuelve false si la preparación fue cancelada o detenida por un error no recuperable.
     */
    private suspend fun handleOnDemandPreparation(
        api: JellyfinApiService,
        effectiveAuthHeader: String,
        playableId: String,
        title: String,
        backdropUrl: String?,
        releaseId: Long? = null,
        availableVersions: List<JellyfinMediaSourceDto> = emptyList(),
        currentMediaSourceId: String? = null,
        allowVersionNegotiation: Boolean = false,
        supports4K: Boolean = true,
        supportsDolbyVision: Boolean = true,
        resumePositionMs: Long? = null,
        device: String? = null,
        isManualVersionChange: Boolean = false,
        manualMediaSourceId: String? = null,
        manualMediaSourcePath: String? = null,
        isMultiVersionStrm: Boolean = false
    ): Pair<Boolean, String?> {
        // 1. Detección del plugin: GET /Medusa/Capabilities
        val capsRes = runCatching {
            kotlinx.coroutines.withTimeoutOrNull(MEDUSA_CAPABILITIES_TIMEOUT_MS) {
                api.getMedusaCapabilities()
            }
        }.getOrNull()
        val capsBody = capsRes?.body()
        if (capsRes == null || !capsRes.isSuccessful || capsBody?.isSupported != true) {
            Log.i("PlayerViewModel", "Medusa plugin not available or unsupported (code=${capsRes?.code()}). Proceeding normally with Jellyfin.")
            return true to null
        }
        medusaLeaseSupported = capsBody.features.any { it.equals("lease", ignoreCase = true) }
        medusaSegmentScanSupported = capsBody.supportsSegmentScan
        val maxWidth = if (supports4K) 3840 else 1920

        // 2. Consultar estado: GET /Medusa/Status/{itemId}?release=...&maxWidth=...&supports4k=...&supportsDv=...
        var authHeader = effectiveAuthHeader
        var statusRes = runCatching {
            api.getMedusaStatus(
                authHeader = authHeader,
                itemId = playableId,
                releaseId = releaseId,
                maxWidth = maxWidth,
                supports4k = supports4K,
                supportsDv = supportsDolbyVision,
                device = device
            )
        }.getOrNull()

        if (statusRes == null || statusRes.code() == 404) {
            Log.i("PlayerViewModel", "Medusa status 404/network error. Proceeding normally.")
            return true to null
        }

        if (statusRes.code() == 401) {
            Log.w("PlayerViewModel", "Medusa status 401. Re-authenticating with Jellyfin...")
            val reAuthSuccess = runCatching {
                val prefs = userPreferencesRepository.userPreferencesFlow.first()
                if (prefs.jellyfinUsername.isNotBlank() && prefs.jellyfinPassword.isNotBlank()) {
                    val authResp = api.authenticateByName(
                        authHeader = buildJellyfinAuthHeader(token = ""),
                        request = JellyfinAuthRequest(username = prefs.jellyfinUsername, pw = prefs.jellyfinPassword)
                    )
                    authHeader = buildJellyfinAuthHeader(token = authResp.effectiveToken)
                    true
                } else false
            }.getOrDefault(false)

            if (reAuthSuccess) {
                statusRes = runCatching {
                    api.getMedusaStatus(
                        authHeader = authHeader,
                        itemId = playableId,
                        releaseId = releaseId,
                        maxWidth = maxWidth,
                        supports4k = supports4K,
                        supportsDv = supportsDolbyVision,
                        device = device
                    )
                }.getOrNull()
            }
            if (statusRes == null || statusRes.code() == 401) {
                _fatalPlaybackError.value = appContext.getString(R.string.player_error_http_401)
                return false to null
            }
        }

        if (statusRes.code() == 503) {
            val body = runCatching { statusRes.errorBody()?.string() }.getOrNull()
            val message = medusaErrorMessage(body) ?: appContext.getString(R.string.torrent_prepare_failed)
            applyTorrentOverlayError(
                playableId = playableId,
                title = title,
                backdropUrl = backdropUrl,
                message = message,
                availableVersions = availableVersions,
                currentMediaSourceId = currentMediaSourceId
            )
            return false to null
        }

        val initialBody = statusRes.body()
        if (initialBody == null || !initialBody.isCatalog) {
            Log.i("PlayerViewModel", "Item $playableId is not a catalog torrent (is_catalog=false). Proceeding normally.")
            return true to null
        }

        // Elección manual: mapping -> Path?release= -> estado, sin consultar la recomendación.
        // Sin elección: selection.matched_release_id -> recommended_media_source_id -> recommended_release_id.
        val hasManualChoice = !allowVersionNegotiation && !manualMediaSourceId.isNullOrBlank()
        val resolution = if (hasManualChoice) {
            MedusaVersionNegotiation.resolveForManualSelection(
                status = initialBody,
                mediaSourceId = manualMediaSourceId,
                mediaSourcePath = manualMediaSourcePath
            )
        } else {
            MedusaVersionNegotiation.resolveRecommendation(initialBody, availableVersions)
        }
        // El .strm principal es dinámico: ni fijamos release ni dejamos que
        // la recomendación del plugin lo convierta en una variante concreta.
        val pinFromRecommendation =
            allowVersionNegotiation && !isManualVersionChange && !isMultiVersionStrm
        val negotiatedMsId = if (pinFromRecommendation) {
            resolution.mediaSourceId?.takeIf { recId -> availableVersions.any { it.id == recId } }
                ?: initialBody.recommendedMediaSourceId?.takeIf { recId -> availableVersions.any { it.id == recId } }
                ?: resolution.releaseId?.let { recRel ->
                    availableVersions.firstOrNull { ms ->
                        MedusaVersionNegotiation.releaseFromPath(ms.path) == recRel
                    }?.id
                }
        } else null
        val effectiveMediaSourceId = if (hasManualChoice) {
            manualMediaSourceId
        } else {
            negotiatedMsId ?: currentMediaSourceId
        }
        val releaseFromNegotiatedMs = negotiatedMsId?.let { msId ->
            availableVersions.firstOrNull { it.id == msId }?.let { MedusaVersionNegotiation.releaseFromPath(it.path) }
        }

        hasCatalogLease = true
        isCurrentItemOnDemand = true
        // El usuario eligió versión: nunca caemos en la recomendación del dispositivo.
        val deviceRecommendedRelease = if (hasManualChoice) null else {
            initialBody.selection?.matchedReleaseId ?: initialBody.recommendedReleaseId
        }
        val effectiveReleaseId = if (isMultiVersionStrm && !hasManualChoice) null else resolution.releaseId
            ?: releaseId
            ?: releaseFromNegotiatedMs
            ?: deviceRecommendedRelease
            ?: initialBody.releaseId
            ?: initialBody.status?.releaseId
        activeOnDemandReleaseId = effectiveReleaseId
        Log.i(
            "PlayerViewModel",
            "Medusa version resolved: source=${resolution.source}, release=$effectiveReleaseId, " +
                "mediaSource=$effectiveMediaSourceId, manual=$hasManualChoice"
        )

        val initialStatus = initialBody.status
        val initialGeneration = initialStatus?.streamGeneration
        if (
            onDemandStreamGeneration != null &&
            initialGeneration != null &&
            initialGeneration != onDemandStreamGeneration
        ) {
            restartOnDemandPlayback(initialStatus, resumePositionMs = resumePositionMs)
            return false to negotiatedMsId
        }
        if (initialGeneration != null) {
            onDemandStreamGeneration = initialGeneration
        }

        // Tras un cambio manual no podemos fiarnos de un stream_ready que todavía pertenezca a
        // la versión anterior: el plugin reescribe el Path y el release activo puede ser viejo.
        val readyBelongsToChosenVersion = !isManualVersionChange || effectiveReleaseId == null ||
            MedusaVersionNegotiation.statusMatchesManualSelection(
                status = initialBody,
                mediaSourceId = effectiveMediaSourceId,
                releaseId = effectiveReleaseId,
                availableVersions = availableVersions
            )
        if (initialStatus?.streamReady == true &&
            (negotiatedMsId == null || negotiatedMsId == currentMediaSourceId) &&
            readyBelongsToChosenVersion
        ) {
            Log.i("PlayerViewModel", "Torrent stream_ready is already true for $playableId (negotiatedMs=$negotiatedMsId). Proceeding normally without overlay.")
            return true to negotiatedMsId
        }

        val (initialAltMsId, initialAltLabel) = resolveRecommendedAlternative(
            statusBody = initialBody,
            availableVersions = availableVersions,
            currentMediaSourceId = effectiveMediaSourceId
        )

        if (initialStatus?.state.equals("UNAVAILABLE", ignoreCase = true)) {
            Log.w("PlayerViewModel", "Torrent is UNAVAILABLE for $playableId (reason=${initialStatus?.reason}, altMs=$initialAltMsId).")
            updateTorrentOverlay(
                playableId = playableId,
                title = title,
                backdropUrl = backdropUrl,
                status = initialStatus,
                availableVersions = availableVersions,
                currentMediaSourceId = effectiveMediaSourceId,
                recommendedMediaSourceId = initialAltMsId,
                recommendedVersionLabel = initialAltLabel
            )
            return false to negotiatedMsId
        }

        // 3. stream_ready == false: mostrar overlay e iniciar descarga sin vídeo
        Log.i("PlayerViewModel", "Torrent not ready for $playableId. Showing overlay and calling Prepare (releaseId=$effectiveReleaseId, ms=$effectiveMediaSourceId).")
        torrentZeroProgressStartMs = System.currentTimeMillis()
        updateTorrentOverlay(
            playableId = playableId,
            title = title,
            backdropUrl = backdropUrl,
            status = initialStatus,
            availableVersions = availableVersions,
            currentMediaSourceId = effectiveMediaSourceId,
            recommendedMediaSourceId = initialAltMsId,
            recommendedVersionLabel = initialAltLabel
        )

        suspend fun tryPrepare(targetReleaseId: Long?): Throwable? = runCatching {
            val prepRes = api.prepareMedusaItem(
                authHeader = authHeader,
                itemId = playableId,
                releaseId = targetReleaseId,
                maxWidth = maxWidth,
                supports4k = supports4K,
                supportsDv = supportsDolbyVision,
                device = device
            )
            if (prepRes.code() == 503 || !prepRes.isSuccessful) {
                val body = runCatching { prepRes.errorBody()?.string() }.getOrNull()
                throw MedusaHttpException(
                    statusCode = prepRes.code(),
                    serverMessage = medusaErrorMessage(body)
                )
            }
        }.exceptionOrNull()

        var currentReleaseId = effectiveReleaseId
        // POST /Medusa/Prepare/{itemId}; si el release fijado falla, mostrar alerta de búsqueda y reintentar sin pin
        var prepareFailure = tryPrepare(currentReleaseId)
        if (prepareFailure != null && currentReleaseId != null) {
            Log.w("PlayerViewModel", "Medusa prepare failed for releaseId=$currentReleaseId (${prepareFailure.message}); searching alternative sources...")
            _torrentOverlayState.value = (_torrentOverlayState.value ?: TorrentOverlayUiState(
                itemId = playableId,
                title = title,
                backdropUrl = backdropUrl,
                state = "COLD",
                availableVersions = availableVersions,
                currentMediaSourceId = effectiveMediaSourceId
            )).copy(
                state = "COLD",
                isError = false,
                isUnavailable = false,
                statusText = appContext.getString(R.string.torrent_searching_alternatives),
                errorMessage = null
            )
            currentReleaseId = null
            activeOnDemandReleaseId = null
            prepareFailure = tryPrepare(null)
        }
        if (prepareFailure != null) {
            Log.w("PlayerViewModel", "Medusa prepare request failed: ${prepareFailure.message}")
            val message = (prepareFailure as? MedusaHttpException)?.serverMessage
                ?: appContext.getString(R.string.torrent_prepare_failed)
            applyTorrentOverlayError(
                playableId = playableId,
                title = title,
                backdropUrl = backdropUrl,
                message = message,
                availableVersions = availableVersions,
                currentMediaSourceId = effectiveMediaSourceId
            )
            return false to negotiatedMsId
        }

        val leaseDeviceId = DeviceUtils.cachedDeviceId ?: "MedusaTV"
        if (medusaLeaseSupported) {
            runCatching { api.leaseMedusaItem(authHeader = authHeader, deviceId = leaseDeviceId, itemId = playableId) }
        }

        // 4. Polling cada 1.5 s, con límite total para no dejar la UI colgada para siempre.
        var elapsedMs = 0L
        var pollCount = 0
        while (coroutineContext.isActive) {
            delay(1500L)
            elapsedMs += 1500L
            pollCount++
            if (elapsedMs >= TORRENT_PREP_TIMEOUT_MS) {
                applyTorrentOverlayError(
                    playableId = playableId,
                    title = title,
                    backdropUrl = backdropUrl,
                    message = appContext.getString(R.string.torrent_timeout),
                    unavailable = false,
                    availableVersions = availableVersions,
                    currentMediaSourceId = effectiveMediaSourceId
                )
                return false to negotiatedMsId
            }

            if (medusaLeaseSupported && pollCount % 14 == 0) {
                runCatching { api.leaseMedusaItem(authHeader = authHeader, deviceId = leaseDeviceId, itemId = playableId) }
            }

            val pollRes = runCatching {
                api.getMedusaStatus(
                    authHeader = authHeader,
                    itemId = playableId,
                    releaseId = currentReleaseId,
                    maxWidth = maxWidth,
                    supports4k = supports4K,
                    supportsDv = supportsDolbyVision,
                    device = device
                )
            }.getOrNull()
            if (pollRes == null) {
                continue
            }

            if (pollRes.code() == 503) {
                val body = runCatching { pollRes.errorBody()?.string() }.getOrNull()
                val message = medusaErrorMessage(body) ?: appContext.getString(R.string.torrent_prepare_failed)
                applyTorrentOverlayError(
                    playableId = playableId,
                    title = title,
                    backdropUrl = backdropUrl,
                    message = message,
                    availableVersions = availableVersions,
                    currentMediaSourceId = effectiveMediaSourceId
                )
                return false to negotiatedMsId
            }

            if (pollRes.code() == 404) {
                Log.w("PlayerViewModel", "Medusa status 404 during polling. Proceeding normally.")
                _torrentOverlayState.value = null
                return true to negotiatedMsId
            }

            val pollBody = pollRes.body() ?: continue
            if (!pollBody.isCatalog) {
                _torrentOverlayState.value = null
                return true to negotiatedMsId
            }

            val currStatus = pollBody.status ?: continue
            val pollGeneration = currStatus.streamGeneration
            if (
                onDemandStreamGeneration != null &&
                pollGeneration != null &&
                pollGeneration != onDemandStreamGeneration
            ) {
                restartOnDemandPlayback(currStatus, resumePositionMs = resumePositionMs)
                return false to negotiatedMsId
            }
            if (pollGeneration != null) {
                onDemandStreamGeneration = pollGeneration
            }

            val (pollAltMsId, pollAltLabel) = resolveRecommendedAlternative(
                statusBody = pollBody,
                availableVersions = availableVersions,
                currentMediaSourceId = effectiveMediaSourceId
            )
            updateTorrentOverlay(
                playableId = playableId,
                title = title,
                backdropUrl = backdropUrl,
                status = currStatus,
                availableVersions = availableVersions,
                currentMediaSourceId = effectiveMediaSourceId,
                recommendedMediaSourceId = pollAltMsId,
                recommendedVersionLabel = pollAltLabel
            )

            if (currStatus.streamReady) {
                Log.i("PlayerViewModel", "Torrent reached stream_ready for $playableId! Starting playback.")
                _torrentOverlayState.value = null
                return true to negotiatedMsId
            }

            if (currStatus.state.equals("ERROR", ignoreCase = true)) {
                applyTorrentOverlayError(
                    playableId = playableId,
                    title = title,
                    backdropUrl = backdropUrl,
                    message = appContext.getString(R.string.torrent_prepare_failed),
                    unavailable = false,
                    availableVersions = availableVersions,
                    currentMediaSourceId = effectiveMediaSourceId
                )
                return false to negotiatedMsId
            }

            if (currStatus.state.equals("UNAVAILABLE", ignoreCase = true)) {
                applyTorrentOverlayError(
                    playableId = playableId,
                    title = title,
                    backdropUrl = backdropUrl,
                    message = unavailableOverlayMessage(currStatus.reason, pollAltLabel),
                    unavailable = true,
                    availableVersions = availableVersions,
                    currentMediaSourceId = effectiveMediaSourceId,
                    recommendedMediaSourceId = pollAltMsId,
                    recommendedVersionLabel = pollAltLabel
                )
                return false to negotiatedMsId
            }
        }

        return false to negotiatedMsId
    }

    private fun unavailableOverlayMessage(reason: String?, alternativeLabel: String?): String {
        val isCooldown = reason.equals("stream_bad_swarm", ignoreCase = true)
        return when {
            isCooldown && !alternativeLabel.isNullOrBlank() ->
                appContext.getString(R.string.torrent_cooldown_with_alternative, alternativeLabel)
            isCooldown ->
                appContext.getString(R.string.torrent_cooldown_no_alternative)
            !alternativeLabel.isNullOrBlank() ->
                appContext.getString(R.string.torrent_unavailable_with_alternative, alternativeLabel)
            else ->
                appContext.getString(R.string.torrent_no_alternatives_found)
        }
    }

    private fun applyTorrentOverlayError(
        playableId: String,
        title: String,
        backdropUrl: String?,
        message: String,
        unavailable: Boolean = false,
        availableVersions: List<JellyfinMediaSourceDto> = emptyList(),
        currentMediaSourceId: String? = null,
        recommendedMediaSourceId: String? = null,
        recommendedVersionLabel: String? = null
    ) {
        val displayMessage = message
        val current = _torrentOverlayState.value ?: TorrentOverlayUiState(
            itemId = playableId,
            title = title,
            backdropUrl = backdropUrl,
            state = if (unavailable) "UNAVAILABLE" else "ERROR",
            availableVersions = availableVersions,
            currentMediaSourceId = currentMediaSourceId,
            recommendedMediaSourceId = recommendedMediaSourceId,
            recommendedVersionLabel = recommendedVersionLabel
        )
        _torrentOverlayState.value = current.copy(
            state = if (unavailable) "UNAVAILABLE" else "ERROR",
            isError = true,
            isUnavailable = unavailable,
            statusText = displayMessage,
            errorMessage = displayMessage,
            recommendedMediaSourceId = recommendedMediaSourceId ?: current.recommendedMediaSourceId,
            recommendedVersionLabel = recommendedVersionLabel ?: current.recommendedVersionLabel
        )
    }

    private fun updateTorrentOverlay(
        playableId: String,
        title: String,
        backdropUrl: String?,
        status: TodTorrentStatusDto?,
        availableVersions: List<JellyfinMediaSourceDto> = emptyList(),
        currentMediaSourceId: String? = null,
        recommendedMediaSourceId: String? = null,
        recommendedVersionLabel: String? = null
    ) {
        if (status == null) {
            _torrentOverlayState.value = TorrentOverlayUiState(
                itemId = playableId,
                title = title,
                backdropUrl = backdropUrl,
                state = "COLD",
                statusText = appContext.getString(R.string.torrent_preparing),
                availableVersions = availableVersions,
                currentMediaSourceId = currentMediaSourceId,
                recommendedMediaSourceId = null,
                recommendedVersionLabel = null
            )
            return
        }

        val buffer = torrentBufferInfo(
            bufferBytes = status.bufferBytes,
            downloadedBytes = status.downloadedBytes,
            sizeBytes = status.sizeBytes ?: 0L,
            progress = status.safeProgress,
            bufferRequired = status.bufferRequired,
            speedBps = status.safeSpeedBps,
            streamReady = status.streamReady
        )

        val speedBps = status.safeSpeedBps
        val seeds = status.safeSeeds
        val peers = status.safePeers
        val now = System.currentTimeMillis()

        if (buffer.isZeroProgress && (status.state.equals("DOWNLOADING", ignoreCase = true) || status.state.equals("COLD", ignoreCase = true))) {
            if (torrentZeroProgressStartMs == null) {
                torrentZeroProgressStartMs = now
            }
        } else {
            torrentZeroProgressStartMs = null
        }

        val isZeroProgressFor10s = torrentZeroProgressStartMs != null && (now - torrentZeroProgressStartMs!!) >= 10_000L

        val isSwitching = status.playbackState.equals("switching", ignoreCase = true) ||
            (!status.streamSwitchReason.isNullOrBlank() && !status.streamReady && status.safeProgress <= 0f)

        val statusText = when {
            status.streamReady -> appContext.getString(R.string.torrent_buffer_ready)
            isSwitching -> appContext.getString(R.string.torrent_searching_alternatives)
            isZeroProgressFor10s -> appContext.getString(R.string.torrent_connecting_peers)
            status.state.equals("COLD", ignoreCase = true) -> appContext.getString(R.string.torrent_preparing)
            status.state.equals("DOWNLOADING", ignoreCase = true) && speedBps == 0L -> appContext.getString(R.string.torrent_starting_download)
            status.state.equals("DOWNLOADING", ignoreCase = true) -> appContext.getString(R.string.torrent_buffering)
            status.state.equals("PAUSED", ignoreCase = true) -> appContext.getString(R.string.torrent_paused)
            status.state.equals("SEEDING", ignoreCase = true) || status.state.equals("AVAILABLE", ignoreCase = true) -> appContext.getString(R.string.torrent_ready)
            status.state.equals("ERROR", ignoreCase = true) -> appContext.getString(R.string.torrent_prepare_failed)
            status.state.equals("UNAVAILABLE", ignoreCase = true) -> unavailableOverlayMessage(status.reason, recommendedVersionLabel)
            else -> appContext.getString(R.string.torrent_preparing)
        }

        val isUnavailable = status.state.equals("UNAVAILABLE", ignoreCase = true)
        val isError = status.state.equals("ERROR", ignoreCase = true)
        val offerQuickAlternative = shouldOfferQuickAlternative(
            isError = isError,
            isUnavailable = isUnavailable,
            isZeroProgressFor10s = isZeroProgressFor10s,
            recommendedMediaSourceId = recommendedMediaSourceId
        )

        _torrentOverlayState.value = TorrentOverlayUiState(
            itemId = playableId,
            title = title,
            backdropUrl = backdropUrl,
            state = status.state,
            progress = buffer.progress,
            downloadedBytes = buffer.displayedBytes,
            targetBufferBytes = buffer.targetBytes,
            speedBps = speedBps,
            etaSeconds = buffer.etaSeconds,
            seeds = seeds,
            peers = peers,
            streamReady = status.streamReady,
            quality = status.quality,
            audio = status.audio,
            statusText = statusText,
            isZeroProgressFor10s = isZeroProgressFor10s,
            isError = isError,
            isUnavailable = isUnavailable,
            errorMessage = if (isError || isUnavailable) statusText else null,
            availableVersions = availableVersions,
            currentMediaSourceId = currentMediaSourceId,
            recommendedMediaSourceId = if (offerQuickAlternative) recommendedMediaSourceId else null,
            recommendedVersionLabel = if (offerQuickAlternative) recommendedVersionLabel else null
        )
    }

    private fun startOnDemandGenerationWatch(
        playableId: String,
        releaseId: Long? = null,
        watchGeneration: Boolean = true
    ) {
        generationJob?.cancel()
        generationJob = viewModelScope.launch {
            var pollTick = 0
            val leaseDeviceId = DeviceUtils.cachedDeviceId ?: "MedusaTV"
            while (isActive && !sessionFinished) {
                delay(5_000L)
                pollTick++
                if (jellyfinBaseUrl.isBlank() || jellyfinAuthHeader.isBlank()) continue
                val api = NetworkClientFactory.createJellyfinService(jellyfinBaseUrl, JellyfinApiService::class.java)
                if (medusaLeaseSupported && pollTick % 4 == 0) {
                    runCatching {
                        api.leaseMedusaItem(
                            authHeader = jellyfinAuthHeader,
                            deviceId = leaseDeviceId,
                            itemId = playableId
                        )
                    }
                }
                if (!watchGeneration) continue
                runCatching {
                    api.getMedusaStatus(
                        authHeader = jellyfinAuthHeader,
                        itemId = playableId,
                        releaseId = releaseId,
                        device = activeDeviceCapabilitiesJson
                    )
                }.onSuccess { response ->
                    if (!response.isSuccessful) return@onSuccess
                    val status = response.body()?.status ?: return@onSuccess
                    if (sessionFinished || currentPlayableId != playableId) return@onSuccess
                    val generation = status.streamGeneration
                    if (
                        onDemandStreamGeneration != null &&
                        generation != null &&
                        generation != onDemandStreamGeneration
                    ) {
                        onDemandRecoveryAttempts = 0
                        restartOnDemandPlayback(status)
                    } else if (generation != null) {
                        onDemandStreamGeneration = generation
                    }
                }
            }
        }
    }

    private fun restartOnDemandPlayback(
        status: TodTorrentStatusDto,
        resumePositionMs: Long? = null
    ) {
        if (sessionFinished) return
        val reason = status.streamSwitchReason
        val switchMessage = when (reason) {
            "no_contiguous_buffer" -> appContext.getString(R.string.torrent_switch_no_start)
            "slow_swarm" -> appContext.getString(R.string.torrent_switch_slow)
            "buffer_stalled" -> appContext.getString(R.string.torrent_switch_stalled)
            else -> appContext.getString(R.string.torrent_switching_version)
        }
        generationJob?.cancel()
        generationJob = null
        _streamInfo.value = null
        _torrentOverlayState.value = TorrentOverlayUiState(
            itemId = currentPlayableId,
            title = currentPlayableTitle.ifBlank { nowPlaying?.title ?: "" },
            backdropUrl = currentPlayableBackdropUrl ?: nowPlaying?.backdropUrl,
            state = "COLD",
            statusText = switchMessage,
            isError = false,
            isUnavailable = false,
            currentMediaSourceId = activeMediaSourceId.takeIf { it.isNotBlank() }
        )
        onDemandStreamGeneration = status.streamGeneration
        val resumeAt = resumePositionMs?.takeIf { it > 0L } ?: lastReportedPositionMs.takeIf { it > 0L }
        // loadStreamUrl ya cancela y reemplaza su propio loadStreamJob: un launch exterior
        // añadía un segundo coroutine sin seguimiento en cada cambio de generación del addon.
        loadStreamUrl(
            itemId = currentPlayableId,
            preferredMediaSourceId = activeMediaSourceId.takeIf { it.isNotBlank() },
            reuseSessionId = true,
            resumePositionMs = resumeAt,
            isAutoResume = true
        )
    }

    private data class ResolvedPlayableDetail(
        val playableId: String,
        val startTicks: Long,
        val itemDto: JellyfinItemDto?
    )

    private suspend fun resolveInitialPlayableTarget(
        api: JellyfinApiService,
        authHeader: String,
        userId: String,
        itemId: String,
        entity: tv.medusa.app.data.local.db.JellyfinMediaEntity?
    ): Pair<String, Long> {
        if (!isContainerMediaType(entity?.type)) {
            return itemId to (entity?.playbackPositionTicks ?: 0L)
        }
        return resolvePlayableContainerId(
            api = api,
            authHeader = authHeader,
            userId = userId,
            containerId = itemId,
            containerType = entity?.type,
            knownSeriesId = entity?.seriesId,
            knownSeasonNumber = if (entity?.type.equals("Season", ignoreCase = true)) {
                entity?.episodeNumber ?: entity?.seasonNumber
            } else {
                entity?.seasonNumber
            }
        )
    }

    private suspend fun ensurePlayableDetail(
        api: JellyfinApiService,
        authHeader: String,
        userId: String,
        playableId: String,
        startTicks: Long,
        itemDto: JellyfinItemDto?
    ): ResolvedPlayableDetail {
        if (itemDto == null || !isContainerMediaType(itemDto.type)) {
            return ResolvedPlayableDetail(playableId, startTicks, itemDto)
        }
        _earlyResumePromptMs.value = null
        val resolved = resolvePlayableContainerId(
            api = api,
            authHeader = authHeader,
            userId = userId,
            containerId = itemDto.id,
            containerType = itemDto.type,
            knownSeriesId = itemDto.seriesId,
            knownSeasonNumber = itemDto.indexNumber
        )
        if (resolved.first == playableId) {
            return ResolvedPlayableDetail(playableId, startTicks, itemDto)
        }
        val resolvedDto = runCatching {
            api.getItemDetail(authHeader = authHeader, userId = userId, itemId = resolved.first)
        }.getOrNull() ?: itemDto
        return ResolvedPlayableDetail(resolved.first, resolved.second, resolvedDto)
    }

    /**
     * Resuelve un contenedor de Jellyfin (`Series` o `Season`) al episodio reproducible
     * correspondiente y sus ticks de reanudación reales.
     */
    private suspend fun resolvePlayableContainerId(
        api: JellyfinApiService,
        authHeader: String,
        userId: String,
        containerId: String,
        containerType: String?,
        knownSeriesId: String?,
        knownSeasonNumber: Int?
    ): Pair<String, Long> {
        return try {
            if (containerType.equals("Season", ignoreCase = true)) {
                var seriesId = knownSeriesId?.takeIf { it.isNotBlank() }
                var seasonNumber = knownSeasonNumber
                if (seriesId == null || seasonNumber == null) {
                    val seasonDto = runCatching {
                        api.getItemDetail(authHeader = authHeader, userId = userId, itemId = containerId)
                    }.getOrNull()
                    if (seriesId == null) seriesId = seasonDto?.seriesId?.takeIf { it.isNotBlank() }
                    if (seasonNumber == null) seasonNumber = seasonDto?.indexNumber
                }
                if (seriesId != null) {
                    val seasonEpisodes = runCatching {
                        api.getEpisodesForSeries(
                            authHeader = authHeader,
                            seriesId = seriesId,
                            userId = userId,
                            seasonId = containerId
                        ).items
                    }.getOrDefault(emptyList())
                    val nextUpItems = runCatching {
                        api.getNextUpItems(authHeader = authHeader, userId = userId, seriesId = seriesId).items
                    }.getOrDefault(emptyList())
                    val chosen = selectPlayableEpisodeForSeason(
                        seasonEpisodes = seasonEpisodes,
                        nextUpItems = nextUpItems,
                        seasonNumber = seasonNumber
                    )
                    if (chosen != null) {
                        val ticks = chosen.userData?.playbackPositionTicks ?: 0L
                        Log.i("PlayerViewModel", "Resolved Season $containerId (series=$seriesId) -> Episode ${chosen.id}")
                        return chosen.id to ticks
                    }
                    // Último recurso: primer episodio disponible de la serie
                    val anyEp = runCatching {
                        api.getEpisodesForSeries(authHeader = authHeader, seriesId = seriesId, userId = userId).items.firstOrNull()
                    }.getOrNull()
                    if (anyEp != null) {
                        return anyEp.id to (anyEp.userData?.playbackPositionTicks ?: 0L)
                    }
                }
                containerId to 0L
            } else {
                val nextEp = runCatching {
                    api.getNextUpItems(authHeader = authHeader, userId = userId, seriesId = containerId).items.firstOrNull()
                }.getOrNull()
                if (nextEp != null) {
                    nextEp.id to (nextEp.userData?.playbackPositionTicks ?: 0L)
                } else {
                    val firstEp = runCatching {
                        api.getEpisodesForSeries(authHeader = authHeader, seriesId = containerId, userId = userId).items.firstOrNull()
                    }.getOrNull()
                    if (firstEp != null) {
                        firstEp.id to (firstEp.userData?.playbackPositionTicks ?: 0L)
                    } else {
                        containerId to 0L
                    }
                }
            }
        } catch (e: Exception) {
            Log.w("PlayerViewModel", "Failed resolving container $containerType $containerId: ${e.message}")
            containerId to 0L
        }
    }

    private data class PlaybackInfoFetchResult(
        val result: Result<tv.medusa.app.data.remote.jellyfin.JellyfinPlaybackInfoResponse?>,
        val timedOut: Boolean
    )

    private suspend fun fetchPlaybackInfoBounded(
        api: JellyfinApiService,
        authHeader: String,
        itemId: String,
        userId: String,
        startTimeTicks: Long,
        enableDirectPlay: Boolean,
        enableDirectStream: Boolean,
        enableTranscoding: Boolean,
        request: JellyfinPlaybackInfoRequest,
        hasFallbackSources: Boolean
    ): PlaybackInfoFetchResult {
        val timeoutMs = resolvePlaybackInfoTimeoutMs(hasFallbackSources)
        if (timeoutMs == null) {
            return PlaybackInfoFetchResult(
                result = runCatching {
                    api.getPlaybackInfo(
                        authHeader = authHeader,
                        itemId = itemId,
                        userId = userId,
                        startTimeTicks = startTimeTicks,
                        enableDirectPlay = enableDirectPlay,
                        enableDirectStream = enableDirectStream,
                        enableTranscoding = enableTranscoding,
                        request = request
                    )
                },
                timedOut = false
            )
        }
        return try {
            val response = kotlinx.coroutines.withTimeoutOrNull(timeoutMs) {
                api.getPlaybackInfo(
                    authHeader = authHeader,
                    itemId = itemId,
                    userId = userId,
                    startTimeTicks = startTimeTicks,
                    enableDirectPlay = enableDirectPlay,
                    enableDirectStream = enableDirectStream,
                    enableTranscoding = enableTranscoding,
                    request = request
                )
            }
            if (response == null) {
                Log.w("PlayerViewModel", "PlaybackInfo timed out after ${timeoutMs}ms for $itemId; using ItemDetail fallback")
                PlaybackInfoFetchResult(Result.success(null), timedOut = true)
            } else {
                PlaybackInfoFetchResult(Result.success(response), timedOut = false)
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            PlaybackInfoFetchResult(Result.failure(e), timedOut = false)
        }
    }
}

