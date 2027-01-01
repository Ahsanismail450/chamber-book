package com.example.network

import android.content.Context
import android.content.SharedPreferences
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import org.json.JSONArray
import org.json.JSONObject

/**
 * Persists DSJ session & load-balancer cookies (e.g. cookiesession1, XSRF-TOKEN,
 * cmslahore_session) across requests and restarts so the server-side captcha
 * session always matches follow-up /search and /causelist requests.
 */
class PersistentCookieJar(context: Context) : CookieJar {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences("dsj_cookie_store", Context.MODE_PRIVATE)
    private val lock = Any()

    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        if (cookies.isEmpty()) return
        synchronized(lock) {
            val host = url.host
            val now = System.currentTimeMillis()
            val existing = loadCookiesForHost(host).toMutableList()
            for (incoming in cookies) {
                existing.removeAll { it.name == incoming.name && it.path == incoming.path }
                // Keep persistent cookies not yet expired AND session cookies (persistent == false)
                if (!incoming.persistent || incoming.expiresAt > now) {
                    existing.add(incoming)
                }
            }
            saveCookiesForHost(host, existing)
        }
    }

    override fun loadForRequest(url: HttpUrl): List<Cookie> {
        synchronized(lock) {
            val now = System.currentTimeMillis()
            val stored = loadCookiesForHost(url.host)
            val alive = stored.filter { !it.persistent || it.expiresAt > now }
            if (alive.size != stored.size) {
                saveCookiesForHost(url.host, alive)
            }
            return alive.filter { it.matches(url) }
        }
    }

    fun hasActiveSession(host: String = "dsj.punjab.gov.pk"): Boolean {
        synchronized(lock) {
            val now = System.currentTimeMillis()
            val alive = loadCookiesForHost(host).filter { !it.persistent || it.expiresAt > now }
            return alive.any { it.name.equals("cmslahore_session", ignoreCase = true) }
        }
    }

    fun activeCookieCount(host: String = "dsj.punjab.gov.pk"): Int {
        synchronized(lock) {
            val now = System.currentTimeMillis()
            return loadCookiesForHost(host).count { !it.persistent || it.expiresAt > now }
        }
    }

    fun clear() {
        synchronized(lock) {
            prefs.edit().clear().apply()
        }
    }

    private fun loadCookiesForHost(host: String): List<Cookie> {
        val raw = prefs.getString(host, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            val list = mutableListOf<Cookie>()
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val domain = o.optString("domain", host)
                val builder = Cookie.Builder()
                    .name(o.getString("name"))
                    .value(o.getString("value"))
                    .domain(domain)
                    .path(o.optString("path", "/"))
                val persistent = o.optBoolean("persistent", false)
                if (persistent) {
                    builder.expiresAt(o.optLong("expiresAt", Long.MAX_VALUE))
                }
                if (o.optBoolean("secure", false)) builder.secure()
                if (o.optBoolean("httpOnly", false)) builder.httpOnly()
                if (o.optBoolean("hostOnly", false)) builder.hostOnlyDomain(domain)
                list.add(builder.build())
            }
            list
        }.getOrDefault(emptyList())
    }

    private fun saveCookiesForHost(host: String, cookies: List<Cookie>) {
        val arr = JSONArray()
        cookies.forEach { c ->
            arr.put(
                JSONObject().apply {
                    put("name", c.name)
                    put("value", c.value)
                    put("domain", c.domain)
                    put("path", c.path)
                    put("persistent", c.persistent)
                    put("expiresAt", c.expiresAt)
                    put("secure", c.secure)
                    put("httpOnly", c.httpOnly)
                    put("hostOnly", c.hostOnly)
                },
            )
        }
        prefs.edit().putString(host, arr.toString()).apply()
    }
}
