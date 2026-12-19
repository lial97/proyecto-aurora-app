package app.aurora.data

import app.aurora.AppState
import app.aurora.domain.MediaType
import app.aurora.domain.Track
import app.aurora.domain.TrackEdit
import app.aurora.domain.UNKNOWN_ARTIST
import app.aurora.platform.HttpClient
import app.aurora.platform.HttpResponse
import app.aurora.platform.MediaSource
import app.aurora.platform.MemoryStore
import app.aurora.platform.PlatformServices
import app.aurora.platform.ScanProgress
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Corrección automática: ritmo, sin conexión, no repetir, deshacer y respeto por lo que hace el usuario. */
@OptIn(ExperimentalCoroutinesApi::class)
class AutoFixQueueTest {
    private val hit = """{"recordings":[{"id":"r","score":100,"title":"Amor eterno","length":200000,"artist-credit":[{"name":"Juan Gabriel"}],
        "releases":[{"id":"d","title":"Recuerdos II","date":"1984","status":"Official"}]}]}"""

    private fun song(id: String) = Track(id, "Juan Gabriel", "Amor Eterno", "Álbum desconocido", 200, filePath = "/m/$id/Juan Gabriel - Amor Eterno.mp3", artistFromName = true)

    private class Source(val tracks: List<Track>) : MediaSource {
        var fileWrites = 0
        override fun defaultFolders() = listOf("/m")
        override val canPickFolder = false
        override suspend fun pickFolder(): String? = null
        override suspend fun candidateFolders() = emptyList<String>()
        override suspend fun scan(folders: List<String>, onProgress: (ScanProgress) -> Unit) = tracks
        override suspend fun loadCover(track: Track) = null
        override suspend fun writeTags(track: Track, edit: TrackEdit): Boolean { fileWrites++; return true }
    }

    /** Corre la cola sola con [songs] y devuelve lo aplicado y lo dejado por revisar. */
    private fun TestScope.queue(repo: AutoFixRepository, songs: List<Track>, applied: MutableList<String>, review: MutableList<String>) = backgroundScope.launch {
        repo.run(0, next = { songs.firstOrNull { repo.status(it.id) == null } ?: awaitCancellation() },
            apply = { t, _ -> repo.markFixed(t, null); applied += t.id },
            review = { repo.mark(it.id, AutoFixStatus.REVIEW); review += it.id })
    }

    @Test fun oneSongPerMinute() = runTest {
        val repo = AutoFixRepository(MemoryStore(), MetadataRepository(HttpClient { _, _ -> HttpResponse(200, hit) }))
        val done = mutableListOf<String>(); val review = mutableListOf<String>()
        val numbers = Track("n", "00000", UNKNOWN_ARTIST, "", 200, filePath = "/m/00000.mp3")
        queue(repo, listOf(numbers, song("a"), song("b")), done, review)
        // Margen para la pausa entre las dos consultas de una misma canción (al revés).
        advanceTimeBy(30_000); runCurrent()
        assertEquals(listOf("n"), review, "solo números: por revisar, sin esperar")
        assertEquals(listOf("a"), done)
        advanceTimeBy(60_000); runCurrent()
        assertEquals(listOf("a", "b"), done)
    }

    @Test fun offlineRetriesLaterAndNothingIsSaved() = runTest {
        var online = false
        val repo = AutoFixRepository(MemoryStore(), MetadataRepository(HttpClient { _, _ -> if (online) HttpResponse(200, hit) else null }))
        val done = mutableListOf<String>(); val review = mutableListOf<String>()
        queue(repo, listOf(song("a")), done, review)
        advanceTimeBy(5 * 60_000); runCurrent()
        assertNull(repo.status("a"))
        online = true
        advanceTimeBy(10 * 60_000); runCurrent()
        assertEquals(listOf("a"), done)
        assertTrue(review.isEmpty())
    }

    @Test fun appliesQuietlyAndCanBeUndone() = runTest(UnconfinedTestDispatcher()) {
        val store = MemoryStore()
        var searches = 0
        val http = HttpClient { url, _ -> if ("musicbrainz.org/ws/2/recording" in url) { searches++; HttpResponse(200, hit) } else HttpResponse(404, "") }
        val source = Source(listOf(song("a")))
        val settings = SettingsRepository(store, emptyList()); settings.addFolder("/m")
        EditsRepository(store).set("a", TrackEdit(genre = "Bolero"))
        PrefsRepository(store).update { it.copy(autoFix = true, artistGenres = false, watchFolders = false) }
        val state = AppState(backgroundScope, PlatformServices("Prueba", true, store, source, null, http = http))
        // El escaneo corre en otros hilos: se le da tiempo real y se adelanta el reloj de la cola.
        suspend fun until(what: String, ok: () -> Boolean) {
            repeat(300) { if (ok()) return; runBlocking { kotlinx.coroutines.delay(10) }; advanceTimeBy(1_000); runCurrent() }
            error("no llegó: $what")
        }
        until("escaneo") { state.library.state.value.scannedOnce }
        state.player.restore(state.library.state.value.scanned, 0, 0)
        val lyrics = state.lyrics
        until("corrección") { state.autoFixedTracks().isNotEmpty() }

        val t = state.library.state.value.scanned.single()
        assertEquals("Amor eterno" to "Juan Gabriel", t.title to t.artist)
        assertEquals("Recuerdos II", t.album)
        assertEquals("Bolero", t.genre, "lo que puso el usuario se conserva")
        assertEquals("Amor eterno", state.player.state.value.current?.title)
        assertNull(state.toast, "no muestra avisos")
        assertEquals(lyrics::class, state.lyrics::class)
        assertEquals(0, source.fileWrites, "nunca escribe en el archivo")

        state.undoAutoFix(t)
        val back = state.library.state.value.scanned.single()
        assertEquals("Juan Gabriel" to "Amor Eterno", back.title to back.artist)
        assertEquals("Álbum desconocido", back.album)
        assertEquals(TrackEdit(genre = "Bolero"), EditsRepository(store).get("a"))
        val before = searches
        repeat(5) { advanceTimeBy(60_000); runCurrent() }
        assertEquals(before, searches, "deshecha: no se vuelve a consultar")
        assertTrue(state.autoFixedTracks().isEmpty())
    }

    @Test fun manualEditsWin() = runTest {
        val store = MemoryStore()
        val state = AppState(backgroundScope, PlatformServices("Prueba", true, store, Source(emptyList()), null))
        val t = song("a")
        val repo = AutoFixRepository(store, state.metadata)
        repo.markFixed(t, null)
        state.editTrack(t, TrackEdit(title = "Mío"), writeToFile = false)
        assertEquals(AutoFixStatus.MANUAL, repo.status("a"))
        assertNull(repo.undoOf("a"))
        assertFalse(TrackEdit(title = "Mío").applyTo(t).artistFromName)
        assertEquals(MediaType.AUDIO, t.mediaType)
    }
}
