package lat.pam.oknet.ui

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import lat.pam.oknet.data.UserPreferencesRepository
import lat.pam.oknet.data.network.AuthState
import lat.pam.oknet.data.repository.AuthRepository

class AuthViewModel(
    application: Application,
    private val authRepository: AuthRepository
) : AndroidViewModel(application) {

    val authState: StateFlow<AuthState> = authRepository.authState

    fun signInWithGoogle(context: Context) {
        viewModelScope.launch {
            authRepository.signInWithGoogle(context)
        }
    }

    fun logout() {
        viewModelScope.launch {
            authRepository.logout()
        }
    }

    companion object {
        fun factory(application: Application): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                val prefsRepo = UserPreferencesRepository(application.applicationContext)
                val authRepo = AuthRepository(application.applicationContext, prefsRepo)
                return AuthViewModel(application, authRepo) as T
            }
        }
    }
}
