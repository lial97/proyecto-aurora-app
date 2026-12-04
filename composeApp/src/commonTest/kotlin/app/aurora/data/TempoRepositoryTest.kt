package app.aurora.data

import app.aurora.domain.GenreFamily
import app.aurora.domain.TrackEdit
import app.aurora.domain.readId3Bpm
import app.aurora.domain.usualTempo
import app.aurora.platform.HttpClient
import app.aurora.platform.HttpResponse
import app.aurora.platform.MemoryStore
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class TempoRepositoryTest {
    private class Fake(var online: Boolean = true) : HttpClient {
        var calls = 0
        override suspend fun get(url: String, headers: Map<String, String>): HttpResponse? {
            calls++
            if (!online) return null
            return HttpResponse(200, if ("musicbrainz" in url) RECORDINGS else TEMPOS)
        }
        override suspend fun getBytes(url: String, headers: Map<String, String>): ByteArray? = null
    }

    private fun repo(http: Fake, store: MemoryStore = MemoryStore()) = TempoRepository(store, http, MetadataRepository(http))

    @Test fun usesTheSameVersionAndAsksOnlyOnce() = runTest {
        val http = Fake()
        val r = repo(http)
        // "a" dura lo mismo; "b" es en vivo y "c" es otra canción.
        assertEquals(124, r.find("Suavemente", "Elvis Crespo", 267, GenreFamily.TROPICAL))
        val calls = http.calls
        assertEquals(124, r.find("suavemente", "ELVIS CRESPO", 267, null))
        assertEquals(calls, http.calls, "lo guardado no se vuelve a consultar")
    }

    @Test fun notFoundIsRememberedToo() = runTest {
        val http = Fake()
        val r = repo(http)
        assertNull(r.find("No existe", "Nadie", 100, null))
        val calls = http.calls
        assertNull(r.find("No existe", "Nadie", 100, null))
        assertEquals(calls, http.calls)
    }

    @Test fun offlineIsNotRemembered() = runTest {
        val http = Fake(online = false)
        val r = repo(http)
        assertNull(r.find("Suavemente", "Elvis Crespo", 267, null))
        http.online = true
        assertEquals(124, r.find("Suavemente", "Elvis Crespo", 267, null))
    }

    @Test fun doubledTemposAreHalvedByGenre() {
        assertEquals(96, usualTempo(192.3, GenreFamily.URBAN))
        assertEquals(93, usualTempo(186.2))
        assertEquals(86, usualTempo(172.3, GenreFamily.BOLERO))
        assertEquals(172, usualTempo(172.3, GenreFamily.TROPICAL))
        assertNull(usualTempo(0.0))
    }

    @Test fun editKeepsTheTempo() {
        val edits = EditsRepository(MemoryStore())
        edits.set("x", TrackEdit(bpm = 120))
        edits.set("x", TrackEdit(title = "Otro").mergedOnto(edits.get("x")))
        assertEquals(TrackEdit(title = "Otro", bpm = 120), edits.get("x"))
    }

    @Test fun readsBpmFromId3SkippingThePicture() {
        fun frame(id: String, data: ByteArray) = id.encodeToByteArray() + byteArrayOf(0, 0, (data.size shr 8).toByte(), data.size.toByte(), 0, 0) + data
        fun tag(vararg frames: ByteArray): ByteArray {
            val body = frames.fold(ByteArray(0)) { a, b -> a + b } + ByteArray(20)
            return "ID3".encodeToByteArray() + byteArrayOf(3, 0, 0, 0, 0, (body.size shr 7).toByte(), (body.size and 127).toByte()) + body
        }
        fun bpm(file: ByteArray): Double? {
            var at = 0
            return readId3Bpm({ n -> if (at + n > file.size) null else file.copyOfRange(at, at + n).also { at += n } }, { at += it })
        }
        val picture = frame("APIC", ByteArray(3000) { 7 })
        assertEquals(124.2, bpm(tag(picture, frame("TBPM", byteArrayOf(0) + "124.2".encodeToByteArray()))))
        // UTF-16: con marca de orden y ceros entre letras.
        assertEquals(98.0, bpm(tag(frame("TBPM", byteArrayOf(1, -1, -2, 57, 0, 56, 0)))))
        assertNull(bpm(tag(picture)))
        assertNull(bpm(ByteArray(50)))
    }

    private companion object {
        const val RECORDINGS = """{"recordings":[
            {"id":"b","title":"Suavemente","length":330000,"artist-credit":[{"name":"Elvis Crespo"}]},
            {"id":"a","title":"Suavemente","length":266000,"artist-credit":[{"name":"Elvis Crespo"}]},
            {"id":"c","title":"Suavemente bésame","length":267000,"artist-credit":[{"name":"Elvis Crespo"}]}]}"""
        const val TEMPOS = """{"a":{"0":{"rhythm":{"bpm":124.1}},"1":{"rhythm":{"bpm":124.3}},"2":{"rhythm":{"bpm":62}}},
            "b":{"0":{"rhythm":{"bpm":130}}},"c":{"0":{"rhythm":{"bpm":90}}},"mbid_mapping":{}}"""
    }
}
