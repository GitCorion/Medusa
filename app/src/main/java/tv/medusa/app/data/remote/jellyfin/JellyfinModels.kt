package tv.medusa.app.data.remote.jellyfin

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class JellyfinPublicInfo(
    @SerialName("ServerName") val serverName: String? = null,
    @SerialName("serverName") val serverNameLower: String? = null,
    @SerialName("Version") val version: String? = null,
    @SerialName("version") val versionLower: String? = null,
    @SerialName("Id") val id: String? = null,
    @SerialName("id") val idLower: String? = null
) {
    val effectiveServerName: String get() = serverName ?: serverNameLower ?: "Jellyfin"
    val effectiveVersion: String get() = version ?: versionLower ?: ""
    val effectiveId: String get() = id ?: idLower ?: ""
}

@Serializable
data class JellyfinAuthRequest(
    @SerialName("Username") val username: String,
    @SerialName("Pw") val pw: String = ""
)

@Serializable
data class JellyfinAuthUser(
    @SerialName("Id") val id: String? = null,
    @SerialName("id") val idLower: String? = null,
    @SerialName("Name") val name: String? = null,
    @SerialName("name") val nameLower: String? = null
) {
    val effectiveId: String get() = id ?: idLower ?: ""
    val effectiveName: String get() = name ?: nameLower ?: ""
}

/**
 * Subconjunto de `Users/{userId}/Configuration` que necesita la negociación de versiones.
 * `AudioLanguagePreference` es el idioma de audio elegido por el usuario en Jellyfin; se
 * envía al plugin como `preferred_audio` para que priorice versiones en ese idioma.
 */
@Serializable
data class JellyfinUserConfigurationDto(
    @SerialName("AudioLanguagePreference") val audioLanguagePreference: String? = null,
    @SerialName("audioLanguagePreference") val audioLanguagePreferenceLower: String? = null
) {
    val effectiveAudioLanguage: String?
        get() = audioLanguagePreference?.takeIf { it.isNotBlank() }
            ?: audioLanguagePreferenceLower?.takeIf { it.isNotBlank() }
}

@Serializable
data class JellyfinAuthResponse(
    @SerialName("User") val user: JellyfinAuthUser? = null,
    @SerialName("user") val userLower: JellyfinAuthUser? = null,
    @SerialName("AccessToken") val accessToken: String? = null,
    @SerialName("accessToken") val accessTokenLower: String? = null
) {
    val effectiveUser: JellyfinAuthUser get() = user ?: userLower ?: JellyfinAuthUser()
    val effectiveToken: String get() = accessToken ?: accessTokenLower ?: ""
}

/**
 * Cuerpo de `POST Users/AuthenticateWithQuickConnect`.
 *
 * El endpoint `QuickConnect/Connect` solo informa de que el usuario ya autorizó el
 * código; el token de acceso se obtiene canjeando el secreto aquí.
 */
@Serializable
data class JellyfinQuickConnectAuthRequest(
    @SerialName("Secret") val secret: String
)

@Serializable
data class JellyfinQuickConnectResult(
    @SerialName("Code") val code: String? = null,
    @SerialName("code") val codeLower: String? = null,
    @SerialName("Secret") val secret: String? = null,
    @SerialName("secret") val secretLower: String? = null,
    @SerialName("AuthenticationToken") val authenticationToken: String? = null,
    @SerialName("authenticationToken") val authenticationTokenLower: String? = null,
    @SerialName("Authenticated") val authenticated: Boolean = false,
    @SerialName("authenticated") val authenticatedLower: Boolean = false
) {
    val effectiveCode: String get() = code ?: codeLower ?: ""
    val effectiveSecret: String get() = secret ?: secretLower ?: ""
    val effectiveToken: String? get() = authenticationToken ?: authenticationTokenLower
    val isAuthed: Boolean get() = authenticated || authenticatedLower
}

