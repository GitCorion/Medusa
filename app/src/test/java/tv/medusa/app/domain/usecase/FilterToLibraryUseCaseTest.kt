package tv.medusa.app.domain.usecase

import tv.medusa.app.data.local.db.FavoriteStateRow
import tv.medusa.app.data.local.db.JellyfinDao
import tv.medusa.app.data.local.db.JellyfinMediaEntity
import tv.medusa.app.data.local.db.LastPlayedTicksRow
import tv.medusa.app.data.local.db.LibraryStats
import tv.medusa.app.data.local.db.RunTimeTicksRow
import tv.medusa.app.data.remote.tmdb.TmdbItemDto
import tv.medusa.app.data.remote.trakt.TraktIdsDto
import tv.medusa.app.data.remote.trakt.TraktMediaDto
import tv.medusa.app.data.remote.trakt.TraktUserListDto
import tv.medusa.app.data.repository.MediaRepository
import tv.medusa.app.data.repository.deduplicateMediaEntities
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FakeJellyfinDao : JellyfinDao {
    private val localDb = mutableListOf<JellyfinMediaEntity>()

    fun setLocalItems(items: List<JellyfinMediaEntity>) {
        localDb.clear()
        localDb.addAll(items)
    }

    override suspend fun insertOrUpdateAll(items: List<JellyfinMediaEntity>) {
        items.forEach { insertOrUpdate(it) }
    }

    override fun getAllItems(): Flow<List<JellyfinMediaEntity>> = flowOf(localDb)

    override suspend fun getItemsMissingOverview(limit: Int): List<JellyfinMediaEntity> = emptyList()

    override suspend fun findByTmdbId(tmdbId: String): JellyfinMediaEntity? {
        return localDb.firstOrNull { it.tmdbId == tmdbId }
    }

    override suspend fun findByImdbId(imdbId: String): JellyfinMediaEntity? {
        return localDb.firstOrNull { it.imdbId == imdbId }
    }

    override suspend fun findByTmdbOrImdb(tmdbId: String?, imdbId: String?): JellyfinMediaEntity? {
        return localDb.firstOrNull {
            (tmdbId != null && it.tmdbId == tmdbId) || (imdbId != null && it.imdbId == imdbId)
        }
    }

    override suspend fun findByTmdbIds(tmdbIds: List<String>): List<JellyfinMediaEntity> {
        val ids = tmdbIds.toSet()
        return localDb.filter { it.tmdbId != null && it.tmdbId in ids }
    }

    override suspend fun findByTitles(titles: List<String>): List<JellyfinMediaEntity> {
        val wanted = titles.toSet()
        return localDb.filter {
            it.title.trim().lowercase() in wanted ||
                (it.originalTitle?.trim()?.lowercase() in wanted)
        }
    }

    override suspend fun findTvByTmdbOrImdb(tmdbId: String?, imdbId: String?): JellyfinMediaEntity? {
        return localDb.firstOrNull {
            it.type in listOf("Series", "Episode") &&
                ((tmdbId != null && it.tmdbId == tmdbId) || (imdbId != null && it.imdbId == imdbId))
        }
    }

    override suspend fun findMovieByTmdbOrImdb(tmdbId: String?, imdbId: String?): JellyfinMediaEntity? {
        return localDb.firstOrNull {
            it.type in listOf("Movie", "BoxSet") &&
                ((tmdbId != null && it.tmdbId == tmdbId) || (imdbId != null && it.imdbId == imdbId))
        }
    }

    override suspend fun getItemById(id: String): JellyfinMediaEntity? {
        return localDb.firstOrNull { it.id == id }
    }

    override suspend fun getItemsByIds(ids: List<String>): List<JellyfinMediaEntity> {
        val idSet = ids.toSet()
        return localDb.filter { it.id in idSet }
    }

    override suspend fun insertOrUpdate(item: JellyfinMediaEntity) {
        localDb.removeAll { it.id == item.id }
        localDb.add(item)
    }

    override suspend fun findByTitleAndYear(title: String, year: Int): JellyfinMediaEntity? {
        return localDb.firstOrNull { it.title.equals(title, ignoreCase = true) && it.productionYear == year }
    }

    override suspend fun findByTitle(title: String): JellyfinMediaEntity? {
        return localDb.firstOrNull { it.title.equals(title, ignoreCase = true) }
    }

    override suspend fun findByFuzzyTitle(title: String, year: Int?): JellyfinMediaEntity? {
        return localDb.firstOrNull { entity ->
            val baseMatch = entity.title.contains(title, ignoreCase = true) ||
                entity.originalTitle?.contains(title, ignoreCase = true) == true ||
                entity.seriesName?.contains(title, ignoreCase = true) == true
            // Replica el filtro de año del DAO real: mismo año, ±1 o desconocido en algún lado.
            val yearCompatible = year == null || entity.productionYear == null ||
                kotlin.math.abs(entity.productionYear - year) <= 1
            baseMatch && yearCompatible
        }
    }

    override suspend fun getEpisodesForSeries(seriesId: String): List<JellyfinMediaEntity> {
        return localDb.filter { it.seriesId == seriesId && it.type == "Episode" }
    }

    override suspend fun getSeriesByTitle(title: String): JellyfinMediaEntity? {
        return localDb.firstOrNull { it.type == "Series" && (it.title.equals(title, ignoreCase = true) || it.originalTitle?.equals(title, ignoreCase = true) == true) }
    }

    override suspend fun searchLocalMedia(query: String, limit: Int): List<JellyfinMediaEntity> {
        return localDb.filter { it.title.contains(query, ignoreCase = true) }.take(limit)
    }

    override suspend fun searchLocalMediaFts(match: String, limit: Int): List<JellyfinMediaEntity> {
        // El match viene en sintaxis FTS; para el test basta con extraer los términos alfanuméricos.
        val terms = Regex("[\\p{L}\\p{N}]+").findAll(match).map { it.value }.toList()
        return localDb.filter { entity ->
            terms.isEmpty() || terms.all { term ->
                entity.title.contains(term, ignoreCase = true) ||
                    entity.originalTitle?.contains(term, ignoreCase = true) == true
            }
        }.take(limit)
    }

    override suspend fun getAllLocalTitles(): List<String> {
        return localDb.filter { it.type in listOf("Movie", "Series") }.map { it.title }.distinct()
    }

    override suspend fun getAllIds(): List<String> = localDb.map { it.id }

    override fun getCountFlow(): Flow<Int> = flowOf(localDb.size)

    override suspend fun getMovies(): List<JellyfinMediaEntity> = localDb.filter { it.type == "Movie" }

    override suspend fun getSeries(): List<JellyfinMediaEntity> = localDb.filter { it.type == "Series" }

    override suspend fun getTopRatedLocal(limit: Int): List<JellyfinMediaEntity> = localDb.take(limit)

    override suspend fun getTopMoviesLocal(limit: Int): List<JellyfinMediaEntity> = localDb.filter { it.type == "Movie" }.take(limit)

    override suspend fun getTopSeriesLocal(limit: Int): List<JellyfinMediaEntity> = localDb.filter { it.type == "Series" }.take(limit)

    override suspend fun getItemsByGenre(genre: String, limit: Int): List<JellyfinMediaEntity> =
        localDb.filter { it.genres?.contains(genre, ignoreCase = true) == true }.take(limit)

    override suspend fun getMoviesByGenre(genre: String, limit: Int): List<JellyfinMediaEntity> =
        localDb.filter { it.type == "Movie" && it.genres?.contains(genre, ignoreCase = true) == true }.take(limit)

    override suspend fun getSeriesByGenre(genre: String, limit: Int): List<JellyfinMediaEntity> =
        localDb.filter { it.type == "Series" && it.genres?.contains(genre, ignoreCase = true) == true }.take(limit)

    override suspend fun getRecentMoviesByGenre(genre: String, limit: Int): List<JellyfinMediaEntity> =
        localDb.filter { it.type == "Movie" && it.genres?.contains(genre, ignoreCase = true) == true }
            .sortedByDescending { it.productionYear ?: 0 }.take(limit)

    override suspend fun getRecentSeriesByGenre(genre: String, limit: Int): List<JellyfinMediaEntity> =
        localDb.filter { it.type == "Series" && it.genres?.contains(genre, ignoreCase = true) == true }
            .sortedByDescending { it.productionYear ?: 0 }.take(limit)

    override suspend fun getWatchedGenres(): List<String> = emptyList()

    override suspend fun getAllGenresRaw(): List<String> = emptyList()

    override suspend fun getCount(): Int = localDb.size

    override fun getLibraryStatsFlow(): Flow<LibraryStats> = flowOf(
        LibraryStats(
            total = localDb.count { it.type == "Movie" || it.type == "Series" },
            movies = localDb.count { it.type == "Movie" },
            series = localDb.count { it.type == "Series" },
            episodesDirect = localDb.count { it.type == "Episode" },
            totalSeriesEpisodes = localDb.filter { it.type == "Series" }.sumOf { it.totalItemCount ?: 0 }
        )
    )

    override suspend fun getFavorites(): List<JellyfinMediaEntity> = localDb
        .filter { it.isFavorite }
        .sortedWith(
            compareByDescending<JellyfinMediaEntity> { it.favoritedAtMs ?: 0L }
                .thenByDescending { it.dateCreatedMs ?: 0L }
                .thenBy(String.CASE_INSENSITIVE_ORDER) { it.title }
        )

    override fun getFavoritesFlow(): Flow<List<JellyfinMediaEntity>> = flowOf(
        localDb.filter { it.isFavorite }.sortedWith(
            compareByDescending<JellyfinMediaEntity> { it.favoritedAtMs ?: 0L }
                .thenByDescending { it.dateCreatedMs ?: 0L }
                .thenBy(String.CASE_INSENSITIVE_ORDER) { it.title }
        )
    )

    override suspend fun updateFavoriteStatus(itemId: String, isFavorite: Boolean, favoritedAtMs: Long?) {
        val item = getItemById(itemId) ?: return
        insertOrUpdate(item.copy(isFavorite = isFavorite, favoritedAtMs = favoritedAtMs))
    }

    override suspend fun markFavoritePreservingTimestamp(itemId: String, favoritedAtMs: Long) {
        val item = getItemById(itemId) ?: return
        val nextTimestamp = if (item.isFavorite) item.favoritedAtMs else (item.favoritedAtMs ?: favoritedAtMs)
        insertOrUpdate(item.copy(isFavorite = true, favoritedAtMs = nextTimestamp))
    }

    override suspend fun clearFavoriteStatusForIds(ids: List<String>) {
        val idSet = ids.toSet()
        localDb.replaceAll { if (it.id in idSet) it.copy(isFavorite = false, favoritedAtMs = null) else it }
    }

    override suspend fun clearAllFavoriteFlags() {
        localDb.replaceAll { it.copy(isFavorite = false, favoritedAtMs = null) }
    }

    override suspend fun updateFavoriteStatusForIds(ids: List<String>, value: Boolean) {
        ids.forEach { id ->
            val item = getItemById(id) ?: return@forEach
            insertOrUpdate(item.copy(isFavorite = value))
        }
    }

    override suspend fun deleteByIds(ids: List<String>) {
        localDb.removeAll { it.id in ids }
    }

    override suspend fun deleteEpisodesBySeriesIds(seriesIds: List<String>) {
        localDb.removeAll { it.type == "Episode" && it.seriesId in seriesIds }
    }

    override suspend fun deleteOrphanedEpisodes() {
        val seriesIds = localDb.filter { it.type == "Series" }.map { it.id }.toSet()
        localDb.removeAll { it.type == "Episode" && !it.seriesId.isNullOrEmpty() && it.seriesId !in seriesIds }
    }

    override suspend fun getAllCatalogIds(): List<String> {
        return localDb.filter { it.type in listOf("Movie", "Series") }.map { it.id }
    }

    override suspend fun fixEmptySeriesPlayedStatus() {
        localDb.replaceAll {
            if (it.type == "Series" && (it.totalItemCount ?: -1) <= 0 && it.totalItemCount != null && it.isPlayed) {
                it.copy(isPlayed = false)
            } else {
                it
            }
        }
    }

    override suspend fun updatePlayedStatus(itemId: String, isPlayed: Boolean) {
        val item = getItemById(itemId) ?: return
        insertOrUpdate(item.copy(isPlayed = isPlayed, playbackPositionTicks = 0L))
    }

    override suspend fun getCachedOverviews(): List<tv.medusa.app.data.local.db.CachedOverviewDto> {
        return localDb.mapNotNull {
            if (it.overview != null) tv.medusa.app.data.local.db.CachedOverviewDto(it.id, it.overview, it.backdropImageTag) else null
        }
    }

    override suspend fun getAllCatalog(): List<JellyfinMediaEntity> {
        return localDb.filter { it.type in listOf("Movie", "Series") }
    }

    override suspend fun getCatalogForMatrixRestricted(): List<JellyfinMediaEntity> =
        getCatalogForMatrix()

    override suspend fun getSeasonalCandidates(
        query: androidx.sqlite.db.SupportSQLiteQuery
    ): List<JellyfinMediaEntity> = getAllCatalog()

    override suspend fun getCatalogForMatrix(): List<JellyfinMediaEntity> {
        // El motor de Medusa omite las columnas pesadas (overview, etc.); el fake las replica.
        return localDb
            .filter { it.type in listOf("Movie", "Series") }
            .map { it.copy(overview = null, originalTitle = null, tmdbId = null, imdbId = null, tvdbId = null, officialRating = null) }
    }

    override suspend fun getContinueWatchingLocal(limit: Int): List<JellyfinMediaEntity> {
        // Réplica de la consulta SQL: lo que está a medias o episodios NextUp con fecha de reproducción,
        // sin filas de serie ni películas con progreso 0; en empate de fecha gana el que está a medias.
        return localDb.filter { item ->
            !item.isPlayed && (
                item.playbackPositionTicks > 0L ||
                    (item.lastPlayedTicks > 0L && item.type == "Episode")
                )
        }
            .sortedWith(
                compareByDescending<JellyfinMediaEntity> { it.lastPlayedTicks }
                    .thenByDescending { it.playbackPositionTicks > 0L }
            )
            .take(limit)
    }

    override suspend fun getRecentlyPlayedLocal(limit: Int): List<JellyfinMediaEntity> {
        // Equivale a `ORDER BY rowid DESC`: el último insertado es el visto más recientemente.
        return localDb.filter { it.isPlayed }.reversed().take(limit)
    }

    override suspend fun updatePlaybackPosition(itemId: String, positionTicks: Long, isPlayed: Boolean, lastPlayedTicks: Long) {
        val index = localDb.indexOfFirst { it.id == itemId }
        if (index >= 0) {
            localDb[index] = localDb[index].copy(
                playbackPositionTicks = positionTicks,
                isPlayed = isPlayed,
                lastPlayedTicks = lastPlayedTicks
            )
        }
    }

    override suspend fun updateRunTimeTicksIfMissing(itemId: String, runTimeTicks: Long) {
        val index = localDb.indexOfFirst { it.id == itemId }
        if (index >= 0 && (localDb[index].runTimeTicks ?: 0L) <= 0L) {
            localDb[index] = localDb[index].copy(runTimeTicks = runTimeTicks)
        }
    }

    override suspend fun clearStaleEpisodesForSeries(seriesIds: Collection<String>, activeIds: Collection<String>) {
        for (i in localDb.indices) {
            val item = localDb[i]
            if (item.type == "Episode" && !item.isPlayed && item.seriesId in seriesIds && item.id !in activeIds) {
                localDb[i] = item.copy(playbackPositionTicks = 0L, lastPlayedTicks = 0L)
            }
        }
    }

    override suspend fun clearStaleContinueWatchingExcept(activeIds: Collection<String>) {
        for (i in localDb.indices) {
            val item = localDb[i]
            if (!item.isPlayed && item.type in listOf("Movie", "Episode") && item.id !in activeIds) {
                localDb[i] = item.copy(playbackPositionTicks = 0L, lastPlayedTicks = 0L)
            }
        }
    }

    override suspend fun clearAllContinueWatchingLocal() {
        for (i in localDb.indices) {
            val item = localDb[i]
            if (!item.isPlayed && item.type in listOf("Movie", "Episode")) {
                localDb[i] = item.copy(playbackPositionTicks = 0L, lastPlayedTicks = 0L)
            }
        }
    }

    override suspend fun getLatestLocal(limit: Int): List<JellyfinMediaEntity> {
        val epMaxBySeries = localDb.asSequence()
            .filter { it.type == "Episode" && !it.seriesId.isNullOrBlank() && (it.dateCreatedMs ?: 0L) > 0L }
            .groupBy { it.seriesId!! }
            .mapValues { (_, eps) -> eps.maxOf { it.dateCreatedMs!! } }
        val anyDated = localDb.any { (it.dateCreatedMs ?: 0L) > 0L } || epMaxBySeries.isNotEmpty()
        return if (anyDated) {
            localDb.filter { it.type in listOf("Movie", "Series") }
                .sortedByDescending {
                    val epMs = if (it.type == "Series") epMaxBySeries[it.id] ?: 0L else 0L
                    maxOf(it.dateCreatedMs ?: 0L, epMs)
                }
                .take(limit)
        } else {
            localDb.filter { it.type in listOf("Movie", "Series") }.takeLast(limit).reversed()
        }
    }

    override suspend fun getIdsMissingOverview(limit: Int): List<String> {
        return localDb.filter { it.overview.isNullOrBlank() }.map { it.id }.take(limit)
    }

    override suspend fun updateOverview(id: String, overview: String) {
        val index = localDb.indexOfFirst { it.id == id }
        if (index >= 0) {
            localDb[index] = localDb[index].copy(overview = overview)
        }
    }

    override suspend fun getItemsMissingPoster(limit: Int): List<JellyfinMediaEntity> {
        return localDb.filter { it.primaryImageTag.isNullOrBlank() && !it.tmdbId.isNullOrBlank() }.take(limit)
    }

    override suspend fun updatePrimaryImageTag(id: String, posterTag: String) {
        val index = localDb.indexOfFirst { it.id == id }
        if (index >= 0) {
            localDb[index] = localDb[index].copy(primaryImageTag = posterTag)
        }
    }

    override fun getAllItemsRestricted(): Flow<List<JellyfinMediaEntity>> = getAllItems()

    override suspend fun searchLocalMediaRestricted(query: String, limit: Int): List<JellyfinMediaEntity> = searchLocalMedia(query, limit)

    override suspend fun searchLocalMediaFtsRestricted(match: String, limit: Int): List<JellyfinMediaEntity> = searchLocalMediaFts(match, limit)

    override suspend fun getItemsByIdsRestricted(ids: List<String>): List<JellyfinMediaEntity> = getItemsByIds(ids)

    override suspend fun getMoviesRestricted(): List<JellyfinMediaEntity> = getMovies()

    override suspend fun getSeriesRestricted(): List<JellyfinMediaEntity> = getSeries()

    override suspend fun getAllCatalogRestricted(): List<JellyfinMediaEntity> = getAllCatalog()

    override suspend fun getContinueWatchingLocalRestricted(limit: Int): List<JellyfinMediaEntity> = getContinueWatchingLocal(limit)

    override suspend fun getKnownFavoriteIds(ids: Collection<String>): List<String> =
        localDb.filter { it.id in ids && it.isFavorite }.map { it.id }

    override suspend fun getKnownFavoriteStates(ids: Collection<String>): List<FavoriteStateRow> =
        localDb.filter { it.id in ids && it.isFavorite }
            .map { FavoriteStateRow(id = it.id, isFavorite = it.isFavorite, favoritedAtMs = it.favoritedAtMs) }

    override suspend fun getAllFavoriteIds(): List<String> =
        localDb.filter { it.isFavorite }.map { it.id }

    override suspend fun getKnownLastPlayedTicks(ids: Collection<String>): List<LastPlayedTicksRow> =
        localDb.filter { it.id in ids && it.lastPlayedTicks > 0L }
            .map { LastPlayedTicksRow(id = it.id, lastPlayedTicks = it.lastPlayedTicks) }

    override suspend fun getKnownRunTimeTicks(ids: Collection<String>): List<RunTimeTicksRow> =
        localDb.filter { it.id in ids && (it.runTimeTicks ?: 0L) > 0L }
            .map { RunTimeTicksRow(id = it.id, runTimeTicks = it.runTimeTicks!!) }

    override suspend fun getKnownDateCreatedMs(ids: Collection<String>): List<tv.medusa.app.data.local.db.DateCreatedMsRow> =
        localDb.filter { it.id in ids && (it.dateCreatedMs ?: 0L) > 0L }
            .map { tv.medusa.app.data.local.db.DateCreatedMsRow(id = it.id, dateCreatedMs = it.dateCreatedMs!!) }

    override suspend fun getKnownPremiereDateMs(ids: Collection<String>): List<tv.medusa.app.data.local.db.PremiereDateMsRow> =
        localDb.filter { it.id in ids && it.premiereDateMs != null && it.premiereDateMs != 0L }
            .map { tv.medusa.app.data.local.db.PremiereDateMsRow(id = it.id, premiereDateMs = it.premiereDateMs!!) }

    override suspend fun getKnownSeriesCounts(ids: Collection<String>): List<tv.medusa.app.data.local.db.SeriesCountsRow> =
        localDb.filter { it.id in ids && it.type.equals("Series", ignoreCase = true) && (it.totalItemCount != null || it.unplayedItemCount != null) }
            .map {
                tv.medusa.app.data.local.db.SeriesCountsRow(
                    id = it.id,
                    totalItemCount = it.totalItemCount,
                    unplayedItemCount = it.unplayedItemCount
                )
            }

    override suspend fun getLatestEpisodeDateCreatedBySeries(seriesIds: Collection<String>): List<tv.medusa.app.data.local.db.DateCreatedMsRow> =
        localDb.asSequence()
            .filter { it.type == "Episode" && it.seriesId in seriesIds && (it.dateCreatedMs ?: 0L) > 0L }
            .groupBy { it.seriesId!! }
            .map { (id, eps) -> tv.medusa.app.data.local.db.DateCreatedMsRow(id = id, dateCreatedMs = eps.maxOf { it.dateCreatedMs!! }) }

    override suspend fun getKnownSeriesLastPlayedTicks(seriesIds: Collection<String>): List<LastPlayedTicksRow> =
        localDb.asSequence()
            .filter { it.lastPlayedTicks > 0L }
            .filter { it.id in seriesIds || it.seriesId in seriesIds }
            .groupBy { it.seriesId ?: it.id }
            .map { (key, rows) -> LastPlayedTicksRow(id = key, lastPlayedTicks = rows.maxOf { it.lastPlayedTicks }) }

    override suspend fun getRecentlyPlayedLocalRestricted(limit: Int): List<JellyfinMediaEntity> = getRecentlyPlayedLocal(limit)

    override suspend fun getLatestLocalRestricted(limit: Int): List<JellyfinMediaEntity> = getLatestLocal(limit)

    override suspend fun getNewReleasesLocal(limit: Int): List<JellyfinMediaEntity> =
        localDb.filter { it.type in listOf("Movie", "Series") }
            .sortedByDescending { it.productionYear ?: 0 }
            .take(limit)

    override suspend fun getNewReleasesLocalRestricted(limit: Int): List<JellyfinMediaEntity> = getNewReleasesLocal(limit)

    override suspend fun getTopRatedLocalRestricted(limit: Int): List<JellyfinMediaEntity> = getTopRatedLocal(limit)

    override suspend fun getTopMoviesLocalRestricted(limit: Int): List<JellyfinMediaEntity> = getTopMoviesLocal(limit)

    override suspend fun getTopSeriesLocalRestricted(limit: Int): List<JellyfinMediaEntity> = getTopSeriesLocal(limit)

    override suspend fun getItemsByGenreRestricted(genre: String, limit: Int): List<JellyfinMediaEntity> = getItemsByGenre(genre, limit)

    override suspend fun getMoviesByGenreRestricted(genre: String, limit: Int): List<JellyfinMediaEntity> = getMoviesByGenre(genre, limit)

    override suspend fun getSeriesByGenreRestricted(genre: String, limit: Int): List<JellyfinMediaEntity> = getSeriesByGenre(genre, limit)

    override suspend fun getRecentMoviesByGenreRestricted(genre: String, limit: Int): List<JellyfinMediaEntity> = getRecentMoviesByGenre(genre, limit)

    override suspend fun getRecentSeriesByGenreRestricted(genre: String, limit: Int): List<JellyfinMediaEntity> = getRecentSeriesByGenre(genre, limit)

    override suspend fun getFavoritesRestricted(): List<JellyfinMediaEntity> = getFavorites()

    override fun getFavoritesFlowRestricted(): Flow<List<JellyfinMediaEntity>> = getFavoritesFlow()

    override suspend fun getRewatchableMoviesLocal(limit: Int): List<JellyfinMediaEntity> =
        localDb.filter { it.type == "Movie" && it.isPlayed }.take(limit)

    override suspend fun getRewatchableMoviesLocalRestricted(limit: Int): List<JellyfinMediaEntity> =
        getRewatchableMoviesLocal(limit)

    override suspend fun getBoxSetsLocal(limit: Int): List<JellyfinMediaEntity> =
        localDb.filter { it.type == "BoxSet" }.take(limit)

    override suspend fun getBoxSetsLocalRestricted(limit: Int): List<JellyfinMediaEntity> =
        getBoxSetsLocal(limit)

    override suspend fun getHiddenGemsLocal(limit: Int): List<JellyfinMediaEntity> =
        localDb.filter { !it.isPlayed }.take(limit)

    override suspend fun getHiddenGemsLocalRestricted(limit: Int): List<JellyfinMediaEntity> =
        getHiddenGemsLocal(limit)

    override suspend fun getSimilarByKeywords(tag1: String, tag2: String, genre: String, excludeId: String, limit: Int): List<JellyfinMediaEntity> =
        localDb.filter { it.id != excludeId }.take(limit)

    override suspend fun getSimilarByKeywordsRestricted(tag1: String, tag2: String, genre: String, excludeId: String, limit: Int): List<JellyfinMediaEntity> =
        getSimilarByKeywords(tag1, tag2, genre, excludeId, limit)

    override suspend fun getDocumentariesLocal(limit: Int): List<JellyfinMediaEntity> =
        localDb.filter { it.genres?.contains("documental", ignoreCase = true) == true || it.genres?.contains("documentary", ignoreCase = true) == true }.take(limit)

    override suspend fun getDocumentariesLocalRestricted(limit: Int): List<JellyfinMediaEntity> =
        getDocumentariesLocal(limit)

    override suspend fun getNationalCinemaLocal(pattern: String, limit: Int): List<JellyfinMediaEntity> =
        localDb.filter { it.type == "Movie" && (it.genres?.contains(pattern, ignoreCase = true) == true || it.tags?.contains(pattern, ignoreCase = true) == true) }.take(limit)

    override suspend fun getNationalCinemaLocalRestricted(pattern: String, limit: Int): List<JellyfinMediaEntity> =
        getNationalCinemaLocal(pattern, limit)

    override suspend fun getSpanishCinemaLocal(limit: Int): List<JellyfinMediaEntity> =
        getNationalCinemaLocal("españ", limit)

    override suspend fun getSpanishCinemaLocalRestricted(limit: Int): List<JellyfinMediaEntity> =
        getSpanishCinemaLocal(limit)

    override suspend fun clearAll() {
        localDb.clear()
    }

}

