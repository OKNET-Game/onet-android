package app.project.lofa.game

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.text.get
import kotlin.text.set
import kotlin.to

class CompactorTest {

    @Test
    fun `pemetaan Mechanic untuk level 1 sampai 10 sesuai PRD`() {
        assertEquals(Mechanic.STILL, Mechanic.forLevel(1))
        assertEquals(Mechanic.DOWN, Mechanic.forLevel(2))
        assertEquals(Mechanic.UP, Mechanic.forLevel(3))
        assertEquals(Mechanic.RIGHT, Mechanic.forLevel(4))
        assertEquals(Mechanic.LEFT, Mechanic.forLevel(5))
        assertEquals(Mechanic.SPLIT_LEFT_RIGHT, Mechanic.forLevel(6))
        assertEquals(Mechanic.SPLIT_UP_DOWN, Mechanic.forLevel(7))
        assertEquals(Mechanic.CONVERGE_HORIZONTAL, Mechanic.forLevel(8))
        assertEquals(Mechanic.CONVERGE_VERTICAL, Mechanic.forLevel(9))
        assertEquals(Mechanic.DIAGONAL_UP_RIGHT, Mechanic.forLevel(10))
    }

    @Test
    fun `L1 STILL tidak memindahkan tile`() {
        val board = Board()
        board[cellIndex(2, 3)] set Tile(1, 0)
        board[cellIndex(5, 10)] set Tile(2, 1)

        val moves = Compactor.compact(board, Mechanic.STILL)

        assertTrue(moves.isEmpty())
        assertEquals(1, board[cellIndex(2, 3)]?.id)
        assertEquals(2, board[cellIndex(5, 10)]?.id)
    }

    @Test
    fun `L2 DOWN dan L3 UP menjaga urutan relatif`() {
        val downBoard = Board()
        downBoard[cellIndex(1, 4)] set Tile(1, 0)
        downBoard[cellIndex(4, 4)] set Tile(2, 1)
        val downMoves = Compactor.compact(downBoard, Mechanic.DOWN)

        assertEquals(2, downMoves.size)
        assertEquals(1, downBoard[cellIndex(6, 4)]?.id)
        assertEquals(2, downBoard[cellIndex(7, 4)]?.id)

        val upBoard = Board()
        upBoard[cellIndex(3, 4)] set Tile(1, 0)
        upBoard[cellIndex(6, 4)] set Tile(2, 1)
        val upMoves = Compactor.compact(upBoard, Mechanic.UP)

        assertEquals(2, upMoves.size)
        assertEquals(1, upBoard[cellIndex(0, 4)]?.id)
        assertEquals(2, upBoard[cellIndex(1, 4)]?.id)
    }

    @Test
    fun `L4 RIGHT dan L5 LEFT menjaga urutan relatif`() {
        val rightBoard = Board()
        rightBoard[cellIndex(2, 2)] set Tile(1, 0)
        rightBoard[cellIndex(2, 9)] set Tile(2, 1)
        val rightMoves = Compactor.compact(rightBoard, Mechanic.RIGHT)

        assertEquals(2, rightMoves.size)
        assertEquals(1, rightBoard[cellIndex(2, 14)]?.id)
        assertEquals(2, rightBoard[cellIndex(2, 15)]?.id)

        val leftBoard = Board()
        leftBoard[cellIndex(2, 5)] set Tile(1, 0)
        leftBoard[cellIndex(2, 12)] set Tile(2, 1)
        val leftMoves = Compactor.compact(leftBoard, Mechanic.LEFT)

        assertEquals(2, leftMoves.size)
        assertEquals(1, leftBoard[cellIndex(2, 0)]?.id)
        assertEquals(2, leftBoard[cellIndex(2, 1)]?.id)
    }

    @Test
    fun `L6 SPLIT_LEFT_RIGHT baris 1-4 kanan dan baris 5-8 kiri`() {
        val board = Board()
        board[cellIndex(0, 1)] set Tile(1, 0)
        board[cellIndex(0, 5)] set Tile(2, 1)
        board[cellIndex(3, 0)] set Tile(3, 2)
        board[cellIndex(4, 10)] set Tile(4, 3)
        board[cellIndex(4, 14)] set Tile(5, 4)
        board[cellIndex(7, 15)] set Tile(6, 5)

        Compactor.compact(board, Mechanic.SPLIT_LEFT_RIGHT)

        assertEquals(1, board[cellIndex(0, 14)]?.id)
        assertEquals(2, board[cellIndex(0, 15)]?.id)
        assertEquals(3, board[cellIndex(3, 15)]?.id)
        assertEquals(4, board[cellIndex(4, 0)]?.id)
        assertEquals(5, board[cellIndex(4, 1)]?.id)
        assertEquals(6, board[cellIndex(7, 0)]?.id)
    }

