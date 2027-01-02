package app.project.lofa.ui

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import app.project.lofa.data.UserPreferencesRepository
import app.project.lofa.data.network.AuthState
import app.project.lofa.data.network.AuthUser
import app.project.lofa.data.repository.AuthRepository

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

    fun resolveAccountLinking(user: AuthUser, isNewUser: Boolean, merge: Boolean) {
        viewModelScope.launch {
            authRepository.resolveAccountLinking(user, isNewUser, merge)
        }
    }

    fun logout() {
        viewModelScope.launch {
            authRepository.logout()
        }
    }

    fun consumeAuthState() {
        authRepository.consumeAuthState()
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