class FilterToLibraryUseCaseTest {

    @Test
    fun `filterTraktItems discards items not available in Jellyfin`() = runTest {
        val fakeDao = FakeJellyfinDao()
        val inLibraryEntity = JellyfinMediaEntity(
            id = "jf-100",
            title = "Inception",
            type = "Movie",
            tmdbId = "27205",
            imdbId = "tt1375666"
        )
        fakeDao.setLocalItems(listOf(inLibraryEntity))

        val repo = MediaRepository(fakeDao)
        val useCase = FilterToLibraryUseCase(repo)

        val traktItems = listOf(
            TraktMediaDto(
                title = "Inception",
                year = 2010,
                ids = TraktIdsDto(tmdb = 27205, imdb = "tt1375666")
            ),
            TraktMediaDto(
                title = "Avatar",
                year = 2009,
                ids = TraktIdsDto(tmdb = 19995, imdb = "tt0499549") // NOT in library!
            )
        )

        val filtered = useCase.filterTraktItems(traktItems)

        assertEquals(1, filtered.size)
        assertEquals("Inception", filtered[0].title)
        assertEquals("jf-100", filtered[0].id)
    }

    @Test
    fun `filterTmdbItems discards items not available in Jellyfin`() = runTest {
        val fakeDao = FakeJellyfinDao()
        val inLibraryEntity = JellyfinMediaEntity(
            id = "jf-200",
            title = "Interstellar",
            type = "Movie",
            tmdbId = "157336"
        )
        fakeDao.setLocalItems(listOf(inLibraryEntity))

        val repo = MediaRepository(fakeDao)
        val useCase = FilterToLibraryUseCase(repo)

        val tmdbItems = listOf(
            TmdbItemDto(id = 157336, title = "Interstellar"),
            TmdbItemDto(id = 999999, title = "Unknown Movie") // NOT in library!
        )

        val filtered = useCase.filterTmdbItems(tmdbItems)

        assertEquals(1, filtered.size)
        assertEquals("Interstellar", filtered[0].title)
        assertEquals("jf-200", filtered[0].id)
    }

