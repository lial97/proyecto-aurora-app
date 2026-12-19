package app.aurora.domain

import app.aurora.data.LyricsRepository
import app.aurora.data.MetadataCandidate
import app.aurora.data.MetadataRepository

/** Una forma de buscar una canción para corregirla sola. */
sealed interface AutoFixQuery {
    /** Título y artista conocidos (del nombre del archivo o de sus etiquetas). */
    data class Song(val title: String, val artist: String) : AutoFixQuery

    /** Un nombre sin separar ("Juan Gabriel Amor Eterno"): el título y el artista están en algún lugar. */
    data class Name(val text: String) : AutoFixQuery
}

/**
 * Candidata a la corrección automática: datos dudosos ([needsCorrection]) o un artista que solo se dedujo del nombre
 * del archivo, que puede estar al revés ("Artista - Título").
 */
fun Track.isAutoFixCandidate(): Boolean = mediaType == MediaType.AUDIO && filePath != null && (needsCorrection() || artistFromName)

/** Búsquedas para [track], en orden. Vacía = no hay nada útil que consultar ("00000.mp3"): queda por revisar. */
fun autoFixQueries(track: Track): List<AutoFixQuery> {
    val fileName = track.filePath.orEmpty().replace('\\', '/').substringAfterLast('/')
    val guess = guessFromFileName(fileName)
    if (track.hasKnownArtist && !track.artistFromName) {
        // El artista viene de las etiquetas: solo el título es dudoso.
        return listOf(track.title, guess.title).filter { key(it).isNotEmpty() }.distinctBy(::key).map { AutoFixQuery.Song(it, track.artist) }
    }
    val names = listOf(guess, guessFromFileName(track.title + ".x"))
    val songs = names.filter { it.artist != null && it.title.hasLetters() && it.artist.hasLetters() }
        .flatMap { listOf(AutoFixQuery.Song(it.title, it.artist!!), AutoFixQuery.Song(it.artist, it.title)) }
    // Al final, todas las palabras juntas: muchos archivos pierden el "&" de los dúos ("Wisin  Yandel").
    if (songs.isNotEmpty()) return songs.distinctBy { key(it.title) to key(it.artist) } + AutoFixQuery.Name(songs[0].title + " " + songs[0].artist)
    // Una sola palabra no puede traer el título y el artista.
    return names.map { it.title }.filter { it.hasLetters() && words(it).size >= 2 }.distinctBy(::key).map { AutoFixQuery.Name(it) }
}

/**
 * El resultado que se puede aplicar sin preguntar, o `null`. Tienen que coincidir el título, el artista, la duración
 * (±2 s) y el tipo de versión (en vivo, remix…): ante la duda, la canción queda por revisar.
 */
fun safeAutoFix(track: Track, query: AutoFixQuery, candidates: List<MetadataCandidate>): MetadataCandidate? {
    if (track.durationSec <= 0) return null
    val original = track.filePath.orEmpty().replace('\\', '/').substringAfterLast('/').substringBeforeLast('.') + " " + track.title
    val version = versionMarks(original)
    val safe = candidates.filter { c ->
        val d = c.durationSec ?: return@filter false
        kotlin.math.abs(d - track.durationSec) <= MAX_DIFF_SEC &&
            versionMarks(c.title + " " + c.note.orEmpty() + if (c.live) " live" else "") == version &&
            when (query) {
                is AutoFixQuery.Song -> titleKey(c.title) == titleKey(query.title) && titleKey(c.title).isNotEmpty() && sameArtist(c.artist, query.artist)
                is AutoFixQuery.Name -> nameIs(query.text, c)
            }
    }
    fun best(list: List<MetadataCandidate>) = MetadataRepository.rank(list, track.durationSec).firstOrNull()
    // De un recopilatorio ("Now 6") o un disco "en vivo" o de remixes valen el título y el artista, pero no el disco,
    // su año ni su portada.
    return best(safe.filter { !it.compilation && version.containsAll(versionMarks(it.album.orEmpty())) }) ?: best(safe)?.copy(album = null, year = null, releaseId = null)
}

private const val MAX_DIFF_SEC = 2

private fun String.hasLetters() = any { it.isLetter() }

/** Solo letras y números, sin tildes: "Dread Mar-I" = "Dread Mar I". */
private fun key(s: String) = s.folded().filter { it.isLetterOrDigit() }
private fun titleKey(s: String) = key(LyricsRepository.cleanTitle(s))
private fun words(s: String) = s.folded().map { if (it.isLetterOrDigit()) it else ' ' }.joinToString("").split(' ').filter { it.isNotEmpty() }

/** El mismo artista, o el principal de una colaboración ("Shakira" y "Shakira feat. Rihanna"). */
private fun sameArtist(a: String, b: String): Boolean {
    val ka = key(a); val kb = key(b)
    if (ka.isEmpty() || kb.isEmpty()) return false
    fun main(s: String) = key(artistNames(s).let { it.getOrNull(1) ?: it.firstOrNull().orEmpty() })
    return ka == kb || ka == main(b) || kb == main(a)
}

/** Palabras que sobran en el nombre de un archivo y no cambian de qué canción se trata. */
private val filler = setOf(
    "official", "oficial", "video", "videoclip", "clip", "audio", "lyrics", "lyric", "letra", "letras", "con", "hd", "hq", "4k", "mp3",
    "kbps", "128", "192", "256", "320", "remaster", "remastered", "remasterizado", "musica", "music", "de", "by", "ft", "feat", "y",
)

/** Uniones entre artistas: los nombres de archivo las pierden o las escriben distinto. */
private val joins = setOf("y", "and", "feat", "ft", "featuring", "con", "with")

/** El nombre es justo el título y el artista de [c], en cualquier orden y sin otras palabras (podrían ser otro cantante). */
private fun nameIs(name: String, c: MetadataCandidate): Boolean {
    val title = words(LyricsRepository.cleanTitle(c.title)) - joins
    val artist = words(c.artist) - joins
    if (title.isEmpty() || artist.isEmpty()) return false
    val all = words(LyricsRepository.cleanTitle(name)) - joins
    fun without(list: List<String>, part: List<String>): List<String>? {
        val i = (0..list.size - part.size).firstOrNull { list.subList(it, it + part.size) == part } ?: return null
        return list.subList(0, i) + list.subList(i + part.size, list.size)
    }
    fun fits(a: List<String>, b: List<String>) = without(all, a)?.let { without(it, b) }?.all { it in filler } == true
    return fits(artist, title) || fits(title, artist)
}

private val versions = listOf(
    Regex("""\b(en vivo|live|ao vivo|en directo|concierto|unplugged)\b"""),
    Regex("""\b(remix|mix|rmx|mashup)\b"""),
    Regex("""\b(acustic[oa]|acoustic)\b"""),
    Regex("""\b(karaoke|instrumental|pista)\b"""),
    Regex("""\b(cover|tributo|tribute)\b"""),
    Regex("""\b(demo|slowed|sped up|nightcore|8d)\b"""),
)

/** Tipo de versión que anuncia un nombre: una grabación en vivo no se corrige con la de estudio. */
private fun versionMarks(s: String): Set<Int> {
    val text = words(s).joinToString(" ")
    return versions.indices.filterTo(HashSet()) { versions[it].containsMatchIn(text) }
}
