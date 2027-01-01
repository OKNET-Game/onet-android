package app.project.lofa.ui

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import app.project.lofa.data.UserPreferencesRepository
import app.project.lofa.databinding.FragmentSplashBinding
import app.project.lofa.theme.ThemeManager

/**
 * Layar S1 (Splash): memeriksa/menginisialisasi data lokal dan memuat tema aktif sebelum ke Home.
 */
class SplashFragment : Fragment() {

    private var _binding: FragmentSplashBinding? = null
    private val binding get() = _binding!!

    private lateinit var repository: UserPreferencesRepository

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentSplashBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        repository = UserPreferencesRepository(requireContext().applicationContext)

        binding.btnRetry.enablePrimaryPressShift()
        binding.btnRetry.setOnClickListener { loadStartupData(resetFirst = false) }
        binding.btnResetData.setOnClickListener { loadStartupData(resetFirst = true) }

        loadStartupData(resetFirst = false)
    }

    private fun loadStartupData(resetFirst: Boolean) {
        showLoadingState()
        viewLifecycleOwner.lifecycleScope.launch {
            runCatching {
                val userData = if (resetFirst) {
                    repository.resetAllData()
                } else {
                    repository.loadOrInitialize()
                }
                val activeTheme = ThemeManager.loadActiveTheme(
                    themeId = userData.activeThemeId,
                    themeName = userData.activeThemeName
                )
                delay(SPLASH_MIN_DURATION_MS)
                userData to activeTheme
            }.onSuccess { (userData, activeTheme) ->
                (activity as? AppNavigator)?.onSplashReady(userData, activeTheme)
            }.onFailure {
                showErrorState()
            }
        }
    }

    private fun showLoadingState() {
        binding.loadingGroup.isVisible = true
        binding.errorGroup.isVisible = false
    }

    private fun showErrorState() {
        binding.loadingGroup.isVisible = false
        binding.errorGroup.isVisible = true
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    companion object {
        private const val SPLASH_MIN_DURATION_MS = 2000L
    }
}
