package tv.medusa.app.ui.screens.detail

import tv.medusa.app.domain.model.EpisodeItem
import tv.medusa.app.domain.model.SeasonItem

/**
 * Funciones puras para mantener sincronizado el estado optimista entre Serie, Temporada
 * y Episodios al marcar o desmarcar vistos en la pantalla de detalle.
 */
internal object SeriesDetailStateHelper {

    fun syncSeasonCountsFromEpisodes(
        seasons: List<SeasonItem>,
        seasonId: String?,
        episodes: List<EpisodeItem>
    ): List<SeasonItem> {
        if (seasonId.isNullOrBlank() || episodes.isEmpty()) return seasons
        val season = seasons.firstOrNull { it.id == seasonId } ?: return seasons
        val firstEpisodeSeasonNum = episodes.first().seasonNumber
        if (season.seasonNumber != firstEpisodeSeasonNum) return seasons

        val total = episodes.size
        val unplayed = episodes.count { !it.isPlayed }
        return seasons.map { current ->
            if (current.id == seasonId) {
                current.copy(
                    episodeCount = total,
                    unplayedEpisodeCount = unplayed,
                    isPlayed = total > 0 && unplayed == 0
                )
            } else current
        }
    }

    fun applySeriesPlayed(
        state: DetailUiState.Success,
        makePlayed: Boolean
    ): DetailUiState.Success {
        val totalEpisodes = state.entity.totalItemCount
            ?: state.seasons.sumOf { it.episodeCount }.takeIf { it > 0 }
        val updatedSeasons = state.seasons.map { season ->
            season.copy(
                isPlayed = makePlayed && season.episodeCount > 0 || makePlayed,
                unplayedEpisodeCount = if (makePlayed) 0 else season.episodeCount.takeIf { it > 0 }
            )
        }
        val updatedEpisodes = state.episodes.map { ep ->
            ep.copy(isPlayed = makePlayed, playbackPositionTicks = 0L)
        }
        val updatedEntity = state.entity.copy(
            isPlayed = makePlayed,
            playbackPositionTicks = 0L,
            unplayedItemCount = if (makePlayed) 0 else totalEpisodes
        )
        return state.copy(
            entity = updatedEntity,
            isPlayed = makePlayed,
            playedEpisodes = if (makePlayed) totalEpisodes else 0,
            seasons = updatedSeasons,
            episodes = updatedEpisodes,
            nextUpEpisode = if (makePlayed) null else updatedEpisodes.firstOrNull()
        )
    }

    fun applySeasonPlayed(
        state: DetailUiState.Success,
        seasonId: String,
        makePlayed: Boolean
    ): DetailUiState.Success {
        val targetSeason = state.seasons.firstOrNull { it.id == seasonId } ?: return state
        val isShowingTargetSeason = state.selectedSeasonId == seasonId

        val targetTotal = if (isShowingTargetSeason && state.episodes.isNotEmpty()) {
            state.episodes.size
        } else {
            targetSeason.episodeCount
        }
        val previousPlayedInSeason = if (isShowingTargetSeason && state.episodes.isNotEmpty()) {
            state.episodes.count { it.isPlayed }
        } else {
            targetSeason.playedEpisodeCount
        }
        val newPlayedInSeason = if (makePlayed) targetTotal else 0
        val deltaPlayed = newPlayedInSeason - previousPlayedInSeason

        val updatedSeasons = state.seasons.map { season ->
            if (season.id == seasonId) {
                season.copy(
                    episodeCount = targetTotal,
                    isPlayed = makePlayed,
                    unplayedEpisodeCount = if (makePlayed) 0 else targetTotal
                )
            } else season
        }

        val updatedEpisodes = if (isShowingTargetSeason) {
            state.episodes.map { ep ->
                ep.copy(isPlayed = makePlayed, playbackPositionTicks = 0L)
            }
        } else state.episodes

        val knownTotalSeries = state.entity.totalItemCount
            ?: updatedSeasons.sumOf { it.episodeCount }.takeIf { it > 0 }
        val newPlayedSeries = state.playedEpisodes?.let { currentPlayed ->
            val maxBound = knownTotalSeries ?: Int.MAX_VALUE
            (currentPlayed + deltaPlayed).coerceIn(0, maxBound)
        }
        val newUnplayedSeries = if (knownTotalSeries != null && newPlayedSeries != null) {
            (knownTotalSeries - newPlayedSeries).coerceAtLeast(0)
        } else null
        val isSeriesFinished = if (knownTotalSeries != null && knownTotalSeries > 0 && newUnplayedSeries != null) {
            newUnplayedSeries == 0
        } else {
            updatedSeasons.isNotEmpty() && updatedSeasons.all { it.isPlayed }
        }

        val updatedEntity = state.entity.copy(
            totalItemCount = knownTotalSeries ?: state.entity.totalItemCount,
            unplayedItemCount = newUnplayedSeries ?: state.entity.unplayedItemCount,
            isPlayed = isSeriesFinished
        )

        val updatedNextUp = when {
            isSeriesFinished -> null
            isShowingTargetSeason && makePlayed -> null
            isShowingTargetSeason && !makePlayed -> updatedEpisodes.firstOrNull()
            else -> state.nextUpEpisode
        }

        return state.copy(
            entity = updatedEntity,
            isPlayed = isSeriesFinished,
            playedEpisodes = newPlayedSeries ?: state.playedEpisodes,
            seasons = updatedSeasons,
            episodes = updatedEpisodes,
            nextUpEpisode = updatedNextUp
        )
    }

