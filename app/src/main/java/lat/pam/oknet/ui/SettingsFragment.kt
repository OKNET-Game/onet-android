package lat.pam.oknet.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.InputMethodManager
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.launch
import lat.pam.oknet.R
import lat.pam.oknet.data.LocalUserData
import lat.pam.oknet.data.NicknameValidationResult
import lat.pam.oknet.data.NicknameValidator
import lat.pam.oknet.data.UserPreferencesRepository
import lat.pam.oknet.databinding.FragmentSettingsBinding
import lat.pam.oknet.theme.ThemeManager
import java.text.NumberFormat
import java.util.Locale

/**
 * Layar S12 (Profile & Settings — 3 kolom: Profile, Account, Settings)
 * dan modal overlay S13 (Change Nickname) sesuai desain Figma.
 */
class SettingsFragment : Fragment() {

    private var _binding: FragmentSettingsBinding? = null
    private val binding get() = _binding!!

    private lateinit var repository: UserPreferencesRepository
    private var currentSoundOn = true
    private var currentMusicOn = true
    private var currentVibrationOn = true

    private val backCallback = object : OnBackPressedCallback(true) {
        override fun handleOnBackPressed() {
            if (_binding?.overlayEditNickname?.isVisible == true) {
                hideEditNicknameModal()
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
        _binding = FragmentSettingsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        repository = UserPreferencesRepository(requireContext().applicationContext)
        requireActivity().onBackPressedDispatcher.addCallback(viewLifecycleOwner, backCallback)

        binding.btnSignIn.enablePrimaryPressShift()
        binding.btnNicknameSave.enablePrimaryPressShift()

        bindVersionInfo()
        bindUserState((activity as? AppNavigator)?.currentUserData)
        setupListeners()

        // Pastikan data selalu sinkron dengan DataStore
        viewLifecycleOwner.lifecycleScope.launch {
            runCatching { repository.loadOrInitialize() }.onSuccess { latest ->
                if (_binding != null) {
                    bindUserState(latest)
                    (activity as? AppNavigator)?.onUserDataUpdated(latest)
                }
            }
        }
    }

    fun refreshUserData() {
        if (_binding != null) {
            bindUserState((activity as? AppNavigator)?.currentUserData)
        }
    }

    private fun bindVersionInfo() {
        val pkg = requireContext().packageManager
        val pkgName = requireContext().packageName
        val versionName = runCatching {
            pkg.getPackageInfo(pkgName, 0).versionName ?: "1.0.0"
        }.getOrDefault("1.0.0")
        binding.tvAppVersion.text = getString(R.string.s12_app_version_line, versionName)
    }

    private fun bindUserState(user: LocalUserData?) {
        val nickname = user?.nickname ?: getString(R.string.default_guest_nickname)
        val localId = user?.localId.orEmpty()
        val score = user?.cumulativeScore ?: 0
        val unlockedLevel = user?.unlockedLevel ?: 1
        val themeName = (activity as? AppNavigator)?.currentTheme?.name
            ?: user?.activeThemeName
            ?: getString(R.string.default_theme_name)

        binding.tvProfileNickname.text = nickname
        binding.tvCumulativeScore.text = NumberFormat.getIntegerInstance(Locale.US).format(score)
        binding.tvUnlockedLevel.text = getString(
            R.string.s12_highest_level_value,
            unlockedLevel,
            UserPreferencesRepository.MAX_LEVEL
        )
        binding.tvLocalId.text = if (localId.isNotBlank()) "ID: $localId" else ""
        binding.tvLocalId.tag = localId
        binding.tvActiveTheme.text = getString(R.string.s12_active_theme_line, themeName)

        currentSoundOn = user?.soundEnabled ?: true
        currentMusicOn = user?.musicEnabled ?: true
        currentVibrationOn = user?.vibrationEnabled ?: true
        renderToggleButtons()
    }

    private fun renderToggleButtons() {
        binding.btnToggleSound.setBackgroundResource(
            if (currentSoundOn) R.drawable.bg_secondary_button else R.drawable.bg_toggle_off
        )
        binding.ivSoundIcon.setImageResource(
            if (currentSoundOn) R.drawable.ic_sound else R.drawable.ic_sound_off
        )
        binding.ivSoundIcon.alpha = if (currentSoundOn) 1f else 0.55f

        binding.btnToggleMusic.setBackgroundResource(
            if (currentMusicOn) R.drawable.bg_secondary_button else R.drawable.bg_toggle_off
        )
        binding.ivMusicIcon.setImageResource(
            if (currentMusicOn) R.drawable.ic_music else R.drawable.ic_music_off
        )
        binding.ivMusicIcon.alpha = if (currentMusicOn) 1f else 0.55f

        binding.btnToggleVibration.setBackgroundResource(
            if (currentVibrationOn) R.drawable.bg_secondary_button else R.drawable.bg_toggle_off
        )
        binding.ivVibrationIcon.setImageResource(
            if (currentVibrationOn) R.drawable.ic_vibration else R.drawable.ic_vibration_off
        )
        binding.ivVibrationIcon.alpha = if (currentVibrationOn) 1f else 0.55f
    }

    private fun setupListeners() {
        binding.btnBack.setOnClickListener {
            (activity as? AppNavigator)?.navigateBack()
        }

        binding.tvLocalId.setOnClickListener {
            val id = binding.tvLocalId.tag as? String ?: return@setOnClickListener
            if (id.isNotBlank()) {
                val cm = requireContext().getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("OKnet Player ID", id))
                Toast.makeText(requireContext(), R.string.s12_id_copied, Toast.LENGTH_SHORT).show()
            }
        }

        binding.btnEditNickname.setOnClickListener {
            showEditNicknameModal()
        }

        binding.btnSignIn.setOnClickListener {
            MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.dialog_guest_title)
                .setMessage(R.string.dialog_guest_message)
                .setPositiveButton(R.string.dialog_guest_later, null)
                .show()
        }

        binding.tvActiveTheme.setOnClickListener {
            (activity as? AppNavigator)?.openThemeList()
        }

        binding.btnToggleSound.setOnClickListener {
            currentSoundOn = !currentSoundOn
            renderToggleButtons()
            persistToggle { repository.setSoundEnabled(currentSoundOn) }
        }

        binding.btnToggleMusic.setOnClickListener {
            currentMusicOn = !currentMusicOn
            renderToggleButtons()
            persistToggle { repository.setMusicEnabled(currentMusicOn) }
        }

        binding.btnToggleVibration.setOnClickListener {
            currentVibrationOn = !currentVibrationOn
            renderToggleButtons()
            persistToggle { repository.setVibrationEnabled(currentVibrationOn) }
        }

        binding.btnResetData.setOnClickListener {
            showResetStep1Dialog()
        }

        // S13 Modal Listeners
        binding.btnNicknameCancel.setOnClickListener { hideEditNicknameModal() }
        binding.overlayEditNickname.setOnClickListener { hideEditNicknameModal() }
        binding.etNickname.doAfterTextChanged { text ->
            updateNicknameValidationUi(text?.toString().orEmpty())
        }
        binding.btnNicknameSave.setOnClickListener {
            saveNickname()
        }
    }