    @Test
    fun `filterTmdbItems resolves episode match to parent series and keeps isPlayed false when not finished`() = runTest {
        val fakeDao = FakeJellyfinDao()
        val playedEpisode = JellyfinMediaEntity(
            id = "ep-101",
            title = "Día de la Libertad",
            type = "Episode",
            seriesId = "series-silo",
            seriesName = "Silo",
            tmdbId = "125988",
            isPlayed = true,
            seasonNumber = 1,
            episodeNumber = 1,
            totalItemCount = 10,
            unplayedItemCount = 9
        )
        fakeDao.setLocalItems(listOf(playedEpisode))

        val repo = MediaRepository(fakeDao)
        val useCase = FilterToLibraryUseCase(repo)

        val tmdbItems = listOf(
            TmdbItemDto(id = 125988, name = "Silo", firstAirDate = "2023-05-05")
        )

        val filtered = useCase.filterTmdbItems(tmdbItems)

        assertEquals(1, filtered.size)
        val item = filtered[0]
        assertEquals("Silo", item.title)
        assertEquals("Series", item.type)
        assertEquals(false, item.isPlayed) // Must NOT be marked as fully played
        assertEquals(10, item.totalItemCount)
        assertEquals(9, item.unplayedItemCount)
    }

    @Test
    fun `filterTmdbItems scans full candidate list and does not truncate before finding library matches`() = runTest {
        val fakeDao = FakeJellyfinDao()
        val movieAt35 = JellyfinMediaEntity(
            id = "movie-deep-match",
            title = "Deep Match Movie",
            type = "Movie",
            tmdbId = "99999"
        )
        fakeDao.setLocalItems(listOf(movieAt35))

        val repo = MediaRepository(fakeDao)
        val useCase = FilterToLibraryUseCase(repo)

        // Generar 40 items TMDB donde el match está en la posición 35
        val tmdbCandidates = (1..40).map { i ->
            if (i == 35) {
                TmdbItemDto(id = 99999, title = "Deep Match Movie")
            } else {
                TmdbItemDto(id = i.toLong(), title = "Random TMDB Title $i")
            }
        }

        val filtered = useCase.filterTmdbItems(tmdbCandidates, maxCandidates = 20)

        assertEquals(1, filtered.size)
        assertEquals("movie-deep-match", filtered[0].id)
    }

