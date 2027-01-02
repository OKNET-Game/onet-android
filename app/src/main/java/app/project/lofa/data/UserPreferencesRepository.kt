package app.project.lofa.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import app.project.lofa.data.network.AuthSession
import app.project.lofa.data.network.AuthUser
import app.project.lofa.data.network.LevelProgressItem
import app.project.lofa.data.network.ProgressSummary
import app.project.lofa.theme.CustomThemeRepository
import java.util.UUID

private val Context.oknetDataStore: DataStore<Preferences> by preferencesDataStore(name = "oknet_prefs")

/**
 * Mengelola penyimpanan data lokal pengguna (profil guest, skor, progres level, dan tema aktif).
 */
class UserPreferencesRepository(private val context: Context) {

    private object Keys {
        val LOCAL_ID = stringPreferencesKey("local_id")
        val NICKNAME = stringPreferencesKey("nickname")
        val IS_GUEST = booleanPreferencesKey("is_guest")
        val CUMULATIVE_SCORE = intPreferencesKey("cumulative_score")
        val UNLOCKED_LEVEL = intPreferencesKey("unlocked_level")
        val ACTIVE_THEME_ID = stringPreferencesKey("active_theme_id")
        val ACTIVE_THEME_NAME = stringPreferencesKey("active_theme_name")
        val SOUND_ENABLED = booleanPreferencesKey("sound_enabled")
        val MUSIC_ENABLED = booleanPreferencesKey("music_enabled")
        val VIBRATION_ENABLED = booleanPreferencesKey("vibration_enabled")
        val HAMMER_TOOLTIP_SHOWN = booleanPreferencesKey("hammer_tooltip_shown")

        val ACCESS_TOKEN = stringPreferencesKey("access_token")
        val REFRESH_TOKEN = stringPreferencesKey("refresh_token")
        val EXPIRES_AT = longPreferencesKey("expires_at")
        val USER_ID = stringPreferencesKey("user_id")
        val AVATAR_URL = stringPreferencesKey("avatar_url")
        val AVATAR_KEY = stringPreferencesKey("avatar_key")
        val EMAIL = stringPreferencesKey("email")
        val GOOGLE_ID = stringPreferencesKey("google_id")
        val BASE_URL = stringPreferencesKey("base_url")
        val PENDING_SYNC_LEVELS = stringPreferencesKey("pending_sync_levels")

        fun bestScoreKey(level: Int) = intPreferencesKey("best_score_level_$level")
        fun hammerMatchedKey(level: Int) = intPreferencesKey("hammer_matched_level_$level")
        fun timeRemainingKey(level: Int) = intPreferencesKey("time_remaining_level_$level")
    }

    /**
     * Aliran reaktif data pengguna lokal agar Home, Profil (S12), dan Leaderboard Lokal selalu sinkron.
     */
    val userDataFlow: Flow<LocalUserData> = context.oknetDataStore.data.map { prefs ->
        mapPreferences(prefs)
    }

    /**
     * Memastikan data lokal tersedia saat Splash (S1) dan mengembalikan state pengguna terkini.
     */
    suspend fun loadOrInitialize(): LocalUserData {
        val current = context.oknetDataStore.data.first()
        val resolved = if (current[Keys.LOCAL_ID].isNullOrBlank()) {
            val generatedId = UUID.randomUUID().toString()
            context.oknetDataStore.edit { prefs ->
                prefs[Keys.LOCAL_ID] = generatedId
                prefs[Keys.NICKNAME] = DEFAULT_NICKNAME
                prefs[Keys.IS_GUEST] = true
                prefs[Keys.CUMULATIVE_SCORE] = 0
                prefs[Keys.UNLOCKED_LEVEL] = 1
                prefs[Keys.ACTIVE_THEME_ID] = DEFAULT_THEME_ID
                prefs[Keys.ACTIVE_THEME_NAME] = DEFAULT_THEME_NAME
                prefs[Keys.SOUND_ENABLED] = true
                prefs[Keys.MUSIC_ENABLED] = true
                prefs[Keys.VIBRATION_ENABLED] = true
                prefs[Keys.HAMMER_TOOLTIP_SHOWN] = false
            }
        } else {
            current
        }
        return mapPreferences(resolved)
    }

    /**
     * Menghapus seluruh data lokal (termasuk tema custom) dan mengembalikan pengaturan awal guest.
     */
    suspend fun resetAllData(): LocalUserData {
        AvatarStore.deleteCustom(context)
        _root_ide_package_.app.project.lofa.theme.CustomThemeRepository(context).clearAllThemes()
        context.oknetDataStore.edit { it.clear() }
        return loadOrInitialize()
    }