    @Test
    fun `L7 SPLIT_UP_DOWN kolom 1-8 atas dan kolom 9-16 bawah`() {
        val board = Board()
        board[cellIndex(3, 0)] set Tile(1, 0)
        board[cellIndex(6, 0)] set Tile(2, 1)
        board[cellIndex(7, 7)] set Tile(3, 2)
        board[cellIndex(0, 8)] set Tile(4, 3)
        board[cellIndex(1, 15)] set Tile(5, 4)
        board[cellIndex(4, 15)] set Tile(6, 5)

        Compactor.compact(board, Mechanic.SPLIT_UP_DOWN)

        assertEquals(1, board[cellIndex(0, 0)]?.id)
        assertEquals(2, board[cellIndex(1, 0)]?.id)
        assertEquals(3, board[cellIndex(0, 7)]?.id)
        assertEquals(4, board[cellIndex(7, 8)]?.id)
        assertEquals(5, board[cellIndex(6, 15)]?.id)
        assertEquals(6, board[cellIndex(7, 15)]?.id)
    }

    @Test
    fun `L8 CONVERGE_HORIZONTAL merapat ke kol 8-9 tanpa saling menimpa`() {
        val board = Board()
        board[cellIndex(3, 1)] set Tile(1, 0)
        board[cellIndex(3, 5)] set Tile(2, 1)
        board[cellIndex(3, 10)] set Tile(3, 2)
        board[cellIndex(3, 14)] set Tile(4, 3)

        Compactor.compact(board, Mechanic.CONVERGE_HORIZONTAL)

        assertEquals(4, board.occupied().size)
        assertEquals(1, board[cellIndex(3, 6)]?.id)
        assertEquals(2, board[cellIndex(3, 7)]?.id)
        assertEquals(3, board[cellIndex(3, 8)]?.id)
        assertEquals(4, board[cellIndex(3, 9)]?.id)
    }

    @Test
    fun `L9 CONVERGE_VERTICAL merapat ke bar 4-5 tanpa saling menimpa`() {
        val board = Board()
        board[cellIndex(0, 5)] set Tile(1, 0)
        board[cellIndex(1, 5)] set Tile(2, 1)
        board[cellIndex(5, 5)] set Tile(3, 2)
        board[cellIndex(7, 5)] set Tile(4, 3)

        Compactor.compact(board, Mechanic.CONVERGE_VERTICAL)

        assertEquals(4, board.occupied().size)
        assertEquals(1, board[cellIndex(2, 5)]?.id)
        assertEquals(2, board[cellIndex(3, 5)]?.id)
        assertEquals(3, board[cellIndex(4, 5)]?.id)
        assertEquals(4, board[cellIndex(5, 5)]?.id)
    }

    @Test
    fun `L10 DIAGONAL_UP_RIGHT prioritas terdekat tujuan tanpa keluar papan atau menimpa`() {
        val board = Board()
        // Diagonal menuju tepi atas (baris 0)
        board[cellIndex(3, 10)] set Tile(1, 0)
        board[cellIndex(1, 12)] set Tile(2, 1)
        // Diagonal menuju tepi kanan (kolom 15)
        board[cellIndex(5, 13)] set Tile(3, 2)
        board[cellIndex(4, 14)] set Tile(4, 3)
        // Tile yang sudah menempel di tepi
        board[cellIndex(0, 5)] set Tile(5, 4)
        board[cellIndex(6, 15)] set Tile(6, 5)

        Compactor.compact(board, Mechanic.DIAGONAL_UP_RIGHT)

        assertEquals(6, board.occupied().size)
        assertEquals(2, board[cellIndex(0, 13)]?.id)
        assertEquals(1, board[cellIndex(1, 12)]?.id)
        assertEquals(4, board[cellIndex(3, 15)]?.id)
        assertEquals(3, board[cellIndex(4, 14)]?.id)
        assertEquals(5, board[cellIndex(0, 5)]?.id)
        assertEquals(6, board[cellIndex(6, 15)]?.id)
        assertTrue(Compactor.compact(board, Mechanic.DIAGONAL_UP_RIGHT).isEmpty())
    }

    @Test
    fun `semua level mempertahankan jumlah tile ID batas papan dan idempoten`() {
        for (level in 1..10) {
            val mechanic = Mechanic.forLevel(level)
            val board = Board()
            val expectedIds = HashSet<Int>()
            for (i in 0 until CELL_COUNT) {
                if (i % 6 == 0) continue // sisakan lubang tersebar
                board[i] set Tile(id = i, kind = i % REGULAR_KINDS)
                expectedIds += i
            }

            val moves = Compactor.compact(board, mechanic)
            val afterOccupied = board.occupied()

            assertEquals("Level $level jumlah tile berubah", expectedIds.size, afterOccupied.size)
            assertEquals(
                "Level $level ID tile berubah/hilang",
                expectedIds,
                afterOccupied.map { board[it]!!.id }.toSet(),
            )
            assertTrue(
                "Level $level ada move di luar batas papan",
                moves.all { it.from in 0 until CELL_COUNT && it.to in 0 until CELL_COUNT },
            )
            assertTrue(
                "Level $level belum stabil setelah satu kali kompaksi",
                Compactor.compact(board, mechanic).isEmpty(),
            )
        }
    }

    @Test
    fun `id tile tetap terlacak setelah bergeser`() {
        val board = Board()
        val tracked = Tile(id = 99, kind = 7)
        board[cellIndex(1, 3)] set tracked
        board[cellIndex(4, 3)] set Tile(id = 100, kind = 8)

        Compactor.compact(board, Mechanic.DOWN)

        assertEquals(cellIndex(6, 3), board.indexOfTile(99))
        assertEquals(tracked, board[board.indexOfTile(99)])
    }
}
