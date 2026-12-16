package tv.medusa.app.data.repository

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import tv.medusa.app.data.remote.NetworkClientFactory
import tv.medusa.app.data.remote.medusa.MedusaConfigDto
import tv.medusa.app.data.remote.medusa.MedusaLibraryChangesDto
import tv.medusa.app.data.remote.medusa.MedusaSyncApiService
import tv.medusa.app.data.remote.medusa.RecommendationCreateRequestDto
import tv.medusa.app.data.remote.medusa.RecommendationCreateResponseDto
import tv.medusa.app.data.remote.medusa.RecommendationIdsRequestDto
import tv.medusa.app.data.remote.medusa.RecommendationInboxResponseDto
import tv.medusa.app.data.remote.medusa.RecommendationItemDto
import tv.medusa.app.data.remote.medusa.RecommendationNotifiedResponseDto
import tv.medusa.app.data.remote.medusa.RecommendationTargetsResponseDto
import tv.medusa.app.data.remote.medusa.TraktCredentialsDto
import tv.medusa.app.data.remote.medusa.TraktCredentialsUploadDto
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap

/**
 * Acceso a la configuración compartida del plugin Medusa instalado en el servidor Jellyfin.
 *
 * La app funciona igual si el plugin no está presente: todos los métodos devuelven `Result` y
 * los fallos de red se ignoran (fail-open), de modo que el modo local sigue operativo.
 */
object MedusaSyncRepository {

    private val recommendationsSupportCache = TtlCache<String, Boolean>(defaultTtlMillis = 5 * 60 * 1000L)
    private val activeRecommendationIdsByItem = ConcurrentHashMap<String, List<String>>()
    private val activeUnreadByRecommendationId = ConcurrentHashMap<String, Boolean>()
    private val snapshotLock = Any()
    @Volatile
    private var activeSnapshotScopeKey: String? = null

    private val _onRecommendationsChanged = MutableSharedFlow<Unit>(extraBufferCapacity = 32)
    val onRecommendationsChanged = _onRecommendationsChanged.asSharedFlow()

    private fun api(serverUrl: String): MedusaSyncApiService {
        val baseUrl = "${NetworkClientFactory.normalizeUrl(serverUrl)}/Medusa/"
        return NetworkClientFactory.createService(baseUrl, MedusaSyncApiService::class.java)
    }

    suspend fun getConfig(serverUrl: String, token: String): Result<MedusaConfigDto> = runCatching {
        api(serverUrl).getConfig(buildJellyfinAuthHeader(token = token))
    }

    suspend fun getTraktCredentials(serverUrl: String, token: String): Result<TraktCredentialsDto> =
        runCatching {
            api(serverUrl).getTraktCredentials(buildJellyfinAuthHeader(token = token))
        }

    suspend fun saveTraktCredentials(
        serverUrl: String,
        token: String,
        dto: TraktCredentialsUploadDto
    ): Result<TraktCredentialsDto> = runCatching {
        api(serverUrl).saveTraktCredentials(buildJellyfinAuthHeader(token = token), dto)
    }

    suspend fun deleteTraktCredentials(serverUrl: String, token: String): Result<Unit> = runCatching {
        api(serverUrl).deleteTraktCredentials(buildJellyfinAuthHeader(token = token))
    }

    suspend fun getLibraryChanges(
        serverUrl: String,
        token: String,
        since: Long = 0L,
        instanceId: String? = null
    ): Result<MedusaLibraryChangesDto> = runCatching {
        api(serverUrl).getLibraryChanges(
            authHeader = buildJellyfinAuthHeader(token = token),
            since = since,
            instanceId = instanceId
        )
    }

    suspend fun supportsRecommendations(serverUrl: String, forceRefresh: Boolean = false): Boolean {
        val key = NetworkClientFactory.normalizeUrl(serverUrl)
        if (key.isBlank()) return false
        if (!forceRefresh) {
            recommendationsSupportCache.get(key)?.let { return it }
        }
        val supported = runCatching { api(serverUrl).getCapabilities().supportsRecommendations }.getOrDefault(false)
        recommendationsSupportCache.put(key, supported)
        return supported
    }

    fun cacheRecommendationsSupport(serverUrl: String, supported: Boolean) {
        val key = NetworkClientFactory.normalizeUrl(serverUrl)
        if (key.isNotBlank()) {
            recommendationsSupportCache.put(key, supported)
        }
    }

    suspend fun getRecommendationTargets(
        serverUrl: String,
        token: String
    ): Result<RecommendationTargetsResponseDto> = runCatching {
        api(serverUrl).getRecommendationTargets(buildJellyfinAuthHeader(token = token))
    }

    suspend fun createRecommendation(
        serverUrl: String,
        token: String,
        toUserIds: List<String>,
        itemId: String,
        note: String?
    ): Result<RecommendationCreateResponseDto> = runCatching {
        api(serverUrl).createRecommendation(
            authHeader = buildJellyfinAuthHeader(token = token),
            body = RecommendationCreateRequestDto(
                toUserIds = toUserIds,
                itemId = itemId,
                note = note?.trim()?.takeIf { it.isNotEmpty() }
            )
        )
    }

