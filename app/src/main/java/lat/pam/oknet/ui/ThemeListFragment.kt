package lat.pam.oknet.ui

import android.content.Context
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.InputMethodManager
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.widget.SeekBar
import androidx.activity.OnBackPressedCallback
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.launch
import lat.pam.oknet.R
import lat.pam.oknet.data.UserPreferencesRepository
import lat.pam.oknet.databinding.FragmentThemeListBinding
import lat.pam.oknet.databinding.ItemThemeManageCardBinding
import lat.pam.oknet.theme.CustomTheme
import lat.pam.oknet.theme.CustomThemeRepository
import lat.pam.oknet.theme.CustomThemeRules
import lat.pam.oknet.theme.ThemeManager

/**
 * Layar S7 (Theme List) sesuai desain Figma:
 * - Section Default (read-only) dengan kartu berbingkai teal saat aktif
 * - Section Custom: grid 3 kolom landscape, empty state dashed box, caption di bawah
 * - Kartu tema: thumbnail 2x2, counter gambar, badge Aktif/Tidak Valid, tombol overflow ⋮
 * - Tombol + bulat emas di kanan bawah & toast pill di kiri bawah
 */
class ThemeListFragment : Fragment() {

    private var _binding: FragmentThemeListBinding? = null
    private val binding get() = _binding!!

    private lateinit var prefsRepository: UserPreferencesRepository
    private lateinit var customThemeRepository: CustomThemeRepository

    private var themes: List<CustomTheme> = emptyList()
    private var editingTheme: CustomTheme? = null
    private val hideToast = Runnable { _binding?.tvS7Toast?.isVisible = false }

    private val backCallback = object : OnBackPressedCallback(true) {
        override fun handleOnBackPressed() {
            if (_binding?.overlayThemeEditor?.isVisible == true) {
                hideEditorModal()
            } else {
                isEnabled = false
                requireActivity().onBackPressedDispatcher.onBackPressed()
            }
        }
    }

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
        requireActivity().onBackPressedDispatcher.addCallback(viewLifecycleOwner, backCallback)

        binding.btnEditorSave.enablePrimaryPressShift()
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

        // Editor modal
        binding.btnEditorCancel.setOnClickListener { hideEditorModal() }
        binding.overlayThemeEditor.setOnClickListener { hideEditorModal() }
        binding.etThemeName.doAfterTextChanged { updateEditorValidation() }
        binding.seekImageCount.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                updateEditorCountUi(progress)
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) = Unit
            override fun onStopTrackingTouch(seekBar: SeekBar?) = Unit
        })
        binding.btnEditorSave.setOnClickListener { saveEditorTheme() }
    }

    private fun reloadThemesAndRender() {
        themes = customThemeRepository.loadThemes()
        val activeId = currentActiveThemeId()
        if (activeId != CustomThemeRules.DEFAULT_THEME_ID && themes.none { it.id == activeId }) {
            activateTheme(CustomThemeRules.DEFAULT_THEME_ID, CustomThemeRules.DEFAULT_THEME_NAME, showToast = false)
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

        // Render 3-column rows matching Figma landscape layout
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
                card.tvBadgeStatus.text = getString(R.string.s7_badge_invalid)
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
        viewLifecycleOwner.lifecycleScope.launch {
            runCatching {
                val updated = prefsRepository.setActiveTheme(themeId, themeName)
                val activeTheme = ThemeManager.loadActiveTheme(themeId, themeName)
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

    // ---- Modal Buat / Edit Tema -----------------------------------------------------------

    private fun openEditor(target: CustomTheme?) {
        editingTheme = target
        binding.tvEditorTitle.setText(
            if (target == null) R.string.s7_editor_create_title else R.string.s7_editor_edit_title
        )
        val initialName = target?.name.orEmpty()
        val initialCount = target?.imageCount ?: 12
        binding.etThemeName.setText(initialName)
        binding.etThemeName.setSelection(initialName.length)
        binding.seekImageCount.progress = initialCount
        updateEditorCountUi(initialCount)
        updateEditorValidation()
        binding.overlayThemeEditor.isVisible = true
        binding.etThemeName.requestFocus()
        showKeyboard(binding.etThemeName)
    }

    private fun hideEditorModal() {
        hideKeyboard(binding.etThemeName)
        binding.overlayThemeEditor.isVisible = false
        editingTheme = null
    }

    private fun updateEditorCountUi(count: Int) {
        val valid = count >= CustomThemeRules.MIN_VALID_IMAGES
        binding.tvEditorCount.text = getString(
            R.string.s7_editor_count_label,
            count,
            CustomThemeRules.MAX_IMAGES
        )
        binding.tvEditorValidityBadge.text = getString(
            if (valid) R.string.s7_badge_active else R.string.s7_badge_invalid
        )
        binding.tvEditorValidityBadge.setBackgroundResource(
            if (valid) R.drawable.bg_badge_active else R.drawable.bg_badge_invalid
        )
        binding.tvEditorValidityBadge.setTextColor(
            ContextCompat.getColor(
                requireContext(),
                if (valid) R.color.ok_success else R.color.ok_danger
            )
        )
        binding.tvEditorCountHint.setText(
            if (valid) R.string.s7_editor_valid_hint else R.string.s7_editor_invalid_hint
        )
        binding.tvEditorCountHint.setTextColor(
            ContextCompat.getColor(
                requireContext(),
                if (valid) R.color.ok_on_surface_muted else R.color.ok_danger
            )
        )
    }

    private fun updateEditorValidation(): Boolean {
        val validName = CustomThemeRules.isValidName(binding.etThemeName.text?.toString().orEmpty())
        binding.editorNameContainer.setBackgroundResource(
            if (validName) R.drawable.bg_s13_input_normal else R.drawable.bg_s13_input_error
        )
        binding.tvEditorNameError.isVisible = !validName
        binding.btnEditorSave.isEnabled = validName
        binding.btnEditorSave.isClickable = validName
        binding.btnEditorSave.setTextColor(
            ContextCompat.getColor(
                requireContext(),
                if (validName) R.color.ok_on_primary else R.color.ok_on_surface_muted
            )
        )
        return validName
    }

    private fun saveEditorTheme() {
        if (!updateEditorValidation()) return
        val name = CustomThemeRules.normalizeName(binding.etThemeName.text?.toString().orEmpty())
        val count = CustomThemeRules.clampImageCount(binding.seekImageCount.progress)

        val currentEditing = editingTheme
        if (currentEditing == null) {
            customThemeRepository.createTheme(name, count)
        } else {
            val updated = currentEditing.copy(name = name, imageCount = count)
            customThemeRepository.upsertTheme(updated)
            if (updated.id == currentActiveThemeId() && !updated.isValid) {
                activateTheme(
                    themeId = CustomThemeRules.DEFAULT_THEME_ID,
                    themeName = CustomThemeRules.DEFAULT_THEME_NAME,
                    showToast = false,
                )
                showToastPill(getString(R.string.s7_toast_invalid_cannot_use))
            } else if (updated.id == currentActiveThemeId()) {
                activateTheme(updated.id, updated.name, showToast = false)
            }
        }

        themes = customThemeRepository.loadThemes()
        hideEditorModal()
        renderAll()
    }

    private fun showKeyboard(view: View) {
        val imm = requireContext().getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        view.post { imm.showSoftInput(view, InputMethodManager.SHOW_IMPLICIT) }
    }

    private fun hideKeyboard(view: View) {
        val imm = requireContext().getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        imm.hideSoftInputFromWindow(view.windowToken, 0)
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
