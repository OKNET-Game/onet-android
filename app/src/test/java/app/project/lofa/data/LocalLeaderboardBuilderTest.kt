package app.project.lofa.data

import app.project.lofa.data.LocalLeaderboardBuilder
import app.project.lofa.data.LocalLeaderboardEntry
import app.project.lofa.data.LocalUserData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalLeaderboardBuilderTest {

    private fun sampleUser(
        nickname: String = "RinaGamer",
        cumulativeScore: Int = 0,
        unlockedLevel: Int = 1,
        bestScores: Map<Int, Int> = emptyMap(),
    ) = LocalUserData(
        localId = "uuid-test",
        nickname = nickname,
        isGuest = true,
        cumulativeScore = cumulativeScore,
        unlockedLevel = unlockedLevel,
        bestScores = bestScores,
        activeThemeId = "default_characters",
        activeThemeName = "Classic",
        soundEnabled = true,
        musicEnabled = true,
    )

    @Test
    fun build_returnsEmptyStateWhenNullOrNoScores() {
        assertTrue(LocalLeaderboardBuilder.build(null).isEmpty)
        assertTrue(LocalLeaderboardBuilder.build(sampleUser()).isEmpty)
    }

    @Test
    fun build_filtersZeroScoresAndSortsDescendingWithTieBreak() {
        val state = LocalLeaderboardBuilder.build(
            sampleUser(
                nickname = "Budi",
                cumulativeScore = 3600,
                unlockedLevel = 4,
                bestScores = mapOf(
                    1 to 1200,
                    2 to 0,
                    3 to 1500,
                    4 to 1200,
                )
            )
        )

        assertFalse(state.isEmpty)
        assertEquals("Budi", state.nickname)
        assertEquals(3600, state.totalScore)
        assertEquals(4, state.highestLevel)
        assertEquals(3, state.entries.size)

        assertEquals(LocalLeaderboardEntry(rank = 1, level = 3, score = 1500, isTopScore = true), state.entries[0])
        assertEquals(LocalLeaderboardEntry(rank = 2, level = 1, score = 1200, isTopScore = false), state.entries[1])
        assertEquals(LocalLeaderboardEntry(rank = 3, level = 4, score = 1200, isTopScore = false), state.entries[2])
    }
}
