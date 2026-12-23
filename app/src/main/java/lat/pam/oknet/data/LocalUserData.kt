package lat.pam.oknet.data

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
    val activeThemeId: String,
    val activeThemeName: String,
    val soundEnabled: Boolean,
    val musicEnabled: Boolean,
    val vibrationEnabled: Boolean = true,
    val hammerTooltipShown: Boolean = false
)