@Serializable
data class JellyfinUserDataDto(
    @SerialName("Played") val played: Boolean = false,
    @SerialName("played") val playedLower: Boolean = false,
    @SerialName("IsPlayed") val isPlayedAlias: Boolean = false,
    @SerialName("isPlayed") val isPlayedAliasLower: Boolean = false,
    @SerialName("PlaybackPositionTicks") val playbackPositionTicks: Long = 0L,
    @SerialName("playbackPositionTicks") val playbackPositionTicksLower: Long = 0L,
    @SerialName("PlayCount") val playCount: Int = 0,
    @SerialName("playCount") val playCountLower: Int = 0,
    @SerialName("PlayedPercentage") val playedPercentage: Double? = null,
    @SerialName("UnplayedItemCount") val unplayedItemCount: Int? = null,
    @SerialName("IsFavorite") val isFavorite: Boolean = false,
    @SerialName("isFavorite") val isFavoriteLower: Boolean = false,
    @SerialName("LastPlayedDate") val lastPlayedDate: String? = null,
    @SerialName("lastPlayedDate") val lastPlayedDateLower: String? = null
) {
    val rawPlayed: Boolean
        get() = played || playedLower || isPlayedAlias || isPlayedAliasLower

    fun isPlayedForType(type: String?, totalItemCount: Int? = null): Boolean {
        return if (type.equals("Series", ignoreCase = true)) {
            // Una serie sin capítulos (totalItemCount == 0) no puede considerarse vista:
            // Jellyfin devuelve UnplayedItemCount = 0 y Played = true en series vacías.
            if (totalItemCount != null && totalItemCount <= 0) {
                false
            } else if (unplayedItemCount != null) {
                unplayedItemCount == 0
            } else {
                rawPlayed
            }
        } else {
            rawPlayed || (playedPercentage != null && playedPercentage >= 90.0)
        }
    }

    val isPlayed: Boolean
        get() = isPlayedForType(null)

    val effectivePositionTicks: Long
        get() = if (playbackPositionTicks > 0L) playbackPositionTicks else playbackPositionTicksLower

    val effectiveIsFavorite: Boolean
        get() = isFavorite || isFavoriteLower

    val effectiveLastPlayedDate: String?
        get() = lastPlayedDate ?: lastPlayedDateLower
}

/**
 * Convierte una fecha ISO 8601 (p. ej. "2025-02-18T20:15:00.0000000Z") a timestamp epoch en ms.
 * Si no se puede parsear o viene vacía, retorna 0L.
 */
fun parseIsoToEpochMs(isoString: String?): Long {
    if (isoString.isNullOrBlank()) return 0L
    return try {
        java.time.OffsetDateTime.parse(isoString).toInstant().toEpochMilli()
    } catch (_: Exception) {
        try {
            java.time.Instant.parse(isoString).toEpochMilli()
        } catch (_: Exception) {
            0L
        }
    }
}

@Serializable
data class JellyfinPlaybackProgressRequest(
    @SerialName("ItemId") val itemId: String,
    @SerialName("PlaySessionId") val playSessionId: String? = null,
    @SerialName("MediaSourceId") val mediaSourceId: String? = null,
    @SerialName("AudioStreamIndex") val audioStreamIndex: Int? = null,
    @SerialName("SubtitleStreamIndex") val subtitleStreamIndex: Int? = null,
    @SerialName("IsPaused") val isPaused: Boolean = false,
    @SerialName("IsMuted") val isMuted: Boolean = false,
    @SerialName("PositionTicks") val positionTicks: Long = 0L,
    @SerialName("PlayMethod") val playMethod: String? = null, // "DirectPlay", "DirectStream", "Transcode"
    @SerialName("RepeatMode") val repeatMode: String = "RepeatNone",
    @SerialName("EventName") val eventName: String? = null,
    @SerialName("CanSeek") val canSeek: Boolean = true
)

@Serializable
data class JellyfinMediaStreamDto(
    @SerialName("Type") val type: String? = null, // "Audio", "Video", "Subtitle"
    @SerialName("Index") val index: Int = 0,
    @SerialName("Language") val language: String? = null,
    @SerialName("DisplayTitle") val displayTitle: String? = null,
    @SerialName("Codec") val codec: String? = null,
    @SerialName("IsDefault") val isDefault: Boolean = false,
    @SerialName("IsForced") val isForced: Boolean = false,
    @SerialName("Channels") val channels: Int? = null,
    @SerialName("ChannelLayout") val channelLayout: String? = null,
    @SerialName("Width") val width: Int? = null,
    @SerialName("Height") val height: Int? = null,
    @SerialName("VideoRangeType") val videoRangeType: String? = null,
    @SerialName("DeliveryUrl") val deliveryUrl: String? = null,
    @SerialName("SupportsExternalStream") val supportsExternalStream: Boolean = false
)

