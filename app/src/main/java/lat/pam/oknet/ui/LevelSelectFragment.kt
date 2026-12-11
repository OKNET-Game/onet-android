package lat.pam.oknet.ui

import android.animation.AnimatorSet
import android.animation.ObjectAnimator
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import lat.pam.oknet.R
import lat.pam.oknet.data.LocalUserData
import lat.pam.oknet.databinding.FragmentLevelSelectBinding
import lat.pam.oknet.databinding.ItemLevelCardBinding
import lat.pam.oknet.engine.LevelCatalog
import lat.pam.oknet.engine.LevelInfo
import lat.pam.oknet.engine.LevelMechanic

/**
 * Layar S3 (Level Select): grid 5x2 tanpa scroll dengan status locked/unlocked/cleared,
 * tooltip untuk level terkunci, dan animasi preview mekanik 1 detik sebelum masuk S4.
 */
class LevelSelectFragment : Fragment() {

    private enum class LevelStatus {
        CLEARED,
        UNLOCKED,
        LOCKED
    }

    private data class MiniTilePlacement(
        val row: Int,
        val col: Int,
        val dx: Int,
        val dy: Int,
        val drawableRes: Int
    )

    private var _binding: FragmentLevelSelectBinding? = null
    private val binding get() = _binding!!

