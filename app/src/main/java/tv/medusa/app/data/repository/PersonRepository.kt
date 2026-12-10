package tv.medusa.app.data.repository

import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import tv.medusa.app.data.local.DEFAULT_TMDB_API_KEY
import tv.medusa.app.data.local.UserPreferences
import tv.medusa.app.data.local.UserPreferencesRepository
import tv.medusa.app.data.local.db.FavoritePersonEntity
import tv.medusa.app.data.local.db.JellyfinMediaEntity
import tv.medusa.app.data.local.db.PersonDao
import tv.medusa.app.data.remote.ApiConfig
import tv.medusa.app.data.remote.jellyfin.JellyfinItemDto
import tv.medusa.app.data.remote.jellyfin.JellyfinPersonDto
import tv.medusa.app.data.remote.tmdb.TmdbCreditsResponse
import tv.medusa.app.data.remote.tmdb.TmdbPersonCombinedCreditsResponse
import tv.medusa.app.data.remote.tmdb.TmdbPersonCreditItemDto
import tv.medusa.app.data.remote.tmdb.toDirectMediaItem
import tv.medusa.app.domain.model.MediaItem
import tv.medusa.app.domain.model.MediaSource
import tv.medusa.app.domain.model.PersonDetail
import tv.medusa.app.domain.model.PersonSummary
import tv.medusa.app.domain.model.buildCanonicalPersonId
import tv.medusa.app.domain.usecase.FilterToLibraryUseCase
import tv.medusa.app.util.JellyfinImageUtils
import tv.medusa.app.util.toOptimizedMediaItem
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Repositorio unificado para personas (reparto, equipo, buscador, ficha de persona y favoritos).
 * Combina TMDB (cuando está disponible), Jellyfin y la tabla local `favorite_people`.
 */