@Serializable
data class JellyfinMediaSourceDto(
    @SerialName("Id") val id: String = "",
    @SerialName("Path") val path: String? = null,
    @SerialName("Protocol") val protocol: String? = null, // "File", "Http", "Hls"
    @SerialName("Container") val container: String? = null, // "strm", "mkv", "mp4"
    @SerialName("DirectStreamUrl") val directStreamUrl: String? = null,
    @SerialName("TranscodingUrl") val transcodingUrl: String? = null,
    @SerialName("Name") val name: String? = null,
    @SerialName("RunTimeTicks") val runTimeTicks: Long? = null,
    @SerialName("SupportsDirectPlay") val supportsDirectPlay: Boolean = false,
    @SerialName("SupportsDirectStream") val supportsDirectStream: Boolean = false,
    @SerialName("SupportsTranscoding") val supportsTranscoding: Boolean = false,
    @SerialName("MediaStreams") val mediaStreams: List<JellyfinMediaStreamDto> = emptyList()
)

@Serializable
data class JellyfinDirectPlayProfile(
    @SerialName("Container") val container: String? = null,
    @SerialName("Type") val type: String = "Video",
    @SerialName("VideoCodec") val videoCodec: String? = null,
    @SerialName("AudioCodec") val audioCodec: String? = null
)

@Serializable
data class JellyfinSubtitleProfile(
    @SerialName("Format") val format: String,
    @SerialName("Method") val method: String = "External"
)

@Serializable
data class JellyfinProfileCondition(
    @SerialName("Condition") val condition: String = "LessThanEqual",
    @SerialName("Property") val property: String,
    @SerialName("Value") val value: String,
    @SerialName("IsRequired") val isRequired: Boolean = false
)

@Serializable
data class JellyfinCodecProfile(
    @SerialName("Type") val type: String = "Video",
    @SerialName("Codec") val codec: String? = null,
    @SerialName("Conditions") val conditions: List<JellyfinProfileCondition> = emptyList()
)

@Serializable
data class JellyfinTranscodingProfile(
    @SerialName("Container") val container: String = "ts",
    @SerialName("Type") val type: String = "Video",
    @SerialName("VideoCodec") val videoCodec: String = "h264",
    @SerialName("AudioCodec") val audioCodec: String = "aac",
    @SerialName("Protocol") val protocol: String = "hls"
)

@Serializable
data class JellyfinDeviceProfile(
    @SerialName("Name") val name: String = "AndroidTV-ExoPlayer",
    @SerialName("MaxStreamingBitrate") val maxStreamingBitrate: Long = 120_000_000L,
    @SerialName("MaxStaticBitrate") val maxStaticBitrate: Long = 120_000_000L,
    @SerialName("MusicStreamingTranscodingBitrate") val musicStreamingTranscodingBitrate: Long = 128_000L,
    @SerialName("DirectPlayProfiles") val directPlayProfiles: List<JellyfinDirectPlayProfile> = emptyList(),
    @SerialName("TranscodingProfiles") val transcodingProfiles: List<JellyfinTranscodingProfile> = emptyList(),
    @SerialName("SubtitleProfiles") val subtitleProfiles: List<JellyfinSubtitleProfile> = emptyList(),
    @SerialName("CodecProfiles") val codecProfiles: List<JellyfinCodecProfile> = emptyList()
)

