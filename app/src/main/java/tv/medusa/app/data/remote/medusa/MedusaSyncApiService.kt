package tv.medusa.app.data.remote.medusa

import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query
import tv.medusa.app.data.remote.jellyfin.MedusaCapabilitiesDto

/**
 * Endpoints de sincronización del plugin Medusa. La URL base es `<servidor Jellyfin>/Medusa/`.
 * Todas las llamadas requieren el token Jellyfin en la cabecera `Authorization`.
 */
interface MedusaSyncApiService {

    @GET("Config")
    suspend fun getConfig(
        @Header("Authorization") authHeader: String
    ): MedusaConfigDto

    @GET("Trakt/Credentials")
    suspend fun getTraktCredentials(
        @Header("Authorization") authHeader: String
    ): TraktCredentialsDto

    @PUT("Trakt/Credentials")
    suspend fun saveTraktCredentials(
        @Header("Authorization") authHeader: String,
        @Body credentials: TraktCredentialsUploadDto
    ): TraktCredentialsDto

    @DELETE("Trakt/Credentials")
    suspend fun deleteTraktCredentials(
        @Header("Authorization") authHeader: String
    )

    @GET("Library/Changes")
    suspend fun getLibraryChanges(
        @Header("Authorization") authHeader: String,
        @Query("since") since: Long = 0L,
        @Query("instance_id") instanceId: String? = null
    ): MedusaLibraryChangesDto

    @GET("Capabilities")
    suspend fun getCapabilities(): MedusaCapabilitiesDto

    @GET("Recommendations/Targets")
    suspend fun getRecommendationTargets(
        @Header("Authorization") authHeader: String
    ): RecommendationTargetsResponseDto

    @POST("Recommendations")
    suspend fun createRecommendation(
        @Header("Authorization") authHeader: String,
        @Body body: RecommendationCreateRequestDto
    ): RecommendationCreateResponseDto

    @GET("Recommendations/Inbox")
    suspend fun getRecommendationsInbox(
        @Header("Authorization") authHeader: String
    ): RecommendationInboxResponseDto

    @POST("Recommendations/Notified")
    suspend fun markRecommendationsNotified(
        @Header("Authorization") authHeader: String,
        @Body body: RecommendationIdsRequestDto
    ): RecommendationNotifiedResponseDto

    @POST("Recommendations/{id}/Read")
    suspend fun markRecommendationRead(
        @Header("Authorization") authHeader: String,
        @Path("id") recommendationId: String
    ): RecommendationItemDto

    @DELETE("Recommendations/{id}")
    suspend fun deleteRecommendation(
        @Header("Authorization") authHeader: String,
        @Path("id") recommendationId: String
    )
}
