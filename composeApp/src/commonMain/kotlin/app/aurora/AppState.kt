package app.aurora

import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.mapNotNull
import org.jetbrains.compose.resources.decodeToImageBitmap
import app.aurora.domain.isAutoFixCandidate
import app.aurora.domain.needsCorrection
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.aurora.components.CoverCache
import app.aurora.data.LibraryRepository
import app.aurora.data.PlaylistRepository
import app.aurora.data.SettingsRepository
import app.aurora.data.sample.SampleData
import app.aurora.domain.MediaType
import app.aurora.domain.Playlist
import app.aurora.domain.Track
import app.aurora.domain.autoMixes
import app.aurora.domain.resolve
import kotlinx.datetime.toLocalDateTime
import app.aurora.platform.PlatformServices
import app.aurora.player.DefaultPlayerController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** Ventanas emergentes de la app (hoja de opciones y diálogos de listas). */
sealed interface AppDialog {
    /** Opciones de una canción; [inPlaylist] si se abrió desde una lista del usuario. */
    data class TrackMenu(
        val track: Track,
        val inPlaylist: Playlist? = null,
        /** Punto de la ventana donde se hizo clic derecho (menú contextual); `null` = hoja/centrado. */
        val anchor: androidx.compose.ui.geometry.Offset? = null,
    ) : AppDialog
    /** Ventana con todos los datos de la pista. */
    data class TrackDetails(val track: Track) : AppDialog
    /** Confirmar antes de borrar el archivo de una pista. */
    data class DeleteTrack(val track: Track) : AppDialog
    /** Editar título, artista, álbum, año y género. */
    data class EditTrack(val track: Track) : AppDialog
    /** Corregir datos con MusicBrainz (F5). */
    data class FixMetadata(val track: Track) : AppDialog
    /** Lista de canciones con datos dudosos. */
    data object TracksToFix : AppDialog
    data class AddToPlaylist(val tracks: List<Track>) : AppDialog
    /** Crear lista (opcionalmente con canciones ya elegidas). */
    data class NewPlaylist(val tracks: List<Track> = emptyList()) : AppDialog
    data class RenamePlaylist(val playlist: Playlist) : AppDialog
    data class DeletePlaylist(val playlist: Playlist) : AppDialog
    /** Opciones al mantener pulsada una lista en Inicio. */
    data class PlaylistMenu(val playlist: Playlist) : AppDialog
    /** Cambiar el nombre del saludo. */
    data object EditName : AppDialog
    /** "¿Te gustó la mezcla de hoy?" (tras escuchar 3 canciones de ella). */
    data object DailyMixFeedback : AppDialog
    /** Hay una versión nueva de Aurora (o se está descargando o instalando). */
    data object Update : AppDialog
}

/** Estado compartido por la interfaz móvil y la de escritorio. */
/** Temporizador de apagado: a una hora concreta o al terminar la canción actual. */
/** "Tu mezcla de hoy" lista para mostrar: la lista (con su nombre por géneros) y la respuesta del usuario. */
data class DailyMixView(val playlist: Playlist, val answer: app.aurora.data.MixAnswer)

data class SleepTimer(val atMs: Long?, val endOfTrack: Boolean, val label: String)

/** Selector a pantalla completa: crear una lista nueva o añadir canciones a [target]. */
data class PlaylistSelectorState(
    val name: String,
    val target: Playlist? = null,
    val initialIds: Set<String> = emptySet(),
)

class AppState(private val scope: CoroutineScope, val platform: PlatformServices) {
    // Sin carpetas por defecto: el usuario elige (las habituales aparecen como sugerencias en la configuración inicial).
    val settings = SettingsRepository(platform.store, emptyList(), legacySkipsWelcome = platform.isDesktop).also { st ->
        // Se olvidan carpetas que ya no sirven (en Android, las rutas de versiones anteriores).
        st.folders.value.filterNot(platform.media::isUsableFolder).forEach(st::removeFolder)
        st.videoFolders.value.filterNot(platform.media::isUsableFolder).forEach(st::removeVideoFolder)
    }
    val prefsRepo = app.aurora.data.PrefsRepository(platform.store)
    private val edits = app.aurora.data.EditsRepository(platform.store)
    val stats = app.aurora.data.PlayStatsRepository(platform.store)
    private val offsets = app.aurora.data.LyricsOffsetRepository(platform.store)
    val library = LibraryRepository(scope, platform.media, settings, edits, platform.files)
    val player = DefaultPlayerController(scope, platform.mediaEngine, settings.volume)

    /** Versiones nuevas desde GitHub Releases (Ajustes › Acerca de). */
    val updates = Updates(
        scope, platform,
        isPlaying = { player.state.value.isPlaying },
        waitUntilIdle = { waitNotPlaying(this) },
        prompt = { if (dialog == null || dialog == AppDialog.Update) dialog = AppDialog.Update },
        toast = { show(it) },
    )
    // La portada descargada con "Corregir datos" tiene prioridad sobre la del archivo.
    val covers = CoverCache { t -> customCover(t.id) ?: platform.media.loadCover(t) }
    val previews = app.aurora.components.PreviewCache { platform.media.loadPreviewFrames(it) }
    private val lists = PlaylistRepository(platform.store)
    private val dailyMixRepo = app.aurora.data.DailyMixRepository(platform.store)

    /** "Tu mezcla de hoy" (null hasta que la biblioteca está lista o si no hay canciones). */
    var dailyMix by mutableStateOf<DailyMixView?>(null)
        private set
    val lyricsRepo = app.aurora.data.LyricsRepository(platform.http, platform.textCache, platform.store)
    val metadata = app.aurora.data.MetadataRepository(platform.http)
    private val tempos = app.aurora.data.TempoRepository(platform.store, platform.http, metadata)
    private val artistGenres = app.aurora.data.ArtistGenreRepository(platform.store, metadata)

    private val autoFix = app.aurora.data.AutoFixRepository(platform.store, metadata)

