package lat.pam.oknet.theme

/**
 * Representasi satu tema custom lokal (S7).
 * Tema valid bila memiliki minimal [CustomThemeRules.MIN_VALID_IMAGES] (8) gambar.
 */
data class CustomTheme(
    val id: String,
    val name: String,
    val imageCount: Int,
    val previewKinds: List<Int>,
    val createdAt: Long = 0L,
) {
    val isValid: Boolean get() = imageCount >= CustomThemeRules.MIN_VALID_IMAGES
}

/** Hasil penghapusan tema custom. */
data class DeleteThemeResult(
    val remainingThemes: List<CustomTheme>,
    val fellBackToDefault: Boolean,
)

/**
 * Aturan pengelolaan tema custom S7 (murni Kotlin agar mudah diuji unit test).
 */
object CustomThemeRules {
    const val MIN_VALID_IMAGES = 8
    const val MAX_IMAGES = 24
    const val MAX_NAME_LENGTH = 30
    const val DEFAULT_THEME_ID = "default_characters"
    const val DEFAULT_THEME_NAME = "Karakter Default"

    private const val DUPLICATE_SUFFIX = " (Salinan)"

    fun canActivate(theme: CustomTheme): Boolean = theme.isValid

    fun normalizeName(raw: String): String = raw.trim().take(MAX_NAME_LENGTH)

    fun isValidName(raw: String): Boolean = normalizeName(raw).isNotEmpty()

    fun clampImageCount(count: Int): Int = count.coerceIn(0, MAX_IMAGES)

    fun duplicate(source: CustomTheme, newId: String, nowMs: Long): CustomTheme {
        val maxBase = (MAX_NAME_LENGTH - DUPLICATE_SUFFIX.length).coerceAtLeast(1)
        val newName = "${source.name.take(maxBase)}$DUPLICATE_SUFFIX"
        return source.copy(
            id = newId,
            name = newName,
            createdAt = nowMs,
        )
    }

    fun delete(
        themes: List<CustomTheme>,
        targetId: String,
        activeThemeId: String,
    ): DeleteThemeResult {
        val remaining = themes.filterNot { it.id == targetId }
        val fellBack = targetId == activeThemeId
        return DeleteThemeResult(
            remainingThemes = remaining,
            fellBackToDefault = fellBack,
        )
    }
}
