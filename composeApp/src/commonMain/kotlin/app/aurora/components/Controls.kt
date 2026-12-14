package app.aurora.components

import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import app.aurora.theme.AuroraDimens
import app.aurora.theme.ControlStyle
import app.aurora.theme.HeadingDecoration
import app.aurora.theme.TimeStyle
import app.aurora.theme.PlayDecoration
import app.aurora.theme.ThemeId
import app.aurora.theme.Ui
import app.aurora.theme.label
import app.aurora.theme.title

/** Superficie del tema (tarjetas, chips, cajas): color de superficie + borde. */
@Composable
fun Modifier.surface(shape: Shape = Ui.shapes.card, color: Color = Ui.colors.surface): Modifier {
    // Aurora Glass: cristal sin desenfoque en vivo (las tarjetas están dentro de listas que se desplazan).
    if (Ui.theme.glass != null) return glassPanel(shape, blur = false, shadow = false, fill = color.takeIf { it != Ui.colors.surface })
    val bw = Ui.shapes.borderWidth
    return clip(shape).then(opaqueBase(color)).background(color).border(if (bw > 0.dp) bw * .85f else 1.dp, Ui.colors.surfaceBorder, shape)
}

/**
 * Debajo de una superficie transparente se pinta el fondo del tema, para que las decoraciones
 * (el círculo de Póster, los círculos de Seda…) queden siempre detrás y no se vean a través del texto.
 * En Aurora y en los fondos de colores suaves no: sus tarjetas dejan ver el color a propósito.
 */
@Composable
fun opaqueBase(color: Color): Modifier =
    if (color.alpha < 1f && Ui.theme.backdrop !in SeeThroughBackdrops) Modifier.background(Ui.colors.background) else Modifier

private val SeeThroughBackdrops = setOf(
    app.aurora.theme.BackdropStyle.AURORA_LIGHTS, app.aurora.theme.BackdropStyle.LIGHT_CURVE, app.aurora.theme.BackdropStyle.VERTICAL_GRADIENT,
    app.aurora.theme.BackdropStyle.RIBBON_FIELD,
)

/** Clic con escala de pulsación (.9 en íconos, .92 en el principal; spec §7) y realce al pasar el cursor. */
@Composable
fun Modifier.pressable(
    label: String, pressedScale: Float = .9f, hoverBg: Boolean = false,
    /** Forma del contorno de foco (teclado). */
    focusShape: Shape = Ui.shapes.card,
    onClick: () -> Unit,
): Modifier {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val hovered by source.collectIsHoveredAsState()
    val s by animateFloatAsState(if (pressed) pressedScale else 1f, tween(120))
    val hover = if (hoverBg && hovered) Ui.colors.ink.copy(alpha = .07f) else Color.Transparent
    return scale(s)
        .focusRing(source, focusShape)
        .semantics { contentDescription = label }
        .hoverable(source)
        .clickable(interactionSource = source, indication = null, role = Role.Button, onClick = onClick)
        .background(hover, Ui.shapes.card)
}

/** Como [pressable], pero también responde a una pulsación larga (menú de una lista, por ejemplo). */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun Modifier.pressableLong(
    label: String,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    pressedScale: Float = .96f,
): Modifier {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val s by animateFloatAsState(if (pressed) pressedScale else 1f, tween(120))
    return scale(s)
        .focusRing(source)
        .semantics { contentDescription = label }
        .hoverable(source)
        .combinedClickable(
            interactionSource = source,
            indication = null,
            role = Role.Button,
            onClick = onClick,
            onLongClick = onLongClick,
        )
}

/**
 * Cara de una tecla de grabadora (Casete): relleno, borde café de 1,5 dp y sombra dura de 4 dp hacia abajo.
 * [down] es cuánto está hundida (0–3 dp): la tecla baja y su sombra se achica hasta 1 dp.
 */
fun Modifier.keyFace(fill: Color, ink: Color, shape: Shape, down: Dp = 0.dp): Modifier =
    offset(y = down)
        .drawBehind {
            val o = shape.createOutline(this.size, layoutDirection, this)
            translate(top = (4.dp - down).coerceAtLeast(1.dp).toPx()) { drawOutline(o, ink) }
        }
        .clip(shape).background(fill).border(1.5.dp, ink, shape)