    fun applyEpisodePlayed(
        state: DetailUiState.Success,
        episode: EpisodeItem,
        makePlayed: Boolean
    ): DetailUiState.Success {
        val updatedEpisodes = state.episodes.map { ep ->
            if (ep.id == episode.id) ep.copy(isPlayed = makePlayed, playbackPositionTicks = 0L)
            else ep
        }
        val updatedSeasons = syncSeasonCountsFromEpisodes(
            seasons = state.seasons,
            seasonId = state.selectedSeasonId,
            episodes = updatedEpisodes
        )

        val delta = when {
            makePlayed && !episode.isPlayed -> 1
            !makePlayed && episode.isPlayed -> -1
            else -> 0
        }
        val knownTotalSeries = state.entity.totalItemCount
            ?: updatedSeasons.sumOf { it.episodeCount }.takeIf { it > 0 }
        val newPlayedSeries = state.playedEpisodes?.let { currentPlayed ->
            val maxBound = knownTotalSeries ?: Int.MAX_VALUE
            (currentPlayed + delta).coerceIn(0, maxBound)
        }
        val newUnplayedSeries = if (knownTotalSeries != null && newPlayedSeries != null) {
            (knownTotalSeries - newPlayedSeries).coerceAtLeast(0)
        } else null
        val isSeriesFinished = if (knownTotalSeries != null && knownTotalSeries > 0 && newUnplayedSeries != null) {
            newUnplayedSeries == 0
        } else {
            updatedSeasons.isNotEmpty() && updatedSeasons.all { it.isPlayed }
        }

        val updatedEntity = state.entity.copy(
            totalItemCount = knownTotalSeries ?: state.entity.totalItemCount,
            unplayedItemCount = newUnplayedSeries ?: state.entity.unplayedItemCount,
            isPlayed = isSeriesFinished
        )

        val updatedNextUp = when {
            isSeriesFinished -> null
            state.nextUpEpisode?.id == episode.id && makePlayed ->
                updatedEpisodes.firstOrNull { !it.isPlayed }
            !makePlayed ->
                updatedEpisodes.firstOrNull { !it.isPlayed }
            else -> state.nextUpEpisode
        }

        return state.copy(
            entity = updatedEntity,
            isPlayed = isSeriesFinished,
            playedEpisodes = newPlayedSeries ?: state.playedEpisodes,
            seasons = updatedSeasons,
            episodes = updatedEpisodes,
            nextUpEpisode = updatedNextUp
        )
    }

    fun applyEpisodeProgressCleared(
        state: DetailUiState.Success,
        episode: EpisodeItem
    ): DetailUiState.Success {
        val updatedEpisodes = state.episodes.map { ep ->
            if (ep.id == episode.id) ep.copy(isPlayed = false, playbackPositionTicks = 0L)
            else ep
        }
        val updatedSeasons = syncSeasonCountsFromEpisodes(
            seasons = state.seasons,
            seasonId = state.selectedSeasonId,
            episodes = updatedEpisodes
        )
        val delta = if (episode.isPlayed) -1 else 0
        val knownTotalSeries = state.entity.totalItemCount
        val newPlayedSeries = state.playedEpisodes?.let { current ->
            (current + delta).coerceAtLeast(0)
        }
        val newUnplayedSeries = if (knownTotalSeries != null && newPlayedSeries != null) {
            (knownTotalSeries - newPlayedSeries).coerceAtLeast(0)
        } else null
        val updatedEntity = state.entity.copy(
            unplayedItemCount = newUnplayedSeries ?: state.entity.unplayedItemCount,
            isPlayed = false
        )
        val updatedNextUp = if (state.nextUpEpisode?.id == episode.id) {
            state.nextUpEpisode.copy(isPlayed = false, playbackPositionTicks = 0L)
        } else state.nextUpEpisode

        return state.copy(
            entity = updatedEntity,
            isPlayed = false,
            playedEpisodes = newPlayedSeries ?: state.playedEpisodes,
            seasons = updatedSeasons,
            episodes = updatedEpisodes,
            nextUpEpisode = updatedNextUp
        )
    }
}
