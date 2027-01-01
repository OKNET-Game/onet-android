package app.project.lofa.theme

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

/**
 * Penyimpanan lokal daftar tema custom (metadata JSON di SharedPreferences + file WebP di internal storage).
 */
class CustomThemeRepository(context: Context) {

    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val themesRootDir = File(appContext.filesDir, THEMES_DIR_NAME)

    fun createNewThemeId(): String = "custom_${UUID.randomUUID()}"

    fun themeDir(themeId: String): File {
        val safeId = themeId.replace(Regex("[^a-zA-Z0-9_-]"), "_")
        return File(themesRootDir, safeId)
    }

    fun imageFile(themeId: String, fileName: String): File = File(themeDir(themeId), fileName)

    fun getImageFiles(theme: CustomTheme): List<File> =
        theme.images.map { imageFile(theme.id, it.fileName) }

    fun loadThemes(): List<CustomTheme> {
        val raw = prefs.getString(KEY_THEMES, null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.getJSONObject(i)
                    val id = obj.getString("id")
                    val kindsArray = obj.optJSONArray("previewKinds")
                    val kinds = buildList {
                        if (kindsArray != null) {
                            for (j in 0 until kindsArray.length()) add(kindsArray.getInt(j))
                        }
                    }.ifEmpty { listOf(0, 1, 2, 3) }

                    val imagesArray = obj.optJSONArray("images")
                    val images = buildList {
                        if (imagesArray != null) {
                            for (j in 0 until imagesArray.length()) {
                                val imgObj = imagesArray.getJSONObject(j)
                                val fileName = imgObj.optString("fileName")
                                val hash = imgObj.optString("hash")
                                if (fileName.isNotBlank() && imageFile(id, fileName).exists()) {
                                    add(CustomThemeImage(fileName = fileName, hash = hash))
                                }
                            }
                        }
                    }.take(CustomThemeRules.MAX_IMAGES)

                    add(
                        CustomTheme(
                            id = id,
                            name = obj.getString("name"),
                            images = images,
                            previewKinds = kinds,
                            createdAt = obj.optLong("createdAt", 0L),
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun findTheme(id: String): CustomTheme? = loadThemes().firstOrNull { it.id == id }

    fun upsertTheme(theme: CustomTheme): List<CustomTheme> {
        val current = loadThemes().toMutableList()
        val index = current.indexOfFirst { it.id == theme.id }
        if (index >= 0) current[index] = theme else current.add(0, theme)
        persist(current)
        cleanupUnreferencedFiles(theme.id, theme.images.map { it.fileName }.toSet())
        return current
    }

    fun duplicateTheme(source: CustomTheme): CustomTheme {
        val existing = loadThemes()
        val newId = createNewThemeId()
        val copyBase = CustomThemeRules.duplicate(
            source = source,
            newId = newId,
            nowMs = System.currentTimeMillis(),
            existingNames = existing.map { it.name }.toSet(),
        )
        val dstDir = themeDir(newId).apply { mkdirs() }
        val copiedImages = buildList {
            source.images.forEach { img ->
                val srcFile = imageFile(source.id, img.fileName)
                if (srcFile.exists()) {
                    val dstName = "tile_${UUID.randomUUID()}.webp"
                    val dstFile = File(dstDir, dstName)
                    runCatching { srcFile.copyTo(dstFile, overwrite = true) }.onSuccess {
                        add(CustomThemeImage(fileName = dstName, hash = img.hash))
                    }
                }
            }
        }
        val copy = copyBase.copy(images = copiedImages)
        upsertTheme(copy)
        return copy
    }

    fun deleteTheme(id: String): List<CustomTheme> {
        val remaining = loadThemes().filterNot { it.id == id }
        persist(remaining)
        runCatching { themeDir(id).deleteRecursively() }
        return remaining
    }

    /** Hapus file WebP yatim di dalam folder tema (misal saat user batal/hapus slot). */
    fun cleanupUnreferencedFiles(themeId: String, keepFileNames: Set<String>) {
        val dir = themeDir(themeId)
        if (!dir.exists()) return
        dir.listFiles()?.forEach { file ->
            if (file.name !in keepFileNames) {
                runCatching { file.delete() }
            }
        }
        if (dir.listFiles().isNullOrEmpty()) {
            runCatching { dir.delete() }
        }
    }

    fun clearAllThemes() {
        prefs.edit().remove(KEY_THEMES).apply()
        runCatching { themesRootDir.deleteRecursively() }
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
                val imagesArr = JSONArray()
                theme.images.forEach { img ->
                    imagesArr.put(
                        JSONObject().apply {
                            put("fileName", img.fileName)
                            put("hash", img.hash)
                        }
                    )
                }
                put("images", imagesArr)
            }
            array.put(obj)
        }
        prefs.edit().putString(KEY_THEMES, array.toString()).apply()
    }

    companion object {
        private const val PREFS_NAME = "oknet_custom_themes"
        private const val KEY_THEMES = "themes_json"
        private const val THEMES_DIR_NAME = "themes"
    }
}
