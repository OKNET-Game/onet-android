package app.project.lofa.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.launch
import app.project.lofa.R
import app.project.lofa.data.AvatarStore
import app.project.lofa.data.LocalUserData
import app.project.lofa.data.NicknameValidationResult
import app.project.lofa.data.NicknameValidator
import app.project.lofa.data.UserPreferencesRepository
import app.project.lofa.data.repository.UserRepository
import app.project.lofa.databinding.FragmentSettingsBinding
import app.project.lofa.theme.ThemeManager
import java.text.NumberFormat
import java.util.Locale

import androidx.fragment.app.viewModels
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import app.project.lofa.data.network.AuthState

/**
 * Layar S12 (Profile & Settings — 3 kolom: Profile, Account, Settings)
 * dan modal overlay S13 (Change Nickname) sesuai desain Figma.
 */
class SettingsFragment : Fragment() {

    private var _binding: FragmentSettingsBinding? = null
    private val binding get() = _binding!!

    private lateinit var repository: UserPreferencesRepository
    private lateinit var userRepository: UserRepository
    private val authViewModel: AuthViewModel by viewModels {
        AuthViewModel.factory(requireActivity().application)
    }

    private var currentSoundOn = true
    private var currentMusicOn = true
    private var currentVibrationOn = true
    private var isSwitchingAccount = false
    private var isPostLoginMandatory = false
    private var selectedCustomAvatarUri: String? = null
    private var pendingLinkingState: AuthState.AccountLinkingRequired? = null

