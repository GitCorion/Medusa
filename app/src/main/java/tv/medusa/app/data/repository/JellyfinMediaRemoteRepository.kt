package tv.medusa.app.data.repository

import android.content.Context
import android.util.Log
import tv.medusa.app.data.local.db.JellyfinDao
import tv.medusa.app.data.local.db.JellyfinMediaEntity
import tv.medusa.app.data.local.db.preserveKnownLastPlayedDate
import tv.medusa.app.data.local.db.preserveKnownLastPlayedDates
import tv.medusa.app.R
import tv.medusa.app.data.remote.NetworkClientFactory
import tv.medusa.app.data.remote.jellyfin.JellyfinApiService
import tv.medusa.app.data.remote.jellyfin.JellyfinItemDto
import tv.medusa.app.data.remote.jellyfin.JellyfinPersonDto
import tv.medusa.app.data.remote.jellyfin.parseIsoToEpochMs
import tv.medusa.app.domain.model.EpisodeItem
import tv.medusa.app.domain.model.SeasonItem
import tv.medusa.app.domain.model.SeriesEpisodeStats
import tv.medusa.app.util.JellyfinImageUtils
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope

/**
 * Lecturas/escrituras contra el servidor Jellyfin que además refrescan la caché local.
 *
 * Extraído de `MediaRepository`. Agrupa las consultas puntuales (continuar viendo,
 * últimos, detalle, episodios, temporadas, colecciones, búsqueda) y el marcado de
 * favorito/visto. Los métodos de sincronización masiva viven en `MediaSyncRepository`.
 */