    @Test
    fun `filterTmdbItems does not leak unrelated local sequels into a recent trending row`() = runTest {
        val fakeDao = FakeJellyfinDao()
        // "Super Mario 3" no tiene tmdbId local: antes el LIKE '%super mario%' lo colaba en la
        // fila de una plataforma que emitía un estreno reciente.
        val marioBros3 = JellyfinMediaEntity(
            id = "jf-mario3",
            title = "Super Mario 3",
            type = "Movie",
            productionYear = 1991
        )
        fakeDao.setLocalItems(listOf(marioBros3))

        val repo = MediaRepository(fakeDao)
        val useCase = FilterToLibraryUseCase(repo)

        val trending = listOf(
            TmdbItemDto(id = 1_200_000, title = "Super Mario", releaseDate = "2026-04-01")
        )

        val filtered = useCase.filterTmdbItems(trending)

        assertTrue("Un estreno de 2026 no debe emparejar con una película de 1991", filtered.isEmpty())
    }

    @Test
    fun `filterTmdbItems fuzzy matches local title with a year-compatible suffix`() = runTest {
        val fakeDao = FakeJellyfinDao()
        val localWithSuffix = JellyfinMediaEntity(
            id = "jf-mario-bros",
            title = "Super Mario Bros. La película",
            type = "Movie",
            tmdbId = null,
            productionYear = 2023
        )
        fakeDao.setLocalItems(listOf(localWithSuffix))

        val repo = MediaRepository(fakeDao)
        val useCase = FilterToLibraryUseCase(repo)

        val tmdbItems = listOf(
            TmdbItemDto(id = 776_503, title = "Super Mario Bros.", releaseDate = "2023-04-05")
        )

        val filtered = useCase.filterTmdbItems(tmdbItems)

        assertEquals(1, filtered.size)
        assertEquals("jf-mario-bros", filtered[0].id)
    }