@Serializable
data class JellyfinPlaybackInfoRequest(
    @SerialName("UserId") val userId: String? = null,
    @SerialName("MaxStreamingBitrate") val maxStreamingBitrate: Long = 120_000_000L,
    @SerialName("StartTimeTicks") val startTimeTicks: Long = 0L,
    @SerialName("AudioStreamIndex") val audioStreamIndex: Int? = null,
    @SerialName("SubtitleStreamIndex") val subtitleStreamIndex: Int? = null,
    @SerialName("MediaSourceId") val mediaSourceId: String? = null,
    @SerialName("LiveStreamId") val liveStreamId: String? = null,
    @SerialName("PlaySessionId") val playSessionId: String? = null,
    @SerialName("EnableDirectPlay") val enableDirectPlay: Boolean = true,
    @SerialName("EnableDirectStream") val enableDirectStream: Boolean = true,
    @SerialName("EnableTranscoding") val enableTranscoding: Boolean = true,
    @SerialName("AllowVideoStreamCopy") val allowVideoStreamCopy: Boolean = true,
    @SerialName("AllowAudioStreamCopy") val allowAudioStreamCopy: Boolean = true,
    @SerialName("AutoOpenLiveStream") val autoOpenLiveStream: Boolean = false,
    @SerialName("EnableSubtitleExtraction") val enableSubtitleExtraction: Boolean = false,
    @SerialName("DeviceProfile") val deviceProfile: JellyfinDeviceProfile? = null
)

@Serializable
data class JellyfinClientCapabilitiesDto(
    @SerialName("PlayableMediaTypes") val playableMediaTypes: List<String> = listOf("Video", "Audio"),
    @SerialName("SupportedCommands") val supportedCommands: List<String> = emptyList(),
    @SerialName("SupportsMediaControl") val supportsMediaControl: Boolean = false,
    @SerialName("SupportsPersistentIdentifier") val supportsPersistentIdentifier: Boolean = true,
    @SerialName("DeviceProfile") val deviceProfile: JellyfinDeviceProfile? = null
)

@Serializable
data class JellyfinPlaybackInfoResponse(
    @SerialName("MediaSources") val mediaSources: List<JellyfinMediaSourceDto> = emptyList(),
    @SerialName("PlaySessionId") val playSessionId: String? = null
)

@Serializable
data class JellyfinItemDto(
    @SerialName("Id") val id: String = "",
    @SerialName("Name") val name: String? = null,
    @SerialName("OriginalTitle") val originalTitle: String? = null,
    @SerialName("Type") val type: String? = null, // "Movie", "Series", "Episode"
    @SerialName("CollectionType") val collectionType: String? = null,
    @SerialName("ProviderIds") val providerIds: Map<String, String>? = null,
    @SerialName("Overview") val overview: String? = null,
    @SerialName("PrimaryImageTag") val primaryImageTag: String? = null,
    @SerialName("ImageTags") val imageTags: Map<String, String>? = null,
    @SerialName("BackdropImageTags") val backdropImageTags: List<String>? = null,
    @SerialName("CommunityRating") val communityRating: Float? = null,
    @SerialName("ProductionYear") val productionYear: Int? = null,
    @SerialName("PremiereDate") val premiereDate: String? = null,
    @SerialName("DateCreated") val dateCreated: String? = null,
    @SerialName("Genres") val genres: List<String>? = null,
    @SerialName("Tags") val tags: List<String>? = null,
    @SerialName("OfficialRating") val officialRating: String? = null,
    @SerialName("UserData") val userData: JellyfinUserDataDto? = null,
    @SerialName("MediaSources") val mediaSources: List<JellyfinMediaSourceDto> = emptyList(),
    @SerialName("IndexNumber") val indexNumber: Int? = null,
    @SerialName("ParentIndexNumber") val parentIndexNumber: Int? = null,
    @SerialName("SeriesId") val seriesId: String? = null,
    @SerialName("SeriesName") val seriesName: String? = null,
    @SerialName("SeriesPrimaryImageTag") val seriesPrimaryImageTag: String? = null,
    @SerialName("SeasonId") val seasonId: String? = null,
    @SerialName("SeasonName") val seasonName: String? = null,
    @SerialName("RunTimeTicks") val runTimeTicks: Long? = null,
    @SerialName("Status") val status: String? = null,
    @SerialName("RecursiveItemCount") val recursiveItemCount: Int? = null,
    @SerialName("recursiveItemCount") val recursiveItemCountLower: Int? = null,
    @SerialName("ChildCount") val childCount: Int? = null,
    @SerialName("childCount") val childCountLower: Int? = null,
    @SerialName("People") val people: List<JellyfinPersonDto>? = null,
    @SerialName("Chapters") val chapters: List<JellyfinChapterDto>? = null
) {
    val effectiveItemCount: Int?
        get() = recursiveItemCount ?: recursiveItemCountLower ?: childCount ?: childCountLower
}