/** Tecla pulsable: se hunde 3 dp en 80 ms mientras se mantiene pulsada. */
@Composable
private fun PressKey(
    label: String, onClick: () -> Unit, fill: Color, width: Dp, height: Dp, modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val down by animateDpAsState(if (pressed) 3.dp else 0.dp, tween(80))
    Box(
        modifier.padding(bottom = 4.dp).width(width).height(height)
            .focusRing(source, RoundedCornerShape(10.dp))
            .semantics { contentDescription = label }
            .clickable(interactionSource = source, indication = null, role = Role.Button, onClick = onClick)
            .keyFace(fill, Ui.colors.ink, RoundedCornerShape(10.dp), down),
        contentAlignment = Alignment.Center,
    ) { content() }
}

/**
 * @param key control de reproducción: en los temas con teclas (Casete) se dibuja como tecla de grabadora.
 */
@Composable
fun IconButton(
    icon: AuroraIcon,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = Ui.colors.ink,
    size: Dp = if (Ui.isDesktop) 36.dp else AuroraDimens.IconButton,
    iconSize: Dp = if (Ui.isDesktop) 20.dp else AuroraDimens.Icon,
    key: Boolean = false,
) {
    if (key && Ui.theme.controlStyle == ControlStyle.KEYS) {
        // Activo (aleatorio, repetir): tecla café con el ícono mostaza.
        val on = tint != Ui.colors.ink
        PressKey(label, onClick, if (on) Ui.colors.ink else Ui.colors.surface, size * 1.15f, size, modifier) {
            Icon(icon, if (on) Ui.colors.background else Ui.colors.ink, size = iconSize)
        }
        return
    }
    val source = remember { MutableInteractionSource() }
    val hovered by source.collectIsHoveredAsState()
    Box(
        modifier.size(size).clip(CircleShape)
            .background(if (hovered) Ui.colors.ink.copy(alpha = .09f) else Color.Transparent)
            .hoverable(source)
            .pressable(label, focusShape = CircleShape, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, tint, size = iconSize) }
}

/** Botón principal con la forma, colores y halo del tema. */
@Composable
fun PlayButton(playing: Boolean, size: Dp, onClick: () -> Unit, modifier: Modifier = Modifier, width: Dp? = null) {
    val c = Ui.colors
    val theme = Ui.theme
    val shape = Ui.shapes.playButton
    if (theme.controlStyle == ControlStyle.KEYS) {
        // Casete: la tecla principal es verde petróleo y 1,5 veces más ancha.
        PressKey(if (playing) "Pausar" else "Reproducir", onClick, c.playBg, width ?: (size * 1.5f), size, modifier) {
            Icon(if (playing) AuroraIcon.Pause else AuroraIcon.Play, c.playInk, size = size * .4f)
        }
        return
    }
    val w = width ?: when {
        theme.id == ThemeId.ESTADIO -> size * 1.26f
        theme.playDecoration == PlayDecoration.CHROME_RING -> size * 1.45f // Rockola: píldora, como una tecla de rocola
        else -> size
    }
    val glow = when (theme.playDecoration) {
        PlayDecoration.GLOW -> Modifier.shadow(26.dp, shape, ambientColor = c.accent, spotColor = c.accent)
        PlayDecoration.SHADOW -> Modifier.shadow(14.dp, shape, ambientColor = c.accent, spotColor = c.accent)
        PlayDecoration.RING -> Modifier.border(1.dp, c.accent.copy(alpha = .6f), shape).padding(5.dp)
        // Aro crema de 3 dp y aro cromo de 2 dp por fuera, con sombra suave del color del botón.
        PlayDecoration.CHROME_RING -> Modifier.shadow(12.dp, shape, ambientColor = c.playBg, spotColor = c.playBg)
            .border(2.dp, Color(0xFFC9CDD3), shape).padding(2.dp).border(3.dp, c.playInk, shape).padding(3.dp)
        // Sombra dura de 4 dp hacia abajo, sin difuminar, del color del texto.
        PlayDecoration.HARD_SHADOW -> Modifier.drawBehind {
            val o = shape.createOutline(this.size, layoutDirection, this)
            translate(top = 4.dp.toPx()) { drawOutline(o, c.ink) }
        }
        PlayDecoration.NONE -> Modifier
    }
    Box(
        modifier.width(w).height(size).pressable(if (playing) "Pausar" else "Reproducir", .92f, focusShape = shape, onClick = onClick).then(glow),
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.matchParentSize().clip(shape).background(c.playBg), contentAlignment = Alignment.Center) {
            Icon(if (playing) AuroraIcon.Pause else AuroraIcon.Play, c.playInk, size = size * .4f)
        }
    }
}