class JellyfinMediaRemoteRepository(
    private val jellyfinDao: JellyfinDao,
    private val accessPolicy: MediaAccessPolicy,
    private val localMediaRepository: LocalMediaRepository,
    private val appContext: Context? = null
) {

    /**
     * Persiste entidades manteniendo fechas/duraciones/favoritos ya conocidos en Room y
     * sincronizando `allowed_media_ids` (si está sembrada) para que nuevos ítems no queden ocultos.
     */
    private suspend fun persistWithAccess(
        userId: String,
        entities: List<JellyfinMediaEntity>,
        alreadyPreserved: Boolean = false,
        nowMs: Long = System.currentTimeMillis()
    ): List<JellyfinMediaEntity> {
        if (entities.isEmpty()) return emptyList()
        val toSave = if (alreadyPreserved) entities else jellyfinDao.preserveKnownLastPlayedDates(entities, nowMs = nowMs)
        jellyfinDao.insertOrUpdateAll(toSave)
        accessPolicy.addAllowedIdsIfSeeded(userId, toSave.map { it.id })
        return toSave
    }

    suspend fun searchAndCache(
        serverUrl: String,
        userId: String,
        token: String,
        title: String,
        year: Int? = null,
        tmdbId: String? = null,
        imdbId: String? = null
    ): JellyfinMediaEntity? {
        // 1. Check local Room database first
        val local = localMediaRepository.findLocal(tmdbId = tmdbId, imdbId = imdbId, title = title, year = year)
        if (local != null) return local

        // 2. Query remote Jellyfin with fast indexed search
        return runCatching {
            val api = NetworkClientFactory.createJellyfinService(serverUrl, JellyfinApiService::class.java)
            val authHeader = buildJellyfinAuthHeader(token = token)
            val cleanTitle = title.trim()
                .substringBefore(":")
                .substringBefore("-")
                .trim()
            if (cleanTitle.isEmpty()) return null

            val response = api.searchLibraryItems(
                authHeader = authHeader,
                userId = userId,
                searchTerm = cleanTitle,
                limit = 5
            )

            val matches = response.items.map { it.toEntity() }
            persistWithAccess(userId, matches)

            matches.firstOrNull { entity ->
                val titleMatch = entity.title.contains(cleanTitle, ignoreCase = true) ||
                        cleanTitle.contains(entity.title, ignoreCase = true)
                val yearMatch = year == null || entity.productionYear == null || Math.abs(entity.productionYear - year) <= 1
                val idMatch = (tmdbId != null && entity.tmdbId == tmdbId) || (imdbId != null && entity.imdbId == imdbId)
                idMatch || (titleMatch && yearMatch)
            } ?: matches.firstOrNull()
        }.getOrNull()
    }

    suspend fun searchRemoteAndCache(
        serverUrl: String,
        userId: String,
        token: String,
        query: String,
        limit: Int = 30
    ): Result<List<JellyfinMediaEntity>> {
        val cleanQuery = query.trim()
        if (serverUrl.isBlank() || userId.isBlank() || token.isBlank() || cleanQuery.isBlank()) {
            return Result.success(emptyList())
        }
        return runCatching {
            val api = NetworkClientFactory.createJellyfinService(serverUrl, JellyfinApiService::class.java)
            val authHeader = buildJellyfinAuthHeader(token = token)
            val response = api.searchLibraryItems(
                authHeader = authHeader,
                userId = userId,
                searchTerm = cleanQuery,
                limit = limit
            )
            val matches = response.items.map { it.toEntity() }
            persistWithAccess(userId, matches)
            matches
        }
    }

    suspend fun getUserViews(serverUrl: String, userId: String, token: String): Result<List<JellyfinItemDto>> {
        return runCatching {
            val api = NetworkClientFactory.createJellyfinService(serverUrl, JellyfinApiService::class.java)
            val authHeader = buildJellyfinAuthHeader(token = token)
            api.getUserViews(authHeader = authHeader, userId = userId).items
        }
    }

    suspend fun getContinueWatching(serverUrl: String, userId: String, token: String): Result<List<JellyfinMediaEntity>> {
        val cacheKey = "$serverUrl-$userId"
        MediaCaches.serverContinueWatchingCache.get(cacheKey)?.let { return Result.success(it) }

        // Single-flight: el feed de la Home y el refresco al volver a la pantalla coinciden aquí en
        // los primeros milisegundos y el segundo no ve la caché (aún vacía). Antes eso eran dos
        // consultas contra el servidor para lo mismo (Resume + NextUp).
        return MediaCaches.remoteFetchFlight.run("continueWatching|$cacheKey") {
            fetchContinueWatching(serverUrl, userId, token, cacheKey)
        }
    }

    private suspend fun fetchContinueWatching(
        serverUrl: String,
        userId: String,
        token: String,
        cacheKey: String
    ): Result<List<JellyfinMediaEntity>> {
        return runCatching {
            val api = NetworkClientFactory.createJellyfinService(serverUrl, JellyfinApiService::class.java)
            val authHeader = buildJellyfinAuthHeader(token = token)

            coroutineScope {
                val resumeDeferred = async {
                    runCatching {
                        api.getResumeItems(authHeader = authHeader, userId = userId, limit = CONTINUE_WATCHING_REMOTE_LIMIT).items.map { it.toEntity() }
                    }
                }
                val nextUpDeferred = async {
                    runCatching {
                        api.getNextUpItems(authHeader = authHeader, userId = userId, limit = CONTINUE_WATCHING_REMOTE_LIMIT).items.map { it.toEntity() }
                    }
                }
                val recentlyPlayedDeferred = async {
                    runCatching {
                        api.getRecentlyPlayedItems(authHeader = authHeader, userId = userId, limit = 50).items.map { it.toEntity() }
                    }.getOrDefault(emptyList())
                }

                val resumeResult = resumeDeferred.await()
                val nextUpResult = nextUpDeferred.await()
                val recentlyPlayedEntities = recentlyPlayedDeferred.await()

                if (resumeResult.isFailure && nextUpResult.isFailure) {
                    throw resumeResult.exceptionOrNull()
                        ?: nextUpResult.exceptionOrNull()
                        ?: IllegalStateException("Failed to fetch continue watching")
                }

                val resumeEntities = resumeResult.getOrDefault(emptyList())
                    .filter { it.isContinueWatchingPlayable() && !it.isPlayed }
                val nextUpEntities = nextUpResult.getOrDefault(emptyList())
                    .filter { it.isContinueWatchingPlayable() && !it.isPlayed }

                // Fechas reales por serie: las que traen los propios "Continuar viendo" (Resume),
                // las de los capítulos recién terminados (RecentlyPlayed) y las guardadas en Room.
                val seriesMissingDate = nextUpEntities
                    .mapNotNull { it.seriesId }
                    .distinct()
                    .filter { seriesId ->
                        resumeEntities.none { it.seriesId == seriesId && it.lastPlayedTicks > 0L } &&
                        recentlyPlayedEntities.none { (it.seriesId ?: it.id) == seriesId && it.lastPlayedTicks > 0L }
                    }
                val knownFromDb = if (seriesMissingDate.isEmpty()) {
                    emptyMap()
                } else {
                    jellyfinDao.getKnownSeriesLastPlayedTicks(seriesMissingDate).associate { it.id to it.lastPlayedTicks }
                }
                val seriesDates = seriesLastPlayedDates(
                    resume = resumeEntities,
                    nextUp = nextUpEntities,
                    recentlyPlayed = recentlyPlayedEntities,
                    knownFromDb = knownFromDb,
                    allowSyntheticPriority = false
                )

                // Deduplicar por id dando prioridad a Resume ("Seguir viendo") para que NextUp
                // ("A continuación") nunca sobrescriba en Room el episodio a medias.
                val uniqueToPersist = (resumeEntities + nextUpEntities).distinctBy { it.id }

                // Guardar en Room con la fecha real (propia o heredada de la serie) y sin pisar con un
                // 0 la que ya hubiera: `insertOrUpdateAll` es un REPLACE.
                val toPersist = jellyfinDao.preserveKnownLastPlayedDates(
                    continueWatchingEntitiesToPersist(uniqueToPersist, seriesDates)
                )
                persistWithAccess(userId, toPersist, alreadyPreserved = true)

                // Si ambas consultas al servidor tuvieron éxito, limpiar episodios/ítems obsoletos
                // de Continuar viendo local (p. ej. capítulos vistos o quitados desde otro cliente).
                if (resumeResult.isSuccess && nextUpResult.isSuccess) {
                    val activeIds = uniqueToPersist.map { it.id }.distinct()
                    if (activeIds.isEmpty()) {
                        jellyfinDao.clearAllContinueWatchingLocal()
                    } else if (resumeEntities.size < CONTINUE_WATCHING_REMOTE_LIMIT &&
                        nextUpEntities.size < CONTINUE_WATCHING_REMOTE_LIMIT
                    ) {
                        jellyfinDao.clearStaleContinueWatchingExcept(activeIds.take(500))
                    } else {
                        val activeSeriesIds = uniqueToPersist.mapNotNull { it.seriesId }.distinct()
                        if (activeSeriesIds.isNotEmpty() && activeIds.size <= 400) {
                            activeSeriesIds.chunked(400).forEach { seriesBatch ->
                                jellyfinDao.clearStaleEpisodesForSeries(seriesBatch, activeIds)
                            }
                        }
                    }
                }

                // La fecha sintética "ahora" solo existe en memoria para ordenar NextUp al frente.
                val displaySeriesDates = seriesLastPlayedDates(
                    resume = resumeEntities,
                    nextUp = nextUpEntities,
                    recentlyPlayed = recentlyPlayedEntities,
                    knownFromDb = knownFromDb,
                    allowSyntheticPriority = true
                )
                val deduplicated = mergeContinueWatching(resumeEntities, nextUpEntities, displaySeriesDates)
                    .deduplicateMediaEntities()
                if (deduplicated.isNotEmpty()) {
                    MediaCaches.serverContinueWatchingCache.put(cacheKey, deduplicated)
                }
                deduplicated
            }
        }
    }

    suspend fun getNextUp(serverUrl: String, userId: String, token: String): Result<List<JellyfinMediaEntity>> {
        return runCatching {
            val api = NetworkClientFactory.createJellyfinService(serverUrl, JellyfinApiService::class.java)
            val authHeader = buildJellyfinAuthHeader(token = token)
            val response = api.getNextUpItems(authHeader = authHeader, userId = userId)
            val entities = response.items.map { it.toEntity() }
            persistWithAccess(userId, entities)
            entities.deduplicateMediaEntities()
        }
    }

    suspend fun getLatest(serverUrl: String, userId: String, token: String): Result<List<JellyfinMediaEntity>> {
        val cacheKey = "$serverUrl-$userId"
        MediaCaches.serverLatestCache.get(cacheKey)?.let { return Result.success(it) }

        return MediaCaches.remoteFetchFlight.run("latest|$cacheKey") {
            fetchLatest(serverUrl, userId, token, cacheKey)
        }
    }

    private suspend fun fetchLatest(
        serverUrl: String,
        userId: String,
        token: String,
        cacheKey: String
    ): Result<List<JellyfinMediaEntity>> {
        return runCatching {
            val api = NetworkClientFactory.createJellyfinService(serverUrl, JellyfinApiService::class.java)
            val authHeader = buildJellyfinAuthHeader(token = token)
            // /Items ordenado por DateCreated DESC incluye todas las altas recientes con su fecha real;
            // /Users/{userId}/Items/Latest añade series que han recibido episodios nuevos, y la
            // consulta de episodios recientes aporta la fecha real del capítulo para que esas series
            // no queden enterradas bajo su antigua Series.DateCreated al reordenar.
            val (byDateCreatedRes, fromLatestRes, recentEpisodesRes) = coroutineScope {
                val dcDeferred = async {
                    runCatching {
                        api.getLibraryItems(
                            authHeader = authHeader,
                            userId = userId,
                            includeItemTypes = "Movie,Series",
                            recursive = true,
                            limit = 25,
                            sortBy = "DateCreated",
                            sortOrder = "Descending"
                        ).items.map { it.toEntity() }
                    }
                }
                val latestDeferred = async {
                    runCatching {
                        api.getLatestItems(authHeader = authHeader, userId = userId).map { it.toEntity() }
                    }
                }
                val epDeferred = async {
                    runCatching {
                        api.getLibraryItems(
                            authHeader = authHeader,
                            userId = userId,
                            includeItemTypes = "Episode",
                            fields = "DateCreated",
                            recursive = true,
                            limit = 50,
                            sortBy = "DateCreated",
                            sortOrder = "Descending"
                        ).items
                    }
                }
                Triple(dcDeferred.await(), latestDeferred.await(), epDeferred.await())
            }
            if (byDateCreatedRes.isFailure && fromLatestRes.isFailure) {
                throw byDateCreatedRes.exceptionOrNull()!!
            }

            val latestEpMsBySeries = HashMap<String, Long>()
            recentEpisodesRes.getOrDefault(emptyList()).forEach { ep ->
                val sId = ep.seriesId?.takeIf { it.isNotBlank() } ?: return@forEach
                val epMs = parseIsoToEpochMs(ep.dateCreated).takeIf { it > 0L } ?: return@forEach
                val prev = latestEpMsBySeries[sId] ?: 0L
                if (epMs > prev) latestEpMsBySeries[sId] = epMs
                MediaCaches.recordSeriesLatestEpisodeMs(sId, epMs)
            }

            val combinedBase = (byDateCreatedRes.getOrDefault(emptyList()) + fromLatestRes.getOrDefault(emptyList()))
                .filter { it.type.equals("Movie", ignoreCase = true) || it.type.equals("Series", ignoreCase = true) }
                .distinctBy { it.id }

            // Si una serie recibió episodios recientes pero quedó fuera de /Items/Latest (p. ej. ya vistos),
            // incorporarla desde Room para que no desaparezca por tener Series.DateCreated antigua.
            val presentIds = combinedBase.mapTo(HashSet()) { it.id }
            val missingSeriesIds = latestEpMsBySeries.keys.filter { it !in presentIds }
            val extraLocalSeries = if (missingSeriesIds.isNotEmpty()) {
                runCatching {
                    jellyfinDao.getItemsByIds(missingSeriesIds)
                        .filter { it.type.equals("Series", ignoreCase = true) }
                }.getOrDefault(emptyList())
            } else emptyList()

            persistWithAccess(userId, combinedBase)

            val deduplicated = (combinedBase + extraLocalSeries)
                .distinctBy { it.id }
                .map { entity ->
                    if (entity.type.equals("Series", ignoreCase = true)) {
                        val epMs = maxOf(
                            latestEpMsBySeries[entity.id] ?: 0L,
                            MediaCaches.getSeriesLatestEpisodeMs(entity.id) ?: 0L
                        )
                        val effectiveMs = maxOf(entity.dateCreatedMs ?: 0L, epMs).takeIf { it > 0L }
                        if (effectiveMs != null && effectiveMs != entity.dateCreatedMs) {
                            entity.copy(dateCreatedMs = effectiveMs)
                        } else entity
                    } else entity
                }
                .sortedWith(compareByDescending<JellyfinMediaEntity> { it.dateCreatedMs ?: 0L })
                .take(30)
                .deduplicateMediaEntities()
            // Solo cachear cuando la consulta ordenada por DateCreated tuvo éxito; si solo respondió
            // /Items/Latest (que omite ítems ya vistos), no congelar una lista incompleta 10 minutos.
            if (deduplicated.isNotEmpty() && byDateCreatedRes.isSuccess) {
                MediaCaches.serverLatestCache.put(cacheKey, deduplicated)
            }
            deduplicated
        }
    }

    suspend fun getItemDetail(serverUrl: String, userId: String, token: String, itemId: String): Result<JellyfinMediaEntity> {
        return runCatching {
            val local = jellyfinDao.getItemById(itemId)
            if (local != null && !local.overview.isNullOrBlank()) return@runCatching local
            val api = NetworkClientFactory.createJellyfinService(serverUrl, JellyfinApiService::class.java)
            val authHeader = buildJellyfinAuthHeader(token = token)
            val dto = api.getItemDetail(authHeader = authHeader, userId = userId, itemId = itemId)
            val entity = dto.toEntity()
            if (entity.title.isNotBlank()) {
                val mergedEntity = if (local != null) {
                    entity.copy(
                        overview = if (entity.overview.isNullOrBlank()) local.overview else entity.overview,
                        genres = if (entity.genres.isNullOrBlank()) local.genres else entity.genres,
                        officialRating = if (entity.officialRating.isNullOrBlank()) local.officialRating else entity.officialRating,
                        dateCreatedMs = entity.dateCreatedMs ?: local.dateCreatedMs,
                        premiereDateMs = entity.premiereDateMs ?: local.premiereDateMs
                    )
                } else entity
                val preserved = jellyfinDao.preserveKnownLastPlayedDate(mergedEntity)
                jellyfinDao.insertOrUpdate(preserved)
                accessPolicy.addAllowedIdsIfSeeded(userId, listOf(preserved.id))
                return@runCatching preserved
            }
            local ?: entity
        }
    }

    suspend fun getThemeSongUrl(
        serverUrl: String,
        token: String,
        itemId: String,
        inheritFromParent: Boolean = true
    ): String? {
        if (serverUrl.isBlank() || itemId.isBlank()) return null
        return runCatching {
            val api = NetworkClientFactory.createJellyfinService(serverUrl, JellyfinApiService::class.java)
            val authHeader = buildJellyfinAuthHeader(token = token)
            val response = api.getThemeSongs(
                authHeader = authHeader,
                itemId = itemId,
                inheritFromParent = inheritFromParent
            )
            val song = response.items.firstOrNull() ?: return null
            val cleanBase = serverUrl.trimEnd('/')
            if (token.isNotBlank()) {
                "$cleanBase/Audio/${song.id}/stream?static=true&api_key=$token"
            } else {
                "$cleanBase/Audio/${song.id}/stream?static=true"
            }
        }.getOrNull()
    }

    suspend fun getRecentlyPlayed(serverUrl: String, userId: String, token: String): Result<List<JellyfinMediaEntity>> {
        val cacheKey = "$serverUrl-$userId"
        MediaCaches.serverRecentlyPlayedCache.get(cacheKey)?.let { return Result.success(it) }

        return MediaCaches.remoteFetchFlight.run("recentlyPlayed|$cacheKey") {
            fetchRecentlyPlayed(serverUrl, userId, token, cacheKey)
        }
    }

    private suspend fun fetchRecentlyPlayed(
        serverUrl: String,
        userId: String,
        token: String,
        cacheKey: String
    ): Result<List<JellyfinMediaEntity>> {
        return runCatching {
            val api = NetworkClientFactory.createJellyfinService(serverUrl, JellyfinApiService::class.java)
            val authHeader = buildJellyfinAuthHeader(token = token)
            val response = api.getRecentlyPlayedItems(authHeader = authHeader, userId = userId)
            val entities = response.items.map { it.toEntity() }
            persistWithAccess(userId, entities)
            val playedEntities = entities.filter { it.isPlayed }
            if (playedEntities.isNotEmpty()) {
                MediaCaches.serverRecentlyPlayedCache.put(cacheKey, playedEntities)
            }
            playedEntities
        }
    }

    suspend fun getFavorites(serverUrl: String, userId: String, token: String): Result<List<JellyfinMediaEntity>> {
        return runCatching {
            val local = jellyfinDao.getFavorites().deduplicateMediaEntities()
            if (serverUrl.isBlank() || token.isBlank() || userId.isBlank()) return@runCatching local
            try {
                val api = NetworkClientFactory.createJellyfinService(serverUrl, JellyfinApiService::class.java)
                val authHeader = buildJellyfinAuthHeader(token = token)

                // Consultar Series, Películas y Episodios en paralelo para asegurar que Jellyfin entregue
                // tanto los contenedores (Series) como los ítems hoja (Movie, Episode) sin exclusiones.
                val allFavoriteDtos = kotlinx.coroutines.coroutineScope {
                    val seriesDeferred = async {
                        runCatching {
                            api.getFavoriteItems(authHeader = authHeader, userId = userId, includeItemTypes = "Series")
                        }.getOrNull()?.items ?: emptyList()
                    }
                    val moviesDeferred = async {
                        runCatching {
                            api.getFavoriteItems(authHeader = authHeader, userId = userId, includeItemTypes = "Movie")
                        }.getOrNull()?.items ?: emptyList()
                    }
                    val episodesDeferred = async {
                        runCatching {
                            api.getFavoriteItems(authHeader = authHeader, userId = userId, includeItemTypes = "Episode")
                        }.getOrNull()?.items ?: emptyList()
                    }
                    (seriesDeferred.await() + moviesDeferred.await() + episodesDeferred.await()).distinctBy { it.id }
                }

                val batchNow = System.currentTimeMillis()
                val entities = allFavoriteDtos.map { it.toEntity().copy(isFavorite = true) }
                // Reconciliación sin borrar previamente los timestamps locales de favoritos ya conocidos.
                val episodesWithSeries = entities.filter {
                    it.type.equals("Episode", ignoreCase = true) && !it.seriesId.isNullOrBlank()
                }
                val keepIdSet = (entities.map { it.id } + episodesWithSeries.mapNotNull { it.seriesId }).toHashSet()
                if (entities.isNotEmpty()) {
                    val preserved = persistWithAccess(userId, entities, nowMs = batchNow)

                    // Si hay episodios favoritos, asegurar que la serie padre también está en favoritos
                    // conservando su timestamp si ya era favorita.
                    val favAtByEpisodeId = preserved.associate { it.id to (it.favoritedAtMs ?: batchNow) }
                    for (ep in episodesWithSeries) {
                        val sId = ep.seriesId ?: continue
                        val epFavAt = favAtByEpisodeId[ep.id] ?: batchNow
                        if (jellyfinDao.getItemById(sId) != null) {
                            jellyfinDao.markFavoritePreservingTimestamp(sId, epFavAt)
                        } else {
                            runCatching {
                                val seriesDto = api.getItemDetail(authHeader = authHeader, userId = userId, itemId = sId)
                                val preservedSeries = jellyfinDao.preserveKnownLastPlayedDate(
                                    seriesDto.toEntity().copy(isFavorite = true),
                                    nowMs = epFavAt
                                )
                                jellyfinDao.insertOrUpdate(preservedSeries)
                                accessPolicy.addAllowedIdsIfSeeded(userId, listOf(preservedSeries.id))
                            }
                        }
                    }
                }
                val removedIds = jellyfinDao.getAllFavoriteIds().filter { it !in keepIdSet }
                removedIds.chunked(500).forEach { jellyfinDao.clearFavoriteStatusForIds(it) }
                MediaCaches.invalidateServerCaches()
                jellyfinDao.getFavorites().deduplicateMediaEntities()
            } catch (e: Exception) {
                Log.e("JellyfinMediaRemoteRepo", "Error fetching favorites: ${e.message}", e)
                local
            }
        }
    }

    suspend fun toggleFavorite(serverUrl: String, userId: String, token: String, itemId: String, makeFavorite: Boolean): Result<Boolean> {
        return runCatching {
            // Remoto primero: si falla, el estado local no se aparta del servidor.
            if (serverUrl.isNotBlank() && token.isNotBlank() && userId.isNotBlank()) {
                val api = NetworkClientFactory.createJellyfinService(serverUrl, JellyfinApiService::class.java)
                val authHeader = buildJellyfinAuthHeader(token = token)
                if (makeFavorite) api.markFavorite(authHeader, userId, itemId)
                else api.unmarkFavorite(authHeader, userId, itemId)
            }
            val favoritedAtMs = if (makeFavorite) System.currentTimeMillis() else null
            jellyfinDao.updateFavoriteStatus(itemId, makeFavorite, favoritedAtMs)
            MediaCaches.invalidateServerCaches()
            makeFavorite
        }
    }

    suspend fun togglePlayed(serverUrl: String, userId: String, token: String, itemId: String, makePlayed: Boolean): Result<Boolean> =
        toggleItemsPlayed(
            serverUrl = serverUrl,
            userId = userId,
            token = token,
            remoteIds = listOf(itemId),
            localIdsToSync = listOf(itemId),
            makePlayed = makePlayed
        )

    suspend fun toggleItemsPlayed(
        serverUrl: String,
        userId: String,
        token: String,
        remoteIds: List<String>,
        localIdsToSync: List<String> = remoteIds,
        makePlayed: Boolean
    ): Result<Boolean> {
        return runCatching {
            val uniqueRemoteIds = remoteIds.filter { it.isNotBlank() }.distinct()
            if (serverUrl.isNotBlank() && token.isNotBlank() && userId.isNotBlank() && uniqueRemoteIds.isNotEmpty()) {
                val api = NetworkClientFactory.createJellyfinService(serverUrl, JellyfinApiService::class.java)
                val authHeader = buildJellyfinAuthHeader(token = token)
                for (id in uniqueRemoteIds) {
                    if (makePlayed) api.markPlayed(authHeader, userId, id)
                    else api.unmarkPlayed(authHeader, userId, id)
                }
            }
            for (localId in localIdsToSync.filter { it.isNotBlank() }.distinct()) {
                jellyfinDao.updatePlayedStatus(localId, makePlayed)
            }
            MediaCaches.invalidateServerCaches()
            makePlayed
        }
    }

    suspend fun clearPlaybackPosition(serverUrl: String, userId: String, token: String, itemId: String): Result<Unit> {
        return runCatching {
            jellyfinDao.updatePlaybackPosition(itemId, positionTicks = 0L, isPlayed = false, lastPlayedTicks = 0L)
            MediaCaches.invalidateServerCaches()
            if (serverUrl.isNotBlank() && token.isNotBlank()) {
                val api = NetworkClientFactory.createJellyfinService(serverUrl, JellyfinApiService::class.java)
                val authHeader = buildJellyfinAuthHeader(token = token)
                runCatching {
                    if (userId.isNotBlank()) {
                        api.unmarkPlayed(authHeader, userId, itemId)
                    }
                }
                runCatching {
                    api.reportPlaybackStopped(
                        authHeader,
                        tv.medusa.app.data.remote.jellyfin.JellyfinPlaybackProgressRequest(
                            itemId = itemId,
                            positionTicks = 0L
                        )
                    )
                }
            }
        }
    }

    /**
     * Selección dinámica de películas para la cabecera — lógica estilo streaming.
     *
     * Prioridad (igual que Netflix/Disney+):
     *   1. Añadidas recientemente que NO has visto → lo más relevante: es nuevo y pendiente
     *   2. Tus favoritas que NO has visto (o que no terminas) → lo que tú mismo has marcado
     *   3. Fallback: lo mejor valorado que aún no has visto → descubrir joyas pendientes
     *
     * NO muestra películas que ya has visto completamente (IsPlayed).
     * NO hace random puro (daría viejas películas sin criterio).
     */
    suspend fun getTopRatedMoviesServer(serverUrl: String, userId: String, token: String, limit: Int = 20): List<JellyfinMediaEntity> {
        if (serverUrl.isBlank() || token.isBlank()) return localMediaRepository.getTopMoviesLocal(limit)
        val cacheKey = "$serverUrl-$userId-$limit"
        MediaCaches.serverTopMoviesCache.get(cacheKey)?.let { return it }

        // Son varias consultas de biblioteca completa (orden en servidor); si el feed se reconstruye
        // mientras la anterior sigue en vuelo, ahora se comparten en vez de multiplicarse.
        return MediaCaches.remoteFetchFlight.run("topMovies|$cacheKey") {
            fetchTopRatedMovies(serverUrl, userId, token, limit, cacheKey)
        }
    }

    private suspend fun fetchTopRatedMovies(
        serverUrl: String,
        userId: String,
        token: String,
        limit: Int,
        cacheKey: String
    ): List<JellyfinMediaEntity> {
        return runCatching {
            val api = NetworkClientFactory.createJellyfinService(serverUrl, JellyfinApiService::class.java)
            val authHeader = buildJellyfinAuthHeader(token = token)
            val fields = "Overview,ProviderIds,PrimaryImageTag,BackdropImageTags,CommunityRating,OfficialRating,UserData,Genres,Tags,DateCreated,PremiereDate"

            // 1. Añadidas recientemente y NO vistas → lo más fresco de tu biblioteca pendiente
            val recentUnplayed = api.getLibraryItems(
                authHeader = authHeader,
                userId = userId,
                includeItemTypes = "Movie",
                fields = fields,
                recursive = true,
                limit = 40, // reducido de 100: solo necesitamos 20, 40 da margen suficiente
                sortBy = "DateCreated",
                sortOrder = "Descending",
                filters = "IsUnplayed"
            ).items.map { it.toEntity() }
                .filter { !it.backdropImageTag.isNullOrEmpty() && (it.communityRating ?: 0f) >= 6.5f }

            // 2. Favoritas no vistas → preferencia explícita del usuario pendiente de ver
            val favoritesUnplayed = runCatching {
                api.getLibraryItems(
                    authHeader = authHeader,
                    userId = userId,
                    includeItemTypes = "Movie",
                    fields = fields,
                    recursive = true,
                    limit = 15,
                    sortBy = "DateCreated",
                    sortOrder = "Descending",
                    filters = "IsFavorite,IsUnplayed"
                ).items.map { it.toEntity() }
                    .filter { !it.backdropImageTag.isNullOrEmpty() }
            }.getOrDefault(emptyList())

            // 3. Fallback: mejor valoradas sin ver → descubrir pendientes de calidad
            val topUnplayed = if ((favoritesUnplayed + recentUnplayed).distinctBy { it.id }.size < limit) {
                runCatching {
                    api.getLibraryItems(
                        authHeader = authHeader,
                        userId = userId,
                        includeItemTypes = "Movie",
                        fields = fields,
                        recursive = true,
                        limit = limit * 2,
                        sortBy = "CommunityRating",
                        sortOrder = "Descending",
                        filters = "IsUnplayed"
                    ).items.map { it.toEntity() }
                        .filter { !it.backdropImageTag.isNullOrEmpty() && (it.communityRating ?: 0f) >= 7.0f }
                }.getOrDefault(emptyList())
            } else emptyList()

            // Favoritas primero, luego recientes, luego top valoradas — sin duplicados
            val merged = (favoritesUnplayed + recentUnplayed + topUnplayed)
                .distinctBy { it.id }
                .take(limit)

            if (merged.isNotEmpty()) {
                val preserved = persistWithAccess(userId, merged)
                MediaCaches.serverTopMoviesCache.put(cacheKey, preserved)
                preserved
            } else {
                localMediaRepository.getTopMoviesLocal(limit)
            }
        }.getOrDefault(localMediaRepository.getTopMoviesLocal(limit))
    }

    /**
     * Selección dinámica de series para la cabecera — misma lógica que películas.
     *
     * Prioridad:
     *   1. Series añadidas recientemente que NO has empezado
     *   2. Tus series favoritas no vistas
     *   3. Fallback: series mejor valoradas sin ver
     */
    suspend fun getTopRatedSeriesServer(serverUrl: String, userId: String, token: String, limit: Int = 20): List<JellyfinMediaEntity> {
        if (serverUrl.isBlank() || token.isBlank()) return localMediaRepository.getTopSeriesLocal(limit)
        val cacheKey = "$serverUrl-$userId-$limit"
        MediaCaches.serverTopSeriesCache.get(cacheKey)?.let { return it }

        return MediaCaches.remoteFetchFlight.run("topSeries|$cacheKey") {
            fetchTopRatedSeries(serverUrl, userId, token, limit, cacheKey)
        }
    }

    private suspend fun fetchTopRatedSeries(
        serverUrl: String,
        userId: String,
        token: String,
        limit: Int,
        cacheKey: String
    ): List<JellyfinMediaEntity> {
        return runCatching {
            val api = NetworkClientFactory.createJellyfinService(serverUrl, JellyfinApiService::class.java)
            val authHeader = buildJellyfinAuthHeader(token = token)
            val fields = "Overview,ProviderIds,PrimaryImageTag,BackdropImageTags,CommunityRating,OfficialRating,UserData,Genres,Tags,DateCreated,PremiereDate"

            // 1. Series añadidas recientemente y no empezadas
            val recentUnplayed = api.getLibraryItems(
                authHeader = authHeader,
                userId = userId,
                includeItemTypes = "Series",
                fields = fields,
                recursive = true,
                limit = 40, // reducido de 100
                sortBy = "DateCreated",
                sortOrder = "Descending",
                filters = "IsUnplayed"
            ).items.map { it.toEntity() }
                .filter { !it.backdropImageTag.isNullOrEmpty() && (it.communityRating ?: 0f) >= 6.5f }

            // 2. Favoritas no empezadas
            val favoritesUnplayed = runCatching {
                api.getLibraryItems(
                    authHeader = authHeader,
                    userId = userId,
                    includeItemTypes = "Series",
                    fields = fields,
                    recursive = true,
                    limit = 15,
                    sortBy = "DateCreated",
                    sortOrder = "Descending",
                    filters = "IsFavorite,IsUnplayed"
                ).items.map { it.toEntity() }
                    .filter { !it.backdropImageTag.isNullOrEmpty() }
            }.getOrDefault(emptyList())

            // 3. Fallback: mejor valoradas sin empezar
            val topUnplayed = if ((favoritesUnplayed + recentUnplayed).distinctBy { it.id }.size < limit) {
                runCatching {
                    api.getLibraryItems(
                        authHeader = authHeader,
                        userId = userId,
                        includeItemTypes = "Series",
                        fields = fields,
                        recursive = true,
                        limit = limit * 2,
                        sortBy = "CommunityRating",
                        sortOrder = "Descending",
                        filters = "IsUnplayed"
                    ).items.map { it.toEntity() }
                        .filter { !it.backdropImageTag.isNullOrEmpty() && (it.communityRating ?: 0f) >= 7.0f }
                }.getOrDefault(emptyList())
            } else emptyList()

            val merged = (favoritesUnplayed + recentUnplayed + topUnplayed)
                .distinctBy { it.id }
                .take(limit)

            if (merged.isNotEmpty()) {
                val preserved = persistWithAccess(userId, merged)
                MediaCaches.serverTopSeriesCache.put(cacheKey, preserved)
                preserved
            } else {
                localMediaRepository.getTopSeriesLocal(limit)
            }
        }.getOrDefault(localMediaRepository.getTopSeriesLocal(limit))
    }

    suspend fun getSeasons(serverUrl: String, userId: String, token: String, seriesId: String): List<SeasonItem> {
        return runCatching {
            val api = NetworkClientFactory.createJellyfinService(serverUrl, JellyfinApiService::class.java)
            val authHeader = buildJellyfinAuthHeader(token = token)
            val response = api.getSeasonsForSeries(authHeader = authHeader, seriesId = seriesId, userId = userId)
            response.items.mapNotNull { item ->
                val seasonNum = item.indexNumber ?: 0
                val defaultName = appContext?.let {
                    if (seasonNum == 0) it.getString(R.string.season_specials) else it.getString(R.string.season_default, seasonNum)
                } ?: ""
                val epCount = (item.effectiveItemCount ?: 0).coerceAtLeast(0)
                val unplayedCount = item.userData?.unplayedItemCount
                val played = item.userData?.isPlayed == true || (epCount > 0 && unplayedCount == 0)
                SeasonItem(
                    id = item.id,
                    name = item.name ?: defaultName,
                    seasonNumber = seasonNum,
                    episodeCount = epCount,
                    unplayedEpisodeCount = unplayedCount,
                    isPlayed = played
                )
            }.sortedWith(compareBy({ if (it.seasonNumber == 0) 9999 else it.seasonNumber }))
        }.getOrDefault(emptyList())
    }

    suspend fun getSeriesEpisodeStats(serverUrl: String, userId: String, token: String, seriesId: String): SeriesEpisodeStats? {
        return runCatching {
            val api = NetworkClientFactory.createJellyfinService(serverUrl, JellyfinApiService::class.java)
            val authHeader = buildJellyfinAuthHeader(token = token)
            val response = api.getEpisodesForSeries(
                authHeader = authHeader,
                seriesId = seriesId,
                userId = userId,
                fields = "UserData,IndexNumber,ParentIndexNumber"
            )
            val validEpisodes = response.items.filter { (it.parentIndexNumber ?: 0) > 0 && (it.indexNumber ?: 0) > 0 }
            if (validEpisodes.isEmpty()) {
                jellyfinDao.getItemById(seriesId)?.let { localSeries ->
                    jellyfinDao.insertOrUpdate(
                        localSeries.copy(
                            totalItemCount = 0,
                            unplayedItemCount = 0,
                            isPlayed = false
                        )
                    )
                }
                return@runCatching SeriesEpisodeStats(
                    totalUniqueEpisodes = 0,
                    playedUniqueEpisodes = 0,
                    unplayedUniqueEpisodes = 0
                )
            }

            // Deduplicate across multi-sources and versions by (seasonNumber, episodeNumber)
            val uniqueEpisodes = validEpisodes.groupBy { Pair(it.parentIndexNumber ?: 1, it.indexNumber ?: 1) }
            val total = uniqueEpisodes.size
            val played = uniqueEpisodes.count { (_, duplicates) ->
                duplicates.any { it.userData?.isPlayed == true }
            }
            val unplayed = (total - played).coerceAtLeast(0)

            jellyfinDao.getItemById(seriesId)?.let { localSeries ->
                val updated = localSeries.copy(
                    totalItemCount = total,
                    unplayedItemCount = unplayed,
                    isPlayed = unplayed == 0 && total > 0
                )
                jellyfinDao.insertOrUpdate(updated)
            }

            SeriesEpisodeStats(
                totalUniqueEpisodes = total,
                playedUniqueEpisodes = played,
                unplayedUniqueEpisodes = unplayed
            )
        }.getOrNull()
    }

    suspend fun getCollectionItems(
        serverUrl: String,
        userId: String,
        token: String,
        collectionId: String
    ): List<JellyfinMediaEntity> {
        if (serverUrl.isBlank() || userId.isBlank() || token.isBlank() || collectionId.isBlank()) return emptyList()
        return runCatching {
            val api = NetworkClientFactory.createJellyfinService(serverUrl, JellyfinApiService::class.java)
            val authHeader = buildJellyfinAuthHeader(token = token)
            val response = api.getCollectionItems(
                authHeader = authHeader,
                userId = userId,
                parentId = collectionId
            )
            val entities = response.items.map { it.toEntity() }
            persistWithAccess(userId, entities)
            entities
        }.getOrDefault(emptyList())
    }

    suspend fun getEpisodes(
        serverUrl: String,
        userId: String,
        token: String,
        seriesId: String,
        seasonId: String? = null
    ): List<EpisodeItem> {
        return runCatching {
            val api = NetworkClientFactory.createJellyfinService(serverUrl, JellyfinApiService::class.java)
            val authHeader = buildJellyfinAuthHeader(token = token)
            val response = api.getEpisodesForSeries(
                authHeader = authHeader,
                seriesId = seriesId,
                userId = userId,
                seasonId = seasonId
            )
            val entities = response.items.map { it.toEntity() }
            persistWithAccess(userId, entities)
            val rawEpisodes = response.items.map { item ->
                val epNum = item.indexNumber ?: 1
                val seasonNum = item.parentIndexNumber ?: 1
                val durationMin = item.runTimeTicks?.let { (it / 10_000_000L / 60L).toInt() }
                val imageTag = item.imageTags?.get("Primary")
                val imageUrl = imageTag?.let {
                    JellyfinImageUtils.getEpisodeThumbnailUrl(
                        baseUrl = serverUrl,
                        itemId = item.id,
                        imageTag = it,
                        token = token
                    )
                }

                EpisodeItem(
                    id = item.id,
                    name = item.name ?: "Episodio $epNum",
                    episodeNumber = epNum,
                    seasonNumber = seasonNum,
                    overview = item.overview,
                    imageUrl = imageUrl,
                    durationMinutes = durationMin,
                    isPlayed = item.userData?.isPlayed ?: false,
                    playbackPositionTicks = item.userData?.playbackPositionTicks ?: 0L,
                    runTimeTicks = item.runTimeTicks,
                    duplicateIds = listOf(item.id)
                )
            }

            // Deduplicate episodes with the same (seasonNumber, episodeNumber)
            rawEpisodes.groupBy { Pair(it.seasonNumber, it.episodeNumber) }
                .map { (_, duplicates) ->
                    if (duplicates.size == 1) {
                        duplicates.first()
                    } else {
                        val bestPlayed = duplicates.any { it.isPlayed }
                        val maxTicks = duplicates.maxOf { it.playbackPositionTicks }

                        // Prefer item with clean title (doesn't contain filename formatting like S01E01 or trailing hyphen)
                        val cleanTitleItem = duplicates.firstOrNull { ep ->
                            val name = ep.name.trim()
                            !name.contains("S0", ignoreCase = true) &&
                            !name.contains("S1", ignoreCase = true) &&
                            !name.contains("S2", ignoreCase = true) &&
                            !name.endsWith("-")
                        } ?: duplicates.first()

                        val primaryItem = duplicates.firstOrNull { it.isPlayed || it.playbackPositionTicks > 0 }
                            ?: cleanTitleItem

                        cleanTitleItem.copy(
                            id = primaryItem.id,
                            isPlayed = bestPlayed,
                            playbackPositionTicks = maxTicks,
                            overview = cleanTitleItem.overview ?: duplicates.firstNotNullOfOrNull { it.overview },
                            imageUrl = cleanTitleItem.imageUrl ?: duplicates.firstNotNullOfOrNull { it.imageUrl },
                            durationMinutes = cleanTitleItem.durationMinutes ?: duplicates.firstNotNullOfOrNull { it.durationMinutes },
                            runTimeTicks = cleanTitleItem.runTimeTicks ?: duplicates.firstNotNullOfOrNull { it.runTimeTicks },
                            duplicateIds = duplicates.map { it.id }.distinct()
                        )
                    }
                }
                .sortedWith(compareBy({ it.seasonNumber }, { it.episodeNumber }))
        }.getOrDefault(emptyList())
    }

    suspend fun getNextUpEpisode(
        serverUrl: String,
        userId: String,
        token: String,
        seriesId: String
    ): EpisodeItem? {
        return runCatching {
            val api = NetworkClientFactory.createJellyfinService(serverUrl, JellyfinApiService::class.java)
            val authHeader = buildJellyfinAuthHeader(token = token)
            val nextUpResponse = api.getNextUpItems(
                authHeader = authHeader,
                userId = userId,
                seriesId = seriesId,
                limit = 1
            )
            val nextItem = nextUpResponse.items.firstOrNull()
            if (nextItem != null) {
                val epNum = nextItem.indexNumber ?: 1
                val seasonNum = nextItem.parentIndexNumber ?: 1
                EpisodeItem(
                    id = nextItem.id,
                    name = nextItem.name ?: "Episodio $epNum",
                    episodeNumber = epNum,
                    seasonNumber = seasonNum,
                    overview = nextItem.overview,
                    isPlayed = nextItem.userData?.isPlayed ?: false,
                    playbackPositionTicks = nextItem.userData?.playbackPositionTicks ?: 0L
                )
            } else {
                null
            }
        }.getOrNull()
    }

    suspend fun getItemPeople(
        serverUrl: String,
        userId: String,
        token: String,
        itemId: String
    ): List<JellyfinPersonDto> {
        if (serverUrl.isBlank() || userId.isBlank() || token.isBlank() || itemId.isBlank()) return emptyList()
        return runCatching {
            val api = NetworkClientFactory.createJellyfinService(serverUrl, JellyfinApiService::class.java)
            val authHeader = buildJellyfinAuthHeader(token = token)
            api.getItemDetail(authHeader = authHeader, userId = userId, itemId = itemId).people.orEmpty()
        }.getOrDefault(emptyList())
    }

    suspend fun searchPersons(
        serverUrl: String,
        userId: String,
        token: String,
        query: String,
        limit: Int = 20
    ): List<JellyfinItemDto> {
        val cleanQuery = query.trim()
        if (serverUrl.isBlank() || userId.isBlank() || token.isBlank() || cleanQuery.isBlank()) return emptyList()
        return runCatching {
            val api = NetworkClientFactory.createJellyfinService(serverUrl, JellyfinApiService::class.java)
            val authHeader = buildJellyfinAuthHeader(token = token)
            api.searchPersons(authHeader = authHeader, userId = userId, searchTerm = cleanQuery, limit = limit).items
        }.getOrDefault(emptyList())
    }

    suspend fun getItemsByPerson(
        serverUrl: String,
        userId: String,
        token: String,
        personId: String? = null,
        personName: String? = null,
        limit: Int = 60
    ): List<JellyfinMediaEntity> {
        val cleanId = personId?.trim()?.takeIf { it.isNotBlank() }
        val cleanName = personName?.trim()?.takeIf { it.isNotBlank() }
        if (serverUrl.isBlank() || userId.isBlank() || token.isBlank() || (cleanId == null && cleanName == null)) {
            return emptyList()
        }
        return runCatching {
            val api = NetworkClientFactory.createJellyfinService(serverUrl, JellyfinApiService::class.java)
            val authHeader = buildJellyfinAuthHeader(token = token)

            var rawItems = if (cleanId != null) {
                runCatching {
                    api.getItemsByPerson(
                        authHeader = authHeader,
                        userId = userId,
                        personIds = cleanId,
                        limit = limit
                    ).items
                }.onFailure { e ->
                    Log.w("JellyfinMediaRemoteRepo", "getItemsByPerson by id failed: ${e.message}")
                }.getOrDefault(emptyList())
            } else emptyList()

            if (rawItems.isEmpty() && cleanName != null) {
                rawItems = runCatching {
                    api.getItemsByPerson(
                        authHeader = authHeader,
                        userId = userId,
                        persons = cleanName,
                        limit = limit
                    ).items
                }.onFailure { e ->
                    Log.w("JellyfinMediaRemoteRepo", "getItemsByPerson by name failed: ${e.message}")
                }.getOrDefault(emptyList())
            }

            if (rawItems.isEmpty()) return@runCatching emptyList()

            val directEntities = rawItems
                .filter { !it.type.equals("Episode", ignoreCase = true) }
                .map { it.toEntity() }
            if (directEntities.isNotEmpty()) {
                persistWithAccess(userId, directEntities)
            }

            val episodeSeriesIds = rawItems
                .filter { it.type.equals("Episode", ignoreCase = true) }
                .mapNotNull { it.seriesId?.takeIf { sId -> sId.isNotBlank() } }
                .distinct()
            val directIds = directEntities.map { it.id }.toHashSet()
            val existingSeries = mutableListOf<JellyfinMediaEntity>()
            val fetchedSeries = mutableListOf<JellyfinMediaEntity>()
            episodeSeriesIds
                .filter { it !in directIds }
                .forEach { sId ->
                    val localSeries = jellyfinDao.getItemById(sId)
                    if (localSeries != null) {
                        existingSeries.add(localSeries)
                    } else {
                        runCatching {
                            api.getItemDetail(authHeader = authHeader, userId = userId, itemId = sId).toEntity()
                        }.getOrNull()?.let { fetchedSeries.add(it) }
                    }
                }
            val savedFetchedSeries = if (fetchedSeries.isNotEmpty()) {
                persistWithAccess(userId, fetchedSeries.distinctBy { it.id })
            } else emptyList()
            val resolvedSeries = existingSeries + savedFetchedSeries

            (directEntities + resolvedSeries)
                .filterNot { it.type.equals("Series", ignoreCase = true) && it.totalItemCount != null && it.totalItemCount <= 0 }
                .deduplicateMediaEntities()
        }.getOrDefault(emptyList())
    }

    suspend fun getPersonDetailRemote(
        serverUrl: String,
        userId: String,
        token: String,
        personId: String
    ): JellyfinItemDto? {
        if (serverUrl.isBlank() || userId.isBlank() || token.isBlank() || personId.isBlank()) return null
        return runCatching {
            val api = NetworkClientFactory.createJellyfinService(serverUrl, JellyfinApiService::class.java)
            val authHeader = buildJellyfinAuthHeader(token = token)
            api.getItemDetail(authHeader = authHeader, userId = userId, itemId = personId)
        }.getOrNull()
    }

    suspend fun getFavoritePersons(
        serverUrl: String,
        userId: String,
        token: String
    ): Result<List<JellyfinItemDto>> {
        if (serverUrl.isBlank() || userId.isBlank() || token.isBlank()) return Result.success(emptyList())
        return runCatching {
            val api = NetworkClientFactory.createJellyfinService(serverUrl, JellyfinApiService::class.java)
            val authHeader = buildJellyfinAuthHeader(token = token)
            api.getFavoriteItems(
                authHeader = authHeader,
                userId = userId,
                includeItemTypes = "Person",
                fields = "PrimaryImageTag,UserData"
            ).items
        }
    }

    suspend fun togglePersonFavoriteRemote(
        serverUrl: String,
        userId: String,
        token: String,
        personId: String,
        makeFavorite: Boolean
    ): Result<Boolean> {
        return runCatching {
            if (serverUrl.isNotBlank() && token.isNotBlank() && userId.isNotBlank() && personId.isNotBlank()) {
                val api = NetworkClientFactory.createJellyfinService(serverUrl, JellyfinApiService::class.java)
                val authHeader = buildJellyfinAuthHeader(token = token)
                if (makeFavorite) api.markFavorite(authHeader, userId, personId)
                else api.unmarkFavorite(authHeader, userId, personId)
            }
            makeFavorite
        }
    }
}

