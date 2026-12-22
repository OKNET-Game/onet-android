package lat.pam.oknet.ui

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import android.view.animation.DecelerateInterpolator
import androidx.appcompat.content.res.AppCompatResources
import androidx.core.content.ContextCompat
import lat.pam.oknet.R
import lat.pam.oknet.game.BOARD_COLS
import lat.pam.oknet.game.BOARD_ROWS
import lat.pam.oknet.game.CELL_COUNT
import lat.pam.oknet.game.Cell
import lat.pam.oknet.game.TapResult
import lat.pam.oknet.game.Tile
import lat.pam.oknet.game.colOf
import lat.pam.oknet.game.rowOf
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/** Warna & huruf tile (token Figma tile/char_01..24). */
object TileStyle {
    val FILL = intArrayOf(
        0x8cc63f, 0xff9fb8, 0xff9a3c, 0xffc400, 0x6ec9f5, 0x8a96d1, 0x4a0e1a, 0x7a4a2b,
        0xff5a6e, 0x8c7b6e, 0x3daa6d, 0xf0173f, 0x9b59d0, 0x1fb5a8, 0xe83e9b, 0x2e4a9e,
        0x8fe3c0, 0xc7a6f2, 0xa3a33a, 0xffb88c, 0x4b4f5c, 0xf5e642, 0xc2552b, 0x4dd0e1,
    ).map { it or (0xFF shl 24) }.toIntArray()

    /** Isi terang → huruf gelap (onPrimary); isi gelap → huruf putih. */
    private val LIGHT = setOf(0, 1, 2, 3, 4, 5, 8, 13, 16, 17, 18, 19, 21, 23)

    fun letter(kind: Int): String = ('A' + kind).toString()
    fun textColor(kind: Int, dark: Int, light: Int) = if (kind in LIGHT) dark else light
}

/**
 * Papan 16×8. Digambar di Canvas supaya 128 tile + animasi tetap ringan.
 * Ukuran tile = min(ukuran desain, ruang yang tersedia / 16, / 8); semua radius, border, dan teks
 * ikut skala k = tile / ukuran desain.
 */
