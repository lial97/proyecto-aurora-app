package app.aurora

import app.aurora.domain.MediaType
import app.aurora.domain.Track
import app.aurora.platform.MediaSource
import app.aurora.platform.MemoryStore
import app.aurora.platform.PlatformServices
import app.aurora.platform.ScanProgress
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Quitar el mini reproductor en pausa cierra la reproducción: no vuelve al abrir la app otra vez. */
class DismissPlayerTest {
    private object Empty : MediaSource {
        override fun defaultFolders() = emptyList<String>()
        override val canPickFolder = false
        override suspend fun pickFolder(): String? = null
        override suspend fun candidateFolders() = emptyList<String>()
        override suspend fun scan(folders: List<String>, onProgress: (ScanProgress) -> Unit) = emptyList<Track>()
        override suspend fun loadCover(track: Track) = null
    }

    private val song = Track("/m/a.mp3", "A", "Alguien", "", 200, filePath = "/m/a.mp3")
    private val video = Track("/v/b.mp4", "B", "Alguien", "", 300, mediaType = MediaType.VIDEO, filePath = "/v/b.mp4")
    private val saved = listOf(song, video)

    private fun app(store: MemoryStore) =
        AppState(CoroutineScope(SupervisorJob() + Dispatchers.Unconfined), PlatformServices("Prueba", false, store, Empty, null))

    /** Deja [index] cargada y en pausa, con el punto guardado, como tras usar la app. */
    private fun AppState.pausedAt(index: Int) = apply {
        player.restore(saved, index, 40)
        saveResumePoint(player.state.value)
    }

    @Test
    fun dismissedTrackDoesNotComeBackNextTime() {
        for (index in saved.indices) {
            val store = MemoryStore()
            val first = app(store).pausedAt(index)
            assertTrue(first.dismissMiniPlayers())
            assertNull(first.player.state.value.current)
            first.restoreIfNeeded(saved)
            assertNull(first.player.state.value.current, "un escaneo posterior no la trae de vuelta")

            val next = app(store)
            assertFalse(next.resumePending)
            next.restoreIfNeeded(saved)
            assertNull(next.player.state.value.current)
        }
    }

    @Test
    fun withoutDismissingItStillComesBack() {
        val store = MemoryStore()
        app(store).pausedAt(0)
        val next = app(store)
        assertTrue(next.resumePending)
        next.restoreIfNeeded(saved)
        assertEquals(song.id, next.player.state.value.current?.id)
    }

    @Test
    fun undoBringsBackQueueAndPosition() {
        val store = MemoryStore()
        val state = app(store).pausedAt(0)
        state.dismissMiniPlayers()
        assertNotNull(state.toastAction).invoke()
        val p = state.player.state.value
        assertEquals(saved, p.queue)
        assertEquals(song.id, p.current?.id)
        assertEquals(40, p.positionSec)
        assertNotNull(store.get(AppState.KEY_RESUME))
    }

    @Test
    fun playingIsNotDismissedAndXKeepsTheSound() {
        val state = app(MemoryStore()).pausedAt(1)
        state.player.togglePlay()
        assertFalse(state.dismissMiniPlayers())
        state.closePip()
        assertEquals(video.id, state.player.state.value.current?.id)
        assertEquals(video.id, state.pipClosedFor)
        // Ya en pausa, un solo gesto lo cierra todo.
        state.player.togglePlay()
        assertTrue(state.dismissMiniPlayers())
        assertNull(state.player.state.value.current)
    }
}
