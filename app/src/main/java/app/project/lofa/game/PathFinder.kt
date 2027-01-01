package app.project.lofa.game

import java.util.ArrayDeque

/**
 * Mencari jalur antara dua tile (PRD §4.1): garis lurus horizontal/vertikal, ≤ [maxTurns] belokan,
 * tidak melewati tile lain. Jalur boleh keluar dari papan (ruang 1 sel di sekeliling papan).
 */
object PathFinder {

    private const val H = BOARD_ROWS + 2
    private const val W = BOARD_COLS + 2
    private val DR = intArrayOf(-1, 0, 1, 0)
    private val DC = intArrayOf(0, 1, 0, -1)

    /** Jalur dengan belokan paling sedikit, atau null bila tidak ada. Tidak mengecek jenis tile. */
    fun find(board: Board, from: Int, to: Int, maxTurns: Int = MAX_TURNS): Path? {
        if (from == to) return null
        val startR = rowOf(from) + 1
        val startC = colOf(from) + 1
        val endR = rowOf(to) + 1
        val endC = colOf(to) + 1

        fun free(pr: Int, pc: Int): Boolean {
            val r = pr - 1
            val c = pc - 1
            return r < 0 || r >= BOARD_ROWS || c < 0 || c >= BOARD_COLS || board.at(r, c) == null
        }

        fun state(pr: Int, pc: Int, d: Int) = (pr * W + pc) * 4 + d

        val inf = Int.MAX_VALUE
        val dist = IntArray(H * W * 4) { inf }
        val parent = IntArray(H * W * 4) { -1 }
        val visited = BooleanArray(H * W * 4)
        val deque = ArrayDeque<Int>()

        for (d in 0 until 4) {
            val npr = startR + DR[d]
            val npc = startC + DC[d]
            if (npr < 0 || npr >= H || npc < 0 || npc >= W) continue
            if (npr == endR && npc == endC) {
                return Path(listOf(Cell(startR - 1, startC - 1), Cell(endR - 1, endC - 1)))
            }
            if (!free(npr, npc)) continue
            val ns = state(npr, npc, d)
            dist[ns] = 0
            parent[ns] = state(startR, startC, d)
            deque.add(ns)
        }

        var bestTurns = inf
        var bestFrom = -1

        while (deque.isNotEmpty()) {
            val s = deque.pollFirst()
            if (visited[s]) continue
            visited[s] = true

            val d = s % 4
            val cell = s / 4
            val pr = cell / W
            val pc = cell % W
            val cur = dist[s]

            for (nd in 0 until 4) {
                if (nd == (d + 2) % 4) continue
                val turns = cur + if (nd == d) 0 else 1
                if (turns > maxTurns) continue
                val npr = pr + DR[nd]
                val npc = pc + DC[nd]
                if (npr < 0 || npr >= H || npc < 0 || npc >= W) continue
                if (npr == endR && npc == endC) {
                    if (turns < bestTurns) {
                        bestTurns = turns
                        bestFrom = s
                    }
                    continue
                }
                if (!free(npr, npc)) continue
                val ns = state(npr, npc, nd)
                if (turns < dist[ns]) {
                    dist[ns] = turns
                    parent[ns] = s
                    if (nd == d) deque.addFirst(ns) else deque.addLast(ns)
                }
            }
        }
        if (bestFrom < 0) return null

        val cellsRev = ArrayList<Cell>()
        cellsRev += Cell(endR - 1, endC - 1)
        var curState = bestFrom
        while (curState != -1) {
            val cell = curState / 4
            cellsRev += Cell(cell / W - 1, cell % W - 1)
            curState = parent[curState]
        }
        val cells = cellsRev.reversed()
        val points = ArrayList<Cell>()
        points += cells.first()
        for (i in 1 until cells.size - 1) {
            val a = cells[i - 1]
            val b = cells[i]
            val c = cells[i + 1]
            val dir1 = (b.row - a.row) to (b.col - a.col)
            val dir2 = (c.row - b.row) to (c.col - b.col)
            if (dir1 != dir2) points += b
        }
        points += cells.last()
        return Path(points)
    }

    /** True bila dua tile (indeks sel) bisa dicocokkan: jenis sama dan ada jalur valid. */
    fun canMatch(board: Board, a: Int, b: Int): Boolean {
        val ta = board[a] ?: return false
        val tb = board[b] ?: return false
        return ta.kind == tb.kind && find(board, a, b) != null
    }

    /** Pasangan valid pertama yang ditemukan (indeks sel), atau null. */
    fun findAnyPair(board: Board): Pair<Int, Int>? {
        val byKind = HashMap<Int, MutableList<Int>>()
        for (i in 0 until CELL_COUNT) {
            val t = board[i] ?: continue
            byKind.getOrPut(t.kind) { ArrayList() } += i
        }
        for (list in byKind.values) {
            for (i in 0 until list.size) {
                for (j in i + 1 until list.size) {
                    if (find(board, list[i], list[j]) != null) return list[i] to list[j]
                }
            }
        }
        return null
    }
}
