package app.project.lofa.ui

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.util.AttributeSet
import android.view.View
import android.view.animation.AccelerateDecelerateInterpolator
import android.view.animation.LinearInterpolator
import androidx.appcompat.content.res.AppCompatResources
import androidx.core.content.ContextCompat
import app.project.lofa.R
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Animasi preview mini-grid 4×4 memakai aset tile aktif (atau default 01..24)
 * sesuai arah pergerakan masing-masing level (L1–L10).
 */
class MechanicIntroView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {

    private data class MiniTile(
        val startCol: Float,
        val startRow: Float,
        val endCol: Float,
        val endRow: Float,
        val kind: Int,
    )

    private data class ArrowSpec(
        val fromCol: Float,
        val fromRow: Float,
        val toCol: Float,
        val toRow: Float,
    )

    private val gridCols = 4
    private val gridRows = 4
    private val interpolator = AccelerateDecelerateInterpolator()

    private val cBoard = ContextCompat.getColor(context, R.color.ok_surface)
    private val cTileBg = ContextCompat.getColor(context, R.color.tile_bg)
    private val cTileBorder = ContextCompat.getColor(context, R.color.tile_border)
    private val cAccent = ContextCompat.getColor(context, R.color.ok_accent)
    private val cPrimary = ContextCompat.getColor(context, R.color.ok_primary)
    private val cDark = ContextCompat.getColor(context, R.color.ok_on_primary)
    private val cWhite = Color.WHITE

    private val defaultTileDrawables: List<Drawable?> = intArrayOf(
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
        R.drawable.tile_default_24,
    ).map { AppCompatResources.getDrawable(context, it) }

