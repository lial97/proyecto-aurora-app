package app.aurora

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.Density
import app.aurora.data.SettingsRepository
import app.aurora.domain.MediaType
import app.aurora.domain.Track
import app.aurora.platform.MediaSource
import app.aurora.platform.MemoryStore
import app.aurora.platform.PlatformServices
import app.aurora.platform.ScanProgress
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/** Gestos del celular: deslizar la portada, bajar el reproductor e índice A–Z. Con AURORA_SHOTS=/ruta guarda capturas. */
@OptIn(ExperimentalComposeUiApi::class, InternalComposeUiApi::class)
class MobileGesturesTest {
    private object Songs : MediaSource {
        private val genres = listOf("Salsa", "Ranchera", "Reggaeton", "Rock en español", "Balada", "Merengue")
        override fun defaultFolders() = listOf("/musica")
        override val canPickFolder = false
        override suspend fun pickFolder(): String? = null
        override suspend fun candidateFolders() = emptyList<String>()
        override suspend fun scan(folders: List<String>, onProgress: (ScanProgress) -> Unit) = (0 until 26 * 4).map { i ->
            Track("/m/$i.mp3", "${'A' + i / 4} canción $i", "Artista ${i % 9}", "Álbum ${i % 12}", 200, MediaType.AUDIO, filePath = "/m/$i.mp3", genre = genres[i % 6])
        }
        override suspend fun loadCover(track: Track) = null
    }

    private val d = 2f
    private lateinit var app: AppState
    private lateinit var scene: ImageComposeScene
    private var t = 0L

    private fun frames(n: Int = 30) = repeat(n) { scene.render(t); t += 16_000_000; Thread.sleep(2) }

    private fun start(fontScale: Float = 1f) {
        val store = MemoryStore().apply {
            put(SettingsRepository.KEY_THEME, "BOREAL"); put("bienvenida_lista", "1"); put("carpetas", "/musica"); put("carpetas_video", "")
            put("busquedas_recientes", "juan luis guerra\nbachata rosa")
        }
        scene = ImageComposeScene((400 * d).toInt(), (860 * d).toInt(), Density(d, fontScale)) { App(PlatformServices("Prueba", false, store, Songs, null)) { app = it } }
        frames(120)
    }

    private fun drag(x1: Float, y1: Float, x2: Float, y2: Float, steps: Int = 12, hold: () -> Unit = {}) {
        fun send(type: PointerEventType, x: Float, y: Float) { scene.sendPointerEvent(type, Offset(x * d, y * d), timeMillis = t / 1_000_000, type = PointerType.Touch); frames(1) }
        send(PointerEventType.Press, x1, y1)
        for (i in 1..steps) send(PointerEventType.Move, x1 + (x2 - x1) * i / steps, y1 + (y2 - y1) * i / steps)
        hold()
        send(PointerEventType.Release, x2, y2)
        frames(60)
    }

    private fun nodes() = scene.semanticsOwners.flatMap { it.getAllSemanticsNodes(mergingEnabled = false) }
    private fun find(label: String) = nodes().lastOrNull { n -> label in n.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() }
    private fun center(label: String) = (find(label) ?: error("No se encontró \"$label\"")).boundsInRoot.center.let { Offset(it.x / d, it.y / d) }
    private fun tap(label: String) = center(label).let { drag(it.x, it.y, it.x, it.y, 1) }
    private fun snap(name: String) {
        val dir = System.getProperty("aurora.shots")?.let { File(it).apply { mkdirs() } } ?: return
        File(dir, "gestos-$name.png").writeBytes(scene.render(t).encodeToData(EncodedImageFormat.PNG)!!.bytes)
    }

    @Test fun playerSwipesAndPullsDown() {
        start()
        val songs = app.library.state.value.tracks
        app.play(songs, 3); frames()
        app.requestPlayer(); frames(80)
        snap("reproductor")
        drag(300f, 220f, 90f, 225f)
        assertEquals(4, app.player.state.value.index, "a la izquierda, la siguiente")
        app.player.seekTo(50)
        drag(90f, 220f, 300f, 225f)
        assertEquals(3, app.player.state.value.index, "a la derecha, la anterior aunque ya haya avanzado")
        drag(200f, 220f, 180f, 222f)
        assertEquals(3, app.player.state.value.index, "un movimiento corto no cambia")
        // Bajar poco y volver: sigue abierto. Bajar bastante: se cierra.
        drag(200f, 420f, 200f, 480f, 20)
        assertTrue(find("Cerrar reproductor") != null)
        drag(200f, 400f, 200f, 720f, 20) { snap("bajando") }
        frames(60)
        assertFalse(find("Cerrar reproductor") != null, "bajar cierra el reproductor")
        assertEquals(3, app.player.state.value.index)
        scene.close()
    }

    @Test fun indexJumpsWhileDragging() {
        start()
        tap("Biblioteca")
        snap("biblioteca")
        val a = center("Ir a A"); val m = center("Ir a M")
        assertNotEquals(a.y, m.y)
        drag(a.x, a.y, m.x, m.y, 14) { frames(4); snap("indice") }
        val titles = nodes().flatMap { it.config.getOrNull(SemanticsProperties.Text).orEmpty() }.map { it.text }
        assertTrue(titles.any { it.startsWith("M canción") }, "la lista saltó a la M")
        assertFalse(titles.any { it.startsWith("A canción") })
        tap("Buscar"); frames(40)
        snap("buscar")
        scene.close()
    }

    @Test fun largeTextFits() {
        start(1.6f)
        tap("Biblioteca"); snap("biblioteca-grande")
        app.play(app.library.state.value.tracks, 3); app.requestPlayer(); frames(90); snap("reproductor-grande")
        assertTrue(find("Siguiente") != null)
        scene.close()
    }

    @Test fun recentSearches() {
        start()
        app.rememberSearch("  Salsa "); app.rememberSearch("JUAN LUIS GUERRA"); app.rememberSearch("a")
        assertEquals(listOf("JUAN LUIS GUERRA", "Salsa", "bachata rosa"), app.recentSearches)
        app.forgetSearch("Salsa"); assertEquals(2, app.recentSearches.size)
        app.forgetSearch(null); assertTrue(app.recentSearches.isEmpty())
        scene.close()
    }
}