const val JELLYFIN_CLIENT_NAME = "Medusa"
const val JELLYFIN_DEVICE_NAME = "AndroidTV"
const val JELLYFIN_DEVICE_ID = "MedusaTV"
private const val CONTINUE_WATCHING_REMOTE_LIMIT = 50
/** Versión real del build; Jellyfin la muestra en la sesión para distinguir la build instalada. */
val JELLYFIN_VERSION: String = tv.medusa.app.BuildConfig.VERSION_NAME

fun buildJellyfinAuthHeader(
    clientName: String = JELLYFIN_CLIENT_NAME,
    deviceId: String = tv.medusa.app.util.DeviceUtils.cachedDeviceId ?: JELLYFIN_DEVICE_ID,
    version: String = JELLYFIN_VERSION,
    token: String = ""
): String {
    return "MediaBrowser Client=\"$clientName\", Device=\"$JELLYFIN_DEVICE_NAME\", DeviceId=\"$deviceId\", Version=\"$version\"" +
            if (token.isNotEmpty()) ", Token=\"$token\"" else ""
}

private fun extractProviderId(providerIds: Map<String, String>?, vararg keys: String): String? {
    if (providerIds.isNullOrEmpty()) return null
    for (key in keys) {
        val exact = providerIds[key]
        if (!exact.isNullOrBlank()) return exact.trim()
    }
    return providerIds.entries.firstOrNull { entry ->
        keys.any { k -> entry.key.equals(k, ignoreCase = true) }
    }?.value?.trim()?.takeIf { it.isNotBlank() }
}