    private val imagePickerLauncher = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri == null) return@registerForActivityResult
        val sizeBytes = runCatching {
            requireContext().contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length } ?: 0L
        }.getOrDefault(0L)

        val maxSizeBytes = 1024L * 1024L // 1 MB
        if (sizeBytes > maxSizeBytes) {
            showOknetToast("Image size exceeds 1 MB limit! (${sizeBytes / 1024} KB)")
            return@registerForActivityResult
        }

        selectedCustomAvatarUri = uri.toString()
        selectedAvatarKey = AvatarStore.KEY_CUSTOM
        renderAvatarSelection()
        showOknetToast("Custom avatar selected (${sizeBytes / 1024} KB)")
    }

    private val backCallback = object : OnBackPressedCallback(true) {
        override fun handleOnBackPressed() {
            val b = _binding
            when {
                b?.overlayPostLogin?.isVisible == true -> {
                    if (!isPostLoginMandatory) {
                        hideKeyboard(b.etPostLoginNickname)
                        b.overlayPostLogin.isVisible = false
                    }
                }
                b?.overlayEditNickname?.isVisible == true -> hideEditNicknameModal()
                b?.overlayConfirmSignOut?.isVisible == true -> b.overlayConfirmSignOut.isVisible = false
                b?.overlayDeleteAccountStep1?.isVisible == true -> b.overlayDeleteAccountStep1.isVisible = false
                b?.overlayDeleteAccountStep2?.isVisible == true -> {
                    hideKeyboard(b.etDeleteConfirm)
                    b.overlayDeleteAccountStep2.isVisible = false
                }
                else -> {
                    isEnabled = false
                    requireActivity().onBackPressedDispatcher.onBackPressed()
                }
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
        userRepository = UserRepository(repository)
        requireActivity().onBackPressedDispatcher.addCallback(viewLifecycleOwner, backCallback)

        binding.btnSignIn.enablePrimaryPressShift()
        binding.btnLogout.enablePrimaryPressShift()
        binding.btnDeleteAccount.enablePrimaryPressShift()
        binding.btnLinkingMerge.enablePrimaryPressShift()
        binding.btnNicknameSave.enablePrimaryPressShift()
        binding.btnPostLoginSave.enablePrimaryPressShift()

        bindVersionInfo()
        bindUserState((activity as? AppNavigator)?.currentUserData)
        setupListeners()
        setupPostLoginModalListeners()

        // Pastikan data selalu sinkron dengan DataStore & AuthState
        viewLifecycleOwner.lifecycleScope.launch {
            repository.userDataFlow.collect { latest ->
                if (_binding != null) {
                    bindUserState(latest)
                    (activity as? AppNavigator)?.onUserDataUpdated(latest)
                }
            }
        }

        viewLifecycleOwner.lifecycleScope.launch {
            authViewModel.authState.collect { state ->
                if (_binding == null) return@collect
                when (state) {
                    AuthState.Idle -> {
                        binding.btnSignIn.isEnabled = true
                        binding.btnLogout.isEnabled = true
                        binding.btnSwitchAccount.isEnabled = true
                    }
                    AuthState.Loading -> {
                        binding.btnSignIn.isEnabled = false
                        binding.btnLogout.isEnabled = false
                        binding.btnSwitchAccount.isEnabled = false
                        showOknetToast("Processing Google authentication...")
                    }
                    is AuthState.AccountLinkingRequired -> {
                        binding.btnSignIn.isEnabled = true
                        binding.btnLogout.isEnabled = true
                        binding.btnSwitchAccount.isEnabled = true
                        pendingLinkingState = state
                        showAccountLinkingModal(state)
                    }
                    is AuthState.Success -> {
                        authViewModel.consumeAuthState()
                        binding.btnSignIn.isEnabled = true
                        binding.btnLogout.isEnabled = true
                        binding.btnSwitchAccount.isEnabled = true
                        runCatching { repository.loadOrInitialize() }.onSuccess { updated ->
                            bindUserState(updated)
                            (activity as? AppNavigator)?.onUserDataUpdated(updated)
                            if (isSwitchingAccount) {
                                isSwitchingAccount = false
                                showOknetToast("Successfully switched Google account!")
                            } else if (state.isNewUser) {
                                showOknetToast(state.message)
                                showPostLoginModal("", mandatory = true)
                            } else {
                                showOknetToast("Welcome back, ${state.user.nickname}!")
                            }
                        }
                    }
                    is AuthState.Error -> {
                        binding.btnSignIn.isEnabled = true
                        binding.btnLogout.isEnabled = true
                        binding.btnSwitchAccount.isEnabled = true
                        isSwitchingAccount = false
                        showOknetToast(state.message)
                        authViewModel.consumeAuthState()
                    }
                }
            }
        }
    }

    private var oknetToastJob: Job? = null
    private fun showOknetToast(message: String) {
        val b = _binding ?: return
        b.tvOknetToast.text = message
        b.tvOknetToast.alpha = 0f
        b.tvOknetToast.isVisible = true
        b.tvOknetToast.animate().alpha(1f).setDuration(200L).start()

        oknetToastJob?.cancel()
        oknetToastJob = viewLifecycleOwner.lifecycleScope.launch {
            delay(2600L)
            b.tvOknetToast.animate().alpha(0f).setDuration(200L).withEndAction {
                b.tvOknetToast.isVisible = false
            }.start()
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
        val isGuest = user?.isGuest ?: true

        binding.tvProfileNickname.text = nickname
        val avatarShown = AvatarStore.bind(binding.ivProfileAvatar, user?.avatarKey)
        binding.ivProfileAvatar.isVisible = avatarShown
        binding.tvAvatarText.isVisible = !avatarShown
        binding.tvCumulativeScore.text = NumberFormat.getIntegerInstance(Locale.US).format(score)
        binding.tvUnlockedLevel.text = getString(
            R.string.s12_highest_level_value,
            unlockedLevel,
            UserPreferencesRepository.MAX_LEVEL
        )
        binding.tvLocalId.text = if (localId.isNotBlank()) "ID: $localId" else ""
        binding.tvLocalId.tag = localId
        binding.tvActiveTheme.text = getString(R.string.s12_active_theme_line, themeName)

        if (!isGuest) {
            binding.tvAccountBadge.text = "✓ Synced"
            binding.tvAccountBadge.setTextColor(
                ContextCompat.getColor(requireContext(), R.color.ok_success)
            )
            binding.tvAccountName.text = user?.email.orEmpty().ifBlank { user?.nickname.orEmpty().ifBlank { "Google User" } }
            binding.btnSignIn.isVisible = false
            binding.btnLogout.isVisible = true
            binding.btnSwitchAccount.isVisible = true
            binding.btnDeleteAccount.isVisible = true
        } else {
            binding.tvAccountBadge.text = getString(R.string.badge_guest)
            binding.tvAccountBadge.setTextColor(
                ContextCompat.getColor(requireContext(), R.color.ok_on_surface)
            )
            binding.tvAccountName.text = getString(R.string.badge_guest)
            binding.btnSignIn.isVisible = true
            binding.btnSignIn.text = "Login with Google"
            binding.btnLogout.isVisible = false
            binding.btnSwitchAccount.isVisible = false
            binding.btnDeleteAccount.isVisible = false
        }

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
                showOknetToast("ID copied to clipboard")
            }
        }

        binding.btnEditNickname.setOnClickListener {
            val currentNick = (activity as? AppNavigator)?.currentUserData?.nickname ?: "Player"
            showPostLoginModal(currentNick, title = "Edit Profile")
        }

        binding.btnSignIn.setOnClickListener {
            authViewModel.signInWithGoogle(requireContext())
        }

        binding.btnLogout.setOnClickListener {
            binding.overlayConfirmSignOut.isVisible = true
        }

        binding.btnSignOutCancel.setOnClickListener {
            binding.overlayConfirmSignOut.isVisible = false
        }
        binding.overlayConfirmSignOut.setOnClickListener {
            binding.overlayConfirmSignOut.isVisible = false
        }
        binding.btnSignOutConfirm.setOnClickListener {
            binding.overlayConfirmSignOut.isVisible = false
            authViewModel.logout()
        }

        binding.btnDeleteAccount.setOnClickListener {
            binding.overlayDeleteAccountStep1.isVisible = true
        }
        binding.btnDeleteStep1Cancel.setOnClickListener {
            binding.overlayDeleteAccountStep1.isVisible = false
        }
        binding.overlayDeleteAccountStep1.setOnClickListener {
            binding.overlayDeleteAccountStep1.isVisible = false
        }
        binding.btnDeleteStep1Continue.setOnClickListener {
            binding.overlayDeleteAccountStep1.isVisible = false
            binding.etDeleteConfirm.setText("")
            updateDeleteStep2Button("")
            binding.overlayDeleteAccountStep2.isVisible = true
            binding.etDeleteConfirm.requestFocus()
            showKeyboard(binding.etDeleteConfirm)
        }
        binding.etDeleteConfirm.doAfterTextChanged { text ->
            updateDeleteStep2Button(text?.toString().orEmpty())
        }
        binding.btnDeleteStep2Cancel.setOnClickListener {
            hideKeyboard(binding.etDeleteConfirm)
            binding.overlayDeleteAccountStep2.isVisible = false
        }
        binding.overlayDeleteAccountStep2.setOnClickListener {
            hideKeyboard(binding.etDeleteConfirm)
            binding.overlayDeleteAccountStep2.isVisible = false
        }
        binding.btnDeleteStep2Confirm.setOnClickListener {
            performAccountDeletion()
        }

        binding.btnLinkingStartFresh.setOnClickListener {
            val state = pendingLinkingState ?: return@setOnClickListener
            pendingLinkingState = null
            binding.overlayAccountLinking.isVisible = false
            authViewModel.resolveAccountLinking(state.user, state.isNewUser, merge = false)
        }
        binding.btnLinkingMerge.setOnClickListener {
            val state = pendingLinkingState ?: return@setOnClickListener
            pendingLinkingState = null
            binding.overlayAccountLinking.isVisible = false
            authViewModel.resolveAccountLinking(state.user, state.isNewUser, merge = true)
        }

        binding.btnSwitchAccount.setOnClickListener {
            authViewModel.signInWithGoogle(requireContext())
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

    private fun showAccountLinkingModal(state: AuthState.AccountLinkingRequired) {
        val numberFormat = NumberFormat.getIntegerInstance(Locale.US)
        binding.tvLinkingScore.text = numberFormat.format(state.localScore)
        binding.tvLinkingThemes.text = if (state.localThemesCount == 1) {
            "1 theme"
        } else {
            "${state.localThemesCount} themes"
        }
        binding.tvLinkingLevel.text = "${state.localUnlockedLevel} / ${UserPreferencesRepository.MAX_LEVEL}"
        binding.overlayAccountLinking.isVisible = true
    }

    private fun updateDeleteStep2Button(input: String) {
        val matched = input.trim() == "DELETE"
        binding.btnDeleteStep2Confirm.isEnabled = matched
        binding.btnDeleteStep2Confirm.isClickable = matched
        binding.btnDeleteStep2Confirm.alpha = if (matched) 1f else 0.4f
    }

    private fun performAccountDeletion() {
        binding.btnDeleteStep2Confirm.isEnabled = false
        viewLifecycleOwner.lifecycleScope.launch {
            userRepository.deleteAccount().onSuccess {
                val refreshed = repository.loadOrInitialize()
                (activity as? AppNavigator)?.onUserDataUpdated(refreshed)
                if (_binding != null) {
                    hideKeyboard(binding.etDeleteConfirm)
                    binding.overlayDeleteAccountStep2.isVisible = false
                    bindUserState(refreshed)
                    showOknetToast("Account deleted successfully")
                }
            }.onFailure { err ->
                if (_binding != null) {
                    updateDeleteStep2Button(binding.etDeleteConfirm.text?.toString().orEmpty())
                    showOknetToast(err.localizedMessage ?: "Failed to delete account")
                }
            }
        }
    }

    // ---- Post-Login Modal (Nickname [Wajib] & Avatar [Opsional]) -------------------------

    private var selectedAvatarKey: String = AvatarStore.DEFAULT_KEYS[0]

    private fun renderAvatarSelection() {
        val b = _binding ?: return
        val avatarViews = listOf(
            b.avatarOpt1,
            b.avatarOpt2,
            b.avatarOpt3,
            b.avatarOpt4
        )
        avatarViews.forEachIndexed { index, view ->
            view.setBackgroundResource(
                if (selectedAvatarKey == AvatarStore.DEFAULT_KEYS[index]) {
                    R.drawable.bg_level_card_active
                } else {
                    R.drawable.bg_avatar_circle
                }
            )
        }

        val pendingUri = selectedCustomAvatarUri?.let(Uri::parse)
        val customFile = AvatarStore.customFile(requireContext())
        when {
            pendingUri != null -> {
                b.ivCustomAvatarPreview.setImageURI(pendingUri)
                b.ivCustomAvatarPreview.isVisible = true
                b.tvCustomAvatarPlus.isVisible = false
            }
            customFile.exists() -> {
                val bmp = BitmapFactory.decodeFile(customFile.absolutePath)
                if (bmp != null) {
                    b.ivCustomAvatarPreview.setImageBitmap(bmp)
                    b.ivCustomAvatarPreview.isVisible = true
                    b.tvCustomAvatarPlus.isVisible = false
                } else {
                    b.ivCustomAvatarPreview.isVisible = false
                    b.tvCustomAvatarPlus.isVisible = true
                }
            }
            else -> {
                b.ivCustomAvatarPreview.isVisible = false
                b.tvCustomAvatarPlus.isVisible = true
            }
        }
        b.avatarOptCustom.setBackgroundResource(
            if (selectedAvatarKey == AvatarStore.KEY_CUSTOM) {
                R.drawable.bg_level_card_active
            } else {
                R.drawable.bg_avatar_circle
            }
        )
    }

    private fun setupPostLoginModalListeners() {
        binding.btnClosePostLogin.setOnClickListener {
            if (!isPostLoginMandatory) {
                hideKeyboard(binding.etPostLoginNickname)
                binding.overlayPostLogin.isVisible = false
            }
        }
        binding.etPostLoginNickname.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                hideKeyboard(binding.etPostLoginNickname)
                true
            } else {
                false
            }
        }
        binding.avatarOptCustom.setOnClickListener {
            imagePickerLauncher.launch("image/*")
        }

        val avatarViews = listOf(
            binding.avatarOpt1,
            binding.avatarOpt2,
            binding.avatarOpt3,
            binding.avatarOpt4
        )
        avatarViews.forEachIndexed { index, view ->
            view.setOnClickListener {
                selectedAvatarKey = AvatarStore.DEFAULT_KEYS[index]
                selectedCustomAvatarUri = null
                renderAvatarSelection()
            }
        }

        binding.etPostLoginNickname.doAfterTextChanged { text ->
            updatePostLoginValidationUi(text?.toString().orEmpty())
        }

        binding.btnPostLoginSave.setOnClickListener {
            savePostLoginProfile()
        }
    }

    private fun showPostLoginModal(
        initialNickname: String,
        title: String = "Complete Your Profile",
        mandatory: Boolean = false
    ) {
        isPostLoginMandatory = mandatory
        binding.btnClosePostLogin.isVisible = !mandatory
        val currentKey = (activity as? AppNavigator)?.currentUserData?.avatarKey.orEmpty()
        selectedCustomAvatarUri = null
        selectedAvatarKey = if (currentKey == AvatarStore.KEY_CUSTOM && AvatarStore.hasCustom(requireContext())) {
            AvatarStore.KEY_CUSTOM
        } else {
            currentKey.takeIf { it in AvatarStore.DEFAULT_KEYS } ?: AvatarStore.DEFAULT_KEYS[0]
        }
        renderAvatarSelection()

        binding.tvPostLoginTitle.text = title
        binding.etPostLoginNickname.setText(initialNickname)
        binding.etPostLoginNickname.setSelection(initialNickname.length.coerceAtMost(16))
        updatePostLoginValidationUi(initialNickname)
        binding.overlayPostLogin.isVisible = true
        binding.etPostLoginNickname.requestFocus()
        showKeyboard(binding.etPostLoginNickname)
    }

    private fun updatePostLoginValidationUi(raw: String): NicknameValidationResult {
        val result = NicknameValidator.validate(raw)
        val count = raw.length.coerceAtMost(NicknameValidator.MAX_LENGTH)
        binding.tvPostLoginNicknameCounter.text = getString(
            R.string.s13_counter_format,
            count,
            NicknameValidator.MAX_LENGTH
        )

        val isValid = result is NicknameValidationResult.Valid
        binding.containerPostLoginNickname.setBackgroundResource(
            if (isValid) R.drawable.bg_s13_input_normal else R.drawable.bg_s13_input_error
        )
        binding.tvPostLoginNicknameHelper.text = when (result) {
            is NicknameValidationResult.Valid -> "Hanya huruf, angka, dan spasi (3-16 karakter)"
            NicknameValidationResult.Empty -> getString(R.string.s13_error_empty)
            NicknameValidationResult.TooShort -> getString(R.string.s13_error_too_short)
            NicknameValidationResult.TooLong -> getString(R.string.s13_error_too_long)
            NicknameValidationResult.InvalidCharacters -> getString(R.string.s13_error_invalid_chars)
        }
        binding.tvPostLoginNicknameHelper.setTextColor(
            ContextCompat.getColor(
                requireContext(),
                if (isValid) R.color.ok_on_surface_muted else R.color.ok_danger
            )
        )
        binding.btnPostLoginSave.isEnabled = isValid
        binding.btnPostLoginSave.isClickable = isValid
        binding.btnPostLoginSave.setTextColor(
            ContextCompat.getColor(
                requireContext(),
                if (isValid) R.color.ok_on_primary else R.color.ok_on_surface_muted
            )
        )
        return result
    }

    private fun savePostLoginProfile() {
        val raw = binding.etPostLoginNickname.text?.toString().orEmpty()
        val validation = updatePostLoginValidationUi(raw)
        if (validation !is NicknameValidationResult.Valid) return

        val avatarUri = selectedCustomAvatarUri?.let { Uri.parse(it) }
        binding.btnPostLoginSave.isEnabled = false
        viewLifecycleOwner.lifecycleScope.launch {
            userRepository.updateProfile(
                nickname = validation.normalized,
                avatarUri = avatarUri,
                context = requireContext().applicationContext,
                avatarKey = selectedAvatarKey
            ).onSuccess { updated ->
                selectedCustomAvatarUri = null
                isPostLoginMandatory = false
                (activity as? AppNavigator)?.onUserDataUpdated(updated)
                if (_binding != null) {
                    bindUserState(updated)
                    hideKeyboard(binding.etPostLoginNickname)
                    binding.overlayPostLogin.isVisible = false
                    showOknetToast("Profile updated successfully: ${updated.nickname}")
                }
            }.onFailure {
                if (_binding != null) {
                    binding.btnPostLoginSave.isEnabled = true
                    showOknetToast("Failed to save profile: ${it.localizedMessage ?: "Error"}")
                }
            }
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
                userRepository.updateProfile(
                    nickname = validation.normalized,
                    avatarUri = null,
                    context = requireContext().applicationContext
                ).getOrThrow()
            }.onSuccess { updated ->
                (activity as? AppNavigator)?.onUserDataUpdated(updated)
                if (_binding != null) {
                    bindUserState(updated)
                    hideEditNicknameModal()
                }
                if (isAdded) {
                    showOknetToast(getString(R.string.s13_saved_toast, updated.nickname))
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
                    showOknetToast(getString(R.string.s12_reset_done))
                }
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
