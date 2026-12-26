package tv.medusa.app.data.remote.jellyfin

import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query

interface JellyfinApiService {

    @GET("System/Info/Public")
    suspend fun getPublicInfo(
        @Header("Authorization") authHeader: String = tv.medusa.app.data.repository.buildJellyfinAuthHeader(token = "")
    ): JellyfinPublicInfo

    @POST("Users/AuthenticateByName")
    suspend fun authenticateByName(
        @Header("Authorization") authHeader: String,
        @Body request: JellyfinAuthRequest
    ): JellyfinAuthResponse

    @POST("QuickConnect/Initiate")
    suspend fun initiateQuickConnect(
        @Header("Authorization") authHeader: String
    ): JellyfinQuickConnectResult

    @GET("QuickConnect/Connect")
    suspend fun checkQuickConnect(
        @Header("Authorization") authHeader: String,
        @Query("Secret") secret: String
    ): JellyfinQuickConnectResult

    /**
     * Canjea el secreto de Quick Connect ya autorizado por el usuario por un token de
     * acceso. `QuickConnect/Connect` nunca devuelve el token: solo marca `Authenticated`.
     */
    @POST("Users/AuthenticateWithQuickConnect")
    suspend fun authenticateWithQuickConnect(
        @Header("Authorization") authHeader: String = tv.medusa.app.data.repository.buildJellyfinAuthHeader(token = ""),
        @Body request: JellyfinQuickConnectAuthRequest
    ): JellyfinAuthResponse

    @GET("Users/Me")
    suspend fun getCurrentUser(
        @Header("Authorization") authHeader: String
    ): JellyfinAuthUser

    @GET("Users/{userId}/Configuration")
    suspend fun getUserConfiguration(
        @Header("Authorization") authHeader: String,
        @Path("userId") userId: String
    ): JellyfinUserConfigurationDto

    @GET("Users/{userId}/Views")
    suspend fun getUserViews(
        @Header("Authorization") authHeader: String,
        @Path("userId") userId: String
    ): JellyfinItemsResponse

    @GET("Items")
    suspend fun getLibraryItems(
        @Header("Authorization") authHeader: String,
        @Query("UserId") userId: String,
        @Query("ParentId") parentId: String? = null,
        @Query("Ids") ids: String? = null,
        @Query(value = "IncludeItemTypes", encoded = true) includeItemTypes: String? = "Movie,Series,BoxSet",
        @Query("Fields") fields: String? = "ProviderIds,PrimaryImageTag,BackdropImageTags,CommunityRating,OfficialRating,Genres,UserData,ItemCounts,RecursiveItemCount,DateCreated,PremiereDate",
        @Query("Recursive") recursive: Boolean = true,
        @Query("Limit") limit: Int? = 500,
        @Query("StartIndex") startIndex: Int? = 0,
        @Query("SortBy") sortBy: String? = "SortName",
        @Query("SortOrder") sortOrder: String? = "Ascending",
        @Query("MinDateLastSaved") minDateLastSaved: String? = null,
        @Query("EnableTotalRecordCount") enableTotalRecordCount: Boolean? = null,
        @Query("Filters") filters: String? = null, // e.g. "IsFavorite", "IsPlayed", "IsUnplayed"
        @Query("PersonIds") personIds: String? = null,
        @Query("EnableImages") enableImages: Boolean? = null,
        @Query("EnableUserData") enableUserData: Boolean? = null
    ): JellyfinItemsResponse

    @GET("Items")
    suspend fun getCollectionItems(
        @Header("Authorization") authHeader: String,
        @Query("UserId") userId: String,
        @Query("ParentId") parentId: String,
        @Query("Fields") fields: String = "Overview,ProviderIds,PrimaryImageTag,BackdropImageTags,CommunityRating,OfficialRating,UserData,Genres,ProductionYear,DateCreated,PremiereDate",
        @Query("SortBy") sortBy: String = "SortName,ProductionYear",
        @Query("SortOrder") sortOrder: String = "Ascending"
    ): JellyfinItemsResponse

    @GET("Items")
    suspend fun searchLibraryItems(
        @Header("Authorization") authHeader: String,
        @Query("UserId") userId: String,
        @Query("SearchTerm") searchTerm: String,
        @Query(value = "IncludeItemTypes", encoded = true) includeItemTypes: String = "Movie,Series,BoxSet",
        @Query("Recursive") recursive: Boolean = true,
        @Query("Limit") limit: Int = 5,
        @Query("Fields") fields: String = "Overview,ProviderIds,PrimaryImageTag,BackdropImageTags,CommunityRating,OfficialRating,UserData,Genres,RecursiveItemCount,DateCreated,PremiereDate"
    ): JellyfinItemsResponse

