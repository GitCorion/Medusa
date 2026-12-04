package tv.medusa.app.ui.screens.detail

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import tv.medusa.app.data.local.db.JellyfinMediaEntity
import tv.medusa.app.domain.model.EpisodeItem
import tv.medusa.app.domain.model.SeasonItem

class SeriesDetailStateHelperTest {

    private fun sampleState(): DetailUiState.Success {
        val ep1 = EpisodeItem(id = "ep-1", name = "Piloto", episodeNumber = 1, seasonNumber = 1, isPlayed = true)
        val ep2 = EpisodeItem(id = "ep-2", name = "Segundo", episodeNumber = 2, seasonNumber = 1, isPlayed = false, playbackPositionTicks = 500_000L)
        val ep3 = EpisodeItem(id = "ep-3", name = "Tercero", episodeNumber = 3, seasonNumber = 1, isPlayed = false)
        val season1 = SeasonItem(id = "s-1", name = "Temporada 1", seasonNumber = 1, episodeCount = 3, unplayedEpisodeCount = 2, isPlayed = false)
        val season2 = SeasonItem(id = "s-2", name = "Temporada 2", seasonNumber = 2, episodeCount = 3, unplayedEpisodeCount = 3, isPlayed = false)
        val series = JellyfinMediaEntity(
            id = "series-1",
            title = "Serie Demo",
            type = "Series",
            totalItemCount = 6,
            unplayedItemCount = 5,
            isPlayed = false
        )
        return DetailUiState.Success(
            entity = series,
            posterUrl = null,
            backdropUrl = null,
            seasons = listOf(season1, season2),
            episodes = listOf(ep1, ep2, ep3),
            selectedSeasonId = "s-1",
            nextUpEpisode = ep2,
            playedEpisodes = 1,
            isPlayed = false
        )
    }

    @Test
    fun `marcar episodio visto actualiza lista de episodios, temporada y contadores de serie`() {
        val state = sampleState()
        val ep2 = state.episodes[1]

        val updated = SeriesDetailStateHelper.applyEpisodePlayed(state, ep2, makePlayed = true)

        assertTrue(updated.episodes[1].isPlayed)
        assertEquals(0L, updated.episodes[1].playbackPositionTicks)
        assertEquals(2, updated.playedEpisodes)
        assertEquals(4, updated.entity.unplayedItemCount)
        assertEquals(1, updated.seasons[0].unplayedEpisodeCount)
        assertFalse(updated.seasons[0].isPlayed)
        assertEquals("ep-3", updated.nextUpEpisode?.id)
    }

    @Test
    fun `marcar temporada vista completa todos los episodios visibles y actualiza progreso`() {
        val state = sampleState()

        val updated = SeriesDetailStateHelper.applySeasonPlayed(state, "s-1", makePlayed = true)

        assertTrue(updated.seasons[0].isPlayed)
        assertEquals(0, updated.seasons[0].unplayedEpisodeCount)
        assertTrue(updated.episodes.all { it.isPlayed && it.playbackPositionTicks == 0L })
        assertEquals(3, updated.playedEpisodes)
        assertEquals(3, updated.entity.unplayedItemCount)
        assertFalse(updated.isPlayed)
    }

    @Test
    fun `desmarcar temporada vista restaura episodios no vistos`() {
        val state = SeriesDetailStateHelper.applySeasonPlayed(sampleState(), "s-1", makePlayed = true)
        val reverted = SeriesDetailStateHelper.applySeasonPlayed(state, "s-1", makePlayed = false)

        assertFalse(reverted.seasons[0].isPlayed)
        assertEquals(3, reverted.seasons[0].unplayedEpisodeCount)
        assertTrue(reverted.episodes.none { it.isPlayed })
        assertEquals(0, reverted.playedEpisodes)
        assertEquals(6, reverted.entity.unplayedItemCount)
        assertEquals("ep-1", reverted.nextUpEpisode?.id)
    }

    @Test
    fun `marcar serie vista actualiza todas las temporadas y episodios`() {
        val state = sampleState()

        val updated = SeriesDetailStateHelper.applySeriesPlayed(state, makePlayed = true)

        assertTrue(updated.isPlayed)
        assertTrue(updated.seasons.all { it.isPlayed })
        assertTrue(updated.episodes.all { it.isPlayed })
        assertEquals(6, updated.playedEpisodes)
        assertEquals(0, updated.entity.unplayedItemCount)
        assertNull(updated.nextUpEpisode)
    }
}
