package tv.medusa.app.data.remote.medusa

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Respuesta de `GET /Medusa/Config`. La clave TMDB nunca se expone: solo se indica si existe. */
@Serializable
data class MedusaConfigDto(
    @SerialName("tmdb_configured") val tmdbConfigured: Boolean = false,
    @SerialName("trakt_synced") val traktSynced: Boolean = false,
    @SerialName("trakt_username") val traktUsername: String? = null,
    @SerialName("trakt_revision") val traktRevision: Int = 0
)

/**
 * Credenciales Trakt guardadas en el servidor. Cuando no están configuradas el plugin responde
 * únicamente `{"configured": false}`, por eso todos los campos son opcionales.
 */
@Serializable
data class TraktCredentialsDto(
    @SerialName("configured") val configured: Boolean = false,
    @SerialName("access_token") val accessToken: String? = null,
    @SerialName("refresh_token") val refreshToken: String? = null,
    @SerialName("expires_in") val expiresIn: Long = 0L,
    @SerialName("created_at") val createdAt: Long = 0L,
    @SerialName("client_id") val clientId: String? = null,
    @SerialName("client_secret") val clientSecret: String? = null,
    @SerialName("username") val username: String? = null,
    @SerialName("revision") val revision: Int = 0
)

/** Cuerpo de `PUT /Medusa/Trakt/Credentials`. `base_revision` permite al plugin detectar conflictos. */
@Serializable
data class TraktCredentialsUploadDto(
    @SerialName("access_token") val accessToken: String,
    @SerialName("refresh_token") val refreshToken: String = "",
    @SerialName("expires_in") val expiresIn: Long = 0L,
    @SerialName("created_at") val createdAt: Long = 0L,
    @SerialName("client_id") val clientId: String,
    @SerialName("client_secret") val clientSecret: String = "",
    @SerialName("username") val username: String? = null,
    @SerialName("base_revision") val baseRevision: Int = 0
)

/** Respuesta de `GET /Medusa/Library/Changes`. */
@Serializable
data class MedusaLibraryChangesDto(
    @SerialName("revision") val revision: Long = 0L,
    @SerialName("instance_id") val instanceId: String = "",
    @SerialName("reset") val reset: Boolean = false,
    @SerialName("truncated") val truncated: Boolean = false,
    @SerialName("upserted_ids") val upsertedIds: List<String> = emptyList(),
    @SerialName("removed_ids") val removedIds: List<String> = emptyList()
)

@Serializable
data class RecommendationTargetDto(
    @SerialName("id") val id: String,
    @SerialName("name") val name: String = ""
)

@Serializable
data class RecommendationTargetsResponseDto(
    @SerialName("users") val users: List<RecommendationTargetDto> = emptyList()
)

@Serializable
data class RecommendationCreateRequestDto(
    @SerialName("to_user_ids") val toUserIds: List<String>,
    @SerialName("item_id") val itemId: String,
    @SerialName("note") val note: String? = null
)

@Serializable
data class RecommendationSkippedDto(
    @SerialName("user_id") val userId: String,
    @SerialName("reason") val reason: String = ""
)

@Serializable
data class RecommendationItemDto(
    @SerialName("id") val id: String,
    @SerialName("from_user_id") val fromUserId: String = "",
    @SerialName("from_user_name") val fromUserName: String = "",
    @SerialName("to_user_id") val toUserId: String = "",
    @SerialName("item_id") val itemId: String = "",
    @SerialName("item_name") val itemName: String = "",
    @SerialName("item_type") val itemType: String = "",
    @SerialName("production_year") val productionYear: Int? = null,
    @SerialName("note") val note: String? = null,
    @SerialName("status") val status: String = "unread",
    @SerialName("is_notified") val isNotified: Boolean = false,
    @SerialName("notified_at_utc") val notifiedAtUtc: String? = null,
    @SerialName("created_at_utc") val createdAtUtc: String = "",
    @SerialName("updated_at_utc") val updatedAtUtc: String = "",
    @SerialName("read_at_utc") val readAtUtc: String? = null
)

@Serializable
data class RecommendationCreateResponseDto(
    @SerialName("recommendations") val recommendations: List<RecommendationItemDto> = emptyList(),
    @SerialName("skipped") val skipped: List<RecommendationSkippedDto> = emptyList()
)

@Serializable
data class RecommendationInboxResponseDto(
    @SerialName("unread_count") val unreadCount: Int = 0,
    @SerialName("unnotified_count") val unnotifiedCount: Int = 0,
    @SerialName("items") val items: List<RecommendationItemDto> = emptyList()
)

@Serializable
data class RecommendationIdsRequestDto(
    @SerialName("ids") val ids: List<String>
)

@Serializable
data class RecommendationNotifiedResponseDto(
    @SerialName("updated") val updated: Int = 0
)
