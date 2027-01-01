package app.project.lofa.ui

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.os.Build
import android.os.Bundle
import android.view.HapticFeedbackConstants
import android.view.LayoutInflater
import android.view.SoundEffectConstants
import android.view.View
import android.view.animation.AccelerateDecelerateInterpolator
import android.view.animation.LinearInterpolator
import androidx.activity.OnBackPressedCallback
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import app.project.lofa.R
import app.project.lofa.databinding.ActivityGameBinding
import app.project.lofa.databinding.IncludeGameOverlaysBinding
import app.project.lofa.databinding.IncludeItemButtonsBinding
import app.project.lofa.databinding.ItemThemeCardBinding
import app.project.lofa.engine.LevelCatalog
import app.project.lofa.theme.ActiveTheme
import app.project.lofa.theme.CustomThemeRules
import app.project.lofa.theme.ThemeManager
import java.text.NumberFormat
import java.util.Locale

/** S4 Gameplay, S5 Pause Overlay, S6 Result. Aturan ada di [app.project.lofa.game]. */
class GameActivity : AppCompatActivity() {

    private lateinit var binding: ActivityGameBinding
    private lateinit var overlays: IncludeGameOverlaysBinding
    private lateinit var items: IncludeItemButtonsBinding

    private val level: Int by lazy { intent.getIntExtra(EXTRA_LEVEL, 1).coerceIn(1, LevelCatalog.levels.size) }
    private val viewModel: GameViewModel by viewModels { GameViewModel.factory(application, level) }

    private var activeTheme: ActiveTheme? = null
    private var appliedThemeId: String? = null
    private var themeLoadToken = 0
    private var lastThemeList: List<ThemeOption> = emptyList()
    private var shownBoardVersion = -1
    private var lastOverlay = Overlay.NONE
    private var pendingThemeId: String? = null
    private var lowPulse: ObjectAnimator? = null
    private var introAnimator: ValueAnimator? = null
    private var isTransitioningToNext = false
    private var lastHammerTooltipVisible = false
    private val hideToast = Runnable { overlays.toast.visibility = View.GONE }
    private val hideHammerTooltip = Runnable { viewModel.onDismissHammerTooltip() }

    private val backCallback = object : OnBackPressedCallback(true) {
        override fun handleOnBackPressed() {
            if (isTransitioningToNext) return
            when (viewModel.state.value.overlay) {
                Overlay.NONE -> viewModel.onPauseClicked()
                Overlay.PAUSE -> viewModel.onResume()
                Overlay.QUIT_CONFIRM -> viewModel.onQuitCancel()
                Overlay.MIX -> viewModel.onMixCancel()
                Overlay.THEME -> viewModel.onThemeCancel()
                Overlay.RESULT -> navigateToMain(MainActivity.DEST_LEVELS)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivityGameBinding.inflate(layoutInflater)
        setContentView(binding.root)
        overlays = IncludeGameOverlaysBinding.bind(binding.root)
        items = IncludeItemButtonsBinding.bind(binding.root)

        hideSystemBars()
        applySafeAreaInsets()

        onBackPressedDispatcher.addCallback(this, backCallback)
        bindInput()

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch { viewModel.state.collect(::render) }
                launch { viewModel.events.collect(::handleEvent) }
            }
        }
    }

