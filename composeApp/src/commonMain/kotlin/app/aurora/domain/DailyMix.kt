package app.aurora.domain

import kotlin.math.min
import kotlin.math.pow
import kotlin.random.Random

/** Lo que se sabe de una pista para recomendar: cuántas veces sonó y la última vez (ms), si sonó. */
data class PlayHistory(val count: Int, val lastMs: Long?)

/**
 * "Tu mezcla de hoy": canciones que combinan entre sí, elegidas según lo que más se escucha.
 *
 * 1. Peso de cada canción escuchada: veces × caída por antigüedad (vale la mitad cada [HALF_LIFE_DAYS] días), más un
 *    extra si es Me gusta.
 * 2. Familia del día: una al azar, con más probabilidad cuanto más se escucha. La mezcla solo lleva esa familia y las que
 *    combinan con ella y entre sí ([familiesAround]): nunca reggaetón con ranchera.
 * 3. Puntaje de cada canción: 0,45 × su familia (1 si es la del día, 0,5 si la acompaña) + 0,35 × afinidad de su artista
 *    + 0,20 × novedad (lo que no sonó hace tiempo). Lo que sonó hoy se deja fuera y lo de la mezcla anterior pesa menos.
 *    Un poco de azar con la fecha como semilla: cada día cambia, pero el mismo día da la misma mezcla.
 * 4. Las [SIZE] mejores, como mucho [MAX_PER_ARTIST] por artista (el doble si salen menos de [SHORT_SIZE]), sin videos, en
 *    orden mezclado. Si no hay tantas que combinen, la mezcla es más corta.
 * Sin historial (biblioteca nueva): Me gusta, lo añadido hace poco y azar. Si no se sabe el género de ninguna canción, se
 * elige entre todas.
 */
object DailyMix {
    const val SIZE = 25
    const val MAX_PER_ARTIST = 3
    private const val SHORT_SIZE = 15
    /** Canciones que debe poder aportar una familia para ser la del día (si alguna llega). */
    private const val MIN_ANCHOR = 8
    private const val HALF_LIFE_DAYS = 30.0
    private const val DAY_MS = 86_400_000L

    fun build(
        tracks: List<Track>,
        history: (String) -> PlayHistory,
        liked: Set<String>,
        nowMs: Long,
        dateKey: String,
        previous: Set<String> = emptySet(),
        genres: Map<String, Genre> = resolveGenres(tracks).genres,
    ): List<Track> {
        val songs = tracks.filter { it.mediaType == MediaType.AUDIO }
        if (songs.isEmpty()) return emptyList()
        val rnd = Random(dateKey.hashCode())

        fun weight(t: Track): Double {
            val h = history(t.id)
            val age = h.lastMs?.let { (nowMs - it).coerceAtLeast(0) / DAY_MS.toDouble() } ?: HALF_LIFE_DAYS
            return h.count * 0.5.pow(age / HALF_LIFE_DAYS) + (if (t.id in liked) 3.0 else 0.0)
        }
        val weights = songs.associate { it.id to weight(it) }
        val artistAff = HashMap<String, Double>()
        for (t in songs) weights.getValue(t.id).takeIf { it > 0 }?.let { artistAff.merge(t.artist.lowercase(), it, Double::plus) }
        val maxArtist = artistAff.values.maxOrNull() ?: 0.0

        val byFamily = songs.filter { it.id in genres }.groupBy { genres.getValue(it.id).family }
        val anchor = pickFamily(byFamily, weights, rnd)
        val fits = if (anchor == null) songs else {
            val crew = familiesAround(anchor, affinity(byFamily, weights))
            songs.filter { genres[it.id]?.family in crew }
        }

        fun novelty(t: Track): Double {
            val last = history(t.id).lastMs ?: return 1.0
            val days = (nowMs - last) / DAY_MS.toDouble()
            return if (days < 3) 0.2 else min(1.0, days / 14)
        }
        // Lo de hoy se deja fuera, salvo que sin ello no alcance para la mezcla.
        val pool = fits.filter { s -> history(s.id).lastMs?.let { nowMs - it < DAY_MS } != true }.takeIf { it.size >= SIZE } ?: fits

        val scored = if (maxArtist == 0.0) {
            // Sin historial: Me gusta, añadidas hace poco y azar.
            val newest = pool.maxOf { it.dateAddedMs }.coerceAtLeast(1)
            pool.map { t -> t to (0.6 * t.dateAddedMs / newest + rnd.nextDouble()) }
        } else pool.map { t ->
            val g = if (anchor == null) 0.0 else if (genres[t.id]?.family == anchor) 1.0 else 0.5
            var s = 0.45 * g + 0.35 * (artistAff[t.artist.lowercase()] ?: 0.0) / maxArtist + 0.20 * novelty(t) + 0.15 * rnd.nextDouble()
            if (t.id in previous) s -= 0.3
            t to s
        }

        val perArtist = HashMap<String, Int>()
        val chosen = ArrayList<Track>()
        val best = scored.sortedByDescending { it.second }.map { it.first }
        fun take(max: Int, size: Int) {
            for (t in best) {
                if (chosen.size >= size) break
                val key = t.artist.lowercase()
                if ((perArtist[key] ?: 0) >= max || t in chosen) continue
                perArtist[key] = (perArtist[key] ?: 0) + 1
                chosen += t
            }
        }
        take(MAX_PER_ARTIST, SIZE)
        // Pocos artistas que combinen: se repiten más, hasta una lista razonable.
        take(MAX_PER_ARTIST * 2, SHORT_SIZE)
        return chosen.shuffled(rnd)
    }

