package app.aurora.robot

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerButtons
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import app.aurora.App
import app.aurora.AppState
import app.aurora.domain.MediaType
import app.aurora.domain.Track
import app.aurora.domain.TrackEdit
import app.aurora.domain.UNKNOWN_ALBUM
import app.aurora.domain.UNKNOWN_ARTIST
import app.aurora.platform.HttpClient
import app.aurora.platform.KeyValueStore
import app.aurora.platform.MediaSource
import app.aurora.platform.PlatformServices
import app.aurora.platform.ScanProgress
import app.aurora.player.MediaEngine
import app.aurora.player.MediaMeta
import app.aurora.player.VideoOutput
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Motor falso con las reglas del de Android (Media3): `stop` quita la canción, y `play` sin canción cargada o tras un
 * error no hace sonar nada. [sounding] dice si de verdad sonaría algo.
 */
class RobotEngine : MediaEngine, VideoOutput {
    val calls = CopyOnWriteArrayList<String>()
    @Volatile var loaded: String? = null
    @Volatile var wantsPlay = false
    @Volatile var failed = false
    val sounding: Boolean get() = loaded != null && wantsPlay && !failed
    var broken: Set<String> = emptySet()
    override val available = true
    override fun load(path: String, play: Boolean, startMs: Long, meta: MediaMeta?) {
        calls += "load"; loaded = path; wantsPlay = play; failed = path in broken
        if (failed) onError("No se pudo reproducir este archivo")
    }
    override fun play() { calls += "play"; wantsPlay = true }
    override fun pause() { calls += "pause"; wantsPlay = false }
    override fun seekTo(ms: Long) { calls += "seek" }
    override fun setSpeed(speed: Float) { calls += "speed $speed" }
    override fun stop() { calls += "stop"; loaded = null; failed = false }
    override fun setVolume(volume: Float) { calls += "volume $volume" }
    override val video: VideoOutput get() = this
    override var onPosition: (Long) -> Unit = {}
    override var onDuration: (Long) -> Unit = {}
    override var onEnded: () -> Unit = {}
    override var onError: (String) -> Unit = {}
    override var onNotice: (String?) -> Unit = {}
    override fun release() {}
    override val frame: StateFlow<ImageBitmap?> = MutableStateFlow(null)
    override val videoSize: StateFlow<Pair<Int, Int>?> = MutableStateFlow(1920 to 1080)
    override fun attach() {}
    override fun detach() {}
    override fun setEnabled(enabled: Boolean) { calls += "video $enabled" }
}

/** Biblioteca de ejemplo: canciones y videos con nombres largos, raros y datos que faltan. */
class RobotMedia(private val count: Int = 40) : MediaSource {
    val actions = CopyOnWriteArrayList<String>()
    private val odd = listOf(
        "Una canción con un nombre larguísimo que no cabe en ninguna pantalla por más ancha que sea la ventana",
        "¿Y tú? \"Quizás\" & <algo> 100%", "🎵 Emoji 🎶", "日本語の歌", "00000", "a",
    )
    override fun defaultFolders() = emptyList<String>()
    override val canPickFolder = true
    override suspend fun pickFolder(): String? { actions += "elegir carpeta"; return null }
    override suspend fun candidateFolders() = emptyList<String>()
    override suspend fun scan(folders: List<String>, onProgress: (ScanProgress) -> Unit) = (0 until count).map { i ->
        Track(
            "/m/$i.mp3", odd.getOrNull(i) ?: "${'A' + i % 26} canción $i", if (i % 11 == 4) UNKNOWN_ARTIST else "Artista ${i % 7}",
            if (i % 11 == 4) UNKNOWN_ALBUM else "Álbum ${i % 5}", if (i == 5) 0 else 180 + i, MediaType.AUDIO,
            bpm = (80 + i).takeIf { i % 3 == 0 }, genre = listOf("Salsa", "Rock", "Balada", "Reggaeton")[i % 4].takeIf { i % 5 != 0 },
            year = (1980 + i).takeIf { i % 2 == 0 }, dateAddedMs = 1_700_000_000_000 + i * 1000L, filePath = "/m/$i.mp3",
        )
    } + (0 until 4).map { i -> Track("/v/$i.mp4", "Video $i", if (i == 0) UNKNOWN_ARTIST else "Artista $i", UNKNOWN_ALBUM, 200, MediaType.VIDEO, filePath = "/v/$i.mp4") }
    override suspend fun loadCover(track: Track): ImageBitmap? = null
    override suspend fun writeTags(track: Track, edit: TrackEdit): Boolean { actions += "escribir etiquetas"; return true }
    override suspend fun deleteFile(track: Track): Boolean { actions += "borrar"; return true }
}

