package lat.pam.oknet.theme

import androidx.annotation.DrawableRes
import lat.pam.oknet.R

/**
 * Konfigurasi tema tile yang sedang aktif digunakan oleh permainan.
 */
data class ActiveTheme(
    val id: String,
    val name: String,
    @DrawableRes val tileDrawables: List<Int>,
    @DrawableRes val hammerDrawable: Int = R.drawable.tile_hammer_gold
)

/**
 * Memuat aset tema aktif berdasarkan ID tema yang tersimpan di penyimpanan lokal.
 */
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
        R.drawable.tile_default_24
    )

    fun loadActiveTheme(themeId: String, themeName: String): ActiveTheme {
        // Fallback aman ke tema default jika tema custom belum tersedia (PRD §12 poin 2).
        return ActiveTheme(
            id = themeId.ifBlank { DEFAULT_THEME_ID },
            name = themeName.ifBlank { DEFAULT_THEME_NAME },
            tileDrawables = defaultTileDrawables,
            hammerDrawable = R.drawable.tile_hammer_gold
        )
    }

    private const val DEFAULT_THEME_ID = "default_characters"
    private const val DEFAULT_THEME_NAME = "Karakter Default"
}
