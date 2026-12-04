package app.aurora.domain

import app.aurora.data.MetadataRepository
import app.aurora.domain.GenreFamily.*
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class GenresTest {
    private fun t(id: String, artist: String, genre: String?) = Track(id, "x", artist, "b", 200, genre = genre)
    private fun family(tag: String) = GenreCatalog.specific(tag).firstOrNull()?.family

    @Test fun catalogIsBigAndConsistent() {
        assertTrue(GenreCatalog.all.size >= 400, "hay ${GenreCatalog.all.size}")
        assertEquals(GenreFamily.entries.toSet(), GenreCatalog.all.map { it.family }.toSet())
        // Ningún género queda tapado por otro del mismo nombre (se guardan y se leen por nombre).
        assertEquals(emptyList(), GenreCatalog.all.filter { GenreCatalog.find(it.name) != it })
    }

    @Test fun understandsRealTags() {
        for (tag in listOf("Salsa", "merengue", "CUMBIA", "Porro", "Música Tropical", "Tropical Music")) assertEquals(TROPICAL, family(tag), tag)
        for (tag in listOf("Reggaetón", "reggaeton", "Reguetón", "Urbano latino")) assertEquals(URBAN, family(tag), tag)
        assertEquals(MEXICAN, family("Traditional Mexicano & Ranchera"))
        assertEquals(CHRISTIAN, family("Christian & Gospel & Latin Music"))
        assertEquals(BOLERO, family("Latin Music & Bolero"))
        assertEquals(SOUL, family("R&B/Soul"))
        assertEquals(BASS, family("Drum & Bass"))
        assertNull(family("Latin Music"))
        assertNull(GenreCatalog.general("Latin Music"))
        assertEquals("Pop latino", GenreCatalog.general("Pop & Latin Music")?.name)
        assertEquals("Rock en español", GenreCatalog.general("Rock & Latin Music")?.name)
        assertEquals("Rock", GenreCatalog.fromTag("(17)"))
        assertEquals("Salsa", GenreCatalog.fromTag("(143)Salsa"))
        assertNull(GenreCatalog.fromTag(" "))
    }

    @Test fun whatMixesAndWhatDoesNot() {
        assertFalse(GenreCatalog.compatible(URBAN, MEXICAN))
        assertFalse(GenreCatalog.compatible(TROPICAL, MEXICAN))
        assertFalse(GenreCatalog.compatible(URBAN, BOLERO))
        assertTrue(GenreCatalog.compatible(MEXICAN, BOLERO) && GenreCatalog.compatible(BOLERO, MEXICAN))
        assertTrue(GenreFamily.entries.none { it != CHRISTIAN && GenreCatalog.compatible(it, CHRISTIAN) })
    }

    @Test fun artistDecidesWhenTheTagIsVague() {
        val lib = listOf(
            t("1", "Vicente Fernández", "Ranchera"), t("2", "Vicente Fernández", "Pop"), t("3", "Vicente Fernandez & Otro", null),
            t("4", "Juan Luis Guerra", "Latin Music"), t("5", "Nadie", "Latin Music"), t("6", "Banda Rock", "Pop"),
        ) + (0..8).map { t("r$it", "Roqueros", if (it == 0) "Bolero" else "Rock") }
        val r = resolveGenres(lib, edited = { it == "6" }) { if (it == "Juan Luis Guerra") GenreCatalog.find("Bachata") else null }
        for (id in listOf("1", "2", "3")) assertEquals(MEXICAN, r.genres[id]?.family, id)
        assertEquals("Bachata", r.genres["4"]?.name)
        assertNull(r.genres["5"])
        assertEquals(POP, r.genres["6"]?.family)
        assertEquals(ROCK, r.genres["r5"]?.family, "un bolero suelto no cambia a todo el artista")
        assertEquals(listOf("Nadie", "Roqueros"), r.unknownArtists)
    }

    @Test fun collaborationsKeepDuosTogether() {
        assertEquals(listOf("Jesse & Joy", "Jesse", "Joy"), artistNames("Jesse & Joy"))
        assertEquals(listOf("Shakira feat. Maluma", "Shakira", "Maluma"), artistNames("Shakira feat. Maluma"))
        assertEquals(listOf("Xtreme"), artistNames("Xtreme"))
    }

    @Test fun artistTagsFromMusicBrainz() {
        val body = """{"artists":[{"name":"Roberto Carlos Lange","tags":[{"name":"ambient","count":9}]},
            {"name":"Juan Luis Guerra","tags":[{"name":"latin pop","count":3},{"name":"latin","count":3},{"name":"bachata","count":3},{"name":"salsa","count":2},{"name":"fixme","count":0}]}]}"""
        assertEquals("Bachata", GenreCatalog.pick(MetadataRepository.parseArtistTags(body, "juan luis guerra"))?.name)
        assertEquals(emptyList(), MetadataRepository.parseArtistTags(body, "Roberto Carlos"))
        assertNull(GenreCatalog.pick(listOf("latin" to 4, "puerto rican" to 4)))
    }
}