/** Barra de progreso del tema: tocar o arrastrar salta; la bolita aparece al pasar el cursor en escritorio. */
@Composable
fun ProgressBar(
    durationSec: Int,
    onSeek: (Int) -> Unit,
    modifier: Modifier = Modifier,
    barHeight: Dp = Ui.theme.progressHeight.dp.let { if (Ui.isDesktop) minOf(it, 8.dp) else it },
    /** Si no es `null`, la parte ya escuchada es una onda que avanza mientras suena y queda recta en pausa. */
    wavePlaying: Boolean? = null,
    /** Tempo de la canción en pulsos por minuto, para mover la onda a su ritmo (`null` = ritmo fijo). */
    bpm: Int? = null,
) {
    val c = Ui.colors
    val square = Ui.shapes.playButton == RectangleShape || Ui.theme.id == ThemeId.CARBONO
    val source = remember { MutableInteractionSource() }
    val hovered by source.collectIsHoveredAsState()
    // Mientras se arrastra, la barra sigue al dedo/cursor y el salto se hace una sola vez al soltar:
    // saltar en cada movimiento (60–120 veces por segundo) trababa VLC y la ventana, sobre todo en Windows.
    var dragFraction by remember { mutableStateOf<Float?>(null) }
    // La posición se lee aquí (LocalPositionMs): solo esta barra se recompone, una vez por segundo.
    val positionSec = currentPositionSec()
    val target = if (durationSec > 0) positionSec.toFloat() / durationSec else 0f
    // Se lee al dibujar: la barra avanza sin recomponer. Siempre al ritmo de las animaciones (no a 120 Hz):
    // avanza unos pocos píxeles por segundo y con `animateFloatAsState` pedía cada fotograma de la pantalla.
    val animated = animatePacedFloat(target, 900)
    val desk = Ui.isDesktop
    val showThumb = !desk || hovered
    val thinBar = Ui.theme.progressHeight < 8f
    // Onda como la de Android 13+: solo en barras finas (no en Casete ni Póster, de 8 y 12 dp) y sin "Reducir movimiento".
    val wavy = wavePlaying != null && thinBar
    val amplitude by animateFloatAsState(if (wavy && wavePlaying == true && !Ui.reduceMotion) 1f else 0f, tween(450))
    // La fase solo corre mientras la onda se ve (en pausa la amplitud es 0 y no hace falta redibujar).
    // Se lee al dibujar: la onda avanza sin recomponer la barra.
    val waveClock = rememberAnimationSeconds(wavy && amplitude > 0f)
    // Velocidad suavizada entre canciones; se lee al dibujar para no recomponer cada fotograma.
    val waveSpeed = animateFloatAsState(waveCyclesPerSecond(bpm), tween(600))
    // Último reloj [0] y fase acumulada [1] sin State: evita recomponer y mantiene la fase continua al cambiar de BPM.
    val wavePhase = remember { FloatArray(2) }
    fun at(x: Float, width: Int) = (x / width).coerceIn(0f, 1f)
    fun seek(f: Float) {
        if (durationSec > 0) onSeek((f * durationSec).toInt())
    }
    Canvas(
        modifier
            .fillMaxWidth()
            .height(maxOf(22.dp, barHeight + 8.dp))
            // Capa propia: la onda y el avance redibujan solo la barra, no toda la pantalla.
            .graphicsLayer()
            .hoverable(source)
            // El valor va de 5 en 5 %: así el lector de pantalla no lo repite cada segundo.
            .adjustable(
                "Progreso", (target * 20).toInt() / 20f,
                onStep = { if (durationSec > 0) onSeek((positionSec + it * 5).coerceIn(0, durationSec)) }, onSet = ::seek,
            )
            .pointerInput(durationSec) { detectTapGestures { seek(at(it.x, size.width)) } }
            .pointerInput(durationSec) {
                detectHorizontalDragGestures(
                    onDragStart = { dragFraction = at(it.x, size.width) },
                    onDragEnd = { dragFraction?.let(::seek); dragFraction = null },
                    onDragCancel = { dragFraction = null },
                ) { ch, _ -> ch.consume(); dragFraction = at(ch.position.x, size.width) }
            },
    ) {
        val h = barHeight.toPx()
        val y = size.height / 2 - h / 2
        val r = if (square) CornerRadius.Zero else CornerRadius(h)
        val w = size.width * (dragFraction ?: animated.value)
        if (wavy && amplitude > 0f) {
            val clock = waveClock.value
            val rawDt = clock - wavePhase[0]
            val dt = if (rawDt < 0f || rawDt > 0.5f) 0f else rawDt
            wavePhase[0] = clock
            val phase = (wavePhase[1] + dt * waveSpeed.value) % 1f
            wavePhase[1] = phase
            drawWave(w, h, amplitude, phase, Brush.horizontalGradient(c.fill, endX = w.coerceAtLeast(1f)), c.track, square)
            // Marca vertical en la posición, como la de Android.
            val tw = 4.dp.toPx(); val th = 16.dp.toPx()
            drawRoundRect(c.fill.last(), Offset(w - tw / 2, size.height / 2 - th / 2), Size(tw, th), if (square) CornerRadius.Zero else CornerRadius(tw / 2))
            return@Canvas
        }
        drawRoundRect(c.track, Offset(0f, y), Size(size.width, h), r)
        if (w > 0f) drawRoundRect(Brush.horizontalGradient(c.fill, endX = w.coerceAtLeast(1f)), Offset(0f, y), Size(w, h), r)
        if (showThumb && thinBar) {
            drawCircle(if (desk) c.ink else c.fill.last(), (if (desk) 6.dp else 7.dp).toPx(), Offset(w, size.height / 2))
        }
    }
}

