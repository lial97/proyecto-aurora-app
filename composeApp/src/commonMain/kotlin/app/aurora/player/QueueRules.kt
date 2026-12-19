package app.aurora.player

import app.aurora.domain.Track
import kotlin.random.Random

/** Reglas de cola de la spec §8, separadas para poder probarlas. */
object QueueRules {
    /** Si van más de 3 s se reinicia la canción; si no, se va a la anterior. */
    const val RESTART_THRESHOLD_SEC = 3

    fun nextIndex(index: Int, size: Int): Int = if (size <= 1) 0 else (index + 1) % size

    /** @return el nuevo índice y la nueva posición. */
    fun previous(index: Int, size: Int, positionSec: Int): Pair<Int, Int> =
        if (positionSec > RESTART_THRESHOLD_SEC || size <= 1) index to 0
        else ((index - 1 + size) % size) to 0

    /** Aleatorio: la canción de [index] primero y todas las demás mezcladas detrás (cada una suena una vez). */
    fun shuffledFrom(queue: List<Track>, index: Int, random: Random = Random.Default): List<Track> =
        listOf(queue[index]) + queue.filterIndexed { i, _ -> i != index }.shuffled(random)

    /** Otra vuelta en aleatorio: orden nuevo que no empieza por la que acaba de sonar. */
    fun newRound(queue: List<Track>, justPlayed: Int, random: Random = Random.Default): List<Track> {
        if (queue.size <= 1) return queue
        val others = queue.filterIndexed { i, _ -> i != justPlayed }.shuffled(random)
        return listOf(others.first()) + (others.drop(1) + queue[justPlayed]).shuffled(random)
    }
}