internal fun JellyfinItemDto.toEntity(): JellyfinMediaEntity {
    val totalCount = effectiveItemCount
    val unplayedCount = userData?.unplayedItemCount
    val itemType = type ?: "Unknown"
    val playedStatus = userData?.isPlayedForType(itemType, totalCount) ?: false
    val lastPlayedMs = parseIsoToEpochMs(userData?.effectiveLastPlayedDate)
    val createdMs = parseIsoToEpochMs(dateCreated).takeIf { it > 0L }
    // Si ya hay `productionYear` (p. ej. película de 1956 sin `PremiereDate`), `getNewReleasesLocal`
    // usa el año como fallback SQL: usar `dateCreated` la colaría en "Últimos estrenos".
    // Además las fechas anteriores a 1970 tienen epoch negativo (`!= 0L`, no `> 0L`).
    // En episodios nunca usamos `dateCreated` como fallback: reescanear un episodio antiguo
    // lo haría parecer un estreno de hoy y alteraría la prioridad de Continuar viendo.
    val premiereMs = parseIsoToEpochMs(premiereDate).takeIf { it != 0L }
        ?: if (!itemType.equals("Episode", ignoreCase = true) && productionYear == null) createdMs else null
    val posTicks = userData?.effectivePositionTicks ?: 0L
    val effectiveRunTimeTicks = runTimeTicks?.takeIf { it > 0L }
        ?: mediaSources.firstNotNullOfOrNull { it.runTimeTicks?.takeIf { t -> t > 0L } }
        ?: userData?.playedPercentage?.let { pct ->
            if (posTicks > 0L && pct > 0.0 && pct < 100.0) {
                ((posTicks * 100.0) / pct).toLong().takeIf { it > posTicks }
            } else {
                null
            }
        }

    return JellyfinMediaEntity(
        id = id,
        title = name ?: "",
        originalTitle = originalTitle,
        type = itemType,
        tmdbId = extractProviderId(providerIds, "Tmdb", "TheMovieDb", "tmdb", "themoviedb"),
        imdbId = extractProviderId(providerIds, "Imdb", "imdb"),
        tvdbId = extractProviderId(providerIds, "Tvdb", "tvdb"),
        overview = overview,
        primaryImageTag = primaryImageTag ?: imageTags?.get("Primary"),
        backdropImageTag = backdropImageTags?.firstOrNull(),
        communityRating = communityRating,
        productionYear = productionYear,
        genres = genres?.joinToString(", "),
        officialRating = officialRating,
        tags = tags?.joinToString(", "),
        isPlayed = playedStatus,
        playbackPositionTicks = posTicks,
        isFavorite = userData?.effectiveIsFavorite ?: false,
        seriesId = seriesId,
        seriesName = seriesName,
        seriesPrimaryImageTag = seriesPrimaryImageTag,
        seasonNumber = parentIndexNumber,
        episodeNumber = indexNumber,
        totalItemCount = totalCount,
        unplayedItemCount = unplayedCount,
        lastPlayedTicks = lastPlayedMs,
        premiereDateMs = premiereMs,
        dateCreatedMs = createdMs,
        runTimeTicks = effectiveRunTimeTicks
    )
}
