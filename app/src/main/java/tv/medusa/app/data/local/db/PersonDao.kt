package tv.medusa.app.data.local.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface PersonDao {

    @Query("SELECT * FROM favorite_people ORDER BY favoritedAtMs DESC, name ASC")
    fun getFavoritePeopleFlow(): Flow<List<FavoritePersonEntity>>

    @Query("SELECT * FROM favorite_people ORDER BY favoritedAtMs DESC, name ASC")
    suspend fun getFavoritePeople(): List<FavoritePersonEntity>

    @Query(
        """
        SELECT * FROM favorite_people
        WHERE id = :id
           OR (:tmdbId IS NOT NULL AND tmdbId = :tmdbId)
           OR (:jellyfinId IS NOT NULL AND jellyfinId = :jellyfinId)
        LIMIT 1
        """
    )
    suspend fun findFavorite(id: String, tmdbId: Long?, jellyfinId: String?): FavoritePersonEntity?

    @Query("SELECT * FROM favorite_people WHERE LOWER(name) LIKE '%' || LOWER(:query) || '%' ORDER BY favoritedAtMs DESC, name ASC LIMIT :limit")
    suspend fun searchFavorites(query: String, limit: Int = 15): List<FavoritePersonEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: FavoritePersonEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<FavoritePersonEntity>)

    @Query("DELETE FROM favorite_people WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM favorite_people WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<String>)

    @Query("DELETE FROM favorite_people")
    suspend fun clearAll()
}
