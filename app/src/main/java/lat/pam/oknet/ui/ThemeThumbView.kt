package lat.pam.oknet.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View
import androidx.core.content.ContextCompat
import lat.pam.oknet.R

/** Pratinjau tema: empat kotak 18 dp (celah 3 dp, border 2 dp tile_bg, radius 5) berwarna karakter tema. */
class ThemeThumbView @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null,
) : View(context, attrs) {

    private val cell = resources.getDimension(R.dimen.theme_thumb_cell)
    private val gap = resources.getDimension(R.dimen.theme_thumb_gap)
    private val border = 2f * resources.displayMetrics.density
    private val radius = 5f * resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()
    private val borderColor = ContextCompat.getColor(context, R.color.tile_bg)

    var kinds: List<Int> = listOf(0, 1, 2, 3)
        set(value) { field = value; invalidate() }

    override fun onMeasure(w: Int, h: Int) {
        val size = (cell * 2 + gap).toInt()
        setMeasuredDimension(size, size)
    }

    override fun onDraw(c: Canvas) {
        kinds.take(4).forEachIndexed { i, kind ->
            val left = (i % 2) * (cell + gap)
            val top = (i / 2) * (cell + gap)
            rect.set(left, top, left + cell, top + cell)
            paint.style = Paint.Style.FILL
            paint.color = TileStyle.FILL[kind]
            c.drawRoundRect(rect, radius, radius, paint)
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = border
            paint.color = borderColor
            rect.inset(border / 2, border / 2)
            c.drawRoundRect(rect, radius, radius, paint)
        }
    }
}
