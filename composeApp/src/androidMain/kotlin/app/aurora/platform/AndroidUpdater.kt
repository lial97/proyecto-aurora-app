package app.aurora.platform

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Actualizaciones en Android con PackageInstaller: descarga el APK de la Release y lo instala encima
 * (misma firma y versionCode mayor: se conservan la música, las listas y los ajustes).
 *
 * - La primera vez Android pide "Instalar apps desconocidas" para Aurora y confirmar la instalación.
 * - Desde Android 12, si Aurora ya se instaló a sí misma, las siguientes pueden instalarse sin preguntar
 *   (setRequireUserAction + UPDATE_PACKAGES_WITHOUT_USER_ACTION). Si el sistema igual quiere confirmar,
 *   [UpdateInstallReceiver] abre su ventana.
 */
class AndroidUpdater(private val context: Context) : AppUpdater {
    private val dir get() = File(context.cacheDir, "actualizacion")

    override fun assetFor(names: List<String>): String? =
        names.firstOrNull { it.endsWith("-android.apk", ignoreCase = true) } ?: names.firstOrNull { it.endsWith(".apk", ignoreCase = true) }

    override suspend fun download(url: String, name: String, expectedSize: Long, onProgress: (Float) -> Unit): String? = withContext(Dispatchers.IO) {
        runCatching {
            dir.mkdirs()
            val out = File(dir, "aurora.apk.parcial")
            var c = open(url)
            // GitHub redirige a su CDN: se sigue a mano (HttpURLConnection no cruza de host con https).
            repeat(5) { if (c.responseCode in 300..399) c = open(c.getHeaderField("Location") ?: return@runCatching null) }
            if (c.responseCode != 200) return@runCatching null
            val total = expectedSize.takeIf { it > 0 } ?: c.contentLengthLong
            var done = 0L
            c.inputStream.use { input ->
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
            val apk = File(dir, "aurora.apk")
            if (!out.renameTo(apk)) { out.delete(); return@runCatching null }
            apk.absolutePath
        }.onFailure { Log.w(TAG, "descarga", it) }.getOrNull()
    }

    private fun open(url: String) = (java.net.URL(url).openConnection() as java.net.HttpURLConnection).apply {
        connectTimeout = 10_000; readTimeout = 20_000; instanceFollowRedirects = true
        setRequestProperty("User-Agent", "Aurora")
    }

    override suspend fun install(path: String): InstallResult = withContext(Dispatchers.IO) {
        val pm = context.packageManager
        val apk = File(path)
        // Que sea Aurora y más nueva que la instalada (si no, Android la rechazaría al final).
        val info = runCatching { pm.getPackageArchiveInfo(apk.absolutePath, 0) }.getOrNull()
            ?: return@withContext InstallResult.Failed("El archivo descargado está dañado. Vuelve a intentarlo.")
        val mine = pm.getPackageInfo(context.packageName, 0)
        if (info.packageName != context.packageName) return@withContext InstallResult.Failed("El archivo descargado no es Aurora.")
        if (info.longVersionCodeCompat() <= mine.longVersionCodeCompat()) return@withContext InstallResult.Failed("La versión descargada no es más nueva que la instalada.")
        if (!pm.canRequestPackageInstalls()) return@withContext InstallResult.NeedsPermission

        runCatching {
            val installer = pm.packageInstaller
            val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
                setAppPackageName(context.packageName)
                setSize(apk.length())
                if (Build.VERSION.SDK_INT >= 31) setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
            }
            val id = installer.createSession(params)
            installer.openSession(id).use { session ->
                session.openWrite("aurora.apk", 0, apk.length()).use { o -> apk.inputStream().use { it.copyTo(o) }; session.fsync(o) }
                val flags = PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)
                val intent = Intent(context, UpdateInstallReceiver::class.java).setPackage(context.packageName)
                session.commit(PendingIntent.getBroadcast(context, id, intent, flags).intentSender)
            }
            InstallResult.Started
        }.getOrElse { e ->
            Log.w(TAG, "instalar", e)
            InstallResult.Failed("No se pudo instalar la versión nueva.")
        }
    }

    override fun openInstallPermission() {
        runCatching {
            context.startActivity(
                Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }
    }

    override fun cleanup() { dir.deleteRecursively() }

    companion object { const val TAG = "AuroraUpdate" }
}

@Suppress("DEPRECATION")
private fun android.content.pm.PackageInfo.longVersionCodeCompat(): Long =
    if (Build.VERSION.SDK_INT >= 28) longVersionCode else versionCode.toLong()

/** Respuesta de PackageInstaller: abre la confirmación del sistema si hace falta o avisa del error. */
class UpdateInstallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        when (status) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                @Suppress("DEPRECATION")
                val confirm = (if (Build.VERSION.SDK_INT >= 33) intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java) else intent.getParcelableExtra(Intent.EXTRA_INTENT)) ?: return
                runCatching { context.startActivity(confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                    .onFailure { Log.w(AndroidUpdater.TAG, "confirmación", it) }
            }
            PackageInstaller.STATUS_SUCCESS -> Log.i(AndroidUpdater.TAG, "instalada")
            else -> {
                val msg = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)
                Log.w(AndroidUpdater.TAG, "falló: $status $msg")
                // El usuario canceló (STATUS_FAILURE_ABORTED) no es un error que haya que mostrar.
                if (status != PackageInstaller.STATUS_FAILURE_ABORTED) app.aurora.AuroraRuntime.peek()?.show("No se pudo instalar la actualización")
            }
        }
    }
}
