package app.project.lofa.data.network

import okhttp3.Authenticator
import okhttp3.Request
import okhttp3.Response
import okhttp3.Route

class TokenAuthenticator(
    private val getRefreshToken: () -> String?,
    private val onTokensRefreshed: (AuthSession) -> Unit,
    private val onSessionExpired: () -> Unit,
    private val refreshCall: (String) -> AuthSession?
) : Authenticator {

    @Synchronized
    override fun authenticate(route: Route?, response: Response): Request? {
        if (response.code != 401) return null
        if (responseCount(response) >= 2) {
            onSessionExpired()
            return null
        }

        val refreshToken = getRefreshToken()
        if (refreshToken.isNullOrBlank()) {
            onSessionExpired()
            return null
        }

        val newSession = refreshCall(refreshToken)
        if (newSession == null) {
            onSessionExpired()
            return null
        }

        onTokensRefreshed(newSession)

        return response.request.newBuilder()
            .header("Authorization", "Bearer ${newSession.accessToken}")
            .build()
    }

    private fun responseCount(response: Response): Int {
        var result = 1
        var prior = response.priorResponse
        while (prior != null) {
            result++
            prior = prior.priorResponse
        }
        return result
    }
}
