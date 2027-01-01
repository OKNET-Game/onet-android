package app.project.lofa.ui

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.os.SystemClock
import android.util.AttributeSet
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.view.animation.LinearInterpolator
import androidx.appcompat.content.res.AppCompatResources
import androidx.core.content.ContextCompat
import app.project.lofa.R
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/**
 * Board demo auto-play untuk halaman utama (S2).
 * Mengisi penuh ruang yang diberikan, mencocokkan pasangan tile secara otomatis,
 * lalu menggeser sisa tile dan berganti arah mekanik setiap beberapa match.
 */
class HomeDemoBoardView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {

    private enum class DemoMode {
        DOWN,
        RIGHT,
        UP,
        LEFT,
        SPLIT_H,
        SPLIT_V,
        CONVERGE_H,
        CONVERGE_V,
        DIAGONAL_UP_RIGHT,
    }

    private enum class DemoPhase {
        IDLE,
        SELECT_FIRST,
        SELECT_SECOND,
        MATCH_POP,
        SLIDE,
        REFILL,
    }

    private data class DemoTile(
        val id: Int,
        val kind: Int,
        val isHammer: Boolean = false,
    )

    private data class GridPoint(val row: Int, val col: Int)

    private data class MatchCandidate(
        val firstIndex: Int,
        val secondIndex: Int,
        val path: List<GridPoint>,
        val isHammer: Boolean,
    )

    private data class TileMove(
        val tileId: Int,
        val fromRow: Int,
        val fromCol: Int,
        val toRow: Int,
        val toCol: Int,
    )

    private val density = resources.displayMetrics.density
    private val decelerate = DecelerateInterpolator()

    private val cTileBg = ContextCompat.getColor(context, R.color.tile_bg)
    private val cTileBorder = ContextCompat.getColor(context, R.color.tile_border)
    private val cAccent = ContextCompat.getColor(context, R.color.ok_accent)
    private val cSuccess = ContextCompat.getColor(context, R.color.ok_success)
    private val cDark = ContextCompat.getColor(context, R.color.ok_on_primary)
    private val cWhite = Color.WHITE
    private val cPalu = ContextCompat.getColor(context, R.color.tile_palu)
    private val cPaluBorder = ContextCompat.getColor(context, R.color.tile_palu_border)
    private val cPaluGlow = 0xFFFFE066.toInt()
    private val cPaluCore = 0xFFFFF8E1.toInt()

