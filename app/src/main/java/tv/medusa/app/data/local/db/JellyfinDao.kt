package tv.medusa.app.data.local.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.RawQuery
import androidx.sqlite.db.SupportSQLiteQuery
import kotlinx.coroutines.flow.Flow

@Dao
interface JellyfinDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOrUpdateAll(items: List<JellyfinMediaEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOrUpdate(item: JellyfinMediaEntity)

    @Query("SELECT * FROM jellyfin_media")
    fun getAllItems(): Flow<List<JellyfinMediaEntity>>

    @Query("SELECT * FROM jellyfin_media WHERE id IN (SELECT mediaId FROM allowed_media_ids)")
    fun getAllItemsRestricted(): Flow<List<JellyfinMediaEntity>>

    @Query("SELECT * FROM jellyfin_media WHERE tmdbId = :tmdbId AND NOT (type = 'Series' AND totalItemCount IS NOT NULL AND totalItemCount <= 0) ORDER BY CASE WHEN type = 'Series' THEN 0 WHEN type = 'Movie' THEN 1 ELSE 2 END LIMIT 1")
    suspend fun findByTmdbId(tmdbId: String): JellyfinMediaEntity?

    @Query("SELECT * FROM jellyfin_media WHERE imdbId = :imdbId AND NOT (type = 'Series' AND totalItemCount IS NOT NULL AND totalItemCount <= 0) ORDER BY CASE WHEN type = 'Series' THEN 0 WHEN type = 'Movie' THEN 1 ELSE 2 END LIMIT 1")
    suspend fun findByImdbId(imdbId: String): JellyfinMediaEntity?

    @Query("SELECT * FROM jellyfin_media WHERE ((:tmdbId IS NOT NULL AND tmdbId = :tmdbId) OR (:imdbId IS NOT NULL AND imdbId = :imdbId)) AND NOT (type = 'Series' AND totalItemCount IS NOT NULL AND totalItemCount <= 0) ORDER BY CASE WHEN type = 'Series' THEN 0 WHEN type = 'Movie' THEN 1 ELSE 2 END LIMIT 1")
    suspend fun findByTmdbOrImdb(tmdbId: String?, imdbId: String?): JellyfinMediaEntity?

    /**
     * Cruce por lotes para el descubrimiento: una sola consulta resuelve cientos de IDs TMDB
     * en vez de una query por título. El llamador debe trocear en bloques &lt; 999 (límite de
     * variables de SQLite).
     */
    @Query("SELECT * FROM jellyfin_media WHERE tmdbId IN (:tmdbIds) AND NOT (type = 'Series' AND totalItemCount IS NOT NULL AND totalItemCount <= 0)")
    suspend fun findByTmdbIds(tmdbIds: List<String>): List<JellyfinMediaEntity>

    /** Fallback por lotes por título normalizado (`titleLower` / `originalTitleLower`) para bibliotecas sin TMDB ID. */
    @Query("SELECT * FROM jellyfin_media WHERE (titleLower IN (:titles) OR originalTitleLower IN (:titles)) AND NOT (type = 'Series' AND totalItemCount IS NOT NULL AND totalItemCount <= 0)")
    suspend fun findByTitles(titles: List<String>): List<JellyfinMediaEntity>

    @Query("SELECT * FROM jellyfin_media WHERE type IN ('Series', 'Episode') AND NOT (type = 'Series' AND totalItemCount IS NOT NULL AND totalItemCount <= 0) AND ((:tmdbId IS NOT NULL AND tmdbId = :tmdbId) OR (:imdbId IS NOT NULL AND imdbId = :imdbId)) ORDER BY CASE WHEN type = 'Series' THEN 0 ELSE 1 END LIMIT 1")
    suspend fun findTvByTmdbOrImdb(tmdbId: String?, imdbId: String?): JellyfinMediaEntity?

    @Query("SELECT * FROM jellyfin_media WHERE type IN ('Movie', 'BoxSet') AND ((:tmdbId IS NOT NULL AND tmdbId = :tmdbId) OR (:imdbId IS NOT NULL AND imdbId = :imdbId)) LIMIT 1")
    suspend fun findMovieByTmdbOrImdb(tmdbId: String?, imdbId: String?): JellyfinMediaEntity?

    @Query("SELECT * FROM jellyfin_media WHERE (titleLower = LOWER(:title) OR originalTitleLower = LOWER(:title) OR seriesNameLower = LOWER(:title)) AND productionYear = :year AND NOT (type = 'Series' AND totalItemCount IS NOT NULL AND totalItemCount <= 0) ORDER BY CASE WHEN type = 'Series' THEN 0 WHEN type = 'Movie' THEN 1 ELSE 2 END LIMIT 1")
    suspend fun findByTitleAndYear(title: String, year: Int): JellyfinMediaEntity?

    @Query("SELECT * FROM jellyfin_media WHERE (titleLower = LOWER(:title) OR originalTitleLower = LOWER(:title) OR seriesNameLower = LOWER(:title)) AND NOT (type = 'Series' AND totalItemCount IS NOT NULL AND totalItemCount <= 0) ORDER BY CASE WHEN type = 'Series' THEN 0 WHEN type = 'Movie' THEN 1 ELSE 2 END LIMIT 1")
    suspend fun findByTitle(title: String): JellyfinMediaEntity?

    /**
     * Último recurso de emparejamiento por subcadena de título, **acotado por año**.
     *
     * El `LIKE '%título%'` era demasiado laxo: un título de TMDB como "Super Mario" podía colarse
     * en la fila de una plataforma ajena al coincidir con la subcadena de "Super Mario 3". Ahora
     * solo se acepta la coincidencia si el año es compatible (mismo año, ±1 o desconocido en
     * alguno de los dos lados) y, en empate, se prioriza el título local más corto (la coincidencia
     * más ajustada) sobre la coincidencia más larga.
     */
    @Query(
        """
        SELECT * FROM jellyfin_media
        WHERE type IN ('Movie', 'Series', 'BoxSet')
          AND NOT (type = 'Series' AND totalItemCount IS NOT NULL AND totalItemCount <= 0)
          AND (LOWER(title) LIKE '%' || LOWER(:title) || '%'
            OR LOWER(originalTitle) LIKE '%' || LOWER(:title) || '%'
            OR LOWER(seriesName) LIKE '%' || LOWER(:title) || '%')
          AND (:year IS NULL OR productionYear IS NULL OR ABS(productionYear - :year) <= 1)
        ORDER BY
            CASE WHEN :year IS NOT NULL AND productionYear = :year THEN 0
                 WHEN productionYear IS NULL THEN 1
                 ELSE 2 END,
            LENGTH(title) ASC
        LIMIT 1
        """
    )
    suspend fun findByFuzzyTitle(title: String, year: Int?): JellyfinMediaEntity?

    @Query("SELECT * FROM jellyfin_media WHERE seriesId = :seriesId AND type = 'Episode'")
    suspend fun getEpisodesForSeries(seriesId: String): List<JellyfinMediaEntity>

    @Query("SELECT * FROM jellyfin_media WHERE (titleLower = LOWER(:title) OR originalTitleLower = LOWER(:title)) AND type = 'Series' AND (totalItemCount IS NULL OR totalItemCount > 0) LIMIT 1")
    suspend fun getSeriesByTitle(title: String): JellyfinMediaEntity?

    @Query(
        """
        SELECT jm.* FROM jellyfin_media jm
        LEFT JOIN (SELECT mediaId, MAX(score) AS maxScore FROM collection_items GROUP BY mediaId) ci ON ci.mediaId = jm.id
        WHERE jm.type IN ('Movie', 'Series')
          AND NOT (jm.type = 'Series' AND jm.totalItemCount IS NOT NULL AND jm.totalItemCount <= 0)
          AND (LOWER(jm.title) LIKE '%' || LOWER(:query) || '%' OR LOWER(jm.originalTitle) LIKE '%' || LOWER(:query) || '%')
        ORDER BY
          (COALESCE(ci.maxScore, 0.0) / (COALESCE(ci.maxScore, 0.0) + 12.0) * COALESCE(jm.communityRating, 6.0) +
           12.0 / (COALESCE(ci.maxScore, 0.0) + 12.0) * 6.5) DESC,
          COALESCE(ci.maxScore, 0.0) DESC,
          COALESCE(jm.communityRating, 0.0) DESC
        LIMIT :limit
        """
    )
    suspend fun searchLocalMedia(query: String, limit: Int = 40): List<JellyfinMediaEntity>

    @Query(
        """
        SELECT jm.* FROM jellyfin_media jm
        LEFT JOIN (SELECT mediaId, MAX(score) AS maxScore FROM collection_items GROUP BY mediaId) ci ON ci.mediaId = jm.id
        WHERE jm.type IN ('Movie', 'Series')
          AND NOT (jm.type = 'Series' AND jm.totalItemCount IS NOT NULL AND jm.totalItemCount <= 0)
          AND (LOWER(jm.title) LIKE '%' || LOWER(:query) || '%' OR LOWER(jm.originalTitle) LIKE '%' || LOWER(:query) || '%')
          AND jm.id IN (SELECT mediaId FROM allowed_media_ids)
        ORDER BY
          (COALESCE(ci.maxScore, 0.0) / (COALESCE(ci.maxScore, 0.0) + 12.0) * COALESCE(jm.communityRating, 6.0) +
           12.0 / (COALESCE(ci.maxScore, 0.0) + 12.0) * 6.5) DESC,
          COALESCE(ci.maxScore, 0.0) DESC,
          COALESCE(jm.communityRating, 0.0) DESC
        LIMIT :limit
        """
    )
    suspend fun searchLocalMediaRestricted(query: String, limit: Int = 40): List<JellyfinMediaEntity>

    /**
     * Búsqueda de texto completo (FTS4) sobre título y título original. [:match] debe venir ya
     * formateado como expresión MATCH (ver `LocalMediaRepository.buildFtsQuery`).
     */
    @Query(
        """
        SELECT jm.* FROM jellyfin_media jm
        JOIN jellyfin_media_fts ON jm.rowid = jellyfin_media_fts.rowid
        LEFT JOIN (SELECT mediaId, MAX(score) AS maxScore FROM collection_items GROUP BY mediaId) ci ON ci.mediaId = jm.id
        WHERE jellyfin_media_fts MATCH :match
        AND jm.type IN ('Movie', 'Series')
        AND NOT (jm.type = 'Series' AND jm.totalItemCount IS NOT NULL AND jm.totalItemCount <= 0)
        ORDER BY
          (COALESCE(ci.maxScore, 0.0) / (COALESCE(ci.maxScore, 0.0) + 12.0) * COALESCE(jm.communityRating, 6.0) +
           12.0 / (COALESCE(ci.maxScore, 0.0) + 12.0) * 6.5) DESC,
          COALESCE(ci.maxScore, 0.0) DESC,
          COALESCE(jm.communityRating, 0.0) DESC
        LIMIT :limit
        """
    )
    suspend fun searchLocalMediaFts(match: String, limit: Int = 40): List<JellyfinMediaEntity>

    /**
     * Búsqueda FTS4 restringida a los IDs permitidos (control parental).
     */
    @Query(
        """
        SELECT jm.* FROM jellyfin_media jm
        JOIN jellyfin_media_fts ON jm.rowid = jellyfin_media_fts.rowid
        LEFT JOIN (SELECT mediaId, MAX(score) AS maxScore FROM collection_items GROUP BY mediaId) ci ON ci.mediaId = jm.id
        WHERE jellyfin_media_fts MATCH :match
        AND jm.type IN ('Movie', 'Series')
        AND NOT (jm.type = 'Series' AND jm.totalItemCount IS NOT NULL AND jm.totalItemCount <= 0)
        AND jm.id IN (SELECT mediaId FROM allowed_media_ids)
        ORDER BY
          (COALESCE(ci.maxScore, 0.0) / (COALESCE(ci.maxScore, 0.0) + 12.0) * COALESCE(jm.communityRating, 6.0) +
           12.0 / (COALESCE(ci.maxScore, 0.0) + 12.0) * 6.5) DESC,
          COALESCE(ci.maxScore, 0.0) DESC,
          COALESCE(jm.communityRating, 0.0) DESC
        LIMIT :limit
        """
    )
    suspend fun searchLocalMediaFtsRestricted(match: String, limit: Int = 40): List<JellyfinMediaEntity>

    @Query("SELECT DISTINCT title FROM jellyfin_media WHERE type IN ('Movie', 'Series') AND title IS NOT NULL AND title != '' ORDER BY title ASC")
    suspend fun getAllLocalTitles(): List<String>

    @Query("SELECT id FROM jellyfin_media")
    suspend fun getAllIds(): List<String>

    @Query("SELECT id FROM jellyfin_media WHERE type IN ('Movie', 'Series')")
    suspend fun getAllCatalogIds(): List<String>

    @Query("SELECT COUNT(*) FROM jellyfin_media")
    fun getCountFlow(): Flow<Int>

    @Query("SELECT * FROM jellyfin_media WHERE id = :id LIMIT 1")
    suspend fun getItemById(id: String): JellyfinMediaEntity?

    @Query("SELECT * FROM jellyfin_media WHERE id IN (:ids)")
    suspend fun getItemsByIds(ids: List<String>): List<JellyfinMediaEntity>

    @Query("SELECT * FROM jellyfin_media WHERE id IN (:ids) AND id IN (SELECT mediaId FROM allowed_media_ids)")
    suspend fun getItemsByIdsRestricted(ids: List<String>): List<JellyfinMediaEntity>

    @Query("SELECT * FROM jellyfin_media WHERE type = 'Movie' ORDER BY title ASC")
    suspend fun getMovies(): List<JellyfinMediaEntity>

    @Query("SELECT * FROM jellyfin_media WHERE type = 'Movie' AND id IN (SELECT mediaId FROM allowed_media_ids) ORDER BY title ASC")
    suspend fun getMoviesRestricted(): List<JellyfinMediaEntity>

    @Query("SELECT * FROM jellyfin_media WHERE type = 'Series' AND (totalItemCount IS NULL OR totalItemCount > 0) ORDER BY title ASC")
    suspend fun getSeries(): List<JellyfinMediaEntity>

    @Query("SELECT * FROM jellyfin_media WHERE type = 'Series' AND (totalItemCount IS NULL OR totalItemCount > 0) AND id IN (SELECT mediaId FROM allowed_media_ids) ORDER BY title ASC")
    suspend fun getSeriesRestricted(): List<JellyfinMediaEntity>

    @Query("SELECT * FROM jellyfin_media WHERE type IN ('Movie', 'Series') AND NOT (type = 'Series' AND totalItemCount IS NOT NULL AND totalItemCount <= 0)")
    suspend fun getAllCatalog(): List<JellyfinMediaEntity>

    @Query("SELECT * FROM jellyfin_media WHERE type IN ('Movie', 'Series') AND NOT (type = 'Series' AND totalItemCount IS NOT NULL AND totalItemCount <= 0) AND id IN (SELECT mediaId FROM allowed_media_ids)")
    suspend fun getAllCatalogRestricted(): List<JellyfinMediaEntity>

    /**
     * Catálogo ligero para el motor de etiquetas de Medusa. El índice de co-ocurrencia necesita
     * TODAS las filas (Movie/Series) para el recuento y la matriz, pero NO las columnas pesadas:
     * se omiten `overview` (el grueso del payload, párrafos de texto por cada una de las ~33k
     * filas), `originalTitle`, los ids de scrapers y `officialRating`. Los ítems resultantes
     * siguen sirviendo para el motor y para `toOptimizedMediaItem` (que solo lee título, tipo,
     * imagen, rating, año, progreso, favorito y datos de serie/episodio).
     */
    @Query(
        """
        SELECT jm.id, jm.title, NULL AS originalTitle, jm.type,
               NULL AS tmdbId, NULL AS imdbId, NULL AS tvdbId,
               NULL AS overview, jm.primaryImageTag, jm.backdropImageTag,
               jm.communityRating, jm.productionYear, jm.genres,
               NULL AS officialRating, jm.tags, jm.isPlayed, jm.playbackPositionTicks,
               jm.isFavorite, jm.seriesId, jm.seriesName, jm.seriesPrimaryImageTag,
               jm.seasonNumber, jm.episodeNumber, jm.totalItemCount, jm.unplayedItemCount,
               0 AS lastPlayedTicks,
               '' AS titleLower, '' AS originalTitleLower, '' AS seriesNameLower,
               NULL AS premiereDateMs,
               NULL AS dateCreatedMs,
               NULL AS runTimeTicks,
               NULL AS favoritedAtMs
        FROM jellyfin_media jm
        LEFT JOIN (SELECT mediaId, MAX(score) AS maxScore FROM collection_items GROUP BY mediaId) ci ON ci.mediaId = jm.id
        WHERE jm.type IN ('Movie', 'Series')
        ORDER BY
          (COALESCE(ci.maxScore, 0.0) / (COALESCE(ci.maxScore, 0.0) + 12.0) * COALESCE(jm.communityRating, 6.0) +
           12.0 / (COALESCE(ci.maxScore, 0.0) + 12.0) * 6.5) DESC,
          COALESCE(ci.maxScore, 0.0) DESC,
          COALESCE(jm.communityRating, 0.0) DESC
        """
    )
    suspend fun getCatalogForMatrix(): List<JellyfinMediaEntity>

    /**
     * Misma proyección ligera que [getCatalogForMatrix], pero limitada a los IDs permitidos.
     */
    @Query(
        """
        SELECT jm.id, jm.title, NULL AS originalTitle, jm.type,
               NULL AS tmdbId, NULL AS imdbId, NULL AS tvdbId,
               NULL AS overview, jm.primaryImageTag, jm.backdropImageTag,
               jm.communityRating, jm.productionYear, jm.genres,
               NULL AS officialRating, jm.tags, jm.isPlayed, jm.playbackPositionTicks,
               jm.isFavorite, jm.seriesId, jm.seriesName, jm.seriesPrimaryImageTag,
               jm.seasonNumber, jm.episodeNumber, jm.totalItemCount, jm.unplayedItemCount,
               0 AS lastPlayedTicks,
               '' AS titleLower, '' AS originalTitleLower, '' AS seriesNameLower,
               NULL AS premiereDateMs,
               NULL AS dateCreatedMs,
               NULL AS runTimeTicks,
               NULL AS favoritedAtMs
        FROM jellyfin_media jm
        LEFT JOIN (SELECT mediaId, MAX(score) AS maxScore FROM collection_items GROUP BY mediaId) ci ON ci.mediaId = jm.id
        WHERE jm.type IN ('Movie', 'Series')
          AND jm.id IN (SELECT mediaId FROM allowed_media_ids)
        ORDER BY
          (COALESCE(ci.maxScore, 0.0) / (COALESCE(ci.maxScore, 0.0) + 12.0) * COALESCE(jm.communityRating, 6.0) +
           12.0 / (COALESCE(ci.maxScore, 0.0) + 12.0) * 6.5) DESC,
          COALESCE(ci.maxScore, 0.0) DESC,
          COALESCE(jm.communityRating, 0.0) DESC
        """
    )
    suspend fun getCatalogForMatrixRestricted(): List<JellyfinMediaEntity>

    /**
     * Candidatos de un evento estacional, filtrados **en SQLite** por género/título. Devuelve
     * solo la proyección ligera (unas 3.500 filas para Halloween), no las 32.000 del catálogo.
     */
    @RawQuery
    suspend fun getSeasonalCandidates(query: SupportSQLiteQuery): List<JellyfinMediaEntity>

    /**
     * "Continuar viendo" local: lo que está a medias (`playbackPositionTicks > 0`) **más** los
     * siguientes capítulos de las series que se están viendo (NextUp, cuya fecha se hereda de su
     * serie porque el episodio en sí todavía no se ha reproducido).
     *
     * Las filas de tipo `Series` quedan fuera del segundo grupo a propósito: su fecha es la de la
     * serie, no la de un capítulo pendiente, y se colarían como tarjeta de serie en la fila.
     *
     * En empate de fecha gana el que está a medias (el capítulo que dejaste por la mitad) frente al
     * siguiente capítulo de la misma serie; el desduplicado por serie lo hace después el repositorio.
     */
    @Query("SELECT * FROM jellyfin_media WHERE isPlayed = 0 AND (playbackPositionTicks > 0 OR (lastPlayedTicks > 0 AND type = 'Episode')) AND type IN ('Movie', 'Episode') ORDER BY lastPlayedTicks DESC, (playbackPositionTicks > 0) DESC, rowid DESC LIMIT :limit")
    suspend fun getContinueWatchingLocal(limit: Int = 20): List<JellyfinMediaEntity>

    @Query("SELECT * FROM jellyfin_media WHERE isPlayed = 0 AND (playbackPositionTicks > 0 OR (lastPlayedTicks > 0 AND type = 'Episode')) AND type IN ('Movie', 'Episode') AND id IN (SELECT mediaId FROM allowed_media_ids) ORDER BY lastPlayedTicks DESC, (playbackPositionTicks > 0) DESC, rowid DESC LIMIT :limit")
    suspend fun getContinueWatchingLocalRestricted(limit: Int = 20): List<JellyfinMediaEntity>

    /**
     * Fechas reales de última reproducción ya guardadas para esos ids (series o ítems concretos).
     * Sirve para dos cosas: heredar la fecha de una serie en los capítulos de NextUp, y no pisar con
     * un `0` la fecha que ya había cuando el servidor no la manda.
     */
    @Query("SELECT id, lastPlayedTicks FROM jellyfin_media WHERE lastPlayedTicks > 0 AND id IN (:ids)")
    suspend fun getKnownLastPlayedTicks(ids: Collection<String>): List<LastPlayedTicksRow>

    @Query("SELECT id, runTimeTicks FROM jellyfin_media WHERE runTimeTicks IS NOT NULL AND runTimeTicks > 0 AND id IN (:ids)")
    suspend fun getKnownRunTimeTicks(ids: Collection<String>): List<RunTimeTicksRow>

    @Query("SELECT id FROM jellyfin_media WHERE isFavorite = 1 AND id IN (:ids)")
    suspend fun getKnownFavoriteIds(ids: Collection<String>): List<String>

    @Query("SELECT id, dateCreatedMs FROM jellyfin_media WHERE dateCreatedMs IS NOT NULL AND dateCreatedMs > 0 AND id IN (:ids)")
    suspend fun getKnownDateCreatedMs(ids: Collection<String>): List<DateCreatedMsRow>

    @Query("SELECT id, premiereDateMs FROM jellyfin_media WHERE premiereDateMs IS NOT NULL AND premiereDateMs != 0 AND id IN (:ids)")
    suspend fun getKnownPremiereDateMs(ids: Collection<String>): List<PremiereDateMsRow>

    @Query("SELECT id, isFavorite, favoritedAtMs FROM jellyfin_media WHERE isFavorite = 1 AND id IN (:ids)")
    suspend fun getKnownFavoriteStates(ids: Collection<String>): List<FavoriteStateRow>

    @Query("SELECT id, totalItemCount, unplayedItemCount FROM jellyfin_media WHERE type = 'Series' AND (totalItemCount IS NOT NULL OR unplayedItemCount IS NOT NULL) AND id IN (:ids)")
    suspend fun getKnownSeriesCounts(ids: Collection<String>): List<SeriesCountsRow>

    @Query("SELECT id FROM jellyfin_media WHERE isFavorite = 1")
    suspend fun getAllFavoriteIds(): List<String>

    /**
     * Fecha real de última reproducción **por serie**, tomando el máximo entre la propia fila de la
     * serie y las de sus capítulos ya reproducidos.
     *
     * Jellyfin **no** rellena `LastPlayedDate` en las series (`null` aunque se hayan visto
     * capítulos), así que mirar solo la fila de la serie nunca da fecha. Sin este dato, los ítems de
     * NextUp —cuyo episodio todavía no se ha reproducido y por tanto no trae fecha propia— se
     * quedaban sin fecha y caían al final de "Continuar viendo" aunque la serie se hubiera visto
     * minutos antes (p. ej. un capítulo terminado del todo).
     */
    @Query(
        """
        SELECT COALESCE(seriesId, id) AS id, MAX(lastPlayedTicks) AS lastPlayedTicks
        FROM jellyfin_media
        WHERE lastPlayedTicks > 0 AND (id IN (:seriesIds) OR seriesId IN (:seriesIds))
        GROUP BY COALESCE(seriesId, id)
        """
    )
    suspend fun getKnownSeriesLastPlayedTicks(seriesIds: Collection<String>): List<LastPlayedTicksRow>

    // Orden por rowid: el sync inserta los vistos en el orden que devuelve el servidor
    // (DatePlayed descendente), así que rowid DESC = visto más recientemente primero.
    @Query("SELECT * FROM jellyfin_media WHERE isPlayed = 1 AND type IN ('Movie', 'Series', 'Episode') AND NOT (type = 'Series' AND totalItemCount IS NOT NULL AND totalItemCount <= 0) ORDER BY rowid DESC LIMIT :limit")
    suspend fun getRecentlyPlayedLocal(limit: Int = 20): List<JellyfinMediaEntity>

    @Query("SELECT * FROM jellyfin_media WHERE isPlayed = 1 AND type IN ('Movie', 'Series', 'Episode') AND NOT (type = 'Series' AND totalItemCount IS NOT NULL AND totalItemCount <= 0) AND id IN (SELECT mediaId FROM allowed_media_ids) ORDER BY rowid DESC LIMIT :limit")
    suspend fun getRecentlyPlayedLocalRestricted(limit: Int = 20): List<JellyfinMediaEntity>

    @Query("UPDATE jellyfin_media SET playbackPositionTicks = :positionTicks, isPlayed = :isPlayed, lastPlayedTicks = :lastPlayedTicks WHERE id = :itemId")
    suspend fun updatePlaybackPosition(itemId: String, positionTicks: Long, isPlayed: Boolean, lastPlayedTicks: Long = System.currentTimeMillis())

    @Query("UPDATE jellyfin_media SET runTimeTicks = :runTimeTicks WHERE id = :itemId AND (runTimeTicks IS NULL OR runTimeTicks <= 0)")
    suspend fun updateRunTimeTicksIfMissing(itemId: String, runTimeTicks: Long)

    @Query(
        """
        UPDATE jellyfin_media
        SET playbackPositionTicks = 0, lastPlayedTicks = 0
        WHERE type = 'Episode'
          AND isPlayed = 0
          AND seriesId IN (:seriesIds)
          AND id NOT IN (:activeIds)
          AND (playbackPositionTicks > 0 OR lastPlayedTicks > 0)
        """
    )
    suspend fun clearStaleEpisodesForSeries(seriesIds: Collection<String>, activeIds: Collection<String>)

    @Query(
        """
        UPDATE jellyfin_media
        SET playbackPositionTicks = 0, lastPlayedTicks = 0
        WHERE isPlayed = 0
          AND (playbackPositionTicks > 0 OR (lastPlayedTicks > 0 AND type = 'Episode'))
          AND type IN ('Movie', 'Episode')
          AND id NOT IN (:activeIds)
        """
    )
    suspend fun clearStaleContinueWatchingExcept(activeIds: Collection<String>)

    @Query(
        """
        UPDATE jellyfin_media
        SET playbackPositionTicks = 0, lastPlayedTicks = 0
        WHERE isPlayed = 0
          AND (playbackPositionTicks > 0 OR (lastPlayedTicks > 0 AND type = 'Episode'))
          AND type IN ('Movie', 'Episode')
        """
    )
    suspend fun clearAllContinueWatchingLocal()

    // "Añadido recientemente" = incorporación real en Jellyfin; para Series se considera también
    // la fecha del episodio más reciente en Room para que los estrenos de nuevos capítulos suban.
    @Query(
        """
        SELECT jm.* FROM jellyfin_media jm
        LEFT JOIN (
            SELECT seriesId, MAX(dateCreatedMs) AS maxEpCreatedMs
            FROM jellyfin_media
            WHERE type = 'Episode' AND seriesId IS NOT NULL AND seriesId != '' AND dateCreatedMs IS NOT NULL
            GROUP BY seriesId
        ) ep ON jm.type = 'Series' AND ep.seriesId = jm.id
        WHERE jm.type IN ('Movie', 'Series')
          AND NOT (jm.type = 'Series' AND jm.totalItemCount IS NOT NULL AND jm.totalItemCount <= 0)
        ORDER BY MAX(COALESCE(jm.dateCreatedMs, 0), COALESCE(ep.maxEpCreatedMs, 0)) DESC, jm.rowid DESC
        LIMIT :limit
        """
    )
    suspend fun getLatestLocal(limit: Int = 20): List<JellyfinMediaEntity>

    @Query(
        """
        SELECT jm.* FROM jellyfin_media jm
        LEFT JOIN (
            SELECT seriesId, MAX(dateCreatedMs) AS maxEpCreatedMs
            FROM jellyfin_media
            WHERE type = 'Episode' AND seriesId IS NOT NULL AND seriesId != '' AND dateCreatedMs IS NOT NULL
            GROUP BY seriesId
        ) ep ON jm.type = 'Series' AND ep.seriesId = jm.id
        WHERE jm.type IN ('Movie', 'Series')
          AND NOT (jm.type = 'Series' AND jm.totalItemCount IS NOT NULL AND jm.totalItemCount <= 0)
          AND jm.id IN (SELECT mediaId FROM allowed_media_ids)
        ORDER BY MAX(COALESCE(jm.dateCreatedMs, 0), COALESCE(ep.maxEpCreatedMs, 0)) DESC, jm.rowid DESC
        LIMIT :limit
        """
    )
    suspend fun getLatestLocalRestricted(limit: Int = 20): List<JellyfinMediaEntity>

    @Query("SELECT seriesId AS id, MAX(dateCreatedMs) AS dateCreatedMs FROM jellyfin_media WHERE type = 'Episode' AND seriesId IN (:seriesIds) AND dateCreatedMs IS NOT NULL AND dateCreatedMs > 0 GROUP BY seriesId")
    suspend fun getLatestEpisodeDateCreatedBySeries(seriesIds: Collection<String>): List<DateCreatedMsRow>

    /**
     * "Últimos estrenos": lo más reciente por **año de estreno** que hay en la biblioteca,
     * independientemente de cuándo se incorporó al servidor. Es distinto de [getLatestLocal]
     * (añadido recientemente) y de [getTopRatedLocal] (mejor valorado).
     */
    @Query("SELECT * FROM jellyfin_media WHERE type IN ('Movie', 'Series') AND NOT (type = 'Series' AND totalItemCount IS NOT NULL AND totalItemCount <= 0) ORDER BY COALESCE(premiereDateMs, (CAST(COALESCE(productionYear, 1970) AS INTEGER) - 1970) * 31536000000) DESC, rowid DESC LIMIT :limit")
    suspend fun getNewReleasesLocal(limit: Int = 20): List<JellyfinMediaEntity>

    @Query("SELECT * FROM jellyfin_media WHERE type IN ('Movie', 'Series') AND NOT (type = 'Series' AND totalItemCount IS NOT NULL AND totalItemCount <= 0) AND id IN (SELECT mediaId FROM allowed_media_ids) ORDER BY COALESCE(premiereDateMs, (CAST(COALESCE(productionYear, 1970) AS INTEGER) - 1970) * 31536000000) DESC, rowid DESC LIMIT :limit")
    suspend fun getNewReleasesLocalRestricted(limit: Int = 20): List<JellyfinMediaEntity>

    @Query(
        """
        SELECT jm.* FROM jellyfin_media jm
        LEFT JOIN (SELECT mediaId, MAX(score) AS maxScore FROM collection_items GROUP BY mediaId) ci ON ci.mediaId = jm.id
        WHERE jm.type IN ('Movie', 'Series')
        ORDER BY
          (COALESCE(ci.maxScore, 0.0) / (COALESCE(ci.maxScore, 0.0) + 12.0) * COALESCE(jm.communityRating, 6.0) +
           12.0 / (COALESCE(ci.maxScore, 0.0) + 12.0) * 6.5) DESC,
          COALESCE(ci.maxScore, 0.0) DESC,
          COALESCE(jm.communityRating, 0.0) DESC,
          jm.rowid DESC
        LIMIT :limit
        """
    )
    suspend fun getTopRatedLocal(limit: Int = 20): List<JellyfinMediaEntity>

    @Query(
        """
        SELECT jm.* FROM jellyfin_media jm
        LEFT JOIN (SELECT mediaId, MAX(score) AS maxScore FROM collection_items GROUP BY mediaId) ci ON ci.mediaId = jm.id
        WHERE jm.type IN ('Movie', 'Series')
          AND jm.id IN (SELECT mediaId FROM allowed_media_ids)
        ORDER BY
          (COALESCE(ci.maxScore, 0.0) / (COALESCE(ci.maxScore, 0.0) + 12.0) * COALESCE(jm.communityRating, 6.0) +
           12.0 / (COALESCE(ci.maxScore, 0.0) + 12.0) * 6.5) DESC,
          COALESCE(ci.maxScore, 0.0) DESC,
          COALESCE(jm.communityRating, 0.0) DESC,
          jm.rowid DESC
        LIMIT :limit
        """
    )
    suspend fun getTopRatedLocalRestricted(limit: Int = 20): List<JellyfinMediaEntity>

    @Query(
        """
        SELECT jm.* FROM jellyfin_media jm
        LEFT JOIN (SELECT mediaId, MAX(score) AS maxScore FROM collection_items GROUP BY mediaId) ci ON ci.mediaId = jm.id
        WHERE jm.type = 'Movie'
          AND (jm.backdropImageTag IS NOT NULL AND jm.backdropImageTag != '')
        ORDER BY
          (COALESCE(ci.maxScore, 0.0) / (COALESCE(ci.maxScore, 0.0) + 12.0) * COALESCE(jm.communityRating, 6.0) +
           12.0 / (COALESCE(ci.maxScore, 0.0) + 12.0) * 6.5) DESC,
          COALESCE(ci.maxScore, 0.0) DESC,
          COALESCE(jm.communityRating, 0.0) DESC,
          jm.rowid DESC
        LIMIT :limit
        """
    )
    suspend fun getTopMoviesLocal(limit: Int = 20): List<JellyfinMediaEntity>

    @Query(
        """
        SELECT jm.* FROM jellyfin_media jm
        LEFT JOIN (SELECT mediaId, MAX(score) AS maxScore FROM collection_items GROUP BY mediaId) ci ON ci.mediaId = jm.id
        WHERE jm.type = 'Movie'
          AND (jm.backdropImageTag IS NOT NULL AND jm.backdropImageTag != '')
          AND jm.id IN (SELECT mediaId FROM allowed_media_ids)
        ORDER BY
          (COALESCE(ci.maxScore, 0.0) / (COALESCE(ci.maxScore, 0.0) + 12.0) * COALESCE(jm.communityRating, 6.0) +
           12.0 / (COALESCE(ci.maxScore, 0.0) + 12.0) * 6.5) DESC,
          COALESCE(ci.maxScore, 0.0) DESC,
          COALESCE(jm.communityRating, 0.0) DESC,
          jm.rowid DESC
        LIMIT :limit
        """
    )
    suspend fun getTopMoviesLocalRestricted(limit: Int = 20): List<JellyfinMediaEntity>

    @Query(
        """
        SELECT jm.* FROM jellyfin_media jm
        LEFT JOIN (SELECT mediaId, MAX(score) AS maxScore FROM collection_items GROUP BY mediaId) ci ON ci.mediaId = jm.id
        WHERE jm.type = 'Series'
          AND (jm.totalItemCount IS NULL OR jm.totalItemCount > 0)
          AND (jm.backdropImageTag IS NOT NULL AND jm.backdropImageTag != '')
        ORDER BY
          (COALESCE(ci.maxScore, 0.0) / (COALESCE(ci.maxScore, 0.0) + 12.0) * COALESCE(jm.communityRating, 6.0) +
           12.0 / (COALESCE(ci.maxScore, 0.0) + 12.0) * 6.5) DESC,
          COALESCE(ci.maxScore, 0.0) DESC,
          COALESCE(jm.communityRating, 0.0) DESC,
          jm.rowid DESC
        LIMIT :limit
        """
    )
    suspend fun getTopSeriesLocal(limit: Int = 20): List<JellyfinMediaEntity>

    @Query(
        """
        SELECT jm.* FROM jellyfin_media jm
        LEFT JOIN (SELECT mediaId, MAX(score) AS maxScore FROM collection_items GROUP BY mediaId) ci ON ci.mediaId = jm.id
        WHERE jm.type = 'Series'
          AND (jm.totalItemCount IS NULL OR jm.totalItemCount > 0)
          AND (jm.backdropImageTag IS NOT NULL AND jm.backdropImageTag != '')
          AND jm.id IN (SELECT mediaId FROM allowed_media_ids)
        ORDER BY
          (COALESCE(ci.maxScore, 0.0) / (COALESCE(ci.maxScore, 0.0) + 12.0) * COALESCE(jm.communityRating, 6.0) +
           12.0 / (COALESCE(ci.maxScore, 0.0) + 12.0) * 6.5) DESC,
          COALESCE(ci.maxScore, 0.0) DESC,
          COALESCE(jm.communityRating, 0.0) DESC,
          jm.rowid DESC
        LIMIT :limit
        """
    )
    suspend fun getTopSeriesLocalRestricted(limit: Int = 20): List<JellyfinMediaEntity>

    @Query("SELECT * FROM jellyfin_media WHERE type = 'Movie' AND isPlayed = 1 AND (isFavorite = 1 OR (communityRating IS NOT NULL AND communityRating >= 7.5)) AND (backdropImageTag IS NOT NULL AND backdropImageTag != '') ORDER BY isFavorite DESC, lastPlayedTicks ASC, communityRating DESC LIMIT :limit")
    suspend fun getRewatchableMoviesLocal(limit: Int = 20): List<JellyfinMediaEntity>

    @Query("SELECT * FROM jellyfin_media WHERE type = 'Movie' AND isPlayed = 1 AND (isFavorite = 1 OR (communityRating IS NOT NULL AND communityRating >= 7.5)) AND (backdropImageTag IS NOT NULL AND backdropImageTag != '') AND id IN (SELECT mediaId FROM allowed_media_ids) ORDER BY isFavorite DESC, lastPlayedTicks ASC, communityRating DESC LIMIT :limit")
    suspend fun getRewatchableMoviesLocalRestricted(limit: Int = 20): List<JellyfinMediaEntity>

    @Query("SELECT * FROM jellyfin_media WHERE type = 'BoxSet' AND ((backdropImageTag IS NOT NULL AND backdropImageTag != '') OR (primaryImageTag IS NOT NULL AND primaryImageTag != '')) ORDER BY (backdropImageTag IS NOT NULL AND backdropImageTag != '') DESC, rowid DESC LIMIT :limit")
    suspend fun getBoxSetsLocal(limit: Int = 20): List<JellyfinMediaEntity>

    @Query("SELECT * FROM jellyfin_media WHERE type = 'BoxSet' AND ((backdropImageTag IS NOT NULL AND backdropImageTag != '') OR (primaryImageTag IS NOT NULL AND primaryImageTag != '')) AND id IN (SELECT mediaId FROM allowed_media_ids) ORDER BY (backdropImageTag IS NOT NULL AND backdropImageTag != '') DESC, rowid DESC LIMIT :limit")
    suspend fun getBoxSetsLocalRestricted(limit: Int = 20): List<JellyfinMediaEntity>

    /**
     * Joyas ocultas / Obras maestras de tu colección que tienes pendientes (no vistas, playback=0).
     */
    @Query(
        """
        SELECT jm.* FROM jellyfin_media jm
        LEFT JOIN (SELECT mediaId, MAX(score) AS maxScore FROM collection_items GROUP BY mediaId) ci ON ci.mediaId = jm.id
        WHERE jm.type IN ('Movie', 'Series')
          AND jm.isPlayed = 0 AND jm.playbackPositionTicks = 0
          AND (jm.backdropImageTag IS NOT NULL AND jm.backdropImageTag != '')
        ORDER BY
          (COALESCE(ci.maxScore, 0.0) / (COALESCE(ci.maxScore, 0.0) + 12.0) * COALESCE(jm.communityRating, 6.0) +
           12.0 / (COALESCE(ci.maxScore, 0.0) + 12.0) * 6.5) DESC,
          COALESCE(ci.maxScore, 0.0) DESC,
          COALESCE(jm.communityRating, 0.0) DESC,
          jm.rowid DESC
        LIMIT :limit
        """
    )
    suspend fun getHiddenGemsLocal(limit: Int = 30): List<JellyfinMediaEntity>

    @Query(
        """
        SELECT jm.* FROM jellyfin_media jm
        LEFT JOIN (SELECT mediaId, MAX(score) AS maxScore FROM collection_items GROUP BY mediaId) ci ON ci.mediaId = jm.id
        WHERE jm.type IN ('Movie', 'Series')
          AND jm.isPlayed = 0 AND jm.playbackPositionTicks = 0
          AND (jm.backdropImageTag IS NOT NULL AND jm.backdropImageTag != '')
          AND jm.id IN (SELECT mediaId FROM allowed_media_ids)
        ORDER BY
          (COALESCE(ci.maxScore, 0.0) / (COALESCE(ci.maxScore, 0.0) + 12.0) * COALESCE(jm.communityRating, 6.0) +
           12.0 / (COALESCE(ci.maxScore, 0.0) + 12.0) * 6.5) DESC,
          COALESCE(ci.maxScore, 0.0) DESC,
          COALESCE(jm.communityRating, 0.0) DESC,
          jm.rowid DESC
        LIMIT :limit
        """
    )
    suspend fun getHiddenGemsLocalRestricted(limit: Int = 30): List<JellyfinMediaEntity>

    /**
     * Búsqueda por afinidad de etiquetas (Tags/Keywords) para las filas semilla "Porque viste X".
     */
    @Query(
        """
        SELECT jm.* FROM jellyfin_media jm
        LEFT JOIN (SELECT mediaId, MAX(score) AS maxScore FROM collection_items GROUP BY mediaId) ci ON ci.mediaId = jm.id
        WHERE jm.id != :excludeId
          AND jm.type IN ('Movie', 'Series')
          AND (
            (:tag1 != '' AND LOWER(jm.tags) LIKE '%' || LOWER(:tag1) || '%') OR
            (:tag2 != '' AND LOWER(jm.tags) LIKE '%' || LOWER(:tag2) || '%') OR
            (:genre != '' AND LOWER(jm.genres) LIKE '%' || LOWER(:genre) || '%')
          )
          AND (jm.backdropImageTag IS NOT NULL AND jm.backdropImageTag != '')
        ORDER BY
          (COALESCE(ci.maxScore, 0.0) / (COALESCE(ci.maxScore, 0.0) + 12.0) * COALESCE(jm.communityRating, 6.0) +
           12.0 / (COALESCE(ci.maxScore, 0.0) + 12.0) * 6.5) DESC,
          COALESCE(ci.maxScore, 0.0) DESC,
          COALESCE(jm.communityRating, 0.0) DESC,
          jm.rowid DESC
        LIMIT :limit
        """
    )
    suspend fun getSimilarByKeywords(tag1: String, tag2: String, genre: String, excludeId: String, limit: Int = 30): List<JellyfinMediaEntity>

    @Query(
        """
        SELECT jm.* FROM jellyfin_media jm
        LEFT JOIN (SELECT mediaId, MAX(score) AS maxScore FROM collection_items GROUP BY mediaId) ci ON ci.mediaId = jm.id
        WHERE jm.id != :excludeId
          AND jm.type IN ('Movie', 'Series')
          AND (
            (:tag1 != '' AND LOWER(jm.tags) LIKE '%' || LOWER(:tag1) || '%') OR
            (:tag2 != '' AND LOWER(jm.tags) LIKE '%' || LOWER(:tag2) || '%') OR
            (:genre != '' AND LOWER(jm.genres) LIKE '%' || LOWER(:genre) || '%')
          )
          AND (jm.backdropImageTag IS NOT NULL AND jm.backdropImageTag != '')
          AND jm.id IN (SELECT mediaId FROM allowed_media_ids)
        ORDER BY
          (COALESCE(ci.maxScore, 0.0) / (COALESCE(ci.maxScore, 0.0) + 12.0) * COALESCE(jm.communityRating, 6.0) +
           12.0 / (COALESCE(ci.maxScore, 0.0) + 12.0) * 6.5) DESC,
          COALESCE(ci.maxScore, 0.0) DESC,
          COALESCE(jm.communityRating, 0.0) DESC,
          jm.rowid DESC
        LIMIT :limit
        """
    )
    suspend fun getSimilarByKeywordsRestricted(tag1: String, tag2: String, genre: String, excludeId: String, limit: Int = 30): List<JellyfinMediaEntity>

    @Query(
        """
        SELECT jm.* FROM jellyfin_media jm
        LEFT JOIN (SELECT mediaId, MAX(score) AS maxScore FROM collection_items GROUP BY mediaId) ci ON ci.mediaId = jm.id
        WHERE (LOWER(jm.genres) LIKE '%documental%' OR LOWER(jm.genres) LIKE '%documentary%')
          AND (jm.backdropImageTag IS NOT NULL AND jm.backdropImageTag != '')
        ORDER BY
          (COALESCE(ci.maxScore, 0.0) / (COALESCE(ci.maxScore, 0.0) + 12.0) * COALESCE(jm.communityRating, 6.0) +
           12.0 / (COALESCE(ci.maxScore, 0.0) + 12.0) * 6.5) DESC,
          COALESCE(ci.maxScore, 0.0) DESC,
          COALESCE(jm.communityRating, 0.0) DESC,
          COALESCE(jm.productionYear, 0) DESC
        LIMIT :limit
        """
    )
    suspend fun getDocumentariesLocal(limit: Int = 20): List<JellyfinMediaEntity>

    @Query(
        """
        SELECT jm.* FROM jellyfin_media jm
        LEFT JOIN (SELECT mediaId, MAX(score) AS maxScore FROM collection_items GROUP BY mediaId) ci ON ci.mediaId = jm.id
        WHERE (LOWER(jm.genres) LIKE '%documental%' OR LOWER(jm.genres) LIKE '%documentary%')
          AND (jm.backdropImageTag IS NOT NULL AND jm.backdropImageTag != '')
          AND jm.id IN (SELECT mediaId FROM allowed_media_ids)
        ORDER BY
          (COALESCE(ci.maxScore, 0.0) / (COALESCE(ci.maxScore, 0.0) + 12.0) * COALESCE(jm.communityRating, 6.0) +
           12.0 / (COALESCE(ci.maxScore, 0.0) + 12.0) * 6.5) DESC,
          COALESCE(ci.maxScore, 0.0) DESC,
          COALESCE(jm.communityRating, 0.0) DESC,
          COALESCE(jm.productionYear, 0) DESC
        LIMIT :limit
        """
    )
    suspend fun getDocumentariesLocalRestricted(limit: Int = 20): List<JellyfinMediaEntity>

    @Query(
        """
        SELECT jm.* FROM jellyfin_media jm
        LEFT JOIN (SELECT mediaId, MAX(score) AS maxScore FROM collection_items GROUP BY mediaId) ci ON ci.mediaId = jm.id
        WHERE jm.type = 'Movie'
          AND (LOWER(jm.genres) LIKE '%' || LOWER(:pattern) || '%' OR LOWER(jm.tags) LIKE '%' || LOWER(:pattern) || '%')
          AND (jm.backdropImageTag IS NOT NULL AND jm.backdropImageTag != '')
        ORDER BY
          (COALESCE(ci.maxScore, 0.0) / (COALESCE(ci.maxScore, 0.0) + 12.0) * COALESCE(jm.communityRating, 6.0) +
           12.0 / (COALESCE(ci.maxScore, 0.0) + 12.0) * 6.5) DESC,
          COALESCE(ci.maxScore, 0.0) DESC,
          COALESCE(jm.communityRating, 0.0) DESC
        LIMIT :limit
        """
    )
    suspend fun getNationalCinemaLocal(pattern: String, limit: Int = 20): List<JellyfinMediaEntity>

    @Query(
        """
        SELECT jm.* FROM jellyfin_media jm
        LEFT JOIN (SELECT mediaId, MAX(score) AS maxScore FROM collection_items GROUP BY mediaId) ci ON ci.mediaId = jm.id
        WHERE jm.type = 'Movie'
          AND (LOWER(jm.genres) LIKE '%' || LOWER(:pattern) || '%' OR LOWER(jm.tags) LIKE '%' || LOWER(:pattern) || '%')
          AND (jm.backdropImageTag IS NOT NULL AND jm.backdropImageTag != '')
          AND jm.id IN (SELECT mediaId FROM allowed_media_ids)
        ORDER BY
          (COALESCE(ci.maxScore, 0.0) / (COALESCE(ci.maxScore, 0.0) + 12.0) * COALESCE(jm.communityRating, 6.0) +
           12.0 / (COALESCE(ci.maxScore, 0.0) + 12.0) * 6.5) DESC,
          COALESCE(ci.maxScore, 0.0) DESC,
          COALESCE(jm.communityRating, 0.0) DESC
        LIMIT :limit
        """
    )
    suspend fun getNationalCinemaLocalRestricted(pattern: String, limit: Int = 20): List<JellyfinMediaEntity>

    @Query(
        """
        SELECT jm.* FROM jellyfin_media jm
        LEFT JOIN (SELECT mediaId, MAX(score) AS maxScore FROM collection_items GROUP BY mediaId) ci ON ci.mediaId = jm.id
        WHERE jm.type = 'Movie'
          AND (LOWER(jm.genres) LIKE '%españ%' OR LOWER(jm.tags) LIKE '%españ%' OR LOWER(jm.tags) LIKE '%spain%' OR LOWER(jm.tags) LIKE '%spanish%')
          AND (jm.backdropImageTag IS NOT NULL AND jm.backdropImageTag != '')
        ORDER BY
          (COALESCE(ci.maxScore, 0.0) / (COALESCE(ci.maxScore, 0.0) + 12.0) * COALESCE(jm.communityRating, 6.0) +
           12.0 / (COALESCE(ci.maxScore, 0.0) + 12.0) * 6.5) DESC,
          COALESCE(ci.maxScore, 0.0) DESC,
          COALESCE(jm.communityRating, 0.0) DESC
        LIMIT :limit
        """
    )
    suspend fun getSpanishCinemaLocal(limit: Int = 20): List<JellyfinMediaEntity>

    @Query(
        """
        SELECT jm.* FROM jellyfin_media jm
        LEFT JOIN (SELECT mediaId, MAX(score) AS maxScore FROM collection_items GROUP BY mediaId) ci ON ci.mediaId = jm.id
        WHERE jm.type = 'Movie'
          AND (LOWER(jm.genres) LIKE '%españ%' OR LOWER(jm.tags) LIKE '%españ%' OR LOWER(jm.tags) LIKE '%spain%' OR LOWER(jm.tags) LIKE '%spanish%')
          AND (jm.backdropImageTag IS NOT NULL AND jm.backdropImageTag != '')
          AND jm.id IN (SELECT mediaId FROM allowed_media_ids)
        ORDER BY
          (COALESCE(ci.maxScore, 0.0) / (COALESCE(ci.maxScore, 0.0) + 12.0) * COALESCE(jm.communityRating, 6.0) +
           12.0 / (COALESCE(ci.maxScore, 0.0) + 12.0) * 6.5) DESC,
          COALESCE(ci.maxScore, 0.0) DESC,
          COALESCE(jm.communityRating, 0.0) DESC
        LIMIT :limit
        """
    )
    suspend fun getSpanishCinemaLocalRestricted(limit: Int = 20): List<JellyfinMediaEntity>

    @Query(
        """
        SELECT jm.* FROM jellyfin_media jm
        LEFT JOIN (SELECT mediaId, MAX(score) AS maxScore FROM collection_items GROUP BY mediaId) ci ON ci.mediaId = jm.id
        WHERE jm.type IN ('Movie', 'Series')
          AND (LOWER(jm.genres) LIKE '%' || LOWER(:genre) || '%' OR LOWER(jm.title) LIKE '%' || LOWER(:genre) || '%')
        ORDER BY
          (COALESCE(ci.maxScore, 0.0) / (COALESCE(ci.maxScore, 0.0) + 12.0) * COALESCE(jm.communityRating, 6.0) +
           12.0 / (COALESCE(ci.maxScore, 0.0) + 12.0) * 6.5) DESC,
          COALESCE(ci.maxScore, 0.0) DESC,
          COALESCE(jm.communityRating, 0.0) DESC
        LIMIT :limit
        """
    )
    suspend fun getItemsByGenre(genre: String, limit: Int = 40): List<JellyfinMediaEntity>

    @Query(
        """
        SELECT jm.* FROM jellyfin_media jm
        LEFT JOIN (SELECT mediaId, MAX(score) AS maxScore FROM collection_items GROUP BY mediaId) ci ON ci.mediaId = jm.id
        WHERE jm.type IN ('Movie', 'Series')
          AND (LOWER(jm.genres) LIKE '%' || LOWER(:genre) || '%' OR LOWER(jm.title) LIKE '%' || LOWER(:genre) || '%')
          AND jm.id IN (SELECT mediaId FROM allowed_media_ids)
        ORDER BY
          (COALESCE(ci.maxScore, 0.0) / (COALESCE(ci.maxScore, 0.0) + 12.0) * COALESCE(jm.communityRating, 6.0) +
           12.0 / (COALESCE(ci.maxScore, 0.0) + 12.0) * 6.5) DESC,
          COALESCE(ci.maxScore, 0.0) DESC,
          COALESCE(jm.communityRating, 0.0) DESC
        LIMIT :limit
        """
    )
    suspend fun getItemsByGenreRestricted(genre: String, limit: Int = 40): List<JellyfinMediaEntity>

    @Query(
        """
        SELECT jm.* FROM jellyfin_media jm
        LEFT JOIN (SELECT mediaId, MAX(score) AS maxScore FROM collection_items GROUP BY mediaId) ci ON ci.mediaId = jm.id
        WHERE jm.type = 'Movie'
          AND (LOWER(jm.genres) LIKE '%' || LOWER(:genre) || '%' OR LOWER(jm.title) LIKE '%' || LOWER(:genre) || '%')
        ORDER BY
          (COALESCE(ci.maxScore, 0.0) / (COALESCE(ci.maxScore, 0.0) + 12.0) * COALESCE(jm.communityRating, 6.0) +
           12.0 / (COALESCE(ci.maxScore, 0.0) + 12.0) * 6.5) DESC,
          COALESCE(ci.maxScore, 0.0) DESC,
          COALESCE(jm.communityRating, 0.0) DESC
        LIMIT :limit
        """
    )
    suspend fun getMoviesByGenre(genre: String, limit: Int = 40): List<JellyfinMediaEntity>

    @Query(
        """
        SELECT jm.* FROM jellyfin_media jm
        LEFT JOIN (SELECT mediaId, MAX(score) AS maxScore FROM collection_items GROUP BY mediaId) ci ON ci.mediaId = jm.id
        WHERE jm.type = 'Movie'
          AND (LOWER(jm.genres) LIKE '%' || LOWER(:genre) || '%' OR LOWER(jm.title) LIKE '%' || LOWER(:genre) || '%')
          AND jm.id IN (SELECT mediaId FROM allowed_media_ids)
        ORDER BY
          (COALESCE(ci.maxScore, 0.0) / (COALESCE(ci.maxScore, 0.0) + 12.0) * COALESCE(jm.communityRating, 6.0) +
           12.0 / (COALESCE(ci.maxScore, 0.0) + 12.0) * 6.5) DESC,
          COALESCE(ci.maxScore, 0.0) DESC,
          COALESCE(jm.communityRating, 0.0) DESC
        LIMIT :limit
        """
    )
    suspend fun getMoviesByGenreRestricted(genre: String, limit: Int = 40): List<JellyfinMediaEntity>

    @Query(
        """
        SELECT jm.* FROM jellyfin_media jm
        LEFT JOIN (SELECT mediaId, MAX(score) AS maxScore FROM collection_items GROUP BY mediaId) ci ON ci.mediaId = jm.id
        WHERE jm.type = 'Series'
          AND (jm.totalItemCount IS NULL OR jm.totalItemCount > 0)
          AND (LOWER(jm.genres) LIKE '%' || LOWER(:genre) || '%' OR LOWER(jm.title) LIKE '%' || LOWER(:genre) || '%')
        ORDER BY
          (COALESCE(ci.maxScore, 0.0) / (COALESCE(ci.maxScore, 0.0) + 12.0) * COALESCE(jm.communityRating, 6.0) +
           12.0 / (COALESCE(ci.maxScore, 0.0) + 12.0) * 6.5) DESC,
          COALESCE(ci.maxScore, 0.0) DESC,
          COALESCE(jm.communityRating, 0.0) DESC
        LIMIT :limit
        """
    )
    suspend fun getSeriesByGenre(genre: String, limit: Int = 40): List<JellyfinMediaEntity>

    @Query(
        """
        SELECT jm.* FROM jellyfin_media jm
        LEFT JOIN (SELECT mediaId, MAX(score) AS maxScore FROM collection_items GROUP BY mediaId) ci ON ci.mediaId = jm.id
        WHERE jm.type = 'Series'
          AND (jm.totalItemCount IS NULL OR jm.totalItemCount > 0)
          AND (LOWER(jm.genres) LIKE '%' || LOWER(:genre) || '%' OR LOWER(jm.title) LIKE '%' || LOWER(:genre) || '%')
          AND jm.id IN (SELECT mediaId FROM allowed_media_ids)
        ORDER BY
          (COALESCE(ci.maxScore, 0.0) / (COALESCE(ci.maxScore, 0.0) + 12.0) * COALESCE(jm.communityRating, 6.0) +
           12.0 / (COALESCE(ci.maxScore, 0.0) + 12.0) * 6.5) DESC,
          COALESCE(ci.maxScore, 0.0) DESC,
          COALESCE(jm.communityRating, 0.0) DESC
        LIMIT :limit
        """
    )
    suspend fun getSeriesByGenreRestricted(genre: String, limit: Int = 40): List<JellyfinMediaEntity>

    @Query("SELECT * FROM jellyfin_media WHERE type = 'Movie' AND (LOWER(genres) LIKE '%' || LOWER(:genre) || '%' OR LOWER(title) LIKE '%' || LOWER(:genre) || '%') ORDER BY COALESCE(premiereDateMs, (CAST(COALESCE(productionYear, 1970) AS INTEGER) - 1970) * 31536000000) DESC, communityRating DESC LIMIT :limit")
    suspend fun getRecentMoviesByGenre(genre: String, limit: Int = 20): List<JellyfinMediaEntity>

    @Query("SELECT * FROM jellyfin_media WHERE type = 'Movie' AND (LOWER(genres) LIKE '%' || LOWER(:genre) || '%' OR LOWER(title) LIKE '%' || LOWER(:genre) || '%') AND id IN (SELECT mediaId FROM allowed_media_ids) ORDER BY COALESCE(premiereDateMs, (CAST(COALESCE(productionYear, 1970) AS INTEGER) - 1970) * 31536000000) DESC, communityRating DESC LIMIT :limit")
    suspend fun getRecentMoviesByGenreRestricted(genre: String, limit: Int = 20): List<JellyfinMediaEntity>

    @Query("SELECT * FROM jellyfin_media WHERE type = 'Series' AND (totalItemCount IS NULL OR totalItemCount > 0) AND (LOWER(genres) LIKE '%' || LOWER(:genre) || '%' OR LOWER(title) LIKE '%' || LOWER(:genre) || '%') ORDER BY COALESCE(premiereDateMs, (CAST(COALESCE(productionYear, 1970) AS INTEGER) - 1970) * 31536000000) DESC, communityRating DESC LIMIT :limit")
    suspend fun getRecentSeriesByGenre(genre: String, limit: Int = 20): List<JellyfinMediaEntity>

    @Query("SELECT * FROM jellyfin_media WHERE type = 'Series' AND (totalItemCount IS NULL OR totalItemCount > 0) AND (LOWER(genres) LIKE '%' || LOWER(:genre) || '%' OR LOWER(title) LIKE '%' || LOWER(:genre) || '%') AND id IN (SELECT mediaId FROM allowed_media_ids) ORDER BY COALESCE(premiereDateMs, (CAST(COALESCE(productionYear, 1970) AS INTEGER) - 1970) * 31536000000) DESC, communityRating DESC LIMIT :limit")
    suspend fun getRecentSeriesByGenreRestricted(genre: String, limit: Int = 20): List<JellyfinMediaEntity>

    @Query("SELECT * FROM jellyfin_media WHERE isFavorite = 1 ORDER BY COALESCE(favoritedAtMs, 0) DESC, COALESCE(dateCreatedMs, 0) DESC, title ASC")
    suspend fun getFavorites(): List<JellyfinMediaEntity>

    @Query("SELECT * FROM jellyfin_media WHERE isFavorite = 1 AND id IN (SELECT mediaId FROM allowed_media_ids) ORDER BY COALESCE(favoritedAtMs, 0) DESC, COALESCE(dateCreatedMs, 0) DESC, title ASC")
    suspend fun getFavoritesRestricted(): List<JellyfinMediaEntity>

    @Query("SELECT * FROM jellyfin_media WHERE isFavorite = 1 ORDER BY COALESCE(favoritedAtMs, 0) DESC, COALESCE(dateCreatedMs, 0) DESC, title ASC")
    fun getFavoritesFlow(): Flow<List<JellyfinMediaEntity>>

    @Query("SELECT * FROM jellyfin_media WHERE isFavorite = 1 AND id IN (SELECT mediaId FROM allowed_media_ids) ORDER BY COALESCE(favoritedAtMs, 0) DESC, COALESCE(dateCreatedMs, 0) DESC, title ASC")
    fun getFavoritesFlowRestricted(): Flow<List<JellyfinMediaEntity>>

    @Query("SELECT genres FROM jellyfin_media WHERE (isPlayed = 1 OR playbackPositionTicks > 0) AND genres IS NOT NULL AND genres != '' LIMIT 300")
    suspend fun getWatchedGenres(): List<String>

    @Query("SELECT genres FROM jellyfin_media WHERE genres IS NOT NULL AND genres != '' LIMIT 500")
    suspend fun getAllGenresRaw(): List<String>

    @Query("SELECT COUNT(*) FROM jellyfin_media")
    suspend fun getCount(): Int

    /**
     * Estadísticas de la biblioteca en una sola consulta (antes eran 5 `Flow` de conteo
     * observados en paralelo → 5 COUNT/SUM por cada escritura en la tabla).
     */
    @Query(
        """
        SELECT
            COALESCE(SUM(CASE WHEN type IN ('Movie','Series') THEN 1 ELSE 0 END), 0) AS total,
            COALESCE(SUM(CASE WHEN type = 'Movie' THEN 1 ELSE 0 END), 0) AS movies,
            COALESCE(SUM(CASE WHEN type = 'Series' THEN 1 ELSE 0 END), 0) AS series,
            COALESCE(SUM(CASE WHEN type = 'Episode' THEN 1 ELSE 0 END), 0) AS episodesDirect,
            COALESCE(SUM(CASE WHEN type = 'Series' THEN totalItemCount ELSE 0 END), 0) AS totalSeriesEpisodes
        FROM jellyfin_media
        """
    )
    fun getLibraryStatsFlow(): Flow<LibraryStats>

    @Query("UPDATE jellyfin_media SET isFavorite = :isFavorite, favoritedAtMs = :favoritedAtMs WHERE id = :itemId")
    suspend fun updateFavoriteStatus(
        itemId: String,
        isFavorite: Boolean,
        favoritedAtMs: Long? = if (isFavorite) System.currentTimeMillis() else null
    )

    @Query(
        """
        UPDATE jellyfin_media
        SET isFavorite = 1,
            favoritedAtMs = CASE WHEN isFavorite = 1 THEN favoritedAtMs ELSE COALESCE(favoritedAtMs, :favoritedAtMs) END
        WHERE id = :itemId
        """
    )
    suspend fun markFavoritePreservingTimestamp(itemId: String, favoritedAtMs: Long)

    @Query("UPDATE jellyfin_media SET isFavorite = 0, favoritedAtMs = NULL WHERE id IN (:ids)")
    suspend fun clearFavoriteStatusForIds(ids: List<String>)

    @Query("UPDATE jellyfin_media SET isPlayed = CASE WHEN type = 'Series' AND totalItemCount IS NOT NULL AND totalItemCount <= 0 THEN 0 ELSE :isPlayed END, playbackPositionTicks = 0, unplayedItemCount = CASE WHEN :isPlayed = 1 THEN 0 ELSE totalItemCount END WHERE id = :itemId")
    suspend fun updatePlayedStatus(itemId: String, isPlayed: Boolean)

    /** Corrige series sin capítulos que Jellyfin marcó como vistas (`Played = true` con `totalItemCount <= 0`). */
    @Query("UPDATE jellyfin_media SET isPlayed = 0 WHERE type = 'Series' AND totalItemCount IS NOT NULL AND totalItemCount <= 0 AND isPlayed = 1")
    suspend fun fixEmptySeriesPlayedStatus()

    @Query("DELETE FROM jellyfin_media")
    suspend fun clearAll()

    /** Quita todas las marcas de favorito antes de aplicar el conjunto autoritativo del servidor. */
    @Query("UPDATE jellyfin_media SET isFavorite = 0, favoritedAtMs = NULL WHERE isFavorite = 1")
    suspend fun clearAllFavoriteFlags()

    @Query("UPDATE jellyfin_media SET isFavorite = :value WHERE id IN (:ids)")
    suspend fun updateFavoriteStatusForIds(ids: List<String>, value: Boolean)

    /** Borra de la caché los ítems eliminados en el servidor (por tandas desde el repositorio). */
    @Query("DELETE FROM jellyfin_media WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<String>)

    /** Borra episodios cacheados cuyas series han sido eliminadas del servidor. */
    @Query("DELETE FROM jellyfin_media WHERE type = 'Episode' AND seriesId IN (:seriesIds)")
    suspend fun deleteEpisodesBySeriesIds(seriesIds: List<String>)

    /** Borra episodios huérfanos cuya serie padre ya no existe en el catálogo local. */
    @Query("DELETE FROM jellyfin_media WHERE type = 'Episode' AND seriesId IS NOT NULL AND seriesId != '' AND seriesId NOT IN (SELECT id FROM jellyfin_media WHERE type = 'Series')")
    suspend fun deleteOrphanedEpisodes()

    @Query("SELECT id, overview, backdropImageTag FROM jellyfin_media WHERE overview IS NOT NULL")
    suspend fun getCachedOverviews(): List<CachedOverviewDto>

    @Query("SELECT id FROM jellyfin_media WHERE overview IS NULL AND type IN ('Movie', 'Series') LIMIT :limit")
    suspend fun getIdsMissingOverview(limit: Int = 50): List<String>

    @Query("SELECT * FROM jellyfin_media WHERE overview IS NULL AND type IN ('Movie', 'Series') LIMIT :limit")
    suspend fun getItemsMissingOverview(limit: Int = 50): List<JellyfinMediaEntity>

    @Query("UPDATE jellyfin_media SET overview = :overview WHERE id = :id")
    suspend fun updateOverview(id: String, overview: String)

    @Query("SELECT * FROM jellyfin_media WHERE (primaryImageTag IS NULL OR primaryImageTag = '') AND type IN ('Movie', 'Series') LIMIT :limit")
    suspend fun getItemsMissingPoster(limit: Int = 50): List<JellyfinMediaEntity>

    @Query("UPDATE jellyfin_media SET primaryImageTag = :posterTag WHERE id = :id")
    suspend fun updatePrimaryImageTag(id: String, posterTag: String)
}

data class CachedOverviewDto(
    val id: String,
    val overview: String?,
    val backdropImageTag: String? = null
)

data class LibraryStats(
    val total: Int = 0,
    val movies: Int = 0,
    val series: Int = 0,
    val episodesDirect: Int = 0,
    val totalSeriesEpisodes: Int = 0
) {
    /** Episodios mostrados: el mayor entre los contados directamente y la suma de episodios de series. */
    val episodes: Int get() = maxOf(episodesDirect, totalSeriesEpisodes)
}

/** Proyección mínima para leer fechas de última reproducción sin cargar la fila entera. */
data class LastPlayedTicksRow(
    val id: String,
    val lastPlayedTicks: Long
)

/** Proyección mínima para leer duraciones ya conocidas sin cargar la fila entera. */
data class RunTimeTicksRow(
    val id: String,
    val runTimeTicks: Long
)

/** Proyección mínima para preservar la fecha de alta en Jellyfin cuando un DTO llega sin `DateCreated`. */
data class DateCreatedMsRow(
    val id: String,
    val dateCreatedMs: Long
)

/** Proyección mínima para preservar la fecha de estreno cuando un DTO llega sin `PremiereDate`. */
data class PremiereDateMsRow(
    val id: String,
    val premiereDateMs: Long
)

/** Proyección mínima para preservar el estado de favorito y su timestamp sin cargar la fila entera. */
data class FavoriteStateRow(
    val id: String,
    val isFavorite: Boolean,
    val favoritedAtMs: Long?
)

/** Proyección mínima para preservar los contadores de episodios de una serie ante DTOs parciales. */
data class SeriesCountsRow(
    val id: String,
    val totalItemCount: Int?,
    val unplayedItemCount: Int?
)

/**
 * Evita que un ítem que llega **sin** fechas (`lastPlayedTicks`, `dateCreatedMs`, `premiereDateMs`),
 * sin duración o sin estado de favorito del servidor borre los datos ya guardados en Room:
 * `insertOrUpdateAll` es un REPLACE, así que un `0`, `null` o `isFavorite = false` pisaría el valor real.
 *
 * También preserva `favoritedAtMs` para favoritos ya conocidos y asigna `nowMs` cuando un ítem
 * pasa a estar marcado como favorito por primera vez.
 *
 * Los ids se consultan en bloques para no acercarse al límite de variables de SQLite (999).
 */
internal suspend fun JellyfinDao.preserveKnownLastPlayedDates(
    items: List<JellyfinMediaEntity>,
    nowMs: Long = System.currentTimeMillis()
): List<JellyfinMediaEntity> {
    if (items.isEmpty()) return items

    val undated = items.filter { it.lastPlayedTicks <= 0L }
    val missingRuntime = items.filter { (it.runTimeTicks ?: 0L) <= 0L }
    val missingDateCreated = items.filter { (it.dateCreatedMs ?: 0L) <= 0L }
    val missingPremiereDate = items.filter { it.premiereDateMs == null || it.premiereDateMs == 0L }

    val known = HashMap<String, Long>()
    if (undated.isNotEmpty()) {
        undated.map { it.id }.distinct().chunked(MAX_SQL_IDS_PER_QUERY).forEach { batch ->
            getKnownLastPlayedTicks(batch).forEach { known[it.id] = it.lastPlayedTicks }
        }
    }

    val knownRuntimes = HashMap<String, Long>()
    if (missingRuntime.isNotEmpty()) {
        missingRuntime.map { it.id }.distinct().chunked(MAX_SQL_IDS_PER_QUERY).forEach { batch ->
            getKnownRunTimeTicks(batch).forEach { knownRuntimes[it.id] = it.runTimeTicks }
        }
    }

    val knownFavStates = HashMap<String, FavoriteStateRow>()
    items.map { it.id }.distinct().chunked(MAX_SQL_IDS_PER_QUERY).forEach { batch ->
        getKnownFavoriteStates(batch).forEach { knownFavStates[it.id] = it }
    }

    val knownDateCreated = HashMap<String, Long>()
    if (missingDateCreated.isNotEmpty()) {
        missingDateCreated.map { it.id }.distinct().chunked(MAX_SQL_IDS_PER_QUERY).forEach { batch ->
            getKnownDateCreatedMs(batch).forEach { knownDateCreated[it.id] = it.dateCreatedMs }
        }
    }

    val knownPremiereDate = HashMap<String, Long>()
    if (missingPremiereDate.isNotEmpty()) {
        missingPremiereDate.map { it.id }.distinct().chunked(MAX_SQL_IDS_PER_QUERY).forEach { batch ->
            getKnownPremiereDateMs(batch).forEach { knownPremiereDate[it.id] = it.premiereDateMs }
        }
    }

    val missingSeriesCounts = items.filter {
        it.type.equals("Series", ignoreCase = true) && (it.totalItemCount == null || it.unplayedItemCount == null)
    }
    val knownSeriesCounts = HashMap<String, SeriesCountsRow>()
    if (missingSeriesCounts.isNotEmpty()) {
        missingSeriesCounts.map { it.id }.distinct().chunked(MAX_SQL_IDS_PER_QUERY).forEach { batch ->
            getKnownSeriesCounts(batch).forEach { knownSeriesCounts[it.id] = it }
        }
    }

    return items.map { item ->
        var updated = item
        val saved = known[item.id]
        if (item.lastPlayedTicks <= 0L && saved != null && saved > 0L) {
            updated = updated.copy(lastPlayedTicks = saved)
        }
        val savedRuntime = knownRuntimes[item.id]
        if ((item.runTimeTicks ?: 0L) <= 0L && savedRuntime != null && savedRuntime > 0L) {
            updated = updated.copy(runTimeTicks = savedRuntime)
        }
        val savedFav = knownFavStates[item.id]
        if (item.isFavorite) {
            val resolvedFavAt = item.favoritedAtMs
                ?: if (savedFav != null) savedFav.favoritedAtMs else nowMs
            if (resolvedFavAt != updated.favoritedAtMs) {
                updated = updated.copy(favoritedAtMs = resolvedFavAt)
            }
        } else if (savedFav != null) {
            updated = updated.copy(
                isFavorite = true,
                favoritedAtMs = item.favoritedAtMs ?: savedFav.favoritedAtMs
            )
        }
        val savedCreated = knownDateCreated[item.id]
        if ((item.dateCreatedMs ?: 0L) <= 0L && savedCreated != null && savedCreated > 0L) {
            updated = updated.copy(dateCreatedMs = savedCreated)
        }
        val savedPremiere = knownPremiereDate[item.id]
        if ((item.premiereDateMs == null || item.premiereDateMs == 0L) && savedPremiere != null && savedPremiere != 0L) {
            updated = updated.copy(premiereDateMs = savedPremiere)
        }
        val savedCounts = knownSeriesCounts[item.id]
        if (item.type.equals("Series", ignoreCase = true) && savedCounts != null) {
            val resolvedTotal = item.totalItemCount ?: savedCounts.totalItemCount
            val resolvedUnplayed = item.unplayedItemCount ?: savedCounts.unplayedItemCount
            if (resolvedTotal != updated.totalItemCount || resolvedUnplayed != updated.unplayedItemCount) {
                updated = updated.copy(
                    totalItemCount = resolvedTotal,
                    unplayedItemCount = resolvedUnplayed
                )
            }
        }
        updated
    }
}

/** Variante de un solo ítem, para los sitios que guardan de uno en uno. */
internal suspend fun JellyfinDao.preserveKnownLastPlayedDate(
    item: JellyfinMediaEntity,
    nowMs: Long = System.currentTimeMillis()
): JellyfinMediaEntity = preserveKnownLastPlayedDates(listOf(item), nowMs = nowMs).first()

private const val MAX_SQL_IDS_PER_QUERY = 500
