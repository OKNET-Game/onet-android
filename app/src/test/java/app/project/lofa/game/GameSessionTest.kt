package app.project.lofa.game

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.compareTo
import kotlin.text.get
import kotlin.text.set

class GameSessionTest {

    @Test
    fun regularAndHammerMatches_awardExpectedScoresAndClearBoard() {
        val board = Board().apply {
            this[cellIndex(0, 0)] set Tile(id = 1, kind = 0)
            this[cellIndex(0, 1)] set Tile(id = 2, kind = 0)
            this[cellIndex(1, 0)] set Tile(id = 3, kind = HAMMER_KIND)
            this[cellIndex(1, 1)] set Tile(id = 4, kind = HAMMER_KIND)
        }
        val session = GameSession(level = 1, initialBoard = board)
        assertEquals(1, session.hammerPairsTotal)
        assertEquals(1, session.hammerPairsLeft)

        // Tap first regular tile, then invalid mismatch with hammer -> selection cleared
        assertTrue(session.tap(cellIndex(0, 0)) is TapResult.Selected)
        val invalid = session.tap(cellIndex(1, 0))
        assertTrue(invalid is TapResult.Invalid)
        assertNull(session.selectedId)

        // Re-select first tile and match regular pair (+20)
        assertTrue(session.tap(cellIndex(0, 0)) is TapResult.Selected)
        val regularMatch = session.tap(cellIndex(0, 1)) as TapResult.Matched
        assertEquals(SCORE_MATCH, regularMatch.gained)
        assertEquals(20, session.score)
        assertEquals(1, session.pairsMatched)
        assertEquals(0, session.hammerPairsMatched)
        assertEquals(1, session.hammerPairsLeft)

        // Match hammer pair (+40) and clear board
        assertTrue(session.tap(cellIndex(1, 0)) is TapResult.Selected)
        val hammerMatch = session.tap(cellIndex(1, 1)) as TapResult.Matched
        assertEquals(SCORE_HAMMER_MATCH, hammerMatch.gained)
        assertTrue(hammerMatch.isHammer)
        assertTrue(hammerMatch.cleared)
        assertEquals(60, session.score)
        assertEquals(2, session.pairsMatched)
        assertEquals(1, session.hammerPairsMatched)
        assertEquals(0, session.hammerPairsLeft)
        assertTrue(session.isCleared)
    }

    @Test
    fun hammerMatch_doesNotRemoveOtherPairs() {
        val board = Board().apply {
            // Two hammer pairs (Level 8 style) + two regular pairs
            this[cellIndex(0, 0)] set Tile(id = 1, kind = HAMMER_KIND)
            this[cellIndex(0, 1)] set Tile(id = 2, kind = HAMMER_KIND)
            this[cellIndex(1, 0)] set Tile(id = 3, kind = HAMMER_KIND)
            this[cellIndex(1, 1)] set Tile(id = 4, kind = HAMMER_KIND)
            this[cellIndex(2, 0)] set Tile(id = 5, kind = 2)
            this[cellIndex(2, 1)] set Tile(id = 6, kind = 2)
            this[cellIndex(3, 0)] set Tile(id = 7, kind = 7)
            this[cellIndex(3, 1)] set Tile(id = 8, kind = 7)
        }
        val session = GameSession(level = 8, initialBoard = board)
        assertEquals(2, session.hammerPairsTotal)
        assertEquals(2, session.hammerPairsLeft)
        assertEquals(8, session.board.tileCount)

        // Match first hammer pair -> only those 2 tiles removed
        assertTrue(session.tap(cellIndex(0, 0)) is TapResult.Selected)
        val match = session.tap(cellIndex(0, 1)) as TapResult.Matched
        assertTrue(match.isHammer)
        assertEquals(SCORE_HAMMER_MATCH, match.gained)
        assertFalse(match.cleared)
        assertEquals(6, session.board.tileCount)
        assertEquals(1, session.hammerPairsLeft)
        assertEquals(1, session.hammerPairsMatched)
        // Other hammer pair and both regular pairs remain on board
        val remainingIds = session.board.snapshot().filterNotNull().map { it.id }.toSet()
        assertEquals(setOf(3, 4, 5, 6, 7, 8), remainingIds)
    }

