package app.aurora.components

import kotlin.test.Test
import kotlin.test.assertEquals

class WaveCyclesTest {
    @Test
    fun ritmoPorDefectoSinBpmValido() {
        assertEquals(1f / 1.6f, waveCyclesPerSecond(null), 1e-5f)
        assertEquals(1f / 1.6f, waveCyclesPerSecond(0), 1e-5f)
        assertEquals(1f / 1.6f, waveCyclesPerSecond(-90), 1e-5f)
    }

    @Test
    fun normalizaAlRangoYCalculaOlasPorSegundo() {
        assertEquals(1f, waveCyclesPerSecond(120), 1e-5f)
        assertEquals(1f, waveCyclesPerSecond(60), 1e-5f)
        assertEquals(0.75f, waveCyclesPerSecond(180), 1e-5f)
        assertEquals(128f / 120f, waveCyclesPerSecond(128), 1e-5f)
        assertEquals(100f / 120f, waveCyclesPerSecond(50), 1e-5f)
        assertEquals(70f / 120f, waveCyclesPerSecond(70), 1e-5f)
        assertEquals(140f / 120f, waveCyclesPerSecond(140), 1e-5f)
    }
}
