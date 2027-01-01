package app.project.lofa.ui

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.PopupMenu
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.launch
import app.project.lofa.R
import app.project.lofa.data.UserPreferencesRepository
import app.project.lofa.databinding.FragmentThemeListBinding
import app.project.lofa.databinding.ItemThemeManageCardBinding
import app.project.lofa.theme.CustomTheme
import app.project.lofa.theme.CustomThemeRepository
import app.project.lofa.theme.CustomThemeRules
import app.project.lofa.theme.ThemeManager

/**
 * Layar S7 (Theme List) sesuai desain Figma:
 * - Section Default (read-only) dengan kartu berbingkai teal saat aktif
 * - Section Custom: grid 3 kolom landscape, empty state dashed box, caption di bawah
 * - Kartu tema: thumbnail 2x2, counter gambar, badge Active/Incomplete, tombol overflow ⋮
 * - Tombol + bulat emas di kanan bawah & toast pill di kiri bawah
 */
class ThemeListFragment : Fragment() {

    private var _binding: FragmentThemeListBinding? = null
    private val binding get() = _binding!!

    private lateinit var prefsRepository: UserPreferencesRepository
    private lateinit var customThemeRepository: CustomThemeRepository

    private var themes: List<CustomTheme> = emptyList()
    private val hideToast = Runnable { _binding?.tvS7Toast?.isVisible = false }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentThemeListBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        prefsRepository = UserPreferencesRepository(requireContext().applicationContext)
        customThemeRepository = CustomThemeRepository(requireContext().applicationContext)

        binding.btnCreateTheme.enablePrimaryPressShift()
        binding.thumbDefault.kinds = listOf(0, 1, 2, 3)

