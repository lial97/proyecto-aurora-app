package app.aurora.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import app.aurora.FormFactorRules
import app.aurora.components.RibbonBandAlphas
import app.aurora.components.RibbonVeilBottomAlpha
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ThemesTest {
    @Test
    fun uniqueThemes() {
        assertEquals(ThemeId.entries.size, Themes.all.size)
        assertEquals(ThemeId.entries.toSet(), Themes.all.map { it.id }.toSet())
        assertEquals(Themes.all.size, Themes.all.map { it.displayName }.toSet().size)
    }

    @Test
    fun onlyAuroraIsDynamic() {
        assertEquals(listOf(ThemeId.AURORA), Themes.all.filter { it.dynamicColor }.map { it.id })
    }

    @Test
    fun titleCaseRules() {
        assertEquals("buenas noches", Themes.poster.title("Buenas noches"))
        assertEquals("BUENAS NOCHES", Themes.estadio.title("Buenas noches"))
        assertEquals("Buenas noches", Themes.bruma.title("Buenas noches"))
        assertEquals("INICIO", Themes.carbono.label("Inicio"))
    }

    @Test
    fun desktopTypeIsLargerThanMobile() {
        Themes.all.forEach { t -> assertTrue(t.scale.h1Desktop > t.scale.h1, t.displayName) }
    }

    @Test
    fun pcUsesDesktopLayoutAndPhoneUsesMobile() {
        assertEquals(FormFactor.DESKTOP, FormFactorRules.decide(isDesktopPlatform = true, width = 1280.dp, height = 800.dp))
        assertEquals(FormFactor.MOBILE, FormFactorRules.decide(isDesktopPlatform = false, width = 400.dp, height = 860.dp))
        // Ventana de PC muy estrecha: diseño de teléfono.
        assertEquals(FormFactor.MOBILE, FormFactorRules.decide(isDesktopPlatform = true, width = 500.dp, height = 800.dp))
        // Tableta en horizontal: diseño de escritorio.
        assertEquals(FormFactor.DESKTOP, FormFactorRules.decide(isDesktopPlatform = false, width = 1200.dp, height = 800.dp))
    }

    @Test
    fun retiredSerenoMigratesToAlba() {
        assertEquals(ThemeId.ALBA, Themes.byKey("SERENO").id)
        assertEquals(ThemeId.AURORA, Themes.byKey("NO_EXISTE").id)
    }

    /** WCAG AA: texto secundario, de énfasis y sobre el color de énfasis, 4,5:1 o más en todos los temas. */
    @Test
    fun textContrast() {
        fun ratio(a: Color, b: Color): Float { val x = a.luminance() + .05f; val y = b.luminance() + .05f; return maxOf(x, y) / minOf(x, y) }
        Themes.all.forEach { t ->
            val c = t.colors
            val surface = c.surface.compositeOver(c.background)
            val backdrop = if (t.backdrop == BackdropStyle.RIBBON_FIELD) {
                t.backdropColors.mapIndexed { i, col ->
                    val band = col.copy(alpha = RibbonBandAlphas.getOrElse(i) { .85f }).compositeOver(c.background)
                    // En la parte baja el velo de legibilidad es más claro (0,30): ese es el peor caso de contraste.
                    c.background.copy(alpha = RibbonVeilBottomAlpha).compositeOver(band)
                }
            } else t.backdropColors
            val places = listOf("fondo" to c.background, "superficie" to surface, "mini reproductor" to c.raised.compositeOver(c.background)) +
                backdrop.flatMap { listOf("fondo de color" to it, "superficie sobre color" to c.surface.compositeOver(it), "lateral" to c.sideBg.compositeOver(it)) }
            places.forEach { (where, bg) ->
                assertTrue(ratio(c.ink.compositeOver(bg), bg) >= 4.5f, "${t.displayName}: texto sobre $where")
                assertTrue(ratio(c.mute.compositeOver(bg), bg) >= 4.5f, "${t.displayName}: texto secundario sobre $where")
                assertTrue(ratio(c.accent, bg) >= 4.5f, "${t.displayName}: énfasis sobre $where")
            }
            assertTrue(ratio(c.onAccent, c.accent) >= 4.5f, "${t.displayName}: texto sobre énfasis")
            assertTrue(ratio(c.playInk, c.playBg) >= 4.5f, "${t.displayName}: texto del botón principal")
        }
    }
}
