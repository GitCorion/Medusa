package tv.medusa.app.data.remote.jellyfin

/**
 * Resolución pura de la versión que debe prepararse. Se mantiene separada del ViewModel para
 * poder verificar en tests JVM la precedencia de las fuentes sin Android ni red.
 */
data class MedusaVersionResolution(
    val releaseId: Long?,
    val mediaSourceId: String?,
    val source: String
)

object MedusaVersionNegotiation {

    const val SOURCE_MAPPING = "media_source_versions"
    const val SOURCE_PATH = "path"
    const val SOURCE_STATUS = "status"
    const val SOURCE_SELECTION = "selection"
    const val SOURCE_RECOMMENDED_MEDIA_SOURCE = "recommended_media_source"
    const val SOURCE_RECOMMENDED_RELEASE = "recommended_release"
    const val SOURCE_NONE = "none"

    /**
     * Extrae `?release=...` de un path sin depender de `android.net.Uri`, de modo que la
     * precedencia se pueda testear en JVM. El path puede haber sido reescrito a un fichero
     * local por el plugin; en ese caso devuelve null y debe usarse `media_source_versions`.
     */
    fun releaseFromPath(path: String?): Long? {
        if (path.isNullOrBlank()) return null
        return runCatching {
            path.substringAfter('?', "")
                .substringBefore('#')
                .split('&')
                .firstOrNull { it.substringBefore('=').equals("release", ignoreCase = true) }
                ?.substringAfter('=')
                ?.toLongOrNull()
        }.getOrNull()
    }

    /** Traducción MediaSource -> release entregada por el plugin en `/Medusa/Status`. */
    fun mappedReleaseId(status: MedusaStatusDto?, mediaSourceId: String?): Long? {
        if (mediaSourceId.isNullOrBlank()) return null
        return status?.mediaSourceVersions?.firstOrNull { it.mediaSourceId == mediaSourceId }?.releaseId
    }

    fun mediaSourceIdForRelease(
        status: MedusaStatusDto?,
        releaseId: Long?,
        availableVersions: List<JellyfinMediaSourceDto> = emptyList()
    ): String? {
        if (releaseId == null) return null
        status?.mediaSourceVersions?.firstOrNull { it.releaseId == releaseId }?.mediaSourceId?.let { return it }
        return availableVersions.firstOrNull { releaseFromPath(it.path) == releaseId }?.id?.takeIf { it.isNotBlank() }
    }

    /**
     * Elección manual del usuario (overlay o detalle). La precedencia es:
     * `media_source_versions` -> `Path?release=` -> estado activo. Nunca se consulta la
     * recomendación del dispositivo: la elección manual siempre gana.
     */
    fun resolveForManualSelection(
        status: MedusaStatusDto?,
        mediaSourceId: String?,
        mediaSourcePath: String? = null
    ): MedusaVersionResolution {
        if (mediaSourceId.isNullOrBlank()) return resolveRecommendation(status)
        mappedReleaseId(status, mediaSourceId)?.let {
            return MedusaVersionResolution(it, mediaSourceId, SOURCE_MAPPING)
        }
        releaseFromPath(mediaSourcePath)?.let {
            return MedusaVersionResolution(it, mediaSourceId, SOURCE_PATH)
        }
        status?.releaseId?.let {
            return MedusaVersionResolution(it, mediaSourceId, SOURCE_STATUS)
        }
        status?.status?.releaseId?.let {
            return MedusaVersionResolution(it, mediaSourceId, SOURCE_STATUS)
        }
        return MedusaVersionResolution(null, mediaSourceId, SOURCE_NONE)
    }

    /**
     * Sin elección manual: `selection.matched_release_id` -> `recommended_media_source_id`
     * (con su mapping/path) -> `recommended_release_id` -> estado activo.
     */
    fun resolveRecommendation(
        status: MedusaStatusDto?,
        availableVersions: List<JellyfinMediaSourceDto> = emptyList()
    ): MedusaVersionResolution {
        status?.selection?.matchedReleaseId?.let { matched ->
            return MedusaVersionResolution(
                releaseId = matched,
                mediaSourceId = mediaSourceIdForRelease(status, matched, availableVersions),
                source = SOURCE_SELECTION
            )
        }
        val recommendedMsId = status?.recommendedMediaSourceId?.takeIf { it.isNotBlank() }
        if (recommendedMsId != null) {
            mappedReleaseId(status, recommendedMsId)?.let {
                return MedusaVersionResolution(it, recommendedMsId, SOURCE_MAPPING)
            }
            val path = availableVersions.firstOrNull { it.id == recommendedMsId }?.path
            releaseFromPath(path)?.let {
                return MedusaVersionResolution(it, recommendedMsId, SOURCE_PATH)
            }
            return MedusaVersionResolution(null, recommendedMsId, SOURCE_RECOMMENDED_MEDIA_SOURCE)
        }
        status?.recommendedReleaseId?.let { releaseId ->
            return MedusaVersionResolution(
                releaseId = releaseId,
                mediaSourceId = mediaSourceIdForRelease(status, releaseId, availableVersions),
                source = SOURCE_RECOMMENDED_RELEASE
            )
        }
        status?.releaseId?.let {
            return MedusaVersionResolution(it, null, SOURCE_STATUS)
        }
        status?.status?.releaseId?.let {
            return MedusaVersionResolution(it, null, SOURCE_STATUS)
        }
        return MedusaVersionResolution(null, null, SOURCE_NONE)
    }

    /** Indica si el estado recibido corresponde ya a la versión elegida por el usuario. */
    fun statusMatchesManualSelection(
        status: MedusaStatusDto?,
        mediaSourceId: String?,
        releaseId: Long?,
        availableVersions: List<JellyfinMediaSourceDto> = emptyList()
    ): Boolean {
        if (status == null || releaseId == null) return false
        if (mappedReleaseId(status, mediaSourceId) == releaseId) return true
        val path = availableVersions.firstOrNull { it.id == mediaSourceId }?.path
        if (releaseFromPath(path) == releaseId) return true
        return status.releaseId == releaseId || status.status?.releaseId == releaseId
    }
}