    @GET("Persons")
    suspend fun searchPersons(
        @Header("Authorization") authHeader: String,
        @Query("UserId") userId: String,
        @Query("SearchTerm") searchTerm: String,
        @Query("Limit") limit: Int = 20,
        @Query("Fields") fields: String = "PrimaryImageTag,UserData"
    ): JellyfinItemsResponse

    @GET("Users/{userId}/Items/Resume")
    suspend fun getResumeItems(
        @Header("Authorization") authHeader: String,
        @Path("userId") userId: String,
        @Query("Limit") limit: Int = 20,
        @Query(value = "IncludeItemTypes", encoded = true) includeItemTypes: String = "Movie,Episode",
        @Query("Fields") fields: String = "ProviderIds,Overview,PrimaryImageTag,BackdropImageTags,CommunityRating,UserData,SeriesPrimaryImageTag,PremiereDate,DateCreated"
    ): JellyfinItemsResponse

    @GET("Shows/NextUp")
    suspend fun getNextUpItems(
        @Header("Authorization") authHeader: String,
        @Query("UserId") userId: String,
        @Query("SeriesId") seriesId: String? = null,
        @Query("Limit") limit: Int = 20,
        @Query("EnableRewatching") enableRewatching: Boolean = false,
        @Query("Fields") fields: String = "ProviderIds,Overview,PrimaryImageTag,BackdropImageTags,CommunityRating,UserData,SeriesPrimaryImageTag,PremiereDate,DateCreated"
    ): JellyfinItemsResponse

    @GET("Shows/{seriesId}/Seasons")
    suspend fun getSeasonsForSeries(
        @Header("Authorization") authHeader: String,
        @Path("seriesId") seriesId: String,
        @Query("UserId") userId: String,
        @Query("IsMissing") isMissing: Boolean? = false,
        @Query("Fields") fields: String = "ItemCounts,PrimaryImageTag,Overview,UserData,RecursiveItemCount"
    ): JellyfinItemsResponse

    @GET("Shows/{seriesId}/Episodes")
    suspend fun getEpisodesForSeries(
        @Header("Authorization") authHeader: String,
        @Path("seriesId") seriesId: String,
        @Query("UserId") userId: String,
        @Query("SeasonId") seasonId: String? = null,
        @Query("Season") seasonNumber: Int? = null,
        @Query("IsMissing") isMissing: Boolean? = false,
        @Query("Fields") fields: String = "Overview,PrimaryImageTag,UserData,IndexNumber,ParentIndexNumber,RunTimeTicks,SeriesPrimaryImageTag",
        @Query("Limit") limit: Int? = null
    ): JellyfinItemsResponse

    @GET("Users/{userId}/Items/Latest")
    suspend fun getLatestItems(
        @Header("Authorization") authHeader: String,
        @Path("userId") userId: String,
        @Query("Limit") limit: Int = 20,
        @Query("Fields") fields: String = "ProviderIds,Overview,PrimaryImageTag,BackdropImageTags,CommunityRating,UserData,SeriesPrimaryImageTag,RecursiveItemCount,DateCreated,PremiereDate"
    ): List<JellyfinItemDto>

    @GET("Users/{userId}/Items")
    suspend fun getRecentlyPlayedItems(
        @Header("Authorization") authHeader: String,
        @Path("userId") userId: String,
        @Query("Filters") filters: String = "IsPlayed",
        @Query("SortBy") sortBy: String = "DatePlayed",
        @Query("SortOrder") sortOrder: String = "Descending",
        @Query(value = "IncludeItemTypes", encoded = true) includeItemTypes: String = "Movie,Series,Episode",
        @Query("Recursive") recursive: Boolean = true,
        @Query("Limit") limit: Int = 10,
        @Query("Fields") fields: String = "ProviderIds,Overview,PrimaryImageTag,BackdropImageTags,CommunityRating,UserData,SeriesPrimaryImageTag,RecursiveItemCount,DateCreated,PremiereDate"
    ): JellyfinItemsResponse

    @GET("Users/{userId}/Items/{itemId}")
    suspend fun getItemDetail(
        @Header("Authorization") authHeader: String,
        @Path("userId") userId: String,
        @Path("itemId") itemId: String
    ): JellyfinItemDto

