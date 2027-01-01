package app.project.lofa.data

/**
 * Satu baris skor level di tab Lokal Leaderboard (S11).
 */
data class LocalLeaderboardEntry(
    val rank: Int,
    val level: Int,
    val score: Int,
    val isTopScore: Boolean,
)

/**
 * Ringkasan data untuk layar Leaderboard S11 (tanpa dependensi Android).
 */
data class LocalLeaderboardState(
    val nickname: String,
    val totalScore: Int,
    val highestLevel: Int,
    val isGuest: Boolean,
    val entries: List<LocalLeaderboardEntry>,
) {
    val isEmpty: Boolean get() = totalScore <= 0 && entries.isEmpty()
}

/**
 * Menyusun daftar skor lokal dari [LocalUserData]:
 * - Hanya menyertakan level dengan skor terbaik > 0.
 * - Diurutkan dari skor tertinggi ke terendah (tie-break: nomor level lebih kecil di atas).
 */
object LocalLeaderboardBuilder {

    fun build(userData: LocalUserData?): LocalLeaderboardState {
        if (userData == null) {
            return LocalLeaderboardState(
                nickname = UserPreferencesRepository.DEFAULT_NICKNAME,
                totalScore = 0,
                highestLevel = 1,
                isGuest = true,
                entries = emptyList(),
            )
        }

        val sorted = userData.bestScores.entries
            .filter { (_, score) -> score > 0 }
            .sortedWith(compareByDescending<Map.Entry<Int, Int>> { it.value }.thenBy { it.key })

        val topScore = sorted.firstOrNull()?.value ?: 0
        val entries = sorted.mapIndexed { index, (level, score) ->
            LocalLeaderboardEntry(
                rank = index + 1,
                level = level,
                score = score,
                isTopScore = score == topScore && topScore > 0,
            )
        }

        return LocalLeaderboardState(
            nickname = userData.nickname.ifBlank { UserPreferencesRepository.DEFAULT_NICKNAME },
            totalScore = userData.cumulativeScore.coerceAtLeast(0),
            highestLevel = userData.unlockedLevel.coerceIn(1, UserPreferencesRepository.MAX_LEVEL),
            isGuest = userData.isGuest,
            entries = entries,
        )
    }
}
