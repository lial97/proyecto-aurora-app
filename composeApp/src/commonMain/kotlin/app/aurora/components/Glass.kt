package app.aurora.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.draw.innerShadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import app.aurora.theme.Ui
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.HazePerformanceMode
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.blur.HazeBlurStyle
import dev.chrisbanes.haze.blur.HazeColorEffect
import dev.chrisbanes.haze.blur.hazeBlur
import dev.chrisbanes.haze.hazeSource

/**
 * Lo que desenfocan los paneles de cristal (Aurora Glass). Solo existe con ese tema: en los demás es `null` y nada
 * cambia. El fondo y el contenido que se desplaza se marcan con [hazeContent] o `hazeSource`.
 */
val LocalHazeState = staticCompositionLocalOf<HazeState?> { null }

/** Capas que desenfoca el cristal: el fondo de cintas debajo y el contenido encima. */
object HazeLayers {
    const val BACKGROUND = 0f
    const val CONTENT = 1f
}

/** El desenfoque en vivo necesita RenderEffect en Android (12 o más); en escritorio siempre se puede. */
internal expect val liveBlurSupported: Boolean

/** Marca el contenido que pasa por debajo de los paneles de cristal (listas, pantallas). Sin cristal no hace nada. */
@Composable
fun Modifier.hazeContent(): Modifier {
    val state = LocalHazeState.current ?: return this
    return hazeSource(state, zIndex = HazeLayers.CONTENT)
}

/**
 * Panel de cristal con la receta del tema ([app.aurora.theme.GlassStyle]): sombra suave, desenfoque de lo que hay
 * detrás, relleno translúcido, brillo de 1 dp arriba y borde fino.
 *
 * - [blur] = `true` solo en paneles flotantes (mini reproductor, pestañas, hojas, diálogos, barras de escritorio).
 *   Las tarjetas dentro de listas van sin desenfoque en vivo: cada desenfoque en una lista que se desplaza cuesta
 *   un cuadro entero, y detrás solo están las cintas, que ya son difusas.
 * - Sin soporte (Android 11 o menos) el desenfoque se cambia por un relleno oscuro casi opaco.
 * - [fill] cambia el relleno (p. ej. diálogos más opacos para leer bien).
 * Sin cristal en el tema devuelve el modificador tal cual: el que llama decide su aspecto de siempre.
 */
@Composable
fun Modifier.glassPanel(shape: Shape, blur: Boolean, shadow: Boolean = true, fill: Color? = null): Modifier {
    val g = Ui.theme.glass ?: return this
    val state = LocalHazeState.current
    val live = blur && state != null && liveBlurSupported
    val style = remember(g) {
        HazeBlurStyle {
            blurRadius(g.blurRadius)
            backgroundColor(g.fallbackFill.copy(alpha = 1f))
            noiseFactor(0f)
            colorEffects(listOf(HazeColorEffect.colorFilter(ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(g.saturation) }))))
        }
    }
    return this
        // Sin desenfoque el panel deja ver lo de atrás: una sombra debajo lo oscurecería.
        .then(if (shadow && blur) Modifier.dropShadow(shape, Shadow(radius = 30.dp, color = g.shadow, offset = DpOffset(0.dp, 10.dp))) else Modifier)
        .clip(shape)
        .then(
            when {
                live -> Modifier.hazeBlur(HazeInput.Sources(state!!), style, HazePerformanceMode.Performance)
                blur -> Modifier.background(g.fallbackFill)
                else -> Modifier
            },
        )
        .background(fill ?: g.fill)
        .innerShadow(shape, Shadow(radius = 0.dp, color = g.highlight, offset = DpOffset(0.dp, 1.dp)))
        .border(1.dp, g.border, shape)
}

