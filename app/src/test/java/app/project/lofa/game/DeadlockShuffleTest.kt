package app.project.lofa.game

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random
import kotlin.text.get
import kotlin.text.set

class DeadlockShuffleTest {

    /**
     * Membuat blok padat 4×4 berisi 7 pasang tile biasa + 1 pasang Palu
     * yang dijamin tidak punya jalur valid (bahkan untuk MAX_TURNS = 3 dan padded border).
     *
     * Susunan relatif:
     *   [0]    [4] [5] [1]
     *   [6]    [0] [1] [6]
     *   [PALU] [2] [3] [PALU]
     *   [2]    [4] [5] [3]
     * - 4 tile bagian dalam (0, 1, 2, 3) terkurung penuh di 4 arah.
     * - 4 pasangan sisi luar (4, 5, 6, PALU) berada di sisi berlawanan (butuh >= 4 belokan).
     */
    private fun buildDeadlock4x4(startRow: Int = 2, startCol: Int = 2): Board {
        val board = Board()
        var nextId = 0
        val layout = arrayOf(
            intArrayOf(0, 4, 5, 1),
            intArrayOf(6, 0, 1, 6),
            intArrayOf(HAMMER_KIND, 2, 3, HAMMER_KIND),
            intArrayOf(2, 4, 5, 3),
        )
        for (dr in 0 until 4) {
            for (dc in 0 until 4) {
                board[cellIndex(startRow + dr, startCol + dc)] set Tile(nextId++, layout[dr][dc])
            }
        }
        return board
    }

    @Test
    fun `blok deadlock 4x4 benar-benar tidak punya pasangan valid`() {
        val board = buildDeadlock4x4()
        assertEquals(16, board.tileCount)
        assertNull(PathFinder.findAnyPair(board))
    }

    @Test
    fun `deadlock setelah match terdeteksi dan memicu needsShuffle`() {
        val board = buildDeadlock4x4(startRow = 2, startCol = 2)
        // Tambah 1 pasang tile matchable di luar blok supaya deadlock terjadi setelah match
        board[cellIndex(0, 0)] set Tile(100, 10)
        board[cellIndex(0, 1)] set Tile(101, 10)

        val session = GameSession(level = 1, random = Random(42), initialBoard = board)

        assertEquals(TapResult.Selected(100), session.tap(cellIndex(0, 0)))
        val match = session.tap(cellIndex(0, 1))
        assertTrue(match is TapResult.Matched)
        match as TapResult.Matched

        assertFalse(match.cleared)
        assertTrue(match.needsShuffle)
        assertEquals(16, session.board.tileCount)
        assertNull(PathFinder.findAnyPair(session.board))
    }

    @Test
    fun `shuffle saat deadlock menghasilkan papan yang bisa dimainkan dan tile Palu tetap berpasangan`() {
        val board = buildDeadlock4x4()
        val beforeOccupied = board.occupied()
        val beforeIds = beforeOccupied.map { board[it]!!.id }.toSet()
        val beforeKindCounts = beforeOccupied.groupingBy { board[it]!!.kind }.eachCount()

        val session = GameSession(level = 1, random = Random(42), initialBoard = board)
        val shuffled = session.shuffle()

        assertTrue(shuffled)
        assertNotNull(PathFinder.findAnyPair(session.board))

        val afterOccupied = session.board.occupied()
        assertEquals(beforeOccupied, afterOccupied)

        val afterTiles = afterOccupied.map { session.board[it]!! }
        assertEquals(beforeIds, afterTiles.map { it.id }.toSet())
        assertEquals(beforeKindCounts, afterTiles.groupingBy { it.kind }.eachCount())

        val hammerTiles = afterTiles.filter { it.isHammer }
        assertEquals(2, hammerTiles.size)
        assertEquals(1, session.hammerPairsTotal)
    }

    @Test
    fun `match terakhir yang mengosongkan papan langsung menang bukan shuffle`() {
        val board = Board()
        board[cellIndex(0, 0)] set Tile(1, 0)
        board[cellIndex(0, 1)] set Tile(2, 0)

        val session = GameSession(level = 1, random = Random(42), initialBoard = board)
        assertEquals(TapResult.Selected(1), session.tap(cellIndex(0, 0)))
        val result = session.tap(cellIndex(0, 1))

        assertTrue(result is TapResult.Matched)
        result as TapResult.Matched

        assertTrue(result.cleared)
        assertFalse(result.needsShuffle)
        assertTrue(session.isCleared)
        assertTrue(session.board.isEmpty)
    }

    @Test
    fun `hasil shuffle tetap terkompaksi sesuai mekanik level`() {
        // Level 2 (DOWN): taruh blok di dasar papan (baris 4..7)
        val downBoard = buildDeadlock4x4(startRow = 4, startCol = 6)
        assertTrue(Compactor.compact(downBoard.copy(), Mechanic.DOWN).isEmpty())
        val downOccupiedBefore = downBoard.occupied()

        val downSession = GameSession(level = 2, random = Random(123), initialBoard = downBoard)
        assertTrue(downSession.shuffle())
        assertEquals(downOccupiedBefore, downSession.board.occupied())
        assertTrue(Compactor.compact(downSession.board.copy(), Mechanic.DOWN).isEmpty())
        assertNotNull(PathFinder.findAnyPair(downSession.board))

        // Level 10 (DIAGONAL_UP_RIGHT): taruh blok di pojok kanan-atas (baris 0..3, kolom 12..15)
        val diagBoard = buildDeadlock4x4(startRow = 0, startCol = 12)
        assertTrue(Compactor.compact(diagBoard.copy(), Mechanic.DIAGONAL_UP_RIGHT).isEmpty())
        val diagOccupiedBefore = diagBoard.occupied()

        val diagSession = GameSession(level = 10, random = Random(123), initialBoard = diagBoard)
        assertTrue(diagSession.shuffle())
        assertEquals(diagOccupiedBefore, diagSession.board.occupied())
        assertTrue(Compactor.compact(diagSession.board.copy(), Mechanic.DIAGONAL_UP_RIGHT).isEmpty())
        assertNotNull(PathFinder.findAnyPair(diagSession.board))
    }

    @Test
    fun `hint saat deadlock mengembalikan NeedsShuffle tanpa mengurangi jatah hint`() {
        val board = buildDeadlock4x4()
        val session = GameSession(level = 1, random = Random(42), initialBoard = board)

        val result = session.hint()

        assertEquals(HintResult.NeedsShuffle, result)
        assertEquals(1, session.hintsLeft)
        assertEquals(0, session.hintsUsed)
    }

    @Test
    fun `shuffleInPlace mengembalikan false jika tile tersisa kurang dari 2`() {
        val board = Board()
        board[cellIndex(3, 3)] set Tile(1, 0)

        assertFalse(BoardGenerator.shuffleInPlace(board, Random(42)))
        assertEquals(1, board.tileCount)
        assertEquals(Tile(1, 0), board[cellIndex(3, 3)])
    }
}
