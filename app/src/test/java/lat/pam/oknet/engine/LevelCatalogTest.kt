package lat.pam.oknet.engine

import org.junit.Assert.assertEquals
import org.junit.Test

class LevelCatalogTest {

    @Test
    fun catalog_containsTenLevelsWithUniqueMechanicsAndCorrectHammerPairs() {
        val levels = LevelCatalog.levels
        assertEquals(10, levels.size)
        assertEquals((1..10).toList(), levels.map { it.level })
        assertEquals(10, levels.map { it.mechanic }.toSet().size)

        levels.forEach { info ->
            assertEquals(360, info.durationSeconds)
            val expectedHammerPairs = if (info.level in 1..7) 1 else 2
            assertEquals(expectedHammerPairs, info.hammerPairs)
        }
    }
}
