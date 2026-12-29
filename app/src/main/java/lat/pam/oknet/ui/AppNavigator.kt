package lat.pam.oknet.ui

import lat.pam.oknet.data.LocalUserData
import lat.pam.oknet.theme.ActiveTheme

/**
 * Kontrak navigasi utama antar layar dari Splash (S1) dan Home (S2).
 */
interface AppNavigator {
    val currentUserData: LocalUserData?
    val currentTheme: ActiveTheme?

    fun onSplashReady(userData: LocalUserData, activeTheme: ActiveTheme)
    fun onUserDataUpdated(userData: LocalUserData, activeTheme: ActiveTheme? = null)
    fun openGameplay(level: Int)
    fun openLevelSelect()
    fun openThemeList()
    fun openLeaderboard()
    fun openSettings()
    fun navigateBack()
    fun openThemeEditor(themeId: String? = null)
    fun openImageCrop(
        themeId: String,
        uris: List<String>,
        hashes: List<String>,
        isReplace: Boolean,
    )
    fun openBoardPreview(themeName: String, imagePaths: List<String>)

}
