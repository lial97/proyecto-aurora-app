package app.aurora.components

import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.unit.dp
import app.aurora.theme.Ui

/** ¿Se está navegando con el teclado? Se activa con Tab y se apaga al tocar o hacer clic. */
object KeyboardNav {
    var active by mutableStateOf(false)
}

/** Va en la raíz de la app: detecta si se usa el teclado o el puntero. [arrows]: las flechas también mueven el foco (Android). */
fun Modifier.trackKeyboardNav(arrows: Boolean): Modifier =
    onPreviewKeyEvent { e ->
        if (e.type == KeyEventType.KeyDown && (e.key == Key.Tab || arrows && e.key in ArrowKeys)) KeyboardNav.active = true
        false
    }.pointerInput(Unit) {
        awaitPointerEventScope {
            while (true) if (awaitPointerEvent(PointerEventPass.Initial).type == PointerEventType.Press) KeyboardNav.active = false
        }
    }

private val ArrowKeys = setOf(Key.DirectionUp, Key.DirectionDown, Key.DirectionLeft, Key.DirectionRight)

/**
 * Contorno del elemento enfocado con el teclado: énfasis por fuera y fondo por dentro, para que también se vea
 * sobre botones del color de énfasis. "Foco reforzado" lo hace más grueso y lo muestra siempre.
 */
@Composable
fun Modifier.focusRing(source: MutableInteractionSource, shape: Shape = Ui.shapes.card): Modifier {
    val focused by source.collectIsFocusedAsState()
    if (!focused) return this
    val strong = Ui.prefs.strongFocus
    if (!strong && !KeyboardNav.active) return this
    val w = if (strong) 3.dp else 2.dp
    return border(w, Ui.colors.accent, shape).border(w + 1.5.dp, Ui.colors.background, shape)
}

/**
 * Deslizador accesible: los lectores de pantalla leen y cambian su valor (0…1), y con el foco del teclado
 * ← → lo mueven un paso ([onStep] recibe -1 o 1). Ctrl + flechas sigue cambiando de canción.
 */
@Composable
fun Modifier.adjustable(label: String, fraction: Float, onStep: (Int) -> Unit, onSet: (Float) -> Unit): Modifier {
    val source = remember { MutableInteractionSource() }
    return focusRing(source, RoundedCornerShape(50))
        .semantics {
            contentDescription = label
            progressBarRangeInfo = ProgressBarRangeInfo(fraction.coerceIn(0f, 1f), 0f..1f)
            setProgress { onSet(it.coerceIn(0f, 1f)); true }
        }
        .onKeyEvent { e ->
            if (e.type != KeyEventType.KeyDown || e.isCtrlPressed) return@onKeyEvent false
            when (e.key) {
                Key.DirectionRight -> { onStep(1); true }
                Key.DirectionLeft -> { onStep(-1); true }
                else -> false
            }
        }
        .focusable(interactionSource = source)
}
