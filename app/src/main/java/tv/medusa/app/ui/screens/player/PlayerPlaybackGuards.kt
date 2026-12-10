package tv.medusa.app.ui.screens.player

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
