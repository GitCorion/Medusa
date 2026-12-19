package tv.medusa.app.data.remote.jellyfin

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement

/**
 * Capacidades físicas del dispositivo que Medusa envía al plugin en el parámetro `device`
 * (JSON) de `/Medusa/Status` y `/Medusa/Prepare`. Todos los campos son aditivos: un plugin
 * antiguo simplemente los ignora porque sigue recibiendo `maxWidth`, `supports4k` y `supportsDv`.
 *
 * Lo que no se puede derivar del dispositivo (p. ej. HDR10) se deja en `false` en lugar de
 * inventarlo. El idioma de audio preferido se obtiene de la configuración del usuario en
 * Jellyfin; si no está disponible se envía una lista vacía.
 */
@Serializable
data class DeviceCapabilitiesDto(
    @SerialName("max_width") val maxWidth: Int = 1920,
    @SerialName("video_codecs") val videoCodecs: List<String> = emptyList(),
    @SerialName("supports_4k") val supports4k: Boolean = false,
    @SerialName("supports_dv") val supportsDv: Boolean = false,
    @SerialName("supports_hdr10") val supportsHdr10: Boolean = false,
    @SerialName("audio_codecs") val audioCodecs: List<String> = emptyList(),
    @SerialName("audio_passthrough") val audioPassthrough: String = "off",
    @SerialName("preferred_audio") val preferredAudio: List<String> = emptyList(),
    @SerialName("max_bitrate_bps") val maxBitrateBps: Long = 120_000_000L
) {
    /** Serialización completa (incluidos los valores por defecto) para el query param `device`. */
    fun toQueryJson(): String = deviceCapabilitiesJson.encodeToString(serializer(), this)
}

/** Alias corto usado por la negociación de versiones del plugin. */
typealias DeviceCapabilities = DeviceCapabilitiesDto

private val deviceCapabilitiesJson = Json { encodeDefaults = true }

@Serializable
data class MedusaCapabilitiesDto(
    @SerialName("api_version") val apiVersion: Int = 0,
    @SerialName("plugin_version") val pluginVersion: String? = null,
    @SerialName("features") val features: List<String> = emptyList(),
    @SerialName("proxy_configured") val proxyConfigured: Boolean = false
) {
    val isSupported: Boolean
        get() = apiVersion == 1 &&
                features.any { it.equals("status", ignoreCase = true) } &&
                features.any { it.equals("prepare", ignoreCase = true) }

    val supportsVersionNegotiation: Boolean
        get() = features.any { it.equals("version-negotiation", ignoreCase = true) }

    val supportsRecommendations: Boolean
        get() = features.any { it.equals("recommendations", ignoreCase = true) }

    val supportsSegmentScan: Boolean
        get() = features.any { it.equals("segment-scan", ignoreCase = true) }
}

@Serializable
data class MedusaSegmentScanResponseDto(
    @SerialName("item_id") val itemId: String = "",
    @SerialName("status") val status: String = "",
    @SerialName("triggered") val triggered: Boolean = false,
    @SerialName("count") val count: Int = 0,
    @SerialName("has_intro") val hasIntro: Boolean = false,
    @SerialName("has_outro") val hasOutro: Boolean = false
)

@Serializable
data class TodTorrentStatusDto(
    @SerialName("state") val state: String = "",
    @SerialName("progress") val progress: Float? = null,
    @SerialName("downloaded_bytes") val downloadedBytes: Long? = null,
    @SerialName("size_bytes") val sizeBytes: Long? = null,
    @SerialName("speed_bps") val speedBps: Long? = null,
    @SerialName("eta_seconds") val etaSeconds: Long? = null,
    @SerialName("seeds") val seeds: Int? = null,
    @SerialName("peers") val peers: Int? = null,
    @SerialName("stream_ready") val streamReady: Boolean = false,
    @SerialName("release_id") val releaseId: Long? = null,
    @SerialName("quality") val quality: String? = null,
    @SerialName("audio") val audio: String? = null,
    @SerialName("tracker") val tracker: String? = null,
    @SerialName("buffer_required") val bufferRequired: Long? = null,
    @SerialName("buffer_bytes") val bufferBytes: Long? = null,
    @SerialName("tail_ready") val tailReady: Boolean? = null,
    @SerialName("stream_generation") val streamGeneration: Long? = null,
    @SerialName("stream_switched_at") val streamSwitchedAt: String? = null,
    @SerialName("stream_switch_reason") val streamSwitchReason: String? = null,
    @SerialName("playback_state") val playbackState: String? = null,
    @SerialName("reason") val reason: String? = null
) {
    val safeProgress: Float
        get() = (progress ?: 0f).coerceIn(0f, 1f)
    val safeSpeedBps: Long
        get() = speedBps ?: 0L
    val safeEtaSeconds: Long
        get() = etaSeconds ?: 0L
    val safeSeeds: Int
        get() = seeds ?: 0
    val safePeers: Int
        get() = peers ?: 0
}