    /** Cuánto gusta cada familia: lo escuchado o, si no hay historial, cuántas canciones tiene. */
    private fun affinity(byFamily: Map<GenreFamily, List<Track>>, weights: Map<String, Double>): Map<GenreFamily, Double> {
        val heard = byFamily.mapValues { (_, l) -> l.sumOf { weights[it.id] ?: 0.0 } }
        return if (heard.values.any { it > 0 }) heard else byFamily.mapValues { it.value.size.toDouble() }
    }

    private fun pickFamily(byFamily: Map<GenreFamily, List<Track>>, weights: Map<String, Double>, rnd: Random): GenreFamily? {
        fun usable(l: List<Track>) = l.groupBy { it.artist.lowercase() }.values.sumOf { min(it.size, MAX_PER_ARTIST) }
        val options = byFamily.filterValues { usable(it) >= MIN_ANCHOR }.ifEmpty { byFamily }
        val aff = affinity(options, weights).entries.sortedBy { it.key.ordinal }
        var left = rnd.nextDouble() * aff.sumOf { it.value }
        for ((f, w) in aff) { left -= w; if (left < 0) return f }
        return aff.lastOrNull()?.key
    }

    /**
     * Nombre según los géneros de la mezcla: los que tienen al menos el 10 % de las canciones, los más presentes
     * primero y como mucho 3 ("Rock/Pop" con 18 de rock y 3 de pop). Si no se sabe el género de ninguna, los artistas
     * que más aparecen, con la misma regla. Si no, "Mezcla variada".
     */
    fun name(mix: List<Track>, genres: Map<String, Genre> = resolveGenres(mix).genres): String {
        val counts = HashMap<String, Int>()
        for (t in mix) genres[t.id]?.let { counts.merge(it.name, 1, Int::plus) }
        if (counts.isNotEmpty()) return top(counts, 3)
        for (t in mix) t.artist.takeIf { it.isNotBlank() && it != UNKNOWN_ARTIST }?.let { counts.merge(it, 1, Int::plus) }
        return if (counts.isEmpty()) "Mezcla variada" else top(counts, 2)
    }

    /** Los que tienen al menos el 10 % del total, de mayor a menor, como mucho [max], unidos con "/". */
    private fun top(counts: Map<String, Int>, max: Int): String {
        val total = counts.values.sum()
        val order = counts.entries.sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
        return order.filter { it.value * 10 >= total }.ifEmpty { order }.take(max).joinToString("/") { it.key }
    }
}
