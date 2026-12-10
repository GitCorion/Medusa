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

    @Test
    fun `shouldCompleteOnStateEnded ignora EOF prematuros en strm`() {
        assertFalse(
            shouldCompleteOnStateEnded(
                hasEverBeenReady = false,
                playbackEnded = false,
                positionMs = 5_000_000L,
                durationMs = 5_400_000L
            )
        )
        assertFalse(
            shouldCompleteOnStateEnded(
                hasEverBeenReady = true,
                playbackEnded = false,
                positionMs = 15_000L,
                durationMs = 5_400_000L
            )
        )
        assertFalse(
            shouldCompleteOnStateEnded(
                hasEverBeenReady = true,
                playbackEnded = false,
                positionMs = 1_200_000L, // 20 min de 90 min
                durationMs = 5_400_000L
            )
        )
        assertFalse(
            shouldCompleteOnStateEnded(
                hasEverBeenReady = true,
                playbackEnded = false,
                positionMs = 9_500L, // strm con duracion corrupta < 60s
                durationMs = 10_000L
            )
        )
        assertTrue(
            shouldCompleteOnStateEnded(
                hasEverBeenReady = true,
                playbackEnded = false,
                positionMs = 4_900_000L, // > 90%
                durationMs = 5_400_000L
            )
        )
    }

    @Test
    fun `evaluatePlaybackStop no marca visto si duracion es corta, salida rapida o hubo error`() {
        val corruptShortStrm = evaluatePlaybackStop(positionMs = 4_800L, durationMs = 5_000L)
        assertFalse(corruptShortStrm.isCompleted)
        assertTrue(corruptShortStrm.isTooShort)
        assertEquals(0L, corruptShortStrm.finalTicks)

        val quickExit = evaluatePlaybackStop(positionMs = 12_000L, durationMs = 5_400_000L)
        assertFalse(quickExit.isCompleted)
        assertTrue(quickExit.isTooShort)
        assertEquals(0L, quickExit.finalTicks)

        val resumedPartial = evaluatePlaybackStop(positionMs = 1_860_000L, durationMs = 5_400_000L)
        assertFalse(resumedPartial.isCompleted)
        assertFalse(resumedPartial.isTooShort)
        assertEquals(1_860_000L * 10_000L, resumedPartial.finalTicks)

        val erroredNearEnd = evaluatePlaybackStop(
            positionMs = 5_000_000L,
            durationMs = 5_400_000L,
            allowCompletion = false
        )
        assertFalse(erroredNearEnd.isCompleted)
        assertEquals(5_000_000L * 10_000L, erroredNearEnd.finalTicks)

        val genuineEnd = evaluatePlaybackStop(positionMs = 5_000_000L, durationMs = 5_400_000L)
        assertTrue(genuineEnd.isCompleted)
        assertEquals(0L, genuineEnd.finalTicks)
    }

    @Test
    fun `resolvePlayerBufferBudget acota el buffer segun el heap Java maximo`() {
        val mib = 1024L * 1024L
        val low = resolvePlayerBufferBudget(256L * mib)
        val medium = resolvePlayerBufferBudget(384L * mib)
        val high = resolvePlayerBufferBudget(512L * mib)

        assertEquals(24 * 1024 * 1024, low.targetBufferBytes)
        assertEquals(40 * 1024 * 1024, medium.targetBufferBytes)
        assertEquals(64 * 1024 * 1024, high.targetBufferBytes)
        assertTrue(low.backBufferDurationMs <= medium.backBufferDurationMs)
        assertTrue(medium.maxBufferMs <= high.maxBufferMs)
    }
}
