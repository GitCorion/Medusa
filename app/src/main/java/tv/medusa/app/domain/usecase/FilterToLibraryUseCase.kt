package tv.medusa.app.domain.usecase

import tv.medusa.app.data.local.db.JellyfinMediaEntity
import tv.medusa.app.data.remote.tmdb.TmdbItemDto
import tv.medusa.app.data.remote.trakt.TraktMediaDto
import tv.medusa.app.data.repository.MediaRepository

/**
 * Resultado del cruce de un título de TMDB contra la biblioteca: la entidad local lista para
 * pintar/reproducir y el ítem original de TMDB (popularidad, voto, posición) que usa el
 * indexador de colecciones para ordenar.
 */
data class TmdbMatch(
    val entity: JellyfinMediaEntity,
    val source: TmdbItemDto,
    val position: Int
)

class FilterToLibraryUseCase(
    private val mediaRepository: MediaRepository
) {
    /**
     * Filters Trakt items against the user's Jellyfin library.
     * Uses strictly local SQLite (Room) index lookups (0.1ms per item).
     * NEVER sends remote search queries to Jellyfin to prevent server CPU overload.
     */
    suspend fun filterTraktItems(
        traktItems: List<TraktMediaDto>,
        serverUrl: String = "",
        userId: String = "",
        token: String = "",
        maxCandidates: Int = 20
    ): List<JellyfinMediaEntity> {
        val seenIds = mutableSetOf<String>()
        val results = mutableListOf<JellyfinMediaEntity>()

        for (item in traktItems) {
            if (results.size >= maxCandidates) break
            val tmdbId = item.ids.tmdb?.toString()
            val imdbId = item.ids.imdb
            val title = item.title
            val year = item.year

            val entity = mediaRepository.findLocal(
                tmdbId = tmdbId,
                imdbId = imdbId,
                title = title,
                year = year
            )
            if (entity != null && seenIds.add(entity.id)) {
                results.add(entity)
            }
        }
        return results
    }

    /**
     * Filtra ítems de TMDb (Trending, Streaming Providers, Recommendations) contra la
     * biblioteca de Jellyfin y conserva el ítem original de TMDB para poder indexar por
     * popularidad/posición.
     *
     * El cruce principal es por lotes: una consulta `tmdbId IN (...)` resuelve cientos de
     * candidatos de golpe. Solo los pocos que no tengan TMDB ID en la biblioteca caen al
     * fallback individual (título + año + fuzzy), que sigue siendo estrictamente local.
     */
    suspend fun filterTmdbItemsWithSource(
        tmdbItems: List<TmdbItemDto>,
        serverUrl: String = "",
        userId: String = "",
        token: String = "",
        maxCandidates: Int = 20
    ): List<TmdbMatch> {
        if (tmdbItems.isEmpty() || maxCandidates <= 0) return emptyList()

        data class Parsed(
            val item: TmdbItemDto,
            val position: Int,
            val isTv: Boolean,
            val tmdbId: String,
            val title: String?,
            val originalTitle: String?,
            val year: Int?
        )

        val parsed = tmdbItems.mapIndexed { index, item ->
            Parsed(
                item = item,
                position = index,
                isTv = !item.name.isNullOrBlank() || item.firstAirDate != null,
                tmdbId = item.id.toString(),
                title = item.title ?: item.name,
                originalTitle = item.originalTitle ?: item.originalName,
                year = (item.releaseDate ?: item.firstAirDate)?.take(4)?.toIntOrNull()
            )
        }

        // 1. Cruce por lotes: una consulta para cientos de TMDB IDs.
        val byTmdbId: Map<String, List<JellyfinMediaEntity>> = runCatching {
            mediaRepository.findLocalByTmdbIds(parsed.map { it.tmdbId }.distinct())
        }.getOrDefault(emptyList())
            .filter { !it.tmdbId.isNullOrBlank() && isPlayableLibraryCandidate(it) }
            .groupBy { it.tmdbId!! }

        // 2. Fallback por título también por lotes: cubre bibliotecas sin TMDB ID sin hacer
        //    una consulta por título (lo que haría inviable indexar miles de candidatos).
        val unmatchedForTitle = parsed.filter { p ->
            byTmdbId[p.tmdbId].isNullOrEmpty() && (!p.title.isNullOrBlank() || !p.originalTitle.isNullOrBlank())
        }
        val titlesToQuery = unmatchedForTitle.flatMap { listOfNotNull(it.title, it.originalTitle) }.distinct()
        val byTitle: Map<String, List<JellyfinMediaEntity>> = if (titlesToQuery.isNotEmpty()) {
            val matchedRows = runCatching {
                mediaRepository.findLocalByTitles(titlesToQuery)
            }.getOrDefault(emptyList())
                .filter(::isPlayableLibraryCandidate)
            buildMap<String, MutableList<JellyfinMediaEntity>> {
                for (row in matchedRows) {
                    getOrPut(normalizeTitle(row.title)) { mutableListOf() }.add(row)
                    row.originalTitle?.takeIf { it.isNotBlank() }?.let { orig ->
                        val normOrig = normalizeTitle(orig)
                        if (normOrig != normalizeTitle(row.title)) {
                            getOrPut(normOrig) { mutableListOf() }.add(row)
                        }
                    }
                }
            }
        } else {
            emptyMap()
        }

        // El fallback individual (fuzzy incluido) se limita a lotes pequeños (<= 25 ítems) para
        // evitar cientos de escaneos LIKE por pantalla en fichas de persona o catálogos grandes.
        val allowPerItemFallback = tmdbItems.size <= 25

        val seenIds = mutableSetOf<String>()
        val results = mutableListOf<TmdbMatch>()

        for (p in parsed) {
            if (results.size >= maxCandidates) break

            // 2a. Match directo por ID, respetando el tipo (Movie/BoxSet vs Series/Episode).
            // Si el TMDB ID coincide y el tipo coincide, la correspondencia es inequívoca:
            // NO se descarta por discrepancia de texto del título para no romper títulos traducidos
            // (ej. "The Odyssey" en Jellyfin vs "La Odisea" en TMDB).
            val typed = byTmdbId[p.tmdbId]
                ?.firstOrNull { matchesType(it, p.isTv) && isPlayableLibraryCandidate(it) }
            var entity = typed

            // Helper para validar si un candidato de fallback por título es admisible:
            // Si el candidato local ya tiene un tmdbId asignado y este difiere del que buscamos,
            // es una obra distinta en TMDB y NO debe emparejarse jamás.
            fun isFallbackCandidateValid(candidate: JellyfinMediaEntity, queryTitle: String): Boolean {
                if (!isPlayableLibraryCandidate(candidate)) return false
                if (!matchesType(candidate, p.isTv)) return false
                val hasConflictingTmdb = !candidate.tmdbId.isNullOrBlank() && candidate.tmdbId != p.tmdbId
                if (hasConflictingTmdb) return false
                if (!isYearCompatible(candidate, p.year)) return false
                return isPlausibleTitle(queryTitle, candidate)
            }

            // 2b. Match por título por lotes (sin queries individuales).
            if (entity == null && !p.title.isNullOrBlank()) {
                entity = byTitle[normalizeTitle(p.title)]
                    ?.firstOrNull { isFallbackCandidateValid(it, p.title) }
            }
            if (entity == null && !p.originalTitle.isNullOrBlank()) {
                entity = byTitle[normalizeTitle(p.originalTitle)]
                    ?.firstOrNull { isFallbackCandidateValid(it, p.originalTitle) }
            }

            // 2c. Último recurso individual: título exacto + año, título y fuzzy.
            //     Se exige compatibilidad de tipo y que no haya conflicto de ID TMDB.
            if (entity == null && allowPerItemFallback && !p.title.isNullOrBlank()) {
                val found = mediaRepository.findLocal(
                    tmdbId = p.tmdbId,
                    imdbId = null,
                    title = p.title,
                    year = p.year,
                    isTv = p.isTv
                )
                if (found != null && isFallbackCandidateValid(found, p.title)) {
                    entity = found
                }
                if (entity == null && !p.originalTitle.isNullOrBlank() && p.originalTitle != p.title) {
                    val foundOriginal = mediaRepository.findLocal(
                        tmdbId = p.tmdbId,
                        imdbId = null,
                        title = p.originalTitle,
                        year = p.year,
                        isTv = p.isTv
                    )
                    if (foundOriginal != null && isFallbackCandidateValid(foundOriginal, p.originalTitle)) {
                        entity = foundOriginal
                    }
                }
            }
            if (entity == null) continue

            // 4. Un episodio se resuelve a su serie padre para pintar la tarjeta correcta.
            if (entity.type.equals("Episode", ignoreCase = true)) {
                val resolvedParent = mediaRepository.findLocal(
                    tmdbId = p.tmdbId,
                    imdbId = null,
                    title = p.title,
                    year = p.year,
                    isTv = true
                )
                if (resolvedParent != null) {
                    if (!isPlayableLibraryCandidate(resolvedParent)) continue
                    entity = resolvedParent
                }
            } else if (!isPlayableLibraryCandidate(entity)) {
                continue
            }

            if (!seenIds.add(entity.id)) continue

            var updated = entity
            if (updated.tmdbId.isNullOrBlank()) {
                updated = updated.copy(tmdbId = p.tmdbId)
            }
            if (p.item.voteAverage != null && p.item.voteAverage > 0f) {
                updated = updated.copy(communityRating = p.item.voteAverage)
            }
            if (updated.primaryImageTag.isNullOrEmpty() && !p.item.posterPath.isNullOrBlank()) {
                updated = updated.copy(primaryImageTag = "tmdb:${p.item.posterPath}")
            }
            if (updated.backdropImageTag.isNullOrEmpty() && !p.item.backdropPath.isNullOrBlank()) {
                updated = updated.copy(backdropImageTag = "tmdb:${p.item.backdropPath}")
            }
            results.add(TmdbMatch(entity = updated, source = p.item, position = p.position))
        }
        return results
    }

    suspend fun filterTmdbItems(
        tmdbItems: List<TmdbItemDto>,
        serverUrl: String = "",
        userId: String = "",
        token: String = "",
        maxCandidates: Int = 20
    ): List<JellyfinMediaEntity> =
        filterTmdbItemsWithSource(tmdbItems, serverUrl, userId, token, maxCandidates)
            .map { it.entity }

    private fun matchesType(entity: JellyfinMediaEntity, isTv: Boolean): Boolean =
        if (isTv) {
            entity.type.equals("Series", ignoreCase = true) ||
                entity.type.equals("Episode", ignoreCase = true)
        } else {
            entity.type.equals("Movie", ignoreCase = true) ||
                entity.type.equals("BoxSet", ignoreCase = true)
        }

    private fun isPlayableLibraryCandidate(entity: JellyfinMediaEntity): Boolean =
        !(entity.type.equals("Series", ignoreCase = true) && entity.totalItemCount != null && entity.totalItemCount <= 0)

    private fun isPlausibleTitle(query: String, entity: JellyfinMediaEntity): Boolean {
        val cleanQuery = query.trim().lowercase().replace(Regex("[^a-z0-9]"), "")
        if (cleanQuery.isEmpty()) return false
        val cleanMatched = entity.title.trim().lowercase().replace(Regex("[^a-z0-9]"), "")
        val cleanOrig = (entity.originalTitle ?: "").trim().lowercase().replace(Regex("[^a-z0-9]"), "")
        if (cleanQuery == cleanMatched || (cleanOrig.isNotEmpty() && cleanQuery == cleanOrig)) {
            return true
        }
        // Solo permitir sufijo en el título local cuando la consulta tiene señal suficiente (>= 6 caracteres),
        // evitando falsos positivos por palabras cortas o spin-offs ("La Serie: Subtítulo").
        return cleanQuery.length >= 6 &&
            (cleanMatched.startsWith(cleanQuery) || (cleanOrig.isNotEmpty() && cleanOrig.startsWith(cleanQuery)))
    }

    private fun normalizeTitle(title: String): String = title.trim().lowercase()

    private fun isYearCompatible(entity: JellyfinMediaEntity, year: Int?): Boolean {
        if (year == null || entity.productionYear == null) return true
        return kotlin.math.abs(entity.productionYear - year) <= 1
    }
}