@Singleton
class PersonRepository @Inject constructor(
    private val personDao: PersonDao,
    private val mediaRepository: MediaRepository,
    private val filterToLibraryUseCase: FilterToLibraryUseCase,
    private val userPreferencesRepository: UserPreferencesRepository
) {
    private val navHints = TtlCache<String, PersonSummary>(15 * 60 * 1000L, maxSize = 64)
    private val sourceMediaHints = TtlCache<String, String>(15 * 60 * 1000L, maxSize = 64)
    private val creditsCache = TtlCache<String, List<PersonSummary>>(15 * 60 * 1000L)
    private val personDetailCache = TtlCache<String, PersonDetail>(15 * 60 * 1000L, maxSize = 64)

    fun rememberHint(person: PersonSummary, sourceMediaId: String? = null) {
        if (person.id.isNotBlank()) {
            navHints.put(person.id, person)
            if (!sourceMediaId.isNullOrBlank()) {
                sourceMediaHints.put(person.id, sourceMediaId)
            }
        }
    }

    fun getFavoritePeopleFlow(): Flow<List<PersonSummary>> =
        personDao.getFavoritePeopleFlow().map { list -> list.map { it.toSummary() } }

    suspend fun getFavoritePeopleLocal(): List<PersonSummary> =
        personDao.getFavoritePeople().map { it.toSummary() }

    suspend fun syncFavoritePeopleFromServer() {
        val prefs = userPreferencesRepository.userPreferencesFlow.first()
        if (prefs.jellyfinServerUrl.isBlank() || prefs.jellyfinUserId.isBlank() || prefs.jellyfinAccessToken.isBlank()) {
            return
        }
        val remoteResult = mediaRepository.getFavoritePersonsRemote(
            serverUrl = prefs.jellyfinServerUrl,
            userId = prefs.jellyfinUserId,
            token = prefs.jellyfinAccessToken
        )
        val remotePersons = remoteResult.getOrNull() ?: return
        val existingFavorites = personDao.getFavoritePeople()
        val byJellyfinId = existingFavorites.filter { !it.jellyfinId.isNullOrBlank() }.associateBy { it.jellyfinId!! }
        val byName = existingFavorites.associateBy { it.name.trim().lowercase() }
        val nowMs = System.currentTimeMillis()
        val remoteJfIds = remotePersons.map { it.id }.toSet()

        val toUpsert = remotePersons.mapNotNull { dto ->
            val name = dto.name?.trim().orEmpty()
            if (name.isBlank()) return@mapNotNull null
            val existing = byJellyfinId[dto.id] ?: byName[name.lowercase()]
            val profileUrl = JellyfinImageUtils.getPosterUrl(
                baseUrl = prefs.jellyfinServerUrl,
                itemId = dto.id,
                imageTag = dto.primaryImageTag ?: dto.imageTags?.get("Primary"),
                token = prefs.jellyfinAccessToken,
                width = 300,
                height = 450
            )
            FavoritePersonEntity(
                id = existing?.id ?: buildCanonicalPersonId(tmdbId = null, jellyfinId = dto.id),
                tmdbId = existing?.tmdbId,
                jellyfinId = dto.id,
                name = existing?.name ?: name,
                role = existing?.role,
                department = existing?.department,
                profileUrl = existing?.profileUrl ?: profileUrl,
                favoritedAtMs = existing?.favoritedAtMs ?: nowMs
            )
        }
        if (toUpsert.isNotEmpty()) {
            personDao.upsertAll(toUpsert)
        }

        // Reconciliar únicamente las personas vinculadas a Jellyfin que ya no son favoritas allí;
        // los favoritos solo locales/TMDB (jellyfinId == null) se conservan intactos.
        val removedIds = existingFavorites
            .filter { !it.jellyfinId.isNullOrBlank() && it.jellyfinId !in remoteJfIds }
            .map { it.id }
        if (removedIds.isNotEmpty()) {
            personDao.deleteByIds(removedIds)
        }
    }

    suspend fun toggleFavorite(person: PersonSummary): Boolean {
        val prefs = userPreferencesRepository.userPreferencesFlow.first()
        val existing = personDao.findFavorite(person.id, person.tmdbId, person.jellyfinId)
        val makeFavorite = existing == null
        val targetJfId = existing?.jellyfinId ?: person.jellyfinId

        if (!targetJfId.isNullOrBlank() &&
            prefs.jellyfinServerUrl.isNotBlank() &&
            prefs.jellyfinUserId.isNotBlank() &&
            prefs.jellyfinAccessToken.isNotBlank()
        ) {
            mediaRepository.togglePersonFavoriteRemote(
                serverUrl = prefs.jellyfinServerUrl,
                userId = prefs.jellyfinUserId,
                token = prefs.jellyfinAccessToken,
                personId = targetJfId,
                makeFavorite = makeFavorite
            )
        }

        if (makeFavorite) {
            val nowMs = System.currentTimeMillis()
            val canonicalId = person.id.ifBlank { buildCanonicalPersonId(person.tmdbId, person.jellyfinId) }
            if (canonicalId.isNotBlank()) {
                personDao.upsert(
                    FavoritePersonEntity(
                        id = canonicalId,
                        tmdbId = person.tmdbId,
                        jellyfinId = person.jellyfinId,
                        name = person.name,
                        role = person.role,
                        department = person.department,
                        profileUrl = person.profileUrl,
                        favoritedAtMs = nowMs
                    )
                )
            }
        } else {
            personDao.deleteById(existing.id)
        }
        return makeFavorite
    }

    suspend fun getCreditsForItem(entity: JellyfinMediaEntity): List<PersonSummary> {
        val prefs = userPreferencesRepository.userPreferencesFlow.first()
        val cacheKey = "${entity.id}|${entity.tmdbId}|${prefs.hasTmdbAccess}"
        val cached = creditsCache.get(cacheKey)
        if (cached != null) {
            return attachFavoriteFlags(cached)
        }

        val tmdbLong = entity.tmdbId?.toLongOrNull()
        val isTv = entity.type.equals("Series", ignoreCase = true) || entity.type.equals("Episode", ignoreCase = true)

        val rawCredits: List<PersonSummary> = if (tmdbLong != null && prefs.hasTmdbAccess) {
            val apiKey = effectiveTmdbKey(prefs)
            val tmdbCredits = mediaRepository.getTmdbCredits(apiKey, tmdbLong, isTv)
            if (tmdbCredits != null) {
                mapTmdbCredits(tmdbCredits)
            } else {
                loadJellyfinCredits(prefs, entity.id)
            }
        } else {
            loadJellyfinCredits(prefs, entity.id)
        }

        if (rawCredits.isNotEmpty()) {
            creditsCache.put(cacheKey, rawCredits)
        }
        return attachFavoriteFlags(rawCredits)
    }

    suspend fun searchPeople(query: String, limit: Int = 20): List<PersonSummary> {
        val clean = query.trim()
        if (clean.isBlank()) return emptyList()
        val prefs = userPreferencesRepository.userPreferencesFlow.first()

        return coroutineScope {
            val localDeferred = async { personDao.searchFavorites(clean, limit = limit).map { it.toSummary() } }
            val tmdbDeferred = async {
                if (!prefs.hasTmdbAccess) emptyList()
                else mediaRepository.searchTmdbPeople(effectiveTmdbKey(prefs), clean).map { dto ->
                    PersonSummary(
                        id = buildCanonicalPersonId(dto.id, null),
                        tmdbId = dto.id,
                        name = dto.name,
                        role = translateDepartment(dto.knownForDepartment),
                        department = dto.knownForDepartment,
                        profileUrl = dto.profilePath?.let { "${ApiConfig.TMDB_IMAGE_BASE_W500}$it" }
                    )
                }
            }
            val jfDeferred = async {
                if (prefs.jellyfinServerUrl.isBlank() || prefs.jellyfinUserId.isBlank() || prefs.jellyfinAccessToken.isBlank()) {
                    emptyList()
                } else {
                    mediaRepository.searchJellyfinPersons(
                        serverUrl = prefs.jellyfinServerUrl,
                        userId = prefs.jellyfinUserId,
                        token = prefs.jellyfinAccessToken,
                        query = clean,
                        limit = limit
                    ).map { it.toPersonSummary(prefs) }
                }
            }

            val localMatches = localDeferred.await()
            val tmdbMatches = tmdbDeferred.await()
            val jfMatches = jfDeferred.await()

            val jfByName = jfMatches.associateBy { it.name.trim().lowercase() }
            val merged = LinkedHashMap<String, PersonSummary>()

            localMatches.forEach { local ->
                val jfCounterpart = jfByName[local.name.trim().lowercase()]
                merged[local.name.trim().lowercase()] = if (jfCounterpart != null && local.jellyfinId == null) {
                    local.copy(
                        jellyfinId = jfCounterpart.jellyfinId,
                        profileUrl = local.profileUrl ?: jfCounterpart.profileUrl
                    )
                } else {
                    local
                }
            }

            tmdbMatches.forEach { tmdbPerson ->
                val key = tmdbPerson.name.trim().lowercase()
                val existing = merged[key]
                val jfCounterpart = jfByName[key]
                merged[key] = when {
                    existing != null -> existing.copy(
                        tmdbId = existing.tmdbId ?: tmdbPerson.tmdbId,
                        jellyfinId = existing.jellyfinId ?: jfCounterpart?.jellyfinId,
                        profileUrl = existing.profileUrl ?: tmdbPerson.profileUrl ?: jfCounterpart?.profileUrl,
                        role = existing.role ?: tmdbPerson.role
                    )
                    jfCounterpart != null -> tmdbPerson.copy(
                        jellyfinId = jfCounterpart.jellyfinId,
                        profileUrl = tmdbPerson.profileUrl ?: jfCounterpart.profileUrl
                    )
                    else -> tmdbPerson
                }
            }

            jfMatches.forEach { jfPerson ->
                val key = jfPerson.name.trim().lowercase()
                if (!merged.containsKey(key)) {
                    merged[key] = jfPerson
                }
            }

            attachFavoriteFlags(merged.values.take(limit).toList())
        }
    }

    suspend fun getPersonDetail(personKey: String): PersonDetail? {
        val prefs = userPreferencesRepository.userPreferencesFlow.first()
        val hint = navHints.get(personKey)
        var tmdbId = personKey.removePrefix("tmdb-person-").takeIf { personKey.startsWith("tmdb-person-") }?.toLongOrNull()
            ?: hint?.tmdbId
        var resolvedJfId = personKey.removePrefix("jf-person-").takeIf { personKey.startsWith("jf-person-") }
            ?: hint?.jellyfinId

        val storedFav = personDao.findFavorite(personKey, tmdbId, resolvedJfId)
        tmdbId = tmdbId ?: storedFav?.tmdbId
        resolvedJfId = resolvedJfId ?: storedFav?.jellyfinId

        val cacheKey = "$personKey|${prefs.jellyfinServerUrl}|${prefs.hasTmdbAccess}"
        personDetailCache.get(cacheKey)?.let { cached ->
            return cached.copy(
                summary = cached.summary.copy(
                    isFavorite = storedFav != null,
                    favoritedAtMs = storedFav?.favoritedAtMs
                )
            )
        }

        var baseName = hint?.name ?: storedFav?.name ?: ""
        var baseProfile = hint?.profileUrl ?: storedFav?.profileUrl
        var biography: String? = null
        var birthday: String? = null
        var deathday: String? = null
        var placeOfBirth: String? = null
        var knownForDepartment: String? = hint?.department ?: storedFav?.department

        // Si viene de Jellyfin y tenemos acceso TMDB, resolver el TMDB ID por nombre para biografía y filmografía completa.
        val apiKey = effectiveTmdbKey(prefs)
        val remoteJfItem = if (!resolvedJfId.isNullOrBlank()) {
            mediaRepository.getJellyfinPersonDetail(
                serverUrl = prefs.jellyfinServerUrl,
                userId = prefs.jellyfinUserId,
                token = prefs.jellyfinAccessToken,
                personId = resolvedJfId
            )
        } else null

        if (remoteJfItem != null) {
            if (baseName.isBlank()) baseName = remoteJfItem.name.orEmpty()
            if (baseProfile.isNullOrBlank()) {
                baseProfile = JellyfinImageUtils.getPosterUrl(
                    baseUrl = prefs.jellyfinServerUrl,
                    itemId = remoteJfItem.id,
                    imageTag = remoteJfItem.primaryImageTag ?: remoteJfItem.imageTags?.get("Primary"),
                    token = prefs.jellyfinAccessToken,
                    width = 400,
                    height = 600
                )
            }
            if (biography.isNullOrBlank()) biography = remoteJfItem.overview
            val tmdbFromJf = remoteJfItem.providerIds?.entries
                ?.firstOrNull { it.key.equals("Tmdb", ignoreCase = true) }
                ?.value?.toLongOrNull()
            if (tmdbId == null && tmdbFromJf != null) {
                tmdbId = tmdbFromJf
            }
        }

        if (tmdbId == null && prefs.hasTmdbAccess && baseName.isNotBlank()) {
            val matches = mediaRepository.searchTmdbPeople(apiKey, baseName)
            tmdbId = matches.firstOrNull { it.name.equals(baseName, ignoreCase = true) }?.id
                ?: matches.firstOrNull()?.id
        }

        var inLibraryCredits: List<MediaItem> = emptyList()
        var otherCredits: List<MediaItem> = emptyList()

        if (tmdbId != null && prefs.hasTmdbAccess) {
            coroutineScope {
                val detailDeferred = async { mediaRepository.getTmdbPersonDetails(apiKey, tmdbId) }
                val creditsDeferred = async { mediaRepository.getTmdbPersonCombinedCredits(apiKey, tmdbId) }
                val jfSearchDeferred = if (
                    resolvedJfId.isNullOrBlank() && baseName.isNotBlank() &&
                    prefs.jellyfinServerUrl.isNotBlank() && prefs.jellyfinUserId.isNotBlank() && prefs.jellyfinAccessToken.isNotBlank()
                ) {
                    async {
                        mediaRepository.searchJellyfinPersons(
                            serverUrl = prefs.jellyfinServerUrl,
                            userId = prefs.jellyfinUserId,
                            token = prefs.jellyfinAccessToken,
                            query = baseName,
                            limit = 10
                        )
                    }
                } else null

                val tmdbDetail = detailDeferred.await()
                val tmdbCredits = creditsDeferred.await()
                if (jfSearchDeferred != null) {
                    val jfMatches = jfSearchDeferred.await()
                    resolvedJfId = jfMatches.firstOrNull { it.name.equals(baseName, ignoreCase = true) }?.id
                        ?: jfMatches.firstOrNull()?.id
                }

                if (tmdbDetail != null) {
                    if (tmdbDetail.name.isNotBlank()) baseName = tmdbDetail.name
                    if (!tmdbDetail.biography.isNullOrBlank()) biography = tmdbDetail.biography
                    birthday = tmdbDetail.birthday
                    deathday = tmdbDetail.deathday
                    placeOfBirth = tmdbDetail.placeOfBirth
                    knownForDepartment = tmdbDetail.knownForDepartment ?: knownForDepartment
                    if (!tmdbDetail.profilePath.isNullOrBlank()) {
                        baseProfile = "${ApiConfig.TMDB_IMAGE_BASE_W500}${tmdbDetail.profilePath}"
                    }
                }

                if (tmdbCredits != null) {
                    val split = splitTmdbPersonCredits(tmdbCredits, prefs)
                    inLibraryCredits = split.first
                    otherCredits = split.second
                }
            }
        }

        // Si viene de TMDB y no tenemos el ID de Jellyfin (p. ej. porque no había baseName previo),
        // resolverlo solo cuando aún no tenemos resolvedJfId.
        if (resolvedJfId.isNullOrBlank() && baseName.isNotBlank() &&
            prefs.jellyfinServerUrl.isNotBlank() && prefs.jellyfinUserId.isNotBlank() && prefs.jellyfinAccessToken.isNotBlank()
        ) {
            val jfMatches = mediaRepository.searchJellyfinPersons(
                serverUrl = prefs.jellyfinServerUrl,
                userId = prefs.jellyfinUserId,
                token = prefs.jellyfinAccessToken,
                query = baseName,
                limit = 10
            )
            resolvedJfId = jfMatches.firstOrNull { it.name.equals(baseName, ignoreCase = true) }?.id
                ?: jfMatches.firstOrNull()?.id
        }

        // Si no se obtuvieron títulos locales vía TMDB (o falló el proxy TMDB), consultar en Jellyfin por PersonIds / nombre
        if (inLibraryCredits.isEmpty() && (!resolvedJfId.isNullOrBlank() || baseName.isNotBlank())) {
            val jfEntities = mediaRepository.getItemsByPerson(
                serverUrl = prefs.jellyfinServerUrl,
                userId = prefs.jellyfinUserId,
                token = prefs.jellyfinAccessToken,
                personId = resolvedJfId,
                personName = baseName,
                limit = 60
            )
            inLibraryCredits = jfEntities
                .filterNot { it.type.equals("Series", ignoreCase = true) && it.totalItemCount != null && it.totalItemCount <= 0 }
                .map {
                    it.toOptimizedMediaItem(prefs.jellyfinServerUrl, prefs.jellyfinAccessToken, MediaSource.JELLYFIN)
                }
        }

        // Garantía mínima: si se entró desde la ficha de un título local y las consultas remotas no devolvieron nada,
        // incluir al menos la ficha de origen (o su serie padre si era un episodio).
        if (inLibraryCredits.isEmpty()) {
            val sourceId = sourceMediaHints.get(personKey)
            if (!sourceId.isNullOrBlank()) {
                val sourceEntity = mediaRepository.getItemById(sourceId)?.let { entity ->
                    if (entity.type.equals("Episode", ignoreCase = true) && !entity.seriesId.isNullOrBlank()) {
                        mediaRepository.getItemById(entity.seriesId) ?: entity
                    } else {
                        entity
                    }
                }
                if (sourceEntity != null) {
                    inLibraryCredits = listOf(
                        sourceEntity.toOptimizedMediaItem(
                            prefs.jellyfinServerUrl,
                            prefs.jellyfinAccessToken,
                            MediaSource.JELLYFIN
                        )
                    )
                }
            }
        }

        if (baseName.isBlank() && storedFav == null) return null

        val canonicalId = storedFav?.id
            ?: personKey.ifBlank { buildCanonicalPersonId(tmdbId, resolvedJfId) }

        val summary = PersonSummary(
            id = canonicalId,
            tmdbId = tmdbId,
            jellyfinId = resolvedJfId,
            name = baseName.ifBlank { storedFav?.name.orEmpty() },
            role = translateDepartment(knownForDepartment) ?: hint?.role ?: storedFav?.role,
            department = knownForDepartment,
            profileUrl = baseProfile,
            isFavorite = storedFav != null,
            favoritedAtMs = storedFav?.favoritedAtMs
        )

        val detail = PersonDetail(
            summary = summary,
            biography = biography?.trim()?.takeIf { it.isNotBlank() },
            birthday = birthday?.takeIf { it.isNotBlank() },
            deathday = deathday?.takeIf { it.isNotBlank() },
            placeOfBirth = placeOfBirth?.takeIf { it.isNotBlank() },
            knownForDepartment = translateDepartment(knownForDepartment),
            inLibraryCredits = inLibraryCredits,
            otherCredits = otherCredits
        )
        if (inLibraryCredits.isNotEmpty() || otherCredits.isNotEmpty() || detail.biography != null) {
            personDetailCache.put(cacheKey, detail)
        }
        return detail
    }

    private suspend fun splitTmdbPersonCredits(
        credits: TmdbPersonCombinedCreditsResponse,
        prefs: UserPreferences
    ): Pair<List<MediaItem>, List<MediaItem>> {
        val rankedRaw = rankCombinedCredits(credits)
        if (rankedRaw.isEmpty()) return emptyList<MediaItem>() to emptyList()

        val tmdbItems = rankedRaw.map { it.toTmdbItemDto() }
        val libraryMatches = filterToLibraryUseCase.filterTmdbItemsWithSource(
            tmdbItems = tmdbItems,
            serverUrl = prefs.jellyfinServerUrl,
            userId = prefs.jellyfinUserId,
            token = prefs.jellyfinAccessToken,
            maxCandidates = 40
        )

        val matchedTmdbKeys = libraryMatches.map { "${it.source.mediaType ?: ""}:${it.source.id}" }.toHashSet()
        val matchedTmdbIds = libraryMatches.mapNotNull { it.entity.tmdbId }.toHashSet()

        val inLibrary = libraryMatches.map { match ->
            match.entity.toOptimizedMediaItem(
                baseUrl = prefs.jellyfinServerUrl,
                token = prefs.jellyfinAccessToken,
                source = MediaSource.JELLYFIN
            )
        }

        val others = tmdbItems
            .filter { dto ->
                val key = "${dto.mediaType ?: ""}:${dto.id}"
                key !in matchedTmdbKeys && dto.id.toString() !in matchedTmdbIds
            }
            .take(30)
            .map { it.toDirectMediaItem(MediaSource.TMDB_RECOMMENDATION) }

        return inLibrary to others
    }

    private suspend fun loadJellyfinCredits(prefs: UserPreferences, itemId: String): List<PersonSummary> {
        if (prefs.jellyfinServerUrl.isBlank() || prefs.jellyfinUserId.isBlank() || prefs.jellyfinAccessToken.isBlank()) {
            return emptyList()
        }
        val people = mediaRepository.getItemPeople(
            serverUrl = prefs.jellyfinServerUrl,
            userId = prefs.jellyfinUserId,
            token = prefs.jellyfinAccessToken,
            itemId = itemId
        )
        return mapJellyfinPeople(people, prefs)
    }

    private suspend fun attachFavoriteFlags(people: List<PersonSummary>): List<PersonSummary> {
        if (people.isEmpty()) return people
        val favs = personDao.getFavoritePeople()
        if (favs.isEmpty()) return people
        val byId = favs.associateBy { it.id }
        val byTmdb = favs.filter { it.tmdbId != null }.associateBy { it.tmdbId!! }
        val byJf = favs.filter { !it.jellyfinId.isNullOrBlank() }.associateBy { it.jellyfinId!! }
        return people.map { p ->
            val match = byId[p.id]
                ?: p.tmdbId?.let { byTmdb[it] }
                ?: p.jellyfinId?.let { byJf[it] }
            if (match != null) {
                p.copy(isFavorite = true, favoritedAtMs = match.favoritedAtMs, jellyfinId = p.jellyfinId ?: match.jellyfinId)
            } else {
                p
            }
        }
    }

    private fun effectiveTmdbKey(prefs: UserPreferences): String =
        prefs.tmdbApiKey.takeIf { it.isNotBlank() } ?: DEFAULT_TMDB_API_KEY

    private fun JellyfinItemDto.toPersonSummary(prefs: UserPreferences): PersonSummary = PersonSummary(
        id = buildCanonicalPersonId(tmdbId = null, jellyfinId = id),
        jellyfinId = id,
        name = name.orEmpty(),
        role = null,
        department = null,
        profileUrl = JellyfinImageUtils.getPosterUrl(
            baseUrl = prefs.jellyfinServerUrl,
            itemId = id,
            imageTag = primaryImageTag ?: imageTags?.get("Primary"),
            token = prefs.jellyfinAccessToken,
            width = 300,
            height = 450
        )
    )

    private fun mapJellyfinPeople(people: List<JellyfinPersonDto>, prefs: UserPreferences): List<PersonSummary> {
        val directors = people.filter {
            it.type.equals("Director", ignoreCase = true) || it.type.equals("Creator", ignoreCase = true)
        }.take(2)
        val actors = people.filter { it.type.equals("Actor", ignoreCase = true) }.take(18)
        return (directors + actors)
            .distinctBy { it.id.ifBlank { it.name.orEmpty() } }
            .filter { !it.name.isNullOrBlank() }
            .map { dto ->
                PersonSummary(
                    id = buildCanonicalPersonId(tmdbId = null, jellyfinId = dto.id),
                    jellyfinId = dto.id.takeIf { it.isNotBlank() },
                    name = dto.name.orEmpty(),
                    role = dto.role?.takeIf { it.isNotBlank() } ?: translateJellyfinPersonType(dto.type),
                    department = dto.type,
                    profileUrl = JellyfinImageUtils.getPosterUrl(
                        baseUrl = prefs.jellyfinServerUrl,
                        itemId = dto.id,
                        imageTag = dto.primaryImageTag,
                        token = prefs.jellyfinAccessToken,
                        width = 300,
                        height = 450
                    )
                )
            }
    }

    private fun FavoritePersonEntity.toSummary(): PersonSummary = PersonSummary(
        id = id,
        tmdbId = tmdbId,
        jellyfinId = jellyfinId,
        name = name,
        role = role,
        department = department,
        profileUrl = profileUrl,
        isFavorite = true,
        favoritedAtMs = favoritedAtMs
    )
}

