package app.aurora

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.aurora.data.ReleaseAsset
import app.aurora.data.ReleaseInfo
import app.aurora.data.UpdateMode
import app.aurora.data.UpdateRepository
import app.aurora.platform.InstallResult
import app.aurora.platform.PlatformServices
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.time.Clock

/** En qué va la búsqueda o la instalación de una versión nueva. */
sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data object UpToDate : UpdateState
    data object Offline : UpdateState
    data class Available(val release: ReleaseInfo) : UpdateState
    data class Downloading(val release: ReleaseInfo, val progress: Float) : UpdateState
    /** Descargada: falta instalarla (o el permiso de Android). */
    data class Ready(val release: ReleaseInfo, val path: String, val needsPermission: Boolean = false) : UpdateState
    /** Instalada (AppImage): falta reiniciar. */
    data class Installed(val release: ReleaseInfo) : UpdateState
    data class Failed(val release: ReleaseInfo, val message: String) : UpdateState
}

/**
 * Actualizaciones de Aurora: busca cada 30 días en GitHub Releases y, según [UpdateMode], avisa o descarga
 * e instala sola. El modo automático espera a que no suene nada para instalar (en Android la app se cierra).
 */
class Updates(
    private val scope: CoroutineScope,
    private val platform: PlatformServices,
    /** Si algo está sonando (para no cortar la música al instalar sola). */
    private val isPlaying: () -> Boolean,
    private val waitUntilIdle: suspend () -> Unit,
    /** Muestra la ventana de la actualización (si no hay otra abierta). */
    private val prompt: () -> Unit,
    private val toast: (String) -> Unit,
) {
    val repo = UpdateRepository(platform.http, platform.store, APP_VERSION) { Clock.System.now().toEpochMilliseconds() }

    var state by mutableStateOf<UpdateState>(UpdateState.Idle)
        private set

    var mode by mutableStateOf(repo.mode)
        private set

    private var job: Job? = null

    /** La versión encontrada, en cualquier paso (para el aviso de Ajustes). */
    val pending: ReleaseInfo?
        get() = when (val s = state) {
            is UpdateState.Available -> s.release
            is UpdateState.Downloading -> s.release
            is UpdateState.Ready -> s.release
            is UpdateState.Installed -> s.release
            is UpdateState.Failed -> s.release
            else -> null
        }

    fun changeMode(m: UpdateMode) { mode = m; repo.mode = m }

    /** Al abrir la app: avisa si se acaba de actualizar y busca si pasaron 30 días (unos segundos después). */
    fun onAppOpened() {
        val prev = repo.previousRunVersion()
        if (prev != null && UpdateRepository.compareVersions(APP_VERSION, prev) > 0) {
            platform.updater?.cleanup()
            toast("Aurora se actualizó a la versión $APP_VERSION")
        }
        if (!repo.isDue() || job?.isActive == true) return
        job = scope.launch {
            // Sin competir con el arranque ni con el primer escaneo.
            delay(STARTUP_DELAY_MS)
            check(manual = false)
        }
    }

    /** "Buscar actualizaciones" en Ajustes › Acerca de. */
    fun checkNow() {
        if (state is UpdateState.Checking || state is UpdateState.Downloading) return
        // La búsqueda automática que espera al arranque se reemplaza por esta.
        job?.cancel()
        job = scope.launch { check(manual = true) }
    }

    private suspend fun check(manual: Boolean) {
        state = UpdateState.Checking
        val r = repo.fetchLatest()
        when {
            r == null -> state = if (manual) UpdateState.Offline else UpdateState.Idle
            !repo.isNewer(r) -> state = if (manual) UpdateState.UpToDate else UpdateState.Idle
            else -> {
                state = UpdateState.Available(r)
                val skipped = !manual && repo.skipped == r.version
                if (skipped) return
                if (mode == UpdateMode.AUTO && !manual && assetOf(r) != null) download(r, auto = true)
                else prompt()
            }
        }
    }

    /** Si en este equipo se puede descargar e instalar sola (si no, se abre la página de la versión). */
    fun installsHere(r: ReleaseInfo): Boolean = assetOf(r) != null

    private fun assetOf(r: ReleaseInfo): ReleaseAsset? {
        val updater = platform.updater ?: return null
        val name = updater.assetFor(r.assets.map { it.name }) ?: return null
        return r.assets.firstOrNull { it.name == name }
    }

    /** "Actualizar": descarga e instala, o abre la página si en este equipo no se puede instalar sola. */
    fun update() {
        val s = state
        when (s) {
            is UpdateState.Ready -> scope.launch { install(s.release, s.path, auto = false) }
            is UpdateState.Installed -> platform.updater?.restart()
            is UpdateState.Downloading -> {}
            else -> {
                val r = pending ?: return
                if (assetOf(r) == null) { openPage(r); return }
                if (job?.isActive == true) return
                job = scope.launch { download(r, auto = false) }
            }
        }
    }

    private suspend fun download(r: ReleaseInfo, auto: Boolean) {
        val updater = platform.updater ?: return
        val asset = assetOf(r) ?: return
        state = UpdateState.Downloading(r, 0f)
        var last = 0f
        val path = updater.download(asset.url, asset.name, asset.size) { p ->
            // Como mucho 100 avisos: no redibujar por cada bloque descargado.
            if (p - last >= .01f || p >= 1f) { last = p; state = UpdateState.Downloading(r, p) }
        }
        if (path == null) {
            state = UpdateState.Failed(r, "No se pudo descargar. Revisa la conexión e inténtalo de nuevo.")
            if (!auto) prompt()
            return
        }
        state = UpdateState.Ready(r, path)
        if (auto) {
            // Instalar cierra Aurora: se espera a que la música esté en pausa.
            if (isPlaying()) waitUntilIdle()
            install(r, path, auto = true)
        } else install(r, path, auto = false)
    }

    private suspend fun install(r: ReleaseInfo, path: String, auto: Boolean) {
        val updater = platform.updater ?: return
        when (val res = updater.install(path)) {
            InstallResult.Started -> {}
            InstallResult.NeedsPermission -> { state = UpdateState.Ready(r, path, needsPermission = true); prompt() }
            InstallResult.Restart -> { state = UpdateState.Installed(r); prompt() }
            is InstallResult.Failed -> { state = UpdateState.Failed(r, res.message); prompt() }
        }
    }

    fun openPermission() = platform.updater?.openInstallPermission()

    fun openPage(r: ReleaseInfo? = pending) {
        if (!platform.openUrl(r?.pageUrl ?: UpdateRepository.RELEASES_URL)) toast("No se pudo abrir el navegador")
    }

    /** "Omitir esta versión": no se vuelve a avisar de ella (sí de la siguiente). */
    fun skip() { pending?.let { repo.skipped = it.version } }

    /** El usuario cerró la ventana sin actualizar: queda el aviso en Ajustes. */
    fun dismissed() { if (state is UpdateState.UpToDate || state is UpdateState.Offline) state = UpdateState.Idle }

    companion object {
        const val STARTUP_DELAY_MS = 8_000L
    }
}

/** Espera a que el reproductor deje de sonar. */
internal suspend fun waitNotPlaying(state: AppState) {
    state.player.state.first { !it.isPlaying }
}