    /** Género de cada canción (por id) que se pudo averiguar: lo usan las mezclas. */
    var genres by mutableStateOf<Map<String, app.aurora.domain.Genre>>(emptyMap())
        private set
    // Aquí arriba porque la búsqueda de géneros puede empezar ya en el `init`.
    private var unknownArtists: List<String> = emptyList()
    private var genreJob: kotlinx.coroutines.Job? = null
    private var genreRetryAtMs = 0L
    /** Artistas ya revisados: la biblioteca avisa muchas veces sin que cambien. */
    private var genresAskedFor: List<String>? = null

    /** Letra de la pista actual (archivo, caché o LRCLIB). */
    var lyrics by mutableStateOf<app.aurora.data.LyricsState>(app.aurora.data.LyricsState.None)
    private var lyricsFor: String? = null

    var toast by mutableStateOf<String?>(null)
    /** Acción opcional del aviso (por ejemplo, "Abrir" la lista recién creada). */
    var toastActionLabel by mutableStateOf<String?>(null)
    var toastAction by mutableStateOf<(() -> Unit)?>(null)
    var source by mutableStateOf("Tu biblioteca")

    /** Lista desde la que empezó la cola actual (`null` = otra procedencia). */
    var playingPlaylistId by mutableStateOf<String?>(null)
        private set

    var dialog by mutableStateOf<AppDialog?>(null)

    /** Selector de canciones y videos para crear una lista o añadir a una existente. */
    var playlistSelector by mutableStateOf<PlaylistSelectorState?>(null)

    /** Rectángulo del menú contextual abierto (en coordenadas de la ventana), para cerrar al hacer clic fuera. */
    var contextMenuBounds: androidx.compose.ui.geometry.Rect? = null

    /** Canciones con "Me gusta" (se guardan). */
    var liked by mutableStateOf(lists.liked.value)
        private set

    /** Listas creadas por el usuario (se guardan). */
    var userPlaylists by mutableStateOf(lists.playlists.value)
        private set

    /** Aumenta cada vez que empieza un video: la interfaz abre la vista de video. */
    var videoRequests by mutableIntStateOf(0)
        private set

    /**
     * Aumenta cuando empieza un video desde una lista: el móvil lo abre a pantalla completa (horizontal si el video
     * lo es). Los cambios automáticos a un video dentro de la lista los detecta la propia interfaz.
     */
    var fullscreenRequests by mutableIntStateOf(0)
        private set

    /** Aumenta cuando algo de fuera de la app (un widget) pide abrir el reproductor. */
    var playerRequests by mutableIntStateOf(0)
        private set

    /** Aumenta cuando el estado vacío de Videos pide abrir Ajustes › Biblioteca. */
    var settingsLibraryRequests by mutableIntStateOf(0)
        private set

    fun requestSettingsLibrary() { settingsLibraryRequests++ }


    /** Con la app recién abierta la cola tarda un momento en volver: se espera hasta 10 s. */
    fun requestPlayer() {
        scope.launch {
            kotlinx.coroutines.withTimeoutOrNull(10_000) { player.state.first { it.current != null } } ?: return@launch
            playerRequests++
        }
    }

    /**
     * Pista de video para la que el usuario cerró el mini video flotante con × (el sonido sigue).
     * Dura hasta que cambia la pista: pausar y reanudar no lo vuelve a mostrar.
     */
    var pipClosedFor by mutableStateOf<String?>(null)

    /** El usuario eligió "Canción" con un video sonando: los videos siguientes no se abren solos. */
    var videoInBackground by mutableStateOf(false)

    /**
     * Android: la app está en la ventanita de imagen en imagen del sistema (salió con un video sonando).
     * La interfaz muestra solo el video. Lo cambia MainActivity.
     */
    var inSystemPip by mutableStateOf(false)

    /** Video a pantalla completa. */
    var videoFullscreen by mutableStateOf(false)
        private set

    /** Atrás en Inicio: Android manda la app a segundo plano (la música sigue). */
    var onExitToBackground: () -> Unit = {}

    /** Lo conecta la ventana de escritorio para poner la ventana en pantalla completa. */
    var onWindowFullscreen: (Boolean) -> Unit = {}

    /** Hay motor real (VLC en escritorio). */
    val hasRealAudio: Boolean get() = platform.mediaEngine?.available == true
    val canPlayVideo: Boolean get() = platform.mediaEngine?.video != null && hasRealAudio

    /** Desfase de la letra de la pista actual (ms; positivo = la letra va adelantada y se retrasa). */
    var lyricsOffsetMs by mutableStateOf(0L)
        private set

    var sleep by mutableStateOf<SleepTimer?>(null)
        private set

    /** Reproduciendo › Enfoque: solo la letra. */
    var nowPlayingFocus by mutableStateOf(false)
    private var sleepJob: kotlinx.coroutines.Job? = null

    /** Para refrescar la ficha tras reproducir o editar (las estadísticas no son estado de Compose). */
    var statsVersion by mutableIntStateOf(0)
        private set

