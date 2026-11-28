package com.ccreminder.app.data.remote

import android.content.Context
import android.content.SharedPreferences
import com.ccreminder.app.BuildConfig
import com.ccreminder.app.data.model.HTTPValidationError
import com.google.gson.Gson
import com.google.gson.JsonParser
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.io.IOException
import java.util.concurrent.TimeUnit

sealed class ApiResult<out T> {
    data class Success<T>(val data: T) : ApiResult<T>()
    data class Error(val message: String, val code: Int? = null, val isAuthError: Boolean = false) : ApiResult<Nothing>()
}

class ApiClient(context: Context) {

    private val prefs: SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val gson = Gson()
    val cookieJar = PersistentCookieJar(prefs, gson)

    private val _baseUrl = MutableStateFlow(loadBaseUrl())
    val baseUrl: StateFlow<String> = _baseUrl.asStateFlow()

    private val _hasConfiguredBaseUrl = MutableStateFlow(prefs.contains(KEY_BASE_URL))
    val hasConfiguredBaseUrl: StateFlow<Boolean> = _hasConfiguredBaseUrl.asStateFlow()

    private var bearerToken: String? = prefs.getString(KEY_BEARER_TOKEN, null)

    private val _isAuthenticated = MutableStateFlow(
        cookieJar.hasSessionCookies() || !bearerToken.isNullOrBlank()
    )
    val isAuthenticated: StateFlow<Boolean> = _isAuthenticated.asStateFlow()

    private val _authError = MutableStateFlow<String?>(null)
    val authError: StateFlow<String?> = _authError.asStateFlow()

    @Volatile
    private var retrofitApi: CcReminderApi = buildApi(_baseUrl.value)

    val api: CcReminderApi
        get() = retrofitApi

    fun updateBaseUrl(newUrl: String): Boolean {
        val normalized = normalizeUrl(newUrl) ?: return false
        prefs.edit().putString(KEY_BASE_URL, normalized).apply()
        _baseUrl.value = normalized
        _hasConfiguredBaseUrl.value = true
        retrofitApi = buildApi(normalized)
        return true
    }

    fun setAuthenticated(authenticated: Boolean) {
        _isAuthenticated.value = authenticated
        if (!authenticated) {
            bearerToken = null
            prefs.edit().remove(KEY_BEARER_TOKEN).apply()
            cookieJar.clear()
        }
    }

    fun clearAuthError() {
        _authError.value = null
    }

    /**
     * Handles OAuth deep-link callbacks like:
     *   ccreminder://auth?token=<jwt>
     *   ccreminder://auth?session=<cookie_value>&cookie_name=session
     */
    fun handleAuthDeepLink(uri: android.net.Uri): Boolean {
        if (uri.scheme != "ccreminder" || uri.host != "auth") return false
        _authError.value = null
        val err = uri.getQueryParameter("error") ?: uri.getQueryParameter("message")
        if (!err.isNullOrBlank()) {
            _authError.value = err
            return false
        }
        val token = uri.getQueryParameter("token") ?: uri.getQueryParameter("access_token")
        if (!token.isNullOrBlank()) {
            bearerToken = token
            prefs.edit().putString(KEY_BEARER_TOKEN, token).apply()
            _isAuthenticated.value = true
            return true
        }
        val session = uri.getQueryParameter("session") ?: uri.getQueryParameter("cookie")
        if (!session.isNullOrBlank()) {
            val cookieName = uri.getQueryParameter("cookie_name") ?: "session"
            val host = runCatching { okhttp3.HttpUrl.Builder().scheme("https").host(
                android.net.Uri.parse(_baseUrl.value).host ?: "localhost"
            ).build() }.getOrNull()
            if (host != null) {
                val cookie = okhttp3.Cookie.Builder()
                    .name(cookieName)
                    .value(session)
                    .domain(host.host)
                    .path("/")
                    .build()
                cookieJar.saveFromResponse(host, listOf(cookie))
            }
            _isAuthenticated.value = true
            return true
        }
        return false
    }

    private fun loadBaseUrl(): String {
        val saved = prefs.getString(KEY_BASE_URL, null)
        return normalizeUrl(saved ?: BuildConfig.DEFAULT_BASE_URL) ?: "http://10.0.2.2:8000/"
    }

    private fun buildApi(baseUrl: String): CcReminderApi {
        val logging = HttpLoggingInterceptor().apply {
            level = if (BuildConfig.DEBUG) HttpLoggingInterceptor.Level.BASIC
            else HttpLoggingInterceptor.Level.NONE
        }

        val client = OkHttpClient.Builder()
            .cookieJar(cookieJar)
            .addInterceptor { chain ->
                val builder = chain.request().newBuilder()
                    .header("Accept", "application/json")
                bearerToken?.takeIf { it.isNotBlank() }?.let {
                    builder.header("Authorization", "Bearer $it")
                }
                chain.proceed(builder.build())
            }
            .addInterceptor(logging)
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .writeTimeout(60, TimeUnit.SECONDS)
            .build()

        return Retrofit.Builder()
            .baseUrl(baseUrl)
            .client(client)
            .addConverterFactory(GsonConverterFactory.create(gson))
            .build()
            .create(CcReminderApi::class.java)
    }

    suspend fun <T> safeCall(block: suspend (CcReminderApi) -> Response<T>): ApiResult<T> {
        return try {
            val response = block(api)
            if (response.isSuccessful) {
                val body = response.body()
                if (body != null) {
                    ApiResult.Success(body)
                } else {
                    ApiResult.Error("Empty response from server", response.code())
                }
            } else {
                val code = response.code()
                val rawErr = runCatching { response.errorBody()?.string() }.getOrNull()
                if (code == 401 || code == 403) {
                    _isAuthenticated.value = false
                    ApiResult.Error(
                        message = parseErrorMessage(rawErr) ?: "Session expired. Please sign in again.",
                        code = code,
                        isAuthError = true
                    )
                } else {
                    ApiResult.Error(
                        message = parseErrorMessage(rawErr) ?: "Request failed (HTTP $code)",
                        code = code
                    )
                }
            }
        } catch (e: IOException) {
            ApiResult.Error("Network error: ${e.localizedMessage ?: "Unable to reach server"}")
        } catch (e: Exception) {
            ApiResult.Error(e.localizedMessage ?: "Unexpected error occurred")
        }
    }

    fun parseErrorMessage(rawBody: String?): String? {
        if (rawBody.isNullOrBlank()) return null
        return runCatching {
            val elem = JsonParser.parseString(rawBody)
            if (elem.isJsonObject) {
                val obj = elem.asJsonObject
                val detail = obj.get("detail")
                if (detail != null && detail.isJsonArray) {
                    val validation = gson.fromJson(rawBody, HTTPValidationError::class.java)
                    validation.detail?.joinToString("; ") { err ->
                        val field = err.loc.lastOrNull()?.toString() ?: "field"
                        "$field: ${err.msg}"
                    }
                } else if (detail != null && detail.isJsonPrimitive) {
                    detail.asString
                } else {
                    obj.get("message")?.asString ?: obj.get("error")?.asString
                }
            } else null
        }.getOrNull()
    }

    companion object {
        private const val PREFS_NAME = "cc_reminder_prefs"
        private const val KEY_BASE_URL = "api_base_url"
        private const val KEY_BEARER_TOKEN = "auth_bearer_token"

        fun normalizeUrl(raw: String): String? {
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) return null
            val withScheme = if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
                trimmed
            } else {
                "https://$trimmed"
            }
            return if (withScheme.endsWith("/")) withScheme else "$withScheme/"
        }
    }
}
