package lat.pam.oknet.game

import kotlin.random.Random

/** Pasangan tambahan yang ikut terhapus akibat efek match tile Palu. */
data class BonusRemovedPair(
    val first: Tile,
    val second: Tile,
    val firstIndex: Int,
    val secondIndex: Int,
)

/** Hasil satu tap pada papan. */
sealed interface TapResult {
    /** Tap diabaikan (sel kosong). */
    data object Ignored : TapResult

    /** Tile dipilih (pilihan sebelumnya, bila ada, tidak ada). */
    data class Selected(val tileId: Int) : TapResult

    /** Tile yang sama diketuk lagi → batal pilih. */
    data class Deselected(val tileId: Int) : TapResult

    /** Pasangan tidak valid: kedua tile tidak terpilih. */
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
        val bonusPair: BonusRemovedPair? = null,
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

        // Match: hapus, beri skor, bonus palu, lalu kompaksi.
        val gained = if (first.isHammer) SCORE_HAMMER_MATCH else SCORE_MATCH
        score += gained
        pairsMatched++
        if (first.isHammer) hammerPairsMatched++
        board[firstIndex] = null
        board[index] = null

        val bonusPair = if (first.isHammer) pickBonusPair(board, random) else null
        if (bonusPair != null) {
            board[bonusPair.firstIndex] = null
            board[bonusPair.secondIndex] = null
            pairsMatched++
            if (bonusPair.first.isHammer) hammerPairsMatched++
        }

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
            bonusPair = bonusPair,
        )
    }

    private fun pickBonusPair(board: Board, random: Random): BonusRemovedPair? {
        val byKind = HashMap<Int, MutableList<Int>>()
        for (i in 0 until CELL_COUNT) {
            val t = board[i] ?: continue
            byKind.getOrPut(t.kind) { ArrayList() } += i
        }
        // Utamakan pasangan biasa; pakai pasangan palu lain hanya jika tersisa palu saja.
        val regularKinds = byKind.filter { (kind, list) -> kind != HAMMER_KIND && list.size >= 2 }.keys.toList()
        val candidateKinds = if (regularKinds.isNotEmpty()) {
            regularKinds
        } else {
            byKind.filter { (_, list) -> list.size >= 2 }.keys.toList()
        }
        if (candidateKinds.isEmpty()) return null

        val chosenKind = candidateKinds.random(random)
        val indices = byKind.getValue(chosenKind).shuffled(random)
        val i1 = indices[0]
        val i2 = indices[1]
        return BonusRemovedPair(
            first = board[i1]!!,
            second = board[i2]!!,
            firstIndex = i1,
            secondIndex = i2,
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
