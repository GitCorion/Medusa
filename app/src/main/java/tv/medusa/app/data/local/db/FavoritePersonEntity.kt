package tv.medusa.app.data.local.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Persona marcada como favorita por el usuario, ordenada por fecha de añadido a Favoritos.
 * Puede proceder de TMDB, de Jellyfin o de ambos (resueltos bajo un mismo `id` canónico).
 */
@Entity(
    tableName = "favorite_people",
    indices = [
        Index(value = ["tmdbId"]),
        Index(value = ["jellyfinId"]),
        Index(value = ["favoritedAtMs"])
    ]
)
data class FavoritePersonEntity(
    @PrimaryKey
    val id: String,
    val tmdbId: Long? = null,
    val jellyfinId: String? = null,
    val name: String,
    val role: String? = null,
    val department: String? = null,
    val profileUrl: String? = null,
    val favoritedAtMs: Long
)