    init {
        // Antes que la cola guardada (puede volver enseguida): si no, el aleatorio la mezclaría otra vez.
        if (platform.store.get(KEY_SHUFFLE) == "1" && !player.state.value.shuffle) player.toggleShuffle()
        if (platform.store.get(KEY_REPEAT) == "1" && !player.state.value.repeatOne) player.toggleRepeat()
        // Con la biblioteca guardada, la música ya se ve; el escaneo corre callado de fondo.
        library.startupScan()
        // Las preferencias se aplican al instante y cada vez que cambian.
        scope.launch {
            prefsRepo.prefs.collect { p ->
                player.configure(p.fadeSec, p.gapless, p.endOfQueue == app.aurora.data.EndOfQueue.REPEAT)
                player.setEqualizer(p.eq)
                player.setNormalize(p.normalize)
                lyricsRepo.preferFile = p.lrcFirst
                library.setIncludeVideos(p.includeVideos)
            }
        }
        scope.launch {
            var watching: Boolean? = null
            prefsRepo.prefs.collect { p -> if (p.watchFolders != watching) { watching = p.watchFolders; library.setWatching(p.watchFolders) } }
        }
        scope.launch { settings.folders.collect { if (prefsRepo.prefs.value.watchFolders) library.setWatching(true) } }
        // Esto no depende de la pantalla: en Android sigue funcionando con la app cerrada
        // (el servicio de reproducción mantiene vivo este estado).
        scope.launch {
            var lastSec = -1; var lastId: String? = null
            player.state.collect { p ->
                if (p.positionSec == lastSec && p.current?.id == lastId) return@collect
                lastSec = p.positionSec; lastId = p.current?.id
                onProgress(p)
                if (p.positionSec % 5 == 0) saveResumePoint(p)
            }
        }
        // La última canción vuelve al mini reproductor en cuanto hay biblioteca (la guardada sirve: no espera al escaneo).
        scope.launch { library.state.collect { l -> if ((l.scannedOnce || l.fromCache) && !l.usingSamples) restoreIfNeeded(l.tracks) } }
        // Al terminar el primer escaneo, la cola restaurada con la biblioteca guardada toma los datos frescos (las letras
        // .lrc no se guardan): si la canción actual ganó letra, se vuelve a cargar.
        scope.launch {
            library.state.map { it.scannedOnce }.distinctUntilChanged().filter { it }.collect {
                val fresh = library.state.value.scanned.associateBy { it.id }
                val before = player.state.value.current
                player.state.value.queue.forEach { q -> fresh[q.id]?.takeIf { it != q }?.let(player::updateTrack) }
                val now = player.state.value.current
                if (before != null && now != null && now.lyrics.isNotEmpty() && before.lyrics.isEmpty()) { lyricsFor = null; loadLyrics(now) }
            }
        }
        // La mezcla del día: al tener la biblioteca y, con la app abierta, cuando cambia el día.
        scope.launch {
            var seen: List<Track>? = null
            library.state.collect { l ->
                if ((!l.scannedOnce && !l.fromCache) || l.usingSamples || l.tracks.isEmpty()) return@collect
                if (l.scanned !== seen) { seen = l.scanned; refreshGenres(l.scanned) }
                refreshDailyMix(l.tracks)
                if (l.scannedOnce) lookUpArtistGenres()
            }
        }
        scope.launch { prefsRepo.prefs.map { it.artistGenres }.distinctUntilChanged().collect { if (library.state.value.scannedOnce) lookUpArtistGenres() } }
        scope.launch {
            while (true) {
                kotlinx.coroutines.delay(15 * 60_000L)
                val l = library.state.value
                if (l.scannedOnce && !l.usingSamples && dailyMix?.let { dailyMixRepo.current()?.dateKey != todayKey() } != false) refreshDailyMix(l.tracks)
                if (l.scannedOnce) lookUpArtistGenres() // lo que quedó pendiente por falta de conexión
            }
        }
        // "Corregir automáticamente": sigue donde quedó al volver a abrir la app o al activarlo.
        scope.launch { prefsRepo.prefs.map { it.autoFix }.distinctUntilChanged().collectLatest { on -> if (on) runAutoFix() } }
        // El modo aleatorio se recuerda (notificación, widgets y app lo comparten).
        scope.launch {
            var last: Boolean? = null
            player.state.collect { p -> if (p.shuffle != last) { if (last != null) platform.store.put(KEY_SHUFFLE, if (p.shuffle) "1" else "0"); last = p.shuffle } }
        }
        // "Repetir esta canción" también.
        scope.launch {
            player.state.map { it.repeatOne }.distinctUntilChanged().drop(1).collect { platform.store.put(KEY_REPEAT, if (it) "1" else "0") }
        }
        // La letra se busca al empezar cada canción (archivo .lrc, letras guardadas o LRCLIB), también con la
        // app cerrada (widgets, notificación): así queda guardada para la próxima vez.
        scope.launch {
            var last: String? = null
            player.state.collect { p -> if (p.current?.id != last) { last = p.current?.id; loadLyrics(p.current) } }
        }
        // Última canción (para mostrarla aunque la app esté cerrada, p. ej. en los widgets).
        scope.launch {
            var last: String? = null
            player.state.collect { p -> val t = p.current ?: return@collect; if (t.id != last) { last = t.id; saveLastTrack(t) } }
        }
    }

    private fun saveLastTrack(t: Track) {
        platform.store.put(KEY_LAST, listOf(t.id, t.title, t.artist, t.album, t.durationSec.toString(), t.coverUri.orEmpty(), t.mediaType.name, t.filePath.orEmpty()).joinToString("\u001F"))
    }

    /** Última canción que sonó (aunque la biblioteca aún no esté cargada), o `null` si nunca sonó nada. */
    fun lastTrack(): Track? {
        val f = platform.store.get(KEY_LAST)?.split('\u001F') ?: return null
        if (f.size < 8) return null
        return Track(f[0], f[1], f[2], f[3], f[4].toIntOrNull() ?: 0, runCatching { MediaType.valueOf(f[6]) }.getOrDefault(MediaType.AUDIO),
            coverUri = f[5].ifEmpty { null }, filePath = f[7].ifEmpty { null })
    }

    companion object {
        const val KEY_SHUFFLE = "aleatorio"
        const val KEY_REPEAT = "repetir_una"
        const val KEY_LAST = "ultima_cancion"
        const val KEY_RESUME = "resume"
        /** Orden original de la cola guardada, si estaba en aleatorio. */
        const val KEY_RESUME_ORDER = "resume_orden"
        private const val KEY_SEARCHES = "busquedas_recientes"
        const val DAILY_MIX_ID = "mix-today"
        /** Canciones de la mezcla que deben sonar antes de preguntar si gustó. */
        const val DAILY_MIX_ASK_AFTER = 3
    }

    // --- Estadísticas y "recordar dónde quedé" ---

    private var countedFor: String? = null

