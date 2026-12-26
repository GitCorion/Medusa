package tv.medusa.app.ui.screens.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import tv.medusa.app.data.remote.jellyfin.JellyfinItemDto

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

    @Test
    fun `collectMediaSegmentCandidateIds incluye versiones hermanas GUID y descarta no GUID`() {
        val candidates = collectMediaSegmentCandidateIds(
            primaryItemId = "cacf737c73acda9fc120aeeea9072a7d",
            mediaSourceId = "CACF737C-73AC-DA9F-C120-AEEEA9072A7D",
            availableMediaSourceIds = listOf(
                "cacf737c73acda9fc120aeeea9072a7d",
                "fc8fa3b86f46276b0b56e2ccf6abc0a5",
                "release-42",
                "20adfac798258bfc6c788c7b144534c3"
            )
        )

        assertEquals(
            listOf(
                "cacf737c73acda9fc120aeeea9072a7d",
                "fc8fa3b86f46276b0b56e2ccf6abc0a5",
                "20adfac798258bfc6c788c7b144534c3"
            ),
            candidates
        )
    }

    @Test
    fun `selectNextEpisodeCandidate ignora version fusionada repetida y cae al episodio siguiente`() {
        val ep3Primary = JellyfinItemDto(
            id = "fc8fa3b86f46276b0b56e2ccf6abc0a5",
            name = "El baño inaugural",
            parentIndexNumber = 1,
            indexNumber = 3
        )
        val ep3AltIdSameSeasonEp = JellyfinItemDto(
            id = "2a4a380cfbd272e4a84a6709ad181728",
            name = "El baño inaugural",
            parentIndexNumber = 1,
            indexNumber = 3
        )
        val ep4 = JellyfinItemDto(
            id = "778298b8d3cfbf537c752e6c8cb8c0e8",
            name = "Lectura playera",
            parentIndexNumber = 1,
            indexNumber = 4
        )
        val ep5 = JellyfinItemDto(
            id = "482f12fa743baf6d0e1d4964716948ed",
            name = "Qué esperar de tu viaje",
            parentIndexNumber = 1,
            indexNumber = 5
        )

        val currentIds = collectNormalizedEpisodeVersionIds(
            currentItemId = "cacf737c73acda9fc120aeeea9072a7d",
            availableMediaSourceIds = listOf(
                "cacf737c73acda9fc120aeeea9072a7d",
                "fc8fa3b86f46276b0b56e2ccf6abc0a5"
            )
        )

        // Caso real: NextUp devuelve el ID primario del mismo episodio 3
        val selected = selectNextEpisodeCandidate(
            nextUpItems = listOf(ep3Primary, ep3AltIdSameSeasonEp),
            seriesEpisodes = listOf(ep3Primary, ep4, ep5),
            currentEpisodeIds = currentIds,
            currentSeasonEpisode = 1 to 3
        )
        assertEquals(ep4.id, selected?.id)

        // Último episodio de la serie -> debe devolver null, nunca repetir el mismo
        val noneAfterLast = selectNextEpisodeCandidate(
            nextUpItems = listOf(ep5),
            seriesEpisodes = listOf(ep3Primary, ep4, ep5),
            currentEpisodeIds = setOf(ep5.id),
            currentSeasonEpisode = 1 to 5
        )
        assertNull(noneAfterLast)
    }

    @Test
    fun `isContainerMediaType identifica Series y Season sin incluir Movie ni Episode`() {
        assertTrue(isContainerMediaType("Series"))
        assertTrue(isContainerMediaType("season"))
        assertFalse(isContainerMediaType("Movie"))
        assertFalse(isContainerMediaType("Episode"))
        assertFalse(isContainerMediaType(null))
    }

    @Test
    fun `selectPlayableEpisodeForSeason prioriza NextUp de la temporada y luego progreso o primer no visto`() {
        val ep1 = JellyfinItemDto(
            id = "ep-1",
            name = "Episodio 1",
            parentIndexNumber = 1,
            indexNumber = 1,
            userData = tv.medusa.app.data.remote.jellyfin.JellyfinUserDataDto(played = true)
        )
        val ep2 = JellyfinItemDto(
            id = "ep-2",
            name = "Episodio 2",
            parentIndexNumber = 1,
            indexNumber = 2,
            userData = tv.medusa.app.data.remote.jellyfin.JellyfinUserDataDto(played = false, playbackPositionTicks = 123456L)
        )
        val ep3 = JellyfinItemDto(
            id = "ep-3",
            name = "Episodio 3",
            parentIndexNumber = 1,
            indexNumber = 3,
            userData = tv.medusa.app.data.remote.jellyfin.JellyfinUserDataDto(played = false)
        )
        val otherSeasonNextUp = JellyfinItemDto(
            id = "s2-ep1",
            name = "S2 Episodio 1",
            parentIndexNumber = 2,
            indexNumber = 1
        )

        // 1. Si NextUp apunta a esta temporada, se usa ese
        assertEquals(
            "ep-3",
            selectPlayableEpisodeForSeason(listOf(ep1, ep2, ep3), listOf(ep3), seasonNumber = 1)?.id
        )
        // 2. Si NextUp es de otra temporada, cae al primer episodio a medias de esta temporada
        assertEquals(
            "ep-2",
            selectPlayableEpisodeForSeason(listOf(ep1, ep2, ep3), listOf(otherSeasonNextUp), seasonNumber = 1)?.id
        )
        // 3. Si no hay ninguno a medias, elige el primer no visto
        assertEquals(
            "ep-3",
            selectPlayableEpisodeForSeason(listOf(ep1, ep3), emptyList(), seasonNumber = 1)?.id
        )
        // 4. Si todos están vistos, vuelve al primero para permitir re-ver
        assertEquals(
            "ep-1",
            selectPlayableEpisodeForSeason(listOf(ep1), emptyList(), seasonNumber = 1)?.id
        )
        // 5. Si la temporada no devuelve episodios, cae al NextUp de la serie
        assertEquals(
            "s2-ep1",
            selectPlayableEpisodeForSeason(emptyList(), listOf(otherSeasonNextUp), seasonNumber = 1)?.id
        )
    }

    @Test
    fun `resolvePlaybackInfoTimeoutMs solo acota cuando existen fuentes de respaldo`() {
        assertEquals(PLAYBACK_INFO_FALLBACK_TIMEOUT_MS, resolvePlaybackInfoTimeoutMs(hasFallbackMediaSources = true))
        assertNull(resolvePlaybackInfoTimeoutMs(hasFallbackMediaSources = false))
    }
}