@Serializable
data class JellyfinChapterDto(
    @SerialName("StartPositionTicks") val startPositionTicks: Long = 0L,
    @SerialName("Name") val name: String? = null,
    @SerialName("ImageTag") val imageTag: String? = null
)

@Serializable
data class JellyfinPersonDto(
    @SerialName("Id") val id: String = "",
    @SerialName("Name") val name: String? = null,
    @SerialName("Role") val role: String? = null,
    @SerialName("Type") val type: String? = null,
    @SerialName("PrimaryImageTag") val primaryImageTag: String? = null
)

@Serializable
data class JellyfinItemsResponse(
    @SerialName("Items") val items: List<JellyfinItemDto> = emptyList(),
    @SerialName("TotalRecordCount") val totalRecordCount: Int = 0
)

// ─── Intro Skipper Plugin: /Episode/{ItemId}/IntroTimestamps ─────────────────
@Serializable
data class JellyfinIntroTimestamps(
    @SerialName("EpisodeId") val episodeId: String? = null,
    @SerialName("Valid") val valid: Boolean = false,
    @SerialName("IntroStart") val introStart: Double = 0.0,
    @SerialName("IntroEnd") val introEnd: Double = 0.0,
    @SerialName("ShowSkipPromptAt") val showSkipPromptAt: Double? = null,
    @SerialName("HideSkipPromptAt") val hideSkipPromptAt: Double? = null
)

// ─── Jellyfin MediaSegments API: /MediaSegments/{ItemId} ─────────────────────
/**
 * El modelo real de Jellyfin (MediaBrowser.Model.MediaSegments.MediaSegmentDto) expone
 * `StartTicks`/`EndTicks`. TheIntroDB construye exactamente ese DTO. Las variantes
 * `StartPositionTicks` se conservan para servidores 10.10 que usaron otro nombre.
 */
@Serializable
data class JellyfinMediaSegmentDto(
    @SerialName("StartTicks") val startTicks: Long = 0L,
    @SerialName("EndTicks") val endTicks: Long = 0L,
    @SerialName("StartPositionTicks") val legacyStartTicks: Long = 0L,
    @SerialName("EndPositionTicks") val legacyEndTicks: Long = 0L,
    @SerialName("Type") val type: String = "", // "Intro", "Outro", "Recap", "Preview" (enum de Jellyfin)
    @SerialName("TypeIndex") val typeIndex: Int = 0,
    @SerialName("ItemId") val itemId: String? = null
) {
    val effectiveStartTicks: Long get() = if (startTicks != 0L) startTicks else legacyStartTicks
    val effectiveEndTicks: Long get() = if (endTicks != 0L) endTicks else legacyEndTicks
}

@Serializable
data class JellyfinMediaSegmentsResponse(
    @SerialName("Items") val items: List<JellyfinMediaSegmentDto> = emptyList(),
    @SerialName("TotalRecordCount") val totalRecordCount: Int = 0
)

// ─── Next Episode / Media Info (para overlay "Siguiente episodio / película") ─
data class NextEpisodeInfo(
    val itemId: String,
    val title: String,
    val episodeCode: String, // e.g. "T1 E5" or "Secuela • 2002"
    val thumbUrl: String? = null,
    val overview: String? = null,
    val isMovie: Boolean = false,
    val backdropUrl: String? = null
)

typealias NextMediaInfo = NextEpisodeInfo

// ─── SkipMarker: refleja fielmente lo que el plugin/API ya proporciona ────────
// Intro Skipper: ShowSkipPromptAt, HideSkipPromptAt, IntroEnd
// MediaSegments: StartPositionTicks, EndPositionTicks
// No hay valores inventados: todos los campos vienen del servidor.
data class SkipMarker(
    /** Ms en que el plugin pide mostrar el botón (ShowSkipPromptAt × 1000) */
    val showAtMs: Long,
    /** Ms en que el plugin pide ocultar el botón (HideSkipPromptAt × 1000) */
    val hideAtMs: Long,
    /** Ms a los que saltar al pulsar "Omitir" (IntroEnd/OutroEnd × 1000) */
    val skipToMs: Long
)
