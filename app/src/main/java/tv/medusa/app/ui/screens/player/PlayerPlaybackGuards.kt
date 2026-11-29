package tv.medusa.app.ui.screens.player

private const val END_OF_PLAYBACK_WINDOW_MS = 15_000L
private const val MIN_RESUME_FOR_SEEKABLE_GUARD_MS = 10_000L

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
    if (!hasEverBeenReady || durationMs <= 0L) return false
    val endThresholdMs = maxOf(
        durationMs - END_OF_PLAYBACK_WINDOW_MS,
        (durationMs * 98L) / 100L
    )
    return positionMs >= endThresholdMs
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
