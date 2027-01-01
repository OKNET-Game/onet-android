package app.project.lofa.data.network

import okhttp3.MultipartBody
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Multipart
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.Part
import retrofit2.http.Query

interface UserApiService {

    @GET("users/check-nickname")
    suspend fun checkNickname(@Query("nickname") nickname: String): Response<CheckNicknameResponse>

    @PATCH("users/me")
    suspend fun updateMe(@Body request: UpdateProfileRequest): Response<UpdateProfileResponse>

    @Multipart
    @POST("users/me/avatar")
    suspend fun uploadAvatar(@Part image: MultipartBody.Part): Response<UpdateProfileResponse>

    @DELETE("users/me")
    suspend fun deleteMe(): Response<Unit>
}
