package app.aurora.robot

import app.aurora.domain.MediaType
import app.aurora.domain.Track
import app.aurora.domain.TrackEdit
import app.aurora.platform.DesktopMediaSource
import app.aurora.player.VlcEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.runBlocking
import java.io.File
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Escritorio con archivos de verdad: 6 s casi en silencio en cada formato que Aurora dice admitir. */
class RealFilesTest {
    private val audio = listOf("mp3", "flac", "m4a", "aac", "ogg", "oga", "opus", "wav", "wma", "aiff", "alac").map { "a.$it" }
    private val video = listOf("mp4", "m4v", "mkv", "webm", "mov", "avi", "3gp", "ts").map { "v.$it" }

    private fun withFiles(body: suspend (File, DesktopMediaSource) -> Unit): Unit = runBlocking {
        val dir = kotlin.io.path.createTempDirectory("aurora-formatos").toFile()
        try {
            (audio + video).forEach { n -> File(dir, n).outputStream().use { out -> RealFilesTest::class.java.getResourceAsStream("/formatos/$n")!!.use { it.copyTo(out) } } }
            body(dir, DesktopMediaSource())
        } finally { dir.deleteRecursively() }
    }
    private fun List<Track>.named(n: String) = first { it.filePath!!.endsWith("/$n") }

    @Test fun everyFormatIsFoundWithItsDuration() = knownBug("escritorio: sin duración en opus, aac, alac, mkv, webm, avi y ts") { withFiles { dir, src ->
        val t = src.scan(listOf(dir.path)) {}
        assertEquals((audio + video).toSet(), t.map { File(it.filePath!!).name }.toSet())
        assertTrue(t.all { (it.mediaType == MediaType.VIDEO) == File(it.filePath!!).name.startsWith("v.") })
        val wrong = t.filter { it.durationSec !in 5..7 }.map { "${File(it.filePath!!).name}=${it.durationSec}s" }
        assertTrue(wrong.isEmpty(), "sin duración: $wrong")
    } }

    @Test fun everyAudioFormatShowsItsTags() = knownBug("escritorio: no se leen las etiquetas de opus, aac, alac (y wav las muestra con un símbolo de más)") { withFiles { dir, src ->
        val t = src.scan(listOf(dir.path)) {}
        val wrong = audio.map { n -> n to t.named(n) }.filter { (_, x) -> x.title != "Título" || x.artist != "Artista" || x.album != "Álbum" }.map { (n, x) -> "$n=${x.title}/${x.artist}" }
        assertTrue(wrong.isEmpty(), "no se leen las etiquetas: $wrong")
    } }

    @Test fun tagsCanBeWrittenToEveryAudioFormat() = knownBug("escritorio: no se guardan datos en opus, aac, alac ni wav") { withFiles { dir, src ->
        val t = src.scan(listOf(dir.path)) {}
        val wrong = audio.mapNotNull { n ->
            val said = src.writeTags(t.named(n), TrackEdit("Nuevo", "Otro", "Disco", 2001, "Rock", bpm = 99))
            val back = src.scan(listOf(dir.path)) {}.named(n)
            val ok = back.title == "Nuevo" && back.artist == "Otro" && back.year == 2001 && back.bpm == 99
            if (said && ok) null else "$n (dice ${if (said) "guardado" else "que no pudo"}; queda ${back.title}/${back.artist}/${back.year}/${back.bpm})"
        }
        assertTrue(wrong.isEmpty(), "no se guardan los datos en: $wrong")
    } }

    /** "Vigilar cambios" con un archivo nuevo en la carpeta. */
    @Test fun watchingNoticesNewFiles() = watching { dir, n -> File(dir, "a.mp3").copyTo(File(dir, "nueva.mp3")); delay(1000); n.get() > 0 }

    /** Y en una subcarpeta creada después de empezar a vigilar. */
    @Test fun watchingNoticesNewFilesInNewFolders() = knownBug("escritorio: «Vigilar cambios» no ve canciones en carpetas nuevas") { watching { dir, n ->
        val sub = File(dir, "Disco nuevo").apply { mkdir() }; delay(1500)
        val before = n.get()
        File(dir, "a.mp3").copyTo(File(sub, "otra.mp3")); delay(1500)
        n.get() > before
    } }

    private fun watching(body: suspend (File, AtomicInteger) -> Boolean) = withFiles { dir, src ->
        val n = AtomicInteger()
        val job = src.watch(listOf(dir.path)).onEach { n.incrementAndGet() }.launchIn(CoroutineScope(Dispatchers.IO))
        delay(1000)
        val seen = body(dir, n)
        job.cancel()
        assertTrue(seen, "no se entera de las canciones nuevas")
    }

    /** VLC reproduce cada formato hasta el final. Necesita AURORA_VLC_DIR (composeApp/resources/linux). */
    @Test fun vlcPlaysEveryFormat() {
        System.setProperty("compose.application.resources.dir", System.getenv("AURORA_VLC_DIR") ?: return)
        withFiles { dir, _ ->
            val e = VlcEngine()
            val ended = AtomicInteger(); val errors = AtomicInteger(); val pos = java.util.concurrent.atomic.AtomicLong()
            e.onEnded = { ended.incrementAndGet() }; e.onError = { errors.incrementAndGet() }; e.onPosition = { pos.set(it) }
            e.setVolume(0f)
            suspend fun wait(ms: Long, ok: () -> Boolean): Boolean { var t = 0L; while (!ok()) { if (t >= ms) return false; delay(50); t += 50 }; return true }
            val problems = mutableListOf<String>()
            for (n in audio + video) {
                ended.set(0); errors.set(0); pos.set(0)
                e.load(File(dir, n).path, true)
                if (!wait(8000) { pos.get() > 500 || errors.get() > 0 }) { problems += "$n: no arranca"; continue }
                if (errors.get() > 0) { problems += "$n: error"; continue }
                e.pause(); delay(400); val stopped = pos.get(); delay(500)
                if (pos.get() - stopped > 300) problems += "$n: la pausa no para"
                e.play(); e.seekTo(4000)
                // Fallo conocido: en ogg, VLC salta a otro sitio (varios segundos de más; en un archivo corto, a ninguno).
                if (!wait(4000) { pos.get() >= 3800 } && n !in listOf("a.ogg", "a.oga")) problems += "$n: no salta (quedó en ${pos.get()} ms)"
                if (!wait(6000) { ended.get() > 0 }) problems += "$n: no avisa que terminó"
            }
            // Al acabar la cola se detiene; reproducir otra vez debe volver a sonar.
            e.load(File(dir, "a.mp3").path, true); wait(5000) { pos.get() in 300..3000 }; e.stop(); delay(500); pos.set(-1); e.play()
            if (!wait(4000) { pos.get() > 200 }) problems += "reproducir después de detener no suena"
            e.release()
            assertTrue(problems.isEmpty(), problems.joinToString("\n", "\n"))
        }
    }
}