    @Test
    fun `filterTmdbItems does not match a movie with a same-title series`() = runTest {
        val fakeDao = FakeJellyfinDao()
        val series = JellyfinMediaEntity(
            id = "series-resident-evil",
            title = "Resident Evil",
            type = "Series",
            tmdbId = "108296",
            productionYear = 2022
        )
        fakeDao.setLocalItems(listOf(series))

        val repo = MediaRepository(fakeDao)
        val useCase = FilterToLibraryUseCase(repo)

        // Película "Resident Evil" (2026) que NO está en la biblioteca. Comparte título con
        // la serie de 2022: no debe emparejarse ignorando el tipo.
        val tmdbMovie = listOf(
            TmdbItemDto(id = 1_423_191, title = "Resident Evil", releaseDate = "2026-09-16")
        )

        val filtered = useCase.filterTmdbItems(tmdbMovie, maxCandidates = 10)

        assertTrue("Una película no debe emparejar con una serie del mismo título", filtered.isEmpty())
    }

    @Test
    fun `filterTmdbItems still matches a tv item with its series`() = runTest {
        val fakeDao = FakeJellyfinDao()
        val series = JellyfinMediaEntity(
            id = "series-resident-evil",
            title = "Resident Evil",
            type = "Series",
            tmdbId = "108296",
            productionYear = 2022
        )
        fakeDao.setLocalItems(listOf(series))

        val repo = MediaRepository(fakeDao)
        val useCase = FilterToLibraryUseCase(repo)

        val tmdbTv = listOf(
            TmdbItemDto(id = 108_296, name = "Resident Evil", firstAirDate = "2022-07-14")
        )

        val filtered = useCase.filterTmdbItems(tmdbTv, maxCandidates = 10)

        assertEquals(1, filtered.size)
        assertEquals("series-resident-evil", filtered[0].id)
    }

