package app.project.lofa.data.network

import androidx.annotation.Keep
import com.google.gson.annotations.SerializedName

@Keep
data class ProgressSummary(
    @SerializedName("total_score") val totalScore: Int = 0,
    @SerializedName("highest_level") val highestLevel: Int = 0
)

@Keep
data class LevelProgressItem(
    @SerializedName("level") val level: Int,
    @SerializedName("best_score") val bestScore: Int,
    @SerializedName("hammer_matched") val hammerMatched: Int = 0,
    @SerializedName("time_remaining") val timeRemaining: Int = 0,
    @SerializedName("updated_at") val updatedAt: String? = null
)

@Keep
data class ProgressMeResponse(
    @SerializedName("summary") val summary: ProgressSummary,
    @SerializedName("levels") val levels: List<LevelProgressItem> = emptyList()
)

@Keep
data class SubmitScoreRequest(
    @SerializedName("level") val level: Int,
    @SerializedName("score") val score: Int,
    @SerializedName("hammer_matched") val hammerMatched: Int = 0,
    @SerializedName("time_remaining") val timeRemaining: Int = 0
)

@Keep
data class SubmitScoreResponse(
    @SerializedName("level_progress") val levelProgress: LevelProgressItem,
    @SerializedName("is_new_best") val isNewBest: Boolean = false,
    @SerializedName("summary") val summary: ProgressSummary
)

@Keep
data class MergeProgressRequest(
    @SerializedName("levels") val levels: List<LevelProgressItem>
)

@Keep
data class MergeProgressResponse(
    @SerializedName("summary") val summary: ProgressSummary,
    @SerializedName("levels") val levels: List<LevelProgressItem> = emptyList()
)
