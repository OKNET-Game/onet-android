package app.project.lofa.data.repository

import app.project.lofa.data.UserPreferencesRepository
import app.project.lofa.data.network.GlobalLeaderboardResponse
import app.project.lofa.data.network.LeaderboardApiService
import app.project.lofa.data.network.NetworkModule
import kotlinx.coroutines.runBlocking
import org.json.JSONObject

class LeaderboardRepository(
    private val prefsRepository: UserPreferencesRepository
) {

    private var cachedBaseUrl: String? = null
    private var cachedApiService: LeaderboardApiService? = null

    private fun createApiService(baseUrl: String): LeaderboardApiService {
        val cleanBaseUrl = baseUrl.ifBlank { NetworkModule.DEFAULT_BASE_URL }
        if (cachedApiService != null && cachedBaseUrl == cleanBaseUrl) {
            return cachedApiService!!
        }
        return NetworkModule.createLeaderboardApiService(
            baseUrl = cleanBaseUrl,
            getAccessToken = { runBlocking { prefsRepository.loadOrInitialize().accessToken } },
            getRefreshToken = { runBlocking { prefsRepository.loadOrInitialize().refreshToken } },
            onTokensRefreshed = { newSession ->
                runBlocking { prefsRepository.saveAuthSession(newSession) }
            },
            onSessionExpired = {
                runBlocking { prefsRepository.clearAuthSession() }
            }
        ).also {
            cachedBaseUrl = cleanBaseUrl
            cachedApiService = it
        }
    }

    suspend fun getGlobalLeaderboard(): Result<GlobalLeaderboardResponse> = runCatching {
        val current = prefsRepository.loadOrInitialize()
        if (current.isGuest || current.accessToken.isBlank()) {
            error("Silakan login untuk melihat leaderboard global")
        }

        val api = createApiService(current.baseUrl)
        val res = api.getGlobalLeaderboard()
        if (res.isSuccessful && res.body() != null) {
            res.body()!!
        } else {
            val errBody = res.errorBody()?.string().orEmpty()
            val errMsg = runCatching {
                JSONObject(errBody).optString("message", JSONObject(errBody).optString("error", ""))
            }.getOrDefault("")
            error(errMsg.ifBlank { "Gagal memuat leaderboard global (${res.code()})" })
        }
    }
}
