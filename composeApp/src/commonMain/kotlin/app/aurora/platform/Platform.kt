package app.aurora.platform

import androidx.compose.ui.graphics.ImageBitmap
import app.aurora.domain.Track
import app.aurora.player.MediaEngine

/** Almacén clave-valor para ajustes (tema, carpetas, volumen). */
interface KeyValueStore {
    fun get(key: String): String?
    fun put(key: String, value: String?)
}

/** Progreso del escaneo: archivos procesados y total (si se conoce). */
data class ScanProgress(val done: Int, val total: Int?)

/** Cómo se muestra una carpeta: nombre ("Rock") y ruta ("Almacenamiento interno/Music/Rock"). */
data class FolderLabel(val name: String, val path: String)

/**
 * Carpeta sugerida en la configuración inicial. [path] es lo que se añade (escritorio) o donde se abre el
 * selector del sistema (Android). [count] es cuántos archivos tiene; `null` si no se puede contar (Android).
 */
data class FolderSuggestion(val name: String, val path: String, val count: Int?)

/** Acceso a los archivos multimedia del dispositivo. */
interface MediaSource {
    /** Carpetas que se escanean si el usuario aún no eligió ninguna. */
    fun defaultFolders(): List<String>

    /** Si la plataforma puede abrir un selector de carpetas del sistema. */
    val canPickFolder: Boolean

    /** Si esta plataforma puede borrar archivos de la biblioteca. */
    val canDelete: Boolean get() = false

    /** Abre el selector de carpetas; `null` si se cancela. */
    suspend fun pickFolder(): String?

    /** Abre el selector de carpetas ya ubicado en [initial] (una de [suggestFolders]). */
    suspend fun pickFolder(initial: String?): String? = pickFolder()

    /**
     * Carpetas habituales con música o videos que aún no se eligieron (nunca la cámara, capturas, WhatsApp,
     * Telegram, Imágenes ni Documentos). Si [FolderSuggestion.count] no es `null`, solo las que tienen archivos.
     */
    suspend fun suggestFolders(type: app.aurora.domain.MediaType, chosen: List<String>): List<FolderSuggestion> = emptyList()

    /** Si tocar una sugerencia la añade directamente (escritorio) o abre el selector en ella (Android). */
    val suggestionsAddDirectly: Boolean get() = true

    /** Si una carpeta guardada sigue sirviendo (Android solo acepta las elegidas con el selector del sistema). */
    fun isUsableFolder(folder: String): Boolean = true

    /** Nombre corto y ruta legible de una carpeta guardada (en Android las carpetas son URIs del sistema). */
    fun describeFolder(folder: String): FolderLabel =
        FolderLabel(folder.trimEnd('/', '\\').substringAfterLast('/').substringAfterLast('\\').ifEmpty { folder }, folder)

    /** Carpetas con música o video detectadas por el sistema (para elegir desde la app). */
    suspend fun candidateFolders(): List<String>

    /** Busca audio y video dentro de [folders] (incluye subcarpetas). */
    suspend fun scan(folders: List<String>, onProgress: (ScanProgress) -> Unit): List<Track>

    /** Si [decodeForTempo] funciona en esta plataforma. */
    val canDecodeForTempo: Boolean get() = false

    /** El tempo que trae escrito el archivo, si [scan] no lo leyó ya; `null` si no lo trae. */
    suspend fun readTempoTag(track: Track): Int? = null

    /** Un fragmento de la canción (unos 20 s del medio) en mono, para calcular su tempo; `null` si no se pudo. */
    suspend fun decodeForTempo(track: Track): app.aurora.domain.Pcm? = null

    /** Canciones que se analizan a la vez para el tempo (en segundo plano). */
    val tempoParallelism: Int get() = 1

    /** Avisa cuando cambian archivos multimedia dentro de [folders] (para "Vigilar cambios"). */
    fun watch(folders: List<String>): kotlinx.coroutines.flow.Flow<Unit> = kotlinx.coroutines.flow.emptyFlow()

    /** Escribe título, artista, álbum, año y género en las etiquetas del archivo. */
    suspend fun writeTags(track: Track, edit: app.aurora.domain.TrackEdit): Boolean = false

    /** Abre la carpeta del archivo en el explorador del sistema. */
    suspend fun revealInFolder(track: Track): Boolean = false

    /** Borra el archivo de [track] (en el PC lo manda a la papelera si se puede). Devuelve si se borró. */
    suspend fun deleteFile(track: Track): Boolean = false

    /** Guarda la letra como archivo .lrc junto a la canción (para que otros reproductores también la usen). */
    suspend fun saveLyricsFile(track: Track, lrc: String): Boolean = false

    /** Carpetas de la biblioteca donde Aurora no puede escribir (en Android, elegidas antes con permiso solo de lectura). */
    fun foldersWithoutWrite(folders: List<String>): List<String> = emptyList()

