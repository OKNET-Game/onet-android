package lat.pam.oknet.ui

import android.os.Bundle
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.commit
import lat.pam.oknet.R
import lat.pam.oknet.data.LocalUserData
import lat.pam.oknet.databinding.ActivityMainBinding
import lat.pam.oknet.theme.ActiveTheme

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

        applySafeAreaInsets()

        if (savedInstanceState == null) {
            supportFragmentManager.commit {
                replace(R.id.fragment_container, SplashFragment())
            }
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

    override fun openGameplay(level: Int) {
        navigateTo(
            DestinationPlaceholderFragment.newInstance(
                DestinationPlaceholderFragment.Destination.GAMEPLAY,
                level
            )
        )
    }

    override fun openLevelSelect() {
        navigateTo(
            DestinationPlaceholderFragment.newInstance(
                DestinationPlaceholderFragment.Destination.LEVEL_SELECT
            )
        )
    }

    override fun openThemeList() {
        navigateTo(
            DestinationPlaceholderFragment.newInstance(
                DestinationPlaceholderFragment.Destination.THEME_LIST
            )
        )
    }

    override fun openLeaderboard() {
        navigateTo(
            DestinationPlaceholderFragment.newInstance(
                DestinationPlaceholderFragment.Destination.LEADERBOARD
            )
        )
    }

    override fun openSettings() {
        navigateTo(
            DestinationPlaceholderFragment.newInstance(
                DestinationPlaceholderFragment.Destination.SETTINGS
            )
        )
    }

    override fun navigateBack() {
        supportFragmentManager.popBackStack()
    }

    private fun navigateTo(fragment: Fragment) {
        supportFragmentManager.commit {
            setReorderingAllowed(true)
            replace(R.id.fragment_container, fragment)
            addToBackStack(null)
        }
    }
}
