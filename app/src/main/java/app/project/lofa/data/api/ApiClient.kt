package app.project.lofa.data.api

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

sealed interface ApiResult<out T> {
    data class Success<out T>(val data: T) : ApiResult<T>
    data class Error(val message: String, val statusCode: Int = 0) : ApiResult<Nothing>
}

data class GlobalLeaderboardEntryDto(
    val rank: Int,
    val nickname: String,
    val totalScore: Int,
    val highestLevel: Int = 1,
    val isCurrentUser: Boolean = false
)

data class GlobalLeaderboardResponseDto(
    val leaderboard: List<GlobalLeaderboardEntryDto>,
    val myRank: GlobalLeaderboardEntryDto?
)

object ApiClient {

    private const val CONNECT_TIMEOUT_MS = 5000
    private const val READ_TIMEOUT_MS = 5000

    /**
     * Memeriksa ketersediaan nickname: GET /users/check-nickname?nickname={nickname}
     */
    suspend fun checkNickname(baseUrl: String, nickname: String): ApiResult<Boolean> = withContext(Dispatchers.IO) {
        val encoded = URLEncoder.encode(nickname, "UTF-8")
        val path = "/users/check-nickname?nickname=$encoded"
        executeRequest(baseUrl, path, "GET") { conn, body, status ->
            if (status == 200) {
                ApiResult.Success(true)
            } else {
                val msg = body?.optString("message")?.ifBlank { "Nickname tidak valid / terlarang" }
                    ?: "Nickname tidak valid / terlarang"
                ApiResult.Error(msg, status)
            }
        }
    }

    /**
     * Mengubah nickname profil: PATCH /users/me
     */
    suspend fun updateNickname(baseUrl: String, token: String, nickname: String): ApiResult<String> = withContext(Dispatchers.IO) {
        val payload = JSONObject().apply {
            put("nickname", nickname)
        }
        executeRequest(baseUrl, "/users/me", "PATCH", token = token, jsonBody = payload.toString()) { _, body, status ->
            if (status == 200) {
                val updatedNick = body?.optString("nickname") ?: nickname
                ApiResult.Success(updatedNick)
            } else {
                val msg = body?.optString("message") ?: "Gagal memperbarui nickname di server"
                ApiResult.Error(msg, status)
            }
        }
    }

    /**
     * Mengambil data progres pemain: GET /progress/me
     */
    suspend fun getProgress(baseUrl: String, token: String): ApiResult<JSONObject> = withContext(Dispatchers.IO) {
        executeRequest(baseUrl, "/progress/me", "GET", token = token) { _, body, status ->
            if (status == 200 && body != null) {
                ApiResult.Success(body)
            } else {
                ApiResult.Error(body?.optString("message") ?: "Gagal mengambil progres server", status)
            }
        }
    }

    /**
     * Mengirimkan hasil level terbaru: POST /progress/submit
     */
    suspend fun submitProgress(
        baseUrl: String,
        token: String,
        level: Int,
        score: Int,
        hammerMatched: Int = 1,
        timeRemaining: Int = 180
    ): ApiResult<JSONObject> = withContext(Dispatchers.IO) {
        val payload = JSONObject().apply {
            put("level", level)
            put("score", score)
            put("hammer_matched", hammerMatched)
            put("time_remaining", timeRemaining)
        }
        executeRequest(baseUrl, "/progress/submit", "POST", token = token, jsonBody = payload.toString()) { _, body, status ->
            if (status in 200..201) {
                ApiResult.Success(body ?: JSONObject())
            } else {
                ApiResult.Error(body?.optString("message") ?: "Gagal mengirimkan skor ke server", status)
            }
        }
    }

    /**
     * Melakukan merge seluruh progres level ke server: POST /progress/merge
     */
    suspend fun mergeProgress(
        baseUrl: String,
        token: String,
        levels: List<JSONObject>
    ): ApiResult<JSONObject> = withContext(Dispatchers.IO) {
        val payload = JSONObject().apply {
            val arr = JSONArray()
            levels.forEach { arr.put(it) }
            put("levels", arr)
        }
        executeRequest(baseUrl, "/progress/merge", "POST", token = token, jsonBody = payload.toString()) { _, body, status ->
            if (status == 200 && body != null) {
                ApiResult.Success(body)
            } else {
                ApiResult.Error(body?.optString("message") ?: "Gagal melakukan merge progres", status)
            }
        }
    }

