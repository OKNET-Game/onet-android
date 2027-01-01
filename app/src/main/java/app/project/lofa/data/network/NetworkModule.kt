package app.project.lofa.data.network

import com.google.gson.Gson
import com.google.gson.GsonBuilder
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit

object NetworkModule {

    const val DEFAULT_BASE_URL = "http://10.0.2.2:3000/"

    private val gson: Gson = GsonBuilder()
        .setLenient()
        .create()

    fun createAuthApiService(
        baseUrl: String = DEFAULT_BASE_URL,
        getAccessToken: () -> String?,
        getRefreshToken: () -> String?,
        onTokensRefreshed: (AuthSession) -> Unit,
        onSessionExpired: () -> Unit
    ): AuthApiService = createAuthenticatedRetrofit(
        baseUrl = baseUrl,
        getAccessToken = getAccessToken,
        getRefreshToken = getRefreshToken,
        onTokensRefreshed = onTokensRefreshed,
        onSessionExpired = onSessionExpired
    ).create(AuthApiService::class.java)

    fun createProgressApiService(
        baseUrl: String = DEFAULT_BASE_URL,
        getAccessToken: () -> String?,
        getRefreshToken: () -> String?,
        onTokensRefreshed: (AuthSession) -> Unit,
        onSessionExpired: () -> Unit
    ): ProgressApiService = createAuthenticatedRetrofit(
        baseUrl = baseUrl,
        getAccessToken = getAccessToken,
        getRefreshToken = getRefreshToken,
        onTokensRefreshed = onTokensRefreshed,
        onSessionExpired = onSessionExpired
    ).create(ProgressApiService::class.java)

    fun createUserApiService(
        baseUrl: String = DEFAULT_BASE_URL,
        getAccessToken: () -> String?,
        getRefreshToken: () -> String?,
        onTokensRefreshed: (AuthSession) -> Unit,
        onSessionExpired: () -> Unit
    ): UserApiService = createAuthenticatedRetrofit(
        baseUrl = baseUrl,
        getAccessToken = getAccessToken,
        getRefreshToken = getRefreshToken,
        onTokensRefreshed = onTokensRefreshed,
        onSessionExpired = onSessionExpired
    ).create(UserApiService::class.java)

    fun createLeaderboardApiService(
        baseUrl: String = DEFAULT_BASE_URL,
        getAccessToken: () -> String?,
        getRefreshToken: () -> String?,
        onTokensRefreshed: (AuthSession) -> Unit,
        onSessionExpired: () -> Unit
    ): LeaderboardApiService = createAuthenticatedRetrofit(
        baseUrl = baseUrl,
        getAccessToken = getAccessToken,
        getRefreshToken = getRefreshToken,
        onTokensRefreshed = onTokensRefreshed,
        onSessionExpired = onSessionExpired
    ).create(LeaderboardApiService::class.java)

    private fun createAuthenticatedRetrofit(
        baseUrl: String,
        getAccessToken: () -> String?,
        getRefreshToken: () -> String?,
        onTokensRefreshed: (AuthSession) -> Unit,
        onSessionExpired: () -> Unit
    ): Retrofit {
        val cleanBaseUrl = if (baseUrl.endsWith("/")) baseUrl else "$baseUrl/"

        val loggingInterceptor = HttpLoggingInterceptor().apply {
            level = HttpLoggingInterceptor.Level.BODY
        }

        val authInterceptor = AuthInterceptor(getAccessToken)

        val authenticator = TokenAuthenticator(
            getRefreshToken = getRefreshToken,
            onTokensRefreshed = onTokensRefreshed,
            onSessionExpired = onSessionExpired,
            refreshCall = { refreshToken ->
                performSyncRefresh(cleanBaseUrl, refreshToken)
            }
        )

        val okHttpClient = OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .writeTimeout(10, TimeUnit.SECONDS)
            .addInterceptor(authInterceptor)
            .addInterceptor(loggingInterceptor)
            .authenticator(authenticator)
            .build()

        return Retrofit.Builder()
            .baseUrl(cleanBaseUrl)
            .client(okHttpClient)
            .addConverterFactory(GsonConverterFactory.create(gson))
            .build()
    }

    private fun performSyncRefresh(baseUrl: String, refreshToken: String): AuthSession? {
        return try {
            val logging = HttpLoggingInterceptor().apply { level = HttpLoggingInterceptor.Level.BODY }
            val client = OkHttpClient.Builder()
                .connectTimeout(8, TimeUnit.SECONDS)
                .readTimeout(8, TimeUnit.SECONDS)
                .addInterceptor(logging)
                .build()

            val retrofit = Retrofit.Builder()
                .baseUrl(baseUrl)
                .client(client)
                .addConverterFactory(GsonConverterFactory.create(gson))
                .build()

            val service = retrofit.create(AuthApiService::class.java)
            val response = runBlocking { service.refreshAuth(RefreshAuthRequest(refreshToken)) }

            if (response.isSuccessful && response.body() != null) {
                response.body()!!.session
            } else {
                null
            }
        } catch (e: Exception) {
            null
        }
    }
}
