package app.aurora.platform

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/**
 * Actualizaciones en escritorio:
 * - Windows: descarga el .exe y lo abre (el instalador reemplaza la versión anterior por su upgradeUuid).
 * - Linux con AppImage: reemplaza el archivo AppImage en su sitio y ofrece reiniciar.
 * - .deb, macOS o `gradlew run`: se abre la página de la versión.
 */
class DesktopUpdater : AppUpdater {
    private val os = System.getProperty("os.name").orEmpty().lowercase()
    private val appImage: File? = System.getenv("APPIMAGE")?.let(::File)?.takeIf { it.isFile }
    private val dir = File(System.getProperty("java.io.tmpdir"), "aurora-actualizacion")
    private val client = java.net.http.HttpClient.newBuilder()
        .followRedirects(java.net.http.HttpClient.Redirect.NORMAL)
        .connectTimeout(java.time.Duration.ofSeconds(10)).build()

    override fun assetFor(names: List<String>): String? = when {
        "win" in os && System.getProperty("aurora.debug") != "true" -> names.firstOrNull { it.endsWith(".exe", ignoreCase = true) }
        appImage != null -> names.firstOrNull { it.endsWith(".AppImage", ignoreCase = true) && "x86_64" in it }
        else -> null
    }

    override suspend fun download(url: String, name: String, expectedSize: Long, onProgress: (Float) -> Unit): String? = withContext(Dispatchers.IO) {
        runCatching {
            dir.mkdirs()
            val safe = name.filter { it.isLetterOrDigit() || it in "._-" }
            val out = File(dir, "$safe.parcial")
            val req = java.net.http.HttpRequest.newBuilder(java.net.URI(url)).header("User-Agent", "Aurora").GET().build()
            val res = client.send(req, java.net.http.HttpResponse.BodyHandlers.ofInputStream())
            if (res.statusCode() != 200) return@runCatching null
            val total = expectedSize.takeIf { it > 0 } ?: res.headers().firstValueAsLong("content-length").orElse(0L)
            var done = 0L
            res.body().use { input ->
                out.outputStream().buffered().use { o ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = input.read(buf); if (n < 0) break
                        o.write(buf, 0, n); done += n
                        if (total > 0) onProgress((done.toFloat() / total).coerceAtMost(1f))
                    }
                }
            }
            if (expectedSize > 0 && done != expectedSize) { out.delete(); return@runCatching null }
            val final = File(dir, safe)
            Files.move(out.toPath(), final.toPath(), StandardCopyOption.REPLACE_EXISTING)
            final.absolutePath
        }.getOrNull()
    }

    override suspend fun install(path: String): InstallResult = withContext(Dispatchers.IO) {
        val f = File(path)
        runCatching {
            when {
                path.endsWith(".exe", ignoreCase = true) -> {
                    ProcessBuilder(f.absolutePath).start()
                    // El instalador necesita la app cerrada para reemplazar sus archivos.
                    Thread { Thread.sleep(1500); kotlin.system.exitProcess(0) }.start()
                    InstallResult.Started
                }
                path.endsWith(".AppImage", ignoreCase = true) && appImage != null -> {
                    // Se copia al lado y se renombra: el AppImage abierto sigue funcionando hasta reiniciar.
                    val tmp = File(appImage.parentFile, ".${appImage.name}.nuevo")
                    f.copyTo(tmp, overwrite = true)
                    tmp.setExecutable(true, false)
                    Files.move(tmp.toPath(), appImage.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
                    f.delete()
                    InstallResult.Restart
                }
                else -> InstallResult.Failed("Este instalador no se puede abrir desde Aurora.")
            }
        }.getOrElse { e ->
            InstallResult.Failed(if (e is java.nio.file.AccessDeniedException) "Aurora no tiene permiso para reemplazar ${appImage?.name}." else "No se pudo instalar la versión nueva.")
        }
    }

    override fun restart() {
        val img = appImage ?: return
        runCatching { ProcessBuilder(img.absolutePath).start() }
        kotlin.system.exitProcess(0)
    }

    override fun cleanup() { dir.deleteRecursively() }
}

/** Abre un enlace en el navegador del sistema. */
fun openInBrowser(url: String): Boolean {
    val os = System.getProperty("os.name").orEmpty().lowercase()
    // En Linux, xdg-open respeta el navegador elegido (java.awt.Desktop falla en muchos escritorios Wayland).
    if ("linux" in os && runCatching { ProcessBuilder("xdg-open", url).start(); true }.getOrDefault(false)) return true
    return runCatching {
        val d = java.awt.Desktop.getDesktop()
        d.browse(java.net.URI(url)); true
    }.getOrDefault(false)
}
