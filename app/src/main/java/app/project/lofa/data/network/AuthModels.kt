package app.project.lofa.data.network

import androidx.annotation.Keep
import com.google.gson.annotations.SerializedName

@Keep
data class VerifyAuthRequest(
    @SerializedName("provider") val provider: String = "google",
    @SerializedName("id_token") val idToken: String
)

@Keep
data class AuthSession(
    @SerializedName("access_token") val accessToken: String,
    @SerializedName("refresh_token") val refreshToken: String,
    @SerializedName("expires_at") val expiresAt: Long = 0L
)

@Keep
data class AuthUser(
    @SerializedName("id") val id: String,
    @SerializedName("nickname") val nickname: String,
    @SerializedName("avatar_url") val avatarUrl: String? = null,
    @SerializedName("email") val email: String? = null
)

@Keep
data class VerifyAuthResponse(
    @SerializedName("session") val session: AuthSession,
    @SerializedName("user") val user: AuthUser,
    @SerializedName("is_new_user") val isNewUser: Boolean = false
)

@Keep
data class RefreshAuthRequest(
    @SerializedName("refresh_token") val refreshToken: String
)

@Keep
data class RefreshAuthResponse(
    @SerializedName("session") val session: AuthSession
)

sealed interface AuthState {
    data object Idle : AuthState
    data object Loading : AuthState
    data class AccountLinkingRequired(
        val user: AuthUser,
        val isNewUser: Boolean,
        val localScore: Int,
        val localThemesCount: Int,
        val localUnlockedLevel: Int
    ) : AuthState
    data class Success(
        val user: AuthUser,
        val isNewUser: Boolean = false,
        val message: String = "Berhasil masuk"
    ) : AuthState
    data class Error(val message: String, val code: String? = null) : AuthState
}
