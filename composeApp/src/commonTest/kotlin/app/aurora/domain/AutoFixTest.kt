package app.aurora.domain

import app.aurora.data.MetadataCandidate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Qué coincidencias se aplican solas y cuáles quedan por revisar. */
class AutoFixTest {
    /** Como la deja el escáner cuando el archivo no trae etiquetas. */
    private fun file(name: String, sec: Int = 200): Track {
        val g = guessFromFileName(name)
        return Track(name, g.title, g.artist ?: UNKNOWN_ARTIST, UNKNOWN_ALBUM, sec, filePath = "/m/$name", artistFromName = g.artist != null)
    }

    private fun found(title: String, artist: String, sec: Int? = 200, note: String? = null) =
        MetadataCandidate("r", title, artist, "Disco", "d", 1990, null, sec, 100, note)

    private fun fix(t: Track, vararg c: MetadataCandidate) = autoFixQueries(t).firstNotNullOfOrNull { safeAutoFix(t, it, c.toList()) }

    @Test fun sameSongIsSafe() =
        assertEquals("Juan Gabriel", fix(file("Abrazame Muy Fuerte - Juan Gabriel (320).mp3"), found("Abrázame muy fuerte", "Juan Gabriel", 202))?.artist)

    @Test fun reversedOrderIsFixed() {
        val t = file("Juan Gabriel - Amor Eterno.mp3")
        assertTrue(t.isAutoFixCandidate())
        assertFalse(t.needsCorrection())
        assertEquals("Amor eterno", fix(t, found("Amor eterno", "Juan Gabriel"))?.title)
    }

    @Test fun anotherSingerIsNotSafe() = assertNull(fix(file("Amor Eterno - Juan Gabriel.mp3"), found("Amor eterno", "Rocío Dúrcal")))

    @Test fun otherOrUnknownDurationIsNotSafe() {
        val t = file("Amor Eterno - Juan Gabriel.mp3")
        assertNull(fix(t, found("Amor eterno", "Juan Gabriel", 203)))
        assertNull(fix(t, found("Amor eterno", "Juan Gabriel", null)))
        assertNull(fix(t.copy(durationSec = 0), found("Amor eterno", "Juan Gabriel")))
    }

    @Test fun liveAndStudioAreDifferent() {
        assertNull(fix(file("Amor Eterno (En Vivo) - Juan Gabriel.mp3"), found("Amor eterno", "Juan Gabriel")))
        assertNull(fix(file("Amor Eterno - Juan Gabriel.mp3"), found("Amor eterno", "Juan Gabriel", note = "live, Bellas Artes")))
    }

    @Test fun nameWithoutSeparatorNeedsTitleAndArtist() {
        val t = file("Juan Gabriel Amor Eterno Video Oficial.mp3")
        assertEquals("Juan Gabriel", fix(t, found("Amor eterno", "Juan Gabriel"))?.artist)
        // Sobran palabras: puede ser otra versión.
        assertNull(fix(file("Juan Gabriel Amor Eterno Los Primos.mp3"), found("Amor eterno", "Juan Gabriel")))
        // Solo el título no basta.
        assertNull(fix(file("Amor Eterno.mp3"), found("Amor eterno", "Juan Gabriel")))
    }

    @Test fun duosWithoutTheirJoinAreFound() {
        val t = file("Sexy Movimiento - Wisin  Yandel (320).mp3")
        assertEquals("Wisin & Yandel", fix(t, found("Sexy movimiento", "Wisin & Yandel"))?.artist)
        assertNull(fix(t, found("Sexy movimiento", "Wisin")))
    }

    @Test fun liveAlbumsAndCompilations() {
        val t = file("Amor Eterno - Juan Gabriel.mp3")
        assertNull(fix(t, found("Amor eterno", "Juan Gabriel").copy(live = true)))
        val now = found("Amor eterno", "Juan Gabriel").copy(compilation = true)
        assertNull(fix(t, now)?.album, "el disco de un recopilatorio no se usa")
        assertNull(fix(t, found("Amor eterno", "Juan Gabriel").copy(album = "Sus éxitos en vivo"))?.album)
        assertEquals("Original", fix(t, now, now.copy(recordingId = "o", album = "Original", compilation = false))?.album)
    }

    @Test fun onlyNumbersAreNotSearched() {
        assertTrue(autoFixQueries(file("00000.mp3")).isEmpty())
        assertTrue(file("00000.mp3").isAutoFixCandidate())
    }

    @Test fun artistFromTagsIsKept() {
        val t = file("Amor Eterno.mp3").copy(title = "01", artist = "Juan Gabriel")
        assertEquals("Amor eterno", fix(t, found("Amor eterno", "Juan Gabriel"))?.title)
        assertNull(fix(t, found("Amor eterno", "Rocío Dúrcal")))
    }

    @Test fun goodTagsAreLeftAlone() =
        assertFalse(Track("1", "Amor eterno", "Juan Gabriel", "x", 200, filePath = "/m/a.mp3").isAutoFixCandidate())
}
