package app.project.lofa.data

/**
 * Snapshot progres level lokal (tanpa dependensi Android) agar mudah diuji unit test.
 */
data class LevelProgressSnapshot(
    val unlockedLevel: Int = 1,
    val bestScores: Map<Int, Int> = emptyMap(),
    val cumulativeScore: Int = 0,
)

/** Hasil perhitungan pembaruan progres setelah menang suatu level. */
data class LevelWinUpdate(
    val snapshot: LevelProgressSnapshot,
    val isNewBest: Boolean,
)

/**
 * Aturan pembaruan progres lokal (OK-17):
 * - Level 1 terbuka otomatis.
 * - Menang level N membuka level N+1 (dibatasi sampai [MAX_LEVEL]).
 * - Skor terbaik hanya naik jika skor baru lebih tinggi.
 * - Skor kumulatif selalu bertambah dengan skor kemenangan (≥ 0).
 */
object LevelProgressCalculator {

    const val MAX_LEVEL = 10

    fun initialSnapshot(): LevelProgressSnapshot = LevelProgressSnapshot(
        unlockedLevel = 1,
        bestScores = (1..MAX_LEVEL).associateWith { 0 },
        cumulativeScore = 0,
    )

    fun applyLevelWin(
        current: LevelProgressSnapshot,
        level: Int,
        scoreGained: Int,
    ): LevelWinUpdate {
        val safeLevel = level.coerceIn(1, MAX_LEVEL)
        val safeScore = scoreGained.coerceAtLeast(0)
        val oldBest = (current.bestScores[safeLevel] ?: 0).coerceAtLeast(0)
        val isNewBest = safeScore > oldBest

        val updatedBestScores = current.bestScores.toMutableMap().apply {
            put(safeLevel, if (isNewBest) safeScore else oldBest)
        }
        val currentUnlocked = current.unlockedLevel.coerceIn(1, MAX_LEVEL)
        val nextUnlocked = if (safeLevel >= currentUnlocked && safeLevel < MAX_LEVEL) {
            safeLevel + 1
        } else {
            currentUnlocked
        }
        val nextCumulative = current.cumulativeScore.coerceAtLeast(0) + safeScore

        return LevelWinUpdate(
            snapshot = LevelProgressSnapshot(
                unlockedLevel = nextUnlocked,
                bestScores = updatedBestScores,
                cumulativeScore = nextCumulative,
            ),
            isNewBest = isNewBest,
        )
    }
}
