package app.aurora.data

import app.aurora.domain.GenreFamily
import app.aurora.domain.folded
import app.aurora.domain.usualTempo
import app.aurora.platform.HttpClient
import app.aurora.platform.KeyValueStore
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlin.math.abs

/**
 * Tempo de una canción en AcousticBrainz (https://acousticbrainz.org): gratis, sin clave y con datos de dominio público
 * (CC0), que se pueden guardar. Se busca por la grabación de MusicBrainz, así que solo se envían el título y el artista.
 * La respuesta se guarda (también "no está") y no se vuelve a preguntar.
 */
class TempoRepository(private val store: KeyValueStore, private val http: HttpClient, private val metadata: MetadataRepository) {
    /** BPM de la canción; `null` si no se encontró o no hay conexión. */
    suspend fun find(title: String, artist: String, durationSec: Int, family: GenreFamily?): Int? {
        val key = "tempo|${artist.folded()}|${LyricsRepository.cleanTitle(title).folded()}"
        val saved = store.get(key)?.toDoubleOrNull()
        val bpm = saved ?: lookUp(title, artist, durationSec)?.also { store.put(key, it.toString()) }
        return bpm?.takeIf { it > 0 }?.let { usualTempo(it, family) }
    }

    /** 0 = no está; `null` = no se pudo preguntar. */
    private suspend fun lookUp(title: String, artist: String, durationSec: Int): Double? {
        val wanted = LyricsRepository.cleanTitle(title).folded()
        val recordings = (metadata.recordings(title, artist) ?: return null).filter { LyricsRepository.cleanTitle(it.title).folded() == wanted }
        if (recordings.isEmpty()) return 0.0
        val r = http.get("$URL&recording_ids=" + recordings.joinToString(";") { it.recordingId }, mapOf("User-Agent" to MetadataRepository.USER_AGENT))
        if (r?.code != 200) return null
        val found = parse(r.body) ?: return null
        // La misma versión (dura casi lo mismo) manda sobre las de otros discos o en vivo.
        val (same, others) = recordings.filter { it.recordingId in found }
            .partition { c -> durationSec > 0 && c.durationSec != null && abs(c.durationSec - durationSec) <= 8 }
        return agreed(same.ifEmpty { others }.flatMap { found.getValue(it.recordingId) }) ?: 0.0
    }

    companion object {
        private const val URL = "https://acousticbrainz.org/api/v1/low-level?features=rhythm.bpm"

        /** BPM medidos de cada grabación; `null` si la respuesta no se entiende. */
        fun parse(body: String): Map<String, List<Double>>? = runCatching {
            (Json.parseToJsonElement(body) as JsonObject).mapNotNull { (id, e) ->
                val values = (e as? JsonObject)?.values.orEmpty()
                    .mapNotNull { (((it as? JsonObject)?.get("rhythm") as? JsonObject)?.get("bpm"))?.jsonPrimitive?.doubleOrNull }
                if (values.isEmpty()) null else id to values
            }.toMap()
        }.getOrNull()

        /** El valor en el que coinciden más mediciones (±3 %). */
        fun agreed(values: List<Double>): Double? = values.map { v -> values.filter { abs(it / v - 1) < .03 } }
            .maxByOrNull { it.size }?.average()
    }
}