/**
 * Parte escuchada como onda (seno de ~28 dp de largo y 3 dp de alto, como en la maqueta) y el resto recto.
 * [amplitude] 0…1 aplana la onda al pausar; [phase] 0…1 la hace avanzar.
 */
private fun DrawScope.drawWave(w: Float, stroke: Float, amplitude: Float, phase: Float, played: Brush, track: Color, square: Boolean) {
    val mid = size.height / 2
    val cap = if (square) StrokeCap.Butt else StrokeCap.Round
    val gap = 4.dp.toPx() * amplitude
    if (w + gap < size.width) drawLine(track, Offset(w + gap, mid), Offset(size.width, mid), stroke, cap)
    if (w <= 0f) return
    val length = 28.dp.toPx()
    val amp = 3.dp.toPx() * amplitude
    // La onda se suaviza en los últimos 8 dp para llegar recta a la marca.
    fun yAt(x: Float) = mid + kotlin.math.sin((x / length - phase) * 2f * kotlin.math.PI.toFloat()) * amp * ((w - x) / 8.dp.toPx()).coerceIn(0f, 1f)
    val path = Path().apply {
        moveTo(0f, yAt(0f))
        var x = 0f
        while (x < w) {
            x = minOf(x + 2.dp.toPx(), w)
            lineTo(x, yAt(x))
        }
    }
    drawPath(path, played, style = Stroke(width = stroke, cap = cap, join = StrokeJoin.Round))
}

/** Olas por segundo de la barra: una ola cada 2 pulsos. Sin BPM, el ritmo de siempre (una ola cada 1.6 s). */
fun waveCyclesPerSecond(bpm: Int?): Float {
    if (bpm == null || bpm <= 0) return 1f / 1.6f
    var b = bpm.toFloat()
    while (b < 70f) b *= 2f
    while (b > 140f) b /= 2f
    return b / 120f
}

/**
 * Tiempo actual de la canción. En Casete es el contador de una casetera ("01:05"): pastilla café con dígitos
 * mostaza en negrita y cifras tabulares.
 */
@Composable
fun PositionText(modifier: Modifier = Modifier) = PositionText(currentPositionSec(), modifier)

/** Tiempo que falta ("-1:03"), con la posición de [LocalPositionMs]. */
@Composable
fun RemainingText(durationSec: Int, modifier: Modifier = Modifier) {
    BasicText("-" + formatTime((durationSec - currentPositionSec()).coerceAtLeast(0)), style = Ui.type.caption, modifier = modifier, maxLines = 1)
}

