package app.project.lofa.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.widget.ImageView
import androidx.annotation.DrawableRes
import androidx.core.graphics.drawable.RoundedBitmapDrawableFactory
import app.project.lofa.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

/**
 * Mengelola avatar default (tema makanan) dan penyimpanan lokal foto avatar custom dari galeri.
 */
object AvatarStore {
    const val KEY_CUSTOM = "custom"
    val DEFAULT_KEYS = listOf("food_02", "food_04", "food_06", "food_14")

    private const val DIR = "avatars"
    private const val FILE = "custom_avatar.jpg"
    private const val SIZE = 256
    private const val JPEG_QUALITY = 90

    @DrawableRes
    fun drawableFor(key: String): Int? = when (key) {
        "food_02" -> R.drawable.tile_default_02
        "food_04" -> R.drawable.tile_default_04
        "food_06" -> R.drawable.tile_default_06
        "food_14" -> R.drawable.tile_default_14
        else -> null
    }

    fun customFile(context: Context): File = File(File(context.filesDir, DIR), FILE)

    fun hasCustom(context: Context): Boolean = customFile(context).exists()

    fun deleteCustom(context: Context) {
        runCatching { customFile(context).delete() }
    }

    /**
     * Mendekode gambar dari [uri], memotong persegi di tengah, memperkecil ke [SIZE]x[SIZE],
     * lalu menyimpan sebagai JPEG ke penyimpanan internal aplikasi.
     */
    suspend fun saveCustom(context: Context, uri: Uri): File = withContext(Dispatchers.IO) {
        val decoded = decodeBitmap(context, uri)
            ?: throw IllegalStateException("Gagal membaca file gambar")

        val side = minOf(decoded.width, decoded.height)
        val x = (decoded.width - side) / 2
        val y = (decoded.height - side) / 2
        val cropped = Bitmap.createBitmap(decoded, x, y, side, side)
        val scaled = if (side != SIZE) {
            Bitmap.createScaledBitmap(cropped, SIZE, SIZE, true)
        } else {
            cropped
        }

        val target = customFile(context)
        target.parentFile?.mkdirs()
        FileOutputStream(target).use { out ->
            if (!scaled.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)) {
                throw IllegalStateException("Gagal menyimpan gambar avatar")
            }
        }

        if (scaled !== cropped && !scaled.isRecycled) scaled.recycle()
        if (cropped !== decoded && !cropped.isRecycled) cropped.recycle()
        if (!decoded.isRecycled) decoded.recycle()

        target
    }

    /**
     * Menampilkan avatar ke [imageView]. Mengembalikan true bila avatar berhasil ditampilkan,
     * atau false jika pemanggil perlu menampilkan fallback bawaannya.
     */
    fun bind(imageView: ImageView, avatarKey: String?): Boolean {
        if (avatarKey.isNullOrBlank()) return false

        val defaultRes = drawableFor(avatarKey)
        if (defaultRes != null) {
            imageView.scaleType = ImageView.ScaleType.FIT_CENTER
            imageView.setImageResource(defaultRes)
            return true
        }

        if (avatarKey == KEY_CUSTOM) {
            val file = customFile(imageView.context)
            if (file.exists()) {
                val bmp = BitmapFactory.decodeFile(file.absolutePath) ?: return false
                val rounded = RoundedBitmapDrawableFactory.create(imageView.resources, bmp).apply {
                    isCircular = true
                }
                imageView.scaleType = ImageView.ScaleType.FIT_CENTER
                imageView.setImageDrawable(rounded)
                return true
            }
        }

        return false
    }

    private fun decodeBitmap(context: Context, uri: Uri): Bitmap? = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val source = ImageDecoder.createSource(context.contentResolver, uri)
            ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val sample = calculateSampleSize(info.size.width, info.size.height, SIZE * 2)
                if (sample > 1) {
                    decoder.setTargetSampleSize(sample)
                }
            }
        } else {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, bounds)
            }
            val options = BitmapFactory.Options().apply {
                inSampleSize = calculateSampleSize(bounds.outWidth, bounds.outHeight, SIZE * 2)
            }
            context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, options)
            }
        }
    }.getOrNull()

    private fun calculateSampleSize(width: Int, height: Int, reqSize: Int): Int {
        var sample = 1
        if (width > reqSize || height > reqSize) {
            val halfW = width / 2
            val halfH = height / 2
            while ((halfW / sample) >= reqSize && (halfH / sample) >= reqSize) {
                sample *= 2
            }
        }
        return sample
    }
}
