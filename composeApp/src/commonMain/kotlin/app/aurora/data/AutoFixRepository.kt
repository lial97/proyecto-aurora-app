package app.aurora.data

import app.aurora.domain.AutoFixQuery
import app.aurora.domain.Track
import app.aurora.domain.autoFixQueries
import app.aurora.domain.safeAutoFix
import app.aurora.platform.KeyValueStore
import kotlinx.coroutines.delay
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put

/** En qué quedó una canción para la corrección automática. */
enum class AutoFixStatus {
    /** Corregida sola; se puede deshacer. */
    FIXED,
    /** Sin una coincidencia segura: la revisa el usuario. */
    REVIEW,
    /** El usuario deshizo la corrección: no se vuelve a tocar. */
    UNDONE,
    /** El usuario la corrigió a mano: manda lo suyo. */
    MANUAL,
}

/**
 * "Corregir automáticamente": cola en segundo plano que busca en MusicBrainz una canción por minuto y guarda en qué
 * quedó cada una, para no volver a consultarla.
 */
class AutoFixRepository(private val store: KeyValueStore, private val metadata: MetadataRepository) {
    private fun key(id: String) = "autocorreccion|$id"

    private fun record(id: String): JsonObject? =
        store.get(key(id))?.let { runCatching { Json.parseToJsonElement(it) as JsonObject }.getOrNull() }

    fun status(id: String): AutoFixStatus? =
        record(id)?.text("s")?.let { s -> AutoFixStatus.entries.firstOrNull { it.name == s } }

    fun mark(id: String, status: AutoFixStatus) = store.put(key(id), buildJsonObject { put("s", status.name) }.toString())

    /** Guarda cómo era [before] y su corrección anterior ([oldEdit], tal como está guardada), para poder deshacer. */
    fun markFixed(before: Track, oldEdit: String?) = store.put(key(before.id), buildJsonObject {
        put("s", AutoFixStatus.FIXED.name)
        put("t", before.title); put("a", before.artist); put("al", before.album)
        before.year?.let { put("y", it) }
        before.genre?.let { put("g", it) }
        before.coverUri?.let { put("c", it) }
        if (before.artistFromName) put("n", true)
        oldEdit?.let { put("e", it) }
    }.toString())

    /** Lo necesario para deshacer: cómo queda la pista y la corrección anterior. */
    class Undo(val oldEdit: String?, val restore: (Track) -> Track)

    fun undoOf(id: String): Undo? {
        val r = record(id)?.takeIf { it.text("s") == AutoFixStatus.FIXED.name } ?: return null
        return Undo(r.text("e")) { t ->
            t.copy(
                title = r.text("t") ?: t.title, artist = r.text("a") ?: t.artist, album = r.text("al") ?: t.album,
                year = (r["y"] as? JsonPrimitive)?.intOrNull, genre = r.text("g"), coverUri = r.text("c"),
                artistFromName = (r["n"] as? JsonPrimitive)?.booleanOrNull == true,
            )
        }
    }

    private fun JsonObject.text(k: String) = (this[k] as? JsonPrimitive)?.contentOrNull

    /**
     * Corrige canciones hasta que se cancele. [next] espera y devuelve la siguiente por mirar; [apply] aplica una
     * coincidencia segura; [review] la deja por revisar. Sin respuesta no se guarda nada y se
     * reintenta: al minuto (MusicBrainz suele estar saturado un momento) y, si sigue fallando, cada 10 minutos.
     */
    suspend fun run(firstDelayMs: Long, next: suspend () -> Track, apply: suspend (Track, MetadataCandidate) -> Unit, review: (Track) -> Unit) {
        delay(firstDelayMs)
        var failures = 0
        while (true) {
            val track = next()
            val queries = autoFixQueries(track)
            // Sin nada que consultar no hace falta esperar el minuto.
            if (queries.isEmpty()) { review(track); continue }
            val r = find(track, queries)
            if (r == Found.Offline) { delay(if (++failures < 3) GAP_MS else RETRY_MS); continue }
            failures = 0
            when (r) {
                Found.Offline -> Unit
                Found.Nothing -> review(track)
                is Found.Match -> apply(track, r.candidate)
            }
            delay(GAP_MS)
        }
    }

    private sealed interface Found {
        data object Offline : Found
        data object Nothing : Found
        data class Match(val candidate: MetadataCandidate) : Found
    }

    private suspend fun find(track: Track, queries: List<AutoFixQuery>): Found {
        for (q in queries) {
            val list = when (q) {
                is AutoFixQuery.Song -> metadata.recordings(q.title, q.artist)
                is AutoFixQuery.Name -> metadata.recordingsNamed(q.text)
            } ?: return Found.Offline
            safeAutoFix(track, q, list)?.let { return Found.Match(it) }
        }
        return Found.Nothing
    }

    companion object {
        /** MusicBrainz es gratuito y compartido: una canción por minuto. */
        const val GAP_MS = 60_000L
        const val RETRY_MS = 10 * 60_000L
    }
}
