package app.project.lofa.data.network

import androidx.annotation.Keep
import com.google.gson.annotations.SerializedName

@Keep
data class UpdateProfileRequest(
    @SerializedName("nickname") val nickname: String? = null,
    @SerializedName("avatar_url") val avatarUrl: String? = null
)

@Keep
data class UpdateProfileResponse(
    @SerializedName("user") val user: AuthUser
)

@Keep
data class CheckNicknameResponse(
    @SerializedName("available") val available: Boolean,
    @SerializedName("error") val error: String? = null
)
