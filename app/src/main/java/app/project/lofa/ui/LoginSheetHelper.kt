package app.project.lofa.ui

import android.app.Dialog
import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.net.Uri
import android.view.LayoutInflater
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import app.project.lofa.R
import app.project.lofa.data.AvatarStore
import app.project.lofa.data.LocalUserData
import app.project.lofa.data.NicknameValidationResult
import app.project.lofa.data.NicknameValidator
import app.project.lofa.data.UserPreferencesRepository
import app.project.lofa.data.network.AuthState
import app.project.lofa.data.repository.UserRepository
import app.project.lofa.databinding.DialogAccountLinkingBinding
import app.project.lofa.databinding.DialogLoginSheetBinding
import app.project.lofa.databinding.DialogPostLoginProfileBinding
import kotlinx.coroutines.launch
import java.text.NumberFormat
import java.util.Locale

/**
 * Mengelola S15 Login Sheet dan S16 Account Linking secara reusable dari Home & Leaderboard.
 */
class LoginSheetHelper(
    private val fragment: Fragment,
    private val authViewModel: AuthViewModel,
    private val prefsRepository: UserPreferencesRepository,
    private val onAuthCompleted: (LocalUserData) -> Unit
) {

    private var loginDialog: Dialog? = null
    private var loginBinding: DialogLoginSheetBinding? = null
    private var linkingDialog: Dialog? = null
    private var profileDialog: Dialog? = null
    private var profileBinding: DialogPostLoginProfileBinding? = null
    private var selectedAvatarUri: Uri? = null
    private var selectedAvatarKey: String = AvatarStore.DEFAULT_KEYS[0]
    private var observedLifecycle: Any? = null

    private val userRepository = UserRepository(prefsRepository)

    private val avatarPicker = fragment.registerForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri == null) return@registerForActivityResult
        val ctx = fragment.requireContext()
        val sizeBytes = runCatching {
            ctx.contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length } ?: 0L
        }.getOrDefault(0L)
        if (sizeBytes > 1024L * 1024L) {
            profileBinding?.tvPostLoginNicknameHelper?.text = "Ukuran gambar melebihi batas 1 MB"
            profileBinding?.tvPostLoginNicknameHelper?.setTextColor(
                ContextCompat.getColor(ctx, R.color.ok_danger)
            )
            return@registerForActivityResult
        }
        selectedAvatarUri = uri
        selectedAvatarKey = AvatarStore.KEY_CUSTOM
        profileBinding?.let { renderAvatarSelection(it) }
    }

    private fun renderAvatarSelection(binding: DialogPostLoginProfileBinding) {
        val avatarViews = listOf(
            binding.avatarOpt1,
            binding.avatarOpt2,
            binding.avatarOpt3,
            binding.avatarOpt4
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

        val pendingUri = selectedAvatarUri
        val customFile = AvatarStore.customFile(fragment.requireContext())
        when {
            pendingUri != null -> {
                binding.ivCustomAvatarPreview.setImageURI(pendingUri)
                binding.ivCustomAvatarPreview.isVisible = true
                binding.tvCustomAvatarPlus.isVisible = false
            }
            customFile.exists() -> {
                val bmp = BitmapFactory.decodeFile(customFile.absolutePath)
                if (bmp != null) {
                    binding.ivCustomAvatarPreview.setImageBitmap(bmp)
                    binding.ivCustomAvatarPreview.isVisible = true
                    binding.tvCustomAvatarPlus.isVisible = false
                } else {
                    binding.ivCustomAvatarPreview.isVisible = false
                    binding.tvCustomAvatarPlus.isVisible = true
                }
            }
            else -> {
                binding.ivCustomAvatarPreview.isVisible = false
                binding.tvCustomAvatarPlus.isVisible = true
            }
        }
        binding.avatarOptCustom.setBackgroundResource(
            if (selectedAvatarKey == AvatarStore.KEY_CUSTOM) {
                R.drawable.bg_level_card_active
            } else {
                R.drawable.bg_avatar_circle
            }
        )
    }

    fun showLoginSheet() {
        ensureObserving()
        if (loginDialog?.isShowing == true) return

        val context = fragment.requireContext()
        val binding = DialogLoginSheetBinding.inflate(LayoutInflater.from(context))
        loginBinding = binding

        val dialog = Dialog(context, android.R.style.Theme_Translucent_NoTitleBar_Fullscreen).apply {
            setContentView(binding.root)
            window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            window?.setLayout(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            setCancelable(true)
            setOnDismissListener {
                loginDialog = null
                loginBinding = null
            }
        }

        binding.btnSheetSignIn.enablePrimaryPressShift()
        ViewCompat.setOnApplyWindowInsetsListener(binding.loginSheetScrim) { v, insets ->
            val navBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(navBars.left, 0, navBars.right, navBars.bottom)
            insets
        }
        binding.loginSheetScrim.setOnClickListener { dialog.dismiss() }
        binding.btnSheetNotNow.setOnClickListener { dialog.dismiss() }
        binding.btnSheetSignIn.setOnClickListener {
            binding.tvSheetError.isVisible = false
            authViewModel.signInWithGoogle(context)
        }

        loginDialog = dialog
        dialog.show()
    }

    private fun showAccountLinkingDialog(state: AuthState.AccountLinkingRequired) {
        if (linkingDialog?.isShowing == true) return
        loginDialog?.dismiss()

        val context = fragment.requireContext()
        val binding = DialogAccountLinkingBinding.inflate(LayoutInflater.from(context))
        val numberFormat = NumberFormat.getIntegerInstance(Locale.US)

        binding.tvLinkingScore.text = numberFormat.format(state.localScore)
        binding.tvLinkingThemes.text = if (state.localThemesCount == 1) {
            "1 theme"
        } else {
            "${state.localThemesCount} themes"
        }
        binding.tvLinkingLevel.text = "${state.localUnlockedLevel} / ${UserPreferencesRepository.MAX_LEVEL}"

        val dialog = Dialog(context, android.R.style.Theme_Translucent_NoTitleBar_Fullscreen).apply {
            setContentView(binding.root)
            window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            window?.setLayout(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            setCancelable(false)
            setOnDismissListener { linkingDialog = null }
        }

        binding.btnLinkingMerge.enablePrimaryPressShift()
        binding.btnLinkingStartFresh.setOnClickListener {
            dialog.dismiss()
            authViewModel.resolveAccountLinking(state.user, state.isNewUser, merge = false)
        }
        binding.btnLinkingMerge.setOnClickListener {
            dialog.dismiss()
            authViewModel.resolveAccountLinking(state.user, state.isNewUser, merge = true)
        }

        linkingDialog = dialog
        dialog.show()
    }

    private fun ensureObserving() {
        val owner = fragment.viewLifecycleOwner
        if (observedLifecycle === owner) return
        observedLifecycle = owner

        owner.lifecycleScope.launch {
            authViewModel.authState.collect { state ->
                if (!fragment.isAdded) return@collect
                when (state) {
                    AuthState.Idle -> {
                        loginBinding?.btnSheetSignIn?.isEnabled = true
                        loginBinding?.btnSheetSignIn?.text = "Sign in with Google"
                    }
                    AuthState.Loading -> {
                        loginBinding?.btnSheetSignIn?.isEnabled = false
                        loginBinding?.btnSheetSignIn?.text = "Signing in..."
                        loginBinding?.tvSheetError?.isVisible = false
                    }
                    is AuthState.AccountLinkingRequired -> {
                        loginBinding?.btnSheetSignIn?.isEnabled = true
                        loginBinding?.btnSheetSignIn?.text = "Sign in with Google"
                        showAccountLinkingDialog(state)
                    }
                    is AuthState.Success -> {
                        authViewModel.consumeAuthState()
                        loginDialog?.dismiss()
                        linkingDialog?.dismiss()
                        runCatching { prefsRepository.loadOrInitialize() }.onSuccess { updated ->
                            onAuthCompleted(updated)
                            if (state.isNewUser) {
                                showPostLoginProfileDialog("", updated.avatarKey, mandatory = true)
                            }
                        }
                    }
                    is AuthState.Error -> {
                        loginBinding?.btnSheetSignIn?.isEnabled = true
                        loginBinding?.btnSheetSignIn?.text = "Sign in with Google"
                        loginBinding?.tvSheetError?.isVisible = true
                        loginBinding?.tvSheetError?.text = state.message
                        authViewModel.consumeAuthState()
                    }
                }
            }
        }
    }

    private fun showPostLoginProfileDialog(
        initialNickname: String,
        currentAvatarKey: String = "",
        mandatory: Boolean = true
    ) {
        if (profileDialog?.isShowing == true) return

        val context = fragment.requireContext()
        val binding = DialogPostLoginProfileBinding.inflate(LayoutInflater.from(context))
        profileBinding = binding
        selectedAvatarUri = null
        selectedAvatarKey = if (currentAvatarKey == AvatarStore.KEY_CUSTOM && AvatarStore.hasCustom(context)) {
            AvatarStore.KEY_CUSTOM
        } else {
            currentAvatarKey.takeIf { it in AvatarStore.DEFAULT_KEYS } ?: AvatarStore.DEFAULT_KEYS[0]
        }
        renderAvatarSelection(binding)

        binding.etPostLoginNickname.setText(initialNickname)
        binding.etPostLoginNickname.setSelection(initialNickname.length.coerceAtMost(16))

        fun validateInput(raw: String): Boolean {
            val res = NicknameValidator.validate(raw)
            val count = raw.length.coerceAtMost(NicknameValidator.MAX_LENGTH)
            binding.tvPostLoginNicknameCounter.text = context.getString(
                R.string.s13_counter_format,
                count,
                NicknameValidator.MAX_LENGTH
            )
            val valid = res is NicknameValidationResult.Valid
            binding.containerPostLoginNickname.setBackgroundResource(
                if (valid) R.drawable.bg_s13_input_normal else R.drawable.bg_s13_input_error
            )
            binding.tvPostLoginNicknameHelper.text = when (res) {
                is NicknameValidationResult.Valid -> "Hanya huruf, angka, dan spasi (3-16 karakter)"
                NicknameValidationResult.Empty -> context.getString(R.string.s13_error_empty)
                NicknameValidationResult.TooShort -> context.getString(R.string.s13_error_too_short)
                NicknameValidationResult.TooLong -> context.getString(R.string.s13_error_too_long)
                NicknameValidationResult.InvalidCharacters -> context.getString(R.string.s13_error_invalid_chars)
            }
            binding.tvPostLoginNicknameHelper.setTextColor(
                ContextCompat.getColor(
                    context,
                    if (valid) R.color.ok_on_surface_muted else R.color.ok_danger
                )
            )
            binding.btnPostLoginSave.isEnabled = valid
            binding.btnPostLoginSave.isClickable = valid
            binding.btnPostLoginSave.setTextColor(
                ContextCompat.getColor(
                    context,
                    if (valid) R.color.ok_on_primary else R.color.ok_on_surface_muted
                )
            )
            return valid
        }

        validateInput(initialNickname)
        binding.etPostLoginNickname.doAfterTextChanged { text ->
            validateInput(text?.toString().orEmpty())
        }

        val avatarViews = listOf(
            binding.avatarOpt1,
            binding.avatarOpt2,
            binding.avatarOpt3,
            binding.avatarOpt4
        )
        avatarViews.forEachIndexed { index, view ->
            view.setOnClickListener {
                selectedAvatarUri = null
                selectedAvatarKey = AvatarStore.DEFAULT_KEYS[index]
                renderAvatarSelection(binding)
            }
        }

        binding.etPostLoginNickname.setOnEditorActionListener { v, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
                imm.hideSoftInputFromWindow(v.windowToken, 0)
                true
            } else {
                false
            }
        }

        val dialog = Dialog(context, android.R.style.Theme_Translucent_NoTitleBar_Fullscreen).apply {
            setContentView(binding.root)
            window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            window?.setLayout(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            setCancelable(!mandatory)
            setOnDismissListener {
                profileDialog = null
                profileBinding = null
                selectedAvatarUri = null
            }
        }

        binding.btnPostLoginSave.enablePrimaryPressShift()
        binding.btnClosePostLogin.isVisible = !mandatory
        binding.btnClosePostLogin.setOnClickListener {
            if (!mandatory) dialog.dismiss()
        }
        binding.avatarOptCustom.setOnClickListener {
            avatarPicker.launch("image/*")
        }
        binding.btnPostLoginSave.setOnClickListener {
            val raw = binding.etPostLoginNickname.text?.toString().orEmpty()
            val validation = NicknameValidator.validate(raw)
            if (validation !is NicknameValidationResult.Valid) return@setOnClickListener

            binding.btnPostLoginSave.isEnabled = false
            binding.btnPostLoginSave.text = "Saving..."
            fragment.lifecycleScope.launch {
                userRepository.updateProfile(
                    nickname = validation.normalized,
                    avatarUri = selectedAvatarUri,
                    context = context.applicationContext,
                    avatarKey = selectedAvatarKey
                ).onSuccess { updated ->
                    if (fragment.isAdded) {
                        onAuthCompleted(updated)
                    }
                    dialog.dismiss()
                }.onFailure { err ->
                    if (fragment.isAdded) {
                        binding.btnPostLoginSave.isEnabled = true
                        binding.btnPostLoginSave.text = "Save"
                        binding.tvPostLoginNicknameHelper.text = err.localizedMessage ?: "Gagal menyimpan profil"
                        binding.tvPostLoginNicknameHelper.setTextColor(
                            ContextCompat.getColor(context, R.color.ok_danger)
                        )
                    }
                }
            }
        }

        profileDialog = dialog
        dialog.show()
    }

    fun dismissAll() {
        loginDialog?.dismiss()
        linkingDialog?.dismiss()
        profileDialog?.dismiss()
    }
}
