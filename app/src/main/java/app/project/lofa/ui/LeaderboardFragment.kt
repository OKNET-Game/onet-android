package app.project.lofa.ui

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import app.project.lofa.R
import app.project.lofa.data.LocalLeaderboardBuilder
import app.project.lofa.data.LocalUserData
import app.project.lofa.data.UserPreferencesRepository
import app.project.lofa.data.network.GlobalLeaderboardResponse
import app.project.lofa.data.repository.LeaderboardRepository
import app.project.lofa.databinding.FragmentLeaderboardBinding
import app.project.lofa.databinding.ItemLeaderboardEntryBinding
import app.project.lofa.engine.LevelCatalog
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
    private lateinit var leaderboardRepository: LeaderboardRepository
    private val authViewModel: AuthViewModel by viewModels {
        AuthViewModel.factory(requireActivity().application)
    }
    private var loginSheetHelper: LoginSheetHelper? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        repository = UserPreferencesRepository(requireContext().applicationContext)
        leaderboardRepository = LeaderboardRepository(repository)
        loginSheetHelper = LoginSheetHelper(
            fragment = this,
            authViewModel = authViewModel,
            prefsRepository = repository,
            onAuthCompleted = { updated ->
                lastUserData = updated
                (activity as? AppNavigator)?.onUserDataUpdated(updated)
                bindUserState(updated)
                if (showingGlobal) {
                    cachedGlobalResponse = null
                    renderGlobalPanelState()
                }
            }
        )
    }
    private var showingGlobal = false
    private var lastUserData: LocalUserData? = null
    private var cachedGlobalResponse: GlobalLeaderboardResponse? = null
    private var isLoadingGlobal = false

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

        binding.btnEmptyPlay.enablePrimaryPressShift()
        binding.btnGlobalSignIn.enablePrimaryPressShift()
        binding.btnGlobalRetry.enablePrimaryPressShift()

        setupListeners()
        lastUserData = (activity as? AppNavigator)?.currentUserData
        selectTab(global = false, animate = false)
        bindUserState(lastUserData)

        // Pastikan skor dan nickname terbaru selalu sinkron dengan DataStore
        viewLifecycleOwner.lifecycleScope.launch {
            repository.userDataFlow.distinctUntilChanged().collect { latest ->
                if (_binding != null) {
                    if (lastUserData?.nickname != latest.nickname) {
                        cachedGlobalResponse = null
                    }
                    lastUserData = latest
                    bindUserState(latest)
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
            loginSheetHelper?.showLoginSheet()
        }
        binding.btnGlobalRetry.setOnClickListener {
            loadGlobalLeaderboard(force = true)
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
        if (global) {
            renderGlobalPanelState()
        }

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
        val globalMyRank = cachedGlobalResponse?.myRank

        binding.tvSummaryLabel.setText(
            if (showingGlobal) R.string.s11_global_ranking_label else R.string.s11_local_ranking_label
        )
        binding.tvSummaryRank.text = when {
            showingGlobal && state.isGuest -> getString(R.string.s11_rank_empty)
            showingGlobal && globalMyRank != null && globalMyRank.rank > 0 -> "#${globalMyRank.rank}"
            showingGlobal -> getString(R.string.s11_rank_empty)
            state.isEmpty -> getString(R.string.s11_rank_empty)
            else -> "#1"
        }
        binding.tvSummaryNickname.text = state.nickname
        binding.tvSummaryBadge.setText(
            if (state.isGuest) R.string.badge_guest else R.string.badge_logged_in
        )
        binding.tvSummaryBadge.setTextColor(
            ContextCompat.getColor(
                requireContext(),
                if (state.isGuest) R.color.ok_on_surface else R.color.ok_success
            )
        )
        val summaryScore = if (showingGlobal && !state.isGuest && globalMyRank != null) {
            globalMyRank.totalScore
        } else {
            state.totalScore
        }
        binding.tvSummaryScore.text = numberFormat.format(summaryScore)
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

        if (userData?.isGuest != false) {
            cachedGlobalResponse = null
        }
        if (showingGlobal) {
            renderGlobalPanelState()
        }
    }

    private fun renderGlobalPanelState() {
        val isGuest = lastUserData?.isGuest ?: true
        if (isGuest) {
            binding.globalGuestCta.isVisible = true
            binding.globalLoading.isVisible = false
            binding.globalErrorState.isVisible = false
            binding.globalListContainer.isVisible = false
            return
        }

        binding.globalGuestCta.isVisible = false
        val cached = cachedGlobalResponse
        if (cached != null) {
            renderGlobalLeaderboard(cached)
        } else {
            loadGlobalLeaderboard(force = false)
        }
    }

    private fun loadGlobalLeaderboard(force: Boolean) {
        if (isLoadingGlobal) return
        if (!force && cachedGlobalResponse != null) {
            renderGlobalLeaderboard(cachedGlobalResponse!!)
            return
        }

        isLoadingGlobal = true
        binding.globalGuestCta.isVisible = false
        binding.globalLoading.isVisible = true
        binding.globalErrorState.isVisible = false
        binding.globalListContainer.isVisible = false

        viewLifecycleOwner.lifecycleScope.launch {
            val result = leaderboardRepository.getGlobalLeaderboard()
            isLoadingGlobal = false
            if (_binding == null) return@launch

            result.onSuccess { response ->
                cachedGlobalResponse = response
                renderGlobalLeaderboard(response)
                updateSummaryCard(lastUserData)
            }.onFailure { err ->
                binding.globalLoading.isVisible = false
                binding.globalListContainer.isVisible = false
                binding.globalErrorState.isVisible = true
                binding.tvGlobalError.text = err.localizedMessage ?: "Gagal memuat leaderboard global"
            }
        }
    }

    private fun renderGlobalLeaderboard(response: GlobalLeaderboardResponse) {
        val numberFormat = NumberFormat.getIntegerInstance(Locale.US)
        val currentUserId = lastUserData?.userId.orEmpty()

        binding.globalGuestCta.isVisible = false
        binding.globalLoading.isVisible = false
        binding.globalErrorState.isVisible = false
        binding.globalListContainer.isVisible = true

        val myRank = response.myRank
        if (!response.isInTop100 && myRank != null) {
            binding.cardGlobalMyRank.isVisible = true
            binding.tvGlobalMyRank.text = if (myRank.rank > 0) "#${numberFormat.format(myRank.rank)}" else "-"
            binding.tvGlobalMyNickname.text = myRank.nickname
            binding.tvGlobalMyScore.text = numberFormat.format(myRank.totalScore)
        } else {
            binding.cardGlobalMyRank.isVisible = false
        }

        val entries = response.leaderboard
        binding.tvGlobalEmpty.isVisible = entries.isEmpty()

        val container = binding.listGlobalEntries
        container.removeAllViews()
        val inflater = LayoutInflater.from(requireContext())

        entries.forEach { entry ->
            val row = ItemLeaderboardEntryBinding.inflate(inflater, container, false)
            val isMe = currentUserId.isNotBlank() && entry.userId == currentUserId
            if (isMe) {
                row.root.setBackgroundResource(R.drawable.bg_leaderboard_user_row)
            }
            row.tvRank.text = "#${numberFormat.format(entry.rank)}"
            row.tvRank.setTextColor(
                ContextCompat.getColor(
                    requireContext(),
                    if (isMe) R.color.ok_accent else R.color.ok_on_surface_muted
                )
            )
            row.tvEntryTitle.text = entry.nickname
            row.tvEntryScore.text = numberFormat.format(entry.totalScore)
            row.tvTopBadge.isVisible = false
            container.addView(row.root)
        }
    }

    override fun onDestroyView() {
        loginSheetHelper?.dismissAll()
        super.onDestroyView()
        _binding = null
    }

    companion object {
        private const val TAB_FADE_MS = 180L
    }
}