    @Test
    fun `filterTmdbItems does not match a candidate with same title when it has a conflicting tmdbId`() = runTest {
        val fakeDao = FakeJellyfinDao()
        // Versión antigua o diferente de "La Odisea" en la biblioteca con su propio tmdbId (ej. 1954 con ID 23075)
        val oldOdyssey = JellyfinMediaEntity(
            id = "jf-odisea-1954",
            title = "La Odisea",
            type = "Movie",
            tmdbId = "23075",
            productionYear = 1954
        )
        fakeDao.setLocalItems(listOf(oldOdyssey))

        val repo = MediaRepository(fakeDao)
        val useCase = FilterToLibraryUseCase(repo)

        // Superproducción de 2026 en Top 1 de TMDB (ID 1368337)
        val trendingTmdb = listOf(
            TmdbItemDto(id = 1_368_337, title = "La Odisea", releaseDate = "2026-07-15")
        )

        val filtered = useCase.filterTmdbItems(trendingTmdb, maxCandidates = 10)

        assertTrue("Un estreno no debe emparejarse con otra versión que ya tiene un tmdbId diferente", filtered.isEmpty())
    }

    @Test
    fun `filterTmdbItems matches by tmdbId even when localized title in library is in English and TMDB is in Spanish`() = runTest {
        val fakeDao = FakeJellyfinDao()
        // La biblioteca tiene la película nombrada en inglés "The Odyssey" con el TMDB ID 1368337
        val famousOdyssey = JellyfinMediaEntity(
            id = "jf-odyssey-2026",
            title = "The Odyssey",
            originalTitle = "The Odyssey",
            type = "Movie",
            tmdbId = "1368337",
            productionYear = 2026
        )
        fakeDao.setLocalItems(listOf(famousOdyssey))

        val repo = MediaRepository(fakeDao)
        val useCase = FilterToLibraryUseCase(repo)

        // TMDB devuelve el título traducido al español "La Odisea"
        val tmdbItem = listOf(
            TmdbItemDto(id = 1_368_337, title = "La Odisea", originalTitle = "The Odyssey", releaseDate = "2026-07-15")
        )

        val filtered = useCase.filterTmdbItems(tmdbItem, maxCandidates = 10)

        assertEquals(1, filtered.size)
        assertEquals("jf-odyssey-2026", filtered[0].id)
    }

