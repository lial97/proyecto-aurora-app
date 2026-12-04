package app.aurora.domain

import kotlin.random.Random

internal val mixColors = listOf(
    listOf(0xFF9B5CFF, 0xFFFF5FA2, 0xFF1B1640),
    listOf(0xFF38E1C6, 0xFF5B8CFF, 0xFFF2EEFF),
    listOf(0xFFFFB547, 0xFFFF5F5F, 0xFFFF5FA2),
    listOf(0xFF5B8CFF, 0xFFFFB547, 0xFF9B5CFF),
)

/** Canciones que debe tener una familia de géneros para tener su propia mezcla. */
private const val MIN_GENRE_MIX = 8

/**
 * Mezclas automáticas a partir de la biblioteca real: Me gusta, añadidas hace poco, una por cada familia de géneros
 * con suficientes canciones, descubrimientos y tus artistas con más canciones.
 */
fun autoMixes(
    tracks: List<Track>, liked: Collection<String>,
    genres: Map<String, Genre> = resolveGenres(tracks).genres, seed: Int = 7,
): List<Playlist> {
    val songs = tracks.songs()
    if (songs.isEmpty()) return emptyList()
    val out = mutableListOf<Playlist>()
    if (liked.isNotEmpty()) {
        out += Playlist("mix-liked", "Me gusta", songs.filter { it.id in liked }.map { it.id }, mixColors[0], "Las canciones que marcaste")
    }
    out += Playlist("mix-recent", "Añadidas hace poco", songs.sortedBy(SortOrder.DATE_ADDED).take(30).map { it.id }, mixColors[1],
        "Lo último que llegó a tu biblioteca")
    val byFamily = songs.filter { it.id in genres }.groupBy { genres.getValue(it.id).family }
    genreGroups(byFamily).take(5).forEachIndexed { i, families ->
        val list = families.flatMap { byFamily.getValue(it) }
        val name = families.filter { byFamily.getValue(it).size * 6 >= list.size }.take(2).joinToString(" · ") { it.label }
        out += Playlist("mix-genre-${families.first().name}", name, list.shuffled(Random(seed)).map { it.id }, mixColors[(i + 2) % 4],
            "${list.size} canciones que combinan")
    }
    out += Playlist("mix-discover", "Descubrimientos", discover(songs, byFamily, genres, Random(seed)).map { it.id }, mixColors[3],
        "Una selección al azar que combina")
    songs.artists().filter { it.name != UNKNOWN_ARTIST && it.tracks.size >= 2 }
        .sortedByDescending { it.tracks.size }.take(3)
        .forEachIndexed { i, g ->
            out += Playlist("mix-artist-$i", "Lo mejor de ${g.name}", g.tracks.map { it.id }, mixColors[(i + 2) % 4], "${g.tracks.size} canciones")
        }
    return out.filter { it.trackIds.isNotEmpty() }
}

/** Las familias grandes van solas; las pequeñas se suman a la mayor con la que combinen por completo. */
private fun genreGroups(byFamily: Map<GenreFamily, List<Track>>): List<List<GenreFamily>> {
    val order = byFamily.keys.sortedWith(compareByDescending<GenreFamily> { byFamily.getValue(it).size }.thenBy { it.ordinal })
    val (big, small) = order.partition { byFamily.getValue(it).size >= MIN_GENRE_MIX }
    val groups = big.map { mutableListOf(it) }
    for (f in small) groups.firstOrNull { g -> g.all { GenreCatalog.compatible(it, f) } }?.add(f)
    return groups
}

/** 25 al azar, pero de familias que combinan. Sin géneros conocidos, de toda la biblioteca. */
private fun discover(songs: List<Track>, byFamily: Map<GenreFamily, List<Track>>, genres: Map<String, Genre>, rnd: Random): List<Track> {
    val anchor = byFamily.values.flatten().randomOrNull(rnd)?.let { genres.getValue(it.id).family } ?: return songs.shuffled(rnd).take(25)
    val crew = familiesAround(anchor, byFamily.mapValues { it.value.size.toDouble() })
    return crew.flatMap { byFamily[it].orEmpty() }.shuffled(rnd).take(25)
}

fun Playlist.resolve(byId: Map<String, Track>): List<Track> = trackIds.mapNotNull { byId[it] }