    /**
     * Menyimpan hasil penyelesaian level (skor terbaik, skor kumulatif, & unlock level berikutnya).
     */
    suspend fun recordLevelResult(
        level: Int,
        scoreGained: Int,
        stars: Int,
        hammerMatched: Int = 0,
        timeRemainingSec: Int = 0
    ): Boolean {
        var isNewBest = false
        context.oknetDataStore.edit { prefs ->
            val currentSnapshot = LevelProgressSnapshot(
                unlockedLevel = (prefs[Keys.UNLOCKED_LEVEL] ?: 1).coerceIn(1, MAX_LEVEL),
                bestScores = (1..MAX_LEVEL).associateWith { lv ->
                    (prefs[Keys.bestScoreKey(lv)] ?: 0).coerceAtLeast(0)
                },
                cumulativeScore = (prefs[Keys.CUMULATIVE_SCORE] ?: 0).coerceAtLeast(0),
            )
            val update = LevelProgressCalculator.applyLevelWin(currentSnapshot, level, scoreGained)
            isNewBest = update.isNewBest

            val safeLevel = level.coerceIn(1, MAX_LEVEL)
            prefs[Keys.bestScoreKey(safeLevel)] = update.snapshot.bestScores[safeLevel] ?: 0
            prefs[Keys.UNLOCKED_LEVEL] = update.snapshot.unlockedLevel
            prefs[Keys.CUMULATIVE_SCORE] = update.snapshot.cumulativeScore
            if (isNewBest || (prefs[Keys.bestScoreKey(safeLevel)] ?: 0) == 0) {
                prefs[Keys.hammerMatchedKey(safeLevel)] = hammerMatched.coerceAtLeast(0)
                prefs[Keys.timeRemainingKey(safeLevel)] = timeRemainingSec.coerceIn(0, 360)
            }
        }
        return isNewBest
    }

    suspend fun applyServerProgress(
        summary: ProgressSummary,
        levels: List<LevelProgressItem>
    ): LocalUserData {
        val byLevel = levels.associateBy { it.level }
        val updated = context.oknetDataStore.edit { prefs ->
            for (lv in 1..MAX_LEVEL) {
                val item = byLevel[lv]
                prefs[Keys.bestScoreKey(lv)] = (item?.bestScore ?: 0).coerceAtLeast(0)
                prefs[Keys.hammerMatchedKey(lv)] = (item?.hammerMatched ?: 0).coerceAtLeast(0)
                prefs[Keys.timeRemainingKey(lv)] = (item?.timeRemaining ?: 0).coerceIn(0, 360)
            }
            val highestFromLevels = levels.maxOfOrNull { it.level } ?: 0
            val highestLevel = maxOf(summary.highestLevel, highestFromLevels).coerceIn(0, MAX_LEVEL)
            prefs[Keys.UNLOCKED_LEVEL] = (highestLevel + 1).coerceIn(1, MAX_LEVEL)
            prefs[Keys.CUMULATIVE_SCORE] = maxOf(
                summary.totalScore,
                levels.sumOf { it.bestScore.coerceAtLeast(0) }
            ).coerceAtLeast(0)
            prefs[Keys.PENDING_SYNC_LEVELS] = ""
        }
        return mapPreferences(updated)
    }

    suspend fun markLevelPendingSync(level: Int) {
        val safeLevel = level.coerceIn(1, MAX_LEVEL)
        context.oknetDataStore.edit { prefs ->
            val current = parsePendingLevels(prefs[Keys.PENDING_SYNC_LEVELS])
            prefs[Keys.PENDING_SYNC_LEVELS] = (current + safeLevel).sorted().joinToString(",")
        }
    }

    suspend fun clearPendingSyncLevel(level: Int) {
        val safeLevel = level.coerceIn(1, MAX_LEVEL)
        context.oknetDataStore.edit { prefs ->
            val current = parsePendingLevels(prefs[Keys.PENDING_SYNC_LEVELS]) - safeLevel
            prefs[Keys.PENDING_SYNC_LEVELS] = current.sorted().joinToString(",")
        }
    }

    /**
     * Memperbarui nickname lokal setelah validasi (3–16 karakter tanpa simbol khusus).
     */
    suspend fun setNickname(rawNickname: String): LocalUserData {
        val validation = NicknameValidator.validate(rawNickname)
        require(validation is NicknameValidationResult.Valid) {
            "Nickname tidak valid: $validation"
        }
        val updated = context.oknetDataStore.edit { prefs ->
            prefs[Keys.NICKNAME] = validation.normalized
        }
        return mapPreferences(updated)
    }