    private val hammerBitmap: Bitmap? = BitmapFactory.decodeResource(resources, R.drawable.tile_hammer_gold)
    private val hammerSrcRect: Rect = computeOpaqueBounds(hammerBitmap)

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
    private val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val pathPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val arrowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val sparklePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create("sans-serif", Typeface.BOLD)
        textAlign = Paint.Align.CENTER
    }
    private val rect = RectF()
    private val rect2 = RectF()
    private val linePath = Path()
    private val starPath = Path()

    // Grid dinamis sesuai ukuran board di layout
    private var cols = 0
    private var rows = 0
    private var tileSize = 40f * density
    private var gap = 3.5f * density
    private var originX = 0f
    private var originY = 0f
    private var grid: Array<DemoTile?> = emptyArray()
    private var nextTileId = 1

    // State animasi demo
    private val modes = DemoMode.values()
    private var modeIndex = 0
    private var matchesInMode = 0
    private var phase = DemoPhase.IDLE
    private var phaseTime = 0f
    private var activeMatch: MatchCandidate? = null
    private var removingIds: Set<Int> = emptySet()
    private var moveMap: Map<Int, TileMove> = emptyMap()
    private var refillIds: Set<Int> = emptySet()

    private var frameAnimator: ValueAnimator? = null
    private var lastFrameMs = 0L
    private var manuallyPaused = false

    /** Pasang daftar drawable tema aktif; kosong = default tile_default_01..24. */
    fun setTileResIds(resIds: List<Int>) {
        val changed = if (resIds.isEmpty()) {
            val wasCustom = lastTileResIds.isNotEmpty()
            lastTileResIds = emptyList()
            tileDrawables = defaultTileDrawables
            wasCustom
        } else if (resIds != lastTileResIds) {
            lastTileResIds = resIds.toList()
            tileDrawables = resIds.map { AppCompatResources.getDrawable(context, it) }
            true
        } else {
            false
        }
        if (changed && cols > 0 && rows > 0) {
            rebuildBoard()
        }
        invalidate()
    }


    fun startDemo() {
        manuallyPaused = false
        ensureRunning()
    }

    fun stopDemo() {
        manuallyPaused = true
        stopAnimator()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        ensureRunning()
    }

    override fun onDetachedFromWindow() {
        stopAnimator()
        super.onDetachedFromWindow()
    }

    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        if (visibility == VISIBLE) ensureRunning() else stopAnimator()
    }

    override fun onVisibilityChanged(changedView: View, visibility: Int) {
        super.onVisibilityChanged(changedView, visibility)
        if (visibility == VISIBLE) ensureRunning() else stopAnimator()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w <= 0 || h <= 0) return

        gap = (3.5f * density).coerceAtLeast(2f)
        val outerPad = 8f * density
        val usableW = (w - outerPad * 2f).coerceAtLeast(1f)
        val usableH = (h - outerPad * 2f).coerceAtLeast(1f)
        val targetStep = 48f * density

        val newCols = ((usableW / targetStep).toInt() / 2 * 2).coerceIn(4, 16)
        val newRows = ((usableH / targetStep).toInt() / 2 * 2).coerceIn(4, 10)

        val byW = (usableW - (newCols - 1) * gap) / newCols
        val byH = (usableH - (newRows - 1) * gap) / newRows
        tileSize = min(byW, byH).coerceAtLeast(10f)

        val boardW = newCols * tileSize + (newCols - 1) * gap
        val boardH = newRows * tileSize + (newRows - 1) * gap
        originX = (w - boardW) / 2f
        originY = (h - boardH) / 2f

        if (newCols != cols || newRows != rows || grid.isEmpty()) {
            cols = newCols
            rows = newRows
            rebuildBoard()
        }
    }

    private fun ensureRunning() {
        val canRun = !manuallyPaused &&
                isAttachedToWindow &&
                windowVisibility == VISIBLE &&
                visibility == VISIBLE
        if (!canRun || frameAnimator != null) return

        lastFrameMs = SystemClock.uptimeMillis()
        frameAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 1000L
            repeatCount = ValueAnimator.INFINITE
            interpolator = LinearInterpolator()
            addUpdateListener { step() }
            start()
        }
    }

    private fun stopAnimator() {
        frameAnimator?.cancel()
        frameAnimator = null
    }

    private fun step() {
        if (cols == 0 || rows == 0 || grid.isEmpty()) return
        val now = SystemClock.uptimeMillis()
        val dt = ((now - lastFrameMs) / 1000f).coerceIn(0f, 0.05f)
        lastFrameMs = now
        phaseTime += dt

        when (phase) {
            DemoPhase.IDLE -> {
                if (phaseTime >= IDLE_SEC) {
                    val match = findBestMatch(modes[modeIndex])
                    if (match != null) {
                        activeMatch = match
                        phase = DemoPhase.SELECT_FIRST
                        phaseTime = 0f
                    } else {
                        rebuildBoard()
                    }
                }
            }
            DemoPhase.SELECT_FIRST -> {
                if (phaseTime >= SELECT_FIRST_SEC) {
                    phase = DemoPhase.SELECT_SECOND
                    phaseTime = 0f
                }
            }
            DemoPhase.SELECT_SECOND -> {
                if (phaseTime >= SELECT_SECOND_SEC) {
                    val m = activeMatch
                    removingIds = if (m != null) {
                        val t1 = grid[m.firstIndex]
                        val t2 = grid[m.secondIndex]
                        setOfNotNull(t1?.id, t2?.id)
                    } else {
                        emptySet()
                    }
                    phase = DemoPhase.MATCH_POP
                    phaseTime = 0f
                }
            }
            DemoPhase.MATCH_POP -> {
                if (phaseTime >= MATCH_POP_SEC) {
                    val m = activeMatch
                    if (m != null) {
                        grid[m.firstIndex] = null
                        grid[m.secondIndex] = null
                    }
                    removingIds = emptySet()
                    activeMatch = null

                    val (compacted, moves) = computeCompaction(grid, modes[modeIndex])
                    grid = compacted
                    moveMap = moves.associateBy { it.tileId }
                    phase = DemoPhase.SLIDE
                    phaseTime = 0f
                }
            }
            DemoPhase.SLIDE -> {
                val slideDuration = if (moveMap.isEmpty()) 0.08f else SLIDE_SEC
                if (phaseTime >= slideDuration) {
                    moveMap = emptyMap()
                    matchesInMode++
                    if (matchesInMode >= MATCHES_PER_MODE) {
                        matchesInMode = 0
                        modeIndex = (modeIndex + 1) % modes.size
                        refillEmptySlots()
                        phase = DemoPhase.REFILL
                    } else {
                        phase = DemoPhase.IDLE
                    }
                    phaseTime = 0f
                }
            }
            DemoPhase.REFILL -> {
                if (phaseTime >= REFILL_SEC) {
                    refillIds = emptySet()
                    phase = DemoPhase.IDLE
                    phaseTime = 0f
                }
            }
        }
        invalidate()
    }

    // ---- Draw ----

    override fun onDraw(c: Canvas) {
        if (cols == 0 || rows == 0 || grid.isEmpty()) return

        val radius = tileSize * (7f / 44f)
        val borderBase = (tileSize * (1f / 44f)).coerceAtLeast(1f)
        val inset = tileSize * (3f / 44f)
        val activeList = tileDrawables.ifEmpty { defaultTileDrawables }
        val match = activeMatch

        val slideProgress = if (phase == DemoPhase.SLIDE) {
            decelerate.getInterpolation((phaseTime / SLIDE_SEC).coerceIn(0f, 1f))
        } else {
            1f
        }
        val popProgress = if (phase == DemoPhase.MATCH_POP) {
            (phaseTime / MATCH_POP_SEC).coerceIn(0f, 1f)
        } else {
            0f
        }
        val refillProgress = if (phase == DemoPhase.REFILL) {
            decelerate.getInterpolation((phaseTime / REFILL_SEC).coerceIn(0f, 1f))
        } else {
            1f
        }

        // Slot grid tipis supaya pergeseran tile di ruang kosong jelas terlihat
        fillPaint.color = cTileBorder
        fillPaint.alpha = 20
        for (r in 0 until rows) {
            for (col in 0 until cols) {
                val lx = cellLeft(col.toFloat())
                val ty = cellTop(r.toFloat())
                rect.set(lx, ty, lx + tileSize, ty + tileSize)
                c.drawRoundRect(rect, radius, radius, fillPaint)
            }
        }
        fillPaint.alpha = 255

        val firstTileId = match?.let { grid[it.firstIndex]?.id }
        val secondTileId = match?.let { grid[it.secondIndex]?.id }

        // Tile diam digambar dulu; tile bergerak / terpilih di atas supaya sorotan tidak ketutup
        for (i in grid.indices) {
            val tile = grid[i] ?: continue
            val r = i / cols
            val col = i % cols
            val move = moveMap[tile.id]

            val drawCol: Float
            val drawRow: Float
            if (move != null && phase == DemoPhase.SLIDE) {
                drawCol = move.fromCol + (move.toCol - move.fromCol) * slideProgress
                drawRow = move.fromRow + (move.toRow - move.fromRow) * slideProgress
            } else {
                drawCol = col.toFloat()
                drawRow = r.toFloat()
            }

            val isSelectedFirst = (phase == DemoPhase.SELECT_FIRST || phase == DemoPhase.SELECT_SECOND) && tile.id == firstTileId
            val isSelectedSecond = phase == DemoPhase.SELECT_SECOND && tile.id == secondTileId
            val isRemoving = tile.id in removingIds
            val isRefilling = tile.id in refillIds && phase == DemoPhase.REFILL

            val scale = when {
                isRemoving -> if (tile.isHammer && popProgress < 0.30f) {
                    1f + 0.16f * (popProgress / 0.30f)
                } else {
                    (1f - popProgress).coerceAtLeast(0f)
                }
                isRefilling -> 0.25f + 0.75f * refillProgress
                isSelectedFirst || isSelectedSecond -> 1.06f
                else -> 1f
            }

            drawTile(
                c = c,
                tile = tile,
                left = cellLeft(drawCol),
                top = cellTop(drawRow),
                scale = scale,
                alpha = if (isRefilling) (255 * refillProgress).toInt() else 255,
                radius = radius,
                borderBase = borderBase,
                inset = inset,
                activeList = activeList,
                selected = isSelectedFirst || isSelectedSecond,
                matched = isRemoving,
            )
        }

        // Garis penghubung match (aktif saat SELECT_SECOND & memudar saat MATCH_POP)
        if (match != null && (phase == DemoPhase.SELECT_SECOND || phase == DemoPhase.MATCH_POP)) {
            val alpha = if (phase == DemoPhase.SELECT_SECOND) 1f else (1f - popProgress).coerceIn(0f, 1f)
            drawMatchPath(c, match, alpha)
            if (phase == DemoPhase.MATCH_POP && match.isHammer) {
                drawHammerBurst(c, match.firstIndex, popProgress)
                drawHammerBurst(c, match.secondIndex, popProgress)
            }
        }

        // Isyarat panah halus saat ganti arah gerak
        if (phase == DemoPhase.REFILL) {
            val t = (phaseTime / REFILL_SEC).coerceIn(0f, 1f)
            val arrowAlpha = (145f * sin(t * Math.PI).toFloat()).toInt().coerceAtLeast(0)
            if (arrowAlpha > 0) drawModeArrowCue(c, modes[modeIndex], arrowAlpha)
        }
    }

    private fun drawTile(
        c: Canvas,
        tile: DemoTile,
        left: Float,
        top: Float,
        scale: Float,
        alpha: Int,
        radius: Float,
        borderBase: Float,
        inset: Float,
        activeList: List<Drawable?>,
        selected: Boolean,
        matched: Boolean,
    ) {
        if (scale <= 0.02f || alpha <= 0) return

        val save = c.save()
        c.scale(scale, scale, left + tileSize / 2f, top + tileSize / 2f)
        rect.set(left, top, left + tileSize, top + tileSize)

        val borderWidth = if (selected || matched) borderBase * 3f else borderBase
        val borderColor = when {
            matched -> if (tile.isHammer) cPaluGlow else cSuccess
            selected -> cAccent
            tile.isHammer -> cPaluBorder
            else -> cTileBorder
        }

        if (tile.isHammer) {
            val bmp = hammerBitmap
            if (bmp != null) {
                bitmapPaint.alpha = alpha
                c.drawBitmap(bmp, hammerSrcRect, rect, bitmapPaint)
                bitmapPaint.alpha = 255
            } else {
                fillPaint.color = cPalu
                fillPaint.alpha = alpha
                c.drawRoundRect(rect, radius, radius, fillPaint)
                fillPaint.alpha = 255
            }
        } else {
            fillPaint.color = cTileBg
            fillPaint.alpha = alpha
            c.drawRoundRect(rect, radius, radius, fillPaint)
            fillPaint.alpha = 255

            rect2.set(rect)
            rect2.inset(inset, inset)
            val drawable = activeList.getOrNull(tile.kind % activeList.size)
            if (drawable != null) {
                drawable.alpha = alpha
                drawable.setBounds(
                    rect2.left.roundToInt(),
                    rect2.top.roundToInt(),
                    rect2.right.roundToInt(),
                    rect2.bottom.roundToInt(),
                )
                drawable.draw(c)
                drawable.alpha = 255
            } else {
                val fallbackKind = tile.kind % TileStyle.FILL.size
                fillPaint.color = TileStyle.FILL[fallbackKind]
                fillPaint.alpha = alpha
                c.drawRoundRect(rect2, tileSize * (5f / 44f), tileSize * (5f / 44f), fillPaint)
                fillPaint.alpha = 255
                textPaint.textSize = tileSize * 0.45f
                textPaint.color = TileStyle.textColor(fallbackKind, cDark, cWhite)
                val y = rect.centerY() - (textPaint.descent() + textPaint.ascent()) / 2f
                c.drawText(TileStyle.letter(fallbackKind), rect.centerX(), y, textPaint)
            }
        }

        strokePaint.strokeWidth = borderWidth
        strokePaint.color = borderColor
        strokePaint.alpha = alpha
        rect2.set(rect)
        rect2.inset(borderWidth / 2f, borderWidth / 2f)
        c.drawRoundRect(
            rect2,
            (radius - borderWidth / 2f).coerceAtLeast(1f),
            (radius - borderWidth / 2f).coerceAtLeast(1f),
            strokePaint,
        )
        strokePaint.alpha = 255
        c.restoreToCount(save)
    }

    private fun drawMatchPath(c: Canvas, match: MatchCandidate, alpha: Float) {
        if (alpha <= 0f || match.path.size < 2) return
        linePath.reset()
        match.path.forEachIndexed { idx, p ->
            val x = pointX(p.col)
            val y = pointY(p.row)
            if (idx == 0) linePath.moveTo(x, y) else linePath.lineTo(x, y)
        }
        if (match.isHammer) {
            pathPaint.color = cPalu
            pathPaint.alpha = (110 * alpha).toInt()
            pathPaint.strokeWidth = (tileSize * 0.24f).coerceAtLeast(6f)
            c.drawPath(linePath, pathPaint)

            pathPaint.color = cPaluGlow
            pathPaint.alpha = (255 * alpha).toInt()
            pathPaint.strokeWidth = (tileSize * 0.12f).coerceAtLeast(3.5f)
            c.drawPath(linePath, pathPaint)

            pathPaint.color = cPaluCore
            pathPaint.alpha = (230 * alpha).toInt()
            pathPaint.strokeWidth = (tileSize * 0.05f).coerceAtLeast(1.5f)
            c.drawPath(linePath, pathPaint)
        } else {
            pathPaint.color = cSuccess
            pathPaint.alpha = (255 * alpha).toInt()
            pathPaint.strokeWidth = (tileSize * 0.10f).coerceAtLeast(3f)
            c.drawPath(linePath, pathPaint)
        }
    }

    private fun drawHammerBurst(c: Canvas, index: Int, progress: Float) {
        val cx = pointX(index % cols)
        val cy = pointY(index / cols)
        val ease = decelerate.getInterpolation(progress)
        strokePaint.color = cPaluGlow
        strokePaint.strokeWidth = (tileSize * 0.08f).coerceAtLeast(2f)
        strokePaint.alpha = (220 * (1f - progress)).toInt()
        c.drawCircle(cx, cy, tileSize * (0.4f + 0.9f * ease), strokePaint)
        strokePaint.alpha = 255

        val sparkAlpha = (1f - progress * progress).coerceIn(0f, 1f)
        if (sparkAlpha > 0.05f) {
            sparklePaint.color = cPaluCore
            sparklePaint.alpha = (255 * sparkAlpha).toInt()
            for (i in 0 until 6) {
                val angle = i * (Math.PI / 3.0) + Math.PI / 6.0
                val dist = tileSize * (0.25f + 0.95f * ease)
                val sx = cx + (cos(angle) * dist).toFloat()
                val sy = cy + (sin(angle) * dist).toFloat()
                drawSparkleStar(c, sx, sy, tileSize * 0.13f * (1f - 0.5f * progress))
            }
            sparklePaint.alpha = 255
        }
    }

    private fun drawSparkleStar(c: Canvas, cx: Float, cy: Float, outerR: Float) {
        val innerR = outerR * 0.28f
        starPath.reset()
        for (i in 0 until 8) {
            val r = if (i % 2 == 0) outerR else innerR
            val angle = i * Math.PI / 4.0
            val x = cx + (cos(angle) * r).toFloat()
            val y = cy + (sin(angle) * r).toFloat()
            if (i == 0) starPath.moveTo(x, y) else starPath.lineTo(x, y)
        }
        starPath.close()
        c.drawPath(starPath, sparklePaint)
    }

    private fun drawModeArrowCue(c: Canvas, mode: DemoMode, alpha: Int) {
        val cx = width / 2f
        val cy = height / 2f
        val span = min(width, height) * 0.22f
        arrowPaint.color = cAccent
        arrowPaint.alpha = alpha
        arrowPaint.strokeWidth = (tileSize * 0.13f).coerceAtLeast(4f)

        when (mode) {
            DemoMode.DOWN -> drawArrow(c, cx, cy - span, cx, cy + span)
            DemoMode.UP -> drawArrow(c, cx, cy + span, cx, cy - span)
            DemoMode.RIGHT -> drawArrow(c, cx - span, cy, cx + span, cy)
            DemoMode.LEFT -> drawArrow(c, cx + span, cy, cx - span, cy)
            DemoMode.SPLIT_H -> {
                drawArrow(c, cx - span * 0.8f, cy - span * 0.55f, cx + span * 0.8f, cy - span * 0.55f)
                drawArrow(c, cx + span * 0.8f, cy + span * 0.55f, cx - span * 0.8f, cy + span * 0.55f)
            }
            DemoMode.SPLIT_V -> {
                drawArrow(c, cx - span * 0.65f, cy + span * 0.7f, cx - span * 0.65f, cy - span * 0.7f)
                drawArrow(c, cx + span * 0.65f, cy - span * 0.7f, cx + span * 0.65f, cy + span * 0.7f)
            }
            DemoMode.CONVERGE_H -> {
                drawArrow(c, cx - span, cy, cx - span * 0.18f, cy)
                drawArrow(c, cx + span, cy, cx + span * 0.18f, cy)
            }
            DemoMode.CONVERGE_V -> {
                drawArrow(c, cx, cy - span, cx, cy - span * 0.18f)
                drawArrow(c, cx, cy + span, cx, cy + span * 0.18f)
            }
            DemoMode.DIAGONAL_UP_RIGHT -> {
                drawArrow(c, cx - span * 0.75f, cy + span * 0.75f, cx + span * 0.75f, cy - span * 0.75f)
            }
        }
    }

    private fun drawArrow(c: Canvas, x1: Float, y1: Float, x2: Float, y2: Float) {
        val dx = x2 - x1
        val dy = y2 - y1
        val len = hypot(dx, dy)
        if (len < 1f) return
        val ux = dx / len
        val uy = dy / len
        val head = (tileSize * 0.42f).coerceAtLeast(10f)
        val bx = x2 - ux * head
        val by = y2 - uy * head
        c.drawLine(x1, y1, x2, y2, arrowPaint)
        c.drawLine(x2, y2, bx - uy * head * 0.58f, by + ux * head * 0.58f, arrowPaint)
        c.drawLine(x2, y2, bx + uy * head * 0.58f, by - ux * head * 0.58f, arrowPaint)
    }

    private fun cellLeft(col: Float): Float = originX + col * (tileSize + gap)
    private fun cellTop(row: Float): Float = originY + row * (tileSize + gap)

    private fun pointX(col: Int): Float {
        val raw = originX + col * (tileSize + gap) + tileSize / 2f
        val pad = (tileSize * 0.12f).coerceAtLeast(3f)
        return raw.coerceIn(pad, (width - pad).coerceAtLeast(pad))
    }

    private fun pointY(row: Int): Float {
        val raw = originY + row * (tileSize + gap) + tileSize / 2f
        val pad = (tileSize * 0.12f).coerceAtLeast(3f)
        return raw.coerceIn(pad, (height - pad).coerceAtLeast(pad))
    }

    // ---- Board Logic ----

    private fun rebuildBoard() {
        val total = cols * rows
        if (total <= 0) return

        val kindPoolSize = tileDrawables.ifEmpty { defaultTileDrawables }.size
        val pairCount = total / 2
        val kindPool = (0 until kindPoolSize).shuffled(Random)

        val newTiles = MutableList(total) { index ->
            val pairIdx = index / 2
            val isHammer = pairIdx == 0
            val kind = if (isHammer) 0 else kindPool[(pairIdx - 1) % kindPool.size]
            DemoTile(id = nextTileId++, kind = kind, isHammer = isHammer)
        }

        repeat(12) {
            newTiles.shuffle(Random)
            grid = newTiles.toTypedArray()
            if (findBestMatch(modes[modeIndex]) != null) {
                activeMatch = null
                removingIds = emptySet()
                moveMap = emptyMap()
                refillIds = emptySet()
                matchesInMode = 0
                phase = DemoPhase.IDLE
                phaseTime = 0f
                return
            }
        }

        // Jaminan selalu ada minimal 1 pasangan berdampingan
        if (pairCount >= 1) {
            val k = newTiles[0].kind
            val h = newTiles[0].isHammer
            val partnerIdx = newTiles.indexOfLast { it.kind == k && it.isHammer == h }
            if (partnerIdx > 1) {
                val tmp = newTiles[1]
                newTiles[1] = newTiles[partnerIdx]
                newTiles[partnerIdx] = tmp
            }
        }
        grid = newTiles.toTypedArray()
        activeMatch = null
        removingIds = emptySet()
        moveMap = emptyMap()
        refillIds = emptySet()
        matchesInMode = 0
        phase = DemoPhase.IDLE
        phaseTime = 0f
    }

    private fun refillEmptySlots() {
        val emptyIndices = grid.indices.filter { grid[it] == null }.toMutableList()
        if (emptyIndices.isEmpty()) return
        emptyIndices.shuffle(Random)

        val kindPoolSize = tileDrawables.ifEmpty { defaultTileDrawables }.size
        val activeKinds = grid.filterNotNull().filter { !it.isHammer }.map { it.kind }.toSet()
        val missingKinds = (0 until kindPoolSize).filter { it !in activeKinds }.shuffled(Random)
        val fallbackPool = (0 until kindPoolSize).shuffled(Random).filter { it !in missingKinds }
        val candidateKinds = (missingKinds + fallbackPool).iterator()

        val hasHammer = grid.any { it?.isHammer == true }
        var spawnHammer = !hasHammer && Random.nextFloat() < 0.35f
        val addedIds = HashSet<Int>()

        var i = 0
        while (i + 1 < emptyIndices.size) {
            val isHammer = spawnHammer
            spawnHammer = false
            val kind = if (isHammer) {
                0
            } else if (candidateKinds.hasNext()) {
                candidateKinds.next()
            } else {
                Random.nextInt(kindPoolSize)
            }
            val t1 = DemoTile(id = nextTileId++, kind = kind, isHammer = isHammer)
            val t2 = DemoTile(id = nextTileId++, kind = kind, isHammer = isHammer)
            grid[emptyIndices[i]] = t1
            grid[emptyIndices[i + 1]] = t2
            addedIds += t1.id
            addedIds += t2.id
            i += 2
        }

        refillIds = addedIds
        if (findBestMatch(modes[modeIndex]) == null) {
            rebuildBoard()
        }
    }

    private fun findBestMatch(mode: DemoMode): MatchCandidate? {
        val buckets = HashMap<Int, MutableList<Int>>()
        for (i in grid.indices) {
            val t = grid[i] ?: continue
            val key = if (t.isHammer) -1 else t.kind
            buckets.getOrPut(key) { mutableListOf() }.add(i)
        }

        val keys = buckets.keys.shuffled(Random)
        var fallback: MatchCandidate? = null
        var checks = 0

        for (key in keys) {
            val list = buckets[key] ?: continue
            if (list.size < 2) continue
            list.shuffle(Random)
            val isHammer = key == -1

            for (a in 0 until list.size) {
                for (b in a + 1 until list.size) {
                    val idx1 = list[a]
                    val idx2 = list[b]
                    val path = findPath(idx1 / cols, idx1 % cols, idx2 / cols, idx2 % cols) ?: continue
                    val candidate = MatchCandidate(idx1, idx2, path, isHammer)
                    if (fallback == null) fallback = candidate

                    // Utamakan pasangan yang benar-benar memicu tile lain bergeser
                    val temp = grid.copyOf()
                    temp[idx1] = null
                    temp[idx2] = null
                    val (_, moves) = computeCompaction(temp, mode)
                    if (moves.size >= 2 && (path.size >= 3 || moves.size >= 4)) {
                        return candidate
                    }
                    if (++checks >= 45) return fallback
                }
            }
        }
        return fallback
    }

    private fun findPath(r1: Int, c1: Int, r2: Int, c2: Int): List<GridPoint>? {
        if (r1 == r2 && c1 == c2) return null
        val p1 = GridPoint(r1, c1)
        val p2 = GridPoint(r2, c2)

        if ((r1 == r2 || c1 == c2) && isClearLine(r1, c1, r2, c2)) {
            return listOf(p1, p2)
        }
        if (isWalkable(r1, c2) && isClearLine(r1, c1, r1, c2) && isClearLine(r1, c2, r2, c2)) {
            return listOf(p1, GridPoint(r1, c2), p2)
        }
        if (isWalkable(r2, c1) && isClearLine(r1, c1, r2, c1) && isClearLine(r2, c1, r2, c2)) {
            return listOf(p1, GridPoint(r2, c1), p2)
        }
        for (c in -1..cols) {
            if (c == c1 || c == c2) continue
            if (isWalkable(r1, c) && isWalkable(r2, c) &&
                isClearLine(r1, c1, r1, c) &&
                isClearLine(r1, c, r2, c) &&
                isClearLine(r2, c, r2, c2)
            ) {
                return listOf(p1, GridPoint(r1, c), GridPoint(r2, c), p2)
            }
        }
        for (r in -1..rows) {
            if (r == r1 || r == r2) continue
            if (isWalkable(r, c1) && isWalkable(r, c2) &&
                isClearLine(r1, c1, r, c1) &&
                isClearLine(r, c1, r, c2) &&
                isClearLine(r, c2, r2, c2)
            ) {
                return listOf(p1, GridPoint(r, c1), GridPoint(r, c2), p2)
            }
        }
        return null
    }

    private fun isWalkable(r: Int, c: Int): Boolean {
        if (r < -1 || r > rows || c < -1 || c > cols) return false
        if (r == -1 || r == rows || c == -1 || c == cols) return true
        return grid[r * cols + c] == null
    }

    private fun isClearLine(r1: Int, c1: Int, r2: Int, c2: Int): Boolean = when {
        r1 == r2 -> {
            val start = minOf(c1, c2) + 1
            val end = maxOf(c1, c2) - 1
            (start..end).all { isWalkable(r1, it) }
        }
        c1 == c2 -> {
            val start = minOf(r1, r2) + 1
            val end = maxOf(r1, r2) - 1
            (start..end).all { isWalkable(it, c1) }
        }
        else -> false
    }

    private fun computeCompaction(
        src: Array<DemoTile?>,
        mode: DemoMode,
    ): Pair<Array<DemoTile?>, List<TileMove>> {
        val dst = arrayOfNulls<DemoTile>(rows * cols)
        val moves = ArrayList<TileMove>()

        when (mode) {
            DemoMode.DOWN -> {
                for (c in 0 until cols) {
                    compactLane((rows - 1 downTo 0).map { it to c }, src, dst, moves)
                }
            }
            DemoMode.UP -> {
                for (c in 0 until cols) {
                    compactLane((0 until rows).map { it to c }, src, dst, moves)
                }
            }
            DemoMode.RIGHT -> {
                for (r in 0 until rows) {
                    compactLane((cols - 1 downTo 0).map { r to it }, src, dst, moves)
                }
            }
            DemoMode.LEFT -> {
                for (r in 0 until rows) {
                    compactLane((0 until cols).map { r to it }, src, dst, moves)
                }
            }
            DemoMode.SPLIT_H -> {
                val midR = rows / 2
                for (r in 0 until rows) {
                    val lane = if (r < midR) {
                        (cols - 1 downTo 0).map { r to it }
                    } else {
                        (0 until cols).map { r to it }
                    }
                    compactLane(lane, src, dst, moves)
                }
            }
            DemoMode.SPLIT_V -> {
                val midC = cols / 2
                for (c in 0 until cols) {
                    val lane = if (c < midC) {
                        (0 until rows).map { it to c }
                    } else {
                        (rows - 1 downTo 0).map { it to c }
                    }
                    compactLane(lane, src, dst, moves)
                }
            }
            DemoMode.CONVERGE_H -> {
                val midC = cols / 2
                for (r in 0 until rows) {
                    compactLane((midC - 1 downTo 0).map { r to it }, src, dst, moves)
                    compactLane((midC until cols).map { r to it }, src, dst, moves)
                }
            }
            DemoMode.CONVERGE_V -> {
                val midR = rows / 2
                for (c in 0 until cols) {
                    compactLane((midR - 1 downTo 0).map { it to c }, src, dst, moves)
                    compactLane((midR until rows).map { it to c }, src, dst, moves)
                }
            }
            DemoMode.DIAGONAL_UP_RIGHT -> {
                for (s in 0..(rows + cols - 2)) {
                    val rMin = maxOf(0, s - (cols - 1))
                    val rMax = minOf(rows - 1, s)
                    compactLane((rMin..rMax).map { r -> r to (s - r) }, src, dst, moves)
                }
            }
        }
        return dst to moves
    }

    private fun compactLane(
        lane: List<Pair<Int, Int>>,
        src: Array<DemoTile?>,
        dst: Array<DemoTile?>,
        moves: MutableList<TileMove>,
    ) {
        var writeIdx = 0
        for ((r, c) in lane) {
            val tile = src[r * cols + c] ?: continue
            val (tr, tc) = lane[writeIdx]
            dst[tr * cols + tc] = tile
            if (tr != r || tc != c) {
                moves += TileMove(tile.id, r, c, tr, tc)
            }
            writeIdx++
        }
    }

    companion object {
        private const val IDLE_SEC = 0.25f
        private const val SELECT_FIRST_SEC = 0.24f
        private const val SELECT_SECOND_SEC = 0.22f
        private const val MATCH_POP_SEC = 0.26f
        private const val SLIDE_SEC = 0.42f
        private const val REFILL_SEC = 0.45f
        private const val MATCHES_PER_MODE = 3

        private fun computeOpaqueBounds(bmp: Bitmap?): Rect {
            if (bmp == null) return Rect()
            val w = bmp.width
            val h = bmp.height
            var minX = w
            var minY = h
            var maxX = 0
            var maxY = 0
            val row = IntArray(w)
            for (y in 0 until h) {
                bmp.getPixels(row, 0, w, 0, y, w, 1)
                for (x in 0 until w) {
                    if ((row[x] ushr 24) > 10) {
                        if (x < minX) minX = x
                        if (y < minY) minY = y
                        if (x > maxX) maxX = x
                        if (y > maxY) maxY = y
                    }
                }
            }
            return if (minX <= maxX && minY <= maxY) {
                Rect(minX, minY, maxX + 1, maxY + 1)
            } else {
                Rect(0, 0, w, h)
            }
        }
    }
}
