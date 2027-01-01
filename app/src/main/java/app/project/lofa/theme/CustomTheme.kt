package app.project.lofa.theme

/** Satu file gambar WebP 256x256 milik tema custom + hash SHA-256 untuk deteksi duplikat. */
data class CustomThemeImage(
    val fileName: String,
    val hash: String,
)

/**
 * Representasi tema custom lokal (S7 & S8).
 * Tema hanya dapat dimainkan bila memiliki tepat [CustomThemeRules.MAX_IMAGES] (24) gambar.
 */
data class CustomTheme(
    val id: String,
    val name: String,
    val images: List<CustomThemeImage> = emptyList(),
    val previewKinds: List<Int> = listOf(0, 1, 2, 3),
    val createdAt: Long = 0L,
) {
    val imageCount: Int get() = images.size
    val isValid: Boolean get() = images.size == CustomThemeRules.MAX_IMAGES
}

sealed interface ThemeNameValidation {
    data class Valid(val normalized: String) : ThemeNameValidation
    data object Empty : ThemeNameValidation
    data object TooLong : ThemeNameValidation
    data object Duplicate : ThemeNameValidation
}

data class DeleteThemeResult(
    val remainingThemes: List<CustomTheme>,
    val fellBackToDefault: Boolean,
)

/** Aturan pengelolaan tema custom S7/S8 (murni Kotlin agar mudah diuji unit test). */
object CustomThemeRules {
    const val MIN_VALID_IMAGES = 24
    const val MAX_IMAGES = 24
    const val MAX_NAME_LENGTH = 30
    const val DEFAULT_THEME_ID = "default_characters"
    const val DEFAULT_THEME_NAME = "Default Characters"

    private const val DUPLICATE_SUFFIX = " (Copy)"
    private val RESERVED_NAMES = setOf("default characters", "karakter default")

    fun canActivate(theme: CustomTheme): Boolean = theme.isValid

    fun normalizeName(raw: String): String = raw.trim()

    fun isValidName(raw: String): Boolean {
        val trimmed = normalizeName(raw)
        return trimmed.isNotEmpty() && trimmed.length <= MAX_NAME_LENGTH
    }

    /** Validasi real-time: bebas karakter, tidak kosong, <= 30 char, dan tidak boleh duplikat. */
    fun validateName(
        raw: String,
        existingThemes: List<CustomTheme>,
        editingThemeId: String? = null,
    ): ThemeNameValidation {
        val trimmed = normalizeName(raw)
        if (trimmed.isEmpty()) return ThemeNameValidation.Empty
        if (trimmed.length > MAX_NAME_LENGTH) return ThemeNameValidation.TooLong

        val key = trimmed.lowercase()
        if (key in RESERVED_NAMES) return ThemeNameValidation.Duplicate

        val collides = existingThemes.any {
            it.id != editingThemeId && it.name.trim().lowercase() == key
        }
        return if (collides) ThemeNameValidation.Duplicate else ThemeNameValidation.Valid(trimmed)
    }

    fun duplicate(
        source: CustomTheme,
        newId: String,
        nowMs: Long,
        existingNames: Set<String> = emptySet(),
    ): CustomTheme {
        val existingLower = existingNames.map { it.trim().lowercase() }.toSet()
        val maxBase = (MAX_NAME_LENGTH - DUPLICATE_SUFFIX.length).coerceAtLeast(1)
        var candidate = "${source.name.take(maxBase)}$DUPLICATE_SUFFIX"
        var index = 2
        while (candidate.lowercase() in existingLower && index < 99) {
            val suffix = " (Copy $index)"
            val baseLen = (MAX_NAME_LENGTH - suffix.length).coerceAtLeast(1)
            candidate = "${source.name.take(baseLen)}$suffix"
            index++
        }
        return source.copy(
            id = newId,
            name = candidate,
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
