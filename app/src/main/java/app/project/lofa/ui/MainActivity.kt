package app.project.lofa.ui

import android.content.Intent
import android.os.Bundle
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentManager
import androidx.fragment.app.commit
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
<<<<<<< HEAD:app/src/main/java/app/project/lofa/ui/MainActivity.kt
import app.project.lofa.R
import app.project.lofa.data.LocalUserData
import app.project.lofa.data.UserPreferencesRepository
import app.project.lofa.data.repository.ProgressRepository
import app.project.lofa.databinding.ActivityMainBinding
import app.project.lofa.theme.ActiveTheme
=======
import kotlinx.coroutines.withContext
import lat.pam.oknet.R
import lat.pam.oknet.data.LocalUserData
import lat.pam.oknet.data.UserPreferencesRepository
import lat.pam.oknet.databinding.ActivityMainBinding
import lat.pam.oknet.theme.ActiveTheme
import lat.pam.oknet.theme.ThemeManager
>>>>>>> 5c473f60e3974ee2602069e367b823bf438576bc:app/src/main/java/lat/pam/oknet/ui/MainActivity.kt

class MainActivity : AppCompatActivity(), AppNavigator {

    private lateinit var binding: ActivityMainBinding

    override var currentUserData: LocalUserData? = null
        private set

    override var currentTheme: ActiveTheme? = null
        private set

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        hideSystemBars()
        applySafeAreaInsets()

        if (savedInstanceState == null) {
            supportFragmentManager.commit {
                replace(R.id.fragment_container, SplashFragment())
            }
        }
    }

    private fun hideSystemBars() {
        // Membiarkan konten menggambar di balik area system bars
        WindowCompat.setDecorFitsSystemWindows(window, false)

        val windowInsetsController = WindowCompat.getInsetsController(window, window.decorView)
        // Mengatur perilaku agar bar tetap tersembunyi dan muncul sementara jika di-swipe
        windowInsetsController.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE

        // Menyembunyikan status bar (atas) dan navigation bar (bawah)
        windowInsetsController.hide(WindowInsetsCompat.Type.systemBars())
    }

    // Memastikan mode full screen kembali aktif saat user kembali ke game
    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            hideSystemBars()
        }
    }

    /**
     * Menjaga konten aman dari notch/poni kiri-kanan maupun system bars di mode landscape.
     */
    private fun applySafeAreaInsets() {
        ViewCompat.setOnApplyWindowInsetsListener(binding.fragmentContainer) { view, insets ->
            val safeInsets = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
            )
            view.setPadding(
                safeInsets.left,
                safeInsets.top,
                safeInsets.right,
                safeInsets.bottom
            )
            insets
        }
    }

    override fun onSplashReady(userData: LocalUserData, activeTheme: ActiveTheme) {
        currentUserData = userData
        currentTheme = activeTheme
        supportFragmentManager.commit(allowStateLoss = true) {
            setReorderingAllowed(true)
            replace(R.id.fragment_container, HomeFragment())
        }
    }

    override fun onUserDataUpdated(userData: LocalUserData, activeTheme: ActiveTheme?) {
        currentUserData = userData
        if (activeTheme != null) {
            currentTheme = activeTheme
        }
        when (val current = supportFragmentManager.findFragmentById(R.id.fragment_container)) {
            is HomeFragment -> current.refreshUserData()
            is LevelSelectFragment -> current.refreshUserData()
            is SettingsFragment -> current.refreshUserData()
            is LeaderboardFragment -> current.refreshUserData()
            is ThemeListFragment -> current.refreshUserData()
            is DestinationPlaceholderFragment -> current.refreshUserData()
        }
    }

    override fun openGameplay(level: Int) {
        startActivity(GameActivity.newIntent(this, level))
    }

    override fun openLevelSelect() {
        navigateTo(LevelSelectFragment())
    }

    override fun openThemeList() {
        navigateTo(ThemeListFragment())
    }

    override fun openLeaderboard() {
        navigateTo(LeaderboardFragment())
    }

    override fun openSettings() {
        navigateTo(SettingsFragment())
    }

    override fun navigateBack() {
        supportFragmentManager.popBackStack()
    }

    override fun openThemeEditor(themeId: String?) {
        navigateTo(ThemeEditorFragment.newInstance(themeId))
    }

    override fun openImageCrop(
        themeId: String,
        uris: List<String>,
        hashes: List<String>,
        isReplace: Boolean,
    ) {
        navigateTo(ImageCropFragment.newInstance(themeId, uris, hashes, isReplace))
    }

    override fun openBoardPreview(themeName: String, imagePaths: List<String>) {
        navigateTo(BoardPreviewFragment.newInstance(themeName, imagePaths))
    }



    override fun onResume() {
        super.onResume()
        if (currentUserData != null) {
            lifecycleScope.launch {
<<<<<<< HEAD:app/src/main/java/app/project/lofa/ui/MainActivity.kt
                val prefsRepo = UserPreferencesRepository(applicationContext)
                runCatching { prefsRepo.loadOrInitialize() }
                    .onSuccess { updated ->
                        onUserDataUpdated(updated)
                        if (!updated.isGuest && updated.pendingSyncLevels.isNotEmpty()) {
                            ProgressRepository(prefsRepo).syncPendingIfNeeded()?.let { synced ->
                                onUserDataUpdated(synced)
                            }
                        }
=======
                runCatching {
                    val updated = UserPreferencesRepository(applicationContext).loadOrInitialize()
                    val theme = withContext(Dispatchers.IO) {
                        ThemeManager.loadActiveTheme(
                            applicationContext, updated.activeThemeId, updated.activeThemeName
                        )
>>>>>>> 5c473f60e3974ee2602069e367b823bf438576bc:app/src/main/java/lat/pam/oknet/ui/MainActivity.kt
                    }
                    updated to theme
                }.onSuccess { (updated, theme) -> onUserDataUpdated(updated, theme) }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        when (intent.getStringExtra(EXTRA_RETURN_DEST)) {
            DEST_HOME -> supportFragmentManager.popBackStack(null, FragmentManager.POP_BACK_STACK_INCLUSIVE)
            DEST_LEVELS -> {
                val top = supportFragmentManager.findFragmentById(R.id.fragment_container)
                if (top !is LevelSelectFragment) {
                    supportFragmentManager.popBackStack(null, FragmentManager.POP_BACK_STACK_INCLUSIVE)
                    openLevelSelect()
                }
            }
        }
    }

    private fun navigateTo(fragment: Fragment) {
        supportFragmentManager.commit(allowStateLoss = true) {
            setReorderingAllowed(true)
            replace(R.id.fragment_container, fragment)
            addToBackStack(null)
        }
    }

    companion object {
        const val EXTRA_RETURN_DEST = "return_dest"
        const val DEST_HOME = "home"
        const val DEST_LEVELS = "levels"
    }
}