    /** Carga la portada de una pista (incrustada en el archivo o imagen de la carpeta). */
    suspend fun loadCover(track: Track): ImageBitmap?

    /**
     * Fotogramas de vista previa de un video (varios momentos del video, en orden).
     * El primero sirve de miniatura. Vacío si la plataforma no puede generarlos.
     */
    suspend fun loadPreviewFrames(track: Track): List<ImageBitmap> = emptyList()
}

/** Respuesta HTTP mínima. */
data class HttpResponse(val code: Int, val body: String)

/** Cliente HTTP para servicios abiertos (LRCLIB). `null` = sin conexión o error de red. */
fun interface HttpClient {
    suspend fun get(url: String, headers: Map<String, String>): HttpResponse?

    /** Descarga un archivo (portadas). `null` = error de red o respuesta distinta de 200. */
    suspend fun getBytes(url: String, headers: Map<String, String>): ByteArray? = null
}

/** Archivos guardados por la app (portadas descargadas). Permanentes: no es una caché que el sistema pueda borrar. */
interface BlobStore {
    fun read(key: String): ByteArray?
    fun write(key: String, bytes: ByteArray): Boolean
    fun delete(key: String)

    /** En memoria (pruebas y plataformas sin almacenamiento). */
    class Memory : BlobStore {
        private val map = mutableMapOf<String, ByteArray>()
        override fun read(key: String) = map[key]
        override fun write(key: String, bytes: ByteArray): Boolean { map[key] = bytes; return true }
        override fun delete(key: String) { map.remove(key) }
    }
}

/** Caché de textos pequeños en disco (letras descargadas). */
interface TextCache {
    fun get(key: String): String?
    fun put(key: String, value: String)
    /** Cantidad de entradas y bytes ocupados. */
    fun stats(): Pair<Int, Long> = 0 to 0L
    fun clear() {}
}

/** Resultado de instalar una actualización descargada. */
sealed interface InstallResult {
    /** El sistema tomó el control (instalador de Android o de Windows): la app se cerrará sola. */
    data object Started : InstallResult
    /** Android: falta "Instalar apps desconocidas" para Aurora. */
    data object NeedsPermission : InstallResult
    /** Ya quedó instalada: falta reiniciar Aurora (AppImage). */
    data object Restart : InstallResult
    data class Failed(val message: String) : InstallResult
}

/**
 * Descarga e instala versiones nuevas publicadas en GitHub Releases. Cada plataforma elige su instalador:
 * el APK en Android, el .exe en Windows y el AppImage en Linux. Si no hay uno que sirva (.deb, macOS), se
 * abre la página de la versión.
 */
interface AppUpdater {
    /** El archivo de la Release que sirve en este equipo, entre [names]; `null` = solo abrir la página. */
    fun assetFor(names: List<String>): String?

    /** Descarga [url] y devuelve la ruta del archivo; `null` si falló o no pesa [expectedSize] bytes. */
    suspend fun download(url: String, name: String, expectedSize: Long, onProgress: (Float) -> Unit): String?

    suspend fun install(path: String): InstallResult

    /** Android: abre el permiso "Instalar apps desconocidas" de Aurora. */
    fun openInstallPermission() {}

    /** Vuelve a abrir Aurora (después de [InstallResult.Restart]). */
    fun restart() {}

    /** Borra las descargas de actualizaciones que ya no hacen falta. */
    fun cleanup() {}
}

class PlatformServices(
    val name: String,
    /** Es un PC: se usa la interfaz de escritorio. */
    val isDesktop: Boolean,
    val store: KeyValueStore,
    val media: MediaSource,
    /** Motor de audio real, o `null` si la plataforma aún no lo tiene (se simula). */
    val mediaEngine: MediaEngine?,
    val http: HttpClient = HttpClient { _, _ -> null },
    val textCache: TextCache = MemoryTextCache(),
    val files: BlobStore = BlobStore.Memory(),
    /** Compilación de depuración: muestra opciones de prueba (p. ej. "Repetir configuración inicial"). */
    val isDebug: Boolean = false,
    /** Actualizaciones automáticas; `null` si la plataforma no las tiene. */
    val updater: AppUpdater? = null,
    /** Abre un enlace en el navegador; `false` si no se pudo. */
    val openUrl: (String) -> Boolean = { false },
)

class MemoryTextCache : TextCache {
    private val map = mutableMapOf<String, String>()
    override fun get(key: String) = map[key]
    override fun put(key: String, value: String) { map[key] = value }
    override fun stats() = map.size to map.values.sumOf { it.length.toLong() }
    override fun clear() = map.clear()
}

expect fun createPlatformServices(): PlatformServices

/** Almacén en memoria (pruebas y plataformas sin persistencia). */
class MemoryStore : KeyValueStore {
    private val map = mutableMapOf<String, String>()
    override fun get(key: String) = map[key]
    override fun put(key: String, value: String?) {
        if (value == null) map.remove(key) else map[key] = value
    }
}
