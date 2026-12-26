package lat.pam.oknet.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CustomThemeRulesTest {

    private fun sampleTheme(
        id: String = "custom_1",
        name: String = "Kucing Lucu",
        imageCount: Int = 12,
    ) = CustomTheme(
        id = id,
        name = name,
        imageCount = imageCount,
        previewKinds = listOf(0, 1, 2, 3),
        createdAt = 100L,
    )

    @Test
    fun themeValidity_requiresAtLeastEightImages() {
        val invalid = sampleTheme(imageCount = 7)
        assertFalse(invalid.isValid)
        assertFalse(CustomThemeRules.canActivate(invalid))

        val validMin = sampleTheme(imageCount = 8)
        assertTrue(validMin.isValid)
        assertTrue(CustomThemeRules.canActivate(validMin))

        val validMax = sampleTheme(imageCount = 24)
        assertTrue(validMax.isValid)
        assertTrue(CustomThemeRules.canActivate(validMax))
    }

    @Test
    fun duplicate_createsCopyWithNewIdAndSuffix() {
        val source = sampleTheme(id = "custom_1", name = "Keluarga", imageCount = 16)
        val copy = CustomThemeRules.duplicate(source, newId = "custom_2", nowMs = 999L)
        assertEquals("custom_2", copy.id)
        assertEquals("Keluarga (Salinan)", copy.name)
        assertEquals(16, copy.imageCount)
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
