package app.project.lofa.data

import app.project.lofa.BuildConfig

/**
 * Representasi data pengguna lokal (guest-first) yang disimpan di DataStore.
 */
data class LocalUserData(
    val localId: String,
    val nickname: String,
    val isGuest: Boolean,
    val cumulativeScore: Int,
    val unlockedLevel: Int,
    val bestScores: Map<Int, Int> = emptyMap(),
    val hammerMatchedByLevel: Map<Int, Int> = emptyMap(),
    val timeRemainingByLevel: Map<Int, Int> = emptyMap(),
    val pendingSyncLevels: Set<Int> = emptySet(),
    val activeThemeId: String,
    val activeThemeName: String,
    val soundEnabled: Boolean,
    val musicEnabled: Boolean,
    val vibrationEnabled: Boolean = true,
    val hammerTooltipShown: Boolean = false,
    val accessToken: String = "",
    val refreshToken: String = "",
    val expiresAt: Long = 0L,
    val userId: String = "",
    val avatarUrl: String = "",
    val avatarKey: String = "",
    val email: String = "",
    val googleId: String = "",
    val baseUrl: String = DEFAULT_BASE_URL
) {
    companion object {
        val DEFAULT_BASE_URL: String = BuildConfig.DEFAULT_BASE_URL
    }
}
