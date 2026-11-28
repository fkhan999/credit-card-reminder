package com.ccreminder.app.data.remote

import android.content.SharedPreferences
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import java.util.concurrent.ConcurrentHashMap

/**
 * SharedPreferences-backed CookieJar so FastAPI session cookies persist across app restarts.
 */
class PersistentCookieJar(
    private val prefs: SharedPreferences,
    private val gson: Gson = Gson()
) : CookieJar {

    private data class SerializableCookie(
        val name: String,
        val value: String,
        val expiresAt: Long,
        val domain: String,
        val path: String,
        val secure: Boolean,
        val httpOnly: Boolean,
        val hostOnly: Boolean
    ) {
        fun toCookie(): Cookie? {
            if (expiresAt < System.currentTimeMillis()) return null
            val builder = Cookie.Builder()
                .name(name)
                .value(value)
                .expiresAt(expiresAt)
                .path(path)
            if (hostOnly) builder.hostOnlyDomain(domain) else builder.domain(domain)
            if (secure) builder.secure()
            if (httpOnly) builder.httpOnly()
            return builder.build()
        }

        companion object {
            fun from(cookie: Cookie) = SerializableCookie(
                name = cookie.name,
                value = cookie.value,
                expiresAt = cookie.expiresAt,
                domain = cookie.domain,
                path = cookie.path,
                secure = cookie.secure,
                httpOnly = cookie.httpOnly,
                hostOnly = cookie.hostOnly
            )
        }
    }

    private val cache = ConcurrentHashMap<String, MutableList<Cookie>>()

    init {
        loadFromPrefs()
    }

    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        val host = url.host
        val current = cache.getOrPut(host) { mutableListOf() }
        synchronized(current) {
            cookies.forEach { newCookie ->
                current.removeAll { it.name == newCookie.name && it.domain == newCookie.domain && it.path == newCookie.path }
                if (newCookie.expiresAt >= System.currentTimeMillis()) {
                    current.add(newCookie)
                }
            }
        }
        persistToPrefs()
    }

    override fun loadForRequest(url: HttpUrl): List<Cookie> {
        val now = System.currentTimeMillis()
        val result = mutableListOf<Cookie>()
        cache.forEach { (_, list) ->
            synchronized(list) {
                list.removeAll { it.expiresAt < now }
                list.filterTo(result) { it.matches(url) }
            }
        }
        return result
    }

    fun hasSessionCookies(): Boolean {
        val now = System.currentTimeMillis()
        return cache.values.any { list ->
            synchronized(list) { list.any { it.expiresAt >= now } }
        }
    }

    fun clear() {
        cache.clear()
        prefs.edit().remove(KEY_COOKIES).apply()
    }

    private fun persistToPrefs() {
        val map = cache.mapValues { (_, list) ->
            synchronized(list) { list.map { SerializableCookie.from(it) } }
        }
        prefs.edit().putString(KEY_COOKIES, gson.toJson(map)).apply()
    }

    private fun loadFromPrefs() {
        val raw = prefs.getString(KEY_COOKIES, null) ?: return
        val type = object : TypeToken<Map<String, List<SerializableCookie>>>() {}.type
        runCatching {
            val parsed: Map<String, List<SerializableCookie>> = gson.fromJson(raw, type) ?: return
            parsed.forEach { (host, items) ->
                val valid = items.mapNotNull { it.toCookie() }.toMutableList()
                if (valid.isNotEmpty()) {
                    cache[host] = valid
                }
            }
        }
    }

    companion object {
        private const val KEY_COOKIES = "persisted_cookies_v1"
    }
}
