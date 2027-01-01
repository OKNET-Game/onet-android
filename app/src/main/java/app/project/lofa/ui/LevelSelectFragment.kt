package app.project.lofa.ui

import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.animation.LinearInterpolator
import android.widget.LinearLayout
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import app.project.lofa.R
import app.project.lofa.data.LocalUserData
import app.project.lofa.databinding.FragmentLevelSelectBinding
import app.project.lofa.databinding.ItemLevelCardBinding
import app.project.lofa.engine.LevelCatalog
import app.project.lofa.engine.LevelInfo
import app.project.lofa.engine.LevelMechanic
import java.text.NumberFormat

/**
 * Layar S3 (Level Select): grid 5x2 tanpa scroll dengan status locked/unlocked/cleared,
 * tooltip untuk level terkunci, dan animasi preview mekanik di atas progress bar hijau sebelum masuk S4.
 */
class LevelSelectFragment : Fragment() {

    private enum class LevelStatus {
        CLEARED,
        UNLOCKED,
        LOCKED
    }

    private var _binding: FragmentLevelSelectBinding? = null
    private val binding get() = _binding!!

    private var tooltipJob: Job? = null
    private var previewJob: Job? = null
    private var previewAnimator: ValueAnimator? = null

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
        binding.tvScoreChipValue.text = NumberFormat.getIntegerInstance().format(score)
        renderLevelGrid()
    }

    fun refreshUserData() {
        if (_binding != null) {
            val score = (activity as? AppNavigator)?.currentUserData?.cumulativeScore ?: 0L
            binding.tvScoreChipValue.text = NumberFormat.getIntegerInstance().format(score)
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
                card.tvBestScore.text = NumberFormat.getIntegerInstance().format(bestScore)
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
            _binding?.tooltipBanner?.isVisible = false
        }
    }

    private fun startMechanicPreviewAndLaunch(info: LevelInfo) {
        tooltipJob?.cancel()
        binding.tooltipBanner.isVisible = false

        binding.tvPreviewTitle.text = getString(R.string.s3_level_label, info.level)
        binding.tvPreviewDesc.text = "1-second preview: ${getString(info.shortNameRes)} →"
        binding.previewOverlay.isVisible = true

        val themeTiles = (activity as? AppNavigator)?.currentTheme?.tileDrawables.orEmpty()
        binding.mechanicIntroView.setTileResIds(themeTiles)
        binding.mechanicIntroView.setLevel(mechanicToPreviewLevel(info.mechanic))
        binding.mechanicIntroView.setProgress(0f)

        val progressMax = binding.previewProgress.max
        binding.previewProgress.progress = 0

        previewAnimator?.cancel()
        previewAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = PREVIEW_TOTAL_DURATION_MS
            interpolator = LinearInterpolator()
            addUpdateListener { anim ->
                val b = _binding ?: return@addUpdateListener
                val t = anim.animatedValue as Float
                b.previewProgress.progress = (t * progressMax).toInt()
                b.mechanicIntroView.setProgress(t)
            }
            start()
        }

        previewJob?.cancel()
        previewJob = viewLifecycleOwner.lifecycleScope.launch {
            delay(PREVIEW_TOTAL_DURATION_MS)
            if (!isAdded || _binding == null) return@launch
            binding.previewOverlay.isVisible = false
            (activity as? AppNavigator)?.openGameplay(info.level)
        }
    }

    private fun mechanicToPreviewLevel(mechanic: LevelMechanic): Int = when (mechanic) {
        LevelMechanic.STATIC -> 1
        LevelMechanic.DOWN -> 2
        LevelMechanic.UP -> 3
        LevelMechanic.RIGHT -> 4
        LevelMechanic.LEFT -> 5
        LevelMechanic.SPLIT_HORIZONTAL -> 6
        LevelMechanic.SPLIT_VERTICAL -> 7
        LevelMechanic.CONVERGE_HORIZONTAL -> 8
        LevelMechanic.CONVERGE_VERTICAL -> 9
        LevelMechanic.DIAGONAL_UP_RIGHT -> 10
    }

    override fun onDestroyView() {
        tooltipJob?.cancel()
        previewJob?.cancel()
        previewAnimator?.cancel()
        previewAnimator = null
        _binding = null
        super.onDestroyView()
    }

    companion object {
        private const val COLUMNS_PER_ROW = 5
        private const val TOOLTIP_DURATION_MS = 2400L
        private const val PREVIEW_TOTAL_DURATION_MS = 1800L
    }
}