class RobotStore(private val map: java.util.concurrent.ConcurrentHashMap<String, String> = java.util.concurrent.ConcurrentHashMap()) : KeyValueStore {
    override fun get(key: String) = map[key]
    override fun put(key: String, value: String?) { if (value == null) map.remove(key) else map[key] = value }
    fun snapshot(): Map<String, String> = map.toMap()
}

/** La app completa, dibujada fuera de pantalla, con dedos y teclado simulados. */
@OptIn(ExperimentalComposeUiApi::class, InternalComposeUiApi::class)
class Robot(
    private val w: Int, private val h: Int, val desktop: Boolean, fontScale: Float = 1f, theme: String = "AURORA",
    onboarding: Int? = null, folders: Boolean = true, val media: RobotMedia = RobotMedia(), extra: Map<String, String> = emptyMap(),
    val store: RobotStore = RobotStore(),
) : AutoCloseable {
    val engine = RobotEngine()
    val errors = CopyOnWriteArrayList<Throwable>()
    val links = CopyOnWriteArrayList<String>()
    lateinit var app: AppState
    private var t = 0L
    private val oldHandler = Thread.getDefaultUncaughtExceptionHandler()
    private val scene: ImageComposeScene

    init {
        Thread.setDefaultUncaughtExceptionHandler { _, e -> errors += e }
        store.put("tema", theme)
        if (onboarding == null) { store.put("bienvenida_lista", "1") } else { store.put("bienvenida_lista", "0"); store.put("bienvenida_paso", "$onboarding") }
        store.put("carpetas", if (folders) "/m" else ""); store.put("carpetas_video", if (folders) "/v" else "")
        extra.forEach { (k, v) -> store.put(k, v) }
        val services = PlatformServices(if (desktop) "Escritorio" else "Android", desktop, store, media, engine, http = HttpClient { _, _ -> null }, openUrl = { links += it; true })
        scene = ImageComposeScene(w, h, Density(1f, fontScale)) { App(services) { app = it } }
        frames(20)
        waitFor(3000) { !folders || app.library.state.value.scannedOnce }
        frames(40)
    }

    fun frames(n: Int = 30) = repeat(n) { scene.render(t).close(); t += 16_000_000; if (it % 4 == 0) Thread.sleep(1) }

    fun waitFor(ms: Long = 2000, ok: () -> Boolean): Boolean {
        val end = System.currentTimeMillis() + ms
        while (!ok()) { if (System.currentTimeMillis() > end) return false; frames(1); Thread.sleep(2) }
        return true
    }

    fun nodes(): List<SemanticsNode> = scene.semanticsOwners.flatMap { it.getAllSemanticsNodes(mergingEnabled = false) }
    fun label(n: SemanticsNode): String = n.config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString(" ")?.takeIf { it.isNotBlank() }
        ?: texts(n).joinToString(" ")
    private fun texts(n: SemanticsNode): List<String> = n.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } + n.children.flatMap(::texts)

    /** Controles que se pueden tocar y cuyo centro está a la vista. */
    fun clickables(): List<SemanticsNode> = nodes().filter { n ->
        n.config.getOrNull(SemanticsActions.OnClick) != null && n.config.getOrNull(SemanticsProperties.Disabled) == null &&
            n.boundsInRoot.let { it.width > 0 && it.height > 0 && it.center.x in 0f..w.toFloat() && it.center.y in 0f..h.toFloat() }
    }

    fun find(label: String): SemanticsNode? = clickables().lastOrNull { this.label(it) == label } ?: clickables().lastOrNull { this.label(it).startsWith(label) }

    fun tap(label: String) = tap(find(label) ?: error("No se encontró «$label». Hay: ${clickables().map(::label).distinct()}"))
    fun tap(n: SemanticsNode) = tap(n.boundsInRoot.center)
    fun tap(at: Offset) {
        fun send(type: PointerEventType, down: Boolean) {
            if (desktop) scene.sendPointerEvent(type, at, timeMillis = t / 1_000_000, buttons = PointerButtons(isPrimaryPressed = down), button = PointerButton.Primary)
            else scene.sendPointerEvent(type, at, timeMillis = t / 1_000_000, type = PointerType.Touch)
            frames(2)
        }
        if (desktop) { scene.sendPointerEvent(PointerEventType.Move, at, timeMillis = t / 1_000_000); frames(1) }
        send(PointerEventType.Press, true); send(PointerEventType.Release, false)
        frames(45)
    }

    fun key(k: Key) { scene.sendKeyEvent(KeyEvent(k, KeyEventType.KeyDown)); scene.sendKeyEvent(KeyEvent(k, KeyEventType.KeyUp)); frames(30) }

    /** Desplaza lo que haya en el centro hasta que [label] aparezca a la vista. */
    fun scrollTo(label: String): Boolean {
        repeat(40) {
            find(label)?.let { n -> if (n.boundsInRoot.center.y in h * .12f..h * .78f) return true }
            scene.sendPointerEvent(PointerEventType.Scroll, Offset(w * .55f, h * .5f), scrollDelta = Offset(0f, 2f)); frames(6)
        }
        return find(label) != null
    }

    fun scrollPage() {
        repeat(5) { scene.sendPointerEvent(PointerEventType.Scroll, Offset(w * .55f, h * .5f), scrollDelta = Offset(0f, 3f)); frames(5) }
        frames(10)
    }

    /** Todo lo que un toque puede cambiar: textos, estados, avisos, ajustes y órdenes al motor. */
    fun fingerprint(): String {
        val ui = nodes().joinToString("\n") { n ->
            listOf(
                n.config.getOrNull(SemanticsProperties.ContentDescription), n.config.getOrNull(SemanticsProperties.Text)?.map { it.text },
                n.config.getOrNull(SemanticsProperties.ToggleableState), n.config.getOrNull(SemanticsProperties.Selected),
                n.config.getOrNull(SemanticsProperties.StateDescription), n.config.getOrNull(SemanticsProperties.Focused), n.config.getOrNull(SemanticsProperties.EditableText)?.text,
                n.boundsInRoot.let { "${it.left.toInt()},${it.top.toInt()},${it.width.toInt()}" },
            ).toString()
        }
        val p = app.player.state.value.copy(positionMs = 0, positionSec = 0)
        return listOf(ui, p, app.dialog, app.toast, store.snapshot().toSortedMap(), engine.calls.size, links.size, media.actions.size).joinToString("\n")
    }

    /** Textos que no caben: se cortan sin "…" o tapan a otros. */
    fun clippedTexts(): List<String> = nodes().mapNotNull { n ->
        val out = mutableListOf<TextLayoutResult>()
        n.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(out)
        val r = out.firstOrNull() ?: return@mapNotNull null
        val text = r.layoutInput.text.text
        val b = n.boundsInRoot
        if (text.isBlank() || b.width <= 0 || b.height <= 0) return@mapNotNull null
        val ellipsis = r.layoutInput.overflow == androidx.compose.ui.text.style.TextOverflow.Ellipsis
        // 2 px de margen: por redondeo, casi todo texto "desborda" una fracción de píxel.
        val wide = (0 until r.lineCount).maxOf { r.getLineRight(it) - r.getLineLeft(it) } - b.width > 2
        val tall = r.multiParagraph.height - b.height > 2 && b.bottom < h - 1 && b.top > 1
        if (!ellipsis && (wide || tall)) "«${text.take(50)}» (${if (wide) "ancho" else "alto"})" else null
    }.distinct()

    /** Campos de texto sin nombre (un lector de pantalla solo diría "cuadro de edición"). */
    fun namelessFields(): Int = nodes().count { n ->
        n.config.getOrNull(SemanticsProperties.EditableText) != null && n.config.getOrNull(SemanticsProperties.ContentDescription).isNullOrEmpty()
    }

    fun snap(file: File) { file.parentFile.mkdirs(); file.writeBytes(scene.render(t).encodeToData(EncodedImageFormat.PNG)!!.bytes) }

    override fun close() {
        try { scene.close() } catch (e: Throwable) { errors += IllegalStateException("al cerrar la pantalla", e) }
        Thread.setDefaultUncaughtExceptionHandler(oldHandler)
        // Cada escena deja memoria nativa que Java no cuenta.
        if (++closed % 5 == 0) System.gc()
    }

    private companion object { var closed = 0 }
}

/**
 * Un fallo ya encontrado y sin arreglar: la prueba describe lo correcto y no rompe la suite mientras siga fallando.
 * Cuando se arregla, avisa para quitar la marca. Con AURORA_FALLOS=1 fallan de verdad (para verlos o arreglarlos).
 */
fun knownBug(what: String, body: () -> Unit) {
    if (System.getenv("AURORA_FALLOS") != null) return body()
    try { body() } catch (e: AssertionError) { println("FALLO CONOCIDO: $what"); return }
    throw AssertionError("Ya funciona: quita knownBug de «$what» y bórralo de docs/PRUEBAS.md")
}
