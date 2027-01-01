package app.project.lofa.ui

import androidx.lifecycle.ViewModel
import app.project.lofa.theme.CustomTheme
import app.project.lofa.theme.CustomThemeImage
import app.project.lofa.theme.CustomThemeRepository
import app.project.lofa.theme.CustomThemeRules
import java.util.Collections

class ThemeEditorViewModel : ViewModel() {

    var initialized = false
        private set

    var themeId: String = ""
        private set
    var isNewTheme: Boolean = true
        private set
    var draftName: String = ""
    var originalName: String = ""
    var existingThemes: List<CustomTheme> = emptyList()
    var originalFileNames: Set<String> = emptySet()
    var draftImages: MutableList<CustomThemeImage> = mutableListOf()
    var pendingReplaceIndex: Int = -1
    var saved: Boolean = false
    private var initialSnapshot: List<CustomThemeImage> = emptyList()

    fun initIfNeeded(repo: CustomThemeRepository, editingThemeId: String?) {
        if (initialized) return
        initialized = true
        existingThemes = repo.loadThemes()
        if (editingThemeId == null) {
            isNewTheme = true
            themeId = repo.createNewThemeId()
            draftName = ""
            originalName = ""
            draftImages = mutableListOf()
            originalFileNames = emptySet()
        } else {
            val found = existingThemes.firstOrNull { it.id == editingThemeId }
            isNewTheme = found == null
            themeId = found?.id ?: repo.createNewThemeId()
            draftName = found?.name.orEmpty()
            originalName = draftName
            draftImages = found?.images?.toMutableList() ?: mutableListOf()
            originalFileNames = draftImages.map { it.fileName }.toSet()
        }
        initialSnapshot = draftImages.toList()
    }

    fun hasUnsavedChanges(): Boolean {
        return !saved && (draftName.trim() != originalName.trim() || draftImages != initialSnapshot)
    }

    fun swapImages(from: Int, to: Int) {
        if (from !in draftImages.indices || to !in draftImages.indices || from == to) return
        if (from < to) {
            for (i in from until to) Collections.swap(draftImages, i, i + 1)
        } else {
            for (i in from downTo to + 1) Collections.swap(draftImages, i, i - 1)
        }
    }

    fun buildThemeToSave(): CustomTheme {
        val existing = existingThemes.firstOrNull { it.id == themeId }
        val seed = (draftName.hashCode() and 0x7FFFFFFF) % 20
        val previewKinds = existing?.previewKinds
            ?: listOf(seed % 24, (seed + 3) % 24, (seed + 7) % 24, (seed + 11) % 24)
        return CustomTheme(
            id = themeId,
            name = CustomThemeRules.normalizeName(draftName),
            images = draftImages.toList(),
            previewKinds = previewKinds,
            createdAt = existing?.createdAt ?: System.currentTimeMillis(),
        )
    }
}
