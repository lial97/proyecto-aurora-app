package app.aurora.data

import app.aurora.domain.MediaType
import app.aurora.domain.Track
import app.aurora.platform.BlobStore
import app.aurora.platform.MediaSource
import app.aurora.platform.MemoryStore
import app.aurora.platform.ScanProgress
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlin.test.Test
import kotlin.test.assertEquals

/** Una pista eliminada desaparece de la biblioteca y no vuelve desde la biblioteca guardada. */
class LibraryRemoveTrackTest {
    private class Source(val tracks: List<Track>) : MediaSource {
        override fun defaultFolders() = emptyList<String>()
        override val canPickFolder = false
        override suspend fun pickFolder(): String? = null
        override suspend fun candidateFolders() = emptyList<String>()
        override suspend fun scan(folders: List<String>, onProgress: (ScanProgress) -> Unit) = tracks
        override suspend fun loadCover(track: Track) = null
    }

    @Test fun removedTrackLeavesLibraryAndSavedCache() = runBlocking {
        val files = BlobStore.Memory()
        val store = MemoryStore().apply { put(SettingsRepository.KEY_FOLDERS, "/m"); put(SettingsRepository.KEY_VIDEO_FOLDERS, "") }
        val a = Track("a", "A", "X", "Y", 200, MediaType.AUDIO, filePath = "/m/a.mp3")
        val b = Track("b", "B", "X", "Y", 200, MediaType.AUDIO, filePath = "/m/b.mp3")

        val s1 = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val lib = LibraryRepository(s1, Source(listOf(a, b)), SettingsRepository(store, emptyList()), files = files)
        lib.rescan()
        withTimeout(10_000) { while (!lib.state.value.scannedOnce) delay(10) }
        assertEquals(listOf("a", "b"), lib.state.value.scanned.map { it.id })

        withTimeout(5_000) { while (files.read("biblioteca") == null) delay(10) }
        val before = files.read("biblioteca")!!.decodeToString()
        lib.removeTrack("a")
        assertEquals(listOf("b"), lib.state.value.scanned.map { it.id })
        // La biblioteca guardada se reescribe en segundo plano.
        withTimeout(5_000) { while (files.read("biblioteca")!!.decodeToString() == before) delay(10) }
        s1.cancel()

        // Al volver a abrir, la biblioteca guardada ya no la trae.
        val s2 = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val again = LibraryRepository(s2, Source(listOf(b)), SettingsRepository(store, emptyList()), files = files)
        assertEquals(listOf("b"), again.state.value.scanned.map { it.id })
        s2.cancel()
    }
}
