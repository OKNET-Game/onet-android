package lat.pam.oknet.game

/** Grid 16×8 yang bisa diubah. Sel kosong = null. Indeks linear = row * 16 + col. */
class Board private constructor(private val cells: Array<Tile?>) {

    constructor() : this(arrayOfNulls<Tile>(CELL_COUNT))

    operator fun get(index: Int): Tile? = cells[index]
    operator fun set(index: Int, tile: Tile?) {
        cells[index] = tile
    }

    fun at(row: Int, col: Int): Tile? = cells[cellIndex(row, col)]

    val tileCount: Int get() = cells.count { it != null }
    val isEmpty: Boolean get() = cells.all { it == null }

    fun copy(): Board = Board(cells.copyOf())

    /** Salinan tak-berubah untuk UI. */
    fun snapshot(): List<Tile?> = cells.toList()

    fun indexOfTile(id: Int): Int = cells.indexOfFirst { it?.id == id }

    /** Indeks semua sel yang terisi. */
    fun occupied(): List<Int> = cells.indices.filter { cells[it] != null }
}
