package tv.medusa.app.ui.screens.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerPlaybackGuardsTest {

    @Test
    fun `resolveEffectiveErrorPositionMs conserva la ultima posicion valida cuando ExoPlayer se reinicia a cero`() {
        assertEquals(5_390_000L, resolveEffectiveErrorPositionMs(exoPositionMs = 0L, lastKnownPositionMs = 5_390_000L))
        assertEquals(5_390_000L, resolveEffectiveErrorPositionMs(exoPositionMs = -100L, lastKnownPositionMs = 5_390_000L))
        assertEquals(1_234_000L, resolveEffectiveErrorPositionMs(exoPositionMs = 1_234_000L, lastKnownPositionMs = 1_200_000L))
    }

    @Test
    fun `isErrorAtPlaybackEnd devuelve true si playbackEnded ya es true`() {
        assertTrue(
            isErrorAtPlaybackEnd(
                hasEverBeenReady = false,
                playbackEnded = true,
                positionMs = 0L,
                durationMs = 0L
            )
        )
    }

    @Test
    fun `isErrorAtPlaybackEnd no marca fin si nunca llego a STATE_READY`() {
        assertFalse(
            isErrorAtPlaybackEnd(
                hasEverBeenReady = false,
                playbackEnded = false,
                positionMs = 5_399_000L,
                durationMs = 5_400_000L
            )
        )
    }

    @Test
    fun `isErrorAtPlaybackEnd detecta errores en los ultimos segundos de pelicula o capitulo`() {
        val movieDur = 5_400_000L // 90 min
        assertTrue(
            isErrorAtPlaybackEnd(
                hasEverBeenReady = true,
                playbackEnded = false,
                positionMs = 5_388_000L, // 12 s antes del final
                durationMs = movieDur
            )
        )
        assertFalse(
            isErrorAtPlaybackEnd(
                hasEverBeenReady = true,
                playbackEnded = false,
                positionMs = 5_300_000L, // 100 s antes del final
                durationMs = movieDur
            )
        )

        val shortClipDur = 30_000L
        assertTrue(
            isErrorAtPlaybackEnd(
                hasEverBeenReady = true,
                playbackEnded = false,
                positionMs = 29_500L,
                durationMs = shortClipDur
            )
        )
        assertFalse(
            isErrorAtPlaybackEnd(
                hasEverBeenReady = true,
                playbackEnded = false,
                positionMs = 25_000L,
                durationMs = shortClipDur
            )
        )
    }

    @Test
    fun `shouldSkipUnseekableFallbackCandidate salta remux sin static a mitad de reproduccion`() {
        assertTrue(
            shouldSkipUnseekableFallbackCandidate(
                candidateUrl = "http://jellyfin:8096/Videos/123/stream.mkv?MediaSourceId=ms1&api_key=tok",
                resumePositionMs = 1_800_000L
            )
        )
        assertTrue(
            shouldSkipUnseekableFallbackCandidate(
                candidateUrl = "http://jellyfin:8096/Videos/123/stream?MediaSourceId=ms1&api_key=tok",
                resumePositionMs = 15_000L
            )
        )
    }

    @Test
    fun `shouldSkipUnseekableFallbackCandidate permite static HLS o arranque desde el principio`() {
        assertFalse(
            shouldSkipUnseekableFallbackCandidate(
                candidateUrl = "http://jellyfin:8096/Videos/123/stream.mkv?static=true&MediaSourceId=ms1",
                resumePositionMs = 1_800_000L
            )
        )
        assertFalse(
            shouldSkipUnseekableFallbackCandidate(
                candidateUrl = "http://jellyfin:8096/Videos/123/master.m3u8?MediaSourceId=ms1",
                resumePositionMs = 1_800_000L
            )
        )
        assertFalse(
            shouldSkipUnseekableFallbackCandidate(
                candidateUrl = "http://jellyfin:8096/Videos/123/stream.mkv?MediaSourceId=ms1&StartTimeTicks=18000000000",
                resumePositionMs = 1_800_000L
            )
        )
        assertFalse(
            shouldSkipUnseekableFallbackCandidate(
                candidateUrl = "http://jellyfin:8096/Videos/123/stream.mkv?MediaSourceId=ms1",
                resumePositionMs = 0L
            )
        )
    }
}