@Serializable
data class MedusaVersionDto(
    @SerialName("media_source_id") val mediaSourceId: String? = null,
    @SerialName("release_id") val releaseId: Long? = null,
    @SerialName("label") val label: String? = null,
    @SerialName("title") val title: String? = null,
    @SerialName("quality") val quality: String? = null,
    @SerialName("codec") val codec: String? = null,
    @SerialName("audio") val audio: String? = null,
    @SerialName("width") val width: Int? = null,
    @SerialName("height") val height: Int? = null,
    @SerialName("size_bytes") val sizeBytes: Long? = null,
    @SerialName("dolby_vision") val dolbyVision: Boolean = false,
    @SerialName("available") val available: Boolean = false,
    @SerialName("compatible") val compatible: Boolean = true,
    @SerialName("recommended") val recommended: Boolean = false,
    @SerialName("is_pack") val isPack: Boolean? = null,
    @SerialName("scope") val scope: String? = null
)

/** Resultado de la negociación de versiones que el plugin devuelve junto al estado. */
@Serializable
data class MedusaSelectionDto(
    @SerialName("matched_release_id") val matchedReleaseId: Long? = null,
    @SerialName("reason") val reason: String? = null,
    // El plugin puede enviar objetos o cadenas; conservamos el JSON sin imponer una forma.
    @SerialName("score_breakdown") val scoreBreakdown: List<JsonElement> = emptyList()
)

/**
 * Traducción MediaSource -> release. El plugin reescribe el `Path` del `.strm` a un fichero
 * local cuando fast-startea una versión, por lo que el `?release=` original desaparece.
 * Este mapa es la única fuente fiable para respetar una elección manual en ese caso.
 */
@Serializable
data class MedusaMediaSourceVersionDto(
    @SerialName("media_source_id") val mediaSourceId: String? = null,
    @SerialName("release_id") val releaseId: Long? = null
)

@Serializable
data class MedusaStatusDto(
    @SerialName("is_catalog") val isCatalog: Boolean = false,
    @SerialName("item_id") val itemId: String? = null,
    @SerialName("key") val key: String? = null,
    @SerialName("release_id") val releaseId: Long? = null,
    @SerialName("status") val status: TodTorrentStatusDto? = null,
    @SerialName("recommended_media_source_id") val recommendedMediaSourceId: String? = null,
    @SerialName("recommended_release_id") val recommendedReleaseId: Long? = null,
    @SerialName("recommendation_pending") val recommendationPending: Boolean = false,
    @SerialName("versions") val versions: List<MedusaVersionDto> = emptyList(),
    @SerialName("selection") val selection: MedusaSelectionDto? = null,
    @SerialName("media_source_versions") val mediaSourceVersions: List<MedusaMediaSourceVersionDto> = emptyList()
)

@Serializable
data class MedusaStatusResponse(
    @SerialName("is_catalog") val isCatalog: Boolean = false,
    @SerialName("status") val status: TodTorrentStatusDto? = null
) {
    val is_catalog: Boolean get() = isCatalog
}

@Serializable
data class MedusaErrorDto(
    @SerialName("error") val error: String? = null,
    @SerialName("message") val message: String? = null,
    @SerialName("reason") val reason: String? = null,
    @SerialName("detail") val detail: String? = null,
    @SerialName("attempts") val attempts: List<MedusaAttemptDto> = emptyList()
)

@Serializable
data class MedusaAttemptDto(
    @SerialName("release_id") val releaseId: Long? = null,
    @SerialName("tracker") val tracker: String? = null,
    @SerialName("error") val error: String? = null,
    @SerialName("reason") val reason: String? = null,
    @SerialName("detail") val detail: String? = null
)

val medusaJson: kotlinx.serialization.json.Json = kotlinx.serialization.json.Json { ignoreUnknownKeys = true }

fun medusaErrorMessage(body: String?): String? = runCatching {
    if (body.isNullOrBlank()) return null
    medusaJson.decodeFromString<MedusaErrorDto>(body).message
}.getOrNull()

class MedusaHttpException(
    val statusCode: Int,
    val serverMessage: String?,
    cause: Throwable? = null
) : java.io.IOException(serverMessage ?: "Medusa HTTP $statusCode", cause)

@Serializable
data class MedusaPrepareDetailDto(
    @SerialName("prepared") val prepared: Boolean = false,
    @SerialName("status") val status: TodTorrentStatusDto? = null
)

@Serializable
data class MedusaPrepareResponseDto(
    @SerialName("is_catalog") val isCatalog: Boolean = false,
    @SerialName("key") val key: String? = null,
    @SerialName("release_id") val releaseId: Long? = null,
    @SerialName("prepared") val prepared: MedusaPrepareDetailDto? = null
)