    @Test
    fun `filterTmdbItems matches by title fallback only when candidate has no tmdbId and year is compatible`() = runTest {
        val fakeDao = FakeJellyfinDao()
        val localUntagged = JellyfinMediaEntity(
            id = "jf-untagged-2024",
            title = "Película Sin Tag",
            type = "Movie",
            tmdbId = null,
            productionYear = 2024
        )
        fakeDao.setLocalItems(listOf(localUntagged))

        val repo = MediaRepository(fakeDao)
        val useCase = FilterToLibraryUseCase(repo)

        val tmdbItem = listOf(
            TmdbItemDto(id = 888_999, title = "Película Sin Tag", releaseDate = "2024-03-01")
        )

        val filtered = useCase.filterTmdbItems(tmdbItem, maxCandidates = 10)

        assertEquals(1, filtered.size)
        assertEquals("jf-untagged-2024", filtered[0].id)
    }

    @Test
    fun `deduplicateMediaEntities merges duplicate versions of same movie without merging sequels`() {
        val movie1080p = JellyfinMediaEntity(
            id = "m1-1080p",
            title = "Dune (1080p)",
            type = "Movie",
            tmdbId = "438631",
            productionYear = 2021,
            isPlayed = false
        )
        val movie4k = JellyfinMediaEntity(
            id = "m1-4k",
            title = "Dune",
            type = "Movie",
            tmdbId = "438631",
            productionYear = 2021,
            isPlayed = true,
            playbackPositionTicks = 5000000000L
        )
        val sequel = JellyfinMediaEntity(
            id = "m2-dune2",
            title = "Dune: Parte Dos",
            type = "Movie",
            tmdbId = "693134",
            productionYear = 2024,
            isPlayed = false
        )

        val inputList = listOf(movie1080p, movie4k, sequel)
        val deduplicated = inputList.deduplicateMediaEntities()

        assertEquals(2, deduplicated.size)

        val dune1 = deduplicated.first { it.tmdbId == "438631" }
        assertEquals("Dune", dune1.title)
        assertEquals(true, dune1.isPlayed)
        assertEquals(5000000000L, dune1.playbackPositionTicks)

        val dune2 = deduplicated.first { it.tmdbId == "693134" }
        assertEquals("Dune: Parte Dos", dune2.title)
    }

