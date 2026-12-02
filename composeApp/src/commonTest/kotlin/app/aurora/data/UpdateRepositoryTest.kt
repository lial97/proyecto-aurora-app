package app.aurora.data

import app.aurora.platform.HttpClient
import app.aurora.platform.HttpResponse
import app.aurora.platform.MemoryStore
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class UpdateRepositoryTest {
    private val release = """
        {"tag_name":"v0.5.0","name":"Aurora 0.5.0","draft":false,"prerelease":false,
         "html_url":"https://github.com/lial97/proyecto-aurora-app/releases/tag/v0.5.0",
         "body":"## Novedades\r\n- **Actualizaciones** automáticas\r\n- Ver [la web](https://x.y)",
         "assets":[
           {"name":"Aurora-0.5.0-android.apk","size":7200000,"browser_download_url":"https://github.com/a.apk"},
           {"name":"Aurora-0.5.0.exe","size":90000000,"browser_download_url":"https://github.com/a.exe"}
         ]}
    """.trimIndent()

    @Test
    fun compareVersions() {
        val c = UpdateRepository::compareVersions
        assertTrue(c("0.5.0", "0.4.0") > 0)
        assertTrue(c("0.10.0", "0.9.9") > 0)
        assertTrue(c("v1.0", "0.99.99") > 0)
        assertEquals(0, c("0.4", "0.4.0"))
        assertTrue(c("0.5.0-beta", "0.5.0") < 0)
        assertTrue(c("0.5.0-beta", "0.4.0") > 0)
        assertTrue(c("0.3.1", "0.4.0") < 0)
    }

    @Test
    fun parsesRelease() {
        val r = assertNotNull(UpdateRepository.parseRelease(release))
        assertEquals("0.5.0", r.version)
        assertEquals(2, r.assets.size)
        assertEquals(7200000, r.assets[0].size)
        assertEquals("Novedades\n• Actualizaciones automáticas\n• Ver la web", r.notes)
        assertNull(UpdateRepository.parseRelease(release.replace("\"prerelease\":false", "\"prerelease\":true")))
        assertNull(UpdateRepository.parseRelease("no es json"))
    }

    @Test
    fun checksEvery30Days() = runTest {
        var now = 1_000_000L
        var calls = 0
        val http = HttpClient { _, _ -> calls++; HttpResponse(200, release) }
        val repo = UpdateRepository(http, MemoryStore(), "0.4.0") { now }
        assertTrue(repo.isDue())
        val r = assertNotNull(repo.fetchLatest())
        assertTrue(repo.isNewer(r))
        assertFalse(repo.isDue())
        now += UpdateRepository.CHECK_EVERY_MS - 1
        assertFalse(repo.isDue())
        now += 1
        assertTrue(repo.isDue())
        repo.mode = UpdateMode.OFF
        assertFalse(repo.isDue())
        assertEquals(1, calls)
    }

    @Test
    fun failedCheckIsRetriedNextTime() = runTest {
        val repo = UpdateRepository({ _, _ -> null }, MemoryStore(), "0.4.0") { 5L }
        assertNull(repo.fetchLatest())
        assertTrue(repo.isDue())
    }

    @Test
    fun remembersPreviousRunVersion() {
        val store = MemoryStore()
        assertNull(UpdateRepository({ _, _ -> null }, store, "0.4.0") { 0 }.previousRunVersion())
        assertEquals("0.4.0", UpdateRepository({ _, _ -> null }, store, "0.5.0") { 0 }.previousRunVersion())
        assertEquals("0.5.0", UpdateRepository({ _, _ -> null }, store, "0.5.0") { 0 }.previousRunVersion())
    }
}
