package tv.medusa.app.ui.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CalmBringIntoViewSpecTest {

    @Test
    fun `control visible dentro de margenes seguros devuelve 0 sin temblor`() {
        val delta = CalmBringIntoViewSpec.calculateScrollDistance(
            offset = 380f,
            size = 92f,
            containerSize = 1080f
        )

        assertEquals(0f, delta, 0.001f)
    }

    @Test
    fun `control cerca del borde inferior solo desplaza lo necesario`() {
        val delta = CalmBringIntoViewSpec.calculateScrollDistance(
            offset = 960f,
            size = 120f,
            containerSize = 1080f
        )

        // safeEnd = 1080 - 80 = 1000; trailingEdge = 1080 -> +80px
        assertEquals(80f, delta, 0.001f)
    }

    @Test
    fun `control parcialmente por encima del margen superior retrocede hasta safeStart`() {
        val delta = CalmBringIntoViewSpec.calculateScrollDistance(
            offset = 20f,
            size = 92f,
            containerSize = 1080f
        )

        assertTrue(delta < 0f)
        assertEquals(-60f, delta, 0.001f)
    }
}
