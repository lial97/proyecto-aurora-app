package app.aurora.data

import app.aurora.domain.Genre
import app.aurora.domain.GenreCatalog
import app.aurora.domain.artistNames
import app.aurora.domain.folded
import app.aurora.platform.KeyValueStore

/**
 * Género de cada artista según MusicBrainz. Se pregunta una sola vez por artista y la respuesta se guarda
 * (también "no se sabe"), para no volver a consultarla. Solo se envía el nombre del artista.
 */
class ArtistGenreRepository(private val store: KeyValueStore, private val metadata: MetadataRepository) {
    private fun key(name: String) = "genero_artista|" + name.folded()

    /** Lo guardado para [name]; `null` si no se sabe o no se ha preguntado. */
    fun saved(name: String): Genre? = store.get(key(name))?.let(GenreCatalog::find)

    /** Nombres de [artist] que faltan por consultar. Si el principal ya está en la biblioteca, se empieza por él. */
    fun pending(artist: String, library: Set<String>): List<String> {
        // De una colaboración basta con los dos primeros: cada consulta tarda un segundo.
        val names = artistNames(artist).take(3)
        val use = if (names.size > 1 && names[1] in library) names.drop(1) else names
        return use.filter { store.get(key(it)) == null }
    }

    /** Pregunta y guarda. `false` = sin conexión o servicio ocupado (no se guarda nada: se intentará otra vez). */
    suspend fun fetch(name: String): Boolean {
        val tags = metadata.artistTags(name) ?: return false
        store.put(key(name), GenreCatalog.pick(tags)?.name ?: UNKNOWN)
        return true
    }

    private companion object { const val UNKNOWN = "-" }
}
