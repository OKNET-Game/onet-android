package app.project.lofa.ui

import android.animation.ValueAnimator
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.animation.LinearInterpolator
import android.widget.ImageView
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import app.project.lofa.R
import app.project.lofa.data.AvatarStore
import app.project.lofa.data.LocalUserData
import app.project.lofa.data.UserPreferencesRepository
import app.project.lofa.databinding.FragmentHomeBinding
import app.project.lofa.engine.LevelCatalog
import app.project.lofa.engine.LevelMechanic

/**
 * Layar S2 (Home): layout landscape 2 kolom dengan Profile chip guest, info skor/tema,
 * board demo auto-play, dan animasi preview mekanik saat menekan tombol Play.
 */
class HomeFragment : Fragment() {

    private var _binding: FragmentHomeBinding? = null
    private val binding get() = _binding!!

    private var previewJob: Job? = null
    private var previewAnimator: ValueAnimator? = null
    private lateinit var prefsRepository: UserPreferencesRepository
    private val authViewModel: AuthViewModel by viewModels {
        AuthViewModel.factory(requireActivity().application)
    }
    private var loginSheetHelper: LoginSheetHelper? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefsRepository = UserPreferencesRepository(requireContext().applicationContext)
        loginSheetHelper = LoginSheetHelper(
            fragment = this,
            authViewModel = authViewModel,
            prefsRepository = prefsRepository,
            onAuthCompleted = { updated ->
                (activity as? AppNavigator)?.onUserDataUpdated(updated)
                refreshUserData()
            }
        )
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentHomeBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.btnPlay.enablePrimaryPressShift()
        bindUserState()
        setupNavigation()

        viewLifecycleOwner.lifecycleScope.launch {
            prefsRepository.userDataFlow.distinctUntilChanged().collect { latest ->
                if (_binding != null) {
                    bindUserState(latest)
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        bindUserState()
        binding.homeDemoBoard.startDemo()
    }

    override fun onPause() {
        cancelPreview()
        _binding?.homeDemoBoard?.stopDemo()
        super.onPause()
    }

    fun refreshUserData() {
        if (_binding != null) {
            bindUserState()
            setupNavigation()
        }
    }

    private fun bindUserState(userOverride: LocalUserData? = null) {
        val navigator = activity as? AppNavigator
        val user = userOverride ?: navigator?.currentUserData
        val theme = navigator?.currentTheme

        val nickname = user?.nickname ?: getString(R.string.default_guest_nickname)
        val isGuest = user?.isGuest ?: true
        val score = user?.cumulativeScore ?: 0
        val unlockedLevel = user?.unlockedLevel ?: 1
        val themeName = theme?.name ?: user?.activeThemeName ?: getString(R.string.default_theme_name)

        binding.tvNickname.text = nickname
        binding.tvAccountBadge.text = if (isGuest) {
            getString(R.string.badge_guest)
        } else {
            getString(R.string.badge_logged_in)
        }
        binding.tvCumulativeScore.text = score.toString()
        binding.tvActiveTheme.text = themeName
        binding.tvCurrentLevel.text = getString(R.string.label_level_value, unlockedLevel)
        binding.btnPlay.text = getString(R.string.btn_play_with_level, unlockedLevel)

        if (!AvatarStore.bind(binding.ivProfileAvatar, user?.avatarKey)) {
            binding.ivProfileAvatar.scaleType = ImageView.ScaleType.FIT_CENTER
            binding.ivProfileAvatar.setImageResource(R.drawable.ic_person)
        }

        binding.homeDemoBoard.setTileResIds(theme?.tileDrawables.orEmpty())
    }

    private fun setupNavigation() {
        val navigator = activity as? AppNavigator ?: return

        binding.chipProfile.setOnClickListener {
            val isGuest = (activity as? AppNavigator)?.currentUserData?.isGuest ?: true
            if (isGuest) {
                loginSheetHelper?.showLoginSheet()
            } else {
                navigator.openSettings()
            }
        }
        binding.btnPlay.setOnClickListener {
            if (previewJob?.isActive == true) return@setOnClickListener
            val targetLevel = navigator.currentUserData?.unlockedLevel ?: 1
            startMechanicPreviewAndLaunch(targetLevel)
        }
        binding.btnLevelSelect.setOnClickListener { navigator.openLevelSelect() }
        binding.btnThemes.setOnClickListener { navigator.openThemeList() }
        binding.btnLeaderboard.setOnClickListener { navigator.openLeaderboard() }
        binding.btnSettings.setOnClickListener { navigator.openSettings() }
    }

    private fun startMechanicPreviewAndLaunch(level: Int) {
        val info = LevelCatalog.levels.firstOrNull { it.level == level }
        val previewLevel = info?.let { mechanicToPreviewLevel(it.mechanic) } ?: level.coerceIn(1, 10)

        // Jeda board demo di belakang supaya tidak rebutan render dengan popup preview
        binding.homeDemoBoard.stopDemo()
        binding.tvPreviewTitle.text = getString(R.string.s3_level_label, level)
        binding.previewOverlay.isVisible = true

        val themeTiles = (activity as? AppNavigator)?.currentTheme?.tileDrawables.orEmpty()
        binding.mechanicIntroView.setTileResIds(themeTiles)
        binding.mechanicIntroView.setLevel(previewLevel)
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
            (activity as? AppNavigator)?.openGameplay(level)
        }
    }

    private fun cancelPreview() {
        previewJob?.cancel()
        previewJob = null
        previewAnimator?.cancel()
        previewAnimator = null
        _binding?.previewOverlay?.isVisible = false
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
        loginSheetHelper?.dismissAll()
        cancelPreview()
        _binding?.homeDemoBoard?.stopDemo()
        super.onDestroyView()
        _binding = null
    }

    companion object {
        private const val PREVIEW_TOTAL_DURATION_MS = 1800L
    }
}