    suspend fun updateUserProfile(nickname: String, avatarUrl: String? = null): LocalUserData {
        val updated = context.oknetDataStore.edit { prefs ->
            if (nickname.isNotBlank()) prefs[Keys.NICKNAME] = nickname
            if (!avatarUrl.isNullOrBlank()) prefs[Keys.AVATAR_URL] = avatarUrl
        }
        return mapPreferences(updated)
    }

    suspend fun setAvatarKey(key: String): LocalUserData {
        val updated = context.oknetDataStore.edit { prefs ->
            prefs[Keys.AVATAR_KEY] = key
        }
        return mapPreferences(updated)
    }

    /**
     * Mengganti tema aktif (ID & nama).
     */
    suspend fun setActiveTheme(themeId: String, themeName: String): LocalUserData {
        val updated = context.oknetDataStore.edit { prefs ->
            prefs[Keys.ACTIVE_THEME_ID] = themeId
            prefs[Keys.ACTIVE_THEME_NAME] = themeName
        }
        return mapPreferences(updated)
    }

    /**
     * Mengganti nama tema aktif (kompatibilitas dialog tema in-game).
     */
    suspend fun setActiveTheme(themeName: String) {
        context.oknetDataStore.edit { prefs ->
            prefs[Keys.ACTIVE_THEME_NAME] = themeName
        }
    }

    suspend fun setSoundEnabled(enabled: Boolean) {
        context.oknetDataStore.edit { prefs ->
            prefs[Keys.SOUND_ENABLED] = enabled
        }
    }

    suspend fun saveAuthSession(
        session: AuthSession,
        user: AuthUser? = null
    ): LocalUserData {
        val updated = context.oknetDataStore.edit { prefs ->
            prefs[Keys.ACCESS_TOKEN] = session.accessToken
            prefs[Keys.REFRESH_TOKEN] = session.refreshToken
            prefs[Keys.EXPIRES_AT] = session.expiresAt
            prefs[Keys.IS_GUEST] = false

            if (user != null) {
                prefs[Keys.USER_ID] = user.id
                if (user.nickname.isNotBlank()) prefs[Keys.NICKNAME] = user.nickname
                if (!user.avatarUrl.isNullOrBlank()) prefs[Keys.AVATAR_URL] = user.avatarUrl
                if (!user.email.isNullOrBlank()) prefs[Keys.EMAIL] = user.email
            }
        }
        return mapPreferences(updated)
    }

    suspend fun resetLocalProgressOnly(): LocalUserData {
        val updated = context.oknetDataStore.edit { prefs ->
            prefs[Keys.CUMULATIVE_SCORE] = 0
            prefs[Keys.UNLOCKED_LEVEL] = 1
            prefs[Keys.PENDING_SYNC_LEVELS] = ""
            for (lv in 1..MAX_LEVEL) {
                prefs[Keys.bestScoreKey(lv)] = 0
                prefs[Keys.hammerMatchedKey(lv)] = 0
                prefs[Keys.timeRemainingKey(lv)] = 0
            }
        }
        return mapPreferences(updated)
    }

    suspend fun clearAuthSession(): LocalUserData {
        val updated = context.oknetDataStore.edit { prefs ->
            prefs[Keys.ACCESS_TOKEN] = ""
            prefs[Keys.REFRESH_TOKEN] = ""
            prefs[Keys.EXPIRES_AT] = 0L
            prefs[Keys.USER_ID] = ""
            prefs[Keys.AVATAR_URL] = ""
            prefs[Keys.AVATAR_KEY] = ""
            prefs[Keys.EMAIL] = ""
            prefs[Keys.GOOGLE_ID] = ""
            prefs[Keys.IS_GUEST] = true

            // Reset progres akun lokal ke state Guest awal agar tidak bercampur antar akun
            prefs[Keys.NICKNAME] = DEFAULT_NICKNAME
            prefs[Keys.CUMULATIVE_SCORE] = 0
            prefs[Keys.UNLOCKED_LEVEL] = 1
            prefs[Keys.PENDING_SYNC_LEVELS] = ""
            for (lv in 1..MAX_LEVEL) {
                prefs[Keys.bestScoreKey(lv)] = 0
                prefs[Keys.hammerMatchedKey(lv)] = 0
                prefs[Keys.timeRemainingKey(lv)] = 0
            }
        }
        return mapPreferences(updated)
    }

    suspend fun setBaseUrl(url: String): LocalUserData {
        val cleanUrl = url.trim().ifBlank { LocalUserData.DEFAULT_BASE_URL }
        val updated = context.oknetDataStore.edit { prefs ->
            prefs[Keys.BASE_URL] = cleanUrl
        }
        return mapPreferences(updated)
    }

