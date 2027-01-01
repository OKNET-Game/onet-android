package app.project.lofa.game

import kotlin.random.Random

/** Hasil satu tap pada papan. */
sealed interface TapResult {
    /** Tap diabaikan (sel kosong). */
    data object Ignored : TapResult

    /** Tile dipilih (pilihan sebelumnya, bila ada, tidak ada). */
    data class Selected(val tileId: Int) : TapResult

    /** Tile yang sama diketuk lagi → batal pilih. */
    data class Deselected(val tileId: Int) : TapResult

<<<<<<< HEAD:app/src/main/java/app/project/lofa/game/GameSession.kt
    /** Pasangan tidak valid: pilihan tile pertama direset. */
=======
    /** Pasangan tidak valid: pilihan dibatalkan (tidak ada tile terpilih). */
>>>>>>> 5c473f60e3974ee2602069e367b823bf438576bc:app/src/main/java/lat/pam/oknet/game/GameSession.kt
    data class Invalid(val firstId: Int, val secondId: Int) : TapResult

    /** Pasangan valid sudah dihapus dan papan sudah dikompaksi pada [Matched.boardAfter]. */
    data class Matched(
        val first: Tile,
        val second: Tile,
        val firstIndex: Int,
        val secondIndex: Int,
        val path: Path,
        val gained: Int,
        val moves: List<TileMove>,
        val boardAfter: List<Tile?>,
        val cleared: Boolean,
        /** Papan belum kosong tetapi tidak ada pasangan valid → perlu auto-shuffle. */
        val needsShuffle: Boolean,
    ) : TapResult {
        val isHammer: Boolean get() = first.isHammer
    }
}

sealed interface HintResult {
    data object NoneLeft : HintResult
    /** Tidak ada pasangan valid → perlu auto-shuffle (jatah Hint tidak berkurang). */
    data object NeedsShuffle : HintResult
    data class Show(val firstId: Int, val secondId: Int) : HintResult
}

/**
 * Aturan permainan satu level, tanpa waktu dan tanpa UI. Semua perubahan state terjadi di sini
 * sehingga mudah diuji. Waktu (timer) dikelola oleh pemanggil.
 */
class GameSession(
    val level: Int,
    private val random: Random = Random.Default,
    initialBoard: Board? = null,
) {
    val mechanic: Mechanic = Mechanic.forLevel(level)

    var board: Board = initialBoard ?: BoardGenerator.generate(level, random)
        private set

    var score: Int = 0
        private set
    var hintsLeft: Int = 1
        private set
    var mixLeft: Int = 1
        private set
    var hintsUsed: Int = 0
        private set
    var mixUsed: Int = 0
        private set
    var pairsMatched: Int = 0
        private set
    var hammerPairsMatched: Int = 0
        private set
    val hammerPairsTotal: Int = (0 until CELL_COUNT).count { board[it]?.isHammer == true } / 2
    val hammerPairsLeft: Int get() = (hammerPairsTotal - hammerPairsMatched).coerceAtLeast(0)

    /** Tile terpilih (menurut id, sehingga ikut bergeser saat kompaksi / acak). */
    var selectedId: Int? = null
        private set

    val isCleared: Boolean get() = board.isEmpty

    fun tap(index: Int): TapResult {
        val tile = board[index] ?: return TapResult.Ignored
        val firstId = selectedId
        if (firstId == null) {
            selectedId = tile.id
            return TapResult.Selected(tile.id)
        }
        if (firstId == tile.id) {
            selectedId = null
            return TapResult.Deselected(tile.id)
        }
        val firstIndex = board.indexOfTile(firstId)
        val first = board[firstIndex]!!
        if (first.kind != tile.kind) {
            selectedId = null
            return TapResult.Invalid(firstId, tile.id)
        }
        val path = PathFinder.find(board, firstIndex, index) ?: run {
            selectedId = null
            return TapResult.Invalid(firstId, tile.id)
        }


        // Match: hapus, beri skor (+40 untuk Palu, +20 untuk biasa), lalu kompaksi.
        val gained = if (first.isHammer) SCORE_HAMMER_MATCH else SCORE_MATCH
        score += gained
        pairsMatched++
        if (first.isHammer) hammerPairsMatched++
        board[firstIndex] = null
        board[index] = null

        selectedId = null
        val moves = Compactor.compact(board, mechanic)
        val cleared = board.isEmpty
        val needsShuffle = !cleared && PathFinder.findAnyPair(board) == null
        return TapResult.Matched(
            first = first,
            second = tile,
            firstIndex = firstIndex,
            secondIndex = index,
            path = path,
            gained = gained,
            moves = moves,
            boardAfter = board.snapshot(),
            cleared = cleared,
            needsShuffle = needsShuffle,
        )
    }

    fun hint(): HintResult {
        if (hintsLeft <= 0) return HintResult.NoneLeft
        val pair = PathFinder.findAnyPair(board) ?: return HintResult.NeedsShuffle
        hintsLeft--
        hintsUsed++
        return HintResult.Show(board[pair.first]!!.id, board[pair.second]!!.id)
    }

    /** Acak posisi seluruh tile. Mengembalikan false bila tidak ada susunan valid (level gagal). */
    fun shuffle(): Boolean {
        val ok = BoardGenerator.shuffleInPlace(board, random)
        if (ok) selectedId = null
        return ok
    }

    /** Mix manual: memakai jatah, lalu mengacak. Null bila jatah habis. */
    fun mix(): Boolean? {
        if (mixLeft <= 0) return null
        mixLeft--
        mixUsed++
        return shuffle()
    }
}
