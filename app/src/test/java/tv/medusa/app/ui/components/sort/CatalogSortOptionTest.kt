package tv.medusa.app.ui.components.sort

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import tv.medusa.app.domain.model.MediaItem

class CatalogSortOptionTest {

    private val itemA = MediaItem(id = "1", title = "Avatar", year = 2009, rating = 7.9f)
    private val itemB = MediaItem(id = "2", title = "batman", year = 2022, rating = 8.2f)
    private val itemC = MediaItem(id = "3", title = "Casablanca", year = 1942, rating = 8.5f)
    private val itemD = MediaItem(id = "4", title = "Zootopia", year = 2016, rating = 8.0f)
    private val itemNoYearNoRating = MediaItem(id = "5", title = "Unknown", year = null, rating = null)

    private val sampleList = listOf(itemD, itemB, itemA, itemNoYearNoRating, itemC)

    @Test
    fun defaultSort_preservesOriginalOrder() {
        val sorted = CatalogSortOption.DEFAULT.sort(sampleList)
        assertEquals(sampleList, sorted)
    }

    @Test
    fun titleAsc_sortsAlphabeticallyAscendingCaseInsensitive() {
        val sorted = CatalogSortOption.TITLE_ASC.sort(sampleList)
        assertEquals(listOf("1", "2", "3", "5", "4"), sorted.map { it.id })
    }

    @Test
    fun titleDesc_sortsAlphabeticallyDescendingCaseInsensitive() {
        val sorted = CatalogSortOption.TITLE_DESC.sort(sampleList)
        assertEquals(listOf("4", "5", "3", "2", "1"), sorted.map { it.id })
    }

    @Test
    fun yearDesc_sortsNewestFirstWithNullsLast() {
        val sorted = CatalogSortOption.YEAR_DESC.sort(sampleList)
        assertEquals(listOf("2", "4", "1", "3", "5"), sorted.map { it.id })
    }

    @Test
    fun yearAsc_sortsOldestFirstWithNullsLast() {
        val sorted = CatalogSortOption.YEAR_ASC.sort(sampleList)
        assertEquals(listOf("3", "1", "4", "2", "5"), sorted.map { it.id })
    }

    @Test
    fun ratingDesc_sortsHighestRatingFirstWithNullsLast() {
        val sorted = CatalogSortOption.RATING_DESC.sort(sampleList)
        assertEquals(listOf("3", "2", "4", "1", "5"), sorted.map { it.id })
    }

    @Test
    fun dateAddedDesc_sortsMostRecentlyAddedFirstWithNullsLast() {
        val older = MediaItem(id = "1", title = "Older", year = 2024, dateCreatedMs = 1_000L)
        val newest = MediaItem(id = "2", title = "Newest", year = 2010, dateCreatedMs = 3_000L)
        val middle = MediaItem(id = "3", title = "Middle", year = 2020, dateCreatedMs = 2_000L)
        val noDateNewYear = MediaItem(id = "4", title = "NoDate2025", year = 2025, dateCreatedMs = null)
        val noDateOldYear = MediaItem(id = "5", title = "NoDate1999", year = 1999, dateCreatedMs = null)

        val sorted = CatalogSortOption.DATE_ADDED_DESC.sort(
            listOf(noDateOldYear, older, noDateNewYear, newest, middle)
        )
        assertEquals(listOf("2", "3", "1", "4", "5"), sorted.map { it.id })
    }

    @Test
    fun favoriteAddedDesc_sortsByFavoritedAtFirstNotLibraryDateCreated() {
        val oldLibraryAddedLastFav = MediaItem(
            id = "1",
            title = "OldLibraryButFavoritedLast",
            year = 2005,
            dateCreatedMs = 1_000L,
            favoritedAtMs = 9_000L
        )
        val newLibraryAddedFirstFav = MediaItem(
            id = "2",
            title = "NewLibraryButFavoritedEarlier",
            year = 2025,
            dateCreatedMs = 99_000L,
            favoritedAtMs = 5_000L
        )
        val legacyFavNewLibrary = MediaItem(
            id = "3",
            title = "LegacyNoFavTimestampNewerLib",
            year = 2024,
            dateCreatedMs = 50_000L,
            favoritedAtMs = null
        )
        val legacyFavOldLibrary = MediaItem(
            id = "4",
            title = "LegacyNoFavTimestampOlderLib",
            year = 2020,
            dateCreatedMs = 2_000L,
            favoritedAtMs = null
        )

        val sorted = CatalogSortOption.FAVORITE_ADDED_DESC.sort(
            listOf(legacyFavOldLibrary, newLibraryAddedFirstFav, legacyFavNewLibrary, oldLibraryAddedLastFav)
        )
        assertEquals(listOf("1", "2", "3", "4"), sorted.map { it.id })
    }

    @Test
    fun optionLists_separateFavoritesAndCatalogSortModes() {
        assertTrue(CatalogSortOption.FAVORITE_ADDED_DESC in CatalogSortOption.favoritesOptions)
        assertFalse(CatalogSortOption.DATE_ADDED_DESC in CatalogSortOption.favoritesOptions)
        assertTrue(CatalogSortOption.DATE_ADDED_DESC in CatalogSortOption.catalogOptions)
        assertFalse(CatalogSortOption.FAVORITE_ADDED_DESC in CatalogSortOption.catalogOptions)
    }
}