class BoardView @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null,
) : View(context, attrs) {

    var onCellTap: ((Int) -> Unit)? = null

    /** Animasi match/acak sedang berjalan (input diabaikan). */
    val isAnimating: Boolean get() = matchAnimator != null || shuffleAnimator != null

    private val res = resources
    private val designTile = res.getDimension(R.dimen.tile_size)
    private val gap = res.getDimension(R.dimen.tile_gap)
    private val padH = res.getDimension(R.dimen.board_pad_h)
    private val padV = res.getDimension(R.dimen.board_pad_v)
    private val boardRadius = res.getDimension(R.dimen.board_radius)

    private var tile = designTile
    private var k = 1f

    private val tiles = arrayOfNulls<Tile>(CELL_COUNT)
    private var selectedId: Int? = null
    private var hintIds: Set<Int> = emptySet()
    private var hintPhase = 0f
    private var shakeIds: Set<Int> = emptySet()
    private var shakePhase = 0f

    private val cBoard = ContextCompat.getColor(context, R.color.ok_surface)
    private val cTileBg = ContextCompat.getColor(context, R.color.tile_bg)
    private val cTileBorder = ContextCompat.getColor(context, R.color.tile_border)
    private val cAccent = ContextCompat.getColor(context, R.color.ok_accent)
    private val cPrimary = ContextCompat.getColor(context, R.color.ok_primary)
    private val cSuccess = ContextCompat.getColor(context, R.color.ok_success)
    private val cDanger = ContextCompat.getColor(context, R.color.ok_danger)
    private val cWarning = ContextCompat.getColor(context, R.color.ok_warning)
    private val cDark = ContextCompat.getColor(context, R.color.ok_on_primary)
    private val cWhite = Color.WHITE
    private val cPalu = ContextCompat.getColor(context, R.color.tile_palu)
    private val cPaluBorder = ContextCompat.getColor(context, R.color.tile_palu_border)
    private val cPaluFill = ContextCompat.getColor(context, R.color.tile_palu_fill)
    private val hammerIcon = AppCompatResources.getDrawable(context, R.drawable.ic_hammer)

    private val defaultTileDrawables = intArrayOf(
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

    private val hammerTileDrawable =
        AppCompatResources.getDrawable(context, R.drawable.tile_hammer_gold)

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create("sans-serif", Typeface.BOLD)
        textAlign = Paint.Align.CENTER
    }
    private val floatText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create("sans-serif", Typeface.BOLD)
        textAlign = Paint.Align.CENTER
    }
    private val pathPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
    }
    private val rect = RectF()
    private val rect2 = RectF()
    private val androidPath = android.graphics.Path()

    // ---- Animasi ----
    private var matchAnimator: ValueAnimator? = null
    private var shuffleAnimator: ValueAnimator? = null
    private var hintAnimator: ValueAnimator? = null
    private var shakeAnimator: ValueAnimator? = null

    private var match: TapResult.Matched? = null
    private var matchMs = 0L
    private var moveFrom = HashMap<Int, Int>()
    private var moveTo = HashMap<Int, Int>()
    private var removingIds: Set<Int> = emptySet()
    private var shuffleScale = 1f

    // ---- API ----
    fun setBoard(board: List<Tile?>) {
        cancelAnimations()
        for (i in 0 until CELL_COUNT) tiles[i] = board[i]
        invalidate()
    }

    fun setSelected(id: Int?) {
        if (selectedId != id) {
            selectedId = id; invalidate()
        }
    }

    fun showHint(a: Int, b: Int) {
        hintAnimator?.cancel()
        hintIds = setOf(a, b)
        hintAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = HINT_MS
            addUpdateListener { hintPhase = it.animatedValue as Float; invalidate() }
            doOnEnd { hintIds = emptySet(); hintAnimator = null; invalidate() }
            start()
        }
    }

    fun playInvalid(a: Int, b: Int) {
        shakeAnimator?.cancel()
        shakeIds = setOf(b)
        shakeAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = SHAKE_MS
            addUpdateListener { shakePhase = it.animatedValue as Float; invalidate() }
            doOnEnd { shakeIds = emptySet(); shakeAnimator = null; invalidate() }
            start()
        }
    }

    /** Jalur (220 ms) → tile hilang + skor melayang (120 ms) → tile bergeser (160 ms). */
    fun playMatch(result: TapResult.Matched, onDone: () -> Unit) {
        matchAnimator?.cancel()
        match = result
        removingIds = buildSet {
            add(result.first.id)
            add(result.second.id)
            result.bonusPair?.let {
                add(it.first.id)
                add(it.second.id)
            }
        }
        moveFrom.clear(); moveTo.clear()
        for (m in result.moves) {
            moveFrom[m.tile.id] = m.from; moveTo[m.tile.id] = m.to
        }
        val slide = if (result.moves.isEmpty()) 0f else SLIDE_MS
        matchMs = (PATH_MS + REMOVE_MS + slide).toLong()
        var cancelled = false
        matchAnimator = ValueAnimator.ofFloat(0f, matchMs.toFloat()).apply {
            duration = matchMs
            interpolator = android.view.animation.LinearInterpolator()
            addUpdateListener {
                invalidate()
                (parent as? View)?.invalidate()
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationCancel(a: Animator) {
                    cancelled = true
                }

                override fun onAnimationEnd(a: Animator) {
                    matchAnimator = null
                    match = null
                    if (cancelled) return
                    val after = result.boardAfter
                    for (i in 0 until CELL_COUNT) tiles[i] = after[i]
                    removingIds = emptySet(); moveFrom.clear(); moveTo.clear()
                    invalidate()
                    (parent as? View)?.invalidate()
                    onDone()
                }
            })
            start()
        }
    }

    /** Papan mengecil, susunan diganti, lalu membesar lagi. */
    fun playShuffle(newBoard: List<Tile?>, onDone: () -> Unit) {
        shuffleAnimator?.cancel()
        var swapped = false
        var cancelled = false
        shuffleAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = SHUFFLE_MS
            addUpdateListener {
                val t = it.animatedValue as Float
                if (t >= 0.5f && !swapped) {
                    swapped = true
                    for (i in 0 until CELL_COUNT) tiles[i] = newBoard[i]
                }
                shuffleScale =
                    if (t < 0.5f) 1f - 0.6f * (t / 0.5f) else 0.4f + 0.6f * ((t - 0.5f) / 0.5f)
                invalidate()
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationCancel(a: Animator) {
                    cancelled = true
                }

                override fun onAnimationEnd(a: Animator) {
                    shuffleAnimator = null; shuffleScale = 1f
                    for (i in 0 until CELL_COUNT) tiles[i] = newBoard[i]
                    invalidate()
                    if (!cancelled) onDone()
                }
            })
            start()
        }
    }

    fun cancelAnimations() {
        matchAnimator?.cancel(); matchAnimator = null
        shuffleAnimator?.cancel(); shuffleAnimator = null
        hintAnimator?.cancel(); hintAnimator = null
        shakeAnimator?.cancel(); shakeAnimator = null
        match = null; removingIds = emptySet(); moveFrom.clear(); moveTo.clear()
        hintIds = emptySet(); shakeIds = emptySet(); shuffleScale = 1f
        (parent as? View)?.invalidate()
    }

    override fun onDetachedFromWindow() {
        cancelAnimations(); super.onDetachedFromWindow()
    }

    // ---- Layout & sentuhan ----
    override fun onMeasure(widthSpec: Int, heightSpec: Int) {
        val maxW =
            if (MeasureSpec.getMode(widthSpec) == MeasureSpec.UNSPECIFIED) Int.MAX_VALUE else MeasureSpec.getSize(
                widthSpec
            )
        val maxH =
            if (MeasureSpec.getMode(heightSpec) == MeasureSpec.UNSPECIFIED) Int.MAX_VALUE else MeasureSpec.getSize(
                heightSpec
            )
        val byW = (maxW - 2 * padH - (BOARD_COLS - 1) * gap) / BOARD_COLS
        val byH = (maxH - 2 * padV - (BOARD_ROWS - 1) * gap) / BOARD_ROWS
        tile = min(designTile, min(byW, byH)).coerceAtLeast(8f)
        k = tile / designTile
        val w = (2 * padH + BOARD_COLS * tile + (BOARD_COLS - 1) * gap).roundToInt()
        val h = (2 * padV + BOARD_ROWS * tile + (BOARD_ROWS - 1) * gap).roundToInt()
        setMeasuredDimension(w, h)
    }

    private fun cellLeft(col: Float) = padH + col * (tile + gap)
    private fun cellTop(row: Float) = padV + row * (tile + gap)
    private fun centerX(col: Int) = cellLeft(col.toFloat()) + tile / 2
    private fun centerY(row: Int) = cellTop(row.toFloat()) + tile / 2

    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> return true
            MotionEvent.ACTION_UP -> {
                // Area sentuh = seluruh sel + setengah celah (tanpa sela mati).
                val col = ((e.x - padH + gap / 2) / (tile + gap)).toInt()
                val row = ((e.y - padV + gap / 2) / (tile + gap)).toInt()
                if (col in 0 until BOARD_COLS && row in 0 until BOARD_ROWS && !isAnimating) {
                    onCellTap?.invoke(row * BOARD_COLS + col)
                }
                performClick()
                return true
            }
        }
        return super.onTouchEvent(e)
    }

    override fun performClick(): Boolean {
        super.performClick(); return true
    }

    // ---- Gambar ----
    override fun onDraw(c: Canvas) {
        rect.set(0f, 0f, width.toFloat(), height.toFloat())
        fill.color = cBoard
        c.drawRoundRect(rect, boardRadius, boardRadius, fill)

        val m = match
        val elapsed = matchAnimator?.animatedValue?.let { (it as Float) } ?: 0f
        val slideT = if (m != null && m.moves.isNotEmpty()) {
            ((elapsed - PATH_MS - REMOVE_MS) / SLIDE_MS).coerceIn(0f, 1f)
        } else 0f
        val ease = DecelerateInterpolator().getInterpolation(slideT)
        val removeT = if (m != null) ((elapsed - PATH_MS) / REMOVE_MS).coerceIn(0f, 1f) else 0f

        // Tile diam dulu, tile yang bergerak di atasnya.
        val moving = ArrayList<Pair<Tile, Int>>()
        for (i in 0 until CELL_COUNT) {
            val t = tiles[i] ?: continue
            if (m != null && t.id in moveFrom) {
                moving += t to i; continue
            }
            drawOne(
                c,
                t,
                cellLeft(colOf(i).toFloat()),
                cellTop(rowOf(i).toFloat()),
                removeScale(t, removeT)
            )
        }
        for ((t, i) in moving) {
            val to = moveTo.getValue(t.id)
            val col = colOf(i) + (colOf(to) - colOf(i)) * ease
            val row = rowOf(i) + (rowOf(to) - rowOf(i)) * ease
            drawOne(c, t, cellLeft(col), cellTop(row), 1f)
        }

        if (m != null) drawMatchOverlay(c, m, elapsed, removeT)
    }

    private fun removeScale(t: Tile, removeT: Float) = if (t.id in removingIds) 1f - removeT else 1f

    private fun drawOne(c: Canvas, t: Tile, left0: Float, top0: Float, extraScale: Float) {
        var left = left0
        var top = top0
        if (t.id in shakeIds) left += sin(shakePhase * Math.PI * 6).toFloat() * 3f * k * (1f - shakePhase)
        val s = extraScale * shuffleScale
        if (s <= 0.01f) return
        val selected = t.id == selectedId
        val hinted = t.id in hintIds
        val invalid = t.id in shakeIds
        val matched = t.id in removingIds
        val save = c.save()
        c.scale(s, s, left + tile / 2, top + tile / 2)
        rect.set(left, top, left + tile, top + tile)
        val hammer = t.isHammer
        val radius = 7f * k

        // Dasar tile + border (tile 44, radius 7, border 1; palu border 2; selected/matched/hint/invalid border 3).
        val border = when {
            invalid || matched || selected || hinted -> 3f * k
            hammer -> 2.91f * k
            else -> 1f * k
        }
        val borderColor = when {
            invalid -> cDanger
            matched -> cSuccess
            selected -> cAccent
            hinted -> lerpColor(if (hammer) cPaluBorder else cTileBorder, cWarning, pulse())
            hammer -> cPaluBorder
            else -> cTileBorder
        }

        if (hammer && hammerTileDrawable != null) {
            // 1. Gambar dasar kuning supaya biru board tidak tembus di tepi/sudut
            fill.color = cPalu
            c.drawRoundRect(rect, radius, radius, fill)

            // 2. Gambar asset palu di dalam rounded rect tile
            val clipSave = c.save()
            androidPath.reset()
            androidPath.addRoundRect(rect, radius, radius, android.graphics.Path.Direction.CW)
            c.clipPath(androidPath)
            hammerTileDrawable.setBounds(
                rect.left.roundToInt(), rect.top.roundToInt(),
                rect.right.roundToInt(), rect.bottom.roundToInt(),
            )
            hammerTileDrawable.draw(c)
            c.restoreToCount(clipSave)

            // 3. Selalu gambar stroke posisi Inside (normal: #B8860B, state lain ikut berubah)
            stroke.strokeWidth = border
            stroke.color = borderColor
            rect2.set(rect)
            rect2.inset(border / 2f, border / 2f)
            c.drawRoundRect(rect2, radius - border / 2f, radius - border / 2f, stroke)
        } else {

            fill.color = if (hammer) cPalu else cTileBg
            c.drawRoundRect(rect, radius, radius, fill)
            stroke.strokeWidth = border
            stroke.color = borderColor
            rect2.set(rect); rect2.inset(border / 2, border / 2)
            c.drawRoundRect(rect2, radius - border / 2, radius - border / 2, stroke)

            // Isi: inset 3 dp (skala k) agar bingkai krem & isi presisi sesuai Figma.
            val inset = 3f * k
            rect2.set(rect); rect2.inset(inset, inset)

            if (hammer) {
                fill.color = cPaluFill
                c.drawRoundRect(rect2, 5f * k, 5f * k, fill)
                val half = 26f * k / 2
                hammerIcon?.setBounds(
                    (rect.centerX() - half).roundToInt(), (rect.centerY() - half).roundToInt(),
                    (rect.centerX() + half).roundToInt(), (rect.centerY() + half).roundToInt(),
                )
                hammerIcon?.draw(c)
            } else {
                val tileDrawable = defaultTileDrawables.getOrNull(t.kind)
                if (tileDrawable != null) {
                    tileDrawable.setBounds(
                        rect2.left.roundToInt(), rect2.top.roundToInt(),
                        rect2.right.roundToInt(), rect2.bottom.roundToInt(),
                    )
                    tileDrawable.draw(c)
                } else {
                    fill.color = TileStyle.FILL[t.kind]
                    c.drawRoundRect(rect2, 5f * k, 5f * k, fill)
                    text.textSize = res.getDimension(R.dimen.tile_letter_size) * k
                    text.color = TileStyle.textColor(t.kind, cDark, cWhite)
                    val y = rect.centerY() - (text.descent() + text.ascent()) / 2
                    c.drawText(TileStyle.letter(t.kind), rect.centerX(), y, text)
                }
            }
        }
        c.restoreToCount(save)
    }

    private fun pulse() = (0.5f + 0.5f * sin(hintPhase * Math.PI * 6 - Math.PI / 2).toFloat())

    private fun lerpColor(a: Int, b: Int, t: Float): Int {
        val r = Color.red(a) + ((Color.red(b) - Color.red(a)) * t).toInt()
        val g = Color.green(a) + ((Color.green(b) - Color.green(a)) * t).toInt()
        val bl = Color.blue(a) + ((Color.blue(b) - Color.blue(a)) * t).toInt()
        return Color.rgb(r, g, bl)
    }

    private fun drawMatchOverlay(c: Canvas, m: TapResult.Matched, elapsed: Float, removeT: Float) {
        // Jalur hijau 4 dp; titik di luar papan ditarik setengah tile keluar tepi board.
        val pathAlpha = if (elapsed < PATH_MS) 1f else 1f - removeT
        if (pathAlpha > 0f) {
            androidPath.reset()
            m.path.points.forEachIndexed { i, p ->
                val x = pointX(p)
                val y = pointY(p)
                if (i == 0) androidPath.moveTo(x, y) else androidPath.lineTo(x, y)
            }
            pathPaint.color = cSuccess
            pathPaint.alpha = (255 * pathAlpha).toInt()
            pathPaint.strokeWidth = (4f * res.displayMetrics.density) * k.coerceAtLeast(0.75f)
            c.drawPath(androidPath, pathPaint)
        }
        if (elapsed < PATH_MS) return

        val first = Cell(rowOf(m.firstIndex), colOf(m.firstIndex))
        val second = Cell(rowOf(m.secondIndex), colOf(m.secondIndex))
        if (m.isHammer) { // semburan palu: cincin di pasangan palu + pasangan bonus
            stroke.color = cPaluBorder
            stroke.strokeWidth = 3f * k
            stroke.alpha = (255 * (1f - removeT)).toInt()
            val burstCells = buildList {
                add(first)
                add(second)
                m.bonusPair?.let {
                    add(Cell(rowOf(it.firstIndex), colOf(it.firstIndex)))
                    add(Cell(rowOf(it.secondIndex), colOf(it.secondIndex)))
                }
            }
            for (cell in burstCells) {
                c.drawCircle(
                    centerX(cell.col),
                    centerY(cell.row),
                    tile * (0.5f + 0.8f * removeT),
                    stroke
                )
            }
            stroke.alpha = 255
        }
        // Skor melayang di tengah dua tile: +20 (success 20sp) / +40 (primary 26sp).
        val t = ((elapsed - PATH_MS) / (matchMs - PATH_MS)).coerceIn(0f, 1f)
        val cx = (centerX(first.col) + centerX(second.col)) / 2
        val cy = (centerY(first.row) + centerY(second.row)) / 2 - 28f * k * t
        floatText.textSize =
            res.getDimension(if (m.isHammer) R.dimen.text_float_score_big else R.dimen.text_float_score) * k.coerceAtLeast(
                0.75f
            )
        floatText.color = if (m.isHammer) cPrimary else cSuccess
        floatText.alpha = (255 * (1f - t * t)).toInt()
        floatText.setShadowLayer(4f * k, 0f, 2f * k, 0xB3000000.toInt())
        c.drawText("+${m.gained}", cx, cy, floatText)
    }

    private fun pointX(p: Cell): Float = when {
        p.col < 0 -> -tile * 0.5f
        p.col >= BOARD_COLS -> width + tile * 0.5f
        else -> centerX(p.col)
    }

    private fun pointY(p: Cell): Float = when {
        p.row < 0 -> -tile * 0.5f
        p.row >= BOARD_ROWS -> height + tile * 0.5f
        else -> centerY(p.row)
    }

    private inline fun ValueAnimator.doOnEnd(crossinline onEnd: () -> Unit) {
        addListener(object : AnimatorListenerAdapter() {
            override fun onAnimationEnd(a: Animator) {
                onEnd()
            }
        })
    }

    companion object {
        const val PATH_MS = 260f
        const val REMOVE_MS = 240f
        const val SLIDE_MS = 250f
        const val SHUFFLE_MS = 350L
        const val HINT_MS = 2000L
        const val SHAKE_MS = 200L
    }
}