    private fun persistToggle(action: suspend () -> Unit) {
        viewLifecycleOwner.lifecycleScope.launch {
            runCatching {
                action()
                repository.loadOrInitialize()
            }.onSuccess { updated ->
                (activity as? AppNavigator)?.onUserDataUpdated(updated)
            }
        }
    }

    // ---- S13: Change Nickname Modal -------------------------------------------------------

    private fun showEditNicknameModal() {
        val currentNickname = (activity as? AppNavigator)?.currentUserData?.nickname
            ?: getString(R.string.default_guest_nickname)
        binding.etNickname.setText(currentNickname)
        binding.etNickname.setSelection(currentNickname.length)
        updateNicknameValidationUi(currentNickname)
        binding.overlayEditNickname.isVisible = true
        binding.etNickname.requestFocus()
        showKeyboard(binding.etNickname)
    }

    private fun hideEditNicknameModal() {
        hideKeyboard(binding.etNickname)
        binding.overlayEditNickname.isVisible = false
    }

    private fun updateNicknameValidationUi(raw: String): NicknameValidationResult {
        val result = NicknameValidator.validate(raw)
        val count = raw.length.coerceAtMost(NicknameValidator.MAX_LENGTH)
        binding.tvNicknameCounter.text = getString(
            R.string.s13_counter_format,
            count,
            NicknameValidator.MAX_LENGTH
        )

        val isValid = result is NicknameValidationResult.Valid
        binding.inputNicknameContainer.setBackgroundResource(
            if (isValid) R.drawable.bg_s13_input_normal else R.drawable.bg_s13_input_error
        )
        binding.tvNicknameHelper.text = when (result) {
            is NicknameValidationResult.Valid -> getString(R.string.s13_subtitle)
            NicknameValidationResult.Empty -> getString(R.string.s13_error_empty)
            NicknameValidationResult.TooShort -> getString(R.string.s13_error_too_short)
            NicknameValidationResult.TooLong -> getString(R.string.s13_error_too_long)
            NicknameValidationResult.InvalidCharacters -> getString(R.string.s13_error_invalid_chars)
        }
        binding.tvNicknameHelper.setTextColor(
            ContextCompat.getColor(
                requireContext(),
                if (isValid) R.color.ok_on_surface_muted else R.color.ok_danger
            )
        )
        binding.btnNicknameSave.isEnabled = isValid
        binding.btnNicknameSave.isClickable = isValid
        binding.btnNicknameSave.setTextColor(
            ContextCompat.getColor(
                requireContext(),
                if (isValid) R.color.ok_on_primary else R.color.ok_on_surface_muted
            )
        )
        return result
    }

