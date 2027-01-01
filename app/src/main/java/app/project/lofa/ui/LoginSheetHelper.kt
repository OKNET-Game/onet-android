package app.project.lofa.ui

import android.app.Dialog
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.net.Uri
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import app.project.lofa.R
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
        profileBinding?.ivCustomAvatarPreview?.setImageURI(uri)
        profileBinding?.ivCustomAvatarPreview?.isVisible = true
        profileBinding?.tvCustomAvatarPlus?.isVisible = false
        profileBinding?.avatarOptCustom?.setBackgroundResource(R.drawable.bg_level_card_active)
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
                        loginDialog?.dismiss()
                        linkingDialog?.dismiss()
                        runCatching { prefsRepository.loadOrInitialize() }.onSuccess { updated ->
                            onAuthCompleted(updated)
                            if (state.isNewUser) {
                                showPostLoginProfileDialog("")
                            }
                        }
                    }
                    is AuthState.Error -> {
                        loginBinding?.btnSheetSignIn?.isEnabled = true
                        loginBinding?.btnSheetSignIn?.text = "Sign in with Google"
                        loginBinding?.tvSheetError?.isVisible = true
                        loginBinding?.tvSheetError?.text = state.message
                    }
                }
            }
        }
    }

    private fun showPostLoginProfileDialog(initialNickname: String) {
        if (profileDialog?.isShowing == true) return

        val context = fragment.requireContext()
        val binding = DialogPostLoginProfileBinding.inflate(LayoutInflater.from(context))
        profileBinding = binding
        selectedAvatarUri = null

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
                binding.ivCustomAvatarPreview.isVisible = false
                binding.tvCustomAvatarPlus.isVisible = true
                binding.avatarOptCustom.setBackgroundResource(R.drawable.bg_avatar_circle)
                avatarViews.forEachIndexed { i, v ->
                    v.setBackgroundResource(
                        if (i == index) R.drawable.bg_level_card_active else R.drawable.bg_avatar_circle
                    )
                }
            }
        }

        val dialog = Dialog(context, android.R.style.Theme_Translucent_NoTitleBar_Fullscreen).apply {
            setContentView(binding.root)
            window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            window?.setLayout(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            setCancelable(true)
            setOnDismissListener {
                profileDialog = null
                profileBinding = null
                selectedAvatarUri = null
            }
        }

        binding.btnPostLoginSave.enablePrimaryPressShift()
        binding.btnClosePostLogin.setOnClickListener { dialog.dismiss() }
        binding.avatarOptCustom.setOnClickListener {
            avatarPicker.launch("image/*")
        }
        binding.btnPostLoginSave.setOnClickListener {
            val raw = binding.etPostLoginNickname.text?.toString().orEmpty()
            val validation = NicknameValidator.validate(raw)
            if (validation !is NicknameValidationResult.Valid) return@setOnClickListener

            binding.btnPostLoginSave.isEnabled = false
            binding.btnPostLoginSave.text = "Saving..."
            fragment.viewLifecycleOwner.lifecycleScope.launch {
                userRepository.updateProfile(
                    nickname = validation.normalized,
                    avatarUri = selectedAvatarUri,
                    context = context.applicationContext
                ).onSuccess { updated ->
                    dialog.dismiss()
                    onAuthCompleted(updated)
                }.onFailure { err ->
                    binding.btnPostLoginSave.isEnabled = true
                    binding.btnPostLoginSave.text = "Save"
                    binding.tvPostLoginNicknameHelper.text = err.localizedMessage ?: "Gagal menyimpan profil"
                    binding.tvPostLoginNicknameHelper.setTextColor(
                        ContextCompat.getColor(context, R.color.ok_danger)
                    )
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
