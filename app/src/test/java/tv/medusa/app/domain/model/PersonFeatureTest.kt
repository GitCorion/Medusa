package tv.medusa.app.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import tv.medusa.app.data.remote.tmdb.TmdbCastDto
import tv.medusa.app.data.remote.tmdb.TmdbCreditsResponse
import tv.medusa.app.data.remote.tmdb.TmdbCrewDto
import tv.medusa.app.data.remote.tmdb.TmdbPersonCombinedCreditsResponse
import tv.medusa.app.data.remote.tmdb.TmdbPersonCreditItemDto
import tv.medusa.app.data.repository.mapTmdbCredits
import tv.medusa.app.data.repository.rankCombinedCredits
import tv.medusa.app.ui.components.extractPersonInitials
import tv.medusa.app.ui.components.sort.CatalogSortOption
import tv.medusa.app.ui.components.sort.FavoriteGridItem
import tv.medusa.app.ui.screens.favorites.FavoriteFilter
import tv.medusa.app.ui.screens.favorites.applyFavoritesFilter

class PersonFeatureTest {

    @Test
    fun buildCanonicalPersonId_prefersTmdbOverJellyfin() {
        assertEquals("tmdb-person-42", buildCanonicalPersonId(42L, "jf-1"))
        assertEquals("jf-person-jf-1", buildCanonicalPersonId(null, "jf-1"))
        assertEquals("", buildCanonicalPersonId(null, null))
    }

    @Test
    fun mapTmdbCredits_placesDirectorsFirstAndDeduplicatesCastByOrder() {
        val credits = TmdbCreditsResponse(
            cast = listOf(
                TmdbCastDto(id = 20, name = "Actor B", character = "Villano", order = 2),
                TmdbCastDto(id = 10, name = "Director Cameo", character = "Cameo", order = 1),
                TmdbCastDto(id = 30, name = "Actor A", character = "Protagonista", order = 0)
            ),
            crew = listOf(
                TmdbCrewDto(id = 10, name = "Director Cameo", job = "Director", department = "Directing"),
                TmdbCrewDto(id = 99, name = "Sound Designer", job = "Sound", department = "Sound")
            )
        )

        val mapped = mapTmdbCredits(credits)
        assertEquals(listOf("tmdb-person-10", "tmdb-person-30", "tmdb-person-20"), mapped.map { it.id })
        assertEquals("Dirección", mapped.first().role)
    }

    @Test
    fun rankCombinedCredits_filtersNonMediaAndDeduplicatesByTypeAwareKey() {
        val response = TmdbPersonCombinedCreditsResponse(
            cast = listOf(
                TmdbPersonCreditItemDto(id = 1, title = "Dune", mediaType = "movie", popularity = 80.0, voteCount = 1000),
                TmdbPersonCreditItemDto(id = 1, name = "Dune Series", mediaType = "tv", popularity = 40.0, voteCount = 100),
                TmdbPersonCreditItemDto(id = 2, name = "Ignored", mediaType = "person", popularity = 999.0)
            ),
            crew = listOf(
                TmdbPersonCreditItemDto(id = 1, title = "Dune", mediaType = "movie", job = "Director", popularity = 80.0)
            )
        )

        val ranked = rankCombinedCredits(response)
        assertEquals(2, ranked.size)
        assertEquals("movie", ranked[0].mediaType)
        assertEquals("tv", ranked[1].mediaType)
    }

    @Test
    fun sortFavorites_mixesMediaAndPeopleByFavoritedAtDescending() {
        val olderMovie = FavoriteGridItem.Media(
            MediaItem(id = "m1", title = "Movie 1", favoritedAtMs = 1_000L, isFavorite = true)
        )
        val newestPerson = FavoriteGridItem.Person(
            PersonSummary(id = "tmdb-person-7", name = "Christopher Nolan", favoritedAtMs = 5_000L, isFavorite = true)
        )
        val middleSeries = FavoriteGridItem.Media(
            MediaItem(id = "s1", title = "Series 1", type = "Series", favoritedAtMs = 3_000L, isFavorite = true)
        )

        val sorted = CatalogSortOption.FAVORITE_ADDED_DESC.sortFavorites(listOf(olderMovie, newestPerson, middleSeries))
        assertEquals(
            listOf("person_tmdb-person-7", "media_s1", "media_m1"),
            sorted.map { it.id }
        )
        assertFalse(CatalogSortOption.YEAR_DESC in CatalogSortOption.favoritesPeopleOptions)
        assertTrue(CatalogSortOption.FAVORITE_ADDED_DESC in CatalogSortOption.favoritesPeopleOptions)
    }

    @Test
    fun applyFavoritesFilter_preservesPeopleOnHideWatchedAndIsolatesPeopleTab() {
        val watchedMovie = FavoriteGridItem.Media(
            MediaItem(id = "m1", title = "Watched", type = "Movie", isPlayed = true, isFavorite = true)
        )
        val unwatchedSeries = FavoriteGridItem.Media(
            MediaItem(id = "s1", title = "Unwatched", type = "Series", isPlayed = false, isFavorite = true)
        )
        val person = FavoriteGridItem.Person(
            PersonSummary(id = "tmdb-person-9", name = "Denis Villeneuve", isFavorite = true)
        )
        val all = listOf(watchedMovie, unwatchedSeries, person)

        val allHideWatched = applyFavoritesFilter(all, FavoriteFilter.ALL, hideWatched = true)
        assertEquals(listOf("media_s1", "person_tmdb-person-9"), allHideWatched.map { it.id })

        val peopleOnly = applyFavoritesFilter(all, FavoriteFilter.PEOPLE, hideWatched = true)
        assertEquals(listOf("person_tmdb-person-9"), peopleOnly.map { it.id })

        val moviesOnly = applyFavoritesFilter(all, FavoriteFilter.MOVIES, hideWatched = false)
        assertEquals(listOf("media_m1"), moviesOnly.map { it.id })
    }

    @Test
    fun extractPersonInitials_formatsSingleAndMultipleWords() {
        assertEquals("CN", extractPersonInitials("Christopher Nolan"))
        assertEquals("ZE", extractPersonInitials("Zendaya"))
        assertEquals("", extractPersonInitials("   "))
    }
}