    private fun saveNickname() {
        val raw = binding.etNickname.text?.toString().orEmpty()
        val validation = updateNicknameValidationUi(raw)
        if (validation !is NicknameValidationResult.Valid) return

        binding.btnNicknameSave.isEnabled = false
        viewLifecycleOwner.lifecycleScope.launch {
            runCatching {
                repository.setNickname(validation.normalized)
            }.onSuccess { updated ->
                (activity as? AppNavigator)?.onUserDataUpdated(updated)
                if (_binding != null) {
                    bindUserState(updated)
                    hideEditNicknameModal()
                }
                if (isAdded) {
                    Toast.makeText(
                        requireContext(),
                        getString(R.string.s13_saved_toast, updated.nickname),
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }.onFailure {
                if (_binding != null) {
                    updateNicknameValidationUi(raw)
                }
            }
        }
    }

    private fun showKeyboard(view: View) {
        val imm = requireContext().getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        view.post { imm.showSoftInput(view, InputMethodManager.SHOW_IMPLICIT) }
    }

    private fun hideKeyboard(view: View) {
        val imm = requireContext().getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        imm.hideSoftInputFromWindow(view.windowToken, 0)
    }

    // ---- S12: Double-Confirm Reset Data ---------------------------------------------------

    private fun showResetStep1Dialog() {
        val dialog = MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.s12_reset_step1_title)
            .setMessage(R.string.s12_reset_step1_body)
            .setNegativeButton(R.string.action_cancel, null)
            .setPositiveButton(R.string.s12_reset_step1_confirm) { _, _ ->
                showResetStep2Dialog()
            }
            .create()

        dialog.setOnShowListener {
            dialog.getButton(android.content.DialogInterface.BUTTON_POSITIVE)
                ?.setTextColor(ContextCompat.getColor(requireContext(), R.color.ok_danger))
        }
        dialog.show()
    }

    private fun showResetStep2Dialog() {
        val dialog = MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.s12_reset_step2_title)
            .setMessage(R.string.s12_reset_step2_body)
            .setNegativeButton(R.string.action_cancel, null)
            .setPositiveButton(R.string.s12_reset_step2_confirm) { _, _ ->
                performPermanentReset()
            }
            .create()

        dialog.setOnShowListener {
            dialog.getButton(android.content.DialogInterface.BUTTON_POSITIVE)
                ?.setTextColor(ContextCompat.getColor(requireContext(), R.color.ok_danger))
        }
        dialog.show()
    }

    private fun performPermanentReset() {
        viewLifecycleOwner.lifecycleScope.launch {
            runCatching {
                val resetData = repository.resetAllData()
                val resetTheme = ThemeManager.loadActiveTheme(
                    themeId = resetData.activeThemeId,
                    themeName = resetData.activeThemeName
                )
                resetData to resetTheme
            }.onSuccess { (resetData, resetTheme) ->
                (activity as? AppNavigator)?.onUserDataUpdated(resetData, resetTheme)
                if (_binding != null) {
                    bindUserState(resetData)
                }
                if (isAdded) {
                    Toast.makeText(requireContext(), R.string.s12_reset_done, Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