    private fun hideSystemBars() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val windowInsetsController = WindowCompat.getInsetsController(window, window.decorView)
        windowInsetsController.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        windowInsetsController.hide(WindowInsetsCompat.Type.systemBars())
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            hideSystemBars()
        }
    }

    private fun applySafeAreaInsets() {
        val padH = resources.getDimensionPixelSize(R.dimen.game_pad_h)
        val padTop = resources.getDimensionPixelSize(R.dimen.game_pad_top)
        val padBottom = resources.getDimensionPixelSize(R.dimen.game_pad_bottom)

        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { _, insets ->
            val safeInsets = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
            )
            val left = maxOf(safeInsets.left, padH)
            val top = maxOf(safeInsets.top, padTop)
            val right = maxOf(safeInsets.right, padH)
            val bottom = maxOf(safeInsets.bottom, padBottom)

            binding.content.setPadding(left, top, right, bottom)
            overlays.resultContent.setPadding(left, top, right, bottom)
            insets
        }
    }

    override fun onStart() {
        super.onStart()
        viewModel.refreshThemes()
        val s = viewModel.state.value
        if (s.themeLoaded) {
            applyActiveTheme(s.activeThemeId, s.activeTheme, force = true)
        }
        viewModel.recoverIfStuck()
    }

    private fun applyActiveTheme(themeId: String, themeName: String, force: Boolean = false) {
        if (!force && themeId == appliedThemeId) return
        appliedThemeId = themeId
        val token = ++themeLoadToken
        lifecycleScope.launch {
            val loaded = runCatching {
                withContext(Dispatchers.IO) {
                    ThemeManager.loadActiveTheme(applicationContext, themeId, themeName)
                }
            }.getOrElse {
                ThemeManager.loadActiveTheme(
                    CustomThemeRules.DEFAULT_THEME_ID,
                    CustomThemeRules.DEFAULT_THEME_NAME,
                )
            }
            if (isFinishing || isDestroyed || token != themeLoadToken) return@launch
            activeTheme = loaded
            binding.board.setActiveTheme(loaded)
        }
    }

    override fun onStop() {
        cancelNextLevelPreview()
        viewModel.onPauseClicked()
        super.onStop()
    }

    override fun onDestroy() {
        cancelNextLevelPreview()
        binding.root.removeCallbacks(hideToast)
        binding.root.removeCallbacks(hideHammerTooltip)
        lowPulse?.cancel()
        super.onDestroy()
    }

    private fun bindInput() {
        binding.board.onCellTap = viewModel::onTap
        binding.btnPause.setOnClickListener { viewModel.onPauseClicked() }
        items.btnHint.setOnClickListener { viewModel.onHint() }
        items.btnMix.setOnClickListener { viewModel.onMixClicked() }
        items.btnTheme.setOnClickListener { viewModel.onThemeClicked() }

        overlays.btnMixCancel.setOnClickListener { viewModel.onMixCancel() }
        overlays.btnMixConfirm.enablePrimaryPressShift()
        overlays.btnMixConfirm.setOnClickListener { viewModel.onMixConfirm() }
        overlays.btnThemeCancel.setOnClickListener { viewModel.onThemeCancel() }
        overlays.btnThemeUse.enablePrimaryPressShift()
        overlays.btnThemeUse.setOnClickListener {
            viewModel.onThemeConfirm(pendingThemeId ?: return@setOnClickListener)
        }
        overlays.tooltipHammer.setOnClickListener { viewModel.onDismissHammerTooltip() }
        overlays.btnDismissHammerTooltip.setOnClickListener { viewModel.onDismissHammerTooltip() }

        // S5 Pause Overlay
        overlays.btnPauseResume.enablePrimaryPressShift()
        overlays.btnPauseResume.setOnClickListener { viewModel.onResume() }
        overlays.btnPauseRestart.setOnClickListener { viewModel.restart() }
        overlays.btnPauseQuit.setOnClickListener { viewModel.onQuitClicked() }
        overlays.btnPauseSound.setOnClickListener { viewModel.onToggleSound() }
        overlays.btnPauseMusic.setOnClickListener { viewModel.onToggleMusic() }
        overlays.btnPauseVibration.setOnClickListener { viewModel.onToggleVibration() }

        // S14 Quit Confirm
        overlays.btnQuitCancel.setOnClickListener { viewModel.onQuitCancel() }
        overlays.btnQuitConfirm.setOnClickListener { navigateToMain(MainActivity.DEST_LEVELS) }

        // S6 Result
        overlays.btnResultRestart.setOnClickListener { viewModel.restart() }
        overlays.btnResultLevels.setOnClickListener { navigateToMain(MainActivity.DEST_LEVELS) }
        overlays.btnResultHome.setOnClickListener { navigateToMain(MainActivity.DEST_HOME) }
        overlays.btnResultPrimary.enablePrimaryPressShift()
        overlays.btnResultPrimary.setOnClickListener {
            if (isTransitioningToNext) return@setOnClickListener
            val result = viewModel.state.value.result ?: return@setOnClickListener
            if (result.won && result.hasNextLevel) {
                showNextLevelPreviewAndLaunch(level + 1)
            } else {
                viewModel.restart()
            }
        }
    }

    /** Tampilkan animasi preview mekanik level berikutnya sebelum membuka gameplay. */
    private fun showNextLevelPreviewAndLaunch(nextLevel: Int) {
        isTransitioningToNext = true
        val nextInfo = LevelCatalog.getLevel(nextLevel)
        val themeTiles = (activeTheme ?: ThemeManager.loadActiveTheme(
            CustomThemeRules.DEFAULT_THEME_ID,
            CustomThemeRules.DEFAULT_THEME_NAME,
        )).tileDrawables

        overlays.txtIntroLevel.text = getString(R.string.s3_level_label, nextInfo.level)
        overlays.txtIntroMechanic.text =
            "${getString(nextInfo.shortNameRes)} · ${getString(nextInfo.descriptionRes)}"
        overlays.mechanicIntroView.setTileResIds(themeTiles)
        overlays.mechanicIntroView.setLevel(nextInfo.level)
        overlays.mechanicIntroView.setProgress(0f)
        overlays.introProgress.progress = 0
        overlays.overlayLevelIntro.visibility = View.VISIBLE

        val progressMax = overlays.introProgress.max
        var cancelled = false
        introAnimator?.cancel()
        introAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = LEVEL_INTRO_DURATION_MS
            interpolator = LinearInterpolator()
            addUpdateListener { anim ->
                val t = anim.animatedValue as Float
                overlays.introProgress.progress = (t * progressMax).toInt()
                overlays.mechanicIntroView.setProgress(t)
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationCancel(animation: Animator) {
                    cancelled = true
                }

                override fun onAnimationEnd(animation: Animator) {
                    introAnimator = null
                    if (cancelled || isFinishing || isDestroyed) return
                    startActivity(newIntent(this@GameActivity, nextInfo.level))
                    finish()
                }
            })
            start()
        }
    }

    private fun cancelNextLevelPreview() {
        introAnimator?.cancel()
        introAnimator = null
        if (isTransitioningToNext) {
            isTransitioningToNext = false
            overlays.overlayLevelIntro.visibility = View.GONE
        }
    }

    private fun navigateToMain(dest: String) {
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(MainActivity.EXTRA_RETURN_DEST, dest)
        }
        startActivity(intent)
        finish()
    }

    // ---- State ----
    private fun render(s: GameUiState) {
        if (s.themeLoaded) {
            applyActiveTheme(s.activeThemeId, s.activeTheme)
        }
        if (s.boardVersion != shownBoardVersion) {
            shownBoardVersion = s.boardVersion
            binding.board.setBoard(s.board)
        }
        binding.board.setSelected(s.selectedId)

        binding.txtLevel.text = getString(R.string.s3_level_label, s.level)
        binding.txtScore.text = s.score.toString()
        renderTimer(s)

        val hintAvailable = s.hintsLeft > 0
        val mixAvailable = s.mixLeft > 0
        items.badgeHint.text = s.hintsLeft.toString()
        items.badgeMix.text = s.mixLeft.toString()
        items.btnHint.isEnabled = hintAvailable
        items.btnHint.isClickable = hintAvailable
        items.btnHint.isFocusable = hintAvailable
        items.badgeHint.isEnabled = hintAvailable
        items.badgeHint.setTextColor(
            ContextCompat.getColor(this, if (hintAvailable) R.color.ok_on_primary else R.color.ok_on_surface_muted)
        )
        items.btnHint.contentDescription = getString(if (hintAvailable) R.string.cd_hint else R.string.cd_hint_used)
        items.btnHint.alpha = if (hintAvailable) 1f else DISABLED_ALPHA

        items.btnMix.isEnabled = mixAvailable
        items.btnMix.isClickable = mixAvailable
        items.btnMix.isFocusable = mixAvailable
        items.badgeMix.isEnabled = mixAvailable
        items.badgeMix.setTextColor(
            ContextCompat.getColor(this, if (mixAvailable) R.color.ok_on_primary else R.color.ok_on_surface_muted)
        )
        items.btnMix.contentDescription = getString(if (mixAvailable) R.string.cd_mix else R.string.cd_mix_used)
        items.btnMix.alpha = if (mixAvailable) 1f else DISABLED_ALPHA

        val showTooltip = s.showHammerTooltip && s.overlay == Overlay.NONE && !s.banner
        overlays.tooltipHammer.visibility = showTooltip.toVisibility()
        if (showTooltip && !lastHammerTooltipVisible) {
            binding.root.removeCallbacks(hideHammerTooltip)
            binding.root.postDelayed(hideHammerTooltip, HAMMER_TOOLTIP_MS)
        } else if (!showTooltip && lastHammerTooltipVisible) {
            binding.root.removeCallbacks(hideHammerTooltip)
        }
        lastHammerTooltipVisible = showTooltip

        overlays.bannerShuffle.visibility = if (s.banner) View.VISIBLE else View.GONE
        overlays.overlayMix.visibility = (s.overlay == Overlay.MIX).toVisibility()
        overlays.overlayTheme.visibility = (s.overlay == Overlay.THEME).toVisibility()
        overlays.overlayPause.visibility = (s.overlay == Overlay.PAUSE).toVisibility()
        overlays.overlayQuitConfirm.visibility = (s.overlay == Overlay.QUIT_CONFIRM).toVisibility()
        overlays.overlayResult.visibility = (s.overlay == Overlay.RESULT).toVisibility()

        renderPauseToggles(s)

        if (s.overlay == Overlay.THEME) {
            val entering = lastOverlay != Overlay.THEME
            if (entering || s.themes != lastThemeList) {
                pendingThemeId = if (entering || s.themes.none { it.id == pendingThemeId }) {
                    s.activeThemeId
                } else {
                    pendingThemeId
                }
                lastThemeList = s.themes
                buildThemeCards(s)
            }
        }
        if (s.overlay == Overlay.RESULT) renderResult(s)
        lastOverlay = s.overlay
    }

    private fun renderPauseToggles(s: GameUiState) {
        overlays.btnPauseSound.setBackgroundResource(
            if (s.soundEnabled) R.drawable.bg_secondary_button else R.drawable.bg_toggle_off
        )
        overlays.iconPauseSound.setImageResource(
            if (s.soundEnabled) R.drawable.ic_sound else R.drawable.ic_sound_off
        )

        overlays.btnPauseMusic.setBackgroundResource(
            if (s.musicEnabled) R.drawable.bg_secondary_button else R.drawable.bg_toggle_off
        )
        overlays.iconPauseMusic.setImageResource(
            if (s.musicEnabled) R.drawable.ic_music else R.drawable.ic_music_off
        )

        overlays.btnPauseVibration.setBackgroundResource(
            if (s.vibrationEnabled) R.drawable.bg_secondary_button else R.drawable.bg_toggle_off
        )
        overlays.iconPauseVibration.setImageResource(
            if (s.vibrationEnabled) R.drawable.ic_vibration else R.drawable.ic_vibration_off
        )
    }

    private fun renderTimer(s: GameUiState) {
        val seconds = ((s.remainingMs + 999) / 1000).toInt()
        val base = "%d:%02d".format(seconds / 60, seconds % 60)
        binding.txtTime.text = base
        binding.timerBar.progress = (s.timerFraction * binding.timerBar.max).toInt()
        val color = ContextCompat.getColor(this, if (s.timerLow) R.color.ok_timer_low else R.color.ok_accent)
        binding.timerBar.progressTintList = ColorStateList.valueOf(color)
        binding.txtTime.setTextColor(ContextCompat.getColor(this, if (s.timerLow) R.color.ok_timer_low else R.color.ok_on_surface))
        if (s.timerLow && s.phase == Phase.PLAYING) {
            if (lowPulse == null) {
                lowPulse = ObjectAnimator.ofFloat(binding.timerBar, View.ALPHA, 1f, 0.45f).apply {
                    duration = 500
                    repeatCount = ObjectAnimator.INFINITE
                    repeatMode = ObjectAnimator.REVERSE
                    interpolator = AccelerateDecelerateInterpolator()
                    start()
                }
            }
        } else if (lowPulse != null) {
            lowPulse?.cancel()
            lowPulse = null
            binding.timerBar.alpha = 1f
        }
    }

    private fun buildThemeCards(s: GameUiState) {
        val list = overlays.themeList
        list.removeAllViews()
        val inflater = LayoutInflater.from(this)
        val cards = s.themes.map { theme ->
            val c = ItemThemeCardBinding.inflate(inflater, list, false)
            c.themeThumb.kinds = theme.chars
            c.themeThumb.setImageFiles(theme.previewFiles)
            c.themeName.text = theme.name
            if (theme.complete) {
                c.themeSub.text = if (theme.isDefault) {
                    getString(R.string.theme_default_tag)
                } else {
                    getString(R.string.theme_progress, theme.owned, theme.total)
                }
                c.root.alpha = 1f
            } else {
                c.themeSub.text = getString(R.string.theme_incomplete, theme.owned, theme.total)
                c.themeSub.setTextColor(ContextCompat.getColor(this, R.color.ok_danger))
                c.root.alpha = INCOMPLETE_ALPHA
            }
            c.themeBadge.visibility = (theme.id == s.activeThemeId).toVisibility(View.INVISIBLE)
            list.addView(c.root)
            theme to c
        }
        fun refresh() = cards.forEach { (theme, c) ->
            c.root.setBackgroundResource(
                if (theme.id == pendingThemeId) R.drawable.bg_theme_card_selected else R.drawable.bg_theme_card,
            )
        }
        cards.forEach { (theme, c) ->
            c.root.setOnClickListener {
                if (theme.complete) {
                    pendingThemeId = theme.id
                    refresh()
                }
            }
        }
        refresh()
    }

    private fun renderResult(s: GameUiState) {
        val r = s.result ?: return
        val numberFormat = NumberFormat.getIntegerInstance(Locale.US)
        val isFinalWin = r.won && !r.hasNextLevel

        val (titleText, titleColorRes, subText) = when {
            isFinalWin -> Triple(
                getString(R.string.result_final_heading),
                R.color.ok_success,
                getString(R.string.result_final_sub),
            )
            r.won -> Triple(
                getString(R.string.result_win_heading),
                R.color.ok_primary,
                getString(R.string.result_win_sub, r.level),
            )
            r.reason == EndReason.TIME_UP -> Triple(
                getString(R.string.result_lose_heading),
                R.color.ok_danger,
                getString(R.string.result_lose_sub, r.level),
            )
            else -> Triple(
                getString(R.string.result_no_moves_heading),
                R.color.ok_danger,
                getString(R.string.result_lose_sub, r.level),
            )
        }

        overlays.txtResultTitle.text = titleText
        overlays.txtResultTitle.setTextColor(ContextCompat.getColor(this, titleColorRes))
        overlays.txtResultSubtitle.text = subText

        val starsList = List(3) { index -> if (index < r.stars) "★" else "☆" }
        overlays.txtResultStars.text = starsList.joinToString(" ")
        overlays.txtResultStars.visibility = r.won.toVisibility()

        overlays.txtResultScore.text = getString(R.string.result_level_score_value, numberFormat.format(r.score))
        overlays.txtResultTotalScore.text = getString(R.string.result_total_score, numberFormat.format(r.totalScore))
        overlays.txtResultBest.visibility = (r.won && r.newBest).toVisibility()

        val sec = ((r.remainingMs + 999) / 1000).toInt()
        overlays.txtResultStatTime.text = "%d:%02d".format(sec / 60, sec % 60)
        overlays.txtResultStatMatches.text = r.pairsMatched.toString()
        overlays.txtResultStatHammer.text = "${r.hammerPairsMatched}/${r.hammerPairsTotal}"
        overlays.txtResultStatItems.text = getString(R.string.result_items_value, r.hintsUsed, r.mixUsed)

        when {
            r.won && r.hasNextLevel -> {
                overlays.btnResultPrimary.visibility = View.VISIBLE
                overlays.iconResultPrimary.setImageResource(R.drawable.ic_next)
                overlays.iconResultPrimary.imageTintList = null
                overlays.txtResultPrimary.setText(R.string.result_next)
            }
            !r.won -> {
                overlays.btnResultPrimary.visibility = View.VISIBLE
                overlays.iconResultPrimary.setImageResource(R.drawable.ic_restart)
                overlays.iconResultPrimary.imageTintList = ColorStateList.valueOf(
                    ContextCompat.getColor(this, R.color.ok_on_primary)
                )
                overlays.txtResultPrimary.setText(R.string.result_retry)
            }
            else -> {
                overlays.btnResultPrimary.visibility = View.GONE
            }
        }

        overlays.btnResultRestart.visibility = r.won.toVisibility()
    }

    // ---- Events ----
    private fun handleEvent(e: GameEvent) {
        val currentState = viewModel.state.value
        when (e) {
            is GameEvent.Matched -> {
                if (currentState.soundEnabled) {
                    binding.board.playSoundEffect(SoundEffectConstants.CLICK)
                }
                binding.board.playMatch(e.result) { viewModel.onMatchAnimationDone() }
            }
            is GameEvent.Invalid -> {
                binding.board.playInvalid(e.firstId, e.secondId)
                if (currentState.vibrationEnabled) {
                    binding.board.performHapticFeedback(
                        if (Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.REJECT else HapticFeedbackConstants.LONG_PRESS,
                    )
                }
            }
            is GameEvent.Hint -> binding.board.showHint(e.firstId, e.secondId)
            is GameEvent.Shuffle -> binding.board.playShuffle(e.newBoard) { viewModel.onShuffleAnimationDone() }
            is GameEvent.Toast -> showToast(getString(e.message))
        }
    }

    private fun showToast(message: String) {
        overlays.toast.text = message
        overlays.toast.visibility = View.VISIBLE
        binding.root.removeCallbacks(hideToast)
        binding.root.postDelayed(hideToast, TOAST_MS)
    }

    private fun Boolean.toVisibility(hidden: Int = View.GONE) = if (this) View.VISIBLE else hidden

    companion object {
        const val EXTRA_LEVEL = "level"
        private const val DISABLED_ALPHA = 0.45f
        private const val INCOMPLETE_ALPHA = 0.4f
        private const val TOAST_MS = 2000L
        private const val HAMMER_TOOLTIP_MS = 6500L
        private const val LEVEL_INTRO_DURATION_MS = 1800L

        fun newIntent(context: Context, level: Int) =
            Intent(context, GameActivity::class.java).putExtra(EXTRA_LEVEL, level)
    }
}
