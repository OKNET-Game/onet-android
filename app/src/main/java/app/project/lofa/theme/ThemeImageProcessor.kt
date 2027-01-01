package app.project.lofa.theme

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import android.os.StatFs
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.security.MessageDigest
import java.util.UUID
import kotlin.math.max
import kotlin.math.roundToInt

enum class ThemeImageError {
    STORAGE_FULL,
    CORRUPT_IMAGE,
}

sealed interface DecodeCropResult {
    data class Success(
        val bitmap: Bitmap,
        val sourceScaleX: Float,
        val sourceScaleY: Float,
    ) : DecodeCropResult

    data class Error(val reason: ThemeImageError) : DecodeCropResult
}

sealed interface SaveWebpResult {
    data class Success(val fileName: String) : SaveWebpResult
    data class Error(val reason: ThemeImageError) : SaveWebpResult
}

object ThemeImageProcessor {

    const val TILE_SIZE_PX = 256
    private const val MAX_PREVIEW_DIM = 1280
    private const val WEBP_QUALITY = 85
    private const val MIN_FREE_BYTES = 2L * 1024L * 1024L // 2 MB buffer aman

    /** Hitung SHA-256 streaming dari URI tanpa memuat seluruh file ke RAM. */
    fun computeSha256(context: Context, uri: Uri): String? = runCatching {
        val digest = MessageDigest.getInstance("SHA-256")
        val input = context.contentResolver.openInputStream(uri) ?: return null
        input.use { stream ->
            val buffer = ByteArray(8192)
            while (true) {
                val read = stream.read(buffer)
                if (read <= 0) break
                digest.update(buffer, 0, read)
            }
        }
        digest.digest().joinToString("") { "%02x".format(it) }
    }.getOrNull()

    /** Decode foto besar secara hemat memori (<= 1280px) dan terapkan orientasi EXIF. */
    fun decodeForCrop(context: Context, uri: Uri): DecodeCropResult {
        val resolver = context.contentResolver
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            val boundsStream = resolver.openInputStream(uri)
                ?: return DecodeCropResult.Error(ThemeImageError.CORRUPT_IMAGE)
            boundsStream.use {
                BitmapFactory.decodeStream(it, null, bounds)
            }

            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
                return DecodeCropResult.Error(ThemeImageError.CORRUPT_IMAGE)
            }

            val orientation = runCatching {
                resolver.openInputStream(uri)?.use { stream ->
                    ExifInterface(stream).getAttributeInt(
                        ExifInterface.TAG_ORIENTATION,
                        ExifInterface.ORIENTATION_NORMAL,
                    )
                } ?: ExifInterface.ORIENTATION_NORMAL
            }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

