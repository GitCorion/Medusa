package tv.medusa.app.data.repository

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import tv.medusa.app.data.local.db.JellyfinMediaEntity
import tv.medusa.app.data.local.db.preserveKnownLastPlayedDates
import tv.medusa.app.data.remote.jellyfin.JellyfinItemDto
import tv.medusa.app.data.remote.jellyfin.JellyfinUserDataDto
import tv.medusa.app.domain.usecase.FakeJellyfinDao

class JellyfinSyncFixTest {

    @Test
    fun `empty series with unplayedItemCount 0 and played true is not marked as watched`() {
        val dto = JellyfinItemDto(
            id = "series-empty",
            name = "Serie Vacía",
            type = "Series",
            recursiveItemCount = 0,
            userData = JellyfinUserDataDto(
                played = true,
                unplayedItemCount = 0
            )
        )

        val entity = dto.toEntity()
        assertFalse(entity.isPlayed)
        assertEquals(0, entity.totalItemCount)
    }

    @Test
    fun `series with episodes and 0 unplayed is marked as watched`() {
        val dto = JellyfinItemDto(
            id = "series-done",
            name = "Serie Completa",
            type = "Series",
            recursiveItemCount = 12,
            userData = JellyfinUserDataDto(
                played = true,
                unplayedItemCount = 0
            )
        )

        val entity = dto.toEntity()
        assertTrue(entity.isPlayed)
        assertEquals(12, entity.totalItemCount)
    }

    @Test
    fun `series with remaining unplayed episodes is not marked as watched`() {
        val dto = JellyfinItemDto(
            id = "series-ongoing",
            name = "Serie En Curso",
            type = "Series",
            recursiveItemCount = 12,
            userData = JellyfinUserDataDto(
                played = true,
                unplayedItemCount = 3
            )
        )

        val entity = dto.toEntity()
        assertFalse(entity.isPlayed)
    }

    @Test
    fun `movie without recursiveItemCount still respects played flag`() {
        val dto = JellyfinItemDto(
            id = "movie-1",
            name = "Película",
            type = "Movie",
            userData = JellyfinUserDataDto(played = true)
        )

        val entity = dto.toEntity()
        assertTrue(entity.isPlayed)
    }

    @Test
    fun `computeDeletedIds returns only local ids missing from server`() {
        val localIds = listOf("m1", "m2", "s1", "s2")
        val serverIds = setOf("m1", "s1", "m3")

        val deleted = computeDeletedIds(localIds, serverIds)
        assertEquals(listOf("m2", "s2"), deleted)
    }

    @Test
    fun `computeDeletedIds returns empty when all local ids exist on server`() {
        val localIds = listOf("m1", "s1")
        val serverIds = setOf("m1", "s1", "m2")

        assertTrue(computeDeletedIds(localIds, serverIds).isEmpty())
    }

    @Test
    fun `preserveKnownLastPlayedDates preserves existing favoritedAtMs and stamps new favorites`() = runTest {
        val dao = FakeJellyfinDao()
        dao.setLocalItems(
            listOf(
                JellyfinMediaEntity(
                    id = "existing-fav",
                    title = "Existing Fav",
                    type = "Movie",
                    isFavorite = true,
                    favoritedAtMs = 1_500L
                ),
                JellyfinMediaEntity(
                    id = "legacy-fav",
                    title = "Legacy Fav",
                    type = "Movie",
                    isFavorite = true,
                    favoritedAtMs = null
                ),
                JellyfinMediaEntity(
                    id = "was-not-fav",
                    title = "Newly Favorited Remotely",
                    type = "Movie",
                    isFavorite = false,
                    favoritedAtMs = null
                )
            )
        )

        val incoming = listOf(
            JellyfinMediaEntity(id = "existing-fav", title = "Existing Fav", type = "Movie", isFavorite = true),
            JellyfinMediaEntity(id = "legacy-fav", title = "Legacy Fav", type = "Movie", isFavorite = false),
            JellyfinMediaEntity(id = "was-not-fav", title = "Newly Favorited Remotely", type = "Movie", isFavorite = true),
            JellyfinMediaEntity(id = "brand-new-fav", title = "Brand New", type = "Movie", isFavorite = true)
        )

        val preserved = dao.preserveKnownLastPlayedDates(incoming, nowMs = 9_000L).associateBy { it.id }

        assertEquals(1_500L, preserved.getValue("existing-fav").favoritedAtMs)
        assertTrue(preserved.getValue("legacy-fav").isFavorite)
        assertNull(preserved.getValue("legacy-fav").favoritedAtMs)
        assertEquals(9_000L, preserved.getValue("was-not-fav").favoritedAtMs)
        assertEquals(9_000L, preserved.getValue("brand-new-fav").favoritedAtMs)
    }

    @Test
    fun `getFavorites orders by favoritedAtMs descending rather than dateCreatedMs`() = runTest {
        val dao = FakeJellyfinDao()
        dao.setLocalItems(
            listOf(
                JellyfinMediaEntity(
                    id = "added-to-lib-recently-fav-first",
                    title = "A",
                    type = "Movie",
                    isFavorite = true,
                    dateCreatedMs = 100_000L,
                    favoritedAtMs = 2_000L
                ),
                JellyfinMediaEntity(
                    id = "added-to-lib-long-ago-fav-last",
                    title = "B",
                    type = "Movie",
                    isFavorite = true,
                    dateCreatedMs = 1_000L,
                    favoritedAtMs = 5_000L
                )
            )
        )

        assertEquals(
            listOf("added-to-lib-long-ago-fav-last", "added-to-lib-recently-fav-first"),
            dao.getFavorites().map { it.id }
        )
    }
}