        setupListeners()
        reloadThemesAndRender()
    }

    fun refreshUserData() {
        if (_binding != null) {
            themes = customThemeRepository.loadThemes()
            renderAll()
        }
    }

    private fun setupListeners() {
        binding.btnBack.setOnClickListener {
            (activity as? AppNavigator)?.navigateBack()
        }
        binding.btnCreateTheme.setOnClickListener { openEditor(null) }
        binding.customEmptyState.setOnClickListener { openEditor(null) }
        binding.cardDefaultTheme.setOnClickListener {
            if (currentActiveThemeId() != CustomThemeRules.DEFAULT_THEME_ID) {
                activateTheme(CustomThemeRules.DEFAULT_THEME_ID, CustomThemeRules.DEFAULT_THEME_NAME)
            }
        }
        binding.btnDefaultMenu.setOnClickListener { anchor ->
            val isDefaultActive = currentActiveThemeId() == CustomThemeRules.DEFAULT_THEME_ID
            PopupMenu(requireContext(), anchor).apply {
                menu.add(0, MENU_USE, 0, getString(R.string.s7_action_use)).isEnabled = !isDefaultActive
                setOnMenuItemClickListener { item ->
                    if (item.itemId == MENU_USE) {
                        activateTheme(CustomThemeRules.DEFAULT_THEME_ID, CustomThemeRules.DEFAULT_THEME_NAME)
                        true
                    } else false
                }
                show()
            }
        }
    }

    private fun reloadThemesAndRender() {
        themes = customThemeRepository.loadThemes()
        val activeId = currentActiveThemeId()
        if (activeId != CustomThemeRules.DEFAULT_THEME_ID && themes.none { it.id == activeId && it.isValid }) {
            activateTheme(
                themeId = CustomThemeRules.DEFAULT_THEME_ID,
                themeName = CustomThemeRules.DEFAULT_THEME_NAME,
                showToast = false
            )
        } else {
            renderAll()
        }
    }

    private fun currentActiveThemeId(): String {
        return (activity as? AppNavigator)?.currentUserData?.activeThemeId
            ?.ifBlank { CustomThemeRules.DEFAULT_THEME_ID }
            ?: CustomThemeRules.DEFAULT_THEME_ID
    }

    private fun renderAll() {
        val activeId = currentActiveThemeId()
        val isDefaultActive = activeId == CustomThemeRules.DEFAULT_THEME_ID

        binding.cardDefaultTheme.setBackgroundResource(
            if (isDefaultActive) R.drawable.bg_theme_s7_card_active else R.drawable.bg_theme_s7_card
        )
        binding.tvDefaultBadge.isVisible = isDefaultActive

        val container = binding.listCustomThemes
        container.removeAllViews()

        binding.customEmptyState.isVisible = themes.isEmpty()
        container.isVisible = themes.isNotEmpty()

        val inflater = LayoutInflater.from(requireContext())
        val gapPx = (10 * resources.displayMetrics.density).toInt()

        val rows = themes.chunked(GRID_COLUMNS)
        rows.forEachIndexed { rowIndex, rowItems ->
            val rowLayout = LinearLayout(requireContext()).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    if (rowIndex > 0) topMargin = gapPx
                }
            }

            for (col in 0 until GRID_COLUMNS) {
                val theme = rowItems.getOrNull(col)
                val lp = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    if (col < GRID_COLUMNS - 1) marginEnd = gapPx
                }

                if (theme == null) {
                    rowLayout.addView(View(requireContext()), lp)
                    continue
                }

                val card = ItemThemeManageCardBinding.inflate(inflater, rowLayout, false)
                card.root.layoutParams = lp
                bindCustomCard(card, theme, theme.id == activeId)
                rowLayout.addView(card.root)
            }

            container.addView(rowLayout)
        }
    }

    private fun bindCustomCard(card: ItemThemeManageCardBinding, theme: CustomTheme, isActive: Boolean) {
        val isValid = theme.isValid
        card.thumbTheme.kinds = theme.previewKinds
        card.thumbTheme.setImageFiles(customThemeRepository.getImageFiles(theme))
        card.tvThemeName.text = theme.name
        card.tvImageCount.text = getString(
            R.string.s7_image_count,
            theme.imageCount,
            CustomThemeRules.MAX_IMAGES
        )

        when {
            !isValid -> {
                card.root.setBackgroundResource(R.drawable.bg_theme_s7_card_invalid)
                card.tvImageCount.setTextColor(ContextCompat.getColor(requireContext(), R.color.ok_danger))
                card.tvBadgeStatus.isVisible = true
                card.tvBadgeStatus.text = getString(R.string.s7_badge_incomplete)
                card.tvBadgeStatus.setBackgroundResource(R.drawable.bg_badge_invalid)
                card.tvBadgeStatus.setTextColor(ContextCompat.getColor(requireContext(), R.color.ok_danger))
            }
            isActive -> {
                card.root.setBackgroundResource(R.drawable.bg_theme_s7_card_active)
                card.tvImageCount.setTextColor(ContextCompat.getColor(requireContext(), R.color.ok_on_surface_muted))
                card.tvBadgeStatus.isVisible = true
                card.tvBadgeStatus.text = getString(R.string.s7_badge_active)
                card.tvBadgeStatus.setBackgroundResource(R.drawable.bg_badge_active)
                card.tvBadgeStatus.setTextColor(ContextCompat.getColor(requireContext(), R.color.ok_success))
            }
            else -> {
                card.root.setBackgroundResource(R.drawable.bg_theme_s7_card)
                card.tvImageCount.setTextColor(ContextCompat.getColor(requireContext(), R.color.ok_on_surface_muted))
                card.tvBadgeStatus.isVisible = false
            }
        }

        card.root.setOnClickListener {
            if (!isValid) {
                showToastPill(getString(R.string.s7_toast_invalid_cannot_use))
            } else if (!isActive) {
                activateTheme(theme.id, theme.name)
            }
        }

        card.btnMenu.setOnClickListener { anchor ->
            showThemeMenu(anchor, theme, isActive)
        }
    }

    private fun showThemeMenu(anchor: View, theme: CustomTheme, isActive: Boolean) {
        PopupMenu(requireContext(), anchor).apply {
            menu.add(0, MENU_USE, 0, getString(R.string.s7_action_use)).isEnabled = !isActive && theme.isValid
            menu.add(0, MENU_EDIT, 1, getString(R.string.s7_action_edit))
            menu.add(0, MENU_DUPLICATE, 2, getString(R.string.s7_action_duplicate))
            menu.add(0, MENU_DELETE, 3, getString(R.string.s7_action_delete))

            setOnMenuItemClickListener { item ->
                when (item.itemId) {
                    MENU_USE -> {
                        if (CustomThemeRules.canActivate(theme)) {
                            activateTheme(theme.id, theme.name)
                        } else {
                            showToastPill(getString(R.string.s7_toast_invalid_cannot_use))
                        }
                        true
                    }
                    MENU_EDIT -> {
                        openEditor(theme)
                        true
                    }
                    MENU_DUPLICATE -> {
                        val copy = customThemeRepository.duplicateTheme(theme)
                        themes = customThemeRepository.loadThemes()
                        renderAll()
                        showToastPill(getString(R.string.s7_toast_duplicated, copy.name))
                        true
                    }
                    MENU_DELETE -> {
                        confirmDeleteTheme(theme, isActive)
                        true
                    }
                    else -> false
                }
            }
            show()
        }
    }

    private fun confirmDeleteTheme(theme: CustomTheme, isActive: Boolean) {
        val body = if (isActive) {
            getString(R.string.s7_delete_active_body, theme.name)
        } else {
            getString(R.string.s7_delete_body, theme.name)
        }
        val dialog = MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.s7_delete_title)
            .setMessage(body)
            .setNegativeButton(R.string.action_cancel, null)
            .setPositiveButton(R.string.s7_action_delete) { _, _ ->
                val result = CustomThemeRules.delete(
                    themes = themes,
                    targetId = theme.id,
                    activeThemeId = currentActiveThemeId(),
                )
                themes = customThemeRepository.deleteTheme(theme.id)
                if (result.fellBackToDefault) {
                    activateTheme(
                        themeId = CustomThemeRules.DEFAULT_THEME_ID,
                        themeName = CustomThemeRules.DEFAULT_THEME_NAME,
                        showToast = false,
                    )
                    showToastPill(getString(R.string.s7_toast_deleted_fallback))
                } else {
                    renderAll()
                    showToastPill(getString(R.string.s7_toast_deleted, theme.name))
                }
            }
            .create()

        dialog.setOnShowListener {
            dialog.getButton(android.content.DialogInterface.BUTTON_POSITIVE)
                ?.setTextColor(ContextCompat.getColor(requireContext(), R.color.ok_danger))
        }
        dialog.show()
    }

    private fun activateTheme(themeId: String, themeName: String, showToast: Boolean = true) {
        val appContext = requireContext().applicationContext
        viewLifecycleOwner.lifecycleScope.launch {
            runCatching {
                val updated = prefsRepository.setActiveTheme(themeId, themeName)
                val activeTheme = ThemeManager.loadActiveTheme(appContext, themeId, themeName)
                updated to activeTheme
            }.onSuccess { (updated, activeTheme) ->
                (activity as? AppNavigator)?.onUserDataUpdated(updated, activeTheme)
                if (_binding != null) {
                    renderAll()
                    if (showToast) {
                        showToastPill(getString(R.string.s7_toast_activated, themeName))
                    }
                }
            }
        }
    }

    private fun showToastPill(message: String) {
        val b = _binding ?: return
        b.tvS7Toast.text = message
        b.tvS7Toast.isVisible = true
        b.root.removeCallbacks(hideToast)
        b.root.postDelayed(hideToast, TOAST_MS)
    }

    private fun openEditor(target: CustomTheme?) {
        (activity as? AppNavigator)?.openThemeEditor(target?.id)
    }

    override fun onDestroyView() {
        _binding?.root?.removeCallbacks(hideToast)
        super.onDestroyView()
        _binding = null
    }

    companion object {
        private const val GRID_COLUMNS = 3
        private const val TOAST_MS = 2600L
        private const val MENU_USE = 1
        private const val MENU_EDIT = 2
        private const val MENU_DUPLICATE = 3
        private const val MENU_DELETE = 4
    }
}
