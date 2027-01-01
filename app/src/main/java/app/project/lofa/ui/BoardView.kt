package app.project.lofa.ui

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.view.animation.LinearInterpolator
import androidx.appcompat.content.res.AppCompatResources
import androidx.core.content.ContextCompat
import app.project.lofa.R
import app.project.lofa.game.BOARD_COLS
import app.project.lofa.game.BOARD_ROWS
import app.project.lofa.game.CELL_COUNT
import app.project.lofa.game.Cell
import app.project.lofa.game.TapResult
import app.project.lofa.game.Tile
import app.project.lofa.game.colOf
import app.project.lofa.game.rowOf
import app.project.lofa.theme.ActiveTheme
import app.project.lofa.theme.CustomThemeRules
import app.project.lofa.theme.ThemeBitmapCache
import java.io.File
import java.util.concurrent.Executors
import kotlin.math.cos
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
 * Mendukung tema Default, tema kustom (24 bitmap WebP di-cache via ThemeBitmapCache),
 * serta mode read-only preview untuk layar S10.
 */
class BoardView @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null,
) : View(context, attrs) {

    var onCellTap: ((Int) -> Unit)? = null

    /** Callback ukuran tile aktual (dalam dp) setelah layout diukur. */
    var onTileSizeMeasured: ((Int) -> Unit)? = null

    /** Animasi match/acak sedang berjalan (input diabaikan). */
    val isAnimating: Boolean get() = matchAnimator != null || shuffleAnimator != null

    val currentTileSizeDp: Int
        get() = (tile / res.displayMetrics.density).roundToInt()

    private val res = resources
    private val designTile = res.getDimension(R.dimen.tile_size)
    private val gap = res.getDimension(R.dimen.tile_gap)
    private val padH = res.getDimension(R.dimen.board_pad_h)
    private val padV = res.getDimension(R.dimen.board_pad_v)
    private val boardRadius = res.getDimension(R.dimen.board_radius)

    private var tile = designTile
    private var k = 1f

    private val tiles = arrayOfNulls<Tile>(CELL_COUNT)
    private var previewCells: IntArray? = null
    private var selectedId: Int? = null
    private var hintIds: Set<Int> = emptySet()
    private var hintPhase = 0f
    private var shakeIds: Set<Int> = emptySet()
    private var shakePhase = 0f

    // ---- Tema kustom ----
    private val customBitmaps = arrayOfNulls<Bitmap>(CustomThemeRules.MAX_IMAGES)
    private var useNumberFallback = false
    private var loadGeneration = 0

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
    private val cPaluGlow = 0xFFFFE066.toInt()
    private val cPaluCore = 0xFFFFF8E1.toInt()
    private val cPaluOutline = 0xFF5A3A00.toInt()

    /** Aset sistem Tile Palu (bingkai emas, tidak bergantung tema). */
    private val hammerBitmap: Bitmap? = BitmapFactory.decodeResource(res, R.drawable.tile_hammer_gold)
    private val hammerSrcRect: Rect = computeOpaqueBounds(hammerBitmap)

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

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val bitmapSrcRect = Rect()
    private val shimmerPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val shimmerShader = LinearGradient(
        0f, 0f, 1f, 0.35f,
        intArrayOf(0x00FFFFFF, 0x77FFF8D6, 0xCCFFFFFF.toInt(), 0x77FFF8D6, 0x00FFFFFF),
        floatArrayOf(0f, 0.32f, 0.5f, 0.68f, 1f),
        Shader.TileMode.CLAMP,
    )
    private val shimmerMatrix = Matrix()
    private val sparklePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create("sans-serif", Typeface.BOLD)
        textAlign = Paint.Align.CENTER
    }
    private val floatText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create("sans-serif", Typeface.BOLD)
        textAlign = Paint.Align.CENTER
    }
    private val floatTextStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create("sans-serif", Typeface.BOLD)
        textAlign = Paint.Align.CENTER
        style = Paint.Style.STROKE
        strokeJoin = Paint.Join.ROUND
        strokeCap = Paint.Cap.ROUND
    }
    private val pathPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
    }
    private val rect = RectF()
    private val rect2 = RectF()
    private val androidPath = Path()
    private val clipPath = Path()
    private val starPath = Path()

    // ---- Animasi ----
    private var matchAnimator: ValueAnimator? = null
    private var shuffleAnimator: ValueAnimator? = null
    private var hintAnimator: ValueAnimator? = null
    private var shakeAnimator: ValueAnimator? = null
    private var shimmerAnimator: ValueAnimator? = null
    private var shimmerPhase = 0f

    private var match: TapResult.Matched? = null
    private var matchMs = 0L
    private var pathMs = PATH_MS
    private var removeMs = REMOVE_MS
    private var moveFrom = HashMap<Int, Int>()
    private var moveTo = HashMap<Int, Int>()
    private var removingIds: Set<Int> = emptySet()
    private var shuffleScale = 1f

    // ---- API Tema & Preview ----
    /** Terapkan ActiveTheme dari ThemeManager ke gameplay. */
    fun setActiveTheme(theme: ActiveTheme?) {
        setCustomTileFiles(
            files = theme?.customImageFiles.orEmpty(),
            useNumberFallback = false,
        )
    }

    /**
     * Pasang daftar file WebP tema kustom (index 0..23 -> kind 0..23).
     * Bitmaps yang sudah ada di ThemeBitmapCache langsung dipakai; sisanya di-decode di background.
     */
    fun setCustomTileFiles(files: List<File>, useNumberFallback: Boolean = false) {
        val token = ++loadGeneration
        this.useNumberFallback = useNumberFallback
        customBitmaps.fill(null)

        val limited = files.take(CustomThemeRules.MAX_IMAGES)
        if (limited.isEmpty()) {
            invalidate()
            return
        }

        val pending = mutableListOf<Pair<Int, File>>()
        limited.forEachIndexed { idx, file ->
            val cached = ThemeBitmapCache.getCached(file)
            if (cached != null) {
                customBitmaps[idx] = cached
            } else if (file.exists()) {
                pending += idx to file
            }
        }
        invalidate()

        if (pending.isEmpty()) return

        bitmapExecutor.execute {
            val decoded = pending.mapNotNull { (idx, file) ->
                ThemeBitmapCache.loadOrDecode(file)?.let { idx to it }
            }
            if (decoded.isEmpty()) return@execute
            post {
                if (loadGeneration != token) return@post
                decoded.forEach { (idx, bmp) ->
                    if (idx in customBitmaps.indices) customBitmaps[idx] = bmp
                }
                invalidate()
            }
        }
    }

    /** Mode read-only S10: isi 128 sel dengan index kind (0..23) atau HAMMER_PREVIEW_KIND (-1). */
    fun setPreviewGrid(cells: IntArray) {
        cancelAnimations()
        previewCells = cells.copyOf()
        updateHammerShimmer()
        invalidate()
    }

    // ---- API Gameplay ----
    fun setBoard(board: List<Tile?>) {
        cancelAnimations()
        previewCells = null
        for (i in 0 until CELL_COUNT) tiles[i] = board[i]
        updateHammerShimmer()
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

    /** Jalur → tile hilang + skor melayang (+40 lebih meriah untuk Palu) → tile bergeser. */
    fun playMatch(result: TapResult.Matched, onDone: () -> Unit) {
        matchAnimator?.cancel()
        match = result
        removingIds = setOf(result.first.id, result.second.id)
        if (removingIds.any { it in hintIds }) {
            hintAnimator?.cancel()
            hintAnimator = null
            hintIds = emptySet()
        }
        moveFrom.clear(); moveTo.clear()
        for (m in result.moves) {
            moveFrom[m.tile.id] = m.from; moveTo[m.tile.id] = m.to
        }
        if (result.isHammer) {
            pathMs = HAMMER_PATH_MS
            removeMs = HAMMER_REMOVE_MS
            val slide = if (result.moves.isEmpty()) HAMMER_FLOAT_HOLD_MS else SLIDE_MS + HAMMER_FLOAT_HOLD_MS * 0.5f
            matchMs = (pathMs + removeMs + slide).toLong()
        } else {
            pathMs = PATH_MS
            removeMs = REMOVE_MS
            val slide = if (result.moves.isEmpty()) 0f else SLIDE_MS
            matchMs = (pathMs + removeMs + slide).toLong()
        }
        var cancelled = false
        matchAnimator = ValueAnimator.ofFloat(0f, matchMs.toFloat()).apply {
            duration = matchMs
            interpolator = LinearInterpolator()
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
                    updateHammerShimmer()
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
        hintAnimator?.cancel()
        hintAnimator = null
        hintIds = emptySet()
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

    private fun hasHammerTiles(): Boolean {
        val preview = previewCells
        return if (preview != null) {
            preview.any { it == HAMMER_PREVIEW_KIND }
        } else {
            tiles.any { it?.isHammer == true }
        }
    }

    private fun updateHammerShimmer() {
        val shouldRun = isAttachedToWindow &&
                windowVisibility == VISIBLE &&
                visibility == VISIBLE &&
                hasHammerTiles()
        if (shouldRun && shimmerAnimator == null) {
            shimmerAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
                duration = SHIMMER_CYCLE_MS
                repeatCount = ValueAnimator.INFINITE
                interpolator = LinearInterpolator()
                addUpdateListener {
                    shimmerPhase = it.animatedValue as Float
                    invalidate()
                }
                start()
            }
        } else if (!shouldRun && shimmerAnimator != null) {
            shimmerAnimator?.cancel()
            shimmerAnimator = null
            shimmerPhase = 0f
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        updateHammerShimmer()
    }

    override fun onDetachedFromWindow() {
        loadGeneration++
        shimmerAnimator?.cancel()
        shimmerAnimator = null
        cancelAnimations()
        super.onDetachedFromWindow()
    }

    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        updateHammerShimmer()
    }

    override fun onVisibilityChanged(changedView: View, visibility: Int) {
        super.onVisibilityChanged(changedView, visibility)
        updateHammerShimmer()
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

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        val measuredDp = currentTileSizeDp
        post { onTileSizeMeasured?.invoke(measuredDp) }
    }

    private fun cellLeft(col: Float) = padH + col * (tile + gap)
    private fun cellTop(row: Float) = padV + row * (tile + gap)
    private fun centerX(col: Int) = cellLeft(col.toFloat()) + tile / 2
    private fun centerY(row: Int) = cellTop(row.toFloat()) + tile / 2

    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (onCellTap == null || previewCells != null) return false
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> return true
            MotionEvent.ACTION_UP -> {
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

        val preview = previewCells
        if (preview != null) {
            val count = min(CELL_COUNT, preview.size)
            for (i in 0 until count) {
                val kind = preview[i]
                val isHammer = kind == HAMMER_PREVIEW_KIND
                drawTileVisual(
                    c = c,
                    kind = if (isHammer) 0 else kind,
                    isHammer = isHammer,
                    left = cellLeft(colOf(i).toFloat()),
                    top = cellTop(rowOf(i).toFloat()),
                    scale = 1f,
                    selected = false,
                    hinted = false,
                    invalid = false,
                    matched = false,
                    hintPulse = 0f,
                )
            }
            return
        }

        val m = match
        val elapsed = matchAnimator?.animatedValue?.let { (it as Float) } ?: 0f
        val slideT = if (m != null && m.moves.isNotEmpty()) {
            ((elapsed - pathMs - removeMs) / SLIDE_MS).coerceIn(0f, 1f)
        } else 0f
        val ease = DecelerateInterpolator().getInterpolation(slideT)
        val removeT = if (m != null) ((elapsed - pathMs) / removeMs).coerceIn(0f, 1f) else 0f

        val moving = ArrayList<Pair<Tile, Int>>()
        val hintedStatic = ArrayList<Pair<Tile, Int>>()
        for (i in 0 until CELL_COUNT) {
            val t = tiles[i] ?: continue
            if (m != null && t.id in moveFrom) { moving += t to i; continue }
            if (t.id in hintIds) { hintedStatic += t to i; continue }
            drawOne(c, t, cellLeft(colOf(i).toFloat()), cellTop(rowOf(i).toFloat()), removeScale(t, m, removeT))
        }
        for ((t, i) in hintedStatic) {
            drawOne(c, t, cellLeft(colOf(i).toFloat()), cellTop(rowOf(i).toFloat()), removeScale(t, m, removeT))
        }
        for ((t, i) in moving) {
            val to = moveTo.getValue(t.id)
            val col = colOf(i) + (colOf(to) - colOf(i)) * ease
            val row = rowOf(i) + (rowOf(to) - rowOf(i)) * ease
            drawOne(c, t, cellLeft(col), cellTop(row), 1f)
        }

        if (m != null) drawMatchOverlay(c, m, elapsed, removeT)
    }

    private fun removeScale(t: Tile, m: TapResult.Matched?, removeT: Float): Float {
        if (t.id !in removingIds) return 1f
        if (m?.isHammer == true) {
            return if (removeT < 0.28f) {
                1f + 0.18f * (removeT / 0.28f)
            } else {
                val shrink = ((removeT - 0.28f) / 0.72f).coerceIn(0f, 1f)
                1.18f * (1f - shrink * shrink)
            }
        }
        return 1f - removeT
    }

    private fun drawOne(c: Canvas, t: Tile, left0: Float, top0: Float, extraScale: Float) {
        var left = left0
        if (t.id in shakeIds) left += sin(shakePhase * Math.PI * 6).toFloat() * 3f * k * (1f - shakePhase)
        val s = extraScale * shuffleScale
        val selected = t.id == selectedId
        val hinted = t.id in hintIds && t.id !in removingIds
        val invalid = t.id in shakeIds
        val matched = t.id in removingIds
        val hintPulse = if (hinted) pulse() else 0f
        drawTileVisual(c, t.kind, t.isHammer, left, top0, s, selected, hinted, invalid, matched, hintPulse)
    }

    private fun drawTileVisual(
        c: Canvas,
        kind: Int,
        isHammer: Boolean,
        left: Float,
        top: Float,
        scale: Float,
        selected: Boolean,
        hinted: Boolean,
        invalid: Boolean,
        matched: Boolean,
        hintPulse: Float,
    ) {
        if (scale <= 0.01f) return
        val hintScale = if (hinted) 1f + 0.055f * hintPulse else 1f
        val save = c.save()
        c.scale(scale * hintScale, scale * hintScale, left + tile / 2, top + tile / 2)
        rect.set(left, top, left + tile, top + tile)
        val radius = 7f * k

        if (hinted) {
            val glowStroke = (4.5f + 2.5f * hintPulse) * k
            stroke.strokeWidth = glowStroke
            stroke.color = cWarning
            stroke.alpha = (110 + 115 * hintPulse).toInt()
            rect2.set(rect)
            rect2.inset(-glowStroke * 0.35f, -glowStroke * 0.35f)
            c.drawRoundRect(rect2, radius + glowStroke * 0.3f, radius + glowStroke * 0.3f, stroke)
            stroke.alpha = 255
        }

        if (isHammer) {
            drawHammerTile(c, selected, hinted, invalid, matched, radius)
        } else {
            val border = if (invalid || matched || selected || hinted) 3f * k else 1f * k
            val borderColor = when {
                invalid -> cDanger
                matched -> cSuccess
                selected -> cAccent
                hinted -> lerpColor(cWarning, cWhite, hintPulse * 0.65f)
                else -> cTileBorder
            }
            fill.color = cTileBg
            c.drawRoundRect(rect, radius, radius, fill)
            stroke.strokeWidth = border
            stroke.color = borderColor
            rect2.set(rect); rect2.inset(border / 2, border / 2)
            c.drawRoundRect(rect2, radius - border / 2, radius - border / 2, stroke)

            val inset = 3f * k
            rect2.set(rect); rect2.inset(inset, inset)
            val innerRadius = 5f * k
            val safeKind = kind.coerceIn(0, TileStyle.FILL.lastIndex)
            val customBmp = customBitmaps.getOrNull(safeKind)?.takeUnless { it.isRecycled }

            when {
                customBmp != null -> {
                    computeCenterCropSrc(customBmp, bitmapSrcRect)
                    val clipSave = c.save()
                    clipPath.reset()
                    clipPath.addRoundRect(rect2, innerRadius, innerRadius, Path.Direction.CW)
                    c.clipPath(clipPath)
                    c.drawBitmap(customBmp, bitmapSrcRect, rect2, bitmapPaint)
                    c.restoreToCount(clipSave)
                }
                useNumberFallback -> {
                    fill.color = TileStyle.FILL[safeKind]
                    c.drawRoundRect(rect2, innerRadius, innerRadius, fill)
                    val label = (safeKind + 1).toString()
                    val baseSize = res.getDimension(R.dimen.tile_letter_size) * k
                    text.textSize = if (label.length >= 2) baseSize * 0.85f else baseSize
                    text.color = TileStyle.textColor(safeKind, cDark, cWhite)
                    val y = rect.centerY() - (text.descent() + text.ascent()) / 2
                    c.drawText(label, rect.centerX(), y, text)
                }
                else -> {
                    val tileDrawable = defaultTileDrawables.getOrNull(safeKind)
                    if (tileDrawable != null) {
                        tileDrawable.setBounds(
                            rect2.left.roundToInt(), rect2.top.roundToInt(),
                            rect2.right.roundToInt(), rect2.bottom.roundToInt(),
                        )
                        tileDrawable.draw(c)
                    } else {
                        fill.color = TileStyle.FILL[safeKind]
                        c.drawRoundRect(rect2, innerRadius, innerRadius, fill)
                        text.textSize = res.getDimension(R.dimen.tile_letter_size) * k
                        text.color = TileStyle.textColor(safeKind, cDark, cWhite)
                        val y = rect.centerY() - (text.descent() + text.ascent()) / 2
                        c.drawText(TileStyle.letter(safeKind), rect.centerX(), y, text)
                    }
                }
            }
        }
        c.restoreToCount(save)
    }

    private fun computeCenterCropSrc(bmp: Bitmap, out: Rect) {
        val bw = bmp.width
        val bh = bmp.height
        when {
            bw == bh -> out.set(0, 0, bw, bh)
            bw > bh -> {
                val dx = (bw - bh) / 2
                out.set(dx, 0, dx + bh, bh)
            }
            else -> {
                val dy = (bh - bw) / 2
                out.set(0, dy, bw, dy + bw)
            }
        }
    }

    /** Gambar aset sistem Tile Palu (bingkai emas, tidak bergantung tema) + kilau idle. */
    private fun drawHammerTile(
        c: Canvas,
        selected: Boolean,
        hinted: Boolean,
        invalid: Boolean,
        matched: Boolean,
        radius: Float,
    ) {
        val bmp = hammerBitmap
        if (bmp != null) {
            c.drawBitmap(bmp, hammerSrcRect, rect, bitmapPaint)
        } else {
            fill.color = cPalu
            c.drawRoundRect(rect, radius, radius, fill)
        }

        if (!matched && shimmerAnimator != null) {
            val clipSave = c.save()
            clipPath.reset()
            clipPath.addRoundRect(rect, radius, radius, Path.Direction.CW)
            c.clipPath(clipPath)

            if (shimmerPhase < 0.44f) {
                val sweep = shimmerPhase / 0.44f
                val bandWidth = tile * 0.55f
                val startX = rect.left - bandWidth + sweep * (tile + bandWidth * 2f)
                shimmerMatrix.setScale(bandWidth, tile)
                shimmerMatrix.postTranslate(startX, rect.top)
                shimmerShader.setLocalMatrix(shimmerMatrix)
                shimmerPaint.shader = shimmerShader
                c.drawRect(rect, shimmerPaint)
            }
            c.restoreToCount(clipSave)

            if (shimmerPhase in 0.16f..0.60f) {
                val norm = (shimmerPhase - 0.16f) / 0.44f
                val twinkle = sin(norm * Math.PI).toFloat().coerceIn(0f, 1f)
                val starR = (4.5f * k) * (0.4f + 0.8f * twinkle)
                sparklePaint.color = cPaluCore
                sparklePaint.alpha = (230 * twinkle).toInt()
                drawSparkleStar(c, rect.right - 7f * k, rect.top + 7f * k, starR)
            }
        }

        val highlight = invalid || matched || selected || hinted
        val border = if (highlight) 3f * k else 1.5f * k
        val borderColor = when {
            invalid -> cDanger
            matched -> cPaluGlow
            selected -> cAccent
            hinted -> lerpColor(cWarning, cWhite, pulse() * 0.65f)
            else -> lerpColor(
                cPaluBorder,
                cPaluGlow,
                0.25f + 0.35f * (0.5f + 0.5f * sin(shimmerPhase * Math.PI * 2).toFloat()),
            )
        }
        stroke.alpha = 255
        stroke.strokeWidth = border
        stroke.color = borderColor
        rect2.set(rect); rect2.inset(border / 2, border / 2)
        c.drawRoundRect(
            rect2,
            (radius - border / 2).coerceAtLeast(1f),
            (radius - border / 2).coerceAtLeast(1f),
            stroke,
        )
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

    private fun pulse() = (0.5f + 0.5f * sin(hintPhase * Math.PI * 6 - Math.PI / 2).toFloat())

    private fun lerpColor(a: Int, b: Int, t: Float): Int {
        val r = Color.red(a) + ((Color.red(b) - Color.red(a)) * t).toInt()
        val g = Color.green(a) + ((Color.green(b) - Color.green(a)) * t).toInt()
        val bl = Color.blue(a) + ((Color.blue(b) - Color.blue(a)) * t).toInt()
        return Color.rgb(r, g, bl)
    }

    private fun drawMatchOverlay(c: Canvas, m: TapResult.Matched, elapsed: Float, removeT: Float) {
        val density = res.displayMetrics.density
        val pathAlpha = if (elapsed < pathMs) 1f else 1f - removeT
        if (pathAlpha > 0f) {
            androidPath.reset()
            m.path.points.forEachIndexed { i, p ->
                val x = pointX(p)
                val y = pointY(p)
                if (i == 0) androidPath.moveTo(x, y) else androidPath.lineTo(x, y)
            }
            if (m.isHammer) {
                pathPaint.color = cPalu
                pathPaint.alpha = (110 * pathAlpha).toInt()
                pathPaint.strokeWidth = (10f * density) * k.coerceAtLeast(0.75f)
                c.drawPath(androidPath, pathPaint)

                pathPaint.color = cPaluGlow
                pathPaint.alpha = (255 * pathAlpha).toInt()
                pathPaint.strokeWidth = (5f * density) * k.coerceAtLeast(0.75f)
                c.drawPath(androidPath, pathPaint)

                pathPaint.color = cPaluCore
                pathPaint.alpha = (230 * pathAlpha).toInt()
                pathPaint.strokeWidth = (2f * density) * k.coerceAtLeast(0.75f)
                c.drawPath(androidPath, pathPaint)
            } else {
                pathPaint.color = cSuccess
                pathPaint.alpha = (255 * pathAlpha).toInt()
                pathPaint.strokeWidth = (4f * density) * k.coerceAtLeast(0.75f)
                c.drawPath(androidPath, pathPaint)
            }
        }
        if (elapsed < pathMs) return

        val first = Cell(rowOf(m.firstIndex), colOf(m.firstIndex))
        val second = Cell(rowOf(m.secondIndex), colOf(m.secondIndex))
        val floatDuration = (matchMs - pathMs).coerceAtLeast(1f)
        val t = ((elapsed - pathMs) / floatDuration).coerceIn(0f, 1f)

        if (m.isHammer) {
            drawHammerBurst(c, first, second, removeT, t)
        }

        val baseSize = res.getDimension(if (m.isHammer) R.dimen.text_float_score_big else R.dimen.text_float_score) * k.coerceAtLeast(0.8f)
        val popScale = if (m.isHammer) {
            when {
                t < 0.20f -> 0.65f + 0.65f * (t / 0.20f)
                t < 0.36f -> 1.30f - 0.25f * ((t - 0.20f) / 0.16f)
                else -> 1.05f
            }
        } else 1f
        val textAlpha = if (m.isHammer) {
            if (t < 0.62f) 1f else (1f - ((t - 0.62f) / 0.38f)).coerceIn(0f, 1f)
        } else {
            (1f - t * t).coerceIn(0f, 1f)
        }

        val label = "+${m.gained}"
        val rawCx = (centerX(first.col) + centerX(second.col)) / 2
        val rawCy = (centerY(first.row) + centerY(second.row)) / 2 - (if (m.isHammer) 36f else 28f) * k * t
        val marginX = 32f * k.coerceAtLeast(0.85f)
        val marginTop = baseSize * 1.15f
        val cx = rawCx.coerceIn(marginX, (width - marginX).coerceAtLeast(marginX))
        val cy = rawCy.coerceIn(marginTop, (height - 8f * k).coerceAtLeast(marginTop))

        val save = c.save()
        c.scale(popScale, popScale, cx, cy)
        floatText.textSize = baseSize
        if (m.isHammer) {
            floatTextStroke.textSize = baseSize
            floatTextStroke.strokeWidth = 4.5f * k.coerceAtLeast(0.85f)
            floatTextStroke.color = cPaluOutline
            floatTextStroke.alpha = (240 * textAlpha).toInt()
            c.drawText(label, cx, cy, floatTextStroke)

            floatText.color = cPrimary
            floatText.alpha = (255 * textAlpha).toInt()
            floatText.setShadowLayer(6f * k, 0f, 2f * k, 0xCC000000.toInt())
            c.drawText(label, cx, cy, floatText)
        } else {
            floatText.color = cSuccess
            floatText.alpha = (255 * textAlpha).toInt()
            floatText.setShadowLayer(4f * k, 0f, 2f * k, 0xB3000000.toInt())
            c.drawText(label, cx, cy, floatText)
        }
        c.restoreToCount(save)
    }

    private fun drawHammerBurst(c: Canvas, first: Cell, second: Cell, removeT: Float, overallT: Float) {
        val ringFade = (1f - overallT).coerceIn(0f, 1f)
        val ringEase = DecelerateInterpolator().getInterpolation(overallT)
        val burstCells = listOf(first, second)
        for (cell in burstCells) {
            val cx = centerX(cell.col)
            val cy = centerY(cell.row)

            stroke.color = cPaluGlow
            stroke.strokeWidth = 3.5f * k * (1f - 0.5f * ringEase)
            stroke.alpha = (230 * ringFade).toInt()
            c.drawCircle(cx, cy, tile * (0.45f + 1.15f * ringEase), stroke)

            val innerProgress = ((overallT - 0.08f) / 0.92f).coerceIn(0f, 1f)
            if (innerProgress > 0f) {
                stroke.color = cPaluCore
                stroke.strokeWidth = 2f * k
                stroke.alpha = (200 * (1f - innerProgress)).toInt()
                c.drawCircle(cx, cy, tile * (0.3f + 0.85f * innerProgress), stroke)
            }

            val sparkAlpha = (1f - overallT * overallT).coerceIn(0f, 1f)
            if (sparkAlpha > 0.02f) {
                val maxDist = tile * 1.25f
                val distEase = DecelerateInterpolator().getInterpolation(overallT)
                for (i in 0 until BURST_SPARKS) {
                    val angle = (i * (2.0 * Math.PI / BURST_SPARKS)) + Math.PI / 8.0
                    val radial = tile * 0.22f + maxDist * distEase * (if (i % 2 == 0) 1f else 0.72f)
                    val sx = cx + (cos(angle) * radial).toFloat()
                    val sy = cy + (sin(angle) * radial).toFloat()
                    val sr = (if (i % 2 == 0) 6.5f else 4.5f) * k * (1f - 0.55f * removeT.coerceAtLeast(overallT * 0.8f))
                    sparklePaint.color = if (i % 2 == 0) cPaluGlow else cPaluCore
                    sparklePaint.alpha = (255 * sparkAlpha).toInt()
                    drawSparkleStar(c, sx, sy, sr.coerceAtLeast(1f))
                }
            }
        }
        stroke.alpha = 255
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
        const val HAMMER_PREVIEW_KIND = -1
        const val PATH_MS = 260f
        const val REMOVE_MS = 240f
        const val SLIDE_MS = 250f
        const val HAMMER_PATH_MS = 280f
        const val HAMMER_REMOVE_MS = 380f
        const val HAMMER_FLOAT_HOLD_MS = 280f
        const val SHUFFLE_MS = 350L
        const val HINT_MS = 2000L
        const val SHAKE_MS = 200L
        const val SHIMMER_CYCLE_MS = 2200L
        private const val BURST_SPARKS = 8

        private val bitmapExecutor = Executors.newSingleThreadExecutor { r ->
            Thread(r, "oknet-theme-bitmap").apply { isDaemon = true }
        }

        /** Hitung batas konten tak-transparan agar PNG Tile Palu pas mengisi kotak tile. */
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
