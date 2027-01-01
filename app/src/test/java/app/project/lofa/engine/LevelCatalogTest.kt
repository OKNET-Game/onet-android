package app.project.lofa.engine

import app.project.lofa.game.Mechanic
import app.project.lofa.game.hammerPairsForLevel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LevelCatalogTest {

    @Test
    fun catalog_containsTenLevelsWithUniqueMechanicsAndCorrectHammerPairs() {
        val levels = LevelCatalog.levels
        assertEquals(10, levels.size)
        assertEquals((1..10).toList(), levels.map { it.level })
        assertEquals(10, levels.map { it.mechanic }.toSet().size)
        assertEquals(10, levels.map { it.compactionRule }.toSet().size)
        assertEquals(10, levels.map { it.iconRes }.toSet().size)

        levels.forEach { info ->
            assertEquals(360, info.durationSeconds)
            assertEquals(360_000L, info.durationMs)
            val expectedHammerPairs = if (info.level in 1..7) 1 else 2
            assertEquals(expectedHammerPairs, info.hammerPairs)
            assertEquals(hammerPairsForLevel(info.level), info.hammerPairs)
            assertEquals(Mechanic.forLevel(info.level), info.compactionRule)
            assertTrue(info.iconRes != 0)
        }
    }

    @Test
    fun getLevel_returnsMatchingConfigOrFallbackToLevelOne() {
        assertEquals(LevelMechanic.DOWN, LevelCatalog.getLevel(2).mechanic)
        assertEquals(LevelMechanic.DIAGONAL_UP_RIGHT, LevelCatalog.getLevel(10).mechanic)
        assertEquals(1, LevelCatalog.getLevel(99).level)
    }
}
