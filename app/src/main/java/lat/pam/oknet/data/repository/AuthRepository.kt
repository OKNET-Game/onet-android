package lat.pam.oknet.data.repository

import android.content.Context
import androidx.credentials.CredentialManager
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialException
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.runBlocking
import lat.pam.oknet.BuildConfig
import lat.pam.oknet.data.UserPreferencesRepository
import lat.pam.oknet.data.network.AuthApiService
import lat.pam.oknet.data.network.AuthSession
import lat.pam.oknet.data.network.AuthState
import lat.pam.oknet.data.network.AuthUser
import lat.pam.oknet.data.network.NetworkModule
import lat.pam.oknet.data.network.VerifyAuthRequest
import org.json.JSONObject

class AuthRepository(
    private val context: Context,
    private val prefsRepository: UserPreferencesRepository
) {

    private val _authState = MutableStateFlow<AuthState>(AuthState.Idle)
    val authState: StateFlow<AuthState> = _authState.asStateFlow()

    private val credentialManager by lazy { CredentialManager.create(context) }

    private var apiService: AuthApiService = createApiService()

    private fun createApiService(): AuthApiService {
        val currentData = runBlocking { prefsRepository.loadOrInitialize() }
        val baseUrl = currentData.baseUrl.ifBlank { NetworkModule.DEFAULT_BASE_URL }

        return NetworkModule.createAuthApiService(
            baseUrl = baseUrl,
            getAccessToken = {
                runBlocking { prefsRepository.loadOrInitialize().accessToken }
            },
            getRefreshToken = {
                runBlocking { prefsRepository.loadOrInitialize().refreshToken }
            },
            onTokensRefreshed = { newSession ->
                runBlocking { prefsRepository.saveAuthSession(newSession) }
            },
            onSessionExpired = {
                runBlocking { prefsRepository.clearAuthSession() }
                _authState.value = AuthState.Idle
            }
        )
    }

    /**
     * Memulai flow Google Sign-In menggunakan Credential Manager API.
     */
    suspend fun signInWithGoogle(context: Context) {
        _authState.value = AuthState.Loading

        if (GOOGLE_CLIENT_ID.startsWith("YOUR_WEB_CLIENT_ID")) {
            // Dev / Fallback Mode jika GOOGLE_CLIENT_ID belum diisi
            performDevFallbackSignIn()
            return
        }

        try {
            val googleIdOption = GetGoogleIdOption.Builder()
                .setFilterByAuthorizedAccounts(false)
                .setServerClientId(GOOGLE_CLIENT_ID)
                .setAutoSelectEnabled(false)
                .build()

            val request = GetCredentialRequest.Builder()
                .addCredentialOption(googleIdOption)
                .build()

            val result = credentialManager.getCredential(context, request)
            val credential = result.credential

            if (credential is CustomCredential && credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val googleIdTokenCredential = GoogleIdTokenCredential.createFrom(credential.data)
                val idToken = googleIdTokenCredential.idToken
                verifyAuthToken(idToken)
            } else {
                _authState.value = AuthState.Error("Jenis kredensial Google tidak didukung")
            }
        } catch (e: GetCredentialException) {
            val msg = e.localizedMessage.orEmpty()
            if (msg.contains("No credentials available", ignoreCase = true)) {
                _authState.value = AuthState.Error(
                    "Google Sign-In: Tidak ada Akun Google di emulator. Silakan login Akun Google di Settings Emulator atau daftarkan SHA-1 di Google Cloud Console."
                )
            } else {
                _authState.value = AuthState.Error("Google Sign-In gagal: $msg")
            }
        } catch (e: Exception) {
            _authState.value = AuthState.Error("Gagal autentikasi: ${e.localizedMessage ?: "Network Error"}")
        }
    }

    /**
     * Verifikasi id_token dengan backend server POST /auth/verify
     */
    suspend fun verifyAuthToken(idToken: String) {
        _authState.value = AuthState.Loading
        try {
            val response = apiService.verifyAuth(VerifyAuthRequest(provider = "google", idToken = idToken))
            if (response.isSuccessful && response.body() != null) {
                val body = response.body()!!
                prefsRepository.saveAuthSession(body.session, body.user)
                _authState.value = AuthState.Success(user = body.user, isNewUser = body.isNewUser)
            } else {
                val rawErr = response.errorBody()?.string().orEmpty()
                val parsedMsg = runCatching {
                    val json = JSONObject(rawErr)
                    json.optString("error", json.optString("message", rawErr))
                }.getOrDefault(rawErr)

                val userMsg = if (parsedMsg.contains("invalid_token")) {
                    "Google id_token tidak valid. Isi GOOGLE_CLIENT_ID di AuthRepository.kt dengan Web Client ID asli dari Google Cloud Console."
                } else {
                    parsedMsg.ifBlank { "Autentikasi token gagal (${response.code()})" }
                }

                _authState.value = AuthState.Error(userMsg, response.code().toString())
            }
        } catch (e: Exception) {
            _authState.value = AuthState.Error("Koneksi gagal: ${e.localizedMessage ?: "Network Exception"}")
        }
    }

    /**
     * Logout pengguna: memanggil POST /auth/logout dan menghapus sesi token di lokal.
     */
    suspend fun logout() {
        _authState.value = AuthState.Loading
        try {
            apiService.logout()
        } catch (_: Exception) {
        } finally {
            prefsRepository.clearAuthSession()
            _authState.value = AuthState.Idle
        }
    }

    private suspend fun performDevFallbackSignIn() {
        val dummyIdToken = "dev_google_id_token_${System.currentTimeMillis()}"
        verifyAuthToken(dummyIdToken)
    }

    companion object {
        val GOOGLE_CLIENT_ID: String = BuildConfig.GOOGLE_CLIENT_ID
    }
}

// Extension helper for CustomCredential if needed by CredentialManager
private typealias CustomCredential = androidx.credentials.CustomCredential
