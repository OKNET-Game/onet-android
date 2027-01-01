package app.project.lofa.data.network

import androidx.annotation.Keep
import com.google.gson.annotations.SerializedName

@Keep
data class GlobalLeaderboardEntry(
    @SerializedName("rank") val rank: Int,
    @SerializedName("user_id") val userId: String = "",
    @SerializedName("nickname") val nickname: String = "Player",
    @SerializedName("avatar_url") val avatarUrl: String? = null,
    @SerializedName("total_score") val totalScore: Int = 0,
    @SerializedName("highest_level") val highestLevel: Int = 0
)

@Keep
data class GlobalLeaderboardResponse(
    @SerializedName("leaderboard") val leaderboard: List<GlobalLeaderboardEntry> = emptyList(),
    @SerializedName("my_rank") val myRank: GlobalLeaderboardEntry? = null,
    @SerializedName("is_in_top_100") val isInTop100: Boolean = false
)
