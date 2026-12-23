package lat.pam.oknet.ui

import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.animation.AccelerateDecelerateInterpolator
import androidx.fragment.app.Fragment
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import lat.pam.oknet.R
import lat.pam.oknet.databinding.FragmentHomeBinding

/**
 * Layar S2 (Home): layout landscape 2 kolom dengan Profile chip guest, info skor/tema, dan rail aksi.
 */
class HomeFragment : Fragment() {

    private var _binding: FragmentHomeBinding? = null
    private val binding get() = _binding!!

    private val tileAnimators = mutableListOf<ObjectAnimator>()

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
        startTileIdleAnimation()
    }

    fun refreshUserData() {
        if (_binding != null) {
            bindUserState()
            setupNavigation()
        }
    }

    private fun bindUserState() {
        val navigator = activity as? AppNavigator
        val user = navigator?.currentUserData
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

        val drawables = theme?.tileDrawables.orEmpty()
        val slots = listOf(binding.ivTile1, binding.ivTile2, binding.ivTile3, binding.ivTile4)
        slots.forEachIndexed { index, imageView ->
            if (index < drawables.size) {
                imageView.setImageResource(drawables[index])
            }
        }
        binding.ivTileHammer.setImageResource(theme?.hammerDrawable ?: R.drawable.tile_hammer_gold)
    }

    private fun setupNavigation() {
        val navigator = activity as? AppNavigator ?: return
        val unlockedLevel = navigator.currentUserData?.unlockedLevel ?: 1

        binding.chipProfile.setOnClickListener { showGuestProfileDialog() }
        binding.btnPlay.setOnClickListener { navigator.openGameplay(unlockedLevel) }
        binding.btnLevelSelect.setOnClickListener { navigator.openLevelSelect() }
        binding.btnThemes.setOnClickListener { navigator.openThemeList() }
        binding.btnLeaderboard.setOnClickListener { navigator.openLeaderboard() }
        binding.btnSettings.setOnClickListener { navigator.openSettings() }
    }

    private fun showGuestProfileDialog() {
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.dialog_guest_title)
            .setMessage(R.string.dialog_guest_message)
            .setPositiveButton(R.string.dialog_guest_later, null)
            .show()
    }

    private fun startTileIdleAnimation() {
        val tileViews = listOf(
            binding.tileSlot1,
            binding.tileSlot2,
            binding.tileSlot3,
            binding.tileSlot4,
            binding.tileSlotHammer
        )
        tileViews.forEachIndexed { index, tileView ->
            val animator = ObjectAnimator.ofFloat(tileView, View.TRANSLATION_Y, -4f, 4f).apply {
                duration = 1400L
                startDelay = index * 140L
                repeatMode = ValueAnimator.REVERSE
                repeatCount = ValueAnimator.INFINITE
                interpolator = AccelerateDecelerateInterpolator()
                start()
            }
            tileAnimators.add(animator)
        }
    }

    override fun onDestroyView() {
        tileAnimators.forEach { it.cancel() }
        tileAnimators.clear()
        super.onDestroyView()
        _binding = null
    }
}