    @GET("Items/{itemId}/Similar")
    suspend fun getSimilarItems(
        @Header("Authorization") authHeader: String,
        @Path("itemId") itemId: String,
        @Query("UserId") userId: String,
        @Query("Limit") limit: Int = 12,
        @Query("Fields") fields: String = "Overview,ProviderIds,PrimaryImageTag,BackdropImageTags,CommunityRating,OfficialRating,UserData,Genres,ProductionYear"
    ): JellyfinItemsResponse

    @POST("Items/{itemId}/PlaybackInfo")
    suspend fun getPlaybackInfo(
        @Header("Authorization") authHeader: String,
        @Path("itemId") itemId: String,
        @Query("UserId") userId: String,
        @Query("StartTimeTicks") startTimeTicks: Long? = null,
        @Query("AudioStreamIndex") audioStreamIndex: Int? = null,
        @Query("SubtitleStreamIndex") subtitleStreamIndex: Int? = null,
        @Query("MediaSourceId") mediaSourceId: String? = null,
        @Query("LiveStreamId") liveStreamId: String? = null,
        @Query("AutoOpenLiveStream") autoOpenLiveStream: Boolean? = null,
        @Query("EnableDirectPlay") enableDirectPlay: Boolean? = null,
        @Query("EnableDirectStream") enableDirectStream: Boolean? = null,
        @Query("EnableTranscoding") enableTranscoding: Boolean? = null,
        @Query("MaxStreamingBitrate") maxStreamingBitrate: Long? = null,
        @Body request: JellyfinPlaybackInfoRequest? = null
    ): JellyfinPlaybackInfoResponse

    @POST("Sessions/Capabilities/Full")
    suspend fun postCapabilities(
        @Header("Authorization") authHeader: String,
        @Body capabilities: JellyfinClientCapabilitiesDto
    )

    @POST("Sessions/Playing")
    suspend fun reportPlaybackStart(
        @Header("Authorization") authHeader: String,
        @Body request: JellyfinPlaybackProgressRequest
    )

    @POST("Sessions/Playing/Progress")
    suspend fun reportPlaybackProgress(
        @Header("Authorization") authHeader: String,
        @Body request: JellyfinPlaybackProgressRequest
    )

    @POST("Sessions/Playing/Stopped")
    suspend fun reportPlaybackStopped(
        @Header("Authorization") authHeader: String,
        @Body request: JellyfinPlaybackProgressRequest
    )

    @POST("Users/{userId}/FavoriteItems/{itemId}")
    suspend fun markFavorite(
        @Header("Authorization") authHeader: String,
        @Path("userId") userId: String,
        @Path("itemId") itemId: String
    ): JellyfinUserDataDto

    @DELETE("Users/{userId}/FavoriteItems/{itemId}")
    suspend fun unmarkFavorite(
        @Header("Authorization") authHeader: String,
        @Path("userId") userId: String,
        @Path("itemId") itemId: String
    ): JellyfinUserDataDto

    @GET("Users/{userId}/Items")
    suspend fun getFavoriteItems(
        @Header("Authorization") authHeader: String,
        @Path("userId") userId: String,
        @Query("Filters") filters: String = "IsFavorite",
        @Query("Recursive") recursive: Boolean = true,
        @Query(value = "IncludeItemTypes", encoded = true) includeItemTypes: String? = "Movie,Series,Episode",
        @Query("Fields") fields: String = "Overview,ProviderIds,PrimaryImageTag,BackdropImageTags,CommunityRating,UserData,Genres,ItemCounts,RecursiveItemCount,DateCreated,PremiereDate",
        @Query("SortBy") sortBy: String = "SortName",
        @Query("SortOrder") sortOrder: String = "Ascending"
    ): JellyfinItemsResponse

    @GET("Users/{userId}/Items")
    suspend fun getItemsByPerson(
        @Header("Authorization") authHeader: String,
        @Path("userId") userId: String,
        @Query("PersonIds") personIds: String? = null,
        @Query("Persons") persons: String? = null,
        @Query("Recursive") recursive: Boolean = true,
        @Query("IsMissing") isMissing: Boolean? = false,
        @Query(value = "IncludeItemTypes", encoded = true) includeItemTypes: String = "Movie,Series,Episode",
        @Query("Fields") fields: String = "Overview,ProviderIds,PrimaryImageTag,BackdropImageTags,CommunityRating,OfficialRating,UserData,Genres,ItemCounts,RecursiveItemCount,DateCreated,PremiereDate",
        @Query("SortBy") sortBy: String = "PremiereDate,SortName",
        @Query("SortOrder") sortOrder: String = "Descending",
        @Query("Limit") limit: Int = 60
    ): JellyfinItemsResponse