    suspend fun getRecommendationsInbox(
        serverUrl: String,
        token: String
    ): Result<RecommendationInboxResponseDto> = runCatching {
        api(serverUrl).getRecommendationsInbox(buildJellyfinAuthHeader(token = token)).also { inbox ->
            updateActiveInboxSnapshot(serverUrl, token, inbox.items)
        }
    }

    suspend fun markRecommendationsNotified(
        serverUrl: String,
        token: String,
        ids: List<String>
    ): Result<RecommendationNotifiedResponseDto> = runCatching {
        if (ids.isEmpty()) return@runCatching RecommendationNotifiedResponseDto(updated = 0)
        api(serverUrl).markRecommendationsNotified(
            authHeader = buildJellyfinAuthHeader(token = token),
            body = RecommendationIdsRequestDto(ids = ids)
        ).also {
            _onRecommendationsChanged.tryEmit(Unit)
        }
    }

    suspend fun markRecommendationRead(
        serverUrl: String,
        token: String,
        recommendationId: String
    ): Result<RecommendationItemDto> = runCatching {
        api(serverUrl).markRecommendationRead(
            authHeader = buildJellyfinAuthHeader(token = token),
            recommendationId = recommendationId
        ).also {
            activeUnreadByRecommendationId[recommendationId] = false
            _onRecommendationsChanged.tryEmit(Unit)
        }
    }

    suspend fun markRecommendationsReadForItem(
        serverUrl: String,
        token: String,
        itemId: String
    ) {
        val scopeKey = snapshotScopeKey(serverUrl, token)
        val recIds = synchronized(snapshotLock) {
            if (activeSnapshotScopeKey != scopeKey) return
            activeRecommendationIdsByItem[itemId].orEmpty()
        }
        for (recId in recIds) {
            if (activeUnreadByRecommendationId[recId] == true) {
                markRecommendationRead(serverUrl, token, recId)
            }
        }
    }

    suspend fun deleteRecommendation(
        serverUrl: String,
        token: String,
        recommendationId: String
    ): Result<Unit> = runCatching {
        api(serverUrl).deleteRecommendation(
            authHeader = buildJellyfinAuthHeader(token = token),
            recommendationId = recommendationId
        ).also {
            removeFromLocalSnapshot(recommendationId)
            _onRecommendationsChanged.tryEmit(Unit)
        }
    }

    /**
     * Auto-oculta en el servidor y en la Home las recomendaciones asociadas al ítem
     * reproducido (o a su serie padre si se reproduce un episodio).
     */
    suspend fun consumeRecommendationsForMedia(
        serverUrl: String,
        token: String,
        itemId: String,
        seriesId: String? = null
    ) {
        if (serverUrl.isBlank() || token.isBlank()) return
        val scopeKey = snapshotScopeKey(serverUrl, token)
        val candidateIds = synchronized(snapshotLock) {
            if (activeSnapshotScopeKey != scopeKey) return
            buildSet {
                addAll(activeRecommendationIdsByItem[itemId].orEmpty())
                if (!seriesId.isNullOrBlank()) {
                    addAll(activeRecommendationIdsByItem[seriesId].orEmpty())
                }
            }
        }
        if (candidateIds.isEmpty()) return

        var anyRemoved = false
        for (recId in candidateIds) {
            val result = runCatching {
                api(serverUrl).deleteRecommendation(
                    authHeader = buildJellyfinAuthHeader(token = token),
                    recommendationId = recId
                )
            }
            if (result.isSuccess) {
                removeFromLocalSnapshot(recId)
                anyRemoved = true
            }
        }
        if (anyRemoved) {
            _onRecommendationsChanged.tryEmit(Unit)
        }
    }

    fun clearRecommendationsSnapshot() {
        synchronized(snapshotLock) {
            activeSnapshotScopeKey = null
            activeRecommendationIdsByItem.clear()
            activeUnreadByRecommendationId.clear()
        }
    }

    private fun updateActiveInboxSnapshot(serverUrl: String, token: String, items: List<RecommendationItemDto>) {
        val scopeKey = snapshotScopeKey(serverUrl, token)
        synchronized(snapshotLock) {
            activeSnapshotScopeKey = scopeKey
            activeRecommendationIdsByItem.clear()
            activeUnreadByRecommendationId.clear()
            items.groupBy { it.itemId }.forEach { (itemId, recs) ->
                if (itemId.isNotBlank()) {
                    activeRecommendationIdsByItem[itemId] = recs.map { it.id }
                }
            }
            items.forEach { rec ->
                activeUnreadByRecommendationId[rec.id] = rec.status.equals("unread", ignoreCase = true)
            }
        }
    }

    private fun removeFromLocalSnapshot(recommendationId: String) {
        synchronized(snapshotLock) {
            activeUnreadByRecommendationId.remove(recommendationId)
            for ((itemId, ids) in activeRecommendationIdsByItem.entries) {
                if (ids.contains(recommendationId)) {
                    val remaining = ids.filterNot { it == recommendationId }
                    if (remaining.isEmpty()) {
                        activeRecommendationIdsByItem.remove(itemId)
                    } else {
                        activeRecommendationIdsByItem[itemId] = remaining
                    }
                }
            }
        }
    }

    private fun snapshotScopeKey(serverUrl: String, token: String): String {
        val normalized = NetworkClientFactory.normalizeUrl(serverUrl)
        val digest = MessageDigest.getInstance("SHA-256")
            .digest("$normalized|$token".toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }
}
