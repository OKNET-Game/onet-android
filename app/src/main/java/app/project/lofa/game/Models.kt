package app.project.lofa.game

/** Papan 16 kolom × 8 baris = 128 tile = 64 pasangan, di semua level (PRD §4.7). */
const val BOARD_COLS = 16
const val BOARD_ROWS = 8
const val CELL_COUNT = BOARD_COLS * BOARD_ROWS
const val PAIR_COUNT = CELL_COUNT / 2

/** Jenis tile Palu. Tile biasa memakai 0 until [REGULAR_KINDS]. */
const val HAMMER_KIND = -1
const val REGULAR_KINDS = 24

const val SCORE_MATCH = 20
const val SCORE_HAMMER_MATCH = 40

/** Aturan jalur (PRD §4.1): ≤ 3 belokan. Onet klasik memakai 2; ubah konstanta ini bila PRD direvisi. */
const val MAX_TURNS = 2

/** Satu tile di papan. [id] unik per tile selama satu level (tidak berubah saat tile bergerak). */
data class Tile(val id: Int, val kind: Int) {
    val isHammer: Boolean get() = kind == HAMMER_KIND
}

/** Posisi sel. Baris/kolom boleh -1 atau [BOARD_ROWS]/[BOARD_COLS] (ruang jalur di luar papan). */
data class Cell(val row: Int, val col: Int)

/** Jalur penghubung dua tile: titik awal, titik-titik belokan, titik akhir. */
data class Path(val points: List<Cell>) {
    val turns: Int get() = (points.size - 2).coerceAtLeast(0)
}

/** Perpindahan satu tile akibat kompaksi (indeks sel linear row*COLS+col). */
data class TileMove(val tile: Tile, val from: Int, val to: Int)

fun cellIndex(row: Int, col: Int) = row * BOARD_COLS + col
fun rowOf(index: Int) = index / BOARD_COLS
fun colOf(index: Int) = index % BOARD_COLS

/** Mekanik gerak 10 level (PRD §4.8 / §8). */
enum class Mechanic {
    STILL,
    DOWN,
    UP,
    RIGHT,
    LEFT,
    SPLIT_LEFT_RIGHT,   // baris 1–4 → kanan, baris 5–8 → kiri
    SPLIT_UP_DOWN,      // kolom 1–8 → atas, kolom 9–16 → bawah
    CONVERGE_HORIZONTAL, // kiri → kanan & kanan → kiri, menuju garis tengah vertikal
    CONVERGE_VERTICAL,   // atas → bawah & bawah → atas, menuju garis tengah horizontal
    DIAGONAL_UP_RIGHT;

    companion object {
        fun forLevel(level: Int): Mechanic = when (level) {
            1 -> STILL
            2 -> DOWN
            3 -> UP
            4 -> RIGHT
            5 -> LEFT
            6 -> SPLIT_LEFT_RIGHT
            7 -> SPLIT_UP_DOWN
            8 -> CONVERGE_HORIZONTAL
            9 -> CONVERGE_VERTICAL
            10 -> DIAGONAL_UP_RIGHT
            else -> throw IllegalArgumentException("level $level di luar 1..10")
        }
    }
}

/** Pasangan Palu per level: 1 untuk level 1–7, 2 untuk level 8–10 (PRD §8). */
fun hammerPairsForLevel(level: Int): Int = if (level <= 7) 1 else 2