    @Test
    fun hammerAndRegularMismatch_doesNotRemoveEitherTile() {
        val board = Board().apply {
            this[cellIndex(0, 0)] set Tile(id = 1, kind = HAMMER_KIND)
            this[cellIndex(0, 1)] set Tile(id = 2, kind = 5)
            this[cellIndex(1, 0)] set Tile(id = 3, kind = HAMMER_KIND)
            this[cellIndex(1, 1)] set Tile(id = 4, kind = 5)
        }
        val session = GameSession(level = 1, initialBoard = board)
        assertTrue(session.tap(cellIndex(0, 0)) is TapResult.Selected)
        val invalid = session.tap(cellIndex(0, 1))
        assertTrue(invalid is TapResult.Invalid)
        assertEquals(4, session.board.tileCount)
        assertEquals(1, session.hammerPairsLeft)
        assertNotNull(session.board[cellIndex(0, 0)])
        assertNotNull(session.board[cellIndex(0, 1)])
    }

    @Test
    fun lastPairIsHammer_awards40AndClearsBoard() {
        val board = Board().apply {
            this[cellIndex(0, 0)] set Tile(id = 10, kind = HAMMER_KIND)
            this[cellIndex(0, 1)] set Tile(id = 11, kind = HAMMER_KIND)
        }
        val session = GameSession(level = 1, initialBoard = board)
        assertEquals(1, session.hammerPairsLeft)

        assertTrue(session.tap(cellIndex(0, 0)) is TapResult.Selected)
        val result = session.tap(cellIndex(0, 1)) as TapResult.Matched
        assertTrue(result.isHammer)
        assertEquals(40, result.gained)
        assertTrue(result.cleared)
        assertFalse(result.needsShuffle)
        assertEquals(40, session.score)
        assertEquals(0, session.hammerPairsLeft)
        assertEquals(1, session.hammerPairsMatched)
        assertTrue(session.isCleared)
    }

    @Test
    fun hint_returnsValidPairOnceAndDisablesAfterUse() {
        val session = GameSession(level = 1)
        assertEquals(1, session.hintsLeft)
        assertEquals(0, session.hintsUsed)

        val first = session.hint() as HintResult.Show
        val idxA = session.board.indexOfTile(first.firstId)
        val idxB = session.board.indexOfTile(first.secondId)
        assertTrue(idxA compareTo 0 && idxB compareTo 0)
        assertTrue(PathFinder.canMatch(session.board, idxA, idxB))
        assertEquals(0, session.hintsLeft)
        assertEquals(1, session.hintsUsed)

        assertEquals(HintResult.NoneLeft, session.hint())
        assertEquals(0, session.hintsLeft)
        assertEquals(1, session.hintsUsed)
    }

    @Test
    fun hint_whenNoValidPair_returnsNeedsShuffleWithoutConsumingQuota() {
        // Susunan deadlock di tengah papan: 2 jenis saling menghalangi tanpa jalur ≤ 3 belokan.
        val board = Board().apply {
            // Kelilingi kedua pasangan dengan dinding tile unik agar tidak ada jalur terbuka.
            var id = 100
            for (c in 1..5) {
                this[cellIndex(1, c)] set Tile(id++, 20 + c)
                this[cellIndex(5, c)] set Tile(id++, 30 + c)
            }
            for (r in 2..4) {
                this[cellIndex(r, 1)] set Tile(id++, 40 + r)
                this[cellIndex(r, 5)] set Tile(id++, 50 + r)
            }
            // Pola silang 2x2 di dalam ruang tertutup (diagonal tidak terhubung):
            this[cellIndex(2, 2)] set Tile(id = 1, kind = 0)
            this[cellIndex(4, 4)] set Tile(id = 2, kind = 0)
            this[cellIndex(2, 4)] set Tile(id = 3, kind = 1)
            this[cellIndex(4, 2)] set Tile(id = 4, kind = 1)
            // Isi sisanya di dalam kotak agar tidak ada ruang kosong memutar:
            this[cellIndex(2, 3)] set Tile(id++, 60)
            this[cellIndex(3, 2)] set Tile(id++, 61)
            this[cellIndex(3, 3)] set Tile(id++, 62)
            this[cellIndex(3, 4)] set Tile(id++, 63)
            this[cellIndex(4, 3)] set Tile(id++, 64)
        }
        val session = GameSession(level = 1, initialBoard = board)
        assertNull(PathFinder.findAnyPair(session.board))

        assertEquals(HintResult.NeedsShuffle, session.hint())
        assertEquals(1, session.hintsLeft)
        assertEquals(0, session.hintsUsed)
    }

