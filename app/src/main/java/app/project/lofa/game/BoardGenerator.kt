package app.project.lofa.game

import kotlin.random.Random

/** Membuat papan awal dan mengacak papan. */
object BoardGenerator {

    private const val MAX_ATTEMPTS = 300

    /**
     * Papan penuh 128 tile: [hammerPairsForLevel] pasang Palu + pasangan tile biasa yang dibagi
     * rata ke 24 jenis (selalu genap per jenis). Diulang sampai ada minimal satu pasangan valid.
     */
    fun generate(level: Int, random: Random = Random.Default): Board {
        val hammerPairs = hammerPairsForLevel(level)
        repeat(MAX_ATTEMPTS) {
            val board = place(buildTiles(hammerPairs, random), random)
            if (PathFinder.findAnyPair(board) != null) return board
        }
        error("tidak berhasil membuat papan yang bisa dimainkan")
    }

    internal fun buildTiles(hammerPairs: Int, random: Random): List<Tile> {
        val tiles = ArrayList<Tile>(CELL_COUNT)
        var nextId = 0
        repeat(hammerPairs * 2) { tiles += Tile(nextId++, HAMMER_KIND) }

        val regularPairs = PAIR_COUNT - hammerPairs
        val base = regularPairs / REGULAR_KINDS
        val extra = regularPairs % REGULAR_KINDS
        val kinds = (0 until REGULAR_KINDS).shuffled(random)
        for ((order, kind) in kinds.withIndex()) {
            val pairs = base + if (order < extra) 1 else 0
            repeat(pairs * 2) { tiles += Tile(nextId++, kind) }
        }
        check(tiles.size == CELL_COUNT)
        return tiles
    }

    private fun place(tiles: List<Tile>, random: Random): Board {
        val board = Board()
        val shuffled = tiles.shuffled(random)
        for (i in 0 until CELL_COUNT) board[i] = shuffled[i]
        return board
    }

    /**
     * Acak posisi tile yang tersisa di sel yang sedang terisi (PRD §4.8: tetap terkompaksi).
     * Mengembalikan true dan mengubah [board] bila ada susunan dengan minimal satu pasangan valid;
     * false (papan tak berubah) bila tidak ditemukan.
     */
    fun shuffleInPlace(board: Board, random: Random = Random.Default): Boolean {
        val cells = board.occupied()
        if (cells.size < 2) return false
        val tiles = cells.map { board[it]!! }
        repeat(MAX_ATTEMPTS) {
            val candidate = board.copy()
            val order = tiles.shuffled(random)
            for ((i, cell) in cells.withIndex()) candidate[cell] = order[i]
            if (PathFinder.findAnyPair(candidate) != null) {
                for ((i, cell) in cells.withIndex()) board[cell] = order[i]
                return true
            }
        }
        return false
    }
}
