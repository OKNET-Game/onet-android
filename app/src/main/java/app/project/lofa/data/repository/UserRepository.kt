package app.project.lofa.data.repository

import android.content.Context
import android.net.Uri
import app.project.lofa.data.AvatarStore
import app.project.lofa.data.LocalUserData
import app.project.lofa.data.UserPreferencesRepository
import app.project.lofa.data.network.NetworkModule
import app.project.lofa.data.network.UpdateProfileRequest
import app.project.lofa.data.network.UserApiService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject

class UserRepository(
    private val prefsRepository: UserPreferencesRepository
) {

    private fun createApiService(baseUrl: String): UserApiService {
        val cleanBaseUrl = baseUrl.ifBlank { NetworkModule.DEFAULT_BASE_URL }
        return NetworkModule.createUserApiService(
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
     * Memperbarui nickname (PATCH /users/me) dan mengupload avatar custom ke Supabase Storage
     * (POST /users/me/avatar) jika user sedang login. Untuk guest, hanya menyimpan nickname lokal.
     */
    suspend fun updateProfile(
        nickname: String,
        avatarUri: Uri?,
        context: Context,
        avatarKey: String? = null
    ): Result<LocalUserData> = runCatching {
        val current = prefsRepository.loadOrInitialize()
        if (current.isGuest || current.accessToken.isBlank()) {
            prefsRepository.setNickname(nickname)
            if (avatarUri != null) {
                AvatarStore.saveCustom(context, avatarUri)
                prefsRepository.setAvatarKey(AvatarStore.KEY_CUSTOM)
            } else if (avatarKey != null) {
                prefsRepository.setAvatarKey(avatarKey)
            }
            return@runCatching prefsRepository.loadOrInitialize()
        }

        val api = createApiService(current.baseUrl)
        var finalNickname = current.nickname
        var finalAvatarUrl: String? = current.avatarUrl.ifBlank { null }

        if (nickname.isNotBlank()) {
            val nickRes = api.updateMe(UpdateProfileRequest(nickname = nickname))
            if (nickRes.isSuccessful && nickRes.body() != null) {
                val user = nickRes.body()!!.user
                finalNickname = user.nickname.ifBlank { nickname }
                finalAvatarUrl = user.avatarUrl ?: finalAvatarUrl
            } else {
                val errBody = nickRes.errorBody()?.string().orEmpty()
                val errCode = runCatching { JSONObject(errBody).optString("error", "") }.getOrDefault("")
                if (nickRes.code() == 409 || errCode == "nickname_taken") {
                    error("Nickname sudah digunakan oleh pemain lain")
                }
                error(errCode.ifBlank { "Gagal memperbarui nickname (${nickRes.code()})" })
            }
        }

        if (avatarUri != null) {
            val bytes = withContext(Dispatchers.IO) {
                context.contentResolver.openInputStream(avatarUri)?.use { it.readBytes() }
            } ?: error("Gagal membaca file gambar")

            val mimeType = context.contentResolver.getType(avatarUri) ?: "image/jpeg"
            val ext = when {
                mimeType.contains("png", ignoreCase = true) -> "png"
                mimeType.contains("webp", ignoreCase = true) -> "webp"
                else -> "jpg"
            }
            val requestBody = bytes.toRequestBody(mimeType.toMediaTypeOrNull())
            val part = MultipartBody.Part.createFormData("image", "avatar.$ext", requestBody)

            val avatarRes = api.uploadAvatar(part)
            if (avatarRes.isSuccessful && avatarRes.body() != null) {
                val user = avatarRes.body()!!.user
                finalNickname = user.nickname
                finalAvatarUrl = user.avatarUrl ?: finalAvatarUrl
                AvatarStore.saveCustom(context, avatarUri)
            } else {
                val errBody = avatarRes.errorBody()?.string().orEmpty()
                val errMsg = runCatching {
                    JSONObject(errBody).optString("message", JSONObject(errBody).optString("error", ""))
                }.getOrDefault("")
                error(errMsg.ifBlank { "Gagal mengupload avatar (${avatarRes.code()})" })
            }
        }

        withContext(NonCancellable) {
            prefsRepository.updateUserProfile(finalNickname, finalAvatarUrl)
            when {
                avatarUri != null -> prefsRepository.setAvatarKey(AvatarStore.KEY_CUSTOM)
                avatarKey != null -> prefsRepository.setAvatarKey(avatarKey)
                else -> prefsRepository.loadOrInitialize()
            }
        }
    }

    suspend fun deleteAccount(): Result<Unit> = runCatching {
        val current = prefsRepository.loadOrInitialize()
        if (current.isGuest || current.accessToken.isBlank()) {
            prefsRepository.clearAuthSession()
            return@runCatching
        }

        val api = createApiService(current.baseUrl)
        val res = api.deleteMe()
        if (res.isSuccessful || res.code() == 204) {
            prefsRepository.clearAuthSession()
        } else {
            val errBody = res.errorBody()?.string().orEmpty()
            val errMsg = runCatching {
                JSONObject(errBody).optString("message", JSONObject(errBody).optString("error", ""))
            }.getOrDefault("")
            error(errMsg.ifBlank { "Gagal menghapus akun (${res.code()})" })
        }
    }
}
