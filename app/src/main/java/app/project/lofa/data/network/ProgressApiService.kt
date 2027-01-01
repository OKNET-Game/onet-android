package app.project.lofa.data.network

import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST

interface ProgressApiService {

    @GET("progress/me")
    suspend fun getMyProgress(): Response<ProgressMeResponse>

    @POST("progress/submit")
    suspend fun submitScore(@Body request: SubmitScoreRequest): Response<SubmitScoreResponse>

    @POST("progress/merge")
    suspend fun mergeProgress(@Body request: MergeProgressRequest): Response<MergeProgressResponse>
}
