package app.project.lofa.game

/** Grid 16×8 yang bisa diubah. Sel kosong = null. Indeks linear = row * 16 + col. */
class Board private constructor(private val cells: Array<app.project.lofa.game.Tile?>) {

    constructor() : this(arrayOfNulls<app.project.lofa.game.Tile>(_root_ide_package_.app.project.lofa.game.CELL_COUNT))

    operator fun get(index: Int): app.project.lofa.game.Tile? = cells[index]
    operator fun set(index: Int, tile: app.project.lofa.game.Tile?) {
        cells[index] = tile
    }

    fun at(row: Int, col: Int): app.project.lofa.game.Tile? = cells[_root_ide_package_.app.project.lofa.game.cellIndex(
        row,
        col
    )]

    val tileCount: Int get() = cells.count { it != null }
    val isEmpty: Boolean get() = cells.all { it == null }

    fun copy(): Board = Board(cells.copyOf())

    /** Salinan tak-berubah untuk UI. */
    fun snapshot(): List<app.project.lofa.game.Tile?> = cells.toList()

    fun indexOfTile(id: Int): Int = cells.indexOfFirst { it?.id == id }

    /** Indeks semua sel yang terisi. */
    fun occupied(): List<Int> = cells.indices.filter { cells[it] != null }
}
