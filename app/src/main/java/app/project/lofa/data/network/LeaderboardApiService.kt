package app.project.lofa.data.network

import retrofit2.Response
import retrofit2.http.GET

interface LeaderboardApiService {

    @GET("leaderboard/global")
    suspend fun getGlobalLeaderboard(): Response<GlobalLeaderboardResponse>
}
