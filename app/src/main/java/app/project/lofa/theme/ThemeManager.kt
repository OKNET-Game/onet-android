package app.project.lofa.theme

import android.content.Context
import androidx.annotation.DrawableRes
import app.project.lofa.R
import java.io.File

data class ActiveTheme(
    val id: String,
    val name: String,
    @DrawableRes val tileDrawables: List<Int>,
    val customImageFiles: List<File> = emptyList(),
    @DrawableRes val hammerDrawable: Int = R.drawable.tile_hammer_gold,
) {
    val isCustom: Boolean get() = customImageFiles.size == CustomThemeRules.MAX_IMAGES
}

object ThemeManager {

    private val defaultTileDrawables: List<Int> = listOf(
        R.drawable.tile_default_01,
        R.drawable.tile_default_02,
        R.drawable.tile_default_03,
        R.drawable.tile_default_04,
        R.drawable.tile_default_05,
        R.drawable.tile_default_06,
        R.drawable.tile_default_07,
        R.drawable.tile_default_08,
        R.drawable.tile_default_09,
        R.drawable.tile_default_10,
        R.drawable.tile_default_11,
        R.drawable.tile_default_12,
        R.drawable.tile_default_13,
        R.drawable.tile_default_14,
        R.drawable.tile_default_15,
        R.drawable.tile_default_16,
        R.drawable.tile_default_17,
        R.drawable.tile_default_18,
        R.drawable.tile_default_19,
        R.drawable.tile_default_20,
        R.drawable.tile_default_21,
        R.drawable.tile_default_22,
        R.drawable.tile_default_23,
        R.drawable.tile_default_24,
    )

    fun loadActiveTheme(themeId: String, themeName: String): ActiveTheme = ActiveTheme(
        id = themeId.ifBlank { CustomThemeRules.DEFAULT_THEME_ID },
        name = themeName.ifBlank { CustomThemeRules.DEFAULT_THEME_NAME },
        tileDrawables = defaultTileDrawables,
        customImageFiles = emptyList(),
        hammerDrawable = R.drawable.tile_hammer_gold,
    )

    fun loadActiveTheme(context: Context, themeId: String, themeName: String): ActiveTheme {
        if (themeId.isBlank() || themeId == CustomThemeRules.DEFAULT_THEME_ID) {
            return loadActiveTheme(
                CustomThemeRules.DEFAULT_THEME_ID,
                CustomThemeRules.DEFAULT_THEME_NAME,
            )
        }
        val repo = CustomThemeRepository(context)
        val theme = repo.findTheme(themeId)
        val files = theme?.let { repo.getImageFiles(it) }.orEmpty()
        return if (theme != null && theme.isValid && files.size == CustomThemeRules.MAX_IMAGES && files.all { it.exists() }) {
            ActiveTheme(
                id = theme.id,
                name = theme.name,
                tileDrawables = defaultTileDrawables,
                customImageFiles = files,
                hammerDrawable = R.drawable.tile_hammer_gold,
            )
        } else {
            loadActiveTheme(
                CustomThemeRules.DEFAULT_THEME_ID,
                CustomThemeRules.DEFAULT_THEME_NAME,
            )
        }
    }
}
