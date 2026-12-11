package lat.pam.oknet.game

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GameSessionTest {

    @Test
    fun regularAndHammerMatches_awardExpectedScoresAndClearBoard() {
        val board = Board().apply {
            this[cellIndex(0, 0)] = Tile(id = 1, kind = 0)
            this[cellIndex(0, 1)] = Tile(id = 2, kind = 0)
            this[cellIndex(1, 0)] = Tile(id = 3, kind = HAMMER_KIND)
            this[cellIndex(1, 1)] = Tile(id = 4, kind = HAMMER_KIND)
        }
        val session = GameSession(level = 1, initialBoard = board)
        assertEquals(1, session.hammerPairsTotal)

        // Tap first regular tile, then invalid mismatch with hammer
        assertTrue(session.tap(cellIndex(0, 0)) is TapResult.Selected)
        val invalid = session.tap(cellIndex(1, 0))
        assertTrue(invalid is TapResult.Invalid)
        assertEquals(1, session.selectedId)

        // Match regular pair (+20)
        val regularMatch = session.tap(cellIndex(0, 1)) as TapResult.Matched
        assertEquals(SCORE_MATCH, regularMatch.gained)
        assertEquals(20, session.score)
        assertEquals(1, session.pairsMatched)
        assertEquals(0, session.hammerPairsMatched)

        // Match hammer pair (+40) and clear board
        assertTrue(session.tap(cellIndex(1, 0)) is TapResult.Selected)
        val hammerMatch = session.tap(cellIndex(1, 1)) as TapResult.Matched
        assertEquals(SCORE_HAMMER_MATCH, hammerMatch.gained)
        assertTrue(hammerMatch.isHammer)
        assertTrue(hammerMatch.cleared)
        assertEquals(60, session.score)
        assertEquals(2, session.pairsMatched)
        assertEquals(1, session.hammerPairsMatched)
        assertTrue(session.isCleared)
    }

    @Test
    fun hintAndMix_trackUsageCountsAndLimits() {
        val session = GameSession(level = 8)
        assertEquals(2, session.hammerPairsTotal)

        val firstHint = session.hint()
        assertTrue(firstHint is HintResult.Show)
        assertEquals(0, session.hintsLeft)
        assertEquals(1, session.hintsUsed)
        assertEquals(HintResult.NoneLeft, session.hint())

        assertEquals(true, session.mix())
        assertEquals(0, session.mixLeft)
        assertEquals(1, session.mixUsed)
        assertNull(session.mix())
        assertEquals(2, session.hammerPairsTotal)
    }
}
