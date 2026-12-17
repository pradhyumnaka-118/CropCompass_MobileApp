package com.cropcompass.app.data

import android.content.Context
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.cropcompass.app.BuildConfig
import com.google.gson.annotations.SerializedName
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.PATCH
import retrofit2.http.POST

data class AccountRequest(
    val email: String,
    val password: String? = null,
    val name: String? = null,
    val district: String? = null,
    val preferredCrop: String? = null,
    val mandi: String? = null
)

data class AccountUser(
    val id: String,
    val email: String,
    val name: String,
    val district: String,
    val preferredCrop: String,
    val mandi: String? = null,
    val createdAt: String? = null
)

data class AccountResponse(
    val accessToken: String? = null,
    val user: AccountUser? = null,
    val error: String? = null
)

interface AccountService {
    @POST("v1/auth/signup") suspend fun signUp(@Body request: AccountRequest): AccountResponse
    @POST("v1/auth/login") suspend fun logIn(@Body request: AccountRequest): AccountResponse
    @GET("v1/me") suspend fun getProfile(@Header("Authorization") authorization: String): AccountResponse
    @PATCH("v1/me") suspend fun updateProfile(@Header("Authorization") authorization: String, @Body request: AccountRequest): AccountResponse
}

object AccountApi {
    private const val PREFS = "crop-compass-account-session"
    private val service: AccountService by lazy {
        val configured = BuildConfig.BACKEND_BASE_URL.trim()
        val emulator = android.os.Build.HARDWARE in setOf("ranchu", "goldfish")
        val endpoint = if (BuildConfig.DEBUG && !emulator && configured == "http://10.0.2.2:8000/")
            "http://127.0.0.1:8000/" else configured
        val base = endpoint.let { if (it.endsWith('/')) it else "$it/" }
        require(base.startsWith("https://") || (BuildConfig.DEBUG && base in setOf("http://10.0.2.2:8000/", "http://127.0.0.1:8000/"))) {
            "Set CROP_COMPASS_BACKEND_URL to an HTTPS backend URL (or the local Android emulator URL)."
        }
        val client = OkHttpClient.Builder()
            .followRedirects(false)
            .addInterceptor(Interceptor { chain ->
                val request = chain.request().newBuilder()
                    .header("Accept", "application/json")
                    .build()
                chain.proceed(request)
            }).build()
        Retrofit.Builder().baseUrl(base).client(client)
            .addConverterFactory(GsonConverterFactory.create()).build()
            .create(AccountService::class.java)
    }

    fun token(context: Context): String? = securePrefs(context).getString("access-token", null)

    fun saveSession(context: Context, token: String) {
        securePrefs(context).edit().putString("access-token", token).apply()
    }

    fun clearSession(context: Context) {
        securePrefs(context).edit().remove("access-token").apply()
    }

    suspend fun signUp(context: Context, request: AccountRequest): AccountUser {
        check(token(context) == null) { "Log out before creating another account." }
        return authenticate(context, service.signUp(request))
    }

    suspend fun logIn(context: Context, request: AccountRequest): AccountUser {
        check(token(context) == null) { "Log out before logging in to another account." }
        return authenticate(context, service.logIn(request))
    }

    suspend fun getProfile(context: Context): AccountUser {
        val response = service.getProfile(bearer(context))
        return response.user ?: error(response.error ?: "The account service returned no profile.")
    }

    suspend fun updateProfile(context: Context, request: AccountRequest): AccountUser {
        val response = service.updateProfile(bearer(context), request)
        return response.user ?: error(response.error ?: "The account service did not save the profile.")
    }

    private fun bearer(context: Context): String = "Bearer ${token(context) ?: error("Please log in again.")}"

    private fun authenticate(context: Context, response: AccountResponse): AccountUser {
        val token = response.accessToken ?: error(response.error ?: "The account service did not return a session.")
        val user = response.user ?: error(response.error ?: "The account service did not return a profile.")
        saveSession(context, token)
        return user
    }

    private fun securePrefs(context: Context) = EncryptedSharedPreferences.create(
        context,
        PREFS,
        MasterKey.Builder(context).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build(),
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
    )
}
