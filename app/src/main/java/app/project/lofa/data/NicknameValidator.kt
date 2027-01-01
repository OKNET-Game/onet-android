package app.project.lofa.data

/**
 * Hasil validasi nickname lokal (S13, PRD Copy Deck §11).
 */
sealed interface NicknameValidationResult {
    data class Valid(val normalized: String) : NicknameValidationResult
    data object Empty : NicknameValidationResult
    data object TooShort : NicknameValidationResult
    data object TooLong : NicknameValidationResult
    data object InvalidCharacters : NicknameValidationResult
}

/**
 * Validator nickname lokal: 3–16 karakter, hanya huruf, angka, dan spasi (tanpa simbol khusus).
 */
object NicknameValidator {

    const val MIN_LENGTH = 3
    const val MAX_LENGTH = 16
    private val ALLOWED_REGEX = Regex("^[A-Za-z0-9 ]+$")

    fun validate(raw: String): NicknameValidationResult {
        val trimmed = raw.trim()
        return when {
            trimmed.isEmpty() -> NicknameValidationResult.Empty
            !ALLOWED_REGEX.matches(trimmed) -> NicknameValidationResult.InvalidCharacters
            trimmed.length < MIN_LENGTH -> NicknameValidationResult.TooShort
            trimmed.length > MAX_LENGTH -> NicknameValidationResult.TooLong
            else -> NicknameValidationResult.Valid(trimmed)
        }
    }
}
