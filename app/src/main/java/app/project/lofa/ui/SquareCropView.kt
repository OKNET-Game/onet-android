package app.project.lofa.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import app.project.lofa.theme.ThemeImageProcessor
import kotlin.math.max
import kotlin.math.min

class SquareCropView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {

    var onZoomChanged: ((Float) -> Unit)? = null
    var onLowResChanged: ((Boolean) -> Unit)? = null

    private val density = resources.displayMetrics.density
    private val cardRadius = 14f * density
    private val cardRect = RectF()
    private val cardClipPath = Path()

    private var sourceBitmap: Bitmap? = null
    private var sourceScaleX = 1f
    private var sourceScaleY = 1f

    private val cropRect = RectF()
    private val drawMatrix = Matrix()
    private val imagePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val scrimPaint = Paint().apply { color = 0x99161934.toInt() }
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2f * density
        color = 0xFF35C2B5.toInt()
    }
    private val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1f * density
        color = 0x80FFFFFF.toInt()
    }
    private val handlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.WHITE
    }
    private val frameBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF23274A.toInt()
    }

    private var minScale = 1f
    private var maxScale = 4f
    private var currentScale = 1f
    private var offsetX = 0f
    private var offsetY = 0f
    private var lastTouchX = 0f
    private var lastTouchY = 0f
    private var activePointerId = MotionEvent.INVALID_POINTER_ID
    private var lastLowResReported: Boolean? = null

    private val scaleDetector = ScaleGestureDetector(
        context,
        object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScale(detector: ScaleGestureDetector): Boolean {
                val bmp = sourceBitmap ?: return false
                if (cropRect.isEmpty) return false
                val target = (currentScale * detector.scaleFactor).coerceIn(minScale, maxScale)
                currentScale = target
                clampOffsets(bmp)
                notifyZoomAndResolution()
                invalidate()
                return true
            }
        },
    )

    fun setSourceBitmap(bitmap: Bitmap, origScaleX: Float, origScaleY: Float) {
        sourceBitmap = bitmap
        sourceScaleX = origScaleX
        sourceScaleY = origScaleY
        lastLowResReported = null
        resetTransform()
        invalidate()
    }

    fun clearBitmap() {
        sourceBitmap = null
        lastLowResReported = null
        invalidate()
    }

    fun updateBitmapAfterRotate(rotated: Bitmap) {
        sourceBitmap = rotated
        val tmp = sourceScaleX
        sourceScaleX = sourceScaleY
        sourceScaleY = tmp
        resetTransform()
        invalidate()
    }

    fun setZoomFraction(fraction: Float) {
        val bmp = sourceBitmap ?: return
        if (cropRect.isEmpty) return
        val clamped = fraction.coerceIn(0f, 1f)
        currentScale = minScale + (maxScale - minScale) * clamped
        clampOffsets(bmp)
        notifyLowResOnly()
        invalidate()
    }

    fun getCropRectInBitmap(): RectF {
        val bmp = sourceBitmap ?: return RectF()
        val halfCrop = cropRect.width() / 2f
        val left = bmp.width / 2f + (-halfCrop - offsetX) / currentScale
        val top = bmp.height / 2f + (-halfCrop - offsetY) / currentScale
        val size = cropRect.width() / currentScale
        return RectF(left, top, left + size, top + size)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        cardRect.set(0f, 0f, w.toFloat(), h.toFloat())
        cardClipPath.reset()
        cardClipPath.addRoundRect(cardRect, cardRadius, cardRadius, Path.Direction.CW)

        val minSide = min(w, h).toFloat()
        val pad = (minSide * 0.065f).coerceIn(14f * density, 26f * density)
        val cropSide = (minSide - pad * 2f).coerceAtLeast(1f)
        val cx = w / 2f
        val cy = h / 2f
        cropRect.set(cx - cropSide / 2f, cy - cropSide / 2f, cx + cropSide / 2f, cy + cropSide / 2f)
        resetTransform()
    }

    private fun resetTransform() {
        val bmp = sourceBitmap ?: return
        if (cropRect.isEmpty) return
        minScale = max(cropRect.width() / bmp.width, cropRect.height() / bmp.height)
        maxScale = minScale * MAX_ZOOM_FACTOR
        currentScale = minScale
        offsetX = 0f
        offsetY = 0f
        notifyZoomAndResolution()
    }

    private fun clampOffsets(bmp: Bitmap) {
        val halfScaledW = bmp.width * currentScale / 2f
        val halfScaledH = bmp.height * currentScale / 2f
        val halfCrop = cropRect.width() / 2f
        val maxDx = (halfScaledW - halfCrop).coerceAtLeast(0f)
        val maxDy = (halfScaledH - halfCrop).coerceAtLeast(0f)
        offsetX = offsetX.coerceIn(-maxDx, maxDx)
        offsetY = offsetY.coerceIn(-maxDy, maxDy)
    }

    private fun notifyZoomAndResolution() {
        val span = (maxScale - minScale).coerceAtLeast(0.0001f)
        val fraction = ((currentScale - minScale) / span).coerceIn(0f, 1f)
        onZoomChanged?.invoke(fraction)
        notifyLowResOnly()
    }

    private fun notifyLowResOnly() {
        val bmp = sourceBitmap ?: return
        if (cropRect.isEmpty) return
        val cropBitmapSide = cropRect.width() / currentScale
        val effW = cropBitmapSide * sourceScaleX
        val effH = cropBitmapSide * sourceScaleY
        val isLowRes = min(effW, effH) < ThemeImageProcessor.TILE_SIZE_PX
        if (lastLowResReported != isLowRes) {
            lastLowResReported = isLowRes
            onLowResChanged?.invoke(isLowRes)
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (sourceBitmap == null) return false
        scaleDetector.onTouchEvent(event)

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                activePointerId = event.getPointerId(0)
                lastTouchX = event.x
                lastTouchY = event.y
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                if (!scaleDetector.isInProgress) {
                    val idx = event.findPointerIndex(activePointerId)
                    if (idx >= 0) {
                        val x = event.getX(idx)
                        val y = event.getY(idx)
                        offsetX += x - lastTouchX
                        offsetY += y - lastTouchY
                        lastTouchX = x
                        lastTouchY = y
                        sourceBitmap?.let { clampOffsets(it) }
                        invalidate()
                    }
                }
                return true
            }
            MotionEvent.ACTION_POINTER_UP -> {
                val upIndex = event.actionIndex
                if (event.getPointerId(upIndex) == activePointerId) {
                    val newIndex = if (upIndex == 0) 1 else 0
                    activePointerId = event.getPointerId(newIndex)
                    lastTouchX = event.getX(newIndex)
                    lastTouchY = event.getY(newIndex)
                }
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                activePointerId = MotionEvent.INVALID_POINTER_ID
                performClick()
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }

    override fun onDraw(canvas: Canvas) {
        if (cardRect.isEmpty) return
        canvas.drawRoundRect(cardRect, cardRadius, cardRadius, frameBgPaint)

        canvas.save()
        canvas.clipPath(cardClipPath)

        val bmp = sourceBitmap
        if (bmp != null && !bmp.isRecycled && !cropRect.isEmpty) {
            drawMatrix.reset()
            drawMatrix.postTranslate(-bmp.width / 2f, -bmp.height / 2f)
            drawMatrix.postScale(currentScale, currentScale)
            drawMatrix.postTranslate(cropRect.centerX() + offsetX, cropRect.centerY() + offsetY)
            canvas.drawBitmap(bmp, drawMatrix, imagePaint)
        }

        if (!cropRect.isEmpty) {
            val w = width.toFloat()
            val h = height.toFloat()
            canvas.drawRect(0f, 0f, w, cropRect.top, scrimPaint)
            canvas.drawRect(0f, cropRect.bottom, w, h, scrimPaint)
            canvas.drawRect(0f, cropRect.top, cropRect.left, cropRect.bottom, scrimPaint)
            canvas.drawRect(cropRect.right, cropRect.top, w, cropRect.bottom, scrimPaint)
        }
        canvas.restore()

        if (cropRect.isEmpty) return

        val third = cropRect.width() / 3f
        for (i in 1..2) {
            val gx = cropRect.left + third * i
            val gy = cropRect.top + third * i
            canvas.drawLine(gx, cropRect.top, gx, cropRect.bottom, gridPaint)
            canvas.drawLine(cropRect.left, gy, cropRect.right, gy, gridPaint)
        }

        canvas.drawRect(cropRect, borderPaint)
        val hs = 4.5f * density
        val corners = listOf(
            cropRect.left to cropRect.top,
            cropRect.right to cropRect.top,
            cropRect.left to cropRect.bottom,
            cropRect.right to cropRect.bottom,
        )
        corners.forEach { (cx, cy) ->
            canvas.drawRect(cx - hs, cy - hs, cx + hs, cy + hs, handlePaint)
        }
    }

    companion object {
        private const val MAX_ZOOM_FACTOR = 4f
    }
}
