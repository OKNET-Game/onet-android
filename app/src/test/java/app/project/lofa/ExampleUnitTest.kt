package app.project.lofa

import app.project.lofa.game.GameSession
import app.project.lofa.game.GameSession
import org.junit.Test
import org.junit.Assert.*

class ExampleUnitTest {
    @Test
    fun addition_isCorrect() {
        assertEquals(4, 2 + 2)
    }

    @Test
    fun gameSession_initialization_succeedsForAllLevels() {
        for (level in 1..10) {
            val session = GameSession(level)
            assertNotNull(session.board)
            assertEquals(128, session.board.tileCount)
            assertFalse(session.isCleared)
        }
    }
}