@Composable
fun PositionText(sec: Int, modifier: Modifier = Modifier) {
    if (Ui.theme.timeStyle == TimeStyle.TAPE_COUNTER) {
        val s = sec.coerceAtLeast(0)
        BasicText(
            "${(s / 60).toString().padStart(2, '0')}:${(s % 60).toString().padStart(2, '0')}",
            style = Ui.type.caption.copy(color = Ui.colors.background, fontWeight = FontWeight.ExtraBold, fontSize = 13.sp, letterSpacing = .08.em),
            modifier = modifier.padding(top = 4.dp).clip(RoundedCornerShape(6.dp)).background(Ui.colors.ink).padding(horizontal = 8.dp, vertical = 2.dp),
            maxLines = 1,
        )
    } else BasicText(formatTime(sec), style = Ui.type.caption, modifier = modifier, maxLines = 1)
}

fun formatTime(sec: Int): String {
    val s = sec.coerceAtLeast(0)
    val mm = (s % 3600 / 60).toString()
    val ss = (s % 60).toString().padStart(2, '0')
    return if (s >= 3600) "${s / 3600}:${mm.padStart(2, '0')}:$ss" else "${s / 60}:$ss"
}

/** Segundos de subida (y de bajada) de cada barra del ecualizador mini, a velocidad 1. */
private val EqBarSeconds = floatArrayOf(.8f, .6f, 1f)

/** Ecualizador mini de 3 barras de 3 x 14 dp (spec §6). */
@Composable
fun Equalizer(playing: Boolean, modifier: Modifier = Modifier) {
    val c = Ui.colors
    // En pausa el reloj se detiene: si no, la ventana se redibujaría sin parar aunque las barras estén quietas.
    // Las barras leen el reloj al dibujar, sin recomponer.
    val clock = rememberAnimationSeconds(playing)
    val speed = c.speed
    Canvas(modifier.width(13.dp).height(14.dp)) {
        val w = 3.dp.toPx()
        val gap = 2.dp.toPx()
        EqBarSeconds.forEachIndexed { i, d ->
            // Sube y baja entre 0,3 y 1: d × velocidad segundos en cada sentido.
            val b = if (playing) .3f + .7f * (.5f - .5f * kotlin.math.cos(kotlin.math.PI.toFloat() * clock.value / (d * speed))) else .35f
            val h = size.height * b
            drawRect(c.accent, Offset(i * (w + gap), size.height - h), Size(w, h))
        }
    }
}

