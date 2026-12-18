package tv.medusa.app.ui.screens.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import tv.medusa.app.data.remote.jellyfin.JellyfinChapterDto

class PlayerChaptersTest {

    @Test
    fun `fromJellyfin sorts normalizes end times and builds thumbnail urls when imageTag present`() {
        val raw = listOf(
            JellyfinChapterDto(startPositionTicks = 600_000_000L, name = "Chapter Two", imageTag = "tag2"),
            JellyfinChapterDto(startPositionTicks = 0L, name = "Intro", imageTag = null)
        )

        val chapters = PlayerChapters.fromJellyfin(
            chapters = raw,
            durationMs = 120_000L,
            baseUrl = "https://jf.local/",
            itemId = "item-1",
            token = "tok"
        )

        assertEquals(2, chapters.size)
        assertEquals("Intro", chapters[0].name)
        assertEquals(0L, chapters[0].startMs)
        assertEquals(60_000L, chapters[0].endMs)
        assertNull(chapters[0].thumbnailUrl)

        assertEquals("Chapter Two", chapters[1].name)
        assertEquals(60_000L, chapters[1].startMs)
        assertEquals(120_000L, chapters[1].endMs)
        assertEquals(
            "https://jf.local/Items/item-1/Images/Chapter/0?tag=tag2&maxWidth=320&quality=80&api_key=tok",
            chapters[1].thumbnailUrl
        )
    }

    @Test
    fun `currentChapter and progressInChapter track position accurately`() {
        val chapters = listOf(
            PlayerChapter(index = 0, name = "One", startMs = 0L, endMs = 30_000L),
            PlayerChapter(index = 1, name = "Two", startMs = 30_000L, endMs = 90_000L)
        )

        val current = PlayerChapters.currentChapter(chapters, 45_000L)
        assertEquals(1, current?.index)
        assertEquals(0.25f, PlayerChapters.progressInChapter(current!!, 45_000L), 0.001f)
    }
}
