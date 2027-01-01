package app.project.lofa.ui

import android.annotation.SuppressLint
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup

/**
 * Menggeser isi tombol (teks/ikon) turun tepat 3 dp saat ditekan agar sinkron
 * dengan layer-list pada @drawable/bg_primary_button.
 * Asumsi tombol sudah memiliki paddingBottom minimal 3 dp sesuai aturan bg_primary_button.xml.
 */
@SuppressLint("ClickableViewAccessibility")
fun View.enablePrimaryPressShift(shiftDp: Float? = null) {
    val density = resources.displayMetrics.density
    val baseLeft = paddingLeft
    val baseTop = paddingTop
    val baseRight = paddingRight
    val baseBottom = paddingBottom

    val shiftPx = when {
        shiftDp != null -> (shiftDp * density).toInt()
        baseBottom > 0 -> baseBottom
        else -> (3f * density).toInt()
    }

    if (this is ViewGroup) {
        clipChildren = false
        clipToPadding = false
    }

    fun applyPressed(pressed: Boolean) {
        if (this is ViewGroup) {
            val dy = if (pressed) shiftPx.toFloat() else 0f
            for (i in 0 until childCount) {
                getChildAt(i).translationY = dy
            }
        } else {
            val dy = if (pressed) shiftPx else 0
            val safeBottom = (baseBottom - dy).coerceAtLeast(0)
            val actualShift = baseBottom - safeBottom
            setPadding(baseLeft, baseTop + actualShift, baseRight, safeBottom)
        }
    }

    setOnTouchListener { v, event ->
        if (!v.isEnabled) {
            applyPressed(false)
            return@setOnTouchListener false
        }
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> applyPressed(true)
            MotionEvent.ACTION_MOVE -> {
                val inside = event.x in 0f..v.width.toFloat() && event.y in 0f..v.height.toFloat()
                applyPressed(inside)
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> applyPressed(false)
        }
        false // tetap false agar OnClickListener dan state_pressed berjalan normal
    }
}
