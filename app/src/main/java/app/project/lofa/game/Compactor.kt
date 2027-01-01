package app.project.lofa.game

/**
 * Kompaksi tile sesuai mekanik level (PRD §4.8): tile tidak pernah keluar papan; setelah match,
 * tile bergeser ke arah mekanik sampai terhalang tile lain atau tepi. Urutan relatif dalam satu
 * garis dipertahankan, sehingga tile yang lebih dekat tujuan selalu lebih dulu.
 */
object Compactor {

    /** Terapkan kompaksi pada [board]. Mengembalikan perpindahan bersih tiap tile yang bergeser. */
    fun compact(board: Board, mechanic: Mechanic): List<TileMove> {
        if (mechanic == Mechanic.STILL) return emptyList()
        val before = HashMap<Int, Int>() // tile id -> indeks awal
        for (i in 0 until CELL_COUNT) board[i]?.let { before[it.id] = i }

        when (mechanic) {
            Mechanic.STILL -> Unit
            Mechanic.DOWN -> for (c in 0 until BOARD_COLS) packColumn(board, c, 0, BOARD_ROWS - 1, towardBottom = true)
            Mechanic.UP -> for (c in 0 until BOARD_COLS) packColumn(board, c, 0, BOARD_ROWS - 1, towardBottom = false)
            Mechanic.RIGHT -> for (r in 0 until BOARD_ROWS) packRow(board, r, 0, BOARD_COLS - 1, towardRight = true)
            Mechanic.LEFT -> for (r in 0 until BOARD_ROWS) packRow(board, r, 0, BOARD_COLS - 1, towardRight = false)
            Mechanic.SPLIT_LEFT_RIGHT -> for (r in 0 until BOARD_ROWS) {
                packRow(board, r, 0, BOARD_COLS - 1, towardRight = r < BOARD_ROWS / 2)
            }
            Mechanic.SPLIT_UP_DOWN -> for (c in 0 until BOARD_COLS) {
                packColumn(board, c, 0, BOARD_ROWS - 1, towardBottom = c >= BOARD_COLS / 2)
            }
            Mechanic.CONVERGE_HORIZONTAL -> for (r in 0 until BOARD_ROWS) {
                packRow(board, r, 0, BOARD_COLS / 2 - 1, towardRight = true)
                packRow(board, r, BOARD_COLS / 2, BOARD_COLS - 1, towardRight = false)
            }
            Mechanic.CONVERGE_VERTICAL -> for (c in 0 until BOARD_COLS) {
                packColumn(board, c, 0, BOARD_ROWS / 2 - 1, towardBottom = true)
                packColumn(board, c, BOARD_ROWS / 2, BOARD_ROWS - 1, towardBottom = false)
            }
            Mechanic.DIAGONAL_UP_RIGHT -> packDiagonal(board)
        }

        val moves = ArrayList<TileMove>()
        for (i in 0 until CELL_COUNT) {
            val t = board[i] ?: continue
            val from = before.getValue(t.id)
            if (from != i) moves += TileMove(t, from, i)
        }
        return moves
    }

    /** Dorong tile di baris [row] antara kolom [c0]..[c1] ke ujung kanan/kiri, urutan terjaga. */
    private fun packRow(board: Board, row: Int, c0: Int, c1: Int, towardRight: Boolean) {
        val line = if (towardRight) (c1 downTo c0) else (c0..c1)
        pack(board, line.map { cellIndex(row, it) })
    }

    private fun packColumn(board: Board, col: Int, r0: Int, r1: Int, towardBottom: Boolean) {
        val line = if (towardBottom) (r1 downTo r0) else (r0..r1)
        pack(board, line.map { cellIndex(it, col) })
    }

    /** [line] diurut dari ujung tujuan ke ujung asal; tile dipadatkan ke awal daftar. */
    private fun pack(board: Board, line: List<Int>) {
        var write = 0
        for (i in line.indices) {
            val t = board[line[i]] ?: continue
            if (i != write) {
                board[line[write]] = t
                board[line[i]] = null
            }
            write++
        }
    }

    /**
     * Diagonal atas-kanan: tiap tile maju selangkah (baris-1, kolom+1) selama sel tujuan kosong dan
     * di dalam papan. Tile yang paling dekat pojok atas-kanan diproses lebih dulu agar yang di
     * belakangnya bisa menyusul. Diulang sampai tidak ada yang bergerak.
     */
    private fun packDiagonal(board: Board) {
        var moved: Boolean
        do {
            moved = false
            val order = board.occupied().sortedBy { rowOf(it) + (BOARD_COLS - 1 - colOf(it)) }
            for (idx in order) {
                val r = rowOf(idx)
                val c = colOf(idx)
                if (r == 0 || c == BOARD_COLS - 1) continue
                val target = cellIndex(r - 1, c + 1)
                if (board[target] == null) {
                    board[target] = board[idx]
                    board[idx] = null
                    moved = true
                }
            }
        } while (moved)
    }
}
