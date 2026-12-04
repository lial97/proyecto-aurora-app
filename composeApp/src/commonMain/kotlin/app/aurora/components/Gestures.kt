package app.aurora.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.aurora.theme.AuroraMotion
import app.aurora.theme.Ui
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * Bajar para cerrar: cuando el contenido ya está arriba del todo, seguir bajando arrastra la pantalla con el dedo. Al
 * soltar, se cierra si bajó bastante o iba rápido; si no, vuelve a su sitio.
 */
class PullToClose(private val threshold: Float, private val fling: Float, private val onClose: () -> Unit) : NestedScrollConnection {
    var offset by mutableFloatStateOf(0f)
        private set
    private var closing = false
    /** Cambia con cada arrastre: si se vuelve a tocar mientras regresa, el dedo manda. */
    private var touch = 0

    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
        if (offset <= 0f || available.y >= 0f || closing) return Offset.Zero
        touch++
        val used = maxOf(available.y, -offset)
        offset += used
        return Offset(0f, used)
    }

    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
        if (source != NestedScrollSource.UserInput || available.y <= 0f || closing) return Offset.Zero
        touch++
        offset += available.y
        return Offset(0f, available.y)
    }

    override suspend fun onPreFling(available: Velocity): Velocity {
        if (offset <= 0f || closing) return Velocity.Zero
        if (available.y > fling || (offset > threshold && available.y > -fling)) {
            closing = true
            onClose()
        } else {
            val mine = touch
            animate(offset, 0f, animationSpec = spring(stiffness = 500f)) { v, _ -> if (mine == touch) offset = v.coerceAtLeast(0f) }
        }
        return available
    }
}

@Composable
fun rememberPullToClose(onClose: () -> Unit): PullToClose {
    val close by rememberUpdatedState(onClose)
    val density = LocalDensity.current
    return remember(density) { with(density) { PullToClose(120.dp.toPx(), 900.dp.toPx()) { close() } } }
}

/** Deslizar la portada: a la izquierda, la siguiente; a la derecha, la anterior. Con [enabled] en falso, solo cede un poco. */
@Composable
fun Modifier.swipeTracks(enabled: Boolean, onNext: () -> Unit, onPrevious: () -> Unit): Modifier {
    val x = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val can by rememberUpdatedState(enabled)
    val next by rememberUpdatedState(onNext)
    val previous by rememberUpdatedState(onPrevious)
    val still by rememberUpdatedState(Ui.reduceMotion)
    return pointerInput(Unit) {
        val tracker = VelocityTracker()
        // Lo que se ha movido el dedo: la animación va en otra corrutina y puede ir un cuadro atrás.
        var moved = 0f
        detectHorizontalDragGestures(
            onDragStart = { tracker.resetTracking(); moved = x.value },
            onDragCancel = { scope.launch { x.animateTo(0f, tween(200)) } },
            onDragEnd = {
                val v = tracker.calculateVelocity().x
                val w = size.width.toFloat()
                val quick = 600.dp.toPx()
                val dir = when {
                    !can -> 0
                    moved < 0 && (v < -quick || (moved < -w * .25f && v < quick)) -> 1
                    moved > 0 && (v > quick || (moved > w * .25f && v > -quick)) -> -1
                    else -> 0
                }
                scope.launch {
                    if (dir == 0) { x.animateTo(0f, tween(220, easing = AuroraMotion.Ease)); return@launch }
                    if (!still) x.animateTo(-dir * w, tween(140))
                    if (dir > 0) next() else previous()
                    if (!still) x.snapTo(dir * w * .5f)
                    x.animateTo(0f, tween(if (still) 0 else 260, easing = AuroraMotion.Ease))
                }
            },
        ) { change, amount ->
            change.consume()
            tracker.addPosition(change.uptimeMillis, change.position)
            moved += if (can) amount else amount * .25f
            val to = moved
            scope.launch { x.snapTo(to) }
        }
    }.graphicsLayer {
        translationX = x.value
        alpha = if (size.width > 0) (1f - abs(x.value) / size.width * .8f).coerceIn(0f, 1f) else 1f
    }
}

/** Ancho de la zona táctil de [FastIndex]: las filas dejan este espacio libre a la derecha. */
val FastIndexWidth = 28.dp

/**
 * Índice lateral (A–Z o años): tocar o deslizar el dedo salta al grupo, que se ve en grande al lado. Si no caben todos, se
 * escriben algunos, pero se puede llegar a cualquiera.
 */
@Composable
fun FastIndex(groups: List<String>, short: (String) -> String, onGroup: (String) -> Unit, modifier: Modifier = Modifier) {
    val c = Ui.colors
    val haptic = LocalHapticFeedback.current
    val go by rememberUpdatedState(onGroup)
    var active by remember(groups) { mutableIntStateOf(-1) }
    // Tamaño fijo: con texto grande no cabrían.
    val small = Ui.type.caption.copy(fontSize = 10.5.sp / LocalDensity.current.fontScale, lineHeight = 13.sp / LocalDensity.current.fontScale, fontWeight = FontWeight.Bold)
    BoxWithConstraints(modifier.fillMaxHeight(), contentAlignment = Alignment.CenterEnd) {
        val step = kotlin.math.ceil(groups.size * 15f / maxHeight.value.coerceAtLeast(1f)).toInt().coerceAtLeast(1)
        val height = minOf(maxHeight, 18.dp * groups.size)
        Box(Modifier.width(FastIndexWidth).height(height)) {
            Column(
                Modifier.fillMaxHeight().width(FastIndexWidth).pointerInput(groups) {
                    awaitEachGesture {
                        fun at(y: Float) {
                            val i = (y / size.height * groups.size).toInt().coerceIn(0, groups.lastIndex)
                            if (i != active) { active = i; haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); go(groups[i]) }
                        }
                        val down = awaitFirstDown()
                        down.consume()
                        at(down.position.y)
                        try {
                            while (true) {
                                val ch = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                                if (!ch.pressed) { ch.consume(); break }
                                ch.consume()
                                at(ch.position.y)
                            }
                        } finally { active = -1 }
                    }
                },
                verticalArrangement = Arrangement.SpaceBetween, horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                groups.forEachIndexed { i, g ->
                    if (i % step == 0) Box(
                        Modifier.weight(1f).width(FastIndexWidth).semantics { contentDescription = "Ir a $g"; onClick { go(g); true } },
                        contentAlignment = Alignment.Center,
                    ) { BasicText(short(g), style = small.copy(color = if (i == active) c.ink else c.accent), maxLines = 1) }
                }
            }
            if (active in groups.indices) Box(
                // Fuera de la columna, a la altura del dedo y sin ocupar lugar.
                Modifier.wrapContentSize(Alignment.TopEnd, unbounded = true)
                    .offset(x = -FastIndexWidth - 14.dp, y = height * ((active + .5f) / groups.size) - 32.dp)
                    .size(64.dp).background(c.accent, CircleShape),
                contentAlignment = Alignment.Center,
            ) { BasicText(short(groups[active]), style = Ui.type.h2.copy(color = c.onAccent, fontSize = 26.sp / LocalDensity.current.fontScale), maxLines = 1) }
        }
    }
}
