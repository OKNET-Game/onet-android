package app.project.lofa.theme

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import java.io.File

/**
 * Cache LRU bitmap tile kustom (shared antara S10 Board Preview dan gameplay BoardView).
 * Menggunakan byteCount (maks ~10 MB) dan menyertakan lastModified + length di key agar
 * penggantian file otomatis meng-invalidate cache.
 */
object ThemeBitmapCache {

    private const val MAX_CACHE_KB = 10 * 1024
    private const val DEFAULT_MAX_DIM_PX = 256

    private val cache = object : LruCache<String, Bitmap>(MAX_CACHE_KB) {
        override fun sizeOf(key: String, value: Bitmap): Int =
            (value.byteCount / 1024).coerceAtLeast(1)
    }

    fun getCached(file: File): Bitmap? {
        if (!file.exists()) return null
        return cache.get(cacheKey(file))?.takeUnless { it.isRecycled }
    }

    /** Decode di background thread (aman untuk 24 WebP 256x256). */
    fun loadOrDecode(file: File, maxDimPx: Int = DEFAULT_MAX_DIM_PX): Bitmap? {
        if (!file.exists()) return null
        val key = cacheKey(file)
        cache.get(key)?.takeUnless { it.isRecycled }?.let { return it }

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, maxDimPx)
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = runCatching {
            BitmapFactory.decodeFile(file.absolutePath, decodeOpts)
        }.getOrNull() ?: return null

        cache.put(key, decoded)
        return decoded
    }

    fun clear() {
        cache.evictAll()
    }

    private fun cacheKey(file: File): String =
        "${file.absolutePath}|${file.lastModified()}|${file.length()}"

    private fun calculateInSampleSize(outW: Int, outH: Int, maxDim: Int): Int {
        var sample = 1
        while ((outW / sample) > maxDim * 1.5f || (outH / sample) > maxDim * 1.5f) {
            sample *= 2
        }
        return sample
    }
}
