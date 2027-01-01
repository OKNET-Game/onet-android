package app.project.lofa.engine

import kotlin.random.Random

/**
 * Representasi satu sel pada papan 18x10 (10 baris x 18 kolom).
 * null = sel kosong / padded border luar.
 */
data class Tile(
    val id: Int,          // ID unik tiap instance tile di papan (0..127)
    val typeId: String,   // ID gambar tema (mis. "tile_default_01" atau URI custom) atau "HAMMER"
    val isHammer: Boolean = false
)

object BoardGenerator {
    const val INNER_ROWS = 8
    const val INNER_COLS = 16
    const val TOTAL_TILES = INNER_ROWS * INNER_COLS // 128 tile (64 pasang)

    const val PADDED_ROWS = INNER_ROWS + 2 // 10 baris (indeks 0..9)
    const val PADDED_COLS = INNER_COLS + 2 // 18 kolom (indeks 0..17)

    const val HAMMER_TYPE_ID = "TILE_HAMMER"

    /**
     * Menghasilkan matrix 10x18 (18 kolom x 10 baris) dengan padded border 1 lapis bernilai null.
     *
     * @param level Nomor level (1..10). L1-7 mendapat 1 pasang Palu; L8-10 mendapat 2 pasang Palu.
     * @param themeImageIds Daftar ID gambar tema aktif (minimal 8, maksimal 24 gambar).
     * @param random Instance Random (bisa di-inject seed-nya untuk keperluan unit test).
     */
    fun generate(
        level: Int,
        themeImageIds: List<String>,
        random: Random = Random.Default
    ): Array<Array<app.project.lofa.engine.Tile?>> {
        require(level in 1..10) { "Level harus berada di rentang 1..10" }
        require(themeImageIds.size in 8..24) {
            "Tema harus memiliki 8 sampai 24 gambar, saat ini: ${themeImageIds.size}"
        }

        val hammerPairs = if (level in 1..7) 1 else 2
        val totalPairs = TOTAL_TILES / 2 // 64 pasang
        val regularPairs = totalPairs - hammerPairs

        val tilePool = mutableListOf<app.project.lofa.engine.Tile>()
        var nextId = 0

        // 1. Tambahkan pasangan Tile Palu
        repeat(hammerPairs) {
            repeat(2) {
                tilePool.add(
                    _root_ide_package_.app.project.lofa.engine.Tile(
                        id = nextId++,
                        typeId = HAMMER_TYPE_ID,
                        isHammer = true
                    )
                )
            }
        }

        // 2. Distribusikan sisa pasangan secara merata ke gambar tema aktif
        val shuffledTheme = themeImageIds.shuffled(random)
        for (pairIndex in 0 until regularPairs) {
            val imageId = shuffledTheme[pairIndex % shuffledTheme.size]
            repeat(2) {
                tilePool.add(
                    _root_ide_package_.app.project.lofa.engine.Tile(
                        id = nextId++,
                        typeId = imageId,
                        isHammer = false
                    )
                )
            }
        }

        // 3. Acak urutan seluruh 128 tile
        tilePool.shuffle(random)

        // 4. Masukkan ke grid 10x18 (area dalam baris 1..8, kolom 1..16; border luar tetap null)
        val board = Array(PADDED_ROWS) { arrayOfNulls<app.project.lofa.engine.Tile>(PADDED_COLS) }
        var poolIndex = 0

        for (row in 1..INNER_ROWS) {
            for (col in 1..INNER_COLS) {
                board[row][col] = tilePool[poolIndex++]
            }
        }

        return board
    }
}