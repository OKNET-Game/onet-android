package lat.pam.oknet.theme

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/**
 * Penyimpanan lokal daftar tema custom (S7) di perangkat menggunakan SharedPreferences (JSON).
 */
class CustomThemeRepository(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun loadThemes(): List<CustomTheme> {
        val raw = prefs.getString(KEY_THEMES, null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.getJSONObject(i)
                    val kindsArray = obj.optJSONArray("previewKinds")
                    val kinds = buildList {
                        if (kindsArray != null) {
                            for (j in 0 until kindsArray.length()) {
                                add(kindsArray.getInt(j))
                            }
                        }
                    }.ifEmpty { listOf(0, 1, 2, 3) }
                    add(
                        CustomTheme(
                            id = obj.getString("id"),
                            name = obj.getString("name"),
                            imageCount = CustomThemeRules.clampImageCount(obj.optInt("imageCount", 0)),
                            previewKinds = kinds,
                            createdAt = obj.optLong("createdAt", 0L),
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun upsertTheme(theme: CustomTheme): List<CustomTheme> {
        val current = loadThemes().toMutableList()
        val index = current.indexOfFirst { it.id == theme.id }
        if (index >= 0) {
            current[index] = theme
        } else {
            current.add(0, theme)
        }
        persist(current)
        return current
    }

    fun createTheme(name: String, imageCount: Int): CustomTheme {
        val seed = (name.hashCode() and 0x7FFFFFFF) % 20
        val kinds = listOf(seed % 24, (seed + 3) % 24, (seed + 7) % 24, (seed + 11) % 24)
        val created = CustomTheme(
            id = "custom_${UUID.randomUUID()}",
            name = CustomThemeRules.normalizeName(name),
            imageCount = CustomThemeRules.clampImageCount(imageCount),
            previewKinds = kinds,
            createdAt = System.currentTimeMillis(),
        )
        upsertTheme(created)
        return created
    }

    fun duplicateTheme(source: CustomTheme): CustomTheme {
        val copy = CustomThemeRules.duplicate(
            source = source,
            newId = "custom_${UUID.randomUUID()}",
            nowMs = System.currentTimeMillis(),
        )
        upsertTheme(copy)
        return copy
    }

    fun deleteTheme(id: String): List<CustomTheme> {
        val remaining = loadThemes().filterNot { it.id == id }
        persist(remaining)
        return remaining
    }

    fun clearAllThemes() {
        prefs.edit().remove(KEY_THEMES).apply()
    }

    private fun persist(themes: List<CustomTheme>) {
        val array = JSONArray()
        themes.forEach { theme ->
            val obj = JSONObject().apply {
                put("id", theme.id)
                put("name", theme.name)
                put("imageCount", theme.imageCount)
                put("createdAt", theme.createdAt)
                val kindsArr = JSONArray()
                theme.previewKinds.forEach { kindsArr.put(it) }
                put("previewKinds", kindsArr)
            }
            array.put(obj)
        }
        prefs.edit().putString(KEY_THEMES, array.toString()).apply()
    }

    companion object {
        private const val PREFS_NAME = "oknet_custom_themes"
        private const val KEY_THEMES = "themes_json"
    }
}