    suspend fun setMusicEnabled(enabled: Boolean) {
        context.oknetDataStore.edit { prefs ->
            prefs[Keys.MUSIC_ENABLED] = enabled
        }
    }

    suspend fun setVibrationEnabled(enabled: Boolean) {
        context.oknetDataStore.edit { prefs ->
            prefs[Keys.VIBRATION_ENABLED] = enabled
        }
    }

    suspend fun setHammerTooltipShown(shown: Boolean = true) {
        context.oknetDataStore.edit { prefs ->
            prefs[Keys.HAMMER_TOOLTIP_SHOWN] = shown
        }
    }

    private fun mapPreferences(prefs: Preferences): LocalUserData {
        val unlockedLevel = (prefs[Keys.UNLOCKED_LEVEL] ?: 1).coerceIn(1, MAX_LEVEL)
        val bestScores = (1..MAX_LEVEL).associateWith { level ->
            (prefs[Keys.bestScoreKey(level)] ?: 0).coerceAtLeast(0)
        }
        val hammerMatchedByLevel = (1..MAX_LEVEL).associateWith { level ->
            (prefs[Keys.hammerMatchedKey(level)] ?: 0).coerceAtLeast(0)
        }
        val timeRemainingByLevel = (1..MAX_LEVEL).associateWith { level ->
            (prefs[Keys.timeRemainingKey(level)] ?: 0).coerceIn(0, 360)
        }
        val pendingSyncLevels = parsePendingLevels(prefs[Keys.PENDING_SYNC_LEVELS])
        val accessToken = prefs[Keys.ACCESS_TOKEN].orEmpty()
        val refreshToken = prefs[Keys.REFRESH_TOKEN].orEmpty()
        val expiresAt = prefs[Keys.EXPIRES_AT] ?: 0L
        val userId = prefs[Keys.USER_ID].orEmpty()
        val avatarUrl = prefs[Keys.AVATAR_URL].orEmpty()
        val avatarKey = prefs[Keys.AVATAR_KEY].orEmpty()
        val email = prefs[Keys.EMAIL].orEmpty()
        val googleId = prefs[Keys.GOOGLE_ID].orEmpty()
        val baseUrl = prefs[Keys.BASE_URL]?.ifBlank { LocalUserData.DEFAULT_BASE_URL }
            ?: LocalUserData.DEFAULT_BASE_URL
        val isGuest = prefs[Keys.IS_GUEST] ?: accessToken.isBlank()

        return LocalUserData(
            localId = prefs[Keys.LOCAL_ID].orEmpty(),
            nickname = prefs[Keys.NICKNAME]?.ifBlank { DEFAULT_NICKNAME } ?: DEFAULT_NICKNAME,
            isGuest = isGuest,
            cumulativeScore = (prefs[Keys.CUMULATIVE_SCORE] ?: 0).coerceAtLeast(0),
            unlockedLevel = unlockedLevel,
            bestScores = bestScores,
            hammerMatchedByLevel = hammerMatchedByLevel,
            timeRemainingByLevel = timeRemainingByLevel,
            pendingSyncLevels = pendingSyncLevels,
            activeThemeId = prefs[Keys.ACTIVE_THEME_ID]?.ifBlank { DEFAULT_THEME_ID } ?: DEFAULT_THEME_ID,
            activeThemeName = prefs[Keys.ACTIVE_THEME_NAME]?.ifBlank { DEFAULT_THEME_NAME } ?: DEFAULT_THEME_NAME,
            soundEnabled = prefs[Keys.SOUND_ENABLED] ?: true,
            musicEnabled = prefs[Keys.MUSIC_ENABLED] ?: true,
            vibrationEnabled = prefs[Keys.VIBRATION_ENABLED] ?: true,
            hammerTooltipShown = prefs[Keys.HAMMER_TOOLTIP_SHOWN] ?: false,
            accessToken = accessToken,
            refreshToken = refreshToken,
            expiresAt = expiresAt,
            userId = userId,
            avatarUrl = avatarUrl,
            avatarKey = avatarKey,
            email = email,
            googleId = googleId,
            baseUrl = baseUrl
        )
    }

    private fun parsePendingLevels(raw: String?): Set<Int> {
        if (raw.isNullOrBlank()) return emptySet()
        return raw.split(",")
            .mapNotNull { it.trim().toIntOrNull() }
            .filter { it in 1..MAX_LEVEL }
            .toSet()
    }

    companion object {
        const val DEFAULT_NICKNAME = "Guest"
        const val DEFAULT_THEME_ID = "default_characters"
        const val DEFAULT_THEME_NAME = "Default Characters"
        const val MAX_LEVEL = LevelProgressCalculator.MAX_LEVEL
    }
}