    @POST("Users/{userId}/PlayedItems/{itemId}")
    suspend fun markPlayed(
        @Header("Authorization") authHeader: String,
        @Path("userId") userId: String,
        @Path("itemId") itemId: String
    ): JellyfinUserDataDto

    @DELETE("Users/{userId}/PlayedItems/{itemId}")
    suspend fun unmarkPlayed(
        @Header("Authorization") authHeader: String,
        @Path("userId") userId: String,
        @Path("itemId") itemId: String
    ): JellyfinUserDataDto

    // ─── Intro Skipper Plugin (legacy): /Episode/{ItemId}/IntroTimestamps ──────
    @GET("Episode/{itemId}/IntroTimestamps")
    suspend fun getIntroTimestamps(
        @Header("Authorization") authHeader: String,
        @Path("itemId") itemId: String
    ): JellyfinIntroTimestamps

    // Same endpoint but v1 path (newer Intro Skipper builds)
    @GET("Episode/{itemId}/IntroTimestamps/v1")
    suspend fun getIntroTimestampsV1(
        @Header("Authorization") authHeader: String,
        @Path("itemId") itemId: String
    ): JellyfinIntroTimestamps

    // ─── Jellyfin 10.10+ Native MediaSegments ───────────────────────────
    @GET("MediaSegments/{itemId}")
    suspend fun getMediaSegments(
        @Header("Authorization") authHeader: String,
        @Path("itemId") itemId: String,
        @Query("SegmentType") segmentType: String? = null // "Intro", "Outro", etc.
    ): JellyfinMediaSegmentsResponse

    // ─── Theme Songs (Bandas sonoras / música de series y películas) ─────
    @GET("Items/{itemId}/ThemeSongs")
    suspend fun getThemeSongs(
        @Header("Authorization") authHeader: String,
        @Path("itemId") itemId: String,
        @Query("InheritFromParent") inheritFromParent: Boolean = true
    ): JellyfinItemsResponse

    // ─── Medusa Torrent on Demand Plugin: /Medusa/... ──────────────
    @GET("Medusa/Capabilities")
    suspend fun getMedusaCapabilities(): retrofit2.Response<MedusaCapabilitiesDto>

    @GET("Medusa/Status/{itemId}")
    suspend fun getMedusaStatus(
        @Header("Authorization") authHeader: String,
        @Path("itemId") itemId: String,
        @Query("release") releaseId: Long? = null,
        @Query("maxWidth") maxWidth: Int? = null,
        @Query("supports4k") supports4k: Boolean? = null,
        @Query("supportsDv") supportsDv: Boolean? = null,
        /** JSON de [DeviceCapabilitiesDto]; opcional para plugins antiguos. */
        @Query("device") device: String? = null
    ): retrofit2.Response<MedusaStatusDto>

    @POST("Medusa/Prepare/{itemId}")
    suspend fun prepareMedusaItem(
        @Header("Authorization") authHeader: String,
        @Path("itemId") itemId: String,
        @Query("release") releaseId: Long? = null,
        @Query("maxWidth") maxWidth: Int? = null,
        @Query("supports4k") supports4k: Boolean? = null,
        @Query("supportsDv") supportsDv: Boolean? = null,
        @Query("device") device: String? = null
    ): retrofit2.Response<MedusaPrepareResponseDto>

    @POST("Medusa/Lease/{itemId}")
    suspend fun leaseMedusaItem(
        @Header("Authorization") authHeader: String,
        @Header("X-Emby-Device-Id") deviceId: String,
        @Path("itemId") itemId: String
    ): retrofit2.Response<okhttp3.ResponseBody>

    @DELETE("Medusa/Lease/{itemId}")
    suspend fun releaseMedusaLease(
        @Header("Authorization") authHeader: String,
        @Header("X-Emby-Device-Id") deviceId: String,
        @Path("itemId") itemId: String
    ): retrofit2.Response<okhttp3.ResponseBody>

    @POST("Medusa/Segments/{itemId}/Scan")
    suspend fun scanMedusaSegments(
        @Header("Authorization") authHeader: String,
        @Path("itemId") itemId: String
    ): retrofit2.Response<MedusaSegmentScanResponseDto>
}
