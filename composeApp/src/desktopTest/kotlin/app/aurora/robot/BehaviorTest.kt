package app.aurora.robot

import app.aurora.data.EndOfQueue
import app.aurora.domain.MediaType
import app.aurora.domain.Track
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Lo que el usuario espera que pase, con la app completa y un motor que se comporta como el de Android. */
class BehaviorTest {
    private fun phone(extra: Map<String, String> = emptyMap(), store: RobotStore = RobotStore(), body: Robot.() -> Unit) =
        Robot(400, 860, false, extra = extra, store = store).use { it.body(); assertTrue(it.errors.isEmpty(), "${it.errors}") }

    private fun Robot.songs() = app.library.state.value.tracks.filter { it.mediaType == MediaType.AUDIO }
    private fun Robot.state() = app.player.state.value
    /** La canción actual llega a su final (aviso normal del motor). */
    private fun Robot.finish() { engine.onEnded(); frames(20) }

    @Test fun playAfterTheQueueEndsSoundsAgain() = phone {
        app.play(songs().take(2), 1); frames()
        finish()
        assertFalse(state().isPlaying, "la cola terminó")
        app.player.togglePlay(); frames()
        assertTrue(state().isPlaying)
        assertTrue(engine.sounding, "la pantalla dice que suena, pero el motor no tiene ninguna canción")
    }

    @Test fun shuffleStopsWhenEverySongHasPlayed() = phone {
        val songs = songs().take(5)
        app.play(songs, 0); app.player.toggleShuffle(); frames()
        val heard = mutableListOf(state().current!!.id)
        repeat(4) { finish(); heard += state().current!!.id }
        assertEquals(5, heard.toSet().size, "en aleatorio se repiten canciones antes de oírlas todas: $heard")
        finish()
        assertFalse(state().isPlaying, "con «Detener» al terminar la cola, el aleatorio no para nunca")
    }

    @Test fun oneSongWithShuffleStops() = phone {
        app.play(songs().take(1), 0); app.player.toggleShuffle(); frames(); finish()
        assertFalse(state().isPlaying, "una sola canción en aleatorio se repite sin fin")
    }

    @Test fun playNextIsRespectedInShuffle() = phone {
        app.play(songs().take(30), 0); app.player.toggleShuffle(); frames()
        // Varias veces: por azar podría acertar una.
        for (wanted in songs().takeLast(4)) { app.playNext(wanted); finish(); assertEquals(wanted.id, state().current!!.id, "«Sonará a continuación» no se cumple en aleatorio") }
    }

    @Test fun previousInShuffleGoesBackToWhatWasPlaying() = phone {
        app.play(songs().take(30), 3); app.player.toggleShuffle(); frames()
        repeat(4) {
            val was = state().current!!.id
            finish(); app.player.previous(); frames()
            assertEquals(was, state().current!!.id, "«Anterior» en aleatorio no vuelve a la canción que sonaba")
        }
    }

    @Test fun aBrokenFileDoesNotStopTheMusic() = phone {
        val songs = songs().take(3)
        engine.broken = setOf(songs[1].filePath!!)
        app.play(songs, 0); frames(); finish(); frames(60)
        assertEquals(songs[2].id, state().current!!.id, "un archivo dañado detiene toda la cola")
    }

    @Test fun sleepAtEndOfSongEndsWithTheQueue() = phone {
        app.play(songs().take(1), 0); app.setSleep(-1); frames(); finish()
        assertNull(app.sleep, "el temporizador sigue activo y pausará la próxima canción que se ponga")
    }

    @Test fun sleepAtEndOfSongWorksWithRepeat() = phone {
        app.play(songs().take(3), 0); app.player.toggleRepeat(); app.setSleep(-1); frames(); finish()
        assertFalse(state().isPlaying, "con «Repetir» el temporizador «Al terminar la canción» no pausa nunca")
    }

    @Test fun skippingDoesNotTriggerTheSleepTimer() = phone {
        app.play(songs().take(3), 0); app.setSleep(-1); frames(); app.player.next(); frames(40)
        assertFalse(app.toast?.startsWith("Pausado") == true && state().isPlaying, "avisa «${app.toast}» pero sigue sonando")
    }

    @Test fun sleepAtEndOfSongPausesTheNextOne() = phone {
        app.play(songs().take(3), 0); app.setSleep(-1); frames(); finish(); frames(40)
        assertFalse(state().isPlaying); assertFalse(engine.sounding); assertNull(app.sleep)
    }

    @Test fun playingAfterTheQueueEndsStartsWhereTheBarIs() = phone {
        app.play(songs().take(1), 0); frames(); finish(); app.player.seekTo(60); app.player.togglePlay(); frames()
        assertTrue(engine.sounding); assertEquals(60, state().positionSec)
    }

    @Test fun ifEveryFileFailsItStops() = phone {
        engine.broken = songs().map { it.filePath!! }.toSet()
        app.prefsRepo.update { it.copy(endOfQueue = EndOfQueue.REPEAT) }; frames()
        app.play(songs(), 0); frames(80)
        assertFalse(state().isPlaying); assertEquals(10, engine.calls.count { it == "load" })
    }

    @Test fun turningShuffleOffBringsTheOrderBack() {
        val store = RobotStore()
        lateinit var ids: List<String>
        fun Robot.now() = state().queue.map { it.id }
        phone(store = store) {
            val q = songs().take(20); ids = q.map { it.id }
            app.play(q, 4); app.player.toggleShuffle(); frames()
            assertEquals(ids[4], state().current!!.id); assertEquals(ids.toSet(), now().toSet()); assertFalse(now() == ids)
            app.saveResumePoint(state())
        }
        // También después de cerrar y abrir la app.
        phone(store = store) {
            waitFor { state().current != null }
            assertTrue(state().shuffle); assertFalse(now() == ids)
            val cur = state().current!!.id
            app.playNext(songs()[30]); app.player.toggleShuffle(); frames()
            assertEquals(cur, state().current!!.id); assertEquals(ids.take(5) + songs()[30].id + ids.drop(5), now())
        }
    }

