package tv.medusa.app.ui.screens.player

import tv.medusa.app.data.remote.jellyfin.JellyfinItemDto

private const val END_OF_PLAYBACK_WINDOW_MS = 15_000L
private const val MIN_RESUME_FOR_SEEKABLE_GUARD_MS = 10_000L
internal const val MIN_COMPLETABLE_DURATION_MS = 60_000L
internal const val MIN_COMPLETABLE_POSITION_MS = 30_000L
private const val MIN_ERROR_END_DURATION_MS = 15_000L

internal data class PlaybackStopDecision(
    val isCompleted: Boolean,
    val isTooShort: Boolean,
    val finalTicks: Long
)

/**
 * Resuelve la posición de reanudación efectiva tras un error de ExoPlayer.
 * Cuando `setMediaItem` falla durante `prepare()`, `exoPlayer.currentPosition` vuelve a 0;
 * en ese caso se conserva la última posición válida observada para no reiniciar desde 0:00.
 */
internal fun resolveEffectiveErrorPositionMs(
    exoPositionMs: Long,
    lastKnownPositionMs: Long
): Long {
    val safeExo = exoPositionMs.coerceAtLeast(0L)
    if (safeExo > 0L) return safeExo
    return lastKnownPositionMs.coerceAtLeast(0L)
}

/**
 * Determina si un error del reproductor se produjo tras finalizar o al alcanzar el final real
 * del vídeo (EOF/rango/trama final), caso en el que debe cerrarse como fin de reproducción en
 * lugar de reintentar candidatos o transcodificación.
 */
internal fun isErrorAtPlaybackEnd(
    hasEverBeenReady: Boolean,
    playbackEnded: Boolean,
    positionMs: Long,
    durationMs: Long
): Boolean {
    if (playbackEnded) return true
    if (!hasEverBeenReady || durationMs < MIN_ERROR_END_DURATION_MS) return false
    val endThresholdMs = maxOf(
        durationMs - END_OF_PLAYBACK_WINDOW_MS,
        (durationMs * 98L) / 100L
    )
    return positionMs >= endThresholdMs
}

/**
 * Decide si un `Player.STATE_ENDED` corresponde al final real del vídeo y no a un corte/EOF
 * prematuro habitual en streams `.strm`.
 */
internal fun shouldCompleteOnStateEnded(
    hasEverBeenReady: Boolean,
    playbackEnded: Boolean,
    positionMs: Long,
    durationMs: Long
): Boolean {
    if (playbackEnded) return false
    if (!hasEverBeenReady || durationMs < MIN_COMPLETABLE_DURATION_MS) return false
    if (positionMs < MIN_COMPLETABLE_POSITION_MS) return false
    return positionMs >= (durationMs * 90L) / 100L
}

/**
 * Evalúa si al detener la reproducción se debe marcar como visto o conservar la posición actual.
 * Evita marcar como visto un `.strm` si la duración reportada es anómala (< 60 s), si se salió
 * antes de 30 s o si la sesión terminó con error.
 */
internal fun evaluatePlaybackStop(
    positionMs: Long,
    durationMs: Long,
    allowCompletion: Boolean = true
): PlaybackStopDecision {
    val safePos = positionMs.coerceAtLeast(0L)
    val isCompleted = allowCompletion &&
        durationMs >= MIN_COMPLETABLE_DURATION_MS &&
        safePos >= MIN_COMPLETABLE_POSITION_MS &&
        safePos >= (durationMs * 90L) / 100L
    val isTooShort = safePos < MIN_COMPLETABLE_POSITION_MS && !isCompleted
    val finalTicks = if (isCompleted || isTooShort) 0L else safePos * 10_000L
    return PlaybackStopDecision(
        isCompleted = isCompleted,
        isTooShort = isTooShort,
        finalTicks = finalTicks
    )
}

/**
 * Evita caer durante una reproducción ya avanzada a un candidato progresivo de Jellyfin sin
 * `static=true` (remux en vivo sin `Content-Length`), donde `seekTo` es ignorado y ExoPlayer
 * vuelve a empezar desde 0:00.
 */
internal fun shouldSkipUnseekableFallbackCandidate(
    candidateUrl: String,
    resumePositionMs: Long
): Boolean {
    if (resumePositionMs < MIN_RESUME_FOR_SEEKABLE_GUARD_MS) return false
    val lower = candidateUrl.lowercase()
    val isJellyfinVideoStream = lower.contains("/videos/") && lower.contains("/stream")
    if (!isJellyfinVideoStream) return false
    val hasStatic = lower.contains("static=true")
    val isAdaptive = lower.contains(".m3u8") || lower.contains(".mpd")
    val hasStartTicks = lower.contains("starttimeticks=") && !lower.contains("starttimeticks=0")
    return !hasStatic && !isAdaptive && !hasStartTicks
}

