package app.project.lofa.data

import app.project.lofa.data.LevelProgressCalculator
import app.project.lofa.data.LevelProgressSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LevelProgressCalculatorTest {

    @Test
    fun initialSnapshot_unlocksOnlyLevelOneWithZeroScores() {
        val initial = LevelProgressCalculator.initialSnapshot()
        assertEquals(1, initial.unlockedLevel)
        assertEquals(0, initial.cumulativeScore)
        assertEquals(10, initial.bestScores.size)
        assertTrue(initial.bestScores.values.all { it == 0 })
    }

    @Test
    fun winningLevelN_unlocksNextLevelAndUpdatesScores() {
        var snapshot = LevelProgressCalculator.initialSnapshot()

        val win1 = LevelProgressCalculator.applyLevelWin(snapshot, level = 1, scoreGained = 1300)
        assertTrue(win1.isNewBest)
        snapshot = win1.snapshot
        assertEquals(2, snapshot.unlockedLevel)
        assertEquals(1300, snapshot.bestScores[1])
        assertEquals(1300, snapshot.cumulativeScore)

        val win2 = LevelProgressCalculator.applyLevelWin(snapshot, level = 2, scoreGained = 1100)
        assertTrue(win2.isNewBest)
        snapshot = win2.snapshot
        assertEquals(3, snapshot.unlockedLevel)
        assertEquals(1100, snapshot.bestScores[2])
        assertEquals(2400, snapshot.cumulativeScore)
    }

    @Test
    fun replayingClearedLevel_keepsUnlockedAndBestScoreWhenLower() {
        var snapshot = LevelProgressCalculator.initialSnapshot()
        snapshot = LevelProgressCalculator.applyLevelWin(snapshot, level = 1, scoreGained = 1300).snapshot
        snapshot = LevelProgressCalculator.applyLevelWin(snapshot, level = 2, scoreGained = 1200).snapshot

        // Replay level 1 dengan skor lebih rendah → best tidak turun, unlocked tetap 3, kumulatif bertambah.
        val replayLower = LevelProgressCalculator.applyLevelWin(snapshot, level = 1, scoreGained = 900)
        assertFalse(replayLower.isNewBest)
        assertEquals(3, replayLower.snapshot.unlockedLevel)
        assertEquals(1300, replayLower.snapshot.bestScores[1])
        assertEquals(3400, replayLower.snapshot.cumulativeScore)

        // Replay level 1 dengan skor lebih tinggi → best naik, unlocked tetap 3, kumulatif bertambah.
        val replayHigher = LevelProgressCalculator.applyLevelWin(replayLower.snapshot, level = 1, scoreGained = 1500)
        assertTrue(replayHigher.isNewBest)
        assertEquals(3, replayHigher.snapshot.unlockedLevel)
        assertEquals(1500, replayHigher.snapshot.bestScores[1])
        assertEquals(4900, replayHigher.snapshot.cumulativeScore)
    }

    @Test
    fun winningFinalLevel_doesNotOverflowUnlockedLevel() {
        val snapshot = LevelProgressSnapshot(
            unlockedLevel = 10,
            bestScores = (1..10).associateWith { 1000 },
            cumulativeScore = 10000,
        )
        val win10 = LevelProgressCalculator.applyLevelWin(snapshot, level = 10, scoreGained = 1400)
        assertTrue(win10.isNewBest)
        assertEquals(10, win10.snapshot.unlockedLevel)
        assertEquals(1400, win10.snapshot.bestScores[10])
        assertEquals(11400, win10.snapshot.cumulativeScore)
    }

    @Test
    fun negativeScore_isClampedToZero() {
        val initial = LevelProgressCalculator.initialSnapshot()
        val update = LevelProgressCalculator.applyLevelWin(initial, level = 1, scoreGained = -50)
        assertFalse(update.isNewBest)
        assertEquals(0, update.snapshot.bestScores[1])
        assertEquals(0, update.snapshot.cumulativeScore)
        assertEquals(2, update.snapshot.unlockedLevel)
    }
}