            val sampleSize = computeInSampleSize(bounds.outWidth, bounds.outHeight, MAX_PREVIEW_DIM)
            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val raw = resolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, decodeOpts)
            } ?: return DecodeCropResult.Error(ThemeImageError.CORRUPT_IMAGE)

            val matrix = exifMatrix(orientation)
            val oriented = if (!matrix.isIdentity) {
                val rotated = Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true)
                if (rotated !== raw) raw.recycle()
                rotated
            } else {
                raw
            }

            val swapsAxes = orientation == ExifInterface.ORIENTATION_ROTATE_90 ||
                    orientation == ExifInterface.ORIENTATION_ROTATE_270 ||
                    orientation == ExifInterface.ORIENTATION_TRANSPOSE ||
                    orientation == ExifInterface.ORIENTATION_TRANSVERSE

            val origW = if (swapsAxes) bounds.outHeight else bounds.outWidth
            val origH = if (swapsAxes) bounds.outWidth else bounds.outHeight

            DecodeCropResult.Success(
                bitmap = oriented,
                sourceScaleX = origW.toFloat() / oriented.width.toFloat(),
                sourceScaleY = origH.toFloat() / oriented.height.toFloat(),
            )
        } catch (_: OutOfMemoryError) {
            DecodeCropResult.Error(ThemeImageError.CORRUPT_IMAGE)
        } catch (_: Exception) {
            DecodeCropResult.Error(ThemeImageError.CORRUPT_IMAGE)
        } catch (e: Exception) {
        android.util.Log.e("ThemeImageProcessor", "Failed to decode $uri", e)
        DecodeCropResult.Error(ThemeImageError.CORRUPT_IMAGE)
    }

}

    fun rotate90(src: Bitmap): Bitmap {
        val m = Matrix().apply { postRotate(90f) }
        return Bitmap.createBitmap(src, 0, 0, src.width, src.height, m, true)
    }

    /** Crop area 1:1 -> resize 256x256 -> simpan WebP secara atomik di internal storage. */
    fun saveCroppedWebP(
        context: Context,
        themeId: String,
        sourceBitmap: Bitmap,
        cropRectInBitmap: RectF,
    ): SaveWebpResult {
        val repo = CustomThemeRepository(context)
        val dir = repo.themeDir(themeId)
        if (!dir.exists() && !dir.mkdirs()) {
            return SaveWebpResult.Error(ThemeImageError.STORAGE_FULL)
        }

        if (!hasEnoughSpace(dir)) {
            return SaveWebpResult.Error(ThemeImageError.STORAGE_FULL)
        }

        val left = cropRectInBitmap.left.roundToInt().coerceIn(0, sourceBitmap.width - 1)
        val top = cropRectInBitmap.top.roundToInt().coerceIn(0, sourceBitmap.height - 1)
        val right = cropRectInBitmap.right.roundToInt().coerceIn(left + 1, sourceBitmap.width)
        val bottom = cropRectInBitmap.bottom.roundToInt().coerceIn(top + 1, sourceBitmap.height)
        val srcRect = Rect(left, top, right, bottom)
        val dstRect = Rect(0, 0, TILE_SIZE_PX, TILE_SIZE_PX)

        val fileName = "tile_${UUID.randomUUID()}.webp"
        val tmpFile = File(dir, "$fileName.tmp")
        val finalFile = File(dir, fileName)

        var outputBitmap: Bitmap? = null
        return try {
            outputBitmap = Bitmap.createBitmap(TILE_SIZE_PX, TILE_SIZE_PX, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(outputBitmap)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            canvas.drawBitmap(sourceBitmap, srcRect, dstRect, paint)

            val format = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                Bitmap.CompressFormat.WEBP_LOSSY
            } else {
                @Suppress("DEPRECATION")
                Bitmap.CompressFormat.WEBP
            }

            FileOutputStream(tmpFile).use { out ->
                val ok = outputBitmap.compress(format, WEBP_QUALITY, out)
                out.flush()
                if (!ok) throw IOException("WebP compress returned false")
            }
            if (!tmpFile.renameTo(finalFile)) {
                tmpFile.copyTo(finalFile, overwrite = true)
                tmpFile.delete()
            }
            SaveWebpResult.Success(fileName)
        } catch (e: OutOfMemoryError) {
            runCatching { tmpFile.delete() }
            SaveWebpResult.Error(ThemeImageError.CORRUPT_IMAGE)
        } catch (e: Exception) {
            runCatching { tmpFile.delete() }
            val reason = if (isStorageFull(e) || !hasEnoughSpace(dir)) {
                ThemeImageError.STORAGE_FULL
            } else {
                ThemeImageError.CORRUPT_IMAGE
            }
            SaveWebpResult.Error(reason)
        } finally {
            outputBitmap?.recycle()
        }
    }

    private fun computeInSampleSize(width: Int, height: Int, maxDim: Int): Int {
        var sample = 1
        val largest = max(width, height)
        while ((largest / sample) > maxDim * 2) {
            sample *= 2
        }
        return sample.coerceAtLeast(1)
    }

    private fun hasEnoughSpace(dir: File): Boolean = runCatching {
        StatFs(dir.absolutePath).availableBytes >= MIN_FREE_BYTES
    }.getOrDefault(true)

    private fun isStorageFull(e: Throwable): Boolean {
        val msg = e.message?.lowercase().orEmpty()
        return msg.contains("enospc") || msg.contains("no space") || msg.contains("space left")
    }

    private fun exifMatrix(orientation: Int): Matrix = Matrix().apply {
        when (orientation) {
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> setScale(-1f, 1f)
            ExifInterface.ORIENTATION_ROTATE_180 -> setRotate(180f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> { setRotate(180f); postScale(-1f, 1f) }
            ExifInterface.ORIENTATION_TRANSPOSE -> { setRotate(90f); postScale(-1f, 1f) }
            ExifInterface.ORIENTATION_ROTATE_90 -> setRotate(90f)
            ExifInterface.ORIENTATION_TRANSVERSE -> { setRotate(-90f); postScale(-1f, 1f) }
            ExifInterface.ORIENTATION_ROTATE_270 -> setRotate(-90f)
        }
    }
}