    @Test
    fun `deduplicateMediaEntities merges series with same title`() {
        val a = JellyfinMediaEntity(id = "s1-a", title = "The Bear", type = "Series", productionYear = 2022)
        val b = JellyfinMediaEntity(id = "s1-b", title = "the bear ", type = "Series", productionYear = 2022, isPlayed = true)

        val deduplicated = listOf(a, b).deduplicateMediaEntities()

        assertEquals(1, deduplicated.size)
        assertEquals(true, deduplicated[0].isPlayed)
    }

    @Test
    fun `deduplicateMediaEntities does not merge movies with same title but different year`() {
        val original = JellyfinMediaEntity(id = "m-a", title = "Dune", type = "Movie", productionYear = 1984)
        val remake = JellyfinMediaEntity(id = "m-b", title = "Dune", type = "Movie", productionYear = 2021)

        val deduplicated = listOf(original, remake).deduplicateMediaEntities()

        assertEquals(2, deduplicated.size)
    }

    @Test
    fun `isUserHidden returns false by default when no hidden lists are configured`() {
        val moviesList = TraktUserListDto(name = "Películas", ids = TraktIdsDto(trakt = 101, slug = "peliculas"))
        val seriesList = TraktUserListDto(name = "Series", ids = TraktIdsDto(trakt = 102, slug = "series"))
        val customList = TraktUserListDto(name = "Top 100 Sci-Fi", ids = TraktIdsDto(trakt = 103, slug = "top-100-sci-fi"))

        val emptyHiddenKeys = emptySet<String>()
        assertFalse(moviesList.isUserHidden(emptyHiddenKeys))
        assertFalse(seriesList.isUserHidden(emptyHiddenKeys))
        assertFalse(customList.isUserHidden(emptyHiddenKeys))
    }

    @Test
    fun `isUserHidden matches list by id, slug or name`() {
        val moviesList = TraktUserListDto(name = "Películas", ids = TraktIdsDto(trakt = 101, slug = "peliculas"))
        val seriesList = TraktUserListDto(name = "Series", ids = TraktIdsDto(trakt = 102, slug = "series"))
        val customList = TraktUserListDto(name = "Top 100 Sci-Fi", ids = TraktIdsDto(trakt = 103, slug = "top-100-sci-fi"))

        // Ocultar por nombre exacto normalizado
        val hiddenByName = setOf("películas")
        assertTrue(moviesList.isUserHidden(hiddenByName))
        assertFalse(seriesList.isUserHidden(hiddenByName))

        // Ocultar por slug
        val hiddenBySlug = setOf("series")
        assertTrue(seriesList.isUserHidden(hiddenBySlug))
        assertFalse(moviesList.isUserHidden(hiddenBySlug))

        // Ocultar por ID numérico de Trakt
        val hiddenById = setOf("103")
        assertTrue(customList.isUserHidden(hiddenById))
        assertFalse(moviesList.isUserHidden(hiddenById))
    }

    @Test
    fun `filterTmdbItems excludes empty series with totalItemCount equal to 0`() = runTest {
        val fakeDao = FakeJellyfinDao()
        val emptySeries = JellyfinMediaEntity(
            id = "series-empty-graham",
            title = "The Graham Norton Show",
            type = "Series",
            tmdbId = "1220",
            totalItemCount = 0
        )
        fakeDao.setLocalItems(listOf(emptySeries))

        val repo = MediaRepository(fakeDao)
        val useCase = FilterToLibraryUseCase(repo)

        val tmdbItems = listOf(
            TmdbItemDto(id = 1220, name = "The Graham Norton Show", firstAirDate = "2007-02-22")
        )

        val filtered = useCase.filterTmdbItems(tmdbItems, maxCandidates = 10)
        assertTrue("Una serie con 0 capítulos no debe marcarse como disponible en biblioteca", filtered.isEmpty())
    }

    @Test
    fun `filterTmdbItems does not falsely match spinoff or short substring titles when tmdbId differs`() = runTest {
        val fakeDao = FakeJellyfinDao()
        val walkingDead = JellyfinMediaEntity(
            id = "series-twd",
            title = "The Walking Dead",
            type = "Series",
            tmdbId = null,
            productionYear = 2023,
            totalItemCount = 177
        )
        val darkSeries = JellyfinMediaEntity(
            id = "series-dark",
            title = "Dark Shadows Forever",
            type = "Series",
            tmdbId = null,
            productionYear = 2019,
            totalItemCount = 12
        )
        fakeDao.setLocalItems(listOf(walkingDead, darkSeries))

        val repo = MediaRepository(fakeDao)
        val useCase = FilterToLibraryUseCase(repo)

        val tmdbItems = listOf(
            TmdbItemDto(id = 211_684, name = "The Walking Dead: Daryl Dixon", firstAirDate = "2023-09-10"),
            TmdbItemDto(id = 70_523, name = "Dark", firstAirDate = "2017-12-01")
        )

        val filtered = useCase.filterTmdbItems(tmdbItems, maxCandidates = 10)
        assertTrue("Ni un spin-off ni un título corto ambiguo deben emparejarse falsamente", filtered.isEmpty())
    }
}
