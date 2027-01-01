package app.project.lofa.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View
import androidx.core.content.ContextCompat
import app.project.lofa.R
import java.io.File

/** Pratinjau tema: 2x2 kotak (foto WebP custom bila ada, fallback ke warna karakter tema). */
class ThemeThumbView @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null,
) : View(context, attrs) {

    private val cell = resources.getDimension(R.dimen.theme_thumb_cell)
    private val gap = resources.getDimension(R.dimen.theme_thumb_gap)
    private val border = 2f * resources.displayMetrics.density
    private val radius = 5f * resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val rect = RectF()
    private val clipPath = Path()
    private val borderColor = ContextCompat.getColor(context, R.color.tile_bg)

    private var bitmaps: List<Bitmap?> = emptyList()

    var kinds: List<Int> = listOf(0, 1, 2, 3)
        set(value) {
            field = value
            invalidate()
        }

    fun setImageFiles(files: List<File>) {
        val opts = BitmapFactory.Options().apply { inSampleSize = 2 }
        bitmaps = files.take(4).map { f ->
            if (f.exists()) BitmapFactory.decodeFile(f.absolutePath, opts) else null
        }
        invalidate()
    }

    override fun onMeasure(w: Int, h: Int) {
        val size = (cell * 2 + gap).toInt()
        setMeasuredDimension(size, size)
    }

    override fun onDraw(c: Canvas) {
        for (i in 0 until 4) {
            val left = (i % 2) * (cell + gap)
            val top = (i / 2) * (cell + gap)
            rect.set(left, top, left + cell, top + cell)

            val bmp = bitmaps.getOrNull(i)
            if (bmp != null && !bmp.isRecycled) {
                val save = c.save()
                clipPath.reset()
                clipPath.addRoundRect(rect, radius, radius, Path.Direction.CW)
                c.clipPath(clipPath)
                c.drawBitmap(bmp, null, rect, paint)
                c.restoreToCount(save)
            } else {
                val kind = kinds.getOrElse(i) { i } % TileStyle.FILL.size
                paint.style = Paint.Style.FILL
                paint.color = TileStyle.FILL[kind]
                c.drawRoundRect(rect, radius, radius, paint)
            }

            paint.style = Paint.Style.STROKE
            paint.strokeWidth = border
            paint.color = borderColor
            rect.inset(border / 2, border / 2)
            c.drawRoundRect(rect, radius, radius, paint)
            paint.style = Paint.Style.FILL
        }
    }
}
