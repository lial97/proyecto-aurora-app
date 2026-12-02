package app.aurora

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import androidx.compose.ui.graphics.asAndroidBitmap
import app.aurora.domain.Track
import app.aurora.platform.AndroidPlatform
import app.aurora.platform.createPlatformServices
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

/**
 * Estado de Aurora para todo el proceso de Android. No depende de la pantalla: lo usan la actividad,
 * el servicio de reproducción (notificación, bloqueo, auriculares) y los widgets.
 * Así, cerrar la app desde Recientes no detiene la cola ni los botones de la notificación.
 */
object AuroraRuntime {
    @Volatile private var current: AppState? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    /** Crea el estado la primera vez (siempre en el hilo principal). */
    fun get(context: Context): AppState {
        current?.let { return it }
        AndroidPlatform.init(context)
        val s = AppState(scope, createPlatformServices())
        current = s
        (s.platform.mediaEngine as? app.aurora.player.Media3Engine)?.artworkLoader = { id -> artworkFor(s, id) }
        app.aurora.widget.WidgetUpdater.start(context, s, scope)
        return s
    }

    /** El estado, solo si ya existe (los widgets lo usan para saber si algo puede estar sonando). */
    fun peek(): AppState? = current

    /** Lado de las portadas que se envían al sistema (Android toma de ahí los colores de la tarjeta). */
    const val ARTWORK_PX = 512

    /** Portada cuadrada de 512 px en JPEG para la notificación y el bloqueo; la de Aurora si la pista no tiene. */
    private suspend fun artworkFor(state: AppState, trackId: String?): ByteArray {
        val track: Track? = trackId?.let { id -> state.player.state.value.queue.firstOrNull { it.id == id } ?: state.library.state.value.tracks.firstOrNull { it.id == id } }
        val img = track?.let { runCatching { state.covers.get(it) }.getOrNull() }
        return withContext(Dispatchers.Default) {
            img?.let { square(it.asAndroidBitmap()) }?.let(::jpeg) ?: defaultArtwork
        }
    }

    /** Recorte cuadrado centrado, escalado a [ARTWORK_PX]. */
    fun square(src: Bitmap, px: Int = ARTWORK_PX): Bitmap {
        val side = minOf(src.width, src.height)
        val crop = Bitmap.createBitmap(src, (src.width - side) / 2, (src.height - side) / 2, side, side)
        return if (side == px) crop else Bitmap.createScaledBitmap(crop, px, px, true)
    }

    fun jpeg(b: Bitmap, quality: Int = 88): ByteArray = ByteArrayOutputStream().also { b.compress(Bitmap.CompressFormat.JPEG, quality, it) }.toByteArray()

    /** Imagen por defecto de Aurora (nunca un hueco vacío): la marca, noche y las tres ondas de aurora. */
    val defaultArtwork: ByteArray by lazy {
        val px = ARTWORK_PX
        val b = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        c.drawColor(0xFF0B1120.toInt())
        val k = px / 100f
        val stars = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFEEF2F8.toInt() }
        listOf(Triple(22f, 22f, 1.2f), Triple(74f, 16f, .9f), Triple(84f, 28f, 1.1f), Triple(40f, 14f, .7f)).forEach { (x, y, r) -> c.drawCircle(x * k, y * k, r * k, stars) }
        // Las mismas curvas del logo (viewBox 100 x 100), con el degradado verde, cielo y violeta.
        val waves = listOf(
            Triple(floatArrayOf(12f, 52f, 26f, 34f, 42f, 62f, 58f, 42f, 74f, 22f, 82f, 26f, 88f, 32f), 4f, 128),
            Triple(floatArrayOf(12f, 64f, 28f, 44f, 44f, 76f, 62f, 52f, 80f, 28f, 84f, 38f, 88f, 44f), 7f, 255),
            Triple(floatArrayOf(12f, 76f, 30f, 58f, 46f, 86f, 64f, 64f, 82f, 42f, 84f, 54f, 88f, 58f), 4.5f, 180),
        )
        waves.forEach { (p, w, alpha) ->
            val path = android.graphics.Path().apply {
                moveTo(p[0] * k, p[1] * k)
                cubicTo(p[2] * k, p[3] * k, p[4] * k, p[5] * k, p[6] * k, p[7] * k)
                cubicTo(p[8] * k, p[9] * k, p[10] * k, p[11] * k, p[12] * k, p[13] * k)
            }
            c.drawPath(path, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE; strokeWidth = w * k; strokeCap = Paint.Cap.ROUND; this.alpha = alpha
                shader = LinearGradient(12 * k, 0f, 88 * k, 0f, intArrayOf(0xFF5EF0B4.toInt(), 0xFF5FC8FF.toInt(), 0xFF9B7BFF.toInt()), floatArrayOf(0f, .5f, 1f), Shader.TileMode.CLAMP)
            })
        }
        jpeg(b, 90)
    }
}
