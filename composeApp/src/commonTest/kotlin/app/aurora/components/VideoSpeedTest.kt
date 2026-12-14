package app.aurora.components

import kotlin.test.Test
import kotlin.test.assertEquals

class VideoSpeedTest {
    @Test
    fun recorreVelocidadesYFormateaSinCeros() {
        assertEquals(1.25f, nextVideoSpeed(1f))
        assertEquals(1.5f, nextVideoSpeed(1.25f))
        assertEquals(2f, nextVideoSpeed(1.5f))
        assertEquals(1f, nextVideoSpeed(2f))
        assertEquals("1x", videoSpeedText(1f))
        assertEquals("1.25x", videoSpeedText(1.25f))
    }
}
