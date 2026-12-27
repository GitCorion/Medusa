package tv.medusa.app.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import tv.medusa.app.ui.screens.medusa.MediaFormat

class MedusaDeepLinkTest {

    @Test
    fun `parses valid player and detail links`() {
        assertEquals(
            MedusaDeepLink.Player("0123456789abcdef0123456789abcdef"),
            MedusaDeepLink.parse("medusa", "player", "0123456789abcdef0123456789abcdef")
        )
        assertEquals(
            MedusaDeepLink.Detail("abc-123_DEF"),
            MedusaDeepLink.parse("medusa", "detail", "abc-123_DEF")
        )
    }

    @Test
    fun `rejects invalid item ids and foreign schemes or hosts`() {
        assertNull(MedusaDeepLink.parse("http", "player", "abc123"))
        assertNull(MedusaDeepLink.parse("medusa", "unknown", "abc123"))
        assertNull(MedusaDeepLink.parse("medusa", "player", "abc;rm -rf /"))
        assertNull(MedusaDeepLink.parse("medusa", "detail", "../secret"))
        assertNull(MedusaDeepLink.parse("medusa", "detail", "a/b"))
        assertNull(MedusaDeepLink.parse("medusa", "detail", ""))
        assertNull(MedusaDeepLink.parse("medusa", "player", null))
        assertNull(MedusaDeepLink.parse("medusa", "player", "a".repeat(81)))
    }

    @Test
    fun `parses discover with format tags hideWatched and ignores unknown params`() {
        val parsed = MedusaDeepLink.parse(
            scheme = "medusa",
            host = "discover",
            lastPathSegment = null,
            queryParams = mapOf(
                "format" to "movies",
                "tags" to "humor, animales, Fantasía, humor,  , extra1, extra2, extra3, extra4",
                "hideWatched" to "true",
                "token" to "should-be-ignored",
                "serverUrl" to "http://evil"
            )
        )
        assertEquals(
            MedusaDeepLink.Discover(
                format = MediaFormat.MOVIES,
                tags = listOf("humor", "animales", "Fantasía", "extra1", "extra2", "extra3"),
                hideWatched = true
            ),
            parsed
        )
    }

    @Test
    fun `parses discover format aliases and empty params`() {
        assertEquals(
            MedusaDeepLink.Discover(format = MediaFormat.SERIES, tags = emptyList(), hideWatched = false),
            MedusaDeepLink.parse("medusa", "discover", null, mapOf("format" to "series", "hideWatched" to "0"))
        )
        assertEquals(
            MedusaDeepLink.Discover(format = null, tags = emptyList(), hideWatched = null),
            MedusaDeepLink.parse("medusa", "discover", null, emptyMap())
        )
    }

    @Test
    fun `parses search and strips control characters and clamps length`() {
        assertEquals(
            MedusaDeepLink.Search("Batman Begins"),
            MedusaDeepLink.parse("medusa", "search", null, mapOf("q" to "  Batman\n\tBegins  "))
        )
        assertNull(MedusaDeepLink.parse("medusa", "search", null, mapOf("q" to "   \n  ")))
        val longQ = MedusaDeepLink.parse("medusa", "search", null, mapOf("q" to "x".repeat(120))) as MedusaDeepLink.Search
        assertEquals(80, longQ.query.length)
    }

    @Test
    fun `parses resume`() {
        assertEquals(MedusaDeepLink.Resume, MedusaDeepLink.parse("medusa", "resume", null))
    }
}