internal data class PlayerBufferBudget(
    val minBufferMs: Int,
    val maxBufferMs: Int,
    val bufferForPlaybackMs: Int,
    val bufferForPlaybackAfterRebufferMs: Int,
    val backBufferDurationMs: Int,
    val targetBufferBytes: Int
)

private const val MIB_IN_BYTES = 1024 * 1024

/**
 * Calcula un presupuesto de búfer acotado en bytes y segundos para [DefaultLoadControl]
 * según el límite real de heap Java del dispositivo. Evita que Media3 reserve ~130-140 MiB
 * en `byte[]` de golpe en TV boxes con 384 MiB de heap (`OutOfMemoryError`).
 */
internal fun resolvePlayerBufferBudget(maxJavaHeapBytes: Long): PlayerBufferBudget {
    val heapMb = if (maxJavaHeapBytes > 0L) maxJavaHeapBytes / (1024L * 1024L) else 256L
    return when {
        heapMb <= 256L -> PlayerBufferBudget(
            minBufferMs = 15_000,
            maxBufferMs = 35_000,
            bufferForPlaybackMs = 2_500,
            bufferForPlaybackAfterRebufferMs = 6_000,
            backBufferDurationMs = 8_000,
            targetBufferBytes = 24 * MIB_IN_BYTES
        )
        heapMb <= 448L -> PlayerBufferBudget(
            minBufferMs = 18_000,
            maxBufferMs = 45_000,
            bufferForPlaybackMs = 2_500,
            bufferForPlaybackAfterRebufferMs = 6_000,
            backBufferDurationMs = 10_000,
            targetBufferBytes = 40 * MIB_IN_BYTES
        )
        else -> PlayerBufferBudget(
            minBufferMs = 25_000,
            maxBufferMs = 60_000,
            bufferForPlaybackMs = 2_500,
            bufferForPlaybackAfterRebufferMs = 6_000,
            backBufferDurationMs = 15_000,
            targetBufferBytes = 64 * MIB_IN_BYTES
        )
    }
}

internal fun normalizeJellyfinId(id: String?): String =
    id?.trim()?.replace("-", "")?.lowercase().orEmpty()

private fun isJellyfinItemGuid(id: String?): Boolean {
    val norm = normalizeJellyfinId(id)
    return norm.length == 32 && norm.all { it in '0'..'9' || it in 'a'..'f' }
}

/**
 * Devuelve la lista ordenada de IDs de Jellyfin sobre los que consultar `MediaSegments`
 * para cubrir versiones fusionadas (`Merge Versions`), donde plugins como `TheIntroDB` suelen
 * guardar los segmentos solo en el ID primario del episodio y no en las versiones secundarias.
 */
internal fun collectMediaSegmentCandidateIds(
    primaryItemId: String,
    availableMediaSourceIds: List<String>,
    mediaSourceId: String? = null
): List<String> {
    val seen = linkedSetOf<String>()
    val result = mutableListOf<String>()

    fun addIfNew(rawId: String?) {
        val trimmed = rawId?.trim().orEmpty()
        if (trimmed.isEmpty()) return
        val norm = normalizeJellyfinId(trimmed)
        if (seen.add(norm)) {
            result.add(trimmed)
        }
    }

    addIfNew(primaryItemId)
    if (isJellyfinItemGuid(mediaSourceId)) addIfNew(mediaSourceId)
    for (id in availableMediaSourceIds) {
        if (isJellyfinItemGuid(id)) addIfNew(id)
    }
    return result
}

internal fun collectNormalizedEpisodeVersionIds(
    currentItemId: String,
    availableMediaSourceIds: List<String>,
    mediaSourceId: String? = null
): Set<String> = buildSet {
    normalizeJellyfinId(currentItemId).takeIf { it.isNotEmpty() }?.let(::add)
    normalizeJellyfinId(mediaSourceId).takeIf { it.isNotEmpty() }?.let(::add)
    for (id in availableMediaSourceIds) {
        normalizeJellyfinId(id).takeIf { it.isNotEmpty() }?.let(::add)
    }
}

internal fun isSameEpisodeCandidate(
    candidate: JellyfinItemDto,
    currentEpisodeIds: Set<String>,
    currentSeasonEpisode: Pair<Int, Int>?
): Boolean {
    val candidateNormId = normalizeJellyfinId(candidate.id)
    if (candidateNormId.isNotEmpty() && candidateNormId in currentEpisodeIds) {
        return true
    }
    if (currentSeasonEpisode != null &&
        candidate.parentIndexNumber != null &&
        candidate.indexNumber != null &&
        candidate.parentIndexNumber == currentSeasonEpisode.first &&
        candidate.indexNumber == currentSeasonEpisode.second
    ) {
        return true
    }
    return false
}