/**
 * Utilidades para formatear velocidad, bytes y ETA en el overlay del torrent.
 */
object TodFormatUtils {
    fun formatBytes(bytes: Long): String {
        if (bytes <= 0) return "0 MB"
        val mb = bytes / (1024.0 * 1024.0)
        return if (mb >= 1024.0) {
            val gb = mb / 1024.0
            String.format(java.util.Locale.US, "%.1f GB", gb)
        } else if (mb >= 10.0) {
            String.format(java.util.Locale.US, "%.0f MB", mb)
        } else {
            String.format(java.util.Locale.US, "%.1f MB", mb)
        }
    }

    fun formatSpeed(bytesPerSec: Long): String {
        if (bytesPerSec <= 0) return "0 KB/s"
        val mbps = bytesPerSec / (1024.0 * 1024.0)
        return if (mbps >= 1.0) {
            String.format(java.util.Locale.US, "%.1f MB/s", mbps)
        } else {
            val kbps = bytesPerSec / 1024.0
            String.format(java.util.Locale.US, "%.0f KB/s", kbps)
        }
    }

    fun formatEta(etaSeconds: Long): String {
        if (etaSeconds <= 0) return ""
        val minutes = etaSeconds / 60
        val remSec = etaSeconds % 60
        return when {
            minutes >= 60 -> {
                val hours = minutes / 60
                val remMin = minutes % 60
                "${hours} h ${remMin} min"
            }
            minutes > 0 -> "${minutes} min"
            else -> "${remSec} s"
        }
    }
}

/**
 * Estado UI del overlay de preparación de torrent en PlayerScreen.
 */
data class TorrentOverlayUiState(
    val itemId: String,
    val title: String = "",
    val backdropUrl: String? = null,
    val state: String = "COLD", // COLD, DOWNLOADING, PAUSED, SEEDING, AVAILABLE, ERROR, UNAVAILABLE
    val progress: Float = 0f, // 0f..1f buffer progress
    val downloadedBytes: Long = 0L,
    val targetBufferBytes: Long = 50L * 1024L * 1024L,
    val speedBps: Long = 0L,
    val etaSeconds: Long = 0L, // buffer ETA
    val seeds: Int = 0,
    val peers: Int = 0,
    val streamReady: Boolean = false,
    val quality: String? = null,
    val audio: String? = null,
    val statusText: String = "",
    val isZeroProgressFor10s: Boolean = false,
    val isError: Boolean = false,
    val isUnavailable: Boolean = false,
    val errorMessage: String? = null,
    val availableVersions: List<JellyfinMediaSourceDto> = emptyList(),
    val currentMediaSourceId: String? = null,
    val recommendedMediaSourceId: String? = null,
    val recommendedVersionLabel: String? = null
)

private val RELEASE_QUERY_REGEX = Regex("[?&]release=(\\d+)")

internal fun extractReleaseIdFromPath(path: String?): Long? {
    if (path.isNullOrBlank()) return null
    return RELEASE_QUERY_REGEX.find(path)?.groupValues?.getOrNull(1)?.toLongOrNull()
}

/**
 * Resuelve la mejor alternativa sugerida por el plugin (1.2.0.10+) cuando la fuente actual
 * no está disponible o está en cooldown, sin arrancarla automáticamente.
 */
internal fun resolveRecommendedAlternative(
    statusBody: MedusaStatusDto?,
    availableVersions: List<JellyfinMediaSourceDto>,
    currentMediaSourceId: String?
): Pair<String?, String?> {
    if (statusBody == null || availableVersions.isEmpty()) return null to null

    val recReleaseId = statusBody.recommendedReleaseId
    val recMsId = statusBody.recommendedMediaSourceId
        ?.takeIf { recId ->
            recId.isNotBlank() &&
                recId != currentMediaSourceId &&
                availableVersions.any { it.id == recId }
        }
        ?: recReleaseId?.let { targetRel ->
            availableVersions.firstOrNull { ms ->
                ms.id.isNotBlank() &&
                    ms.id != currentMediaSourceId &&
                    extractReleaseIdFromPath(ms.path) == targetRel
            }?.id
        }
        ?: statusBody.versions.firstOrNull { ver ->
            ver.available &&
                ver.compatible &&
                !ver.mediaSourceId.isNullOrBlank() &&
                ver.mediaSourceId != currentMediaSourceId &&
                availableVersions.any { it.id == ver.mediaSourceId }
        }?.mediaSourceId

    if (recMsId.isNullOrBlank()) return null to null

    val matchedVersion = statusBody.versions.firstOrNull { ver ->
        ver.mediaSourceId == recMsId ||
            (recReleaseId != null && ver.releaseId == recReleaseId)
    }
    val label = matchedVersion?.label?.takeIf { it.isNotBlank() }
        ?: availableVersions.firstOrNull { it.id == recMsId }?.name?.takeIf { it.isNotBlank() }

    return recMsId to label
}