    /** Tocar otra canción de "A continuación" no vuelve a mezclar la cola. */
    @Test fun jumpingInsideTheQueueKeepsTheOrder() = phone {
        app.play(songs().take(20), 0); app.player.toggleShuffle(); frames()
        val q = state().queue
        app.play(q, 5); frames()
        assertEquals(q, state().queue); assertEquals(5, state().index)
    }

    @Test fun shuffleWithRepeatStartsANewRound() = phone {
        app.prefsRepo.update { it.copy(endOfQueue = EndOfQueue.REPEAT) }; frames()
        app.play(songs().take(4), 0); app.player.toggleShuffle(); frames()
        val heard = buildList { repeat(8) { add(state().current!!.id); finish() } }
        assertEquals(4, heard.take(4).toSet().size); assertEquals(4, heard.drop(4).toSet().size); assertTrue(state().isPlaying)
    }

    @Test fun closingThePlayerCancelsTheSleepTimer() = phone {
        app.play(songs().take(2), 0); app.setSleep(-1); frames(); app.player.close(); frames()
        assertNull(app.sleep)
    }

    @Test fun repeatTheQueue() = phone {
        app.prefsRepo.update { it.copy(endOfQueue = EndOfQueue.REPEAT) }; frames()
        app.play(songs().take(2), 1); frames(); finish()
        assertEquals(0, state().index); assertTrue(state().isPlaying)
    }

    @Test fun repeatOneIsRemembered() {
        val store = RobotStore()
        phone(store = store) { app.player.toggleShuffle(); app.player.toggleRepeat(); frames() }
        phone(store = store) { assertTrue(state().shuffle); assertTrue(state().repeatOne, "«Repetir» se pierde al cerrar la app (Aleatorio sí se recuerda)") }
    }

    @Test fun queueAndPositionComeBack() {
        val store = RobotStore()
        lateinit var id: String
        phone(store = store) { app.play(songs(), 7); frames(); (0..47).forEach { engine.onPosition(it * 1000L + 200); frames(2) }; app.player.togglePlay(); frames(); id = state().current!!.id }
        phone(store = store) { waitFor { state().current != null }; assertEquals(id, state().current?.id); assertTrue(state().positionSec in 43..47, "vuelve en ${state().positionSec} s y se pausó en 47") }
    }

    @Test fun deletedSongLeavesEverywhere() = phone {
        val s = songs(); val l = app.createPlaylist("L", s.take(3)); app.toggleLike(s[1])
        app.play(s.take(3), 0); frames(); app.deleteTrack(s[1]); waitFor { s[1].id !in app.library.state.value.tracks.map(Track::id) }; frames()
        assertFalse(s[1].id in app.latest(l)!!.trackIds); assertFalse(s[1].id in app.liked); assertFalse(state().queue.any { it.id == s[1].id })
    }

    @Test fun removingAFolderKeepsTheAppUsable() = phone {
        app.play(songs(), 3); frames(); app.removeFolder("/m"); frames(60)
        assertTrue(songs().none { it.filePath?.startsWith("/m") == true })
        app.player.next(); frames()
    }

    @Test fun everySettingIsRemembered() {
        val store = RobotStore()
        val changed = app.aurora.data.AppPrefs(
            watchFolders = false, includeVideos = false, artistGenres = false, autoFix = true, dynamicColor = false, backgroundLights = false, compact = true,
            widgetsWallpaper = true, normalize = true, fadeSec = 5, gapless = false, resume = false, endOfQueue = EndOfQueue.REPEAT, lockScreenControls = false,
            lrcFirst = false, autoSaveLrc = false, textScale = 1.2f, bigLyrics = true, highContrast = true, reduceMotion = true, strongFocus = true, announce = false,
        )
        phone(store = store) { app.prefsRepo.update { changed }; app.setVolume(.35f); frames() }
        phone(store = store) { assertEquals(changed, app.prefsRepo.prefs.value.copy(eq = changed.eq)); assertEquals(.35f, state().volume) }
    }

    /** 360 toques al azar (siempre los mismos): nada se debe caer ni quedar incoherente. Con AURORA_COMPLETO=1. */
    @Test fun randomTapping() {
        if (System.getenv("AURORA_COMPLETO") == null) return
        for (desktop in listOf(false, true)) for (seed in 1..3) {
            val random = kotlin.random.Random(seed)
            val path = ArrayDeque<String>()
            Robot(if (desktop) 1280 else 400, if (desktop) 800 else 860, desktop).use { r ->
                repeat(60) {
                    val n = r.clickables().randomOrNull(random) ?: return@repeat
                    path += r.label(n); if (path.size > 12) path.removeFirst()
                    runCatching { r.tap(n) }.onFailure { throw AssertionError("semilla $seed, escritorio=$desktop, últimos toques: $path", it) }
                    val s = r.app.player.state.value
                    assertTrue(s.queue.isEmpty() || s.index in s.queue.indices, "índice fuera de la cola: $path")
                    if (s.isPlaying && s.realAudio) assertTrue(r.engine.sounding, "dice que suena y no suena. semilla $seed, escritorio=$desktop: $path")
                }
                assertTrue(r.errors.isEmpty(), "semilla $seed, escritorio=$desktop: $path\n${r.errors.map { it.stackTraceToString().take(1500) }}")
            }
        }
    }
}