    /** Cuenta una reproducción cuando la pista lleva 30 s (o la mitad, si es corta). */
    fun onProgress(p: app.aurora.player.PlaybackState) {
        val t = p.current ?: return
        val threshold = minOf(30, maxOf(5, (p.durationSec.takeIf { it > 0 } ?: t.durationSec) / 2))
        if (countedFor != t.id && p.isPlaying && p.positionSec >= threshold) {
            countedFor = t.id
            stats.record(t.id, kotlin.time.Clock.System.now().toEpochMilliseconds())
            statsVersion++
            onDailyMixPlay(t.id)
        }
        if (p.positionSec < 2) countedFor = countedFor.takeIf { it == t.id && p.positionSec > 0 }
    }

    // --- Géneros ---

    private suspend fun refreshGenres(tracks: List<Track>) {
        val r = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            app.aurora.domain.resolveGenres(tracks, { edits.get(it)?.genre != null }, artistGenres::saved)
        }
        unknownArtists = r.unknownArtists
        genres = r.genres
    }

    /**
     * Pregunta en segundo plano el género de los artistas que no lo traen claro (una petición por segundo, una vez por
     * artista). Al terminar se rehacen las mezclas. Sin conexión, se vuelve a intentar más tarde.
     */
    private fun lookUpArtistGenres() {
        fun now() = kotlin.time.Clock.System.now().toEpochMilliseconds()
        if (!prefsRepo.prefs.value.artistGenres) { genreJob?.cancel(); return }
        if (genreJob?.isActive == true || unknownArtists.isEmpty() || unknownArtists === genresAskedFor || library.state.value.usingSamples || now() < genreRetryAtMs) return
        genreJob = scope.launch {
            val inLibrary = library.state.value.scanned.mapTo(HashSet()) { it.artist }
            val artists = unknownArtists
            var asked = 0
            var done = true
            search@ for (artist in artists) for (name in artistGenres.pending(artist, inLibrary)) {
                if (!artistGenres.fetch(name)) { genreRetryAtMs = now() + 10 * 60_000L; done = false; break@search }
                asked++
                if (artistGenres.saved(name) != null) break
            }
            if (done) genresAskedFor = artists
            if (asked == 0) return@launch
            refreshGenres(library.state.value.scanned)
            dailyMixRepo.renewIfUntouched()
            refreshDailyMix(library.state.value.tracks)
        }
    }

    // --- Mezcla del día ---

    private fun todayKey(): String =
        kotlin.time.Clock.System.now().toLocalDateTime(kotlinx.datetime.TimeZone.currentSystemDefault()).date.toString()

    /** Crea (o recupera) la mezcla de hoy y la deja lista para la interfaz. */
    private suspend fun refreshDailyMix(tracks: List<Track>) {
        val key = todayKey()
        val likedNow = liked.toSet()
        val saved = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            dailyMixRepo.ensure(key) { previous ->
                app.aurora.domain.DailyMix.build(
                    tracks, { id -> stats.get(id).let { app.aurora.domain.PlayHistory(it.count, it.lastMs) } }, likedNow,
                    kotlin.time.Clock.System.now().toEpochMilliseconds(), key, previous, genres,
                ).map { it.id }
            }
        }
        val byId = tracks.associateBy { it.id }
        val mixTracks = saved.trackIds.mapNotNull { byId[it] }
        if (mixTracks.isEmpty()) { dailyMix = null; return }
        val name = app.aurora.domain.DailyMix.name(mixTracks, genres)
        dailyMix = DailyMixView(
            Playlist(DAILY_MIX_ID, name, mixTracks.map { it.id }, listOf(0xFFFF8A3D, 0xFFFF3D8B, 0xFF7A5CFF), "Tu mezcla de hoy · ${mixTracks.size} canciones"),
            saved.answer,
        )
    }

    /** Sonó una canción de la mezcla: a la tercera se pregunta si gustó. */
    private fun onDailyMixPlay(trackId: String) {
        val mix = dailyMix ?: return
        if (mix.answer != app.aurora.data.MixAnswer.PENDING || trackId !in mix.playlist.trackIds) return
        if (dailyMixRepo.recordPlay(trackId) == DAILY_MIX_ASK_AFTER && dialog == null) dialog = AppDialog.DailyMixFeedback
    }

    /** "Sí": se guarda como lista propia. "No": se marca, y mañana se crea otra. */
    fun answerDailyMix(yes: Boolean) {
        val mix = dailyMix ?: return
        dailyMixRepo.answer(yes)
        dailyMix = mix.copy(answer = if (yes) app.aurora.data.MixAnswer.YES else app.aurora.data.MixAnswer.NO)
        if (yes) {
            val tracks = mix.playlist.resolve(library.state.value.tracks.associateBy { it.id })
            val name = mix.playlist.name.let { n ->
                if (userPlaylists.none { it.name.equals(n, ignoreCase = true) }) n
                else n + " · " + kotlin.time.Clock.System.now().toLocalDateTime(kotlinx.datetime.TimeZone.currentSystemDefault()).date.let {
                    "${it.day} ${listOf("ene", "feb", "mar", "abr", "may", "jun", "jul", "ago", "sep", "oct", "nov", "dic")[it.month.ordinal]}"
                }
            }
            createPlaylist(name, tracks)
        } else show("Mañana tendrás una mezcla nueva")
    }

    fun saveResumePoint(p: app.aurora.player.PlaybackState) {
        if (!prefsRepo.prefs.value.resume || p.current?.filePath == null) return
        platform.store.put(KEY_RESUME, (listOf(p.index.toString(), p.positionSec.toString()) + p.queue.map { it.id }).joinToString("\n"))
        val order = p.unshuffled.joinToString("\n") { it.id }.ifEmpty { null }
        if (order != platform.store.get(KEY_RESUME_ORDER)) platform.store.put(KEY_RESUME_ORDER, order)
    }

    private var restored = false

    /** La cola guardada todavía va a volver (falta que cargue la biblioteca): los widgets la esperan. */
    val resumePending: Boolean get() = !restored && prefsRepo.prefs.value.resume && platform.store.get(KEY_RESUME) != null

    /** Al terminar el primer escaneo, retoma la cola y el segundo donde se quedó (en pausa). */
    fun restoreIfNeeded(tracks: List<Track>) {
        if (restored || player.state.value.current != null || tracks.isEmpty()) return
        restored = true
        if (!prefsRepo.prefs.value.resume) return
        val lines = platform.store.get(KEY_RESUME)?.split('\n') ?: return
        val index = lines.getOrNull(0)?.toIntOrNull() ?: return
        val pos = lines.getOrNull(1)?.toIntOrNull() ?: 0
        val byId = tracks.associateBy { it.id }
        val ids = lines.drop(2)
        val queue = ids.mapNotNull { byId[it] }
        val cur = ids.getOrNull(index)?.let { byId[it] } ?: return
        val order = platform.store.get(KEY_RESUME_ORDER)?.split('\n').orEmpty().mapNotNull { byId[it] }
        player.restore(queue, queue.indexOf(cur), pos, order)
        source = "Donde lo dejaste"
        playingPlaylistId = null
    }

    // --- Temporizador de apagado ---

    /** [minutes] > 0: pausa en ese tiempo; -1: al terminar la canción; 0: cancelar. */
    fun setSleep(minutes: Int) {
        sleepJob?.cancel()
        player.pauseAtTrackEnd(null)
        sleep = null
        if (minutes == 0) { show("Temporizador cancelado"); return }
        if (minutes < 0) {
            sleep = SleepTimer(null, true, "Al terminar la canción")
            player.pauseAtTrackEnd { paused -> sleep = null; if (paused) show("Pausado: terminó la canción") }
            show("Se pausará al terminar la canción")
            return
        }
        val at = kotlin.time.Clock.System.now().toEpochMilliseconds() + minutes * 60_000L
        sleep = SleepTimer(at, false, if (minutes >= 60) "${minutes / 60} h" else "$minutes min")
        sleepJob = scope.launch {
            kotlinx.coroutines.delay(minutes * 60_000L)
            player.pauseIfPlaying(); sleep = null; show("Pausado por el temporizador")
        }
        show("Se pausará en ${sleep!!.label}")
    }

    // --- Desfase de la letra ---

    fun adjustLyricsOffset(track: Track?, deltaMs: Long) {
        val t = track ?: return
        lyricsOffsetMs = (lyricsOffsetMs + deltaMs).coerceIn(-10_000, 10_000)
        offsets.set(t.id, lyricsOffsetMs)
    }

    // --- Búsquedas recientes ---

    /** Las últimas búsquedas, la más nueva primero. Solo se guardan en este equipo. */
    var recentSearches by mutableStateOf(platform.store.get(KEY_SEARCHES)?.lines()?.filter { it.isNotBlank() }.orEmpty())
        private set

    fun rememberSearch(query: String) {
        val q = query.trim().replace('\n', ' ')
        if (q.length < 2) return
        saveSearches((listOf(q) + recentSearches.filterNot { it.equals(q, ignoreCase = true) }).take(6))
    }

    /** Olvida una búsqueda, o todas con `null`. */
    fun forgetSearch(query: String?) = saveSearches(if (query == null) emptyList() else recentSearches - query)

    private fun saveSearches(list: List<String>) {
        recentSearches = list
        platform.store.put(KEY_SEARCHES, list.joinToString("\n").ifEmpty { null })
    }

    // --- Editar datos ---

    /** Un archivo no se escribe dos veces a la vez (los datos y, un momento después, el tempo). */
    private val tagLock = kotlinx.coroutines.sync.Mutex()

    private suspend fun writeTags(t: Track, e: app.aurora.domain.TrackEdit): Boolean {
        tagLock.lock()
        return try { platform.media.writeTags(t, e) } finally { tagLock.unlock() }
    }

    /** Busca el tempo de la canción ya corregida y lo guarda con sus datos. */
    private suspend fun findTempo(t: Track, writeToFile: Boolean) {
        val family = (app.aurora.domain.GenreCatalog.specific(t.genre).firstOrNull() ?: genres[t.id])?.family
        val bpm = tempos.find(t.title, t.artist, t.durationSec, family) ?: return
        val e = app.aurora.domain.TrackEdit(bpm = bpm)
        edits.set(t.id, e.mergedOnto(edits.get(t.id)))
        library.applyEdit(t.id, e)
        val now = player.state.value.queue.firstOrNull { it.id == t.id }
        if (now != null) player.updateTrack(e.applyTo(now))
        statsVersion++
        if (writeToFile) writeTags(t, e)
        show("Tempo encontrado: $bpm BPM")
    }

    fun editTrack(track: Track, e: app.aurora.domain.TrackEdit, writeToFile: Boolean) {
        // Se suma a lo corregido antes (si no, al volver a escanear se perdía lo anterior).
        edits.set(track.id, e.mergedOnto(edits.get(track.id)))
        autoFix.mark(track.id, app.aurora.data.AutoFixStatus.MANUAL)
        library.applyEdit(track.id, e)
        player.updateTrack(e.applyTo(track))
        statsVersion++
        scope.launch {
            val ok = writeToFile && writeTags(track, e)
            show(if (writeToFile) (if (ok) "Datos guardados en la app y en el archivo" else "Guardado en la app (no se pudo escribir el archivo)") else "Datos guardados")
            loadLyrics(e.applyTo(track), force = true)
        }
    }

    /**
     * Aplica un resultado de MusicBrainz: título, artista, álbum, año y género (y vuelve a buscar la letra).
     * Después busca su tempo. Con [withCover], descarga además la portada del disco (Cover Art Archive) y la guarda para esta canción.
     */
    fun applyMetadata(track: Track, c: app.aurora.data.MetadataCandidate, writeToFile: Boolean, withCover: Boolean) {
        fun ch(new: String?, old: String?) = new?.trim()?.takeIf { it.isNotEmpty() && it != old }
        val edit = app.aurora.domain.TrackEdit(
            title = ch(c.title, track.title), artist = ch(c.artist, track.artist), album = ch(c.album, track.album),
            year = c.year?.takeIf { it != track.year }, genre = ch(c.genre, track.genre),
        )
        if (!withCover || c.releaseId == null) {
            editTrack(track, edit, writeToFile)
            scope.launch { findTempo(edit.applyTo(track), writeToFile) }
            return
        }
        scope.launch {
            val bytes = metadata.cover(c.releaseId)
            val saved = bytes != null && platform.files.write(coverKey(track.id), bytes)
            editTrack(track, edit.copy(customCover = saved), writeToFile)
            if (saved) covers.invalidate(track.id) else show("Datos guardados (no se pudo descargar la portada)")
            findTempo(edit.applyTo(track), writeToFile)
        }
    }

    /** Miniatura de la portada de un disco para los resultados de "Corregir datos" (`null` = no tiene). */
    suspend fun coverThumbnail(releaseId: String): androidx.compose.ui.graphics.ImageBitmap? =
        metadata.cover(releaseId, small = true)?.let { decodeImage(it) }

    private fun coverKey(trackId: String) = "portada_" + trackId.hashCode().toUInt().toString(16) + "_" + trackId.length

    private suspend fun customCover(trackId: String): androidx.compose.ui.graphics.ImageBitmap? =
        if (edits.get(trackId)?.customCover == true) platform.files.read(coverKey(trackId))?.let { decodeImage(it) } else null

    private suspend fun decodeImage(bytes: ByteArray): androidx.compose.ui.graphics.ImageBitmap? =
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { runCatching { bytes.decodeToImageBitmap() }.getOrNull() }

    /** Canciones con datos dudosos ("00000.mp3", sin artista…), candidatas a "Corregir datos". */
    fun tracksNeedingFix(): List<Track> = library.state.value.tracks.filter {
        it.mediaType == MediaType.AUDIO && it.filePath != null &&
            (it.needsCorrection() || it.artistFromName && autoFix.status(it.id) == app.aurora.data.AutoFixStatus.REVIEW)
    }

    // --- Corrección automática ---

    /** Canciones que Aurora corrigió sola (se pueden deshacer). */
    fun autoFixedTracks(): List<Track> = library.state.value.scanned.filter {
        it.mediaType == MediaType.AUDIO && autoFix.status(it.id) == app.aurora.data.AutoFixStatus.FIXED
    }

    /** Canciones que la corrección automática todavía no ha mirado. */
    fun autoFixPending(): Int = library.state.value.scanned.count(::awaitsAutoFix)

    /** Con un título o artista puesto a mano no se toca: manda lo del usuario. */
    private fun awaitsAutoFix(t: Track) = t.isAutoFixCandidate() && autoFix.status(t.id) == null &&
        edits.get(t.id).let { it?.title == null && it?.artist == null }

    private suspend fun runAutoFix() = autoFix.run(
        // Al azar: si todas las copias de Aurora preguntaran a la vez, MusicBrainz las bloquearía.
        firstDelayMs = kotlin.random.Random.nextLong(5_000, 60_000),
        next = {
            library.state.filter { it.scannedOnce }.map { it.scanned }.distinctUntilChanged()
                .mapNotNull { list -> list.firstOrNull(::awaitsAutoFix) }.first()
        },
        apply = ::applyAutoFix,
        review = { autoFix.mark(it.id, app.aurora.data.AutoFixStatus.REVIEW); statsVersion++ },
    )

    /** Aplica una coincidencia segura, sin avisos ni tocar la letra que suena. Nunca escribe en el archivo. */
    private suspend fun applyAutoFix(track: Track, c: app.aurora.data.MetadataCandidate) {
        // La portada del disco solo si la canción no tiene una.
        val cover = c.releaseId?.takeIf { covers.get(track) == null }?.let { metadata.cover(it) }
        // Mientras se buscaba, el usuario pudo corregirla o borrarla.
        val now = library.state.value.scanned.firstOrNull { it.id == track.id }?.takeIf(::awaitsAutoFix) ?: return
        val old = edits.get(now.id)
        val found = app.aurora.domain.TrackEdit(
            title = c.title, artist = c.artist, album = c.album, year = c.year, genre = c.genre,
            customCover = cover != null && platform.files.write(coverKey(now.id), cover),
        )
        autoFix.markFixed(now, edits.saved(now.id))
        // Lo que ya había cambiado el usuario (álbum, género…) se conserva.
        val edit = old?.mergedOnto(found) ?: found
        edits.set(now.id, edit)
        changeQuietly(now.id, edit::applyTo)
        if (found.customCover) covers.invalidate(now.id)
        // Si está sonando sin letra (p. ej. "Falta el artista"), ahora sí se puede buscar. La que ya se ve no cambia.
        val playing = player.state.value.current
        if (playing?.id == now.id && lyrics is app.aurora.data.LyricsState.NotFound) { lyricsFor = null; loadLyrics(playing) }
    }

    /** Deja la canción como estaba antes de corregirse sola, y no la vuelve a tocar. */
    fun undoAutoFix(track: Track) {
        val undo = autoFix.undoOf(track.id) ?: return
        val added = edits.get(track.id)?.customCover == true
        edits.restore(track.id, undo.oldEdit)
        autoFix.mark(track.id, app.aurora.data.AutoFixStatus.UNDONE)
        changeQuietly(track.id, undo.restore)
        if (added && edits.get(track.id)?.customCover != true) {
            platform.files.delete(coverKey(track.id))
            scope.launch { covers.invalidate(track.id) }
        }
    }

    private fun changeQuietly(id: String, change: (Track) -> Track) {
        library.updateTrack(id, change)
        player.state.value.queue.firstOrNull { it.id == id }?.let { player.updateTrack(change(it)) }
        statsVersion++
    }

    fun show(message: String, actionLabel: String? = null, action: (() -> Unit)? = null) {
        toast = message
        toastActionLabel = actionLabel
        toastAction = action
    }

    fun play(queue: List<Track>, index: Int, from: String = source, playlist: Playlist? = null) {
        val track = queue.getOrNull(index) ?: return
        if (track.mediaType == MediaType.VIDEO && !canPlayVideo) {
            show(if (platform.isDesktop) "Para ver videos instala VLC" else "El video en ${platform.name} llega en la próxima fase")
            return
        }
        source = from
        playingPlaylistId = playlist?.id
        player.play(queue, index)
        if (track.mediaType == MediaType.VIDEO) {
            videoRequests++
            if (playlist != null) fullscreenRequests++
        }
    }

    /**
     * Quita el mini reproductor (de audio o de video), solo si está en pausa. La reproducción se cierra de verdad: no
     * reaparece al volver a la app. "Deshacer" la deja como estaba.
     * Devuelve `false` si no se pudo (empezó a sonar mientras se deslizaba): la tarjeta vuelve a su sitio.
     */
    fun dismissMiniPlayers(): Boolean {
        val closed = player.state.value
        val track = closed.current ?: return false
        if (closed.isPlaying) return false
        val from = source
        // Con un video no se recupera la lista: volvería a abrirse solo a pantalla completa.
        val playlistId = playingPlaylistId.takeIf { track.mediaType == MediaType.AUDIO }
        player.close()
        restored = true
        platform.store.put(KEY_RESUME, null)
        pipClosedFor = null
        playingPlaylistId = null
        show("Reproductor cerrado", "Deshacer") {
            // Si mientras tanto empezó otra cosa, no se interrumpe.
            if (player.state.value.current == null) {
                source = from
                playingPlaylistId = playlistId
                player.restore(closed.queue, closed.index, closed.positionSec, closed.unshuffled)
                saveResumePoint(player.state.value)
            }
        }
        return true
    }

    /** × del mini video: si suena, el sonido sigue en el mini reproductor de audio; en pausa, se cierra todo. */
    fun closePip() {
        if (!dismissMiniPlayers()) pipClosedFor = player.state.value.current?.id
    }

    /** Busca la letra de la pista actual. [force] vuelve a preguntar a LRCLIB aunque antes no estuviera. */
    fun loadLyrics(track: Track?, force: Boolean = false) {
        if (track == null) { lyrics = app.aurora.data.LyricsState.None; lyricsFor = null; return }
        lyricsOffsetMs = offsets.get(track.id)
        if (!force && lyricsFor == track.id && lyrics !is app.aurora.data.LyricsState.Loading) return
        lyricsFor = track.id
        lyrics = app.aurora.data.LyricsState.Loading
        scope.launch {
            val result = lyricsRepo.load(track, force)
            if (lyricsFor == track.id) lyrics = result
            autoSaveLrc(track, result)
        }
    }

    private var warnedNoWrite = false

    /**
     * Letra sincronizada recién descargada de LRCLIB → archivo .lrc junto a la canción (si está activado en
     * Ajustes › Letras). Si Android no deja escribir en la carpeta, se avisa una sola vez.
     */
    private suspend fun autoSaveLrc(track: Track, result: app.aurora.data.LyricsState) {
        val found = result as? app.aurora.data.LyricsState.Found ?: return
        val lrc = found.lrc ?: return
        if (found.source != app.aurora.data.LyricsSource.LRCLIB || track.lyrics.isNotEmpty() || track.filePath == null) return
        if (!prefsRepo.prefs.value.autoSaveLrc) return
        if (platform.media.saveLyricsFile(track, lrc)) return
        if (!warnedNoWrite && !platform.isDesktop) {
            warnedNoWrite = true
            show("Para guardar las letras como .lrc, da permiso en Ajustes › Letras")
        }
    }

    /** Vuelve a pedir la carpeta con permiso de escritura (las elegidas antes solo tenían lectura). */
    fun grantLyricsWrite() {
        scope.launch {
            platform.media.pickFolder() ?: return@launch
            show(if (platform.media.foldersWithoutWrite(settings.folders.value).isEmpty()) "Listo: las letras se guardarán como .lrc" else "Falta dar permiso a otras carpetas")
        }
    }

    /** Guarda la letra sincronizada como .lrc junto a la canción. */
    fun saveLyricsFile(track: Track) {
        val lrc = (lyrics as? app.aurora.data.LyricsState.Found)?.lrc ?: return show("No hay letra sincronizada para guardar")
        scope.launch { show(if (platform.media.saveLyricsFile(track, lrc)) "Letra guardada junto a la canción (.lrc)" else "No se pudo guardar el archivo .lrc") }
    }

    fun playNext(track: Track) { player.enqueue(track, next = true); show("Sonará a continuación: ${track.title}") }
    fun addToQueue(track: Track) { player.enqueue(track, next = false); show("Añadida a la cola") }
    fun revealInFolder(track: Track) {
        scope.launch { if (!platform.media.revealInFolder(track)) show("No se pudo abrir la carpeta") }
    }

    /** Borra el archivo y lo quita de la biblioteca, las listas y la cola. */
    fun deleteTrack(track: Track) {
        val playback = player.state.value
        if (playback.current?.id == track.id) {
            if (playback.queue.size > 1) player.next() else player.close()
        }
        scope.launch {
            if (!platform.media.deleteFile(track)) {
                val noWrite = platform.media.foldersWithoutWrite(settings.folders.value + settings.videoFolders.value)
                show(if (noWrite.isNotEmpty()) "Falta permiso de escritura en esa carpeta" else "No se pudo eliminar el archivo")
                return@launch
            }
            library.removeTrack(track.id)
            lists.playlists.value.filter { track.id in it.trackIds }.forEach { lists.remove(it.id, track.id) }
            if (track.id in lists.liked.value) lists.toggleLike(track.id)
            userPlaylists = lists.playlists.value
            liked = lists.liked.value
            // De atrás hacia adelante: la canción puede estar varias veces en la cola.
            player.state.value.let { s -> s.queue.indices.reversed().filter { it != s.index && s.queue[it].id == track.id } }.forEach(player::removeFromQueue)
            show("Eliminada: ${track.title}")
        }
    }

    fun setFullscreen(on: Boolean) {
        videoFullscreen = on
        onWindowFullscreen(on)
    }

    // --- Me gusta y listas ---

    fun toggleLike(track: Track?) {
        val id = track?.id ?: return
        val now = lists.toggleLike(id)
        liked = lists.liked.value
        show(if (now) "Añadida a Me gusta" else "Quitada de Me gusta")
    }

    /** Listas del usuario primero, luego las automáticas (o las de ejemplo). */
    fun playlists(tracks: List<Track>, usingSamples: Boolean): List<Playlist> =
        userPlaylists + listOfNotNull(dailyMix?.takeIf { it.answer != app.aurora.data.MixAnswer.YES }?.playlist) +
            if (usingSamples) SampleData.playlists else autoMixes(tracks, liked, genres)

    fun tracksOf(playlist: Playlist, tracks: List<Track>): List<Track> {
        val live = if (playlist.isUser) lists.get(playlist.id) ?: playlist else playlist
        return live.resolve(tracks.associateBy { it.id })
    }

    /** La versión más reciente de una lista (tras renombrar o editar). */
    fun latest(playlist: Playlist): Playlist? = if (playlist.isUser) lists.get(playlist.id) else playlist

    fun createPlaylist(name: String, tracks: List<Track> = emptyList()): Playlist {
        val p = lists.create(name, tracks)
        userPlaylists = lists.playlists.value
        show(if (tracks.isEmpty()) "Lista \"${p.name}\" creada" else "Guardada en ${p.name}")
        return p
    }

    fun addToPlaylist(playlist: Playlist, tracks: List<Track>) {
        val n = lists.add(playlist.id, tracks)
        userPlaylists = lists.playlists.value
        show(
            when {
                n == 0 -> "Ya estaba en ${playlist.name}"
                n == 1 -> "Guardada en ${playlist.name}"
                else -> "$n canciones guardadas en ${playlist.name}"
            },
        )
    }

    /**
     * Deja [playlist] con lo marcado en el selector: añade lo nuevo al final y quita lo que se desmarcó.
     * El orden de lo que ya estaba no cambia.
     */
    fun syncPlaylist(playlist: Playlist, selected: List<Track>) {
        val keep = selected.map { it.id }.toSet()
        // Lo que no está en la biblioteca no se ve en el selector: se deja como está (puede volver a aparecer).
        val known = library.state.value.tracks.mapTo(HashSet()) { it.id }
        val removed = playlist.trackIds.filter { it !in keep && it in known }
        removed.forEach { lists.remove(playlist.id, it) }
        val added = lists.add(playlist.id, selected.filter { it.id !in playlist.trackIds })
        userPlaylists = lists.playlists.value
        fun n(k: Int) = if (k == 1) "1 elemento" else "$k elementos"
        show(
            when {
                added == 0 && removed.isEmpty() -> "Sin cambios en ${playlist.name}"
                removed.isEmpty() -> "${n(added)} ${if (added == 1) "añadido" else "añadidos"} a ${playlist.name}"
                added == 0 -> "${n(removed.size)} ${if (removed.size == 1) "quitado" else "quitados"} de ${playlist.name}"
                else -> "${playlist.name}: ${n(added)} más y ${n(removed.size)} menos"
            },
        )
    }

    fun removeFromPlaylist(playlist: Playlist, track: Track) {
        lists.remove(playlist.id, track.id)
        userPlaylists = lists.playlists.value
        show("Quitada de ${playlist.name}")
    }

    fun moveInPlaylist(playlist: Playlist, from: Int, to: Int) {
        lists.move(playlist.id, from, to)
        userPlaylists = lists.playlists.value
    }

    fun renamePlaylist(playlist: Playlist, name: String) {
        lists.rename(playlist.id, name)
        userPlaylists = lists.playlists.value
    }

    fun deletePlaylist(playlist: Playlist) {
        lists.delete(playlist.id)
        userPlaylists = lists.playlists.value
        show("Lista \"${playlist.name}\" borrada")
    }

    fun setVolume(v: Float) {
        player.setVolume(v)
        settings.saveVolume(v)
    }

    // --- Carpetas ---

    /** Añade una carpeta de música ([MediaType.AUDIO]) o de videos ([MediaType.VIDEO]) y la busca en segundo plano. */
    fun addFolder(path: String, type: MediaType = MediaType.AUDIO, quiet: Boolean = false) {
        val added = if (type == MediaType.VIDEO) settings.addVideoFolder(path) else settings.addFolder(path)
        if (added) {
            if (!quiet) show(if (type == MediaType.VIDEO) "Carpeta añadida: buscando videos…" else "Carpeta añadida: buscando canciones…")
            library.scanFolder(app.aurora.data.LibraryFolder(path.trim().trimEnd('/', '\\'), type))
        } else show("Esa carpeta ya está en la lista")
    }

    /** Abre el selector de carpetas del sistema (ya ubicado en [initial] si se da). */
    fun pickAndAddFolder(type: MediaType = MediaType.AUDIO, quiet: Boolean = false, initial: String? = null) {
        scope.launch {
            val path = (if (initial != null) platform.media.pickFolder(initial) else platform.media.pickFolder()) ?: return@launch
            addFolder(path, type, quiet)
        }
    }

    fun removeFolder(path: String, type: MediaType = MediaType.AUDIO) {
        if (type == MediaType.VIDEO) settings.removeVideoFolder(path) else settings.removeFolder(path)
        show("Carpeta quitada")
        library.dropFolder(app.aurora.data.LibraryFolder(path, type))
    }

    // --- Nombre y bienvenida ---

    /** La bienvenida está abierta (primera vez que se abre la app). */
    var onboarding by mutableStateOf(!settings.onboardingDone.also { done -> if (!done) settings.markOnboardingStarted() })
        private set

    /** "Empezar" del paso 4: se guarda todo. La pantalla "Todo listo" sigue abierta hasta [closeOnboarding]. */
    fun finishOnboarding() = settings.finishOnboarding()

    /** "Vamos" / "Ir a Aurora": se cierra la configuración y se va a Inicio (el escaneo sigue en segundo plano). */
    fun closeOnboarding() { onboarding = false }

    /** Ajustes › Acerca de › "Repetir configuración inicial" (solo en depuración). */
    fun restartOnboarding() {
        settings.restartOnboarding()
        onboarding = true
    }
}
