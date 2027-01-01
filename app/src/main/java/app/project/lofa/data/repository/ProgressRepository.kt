package app.project.lofa.data.repository

import app.project.lofa.data.LocalUserData
import app.project.lofa.data.UserPreferencesRepository
import app.project.lofa.data.network.LevelProgressItem
import app.project.lofa.data.network.MergeProgressRequest
import app.project.lofa.data.network.NetworkModule
import app.project.lofa.data.network.ProgressApiService
import app.project.lofa.data.network.SubmitScoreRequest
import kotlinx.coroutines.runBlocking

class ProgressRepository(
    private val prefsRepository: UserPreferencesRepository
) {

    private fun createApiService(baseUrl: String): ProgressApiService {
        val cleanBaseUrl = baseUrl.ifBlank { NetworkModule.DEFAULT_BASE_URL }
        return NetworkModule.createProgressApiService(
            baseUrl = cleanBaseUrl,
            getAccessToken = { runBlocking { prefsRepository.loadOrInitialize().accessToken } },
            getRefreshToken = { runBlocking { prefsRepository.loadOrInitialize().refreshToken } },
            onTokensRefreshed = { newSession ->
                runBlocking { prefsRepository.saveAuthSession(newSession) }
            },
            onSessionExpired = {
                runBlocking { prefsRepository.clearAuthSession() }
            }
        )
    }

    /**
     * Dipanggil tepat setelah login berhasil:
     * - Jika ada skor guest/lokal (> 0), merge ke server via POST /progress/merge lalu sinkronkan lokal.
     * - Jika tidak ada skor lokal, ambil progres akun dari GET /progress/me.
     */
    suspend fun syncOnLogin(): Result<LocalUserData> = runCatching {
        val current = prefsRepository.loadOrInitialize()
        val api = createApiService(current.baseUrl)
        val localLevels = current.bestScores.entries
            .filter { it.value > 0 }
            .map { (level, bestScore) ->
                LevelProgressItem(
                    level = level,
                    bestScore = bestScore,
                    hammerMatched = current.hammerMatchedByLevel[level] ?: 0,
                    timeRemaining = current.timeRemainingByLevel[level] ?: 0
                )
            }

        if (localLevels.isNotEmpty()) {
            val mergeRes = api.mergeProgress(MergeProgressRequest(localLevels))
            if (mergeRes.isSuccessful && mergeRes.body() != null) {
                val body = mergeRes.body()!!
                return@runCatching prefsRepository.applyServerProgress(body.summary, body.levels)
            }
        }

        val meRes = api.getMyProgress()
        if (meRes.isSuccessful && meRes.body() != null) {
            val body = meRes.body()!!
            return@runCatching prefsRepository.applyServerProgress(body.summary, body.levels)
        }

        error("Gagal sinkronisasi progres (${meRes.code()})")
    }

    /**
     * Menyimpan hasil kemenangan level ke lokal terlebih dahulu.
     * Jika user sudah login, langsung submit ke POST /progress/submit; jika gagal/offline,
     * tandai level ke pendingSyncLevels agar dikirim ulang saat online.
     */
    suspend fun submitOrQueueLevelResult(
        level: Int,
        score: Int,
        stars: Int,
        hammerMatched: Int,
        timeRemainingSec: Int
    ): Boolean {
        val safeTime = timeRemainingSec.coerceIn(0, 360)
        val safeHammer = hammerMatched.coerceAtLeast(0)
        val isNewBest = prefsRepository.recordLevelResult(
            level = level,
            scoreGained = score,
            stars = stars,
            hammerMatched = safeHammer,
            timeRemainingSec = safeTime
        )

        val current = prefsRepository.loadOrInitialize()
        if (current.isGuest || current.accessToken.isBlank()) {
            return isNewBest
        }

        val api = createApiService(current.baseUrl)
        val submitted = runCatching {
            val res = api.submitScore(
                SubmitScoreRequest(
                    level = level,
                    score = score.coerceAtLeast(0),
                    hammerMatched = safeHammer,
                    timeRemaining = safeTime
                )
            )
            res.isSuccessful
        }.getOrDefault(false)

        if (submitted) {
            prefsRepository.clearPendingSyncLevel(level)
        } else {
            prefsRepository.markLevelPendingSync(level)
        }

        return isNewBest
    }

    /**
     * Mengirim ulang level yang tertunda (pendingSyncLevels) saat perangkat kembali online.
     */
    suspend fun syncPendingIfNeeded(): LocalUserData? {
        val current = prefsRepository.loadOrInitialize()
        if (current.isGuest || current.accessToken.isBlank() || current.pendingSyncLevels.isEmpty()) {
            return null
        }

        val pendingItems = current.pendingSyncLevels.mapNotNull { level ->
            val bestScore = current.bestScores[level] ?: 0
            if (bestScore <= 0) return@mapNotNull null
            LevelProgressItem(
                level = level,
                bestScore = bestScore,
                hammerMatched = current.hammerMatchedByLevel[level] ?: 0,
                timeRemaining = current.timeRemainingByLevel[level] ?: 0
            )
        }

        if (pendingItems.isEmpty()) {
            current.pendingSyncLevels.forEach { prefsRepository.clearPendingSyncLevel(it) }
            return null
        }

        val api = createApiService(current.baseUrl)
        return runCatching {
            val res = api.mergeProgress(MergeProgressRequest(pendingItems))
            if (res.isSuccessful && res.body() != null) {
                val body = res.body()!!
                prefsRepository.applyServerProgress(body.summary, body.levels)
            } else {
                null
            }
        }.getOrNull()
    }
}
