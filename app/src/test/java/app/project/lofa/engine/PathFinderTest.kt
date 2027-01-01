package app.project.lofa.game

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PathFinderTest {

    @Test
    fun `jalur lurus horizontal dan vertikal valid`() {
        val board = Board()
        board[cellIndex(1, 1)] = Tile(1, 0)
        board[cellIndex(1, 4)] = Tile(2, 0)
        board[cellIndex(2, 1)] = Tile(3, 1)
        board[cellIndex(5, 1)] = Tile(4, 1)

        val horizontal = PathFinder.find(board, cellIndex(1, 1), cellIndex(1, 4))
        assertNotNull(horizontal)
        assertEquals(0, horizontal!!.turns)

        val vertical = PathFinder.find(board, cellIndex(2, 1), cellIndex(5, 1))
        assertNotNull(vertical)
        assertEquals(0, vertical!!.turns)
    }

    @Test
    fun `jalur 1 belokan bentuk L valid`() {
        val board = Board()
        board[cellIndex(2, 2)] = Tile(1, 0)
        board[cellIndex(4, 5)] = Tile(2, 0)

        val path = PathFinder.find(board, cellIndex(2, 2), cellIndex(4, 5))
        assertNotNull(path)
        assertEquals(1, path!!.turns)
    }

    @Test
    fun `jalur 2 belokan valid saat kedua sudut L terhalang`() {
        val board = Board()
        board[cellIndex(2, 2)] = Tile(1, 0)
        board[cellIndex(4, 4)] = Tile(2, 0)
        board[cellIndex(2, 4)] = Tile(3, 5)
        board[cellIndex(4, 2)] = Tile(4, 5)

        val path = PathFinder.find(board, cellIndex(2, 2), cellIndex(4, 4))
        assertNotNull(path)
        assertEquals(2, path!!.turns)
    }

    @Test
    fun `jalur 3 belokan valid`() {
        val board = Board()
        board[cellIndex(2, 2)] = Tile(1, 0)
        board[cellIndex(4, 5)] = Tile(2, 0)
        // Paksa lewat (2,3) -> (3,3) -> (3,5) -> (4,5) dan tutup jalur <= 2 belokan
        board[cellIndex(1, 2)] = Tile(3, 5)
        board[cellIndex(2, 1)] = Tile(4, 5)
        board[cellIndex(3, 2)] = Tile(5, 5)
        board[cellIndex(2, 4)] = Tile(6, 5)
        board[cellIndex(1, 3)] = Tile(7, 5)
        board[cellIndex(4, 4)] = Tile(8, 5)

        val path = PathFinder.find(board, cellIndex(2, 2), cellIndex(4, 5), maxTurns = 3)
        assertNotNull(path)
        assertEquals(3, path!!.turns)
    }

    @Test
    fun `jalur lewat tepi luar padded border valid`() {
        val board = Board()
        board[cellIndex(0, 2)] = Tile(1, 0)
        board[cellIndex(0, 5)] = Tile(2, 0)
        // Tutup semua jalan dalam agar wajib lewat baris -1 (luar papan)
        board[cellIndex(0, 1)] = Tile(3, 5)
        board[cellIndex(0, 3)] = Tile(4, 5)
        board[cellIndex(0, 4)] = Tile(5, 5)
        board[cellIndex(0, 6)] = Tile(6, 5)
        board[cellIndex(1, 2)] = Tile(7, 5)
        board[cellIndex(1, 5)] = Tile(8, 5)

        val path = PathFinder.find(board, cellIndex(0, 2), cellIndex(0, 5))
        assertNotNull(path)
        assertEquals(2, path!!.turns)
        assertTrue(path.points.any { it.row == -1 })
    }

    @Test
    fun `jalur terkurung dan jalur lebih dari 3 belokan ditolak`() {
        // Kasus 1: terkurung total
        val blocked = Board()
        blocked[cellIndex(2, 2)] = Tile(1, 0)
        blocked[cellIndex(2, 5)] = Tile(2, 0)
        blocked[cellIndex(1, 2)] = Tile(3, 5)
        blocked[cellIndex(3, 2)] = Tile(4, 5)
        blocked[cellIndex(2, 1)] = Tile(5, 5)
        blocked[cellIndex(2, 3)] = Tile(6, 5)

        assertNull(PathFinder.find(blocked, cellIndex(2, 2), cellIndex(2, 5)))
        assertFalse(PathFinder.canMatch(blocked, cellIndex(2, 2), cellIndex(2, 5)))

        // Kasus 2: terhubung tapi butuh > 3 belokan
        val maze = Board()
        maze[cellIndex(2, 2)] = Tile(1, 0)
        maze[cellIndex(4, 6)] = Tile(2, 0)
        maze[cellIndex(1, 2)] = Tile(3, 5)
        maze[cellIndex(2, 1)] = Tile(4, 5)
        maze[cellIndex(3, 2)] = Tile(5, 5)
        maze[cellIndex(1, 3)] = Tile(6, 5)
        maze[cellIndex(2, 4)] = Tile(7, 5)
        for (r in 0 until BOARD_ROWS) {
            maze[cellIndex(r, 4)] = Tile(100 + r, 5)
        }
        // Tujuan hanya bisa dimasuki dari atas (3,6)
        maze[cellIndex(5, 6)] = Tile(8, 5)
        maze[cellIndex(4, 5)] = Tile(9, 5)
        maze[cellIndex(4, 7)] = Tile(10, 5)

        assertNull(PathFinder.find(maze, cellIndex(2, 2), cellIndex(4, 6)))
    }

    @Test
    fun `tap invalid membatalkan pilihan tile pertama`() {
        val board = Board()
        board[cellIndex(1, 1)] = Tile(1, 0)
        board[cellIndex(1, 2)] = Tile(2, 1) // beda jenis
        board[cellIndex(1, 4)] = Tile(3, 0) // jenis sama dengan tile 1, tapi terhalang tile 2? (cek lewat tepi masih bisa)
        // Kurung tile 4 supaya jalur dari tile 1 terhalang total
        board[cellIndex(4, 4)] = Tile(4, 0)
        board[cellIndex(3, 4)] = Tile(5, 5)
        board[cellIndex(5, 4)] = Tile(6, 5)
        board[cellIndex(4, 3)] = Tile(7, 5)
        board[cellIndex(4, 5)] = Tile(8, 5)

        val session = GameSession(level = 1, initialBoard = board)

        val first = session.tap(cellIndex(1, 1))
        assertEquals(TapResult.Selected(1), first)
        assertEquals(1, session.selectedId)

        // Beda jenis -> Invalid, pilihan tile pertama (id=1) dibatalkan
        val diffKind = session.tap(cellIndex(1, 2))
        assertEquals(TapResult.Invalid(1, 2), diffKind)
        assertNull(session.selectedId)

        // Pilih ulang tile 1, lalu coba pasangan terhalang -> Invalid, pilihan dibatalkan
        assertEquals(TapResult.Selected(1), session.tap(cellIndex(1, 1)))
        assertEquals(1, session.selectedId)

        val blockedPath = session.tap(cellIndex(4, 4))
        assertEquals(TapResult.Invalid(1, 4), blockedPath)
        assertNull(session.selectedId)
    }
}
