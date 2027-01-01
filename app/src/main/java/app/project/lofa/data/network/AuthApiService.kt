package app.project.lofa.data.network

import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.POST

interface AuthApiService {

    @POST("auth/verify")
    suspend fun verifyAuth(@Body request: VerifyAuthRequest): Response<VerifyAuthResponse>

    @POST("auth/refresh")
    suspend fun refreshAuth(@Body request: RefreshAuthRequest): Response<RefreshAuthResponse>

    @POST("auth/logout")
    suspend fun logout(): Response<Unit>
}