/**
 * Selecciona el siguiente episodio real evitando cualquier versión fusionada o repetición del
 * episodio en curso (incluso si Jellyfin aún no ha procesado `markPlayed`).
 */
internal fun selectNextEpisodeCandidate(
    nextUpItems: List<JellyfinItemDto>,
    seriesEpisodes: List<JellyfinItemDto> = emptyList(),
    currentEpisodeIds: Set<String>,
    currentSeasonEpisode: Pair<Int, Int>?
): JellyfinItemDto? {
    val fromNextUp = nextUpItems.firstOrNull { candidate ->
        !isSameEpisodeCandidate(candidate, currentEpisodeIds, currentSeasonEpisode)
    }
    if (fromNextUp != null) return fromNextUp

    if (seriesEpisodes.isEmpty()) return null

    if (currentSeasonEpisode != null) {
        val (curSeason, curEp) = currentSeasonEpisode
        val afterCurrent = seriesEpisodes
            .filter { ep ->
                val s = ep.parentIndexNumber
                val e = ep.indexNumber
                s != null && e != null &&
                    (s > 0 || curSeason == 0) &&
                    !isSameEpisodeCandidate(ep, currentEpisodeIds, currentSeasonEpisode) &&
                    (s > curSeason || (s == curSeason && e > curEp))
            }
            .minWithOrNull(
                compareBy<JellyfinItemDto>(
                    { it.parentIndexNumber ?: Int.MAX_VALUE },
                    { it.indexNumber ?: Int.MAX_VALUE }
                )
            )
        if (afterCurrent != null) return afterCurrent
    }

    val currentIdx = seriesEpisodes.indexOfLast { ep ->
        isSameEpisodeCandidate(ep, currentEpisodeIds, currentSeasonEpisode)
    }
    if (currentIdx >= 0) {
        return seriesEpisodes
            .drop(currentIdx + 1)
            .firstOrNull { !isSameEpisodeCandidate(it, currentEpisodeIds, currentSeasonEpisode) }
    }
    return null
}

/**
 * Devuelve `true` para tipos contenedores de Jellyfin (`Series`, `Season`) que no tienen
 * `MediaSources` propios y deben resolverse a un episodio concreto antes de llamar a PlaybackInfo.
 */
internal fun isContainerMediaType(type: String?): Boolean =
    type.equals("Series", ignoreCase = true) || type.equals("Season", ignoreCase = true)

/**
 * Elige el mejor episodio reproducible al pulsar reproducir sobre una `Season`:
 * 1. Si `NextUp` de la serie apunta a un episodio de esta temporada, se usa ese.
 * 2. Si no, el primer episodio a medias (`playbackPositionTicks > 0` y no visto).
 * 3. Si no, el primer episodio no visto de la temporada.
 * 4. Si todos están vistos, el primero de la temporada para permitir volver a verla.
 */
internal fun selectPlayableEpisodeForSeason(
    seasonEpisodes: List<JellyfinItemDto>,
    nextUpItems: List<JellyfinItemDto> = emptyList(),
    seasonNumber: Int? = null
): JellyfinItemDto? {
    val seasonEpisodeIds = seasonEpisodes
        .map { normalizeJellyfinId(it.id) }
        .filter { it.isNotEmpty() }
        .toSet()

    val nextUpInSeason = nextUpItems.firstOrNull { candidate ->
        val normId = normalizeJellyfinId(candidate.id)
        (normId.isNotEmpty() && normId in seasonEpisodeIds) ||
            (seasonNumber != null && candidate.parentIndexNumber == seasonNumber)
    }
    if (nextUpInSeason != null) return nextUpInSeason

    if (seasonEpisodes.isEmpty()) {
        return nextUpItems.firstOrNull()
    }

    val sortedEpisodes = seasonEpisodes.sortedWith(
        compareBy<JellyfinItemDto>(
            { it.indexNumber ?: Int.MAX_VALUE },
            { it.id }
        )
    )
    return sortedEpisodes.firstOrNull {
        it.userData?.isPlayed != true && (it.userData?.playbackPositionTicks ?: 0L) > 0L
    } ?: sortedEpisodes.firstOrNull {
        it.userData?.isPlayed != true
    } ?: sortedEpisodes.firstOrNull()
}

internal const val PLAYBACK_INFO_FALLBACK_TIMEOUT_MS = 12_000L
internal const val MEDUSA_CAPABILITIES_TIMEOUT_MS = 8_000L

/**
 * Solo aplica un timeout corto a `PlaybackInfo` cuando ya existen `mediaSources` de respaldo en
 * `itemDto` (evita quedarse 120 s esperando a `ffprobe` sin riesgo de fallar la reproducción).
 */
internal fun resolvePlaybackInfoTimeoutMs(hasFallbackMediaSources: Boolean): Long? =
    if (hasFallbackMediaSources) PLAYBACK_INFO_FALLBACK_TIMEOUT_MS else null