internal fun mapTmdbCredits(credits: TmdbCreditsResponse): List<PersonSummary> {
    val directors = credits.crew
        .filter { it.job.equals("Director", ignoreCase = true) || it.job.equals("Series Director", ignoreCase = true) }
        .distinctBy { it.id }
        .take(2)
        .map { crew ->
            PersonSummary(
                id = buildCanonicalPersonId(crew.id, null),
                tmdbId = crew.id,
                name = crew.name,
                role = "Dirección",
                department = crew.department,
                profileUrl = crew.profilePath?.let { "${ApiConfig.TMDB_IMAGE_BASE_W500}$it" }
            )
        }

    val seenIds = directors.mapNotNull { it.tmdbId }.toMutableSet()
    val cast = credits.cast
        .sortedBy { it.order ?: Int.MAX_VALUE }
        .filter { it.name.isNotBlank() && seenIds.add(it.id) }
        .take(18)
        .map { actor ->
            PersonSummary(
                id = buildCanonicalPersonId(actor.id, null),
                tmdbId = actor.id,
                name = actor.name,
                role = actor.character?.takeIf { it.isNotBlank() } ?: "Reparto",
                department = actor.knownForDepartment,
                profileUrl = actor.profilePath?.let { "${ApiConfig.TMDB_IMAGE_BASE_W500}$it" }
            )
        }

    return directors + cast
}