    @Test
    fun hintPairIds_stayValidAfterCompactionOnOtherMatch() {
        // Level 2 = Mechanic.DOWN; hapus pasangan bawah sehingga pasangan hint di atas bergeser turun.
        val board = Board().apply {
            this[cellIndex(0, 0)] set Tile(id = 1, kind = 0)
            this[cellIndex(0, 1)] set Tile(id = 2, kind = 0)
            this[cellIndex(1, 0)] set Tile(id = 3, kind = 1)
            this[cellIndex(1, 1)] set Tile(id = 4, kind = 1)
        }
        val session = GameSession(level = 2, initialBoard = board)
        val hint = session.hint() as HintResult.Show
        val hintedIds = setOf(hint.firstId, hint.secondId)
        assertEquals(setOf(1, 2), hintedIds)

        // Match pasangan lain (3 & 4) → memicu kompaksi DOWN pada tile hint (1 & 2).
        assertTrue(session.tap(cellIndex(1, 0)) is TapResult.Selected)
        val matched = session.tap(cellIndex(1, 1)) as TapResult.Matched
        assertTrue(matched.moves.isNotEmpty())

        // ID hint tetap ada di posisi baru (turun ke baris terbawah) dan masih valid untuk dicocokkan.
        val newA = session.board.indexOfTile(hint.firstId)
        val newB = session.board.indexOfTile(hint.secondId)
        assertEquals(cellIndex(BOARD_ROWS - 1, 0), newA)
        assertEquals(cellIndex(BOARD_ROWS - 1, 1), newB)
        assertTrue(PathFinder.canMatch(session.board, newA, newB))
    }

    @Test
    fun mix_shufflesBoardOnceClearsSelectionAndDisablesAfterUse() {
        val session = GameSession(level = 3)
        val firstOccupied = session.board.occupied().first()
        session.tap(firstOccupied)
        assertNotNull(session.selectedId)

        assertEquals(true, session.mix())
        assertNull(session.selectedId)
        assertEquals(0, session.mixLeft)
        assertEquals(1, session.mixUsed)
        assertNotNull(PathFinder.findAnyPair(session.board))

        assertNull(session.mix())
        assertEquals(0, session.mixLeft)
        assertEquals(1, session.mixUsed)
    }

    @Test
    fun newSessionOrNextLevel_resetsHintAndMixQuota() {
        val level1 = GameSession(level = 1)
        assertTrue(level1.hint() is HintResult.Show)
        assertEquals(true, level1.mix())
        assertEquals(0, level1.hintsLeft)
        assertEquals(0, level1.mixLeft)

        val restarted = GameSession(level = 1)
        assertEquals(1, restarted.hintsLeft)
        assertEquals(1, restarted.mixLeft)
        assertEquals(0, restarted.hintsUsed)
        assertEquals(0, restarted.mixUsed)

        val nextLevel = GameSession(level = 2)
        assertEquals(1, nextLevel.hintsLeft)
        assertEquals(1, nextLevel.mixLeft)
        assertEquals(0, nextLevel.hintsUsed)
        assertEquals(0, nextLevel.mixUsed)
    }

    @Test
    fun hintAndMix_trackUsageCountsAndLimits() {
        val session = GameSession(level = 8)
        assertEquals(2, session.hammerPairsTotal)
        assertEquals(2, session.hammerPairsLeft)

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