    private var tooltipJob: Job? = null
    private var previewJob: Job? = null
    private var previewAnimator: AnimatorSet? = null

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentLevelSelectBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.btnBack.setOnClickListener {
            if (!binding.previewOverlay.isVisible) {
                (activity as? AppNavigator)?.navigateBack()
            }
        }
        val score = (activity as? AppNavigator)?.currentUserData?.cumulativeScore ?: 0L
        binding.tvScoreChipValue.text = java.text.NumberFormat.getIntegerInstance().format(score)
        renderLevelGrid()
    }

    fun refreshUserData() {
        if (_binding != null) {
            val score = (activity as? AppNavigator)?.currentUserData?.cumulativeScore ?: 0L
            binding.tvScoreChipValue.text = java.text.NumberFormat.getIntegerInstance().format(score)
            renderLevelGrid()
        }
    }

    private fun renderLevelGrid() {
        val navigator = activity as? AppNavigator
        val userData = navigator?.currentUserData
        val gapPx = resources.getDimensionPixelSize(R.dimen.s3_grid_gap)

        binding.rowTop.removeAllViews()
        binding.rowBottom.removeAllViews()

        LevelCatalog.levels.forEachIndexed { index, levelInfo ->
            val parentRow = if (index < COLUMNS_PER_ROW) binding.rowTop else binding.rowBottom
            val cardBinding = ItemLevelCardBinding.inflate(layoutInflater, parentRow, false)

            val isLastInRow = (index % COLUMNS_PER_ROW) == COLUMNS_PER_ROW - 1
            cardBinding.root.layoutParams = LinearLayout.LayoutParams(
                0,
                LinearLayout.LayoutParams.MATCH_PARENT,
                1f
            ).apply {
                marginEnd = if (isLastInRow) 0 else gapPx
            }

            bindLevelCard(cardBinding, levelInfo, userData)
            parentRow.addView(cardBinding.root)
        }
    }

    private fun bindLevelCard(
        card: ItemLevelCardBinding,
        info: LevelInfo,
        userData: LocalUserData?
    ) {
        val unlockedLevel = userData?.unlockedLevel ?: 1
        val bestScore = userData?.bestScores?.get(info.level) ?: 0
        val status = when {
            info.level > unlockedLevel -> LevelStatus.LOCKED
            info.level < unlockedLevel || bestScore > 0 -> LevelStatus.CLEARED
            else -> LevelStatus.UNLOCKED
        }

        card.tvLevelNumber.text = getString(R.string.s3_level_label, info.level)
        card.ivMechanicIcon.setImageResource(info.iconRes)
        card.tvMechanicName.setText(info.shortNameRes)

        when (status) {
            LevelStatus.CLEARED -> {
                card.root.setBackgroundResource(R.drawable.bg_level_card_cleared)
                card.root.alpha = 1f
                card.ivStatusIcon.setImageResource(R.drawable.ic_check_circle)
                card.ivStatusIcon.isVisible = true
                card.tvBestScore.text = java.text.NumberFormat.getIntegerInstance().format(bestScore)
                card.tvBestScore.setTextColor(ContextCompat.getColor(requireContext(), R.color.accent))
                card.tvStars.text = "★★★"
                card.tvStars.setTextColor(ContextCompat.getColor(requireContext(), R.color.palu))
                card.tvStars.alpha = 1f
            }
            LevelStatus.UNLOCKED -> {
                card.root.setBackgroundResource(R.drawable.bg_level_card_unlocked)
                card.root.alpha = 1f
                card.ivStatusIcon.isVisible = false
                card.tvBestScore.text = "Unlocked"
                card.tvBestScore.setTextColor(ContextCompat.getColor(requireContext(), R.color.on_surface_muted))
                card.tvStars.text = "☆☆☆"
                card.tvStars.setTextColor(ContextCompat.getColor(requireContext(), R.color.palu))
                card.tvStars.alpha = 0.55f
            }
            LevelStatus.LOCKED -> {
                card.root.setBackgroundResource(R.drawable.bg_level_card_locked)
                card.root.alpha = 0.65f
                card.ivStatusIcon.setImageResource(R.drawable.ic_lock)
                card.ivStatusIcon.isVisible = true
                card.tvBestScore.text = "Locked"
                card.tvBestScore.setTextColor(0xFF8A94C0.toInt())
                card.tvStars.text = "☆☆☆"
                card.tvStars.setTextColor(ContextCompat.getColor(requireContext(), R.color.palu))
                card.tvStars.alpha = 0.45f
            }
        }

        card.root.setOnClickListener {
            if (previewJob?.isActive == true) return@setOnClickListener
            if (status == LevelStatus.LOCKED) {
                shakeLockedCard(card.root)
                showLockedTooltip(info.level)
            } else {
                startMechanicPreviewAndLaunch(info)
            }
        }
    }

    private fun shakeLockedCard(target: View) {
        ObjectAnimator.ofFloat(target, View.TRANSLATION_X, 0f, -10f, 10f, -6f, 6f, 0f).apply {
            duration = 300L
            start()
        }
    }

    private fun showLockedTooltip(lockedLevel: Int) {
        tooltipJob?.cancel()
        val requiredLevel = (lockedLevel - 1).coerceAtLeast(1)
        binding.tvTooltipMessage.text = getString(R.string.s3_locked_tooltip, lockedLevel, requiredLevel)
        binding.tooltipBanner.isVisible = true
        binding.tooltipBanner.alpha = 1f

        tooltipJob = viewLifecycleOwner.lifecycleScope.launch {
            delay(TOOLTIP_DURATION_MS)
            binding.tooltipBanner.isVisible = false
        }
    }

    private fun startMechanicPreviewAndLaunch(info: LevelInfo) {
        tooltipJob?.cancel()
        binding.tooltipBanner.isVisible = false

        binding.tvPreviewTitle.text = getString(R.string.s3_level_label, info.level)
        binding.tvPreviewDesc.text = "1-second preview: ${getString(info.shortNameRes)} →"
        binding.previewOverlay.isVisible = true

        binding.previewProgress.progress = 0
        ObjectAnimator.ofInt(binding.previewProgress, "progress", 0, 100).apply {
            duration = PREVIEW_TOTAL_DURATION_MS
            start()
        }

        val animators = buildMiniBoardPreview(info.mechanic)
        previewAnimator?.cancel()
        previewAnimator = AnimatorSet().apply {
            playTogether(animators)
            duration = MECHANIC_ANIMATION_MS
            interpolator = DecelerateInterpolator()
            start()
        }

        previewJob = viewLifecycleOwner.lifecycleScope.launch {
            delay(PREVIEW_TOTAL_DURATION_MS)
            if (!isAdded) return@launch
            binding.previewOverlay.isVisible = false
            (activity as? AppNavigator)?.openGameplay(info.level)
        }
    }

    private fun buildMiniBoardPreview(mechanic: LevelMechanic): List<ObjectAnimator> {
        val tileSize = resources.getDimensionPixelSize(R.dimen.s3_preview_tile_size)
        val gap = (tileSize * 0.14f).toInt().coerceAtLeast(4)
        val stepPx = (tileSize + gap).toFloat()
        val rows = 3
        val cols = 6
        val boardWidth = tileSize * cols + gap * (cols - 1)
        val boardHeight = tileSize * rows + gap * (rows - 1)

        val board = binding.miniBoardContainer
        board.removeAllViews()
        board.layoutParams = board.layoutParams.apply {
            width = boardWidth + board.paddingStart + board.paddingEnd
            height = boardHeight + board.paddingTop + board.paddingBottom
        }

        val themeTiles = (activity as? AppNavigator)?.currentTheme?.tileDrawables.orEmpty()
        fun tileRes(i: Int): Int = themeTiles.getOrElse(i % themeTiles.size.coerceAtLeast(1)) { R.drawable.tile_default_01 }

        val tilePad = (tileSize * 0.14f).toInt().coerceAtLeast(4)
        val animators = mutableListOf<ObjectAnimator>()

        // Isi SEMUA slot 3x6 dengan tile agar tidak ada kotak kosong
        for (r in 0 until rows) {
            for (c in 0 until cols) {
                val drawable = tileRes((r * cols + c) % 4)
                val tileContainer = FrameLayout(requireContext()).apply {
                    setBackgroundResource(R.drawable.bg_tile_frame)
                    setPadding(tilePad, tilePad, tilePad, tilePad)
                    layoutParams = FrameLayout.LayoutParams(tileSize, tileSize).apply {
                        leftMargin = (c * stepPx).toInt()
                        topMargin = (r * stepPx).toInt()
                    }
                    addView(
                        ImageView(requireContext()).apply {
                            setImageResource(drawable)
                            layoutParams = FrameLayout.LayoutParams(
                                FrameLayout.LayoutParams.MATCH_PARENT,
                                FrameLayout.LayoutParams.MATCH_PARENT
                            )
                        }
                    )
                }
                board.addView(tileContainer)

                // Tentukan arah gerak tiap tile sesuai mekanik level
                val (dx, dy) = shiftVectorFor(mechanic, r, c, rows, cols)
                if (dx == 0 && dy == 0) {
                    animators += ObjectAnimator.ofFloat(tileContainer, View.SCALE_X, 1f, 1.06f, 1f)
                    animators += ObjectAnimator.ofFloat(tileContainer, View.SCALE_Y, 1f, 1.06f, 1f)
                } else {
                    if (dx != 0) {
                        animators += ObjectAnimator.ofFloat(tileContainer, View.TRANSLATION_X, 0f, dx * (stepPx * 0.35f))
                    }
                    if (dy != 0) {
                        animators += ObjectAnimator.ofFloat(tileContainer, View.TRANSLATION_Y, 0f, dy * (stepPx * 0.35f))
                    }
                }
            }
        }

        return animators
    }

    private fun shiftVectorFor(
        mechanic: LevelMechanic,
        row: Int,
        col: Int,
        rows: Int,
        cols: Int
    ): Pair<Int, Int> = when (mechanic) {
        LevelMechanic.STATIC -> 0 to 0
        LevelMechanic.DOWN -> 0 to 1
        LevelMechanic.UP -> 0 to -1
        LevelMechanic.RIGHT -> 1 to 0
        LevelMechanic.LEFT -> -1 to 0
        LevelMechanic.SPLIT_HORIZONTAL -> if (row < rows / 2) (1 to 0) else (-1 to 0)
        LevelMechanic.SPLIT_VERTICAL -> if (col < cols / 2) (0 to -1) else (0 to 1)
        LevelMechanic.CONVERGE_HORIZONTAL -> if (col < cols / 2) (1 to 0) else (-1 to 0)
        LevelMechanic.CONVERGE_VERTICAL -> if (row < rows / 2) (0 to 1) else (0 to -1)
        LevelMechanic.DIAGONAL_UP_RIGHT -> 1 to -1
    }

    private fun placementsForMechanic(
        mechanic: LevelMechanic,
        tileRes: (Int) -> Int
    ): List<MiniTilePlacement> = when (mechanic) {
        LevelMechanic.STATIC -> listOf(
            MiniTilePlacement(1, 1, 0, 0, tileRes(0)),
            MiniTilePlacement(1, 2, 0, 0, tileRes(1)),
            MiniTilePlacement(2, 1, 0, 0, tileRes(1)),
            MiniTilePlacement(2, 2, 0, 0, tileRes(0))
        )
        LevelMechanic.DOWN -> listOf(
            MiniTilePlacement(0, 0, 0, 2, tileRes(0)),
            MiniTilePlacement(0, 2, 0, 2, tileRes(1)),
            MiniTilePlacement(1, 1, 0, 2, tileRes(2)),
            MiniTilePlacement(1, 3, 0, 2, tileRes(3))
        )
        LevelMechanic.UP -> listOf(
            MiniTilePlacement(2, 0, 0, -2, tileRes(0)),
            MiniTilePlacement(2, 2, 0, -2, tileRes(1)),
            MiniTilePlacement(3, 1, 0, -2, tileRes(2)),
            MiniTilePlacement(3, 3, 0, -2, tileRes(3))
        )
        LevelMechanic.RIGHT -> listOf(
            MiniTilePlacement(0, 0, 2, 0, tileRes(0)),
            MiniTilePlacement(2, 0, 2, 0, tileRes(1)),
            MiniTilePlacement(1, 1, 2, 0, tileRes(2)),
            MiniTilePlacement(3, 1, 2, 0, tileRes(3))
        )
        LevelMechanic.LEFT -> listOf(
            MiniTilePlacement(0, 2, -2, 0, tileRes(0)),
            MiniTilePlacement(2, 2, -2, 0, tileRes(1)),
            MiniTilePlacement(1, 3, -2, 0, tileRes(2)),
            MiniTilePlacement(3, 3, -2, 0, tileRes(3))
        )
        LevelMechanic.SPLIT_HORIZONTAL -> listOf(
            MiniTilePlacement(0, 0, 2, 0, tileRes(0)),
            MiniTilePlacement(1, 1, 2, 0, tileRes(1)),
            MiniTilePlacement(2, 2, -2, 0, tileRes(2)),
            MiniTilePlacement(3, 3, -2, 0, tileRes(3))
        )
        LevelMechanic.SPLIT_VERTICAL -> listOf(
            MiniTilePlacement(2, 0, 0, -2, tileRes(0)),
            MiniTilePlacement(3, 1, 0, -2, tileRes(1)),
            MiniTilePlacement(0, 2, 0, 2, tileRes(2)),
            MiniTilePlacement(1, 3, 0, 2, tileRes(3))
        )
        LevelMechanic.CONVERGE_HORIZONTAL -> listOf(
            MiniTilePlacement(0, 0, 1, 0, tileRes(0)),
            MiniTilePlacement(2, 0, 1, 0, tileRes(1)),
            MiniTilePlacement(1, 3, -1, 0, tileRes(2)),
            MiniTilePlacement(3, 3, -1, 0, tileRes(3))
        )
        LevelMechanic.CONVERGE_VERTICAL -> listOf(
            MiniTilePlacement(0, 0, 0, 1, tileRes(0)),
            MiniTilePlacement(0, 2, 0, 1, tileRes(1)),
            MiniTilePlacement(3, 1, 0, -1, tileRes(2)),
            MiniTilePlacement(3, 3, 0, -1, tileRes(3))
        )
        LevelMechanic.DIAGONAL_UP_RIGHT -> listOf(
            MiniTilePlacement(2, 0, 2, -2, tileRes(0)),
            MiniTilePlacement(3, 0, 2, -2, tileRes(1)),
            MiniTilePlacement(3, 1, 2, -2, tileRes(2)),
            MiniTilePlacement(2, 1, 2, -2, tileRes(3))
        )
    }

    override fun onDestroyView() {
        tooltipJob?.cancel()
        previewJob?.cancel()
        previewAnimator?.cancel()
        super.onDestroyView()
        _binding = null
    }

    companion object {
        private const val COLUMNS_PER_ROW = 5
        private const val MINI_GRID_SIZE = 4
        private const val TOOLTIP_DURATION_MS = 2400L
        private const val MECHANIC_ANIMATION_MS = 1400L
        private const val PREVIEW_TOTAL_DURATION_MS = 1800L
    }
}