internal fun rankCombinedCredits(credits: TmdbPersonCombinedCreditsResponse): List<TmdbPersonCreditItemDto> {
    val keyCrew = credits.crew.filter {
        it.job.equals("Director", ignoreCase = true) ||
            it.job.equals("Creator", ignoreCase = true) ||
            it.job.equals("Writer", ignoreCase = true)
    }
    return (credits.cast + keyCrew)
        .asSequence()
        .filter { it.mediaType == "movie" || it.mediaType == "tv" }
        .filter { !(it.title ?: it.name).isNullOrBlank() }
        .sortedByDescending { (it.popularity ?: 0.0) + ((it.voteCount ?: 0) * 0.02) }
        .distinctBy { "${it.mediaType}:${it.id}" }
        .take(120)
        .toList()
}

private fun translateDepartment(department: String?): String? = when (department?.lowercase()) {
    "acting" -> "Interpretación"
    "directing" -> "Dirección"
    "writing" -> "Guion"
    "production" -> "Producción"
    "creator" -> "Creación"
    else -> department?.takeIf { it.isNotBlank() }
}

private fun translateJellyfinPersonType(type: String?): String? = when (type?.lowercase()) {
    "director" -> "Dirección"
    "writer" -> "Guion"
    "producer" -> "Producción"
    "actor" -> "Reparto"
    else -> type?.takeIf { it.isNotBlank() }
}
