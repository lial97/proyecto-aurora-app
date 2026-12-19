package app.aurora.player

import app.aurora.domain.Track
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

class QueueRulesTest {
    @Test
    fun nextWrapsAround() {
        assertEquals(1, QueueRules.nextIndex(0, 3))
        assertEquals(0, QueueRules.nextIndex(2, 3))
    }

    @Test
    fun shuffleKeepsEverySongOnce() {
        val q = List(6) { Track("$it", "$it", "x", "y", 100) }
        repeat(50) {
            val s = QueueRules.shuffledFrom(q, 2, Random(it))
            assertEquals("2", s.first().id)
            assertEquals(q.toSet(), s.toSet()); assertEquals(6, s.size)
            val again = QueueRules.newRound(s, 5, Random(it))
            assertNotEquals(s[5].id, again.first().id, "la vuelta nueva no empieza por la que acaba de sonar")
            assertEquals(q.toSet(), again.toSet()); assertEquals(6, again.size)
        }
    }

    @Test
    fun previousRestartsAfterThreeSeconds() {
        assertEquals(2 to 0, QueueRules.previous(2, 5, positionSec = 10))
    }

    @Test
    fun previousGoesBackWithinThreeSeconds() {
        assertEquals(1 to 0, QueueRules.previous(2, 5, positionSec = 2))
        assertEquals(4 to 0, QueueRules.previous(0, 5, positionSec = 0))
    }
}
