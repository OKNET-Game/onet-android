package lat.pam.oknet.ui

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.launch
import lat.pam.oknet.R
import lat.pam.oknet.data.LocalLeaderboardBuilder
import lat.pam.oknet.data.LocalUserData
import lat.pam.oknet.data.UserPreferencesRepository
import lat.pam.oknet.databinding.FragmentLeaderboardBinding
import lat.pam.oknet.databinding.ItemLeaderboardEntryBinding
import lat.pam.oknet.engine.LevelCatalog
import java.text.NumberFormat
import java.util.Locale

/**
 * Layar S11 (Leaderboard) sesuai desain Figma:
 * - Header + tab segmented Local | Global
 * - 2 kolom: panel daftar/empty/CTA di kiri + kartu ringkasan ranking di kanan
 */
class LeaderboardFragment : Fragment() {

    private var _binding: FragmentLeaderboardBinding? = null
    private val binding get() = _binding!!

    private lateinit var repository: UserPreferencesRepository
    private var showingGlobal = false
    private var lastUserData: LocalUserData? = null

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentLeaderboardBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        repository = UserPreferencesRepository(requireContext().applicationContext)

        binding.btnEmptyPlay.enablePrimaryPressShift()
        binding.btnGlobalSignIn.enablePrimaryPressShift()

        setupListeners()
        lastUserData = (activity as? AppNavigator)?.currentUserData
        selectTab(global = false, animate = false)
        bindUserState(lastUserData)

        // Pastikan skor terbaru langsung dimuat dari DataStore
        viewLifecycleOwner.lifecycleScope.launch {
            runCatching { repository.loadOrInitialize() }.onSuccess { latest ->
                if (_binding != null) {
                    lastUserData = latest
                    bindUserState(latest)
                    (activity as? AppNavigator)?.onUserDataUpdated(latest)
                }
            }
        }
    }

    fun refreshUserData() {
        if (_binding != null) {
            lastUserData = (activity as? AppNavigator)?.currentUserData
            bindUserState(lastUserData)
        }
    }

    private fun setupListeners() {
        binding.btnBack.setOnClickListener {
            (activity as? AppNavigator)?.navigateBack()
        }
        binding.tabLocal.setOnClickListener {
            if (showingGlobal) selectTab(global = false, animate = true)
        }
        binding.tabGlobal.setOnClickListener {
            if (!showingGlobal) selectTab(global = true, animate = true)
        }
        binding.btnEmptyPlay.setOnClickListener {
            (activity as? AppNavigator)?.openLevelSelect()
        }
        binding.btnGlobalSignIn.setOnClickListener {
            MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.dialog_guest_title)
                .setMessage(R.string.dialog_guest_message)
                .setPositiveButton(R.string.dialog_guest_later, null)
                .show()
        }
    }

    private fun selectTab(global: Boolean, animate: Boolean) {
        showingGlobal = global
        val activeColor = ContextCompat.getColor(requireContext(), R.color.ok_on_surface)
        val inactiveColor = ContextCompat.getColor(requireContext(), R.color.ok_on_surface_muted)

        binding.tabLocal.setBackgroundResource(if (!global) R.drawable.bg_tab_active else 0)
        binding.tabLocal.setTextColor(if (!global) activeColor else inactiveColor)
        binding.tabGlobal.setBackgroundResource(if (global) R.drawable.bg_tab_active else 0)
        binding.tabGlobal.setTextColor(if (global) activeColor else inactiveColor)

        updateSummaryCard(lastUserData)

        val incoming = if (global) binding.panelGlobal else binding.panelLocal
        val outgoing = if (global) binding.panelLocal else binding.panelGlobal

        if (!animate) {
            outgoing.isVisible = false
            incoming.isVisible = true
            incoming.alpha = 1f
            return
        }

        outgoing.animate().cancel()
        incoming.animate().cancel()
        outgoing.isVisible = false
        incoming.alpha = 0f
        incoming.isVisible = true
        incoming.animate()
            .alpha(1f)
            .setDuration(TAB_FADE_MS)
            .start()
    }

    private fun updateSummaryCard(userData: LocalUserData?) {
        val state = LocalLeaderboardBuilder.build(userData)
        val numberFormat = NumberFormat.getIntegerInstance(Locale.US)

        binding.tvSummaryLabel.setText(
            if (showingGlobal) R.string.s11_global_ranking_label else R.string.s11_local_ranking_label
        )
        binding.tvSummaryRank.text = when {
            showingGlobal -> getString(R.string.s11_rank_empty)
            state.isEmpty -> getString(R.string.s11_rank_empty)
            else -> "#1"
        }
        binding.tvSummaryNickname.text = state.nickname
        binding.tvSummaryBadge.setText(
            if (state.isGuest) R.string.badge_guest else R.string.badge_logged_in
        )
        binding.tvSummaryScore.text = numberFormat.format(state.totalScore)
    }

    private fun bindUserState(userData: LocalUserData?) {
        val state = LocalLeaderboardBuilder.build(userData)
        val numberFormat = NumberFormat.getIntegerInstance(Locale.US)

        updateSummaryCard(userData)

        binding.tvUserRankInline.text = "#1"
        binding.tvUserNickname.text = state.nickname
        binding.tvUserTotalScore.text = numberFormat.format(state.totalScore)

        binding.localEmptyState.isVisible = state.isEmpty
        binding.localListContainer.isVisible = !state.isEmpty
        binding.tvLocalSectionTitle.isVisible = state.entries.isNotEmpty()

        val container = binding.listLocalEntries
        container.removeAllViews()
        val inflater = LayoutInflater.from(requireContext())

        state.entries.forEach { entry ->
            val row = ItemLeaderboardEntryBinding.inflate(inflater, container, false)
            val levelInfo = LevelCatalog.getLevel(entry.level)
            row.tvRank.text = "#${entry.rank}"
            row.tvRank.setTextColor(
                ContextCompat.getColor(
                    requireContext(),
                    when (entry.rank) {
                        1 -> R.color.ok_primary
                        2 -> R.color.ok_on_surface
                        3 -> R.color.warning
                        else -> R.color.ok_on_surface_muted
                    }
                )
            )
            row.tvEntryTitle.text = getString(
                R.string.s11_level_best_sub,
                entry.level,
                getString(levelInfo.shortNameRes)
            )
            row.tvEntryScore.text = numberFormat.format(entry.score)
            row.tvTopBadge.isVisible = entry.isTopScore
            container.addView(row.root)
        }

        binding.tvGlobalCtaText.isVisible = state.isGuest
        binding.btnGlobalSignIn.isVisible = state.isGuest
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    companion object {
        private const val TAB_FADE_MS = 180L
    }
}
