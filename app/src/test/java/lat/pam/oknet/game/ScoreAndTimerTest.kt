package lat.pam.oknet.game

import lat.pam.oknet.ui.GameUiState
import lat.pam.oknet.ui.GameViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class ScoreAndTimerTest {

    @Test
    fun `durasi level seragam 360 detik dan ambang merah di bawah 20 persen`() {
        assertEquals(360_000L, GameViewModel.LEVEL_TIME_MS)

        val full = GameUiState(
            level = 1,
            remainingMs = GameViewModel.LEVEL_TIME_MS,
            totalMs = GameViewModel.LEVEL_TIME_MS,
            activeTheme = GameViewModel.DEFAULT_THEME,
            themes = emptyList(),
            board = emptyList(),
        )
        assertEquals(1f, full.timerFraction, 0.0001f)
        assertFalse(full.timerLow)

        val exactThreshold = full.copy(remainingMs = 72_000L) // tepat 20%
        assertEquals(0.2f, exactThreshold.timerFraction, 0.0001f)
        assertFalse(exactThreshold.timerLow)

        val belowThreshold = full.copy(remainingMs = 71_900L) // < 20%
        assertTrue(belowThreshold.timerLow)

        val empty = full.copy(remainingMs = 0L)
        assertEquals(0f, empty.timerFraction, 0.0001f)
        assertTrue(empty.timerLow)
    }

    @Test
    fun `match tile biasa menambah skor 20 dan tap invalid tidak menambah skor`() {
        val board = Board()
        board[cellIndex(0, 0)] = Tile(1, 0)
        board[cellIndex(0, 1)] = Tile(2, 0)
        board[cellIndex(1, 0)] = Tile(3, 1)
        board[cellIndex(1, 1)] = Tile(4, 1)

        val session = GameSession(level = 1, random = Random(42), initialBoard = board)

        // Tap beda jenis -> invalid, skor tidak bertambah & pilihan batal
        assertEquals(TapResult.Selected(1), session.tap(cellIndex(0, 0)))
        assertEquals(TapResult.Invalid(1, 3), session.tap(cellIndex(1, 0)))
        assertEquals(0, session.score)
        assertEquals(0, session.pairsMatched)

        // Tap pasangan biasa yang valid -> +20
        assertEquals(TapResult.Selected(1), session.tap(cellIndex(0, 0)))
        val matched = session.tap(cellIndex(0, 1))
        assertTrue(matched is TapResult.Matched)
        matched as TapResult.Matched

        assertEquals(SCORE_MATCH, matched.gained)
        assertEquals(20, session.score)
        assertEquals(1, session.pairsMatched)
        assertEquals(0, session.hammerPairsMatched)
        assertFalse(matched.cleared)
    }

    @Test
    fun `match tile palu menambah skor 40 dan menghapus pasangan bonus`() {
        val board = Board()
        board[cellIndex(0, 0)] = Tile(1, HAMMER_KIND)
        board[cellIndex(0, 1)] = Tile(2, HAMMER_KIND)
        board[cellIndex(2, 0)] = Tile(3, 5)
        board[cellIndex(2, 1)] = Tile(4, 5)

        val session = GameSession(level = 1, random = Random(42), initialBoard = board)
        assertEquals(1, session.hammerPairsTotal)

        assertEquals(TapResult.Selected(1), session.tap(cellIndex(0, 0)))
        val matched = session.tap(cellIndex(0, 1))
        assertTrue(matched is TapResult.Matched)
        matched as TapResult.Matched

        assertTrue(matched.isHammer)
        assertEquals(SCORE_HAMMER_MATCH, matched.gained)
        assertEquals(40, session.score)
        assertEquals(1, session.hammerPairsMatched)
        assertEquals(2, session.pairsMatched)
        assertNotNull(matched.bonusPair)
        assertTrue(matched.cleared)
        assertTrue(session.isCleared)
    }

    @Test
    fun `akumulasi skor gabungan match biasa dan match palu saat papan habis`() {
        val board = Board()
        board[cellIndex(0, 0)] = Tile(1, 0)
        board[cellIndex(0, 1)] = Tile(2, 0)
        board[cellIndex(1, 0)] = Tile(3, HAMMER_KIND)
        board[cellIndex(1, 1)] = Tile(4, HAMMER_KIND)

        val session = GameSession(level = 1, random = Random(42), initialBoard = board)

        session.tap(cellIndex(0, 0))
        val regularMatch = session.tap(cellIndex(0, 1)) as TapResult.Matched
        assertEquals(20, regularMatch.gained)
        assertEquals(20, session.score)
        assertFalse(regularMatch.cleared)

        session.tap(cellIndex(1, 0))
        val hammerMatch = session.tap(cellIndex(1, 1)) as TapResult.Matched
        assertEquals(40, hammerMatch.gained)
        assertNull(hammerMatch.bonusPair)
        assertEquals(60, session.score)
        assertEquals(2, session.pairsMatched)
        assertEquals(1, session.hammerPairsMatched)
        assertTrue(hammerMatch.cleared)
    }
}
