package tv.medusa.app.ui.components

import org.junit.Assert.assertEquals
import org.junit.Test
import tv.medusa.app.data.remote.jellyfin.JellyfinItemDto
import tv.medusa.app.data.remote.jellyfin.JellyfinMediaSourceDto
import tv.medusa.app.data.remote.jellyfin.JellyfinUserDataDto
import tv.medusa.app.data.repository.toEntity
import tv.medusa.app.domain.model.MediaItem
import tv.medusa.app.domain.model.MediaItemSnapshotCodec

class ContinueWatchingProgressTest {

    @Test
    fun `barra de progreso usa el porcentaje real cuando existe runTimeTicks`() {
        val quarter = MediaItem(
            id = "m1",
            title = "Peli",
            playbackPositionTicks = 15_000_000_000L,
            runTimeTicks = 60_000_000_000L
        )
        assertEquals(0.25f, computeContinueWatchingProgressFraction(quarter), 0.001f)

        val threeQuarters = quarter.copy(playbackPositionTicks = 45_000_000_000L)
        assertEquals(0.75f, computeContinueWatchingProgressFraction(threeQuarters), 0.001f)

        val tiny = quarter.copy(playbackPositionTicks = 100_000_000L)
        assertEquals(0.02f, computeContinueWatchingProgressFraction(tiny), 0.001f)
    }

    @Test
    fun `barra de progreso oculta barra en NextUp sin empezar y usa respaldo si falta duracion`() {
        val unstartedNextUp = MediaItem(
            id = "ep2",
            title = "Serie (T1:E2)",
            type = "Episode",
            playbackPositionTicks = 0L,
            runTimeTicks = 30_000_000_000L
        )
        assertEquals(0f, computeContinueWatchingProgressFraction(unstartedNextUp), 0.001f)

        val unknownRuntimePaused = MediaItem(
            id = "strm1",
            title = "Stream",
            playbackPositionTicks = 9_000_000_000L,
            runTimeTicks = null
        )
        assertEquals(0.45f, computeContinueWatchingProgressFraction(unknownRuntimePaused), 0.001f)
    }

    @Test
    fun `snapshot codec conserva runTimeTicks`() {
        val item = MediaItem(
            id = "m1",
            title = "Peli",
            playbackPositionTicks = 12_000_000_000L,
            runTimeTicks = 48_000_000_000L
        )
        val decoded = MediaItemSnapshotCodec.decode(MediaItemSnapshotCodec.encode(listOf(item)))
        assertEquals(1, decoded.size)
        assertEquals(48_000_000_000L, decoded[0].runTimeTicks)
    }

    @Test
    fun `toEntity infiere runTimeTicks desde RunTimeTicks, MediaSources o PlayedPercentage`() {
        val direct = JellyfinItemDto(
            id = "1",
            type = "Movie",
            runTimeTicks = 72_000_000_000L,
            userData = JellyfinUserDataDto(playbackPositionTicks = 18_000_000_000L)
        ).toEntity()
        assertEquals(72_000_000_000L, direct.runTimeTicks)

        val fromSource = JellyfinItemDto(
            id = "2",
            type = "Episode",
            mediaSources = listOf(JellyfinMediaSourceDto(id = "ms1", runTimeTicks = 27_000_000_000L)),
            userData = JellyfinUserDataDto(playbackPositionTicks = 9_000_000_000L)
        ).toEntity()
        assertEquals(27_000_000_000L, fromSource.runTimeTicks)

        val fromPct = JellyfinItemDto(
            id = "3",
            type = "Movie",
            userData = JellyfinUserDataDto(
                playbackPositionTicks = 10_000_000_000L,
                playedPercentage = 20.0
            )
        ).toEntity()
        assertEquals(50_000_000_000L, fromPct.runTimeTicks)
    }
}
