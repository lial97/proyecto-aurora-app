package app.aurora.player

import app.aurora.domain.hasKnownArtist

import app.aurora.domain.Track
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Reproductor con cola. Las pistas con archivo suenan con el [engine] de la plataforma;
 * las pistas sin archivo (catálogo de ejemplo) o sin motor disponible avanzan con un reloj simulado.
 */
class DefaultPlayerController(
    private val scope: CoroutineScope,
    private val engine: MediaEngine?,
    initialVolume: Float = 0.8f,
) : PlayerController {
    private val _state = MutableStateFlow(PlaybackState(volume = initialVolume))
    override val state: StateFlow<PlaybackState> = _state
    private var ticker: Job? = null
    private var fadeSec = 0
    private var gapless = true
    private var repeatQueue = false
    @kotlin.concurrent.Volatile private var advancedEarly = false
    /**
     * Sube con cada pista que empieza. Los avisos de "terminó" llegan en otro hilo y se procesan después: si para
     * entonces ya empezó otra pista, son de la anterior y se ignoran. Antes, el adelanto de ~0,3 s y el aviso
     * normal de fin podían pasar los dos: el segundo saltaba otra vez (o detenía la cola si era la última).
     */
    @kotlin.concurrent.Volatile private var generation = 0
    private var fadeFactor = 1f
    /** La cola terminó y el motor se quedó sin canción: para volver a sonar hay que cargarla otra vez. */
    private var finished = false
    /** Archivos seguidos que no se pudieron reproducir (vuelve a 0 cuando algo suena). */
    @kotlin.concurrent.Volatile private var failures = 0
    private var onSleep: ((Boolean) -> Unit)? = null
    /** Tras un salto, el motor puede avisar todavía la posición vieja: se ignora hasta llegar cerca del destino. */
    @kotlin.concurrent.Volatile private var seekTargetMs = -1L
    private var seekMark = kotlin.time.TimeSource.Monotonic.markNow()

    init {
        engine?.setVolume(initialVolume)
        engine?.onPosition = onPosition@{ ms ->
            // Se publica cada ~250 ms (VLC avisa más seguido): suficiente para el karaoke, que interpola.
            if (seekTargetMs >= 0) {
                if (kotlin.math.abs(ms - seekTargetMs) > 1500 && seekMark.elapsedNow().inWholeMilliseconds < 2000) return@onPosition
                seekTargetMs = -1L
            }
            if (ms > 500) failures = 0
            val last = _state.value.positionMs
            if (ms < last || ms - last >= 250) _state.update { it.copy(positionSec = (ms / 1000).toInt(), positionMs = ms) }
            applyFade(ms)
            // Sin pausas: se pasa a la siguiente ~0,3 s antes del final, para no oír el corte de VLC al cambiar.
            val durMs = _state.value.durationSec * 1000L
            if (gapless && fadeSec == 0 && durMs > 5000 && ms >= durMs - 300 && !advancedEarly) {
                advancedEarly = true
                val g = generation
                scope.launch { if (g == generation) onTrackEnded() }
            }
        }
        engine?.onDuration = { ms -> _state.update { it.copy(durationSec = (ms / 1000).toInt()) } }
        // Los avisos del motor llegan desde otro hilo: se procesan en el scope de la app.
        engine?.onEnded = {
            val g = generation
            scope.launch { if (!advancedEarly && g == generation) onTrackEnded() }
        }
        engine?.onError = { msg ->
            val g = generation
            scope.launch { if (g == generation) onTrackFailed(msg) }
        }
        engine?.onNotice = { msg -> _state.update { it.copy(videoProblem = msg) } }
        engine?.setOnPlayingChanged { playing ->
            if (_state.value.current != null && _state.value.isPlaying != playing) _state.update { it.copy(isPlaying = playing) }
        }
    }

    private fun usesEngine(t: Track?) = t?.filePath != null && engine?.available == true

    override fun play(queue: List<Track>, startIndex: Int) {
        failures = 0
        _state.update {
            when {
                // Otra canción de la misma cola: el orden (también el aleatorio) no cambia.
                queue == it.queue -> it.copy(index = startIndex, error = null)
                it.shuffle && startIndex in queue.indices ->
                    it.copy(queue = QueueRules.shuffledFrom(queue, startIndex), index = 0, unshuffled = queue, error = null)
                else -> it.copy(queue = queue, index = startIndex, unshuffled = emptyList(), error = null)
            }
        }
        startCurrent(play = true)
    }

    /** Un archivo que no se puede reproducir no detiene la música: se avisa y se pasa al siguiente. */
    private fun onTrackFailed(message: String) {
        val s = _state.value
        val failed = s.current ?: return
        failures++
        // Con un tope: si falla todo (p. ej. se quitó la tarjeta de memoria) no se recorre la cola entera.
        val skip = s.isPlaying && s.queue.size > 1 && (!isLast(s) || repeatQueue) && failures < minOf(s.queue.size, MAX_FAILURES)
        if (!skip) { _state.update { it.copy(error = message, isPlaying = false) }; return }
        moveToNext()
        startCurrent(play = true)
        _state.update { it.copy(error = "No se pudo reproducir «${failed.title}»") }
    }

    private fun startCurrent(play: Boolean, startSec: Int = 0) {
        val t = _state.value.current ?: return
        generation++
        advancedEarly = false
        finished = false
        fadeFactor = if (fadeSec > 0) 0f else 1f
        if (fadeSec > 0) engine?.setVolume(0f) else engine?.setVolume(_state.value.volume)
        val real = usesEngine(t)
        val speed = if (t.mediaType == app.aurora.domain.MediaType.VIDEO) _state.value.speed else 1f
        _state.update {
            it.copy(speed = speed, positionSec = startSec, positionMs = startSec * 1000L, durationSec = t.durationSec, isPlaying = play, realAudio = real, error = null, videoEnabled = true)
        }
        ticker?.cancel()
        if (real) {
            engine?.setSpeed(speed)
            // Hasta que el motor llegue a la pista nueva puede avisar todavía la posición de la anterior: se ignora
            // igual que tras un salto (con una canción larga antes de un video corto, parecía que el video ya había
            // terminado y la cola se detenía).
            seekTargetMs = startSec * 1000L
            seekMark = kotlin.time.TimeSource.Monotonic.markNow()
            engine!!.load(t.filePath!!, play, startSec * 1000L, metaOf(t))
        } else {
            engine?.setSpeed(1f)
            engine?.stop()
            if (play) startTicker()
        }
    }

    override fun togglePlay() {
        val s = _state.value
        if (s.current == null) return
        val playing = !s.isPlaying
        if (playing && finished) { startCurrent(play = true, startSec = s.positionSec); return }
        _state.update { it.copy(isPlaying = playing) }
        if (s.realAudio) {
            if (playing) engine?.play() else engine?.pause()
        } else {
            if (playing) startTicker() else ticker?.cancel()
        }
    }

    override fun next() {
        if (_state.value.queue.isEmpty()) return
        moveToNext()
        startCurrent(play = true)
    }

    private fun isLast(s: PlaybackState) = s.index >= s.queue.lastIndex

    /** La siguiente de la cola. Después de la última vuelve a empezar; en aleatorio, con un orden nuevo. */
    private fun moveToNext() = _state.update {
        if (it.shuffle && isLast(it) && it.index >= 0) it.copy(queue = QueueRules.newRound(it.queue, it.index), index = 0)
        else it.copy(index = QueueRules.nextIndex(it.index, it.queue.size))
    }

    /** Al terminar la última pista: se detiene, o vuelve a empezar si "Al terminar la cola" = Repetir. */
    private fun advanceAtEnd(play: Boolean) {
        if (isLast(_state.value) && !repeatQueue) {
            finished = true
            ticker?.cancel()
            engine?.stop()
            _state.update { it.copy(isPlaying = false, positionSec = 0, positionMs = 0) }
            return
        }
        moveToNext()
        startCurrent(play)
    }

    /** Fundido: sube el volumen al empezar y lo baja en los últimos [fadeSec] segundos. */
    private fun applyFade(ms: Long) {
        if (fadeSec <= 0) return
        val durMs = _state.value.durationSec * 1000L
        val f = fadeSec * 1000f
        val inF = (ms / f).coerceIn(0f, 1f)
        val outF = if (durMs > f * 2) ((durMs - ms) / f).coerceIn(0f, 1f) else 1f
        val target = minOf(inF, outF)
        if (kotlin.math.abs(target - fadeFactor) >= .04f || target == 0f || target == 1f && fadeFactor != 1f) {
            fadeFactor = target
            engine?.setVolume(_state.value.volume * target)
        }
    }

    override fun moveInQueue(from: Int, to: Int) {
        val s = _state.value
        if (from !in s.queue.indices || to !in s.queue.indices || from == to) return
        val q = s.queue.toMutableList()
        q.add(to, q.removeAt(from))
        // La pista actual sigue siendo la misma aunque cambie de posición.
        val cur = s.index
        val newIndex = when {
            from == cur -> to
            from < cur && to >= cur -> cur - 1
            from > cur && to <= cur -> cur + 1
            else -> cur
        }
        _state.update { it.copy(queue = q, index = newIndex) }
    }

    override fun removeFromQueue(index: Int) {
        val s = _state.value
        if (index !in s.queue.indices || index == s.index) return
        val q = s.queue.toMutableList().also { it.removeAt(index) }
        val original = s.unshuffled.toMutableList()
        original.indexOfFirst { it.id == s.queue[index].id }.takeIf { it >= 0 }?.let(original::removeAt)
        _state.update { it.copy(queue = q, index = if (index < s.index) s.index - 1 else s.index, unshuffled = original) }
    }

    override fun clearUpcoming() {
        val s = _state.value
        if (s.index < 0) return
        val kept = s.queue.take(s.index + 1)
        val ids = kept.mapTo(HashSet()) { it.id }
        _state.update { it.copy(queue = kept, unshuffled = s.unshuffled.filter { t -> t.id in ids }) }
    }

    override fun close() {
        // Los avisos de "terminó" que estén en camino son de la pista que se cierra.
        generation++
        advancedEarly = false
        finished = false
        onSleep.also { onSleep = null }?.invoke(false)
        seekTargetMs = -1L
        ticker?.cancel()
        _state.update {
            it.copy(
                queue = emptyList(), unshuffled = emptyList(), index = -1, positionSec = 0, positionMs = 0, durationSec = 0, isPlaying = false,
                realAudio = false, videoEnabled = true, error = null, videoProblem = null,
            )
        }
        engine?.stop()
    }

    override fun restore(queue: List<Track>, index: Int, positionSec: Int, unshuffled: List<Track>) {
        if (queue.isEmpty() || index !in queue.indices) return
        _state.update { it.copy(queue = queue, index = index, unshuffled = if (it.shuffle) unshuffled.ifEmpty { queue } else emptyList()) }
        startCurrent(play = false, startSec = positionSec)
    }

    override fun configure(fadeSec: Int, gapless: Boolean, repeatQueue: Boolean) {
        this.fadeSec = fadeSec; this.gapless = gapless; this.repeatQueue = repeatQueue
        if (fadeSec == 0 && fadeFactor != 1f) { fadeFactor = 1f; engine?.setVolume(_state.value.volume) }
    }

    override fun setSpeed(speed: Float) {
        val value = speed.coerceIn(0.25f, 4f)
        _state.update { it.copy(speed = value) }
        engine?.setSpeed(value)
    }

    override fun setEqualizer(eq: app.aurora.audio.EqSettings) { engine?.setEqualizer(eq) }

    override fun setNormalize(on: Boolean) { engine?.setNormalize(on) }

    override fun previous() {
        val s = _state.value
        if (s.queue.isEmpty()) return
        val (i, _) = QueueRules.previous(s.index, s.queue.size, s.positionSec)
        if (i == s.index) seekTo(0) else {
            _state.update { it.copy(index = i) }
            startCurrent(play = true)
        }
    }

    override fun seekTo(positionSec: Int) {
        val s = _state.value
        val dur = s.durationSec.takeIf { it > 0 } ?: s.current?.durationSec ?: 0
        val p = positionSec.coerceIn(0, maxOf(dur - 1, 0))
        _state.update { it.copy(positionSec = p, positionMs = p * 1000L) }
        if (s.realAudio && !finished) {
            seekTargetMs = p * 1000L
            seekMark = kotlin.time.TimeSource.Monotonic.markNow()
            engine?.seekTo(p * 1000L)
        }
    }

    override fun enqueue(track: Track, next: Boolean) {
        val s = _state.value
        if (s.current == null) { play(listOf(track), 0); return }
        val q = s.queue.toMutableList()
        if (next) q.add(s.index + 1, track) else q.add(track)
        val original = s.unshuffled.toMutableList()
        if (s.shuffle) original.add(if (next) original.indexOfFirst { it.id == s.current?.id } + 1 else original.size, track)
        _state.update { it.copy(queue = q, unshuffled = original) }
    }

    /**
     * Aleatorio mezcla la cola de verdad (la actual queda primera): así "A continuación", "Anterior", los widgets y
     * "Reproducir a continuación" dicen lo que va a sonar. Al desactivarlo vuelve el orden original.
     */
    override fun toggleShuffle() = _state.update { s ->
        when {
            s.current == null -> s.copy(shuffle = !s.shuffle, unshuffled = emptyList())
            !s.shuffle -> s.copy(shuffle = true, queue = QueueRules.shuffledFrom(s.queue, s.index), index = 0, unshuffled = s.queue)
            else -> {
                val i = s.unshuffled.indexOfFirst { it.id == s.current?.id }
                if (i < 0) s.copy(shuffle = false, unshuffled = emptyList())
                else s.copy(shuffle = false, queue = s.unshuffled, index = i, unshuffled = emptyList())
            }
        }
    }

    override fun pauseAtTrackEnd(onDone: ((Boolean) -> Unit)?) { onSleep = onDone }

    override fun toggleRepeat() = _state.update { it.copy(repeatOne = !it.repeatOne) }

    override fun setVolume(volume: Float) {
        val v = volume.coerceIn(0f, 1f)
        _state.update { it.copy(volume = v) }
        engine?.setVolume(v * fadeFactor)
    }

    override val video: VideoOutput? get() = engine?.video

    override fun setVideoEnabled(enabled: Boolean) {
        _state.update { it.copy(videoEnabled = enabled) }
        engine?.video?.setEnabled(enabled)
    }

    private fun metaOf(t: Track) = MediaMeta(
        t.title,
        // Un video sin artista muestra solo su nombre (sin "Artista desconocido").
        if (t.hasKnownArtist) t.artist else "", t.album.takeUnless { it == app.aurora.domain.UNKNOWN_ALBUM }.orEmpty(),
        t.coverUri?.takeIf { it.startsWith("content://") }, trackId = t.id, durationMs = t.durationSec * 1000L,
    )

    override fun updateTrack(track: Track) {
        val before = _state.value
        if (before.queue.none { it.id == track.id }) return
        fun List<Track>.updated() = map { if (it.id == track.id) track else it }
        _state.update { it.copy(queue = it.queue.updated(), unshuffled = it.unshuffled.updated()) }
        if (before.current?.id == track.id && before.realAudio) track.filePath?.let { engine?.updateMeta(it, metaOf(track)) }
    }

    override fun release() {
        ticker?.cancel()
        engine?.release()
    }

    private fun onTrackEnded() {
        // "Al terminar la canción": la siguiente queda lista, en pausa.
        val sleep = onSleep
        onSleep = null
        if (_state.value.repeatOne) startCurrent(play = sleep == null) else advanceAtEnd(play = sleep == null)
        sleep?.invoke(true)
    }

    private fun startTicker() {
        ticker?.cancel()
        ticker = scope.launch {
            while (isActive) {
                delay(1000)
                val s = _state.value
                if (!s.isPlaying) continue
                val duration = s.durationSec.takeIf { it > 0 } ?: continue
                if (s.positionSec + 1 < duration) _state.update { it.copy(positionSec = it.positionSec + 1, positionMs = (it.positionSec + 1) * 1000L) }
                else onTrackEnded()
            }
        }
    }

    private companion object {
        const val MAX_FAILURES = 10
    }
}