    /**
     * Mengambil daftar Leaderboard Global: GET /leaderboard/global
     */
    suspend fun getGlobalLeaderboard(baseUrl: String, token: String): ApiResult<GlobalLeaderboardResponseDto> = withContext(Dispatchers.IO) {
        executeRequest(baseUrl, "/leaderboard/global", "GET", token = token) { _, body, status ->
            if (status == 200 && body != null) {
                val listArr = body.optJSONArray("leaderboard") ?: JSONArray()
                val entries = mutableListOf<GlobalLeaderboardEntryDto>()
                for (i in 0 until listArr.length()) {
                    val obj = listArr.getJSONObject(i)
                    entries.add(
                        GlobalLeaderboardEntryDto(
                            rank = obj.optInt("rank", i + 1),
                            nickname = obj.optString("nickname", "Player"),
                            totalScore = obj.optInt("total_score", obj.optInt("score", 0)),
                            highestLevel = obj.optInt("highest_level", obj.optInt("level", 1))
                        )
                    )
                }

                var myRankDto: GlobalLeaderboardEntryDto? = null
                val myRankObj = body.optJSONObject("my_rank")
                if (myRankObj != null) {
                    myRankDto = GlobalLeaderboardEntryDto(
                        rank = myRankObj.optInt("rank", 0),
                        nickname = myRankObj.optString("nickname", "Saya"),
                        totalScore = myRankObj.optInt("total_score", myRankObj.optInt("score", 0)),
                        isCurrentUser = true
                    )
                }

                ApiResult.Success(GlobalLeaderboardResponseDto(entries, myRankDto))
            } else {
                ApiResult.Error(body?.optString("message") ?: "Gagal memuat Leaderboard Global", status)
            }
        }
    }

    /**
     * Logout dari server: POST /auth/logout
     */
    suspend fun logout(baseUrl: String, token: String): ApiResult<Unit> = withContext(Dispatchers.IO) {
        executeRequest(baseUrl, "/auth/logout", "POST", token = token) { _, body, status ->
            if (status in 200..204) {
                ApiResult.Success(Unit)
            } else {
                ApiResult.Error(body?.optString("message") ?: "Gagal logout dari server", status)
            }
        }
    }

    /**
     * Hapus akun dari server: DELETE /users/me
     */
    suspend fun deleteAccount(baseUrl: String, token: String): ApiResult<Unit> = withContext(Dispatchers.IO) {
        executeRequest(baseUrl, "/users/me", "DELETE", token = token) { _, body, status ->
            if (status in 200..204) {
                ApiResult.Success(Unit)
            } else {
                ApiResult.Error(body?.optString("message") ?: "Gagal menghapus akun di server", status)
            }
        }
    }

    private fun <R> executeRequest(
        baseUrl: String,
        path: String,
        method: String,
        token: String? = null,
        jsonBody: String? = null,
        handler: (conn: HttpURLConnection, body: JSONObject?, status: Int) -> ApiResult<R>
    ): ApiResult<R> {
        val urlsToTry = mutableListOf<String>()
        val cleanBaseUrl = baseUrl.trimEnd('/')
        urlsToTry.add(cleanBaseUrl)

        if (cleanBaseUrl.contains("localhost")) {
            urlsToTry.add(cleanBaseUrl.replace("localhost", "10.0.2.2"))
        } else if (cleanBaseUrl.contains("10.0.2.2")) {
            urlsToTry.add(cleanBaseUrl.replace("10.0.2.2", "localhost"))
        }

        var lastError = "Koneksi gagal"
        for (targetUrl in urlsToTry) {
            var conn: HttpURLConnection? = null
            try {
                val fullUrl = "$targetUrl$path"
                val url = URL(fullUrl)
                conn = (url.openConnection() as HttpURLConnection).apply {
                    connectTimeout = CONNECT_TIMEOUT_MS
                    readTimeout = READ_TIMEOUT_MS
                    requestMethod = method
                    setRequestProperty("Content-Type", "application/json")
                    setRequestProperty("Accept", "application/json")
                    if (!token.isNullOrBlank()) {
                        setRequestProperty("Authorization", "Bearer $token")
                    }
                }

                if (!jsonBody.isNullOrBlank() && (method == "POST" || method == "PATCH" || method == "PUT")) {
                    conn.doOutput = true
                    OutputStreamWriter(conn.outputStream, "UTF-8").use { writer ->
                        writer.write(jsonBody)
                        writer.flush()
                    }
                }

                val status = conn.responseCode
                val stream = if (status in 200..299) conn.inputStream else conn.errorStream
                val responseText = stream?.use { s ->
                    BufferedReader(InputStreamReader(s, "UTF-8")).use { it.readText() }
                }.orEmpty()

                val body = runCatching {
                    if (responseText.isNotBlank()) JSONObject(responseText) else null
                }.getOrNull()

                return handler(conn, body, status)
            } catch (e: Exception) {
                lastError = e.localizedMessage ?: "Network error"
            } finally {
                conn?.disconnect()
            }
        }
        return ApiResult.Error("Koneksi server gagal ($lastError)")
    }
}
