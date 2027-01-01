package app.project.lofa.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.collections.get
import kotlin.random.Random

class BoardGeneratorTest {

    @Test
    fun `generate 100x untuk tema default dan custom tanpa tile ganjil`() {
        val themeSizes = listOf(8, 12, 17, 24) // Mencakup tema custom (8..24) dan default (24)
        val levels = (1..10).toList()

        repeat(100) { iteration ->
            val themeSize = themeSizes[iteration % themeSizes.size]
            val level = levels[iteration % levels.size]
            val themeImages = (1..themeSize).map { "img_$it" }

            val board = BoardGenerator.generate(
                level = level,
                themeImageIds = themeImages,
                random = Random(iteration)
            )

            // 1. Cek dimensi matriks 10 baris x 18 kolom
            assertEquals(10, board.size)
            board.forEach { row -> assertEquals(18, row.size) }

            // 2. Cek padded border luar (baris 0, baris 9, kolom 0, kolom 17) harus null
            for (col in 0 until 18) {
                assertNull(board[0][col])
                assertNull(board[9][col])
            }
            for (row in 0 until 10) {
                assertNull(board[row][0])
                assertNull(board[row][17])
            }

            // 3. Cek area dalam 8x16 terisi penuh 128 tile
            val innerTiles = mutableListOf<Tile>()
            for (row in 1..8) {
                for (col in 1..16) {
                    val tile = board[row][col]
                    assertNotNull("Tile di ($row, $col) tidak boleh null", tile)
                    innerTiles.add(tile!!)
                }
            }
            assertEquals(128, innerTiles.size)

            // 4. Cek jumlah tile Palu sesuai level (L1-7 = 2 tile, L8-10 = 4 tile)
            val expectedHammerCount = if (level in 1..7) 2 else 4
            val actualHammerCount = innerTiles.count { it.isHammer }
            assertEquals(expectedHammerCount, actualHammerCount)

            // 5. Cek setiap tipe tile berjumlah GENAP (tidak ada tile jomblo)
            val groupedByType = innerTiles.groupBy { it.typeId }
            groupedByType.forEach { (typeId, tiles) ->
                assertTrue(
                    "Tile $typeId berjumlah ganjil (${tiles.size}) pada iterasi $iteration",
                    tiles.size % 2 == 0
                )
            }
        }
    }
}