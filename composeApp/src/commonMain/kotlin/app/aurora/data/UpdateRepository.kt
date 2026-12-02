package app.aurora.data

import app.aurora.platform.HttpClient
import app.aurora.platform.KeyValueStore
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

/** Un archivo de una Release de GitHub (APK, .exe, AppImage…). */
data class ReleaseAsset(val name: String, val url: String, val size: Long)

/** La última versión publicada en GitHub Releases. */
data class ReleaseInfo(
    /** Sin la "v": "0.5.0". */
    val version: String,
    val title: String,
    /** Novedades en texto plano (sin marcas de Markdown), recortadas. */
    val notes: String,
    val pageUrl: String,
    val assets: List<ReleaseAsset>,
)

/** Qué hace Aurora cuando encuentra una versión nueva. */
enum class UpdateMode(val label: String) {
    /** Avisa con una ventana y el usuario decide. */
    NOTIFY("Avisarme"),
    /** La descarga sola y la instala cuando no suena nada (Android pide permiso la primera vez). */
    AUTO("Descargar e instalar"),
    /** No busca. */
    OFF("Nunca"),
}

/**
 * Busca versiones nuevas en GitHub Releases (https://api.github.com, sin cuenta). Solo se pide la última
 * Release pública: no se envía nada del usuario. Por defecto se busca una vez cada 30 días.
 */
class UpdateRepository(
    private val http: HttpClient,
    private val store: KeyValueStore,
    private val currentVersion: String,
    private val now: () -> Long,
) {
    var mode: UpdateMode
        get() = store.get(KEY_MODE)?.let { runCatching { UpdateMode.valueOf(it) }.getOrNull() } ?: UpdateMode.NOTIFY
        set(v) = store.put(KEY_MODE, v.name)

    /** Última búsqueda (milisegundos), o 0 si nunca se buscó. */
    val lastCheckMs: Long get() = store.get(KEY_LAST)?.toLongOrNull() ?: 0L

    /** Versión que el usuario pidió no volver a recordar. */
    var skipped: String?
        get() = store.get(KEY_SKIPPED)
        set(v) = store.put(KEY_SKIPPED, v)

    /** Toca buscar: nunca se buscó o pasaron [CHECK_EVERY_MS] (también si el reloj se atrasó). */
    fun isDue(): Boolean {
        if (mode == UpdateMode.OFF) return false
        val last = lastCheckMs
        val t = now()
        return last == 0L || t - last >= CHECK_EVERY_MS || t < last
    }

    /**
     * Versión con la que se abrió Aurora la vez anterior, y guarda la actual. Si cambió, la app se acaba
     * de actualizar. `null` la primera vez.
     */
    fun previousRunVersion(): String? {
        val prev = store.get(KEY_RUN)
        if (prev != currentVersion) store.put(KEY_RUN, currentVersion)
        return prev
    }

    /** La última Release, o `null` sin conexión o si GitHub no respondió bien. */
    suspend fun fetchLatest(): ReleaseInfo? {
        val r = http.get(LATEST_URL, mapOf("Accept" to "application/vnd.github+json", "User-Agent" to "Aurora/$currentVersion")) ?: return null
        if (r.code != 200) return null
        store.put(KEY_LAST, now().toString())
        return parseRelease(r.body)
    }

    fun isNewer(release: ReleaseInfo): Boolean = compareVersions(release.version, currentVersion) > 0

    companion object {
        const val REPO_URL = "https://github.com/lial97/proyecto-aurora-app"
        const val ISSUES_URL = "$REPO_URL/issues"
        const val RELEASES_URL = "$REPO_URL/releases/latest"
        private const val LATEST_URL = "https://api.github.com/repos/lial97/proyecto-aurora-app/releases/latest"
        const val CHECK_EVERY_MS = 30L * 24 * 60 * 60 * 1000
        private const val KEY_MODE = "actualizaciones.modo"
        private const val KEY_LAST = "actualizaciones.ultima_busqueda"
        private const val KEY_SKIPPED = "actualizaciones.omitida"
        private const val KEY_RUN = "actualizaciones.version_anterior"
        private const val MAX_NOTES = 480
        private val json = Json { ignoreUnknownKeys = true }

        /** Lee la respuesta de /releases/latest; `null` si no es una Release válida. */
        fun parseRelease(body: String): ReleaseInfo? = runCatching {
            val o = json.parseToJsonElement(body) as JsonObject
            fun JsonObject.str(k: String) = (this[k] as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull
            val tag = o.str("tag_name") ?: return null
            if (o.str("draft") == "true" || o.str("prerelease") == "true") return null
            val assets = (o["assets"] as? JsonArray).orEmpty().mapNotNull { a ->
                val ao = a as? JsonObject ?: return@mapNotNull null
                ReleaseAsset(
                    ao.str("name") ?: return@mapNotNull null,
                    ao.str("browser_download_url") ?: return@mapNotNull null,
                    ao["size"]?.jsonPrimitive?.longOrNull ?: 0L,
                )
            }
            val version = tag.trim().removePrefix("v").removePrefix("V")
            // La primera línea suele repetir el título ("Aurora 0.4.0"): ya se muestra arriba.
            val notes = plainNotes(o.str("body").orEmpty()).let { n -> if (n.lineSequence().firstOrNull()?.let { version in it && it.length < 40 } == true) n.substringAfter('\n').trimStart() else n }
            ReleaseInfo(
                version = version,
                title = o.str("name")?.takeIf { it.isNotBlank() } ?: "Aurora ${tag.removePrefix("v")}",
                notes = notes,
                pageUrl = o.str("html_url") ?: RELEASES_URL,
                assets = assets,
            )
        }.getOrNull()

        /** Quita las marcas de Markdown más comunes y recorta a [MAX_NOTES] caracteres. */
        fun plainNotes(md: String): String {
            val text = md.replace("\r", "").lines().joinToString("\n") { line ->
                line.trimEnd()
                    .replace(Regex("^#{1,6}\\s*"), "")
                    .replace(Regex("^\\s*[-*+]\\s+"), "• ")
                    .replace(Regex("\\*\\*|__|`"), "")
                    .replace(Regex("\\[([^\\]]+)]\\([^)]+\\)"), "$1")
            }.replace(Regex("\n{3,}"), "\n\n").trim()
            return if (text.length <= MAX_NOTES) text else text.take(MAX_NOTES).substringBeforeLast('\n').ifBlank { text.take(MAX_NOTES) }.trimEnd().trimEnd('.', ',', ';', ':') + "…"
        }

        /**
         * Compara versiones "1.2.3": negativo si [a] es menor, 0 si iguales, positivo si mayor.
         * Una versión de prueba ("0.5.0-beta") va antes que la final ("0.5.0").
         */
        fun compareVersions(a: String, b: String): Int {
            fun split(v: String): Pair<List<Int>, String?> {
                val clean = v.trim().removePrefix("v").removePrefix("V")
                val main = clean.substringBefore('-').substringBefore('+')
                val pre = clean.substringAfter('-', "").substringBefore('+').ifEmpty { null }
                return main.split('.').map { p -> p.takeWhile(Char::isDigit).toIntOrNull() ?: 0 } to pre
            }
            val (na, pa) = split(a); val (nb, pb) = split(b)
            for (i in 0 until maxOf(na.size, nb.size)) {
                val d = (na.getOrNull(i) ?: 0).compareTo(nb.getOrNull(i) ?: 0)
                if (d != 0) return d
            }
            return when {
                pa == pb -> 0
                pa == null -> 1
                pb == null -> -1
                else -> pa.compareTo(pb)
            }
        }
    }
}