    private var lastTileResIds: List<Int> = emptyList()
    private var tileDrawables: List<Drawable?> = defaultTileDrawables

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val dividerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val arrowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create("sans-serif", Typeface.BOLD)
        textAlign = Paint.Align.CENTER
    }
    private val rect = RectF()
    private val rect2 = RectF()

    private var currentLevel = 1
    private var tiles: List<MiniTile> = buildTilesForLevel(1)
    private var arrows: List<ArrowSpec> = buildArrowsForLevel(1)
    private var progress = 0f
    private var animator: ValueAnimator? = null

    /** Pakai gambar tile dari tema aktif; kosong = fallback ke tile_default_01..24. */
    fun setTileResIds(resIds: List<Int>) {
        if (resIds.isEmpty()) {
            lastTileResIds = emptyList()
            tileDrawables = defaultTileDrawables
        } else if (resIds != lastTileResIds) {
            lastTileResIds = resIds.toList()
            tileDrawables = resIds.map { AppCompatResources.getDrawable(context, it) }
        }
        invalidate()
    }

    fun setLevel(level: Int) {
        currentLevel = level.coerceIn(1, 10)
        tiles = buildTilesForLevel(currentLevel)
        arrows = buildArrowsForLevel(currentLevel)
        progress = 0f
        invalidate()
    }

    /** Sinkronkan posisi tile langsung dengan progres bar hijau (0f..1f). */
    fun setProgress(value: Float) {
        progress = value.coerceIn(0f, 1f)
        invalidate()
    }

    fun playForLevel(
        level: Int,
        durationMs: Long = INTRO_MS,
        repeat: Boolean = false,
        onFinished: () -> Unit = {},
    ) {
        cancel()
        setLevel(level)

        var cancelled = false
        animator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = durationMs
            interpolator = LinearInterpolator()
            if (repeat) repeatCount = ValueAnimator.INFINITE
            addUpdateListener {
                progress = it.animatedValue as Float
                invalidate()
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationCancel(animation: Animator) {
                    cancelled = true
                }

                override fun onAnimationEnd(animation: Animator) {
                    animator = null
                    if (!cancelled && !repeat) onFinished()
                }
            })
            start()
        }
    }

    fun cancel() {
        animator?.cancel()
        animator = null
    }

    override fun onDetachedFromWindow() {
        cancel()
        super.onDetachedFromWindow()
    }

    override fun onDraw(c: Canvas) {
        val minSide = min(width, height).toFloat()
        if (minSide <= 0f) return

        val pad = minSide * 0.06f
        val gap = minSide * 0.025f
        val usableW = width - 2 * pad - (gridCols - 1) * gap
        val usableH = height - 2 * pad - (gridRows - 1) * gap
        val tileSize = min(usableW / gridCols, usableH / gridRows).coerceAtLeast(8f)
        val boardW = gridCols * tileSize + (gridCols - 1) * gap
        val boardH = gridRows * tileSize + (gridRows - 1) * gap
        val originX = (width - boardW) / 2f
        val originY = (height - boardH) / 2f

        // Proporsi mengikuti BoardView (desain tile 44, radius 7, border 1, inset 3)
        val radius = tileSize * (7f / 44f)
        val border = (tileSize * (1f / 44f)).coerceAtLeast(1f)
        val inset = tileSize * (3f / 44f)

        // Latar papan mini
        val bgPad = tileSize * 0.20f
        rect.set(originX - bgPad, originY - bgPad, originX + boardW + bgPad, originY + boardH + bgPad)
        fillPaint.color = cBoard
        fillPaint.alpha = 255
        c.drawRoundRect(rect, radius * 1.4f, radius * 1.4f, fillPaint)

        // Slot grid tipis supaya arah perpindahan mudah dibaca
        fillPaint.color = cTileBorder
        fillPaint.alpha = 48
        for (r in 0 until gridRows) {
            for (col in 0 until gridCols) {
                val lx = originX + col * (tileSize + gap)
                val ty = originY + r * (tileSize + gap)
                rect.set(lx, ty, lx + tileSize, ty + tileSize)
                c.drawRoundRect(rect, radius, radius, fillPaint)
            }
        }
        fillPaint.alpha = 255

        // Garis bantu tengah untuk L6–L9
        drawCenterGuides(c, originX, originY, boardW, boardH, tileSize, gap)

        // Fase gerak: 0..0.15 diam → 0.15..0.80 bergeser → 0.80..1.0 diam di posisi akhir
        val rawSlide = ((progress - 0.15f) / 0.65f).coerceIn(0f, 1f)
        val ease = interpolator.getInterpolation(rawSlide)

        for (t in tiles) {
            val col = t.startCol + (t.endCol - t.startCol) * ease
            val row = t.startRow + (t.endRow - t.startRow) * ease
            val lx = originX + col * (tileSize + gap)
            val ty = originY + row * (tileSize + gap)

            val save = c.save()
            if (currentLevel == 1) {
                val pulse = 1f + 0.05f * sin(progress * Math.PI * 2).toFloat()
                c.scale(pulse, pulse, lx + tileSize / 2f, ty + tileSize / 2f)
            }

            rect.set(lx, ty, lx + tileSize, ty + tileSize)
            fillPaint.color = cTileBg
            c.drawRoundRect(rect, radius, radius, fillPaint)

            strokePaint.strokeWidth = border
            strokePaint.color = cTileBorder
            rect2.set(rect)
            rect2.inset(border / 2f, border / 2f)
            c.drawRoundRect(
                rect2,
                (radius - border / 2f).coerceAtLeast(1f),
                (radius - border / 2f).coerceAtLeast(1f),
                strokePaint,
            )

            rect2.set(rect)
            rect2.inset(inset, inset)
            val activeList = tileDrawables.ifEmpty { defaultTileDrawables }
            val index = t.kind % activeList.size
            val drawable = activeList.getOrNull(index)
            if (drawable != null) {
                drawable.setBounds(
                    rect2.left.roundToInt(),
                    rect2.top.roundToInt(),
                    rect2.right.roundToInt(),
                    rect2.bottom.roundToInt(),
                )
                drawable.draw(c)
            } else {
                val fallbackKind = t.kind % TileStyle.FILL.size
                fillPaint.color = TileStyle.FILL[fallbackKind]
                c.drawRoundRect(rect2, tileSize * (5f / 44f), tileSize * (5f / 44f), fillPaint)
                textPaint.textSize = tileSize * 0.45f
                textPaint.color = TileStyle.textColor(fallbackKind, cDark, cWhite)
                val y = rect.centerY() - (textPaint.descent() + textPaint.ascent()) / 2f
                c.drawText(TileStyle.letter(fallbackKind), rect.centerX(), y, textPaint)
            }
            c.restoreToCount(save)
        }

        // Panah arah gerak (jelas selama pergeseran, lalu memudar halus di akhir)
        if (arrows.isNotEmpty()) {
            val arrowAlpha = if (progress < 0.72f) {
                (205f * sin((progress / 0.72f) * Math.PI).toFloat().coerceIn(0.35f, 1f)).toInt()
            } else {
                (205f * 0.35f * (1f - (progress - 0.72f) / 0.28f)).toInt().coerceAtLeast(0)
            }
            if (arrowAlpha > 0) {
                arrowPaint.color = if (currentLevel == 10) cPrimary else cAccent
                arrowPaint.strokeWidth = (tileSize * 0.09f).coerceAtLeast(2f)
                arrowPaint.alpha = arrowAlpha
                for (a in arrows) {
                    val x1 = originX + a.fromCol * (tileSize + gap) + tileSize / 2f
                    val y1 = originY + a.fromRow * (tileSize + gap) + tileSize / 2f
                    val x2 = originX + a.toCol * (tileSize + gap) + tileSize / 2f
                    val y2 = originY + a.toRow * (tileSize + gap) + tileSize / 2f
                    drawArrow(c, x1, y1, x2, y2, tileSize)
                }
            }
        }
    }

    private fun drawCenterGuides(
        c: Canvas,
        originX: Float,
        originY: Float,
        boardW: Float,
        boardH: Float,
        tileSize: Float,
        gap: Float,
    ) {
        dividerPaint.strokeWidth = (tileSize * 0.06f).coerceAtLeast(1.5f)
        dividerPaint.color = if (currentLevel == 8 || currentLevel == 9) cPrimary else cAccent
        dividerPaint.alpha = 200
        dividerPaint.pathEffect = DashPathEffect(floatArrayOf(tileSize * 0.25f, tileSize * 0.16f), 0f)
        when (currentLevel) {
            6, 9 -> {
                val y = originY + 2 * tileSize + 1.5f * gap
                c.drawLine(originX - gap, y, originX + boardW + gap, y, dividerPaint)
            }
            7, 8 -> {
                val x = originX + 2 * tileSize + 1.5f * gap
                c.drawLine(x, originY - gap, x, originY + boardH + gap, dividerPaint)
            }
        }
        dividerPaint.pathEffect = null
    }

    private fun drawArrow(c: Canvas, x1: Float, y1: Float, x2: Float, y2: Float, tileSize: Float) {
        val dx = x2 - x1
        val dy = y2 - y1
        val len = hypot(dx, dy)
        if (len < 1f) return
        val ux = dx / len
        val uy = dy / len
        val head = tileSize * 0.26f
        val bx = x2 - ux * head
        val by = y2 - uy * head
        c.drawLine(x1, y1, x2, y2, arrowPaint)
        c.drawLine(x2, y2, bx - uy * head * 0.6f, by + ux * head * 0.6f, arrowPaint)
        c.drawLine(x2, y2, bx + uy * head * 0.6f, by - ux * head * 0.6f, arrowPaint)
    }

    private fun buildTilesForLevel(level: Int): List<MiniTile> = when (level) {
        // L1: Diam
        1 -> listOf(
            MiniTile(0f, 0f, 0f, 0f, 0), MiniTile(2f, 0f, 2f, 0f, 3),
            MiniTile(1f, 1f, 1f, 1f, 4), MiniTile(3f, 1f, 3f, 1f, 1),
            MiniTile(0f, 2f, 0f, 2f, 2), MiniTile(2f, 2f, 2f, 2f, 12),
            MiniTile(1f, 3f, 1f, 3f, 10), MiniTile(3f, 3f, 3f, 3f, 13),
        )
        // L2: Bawah
        2 -> (0..3).flatMap { col ->
            listOf(
                MiniTile(col.toFloat(), 0f, col.toFloat(), 2f, col),
                MiniTile(col.toFloat(), 1f, col.toFloat(), 3f, col + 4),
            )
        }
        // L3: Atas
        3 -> (0..3).flatMap { col ->
            listOf(
                MiniTile(col.toFloat(), 2f, col.toFloat(), 0f, col + 2),
                MiniTile(col.toFloat(), 3f, col.toFloat(), 1f, col + 6),
            )
        }
        // L4: Kanan
        4 -> (0..3).flatMap { row ->
            listOf(
                MiniTile(0f, row.toFloat(), 2f, row.toFloat(), row + 1),
                MiniTile(1f, row.toFloat(), 3f, row.toFloat(), row + 8),
            )
        }
        // L5: Kiri
        5 -> (0..3).flatMap { row ->
            listOf(
                MiniTile(2f, row.toFloat(), 0f, row.toFloat(), row + 3),
                MiniTile(3f, row.toFloat(), 1f, row.toFloat(), row + 10),
            )
        }
        // L6: 2 baris atas ke kanan, 2 baris bawah ke kiri
        6 -> listOf(
            MiniTile(0f, 0f, 2f, 0f, 0), MiniTile(1f, 0f, 3f, 0f, 4),
            MiniTile(0f, 1f, 2f, 1f, 1), MiniTile(1f, 1f, 3f, 1f, 5),
            MiniTile(2f, 2f, 0f, 2f, 2), MiniTile(3f, 2f, 1f, 2f, 12),
            MiniTile(2f, 3f, 0f, 3f, 3), MiniTile(3f, 3f, 1f, 3f, 13),
        )
        // L7: 2 kolom kiri ke atas, 2 kolom kanan ke bawah
        7 -> listOf(
            MiniTile(0f, 2f, 0f, 0f, 0), MiniTile(0f, 3f, 0f, 1f, 4),
            MiniTile(1f, 2f, 1f, 0f, 1), MiniTile(1f, 3f, 1f, 1f, 5),
            MiniTile(2f, 0f, 2f, 2f, 2), MiniTile(2f, 1f, 2f, 3f, 12),
            MiniTile(3f, 0f, 3f, 2f, 3), MiniTile(3f, 1f, 3f, 3f, 13),
        )
        // L8: Merapat ke garis tengah vertikal
        8 -> (0..3).flatMap { row ->
            listOf(
                MiniTile(0f, row.toFloat(), 1f, row.toFloat(), row),
                MiniTile(3f, row.toFloat(), 2f, row.toFloat(), row + 10),
            )
        }
        // L9: Merapat ke garis tengah horizontal
        9 -> (0..3).flatMap { col ->
            listOf(
                MiniTile(col.toFloat(), 0f, col.toFloat(), 1f, col + 2),
                MiniTile(col.toFloat(), 3f, col.toFloat(), 2f, col + 12),
            )
        }
        // L10: Diagonal atas-kanan serempak (+1, -1) tanpa overlap
        else -> listOf(
            MiniTile(2f, 1f, 3f, 0f, 3),
            MiniTile(1f, 2f, 2f, 1f, 12),
            MiniTile(0f, 3f, 1f, 2f, 13),
            MiniTile(1f, 1f, 2f, 0f, 4),
            MiniTile(0f, 2f, 1f, 1f, 1),
            MiniTile(2f, 2f, 3f, 1f, 2),
            MiniTile(1f, 3f, 2f, 2f, 10),
        )
    }

    private fun buildArrowsForLevel(level: Int): List<ArrowSpec> = when (level) {
        2 -> listOf(ArrowSpec(1.5f, 0.3f, 1.5f, 2.7f))
        3 -> listOf(ArrowSpec(1.5f, 2.7f, 1.5f, 0.3f))
        4 -> listOf(ArrowSpec(0.3f, 1.5f, 2.7f, 1.5f))
        5 -> listOf(ArrowSpec(2.7f, 1.5f, 0.3f, 1.5f))
        6 -> listOf(ArrowSpec(0.3f, 0.5f, 2.7f, 0.5f), ArrowSpec(2.7f, 2.5f, 0.3f, 2.5f))
        7 -> listOf(ArrowSpec(0.5f, 2.7f, 0.5f, 0.3f), ArrowSpec(2.5f, 0.3f, 2.5f, 2.7f))
        8 -> listOf(ArrowSpec(0.1f, 1.5f, 1.3f, 1.5f), ArrowSpec(2.9f, 1.5f, 1.7f, 1.5f))
        9 -> listOf(ArrowSpec(1.5f, 0.1f, 1.5f, 1.3f), ArrowSpec(1.5f, 2.9f, 1.5f, 1.7f))
        10 -> listOf(ArrowSpec(0.3f, 2.7f, 2.7f, 0.3f))
        else -> emptyList()
    }

    companion object {
        const val INTRO_MS = 1200L
    }
}