@Composable
fun Chip(text: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, icon: AuroraIcon? = null) {
    val c = Ui.colors
    val theme = Ui.theme
    val shape = Ui.shapes.chip
    val bw = Ui.shapes.borderWidth
    val ink = if (selected) c.chipOnInk else c.ink
    // Misma cadena de modificadores en ambos estados; la escala de pulsación va por fuera.
    Row(
        modifier
            .pressable(text, .95f, focusShape = shape, onClick = onClick)
            .clip(shape)
            .then(opaqueBase(if (selected) c.chipOn else c.surface))
            .background(if (selected) c.chipOn else c.surface)
            .border(if (bw > 0.dp) bw * .85f else 1.dp, if (selected) c.chipOn else c.surfaceBorder, shape)
            .padding(horizontal = if (theme.id == ThemeId.ESTADIO) 16.dp else 14.dp, vertical = if (Ui.isDesktop) 6.dp else 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (icon != null) Icon(icon, ink, size = 15.dp)
        BasicText(
            theme.label(text),
            style = Ui.type.label.copy(color = ink, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium),
            // Un chip nunca parte su texto: mide lo que mide (las filas de chips pasan a la línea siguiente).
            maxLines = 1, softWrap = false,
        )
    }
}

/** Subtítulo de sección con las mayúsculas del tema y el cuadrito naranja de Carbono. */
@Composable
fun SectionTitle(
    text: String,
    modifier: Modifier = Modifier,
    trailing: String? = null,
    top: Dp = if (Ui.isDesktop) 26.dp else 22.dp,
    onTrailingClick: (() -> Unit)? = null,
) {
    val theme = Ui.theme
    Row(modifier.fillMaxWidth().padding(top = top, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        if (theme.headingDecoration == HeadingDecoration.SQUARE_BEFORE) {
            Box(Modifier.size(8.dp).background(Ui.colors.accent))
            Spacer(Modifier.width(10.dp))
        }
        if (theme.headingDecoration == HeadingDecoration.LINE_AFTER) {
            // Bosque: línea de cobre de 28 × 2 dp a la derecha del subtítulo.
            Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                BasicText(theme.title(text), style = Ui.type.h2, modifier = Modifier.weight(1f, fill = false))
                Box(Modifier.padding(start = 10.dp).size(28.dp, 2.dp).background(Ui.colors.accent))
            }
        } else BasicText(theme.title(text), style = Ui.type.h2, modifier = Modifier.weight(1f))
        if (trailing != null) {
            val press = if (onTrailingClick != null) Modifier.pressable(trailing, .95f, onClick = onTrailingClick) else Modifier
            BasicText(
                trailing,
                style = Ui.type.caption.copy(fontWeight = FontWeight.SemiBold),
                modifier = press.padding(start = 8.dp, top = 4.dp, bottom = 4.dp),
            )
        }
    }
}

/** Etiquetas técnicas bajo el título (Carbono): BPM, formato y calidad. */
@Composable
fun TechBadges(bpm: Int?, format: String?, bitrateKbps: Int?, modifier: Modifier = Modifier) {
    val c = Ui.colors
    val items = listOfNotNull("${bpm ?: 100} BPM", format, bitrateKbps?.let { "$it kbps" })
    Row(modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        items.forEachIndexed { i, s ->
            val col = if (i == 0) c.accent else c.mute
            BasicText(
                s, style = Ui.type.caption.copy(fontFamily = Ui.type.h1.fontFamily, color = col),
                modifier = Modifier.border(1.dp, if (i == 0) c.accent else c.surfaceBorder, RoundedCornerShape(1.dp))
                    .padding(horizontal = 7.dp, vertical = 2.dp),
            )
        }
    }
}

/** Avatar circular con iniciales; tocarlo abre Ajustes. */
@Composable
fun Avatar(initials: String, onClick: () -> Unit, size: Dp = if (Ui.isDesktop) 34.dp else 40.dp) {
    val c = Ui.colors
    val shape = if (Ui.theme.id == ThemeId.POSTER || Ui.theme.id == ThemeId.CARBONO) RectangleShape else CircleShape
    Box(
        Modifier.size(size).pressable("Ajustes", onClick = onClick).clip(shape).background(c.accent),
        contentAlignment = Alignment.Center,
    ) { BasicText(initials, style = Ui.type.caption.copy(color = c.onAccent, fontWeight = FontWeight.Bold)) }
}

/**
 * Selector "Canción | Video" del reproductor. "Canción" muestra portada y letra mientras el video sigue sonando
 * (segundo plano); "Video" muestra la imagen. Si la pista no tiene video, "Video" aparece deshabilitado.
 */
@Composable
fun SongVideoSwitch(showingVideo: Boolean, hasVideo: Boolean, onSong: () -> Unit, onVideo: () -> Unit, modifier: Modifier = Modifier) {
    val c = Ui.colors
    val shape = Ui.shapes.chip
    Row(modifier.clip(shape).background(c.surface).border(1.dp, c.surfaceBorder, shape).padding(3.dp)) {
        listOf(false, true).forEach { video ->
            val on = video == showingVideo
            val enabled = !video || hasVideo
            val label = if (video) (if (hasVideo) "Video" else "Sin video") else "Canción"
            Box(
                Modifier.clip(shape).background(if (on) c.chipOn else Color.Transparent)
                    .then(if (enabled) Modifier.pressable(label, .96f) { if (video) onVideo() else onSong() } else Modifier)
                    .padding(horizontal = 14.dp, vertical = 5.dp),
            ) {
                BasicText(
                    Ui.theme.label(label),
                    style = Ui.type.label.copy(
                        color = when { on -> c.chipOnInk; enabled -> c.ink; else -> c.mute.copy(alpha = .6f) },
                        fontWeight = if (on) FontWeight.Bold else FontWeight.Medium,
                    ),
                )
            }
        }
    }
}
