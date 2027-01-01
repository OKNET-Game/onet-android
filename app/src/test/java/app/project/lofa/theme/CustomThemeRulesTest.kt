package app.project.lofa.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CustomThemeRulesTest {

    private fun sampleTheme(
        id: String = "custom_1",
        name: String = "Kucing Lucu",
        imageCount: Int = 24,
    ) = CustomTheme(
        id = id,
        name = name,
        images = List(imageCount) {
            CustomThemeImage(
                fileName = "tile_${it + 1}.webp",
                hash = "hash_${it + 1}",
            )
        },
        previewKinds = listOf(0, 1, 2, 3),
        createdAt = 100L,
    )

    @Test
    fun themeValidity_requiresExactlyTwentyFourImages() {
        val belowMin = sampleTheme(imageCount = 23)
        assertFalse(belowMin.isValid)
        assertFalse(CustomThemeRules.canActivate(belowMin))

        val valid = sampleTheme(imageCount = 24)
        assertTrue(valid.isValid)
        assertTrue(CustomThemeRules.canActivate(valid))

        val aboveMax = sampleTheme(imageCount = 25)
        assertFalse(aboveMax.isValid)
        assertFalse(CustomThemeRules.canActivate(aboveMax))
    }

    @Test
    fun duplicate_createsCopyWithNewIdAndSuffix() {
        val source = sampleTheme(id = "custom_1", name = "Keluarga", imageCount = 16)
        val copy = CustomThemeRules.duplicate(source, newId = "custom_2", nowMs = 999L)
        assertEquals("custom_2", copy.id)
        assertEquals("Keluarga (Copy)", copy.name)
        assertEquals(16, copy.imageCount)
        assertEquals(source.images, copy.images)
        assertEquals(999L, copy.createdAt)
    }

    @Test
    fun deleteActiveTheme_triggersFallbackToDefault() {
        val t1 = sampleTheme(id = "custom_1", name = "A")
        val t2 = sampleTheme(id = "custom_2", name = "B")
        val result = CustomThemeRules.delete(
            themes = listOf(t1, t2),
            targetId = "custom_1",
            activeThemeId = "custom_1",
        )
        assertTrue(result.fellBackToDefault)
        assertEquals(listOf(t2), result.remainingThemes)
    }

    @Test
    fun deleteInactiveTheme_doesNotTriggerFallback() {
        val t1 = sampleTheme(id = "custom_1", name = "A")
        val t2 = sampleTheme(id = "custom_2", name = "B")
        val result = CustomThemeRules.delete(
            themes = listOf(t1, t2),
            targetId = "custom_2",
            activeThemeId = "custom_1",
        )
        assertFalse(result.fellBackToDefault)
        assertEquals(listOf(t1), result.remainingThemes)
    }
}
