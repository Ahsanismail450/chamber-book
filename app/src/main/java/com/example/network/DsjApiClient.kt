package com.example.network

import android.content.Context
import com.example.core.CourtDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit

/**
 * Polite, browser-accurate HTTP client for https://dsj.punjab.gov.pk.
 *
 * Key details matched to the live DSJ server behavior:
 * - Sends realistic Chrome navigation headers (Accept, Accept-Language, Sec-CH-UA,
 *   Sec-Fetch-*, Upgrade-Insecure-Requests, Cache-Control, Referer) while letting
 *   OkHttp handle Accept-Encoding gzip transparently so HTML decodes cleanly to UTF-8.
 * - Sends proper AJAX headers (X-Requested-With, Sec-Fetch-Mode: cors) for JSON endpoints.
 * - Persists cookiesession1, XSRF-TOKEN, and cmslahore_session via PersistentCookieJar.
 * - Enforces sequential one-at-a-time requests spaced at least 2000ms apart.
 * - Never logs case numbers, party names, offences, or cookie values.
 */
class DsjApiClient(context: Context) {
    private val cookieJar = PersistentCookieJar(context)
    private val requestMutex = Mutex()
    private var lastRequestEndMillis: Long = 0L

    private val client: OkHttpClient = OkHttpClient.Builder()
        .cookieJar(cookieJar)
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .retryOnConnectionFailure(true)
        .build()

    fun hasActiveSession(): Boolean = cookieJar.hasActiveSession()

    fun activeCookieCount(): Int = cookieJar.activeCookieCount()

    suspend fun fetchHome(freshSession: Boolean = false): NetworkResult<HomePageData> {
        if (freshSession) cookieJar.clear()
        return executeGet(
            url = "$BASE_URL/",
            mode = RequestMode.HOME_NAVIGATION,
            transform = { body ->
                val parsed = DsjHtmlParser.parseHomePage(body)
                if (parsed.searchCaptchaQuestion == null &&
                    parsed.causeListCaptchaQuestion == null &&
                    parsed.districts.isEmpty()
                ) {
                    NetworkResult.Error(
                        NetworkErrorType.PARSE_FAILED,
                        "Could not read captcha from court portal. Tap reload to retry.",
                    )
                } else {
                    NetworkResult.Success(
                        parsed.copy(
                            hasActiveSession = cookieJar.hasActiveSession(),
                            cookieCount = cookieJar.activeCookieCount(),
                        ),
                    )
                }
            },
        )
    }

    suspend fun fetchPoliceStations(districtId: Int): NetworkResult<List<PoliceStationOption>> = executeGet(
        url = "$BASE_URL/getpolicestations/$districtId",
        mode = RequestMode.AJAX_JSON,
        transform = { body ->
            runCatching { DsjHtmlParser.parsePoliceStations(body) }
                .fold(
                    onSuccess = { NetworkResult.Success(it) },
                    onFailure = { NetworkResult.Error(NetworkErrorType.PARSE_FAILED, "Could not read police stations list.") },
                )
        },
    )

    suspend fun fetchJudges(districtId: Int): NetworkResult<List<JudgeOption>> = executeGet(
        url = "$BASE_URL/getjudges/$districtId/0",
        mode = RequestMode.AJAX_JSON,
        transform = { body ->
            runCatching { DsjHtmlParser.parseJudges(body) }
                .fold(
                    onSuccess = { NetworkResult.Success(it) },
                    onFailure = { NetworkResult.Error(NetworkErrorType.PARSE_FAILED, "Could not read judges list.") },
                )
        },
    )

    suspend fun searchCases(
        districtId: Int,
        caseNo: String = "",
        firNo: String = "",
        firYear: String = "",
        policeStationId: String = "",
        captchaAnswer: String,
    ): NetworkResult<List<SearchResultRow>> {
        val url = "$BASE_URL/search".toHttpUrl().newBuilder()
            .addQueryParameter("district_id", districtId.toString())
            .addQueryParameter("case_no", caseNo.trim())
            .addQueryParameter("fir_no", firNo.trim())
            .addQueryParameter("fir_year", firYear.trim())
            .addQueryParameter("policestation_id", policeStationId.trim())
            .addQueryParameter("confirmCaptcha", captchaAnswer.trim())
            .build()
            .toString()

        return executeGet(
            url = url,
            mode = RequestMode.SAME_ORIGIN_HTML,
            transform = { body ->
                if (DsjHtmlParser.looksLikeInvalidCaptcha(body)) {
                    NetworkResult.Error(
                        NetworkErrorType.INVALID_CAPTCHA,
                        "Wrong or expired captcha. A fresh question is loading.",
                    )
                } else {
                    val rows = DsjHtmlParser.parseSearchResults(body)
                    if (rows == null) {
                        NetworkResult.Error(
                            NetworkErrorType.PARSE_FAILED,
                            "Could not read search results. Try reloading captcha.",
                        )
                    } else {
                        NetworkResult.Success(rows)
                    }
                }
            },
        )
    }

    suspend fun fetchCaseDetail(
        uuid: String,
        expectedCaseNo: String? = null,
        todayIso: String = CourtDate.todayIso(),
    ): NetworkResult<CaseDetailData> = executeGet(
        url = "$BASE_URL/casedetail/${uuid.trim()}",
        mode = RequestMode.SAME_ORIGIN_HTML,
        transform = { body ->
            val parsed = DsjHtmlParser.parseCaseDetail(body, todayIso)
            if (parsed == null) {
                NetworkResult.Error(NetworkErrorType.PARSE_FAILED, "Could not read update")
            } else if (!expectedCaseNo.isNullOrBlank() && !parsed.caseNo.equals(expectedCaseNo.trim(), ignoreCase = true)) {
                NetworkResult.Error(NetworkErrorType.CASE_MISMATCH, "Case number mismatch. Kept old saved record.")
            } else {
                NetworkResult.Success(parsed)
            }
        },
    )

    suspend fun fetchCauseList(
        courtId: Int,
        dateIso: String,
        districtId: Int,
        captchaAnswer: String,
    ): NetworkResult<CauseListData> {
        val url = "$BASE_URL/causelist".toHttpUrl().newBuilder()
            .addQueryParameter("clist_cid", courtId.toString())
            .addQueryParameter("clist_dated", CourtDate.toDsjQueryDate(dateIso))
            .addQueryParameter("district", districtId.toString())
            .addQueryParameter("confirmCaptchaCList", captchaAnswer.trim())
            .build()
            .toString()

        return executeGet(
            url = url,
            mode = RequestMode.SAME_ORIGIN_HTML,
            transform = { body ->
                if (DsjHtmlParser.looksLikeInvalidCaptcha(body)) {
                    NetworkResult.Error(NetworkErrorType.INVALID_CAPTCHA, "Wrong or expired cause list captcha.")
                } else {
                    val parsed = DsjHtmlParser.parseCauseList(body)
                    if (parsed == null) {
                        NetworkResult.Error(NetworkErrorType.PARSE_FAILED, "Could not read cause list.")
                    } else {
                        NetworkResult.Success(parsed)
                    }
                }
            },
        )
    }

    fun resetSession() {
        cookieJar.clear()
    }

    private fun buildBrowserRequest(url: String, mode: RequestMode): Request {
        val builder = Request.Builder()
            .url(url)
            .header("User-Agent", BROWSER_USER_AGENT)
            .header("Accept-Language", "en-US,en;q=0.9")
            .header("sec-ch-ua", "\"Google Chrome\";v=\"131\", \"Chromium\";v=\"131\", \"Not_A Brand\";v=\"24\"")
            .header("sec-ch-ua-mobile", "?0")
            .header("sec-ch-ua-platform", "\"Windows\"")
            .header("Connection", "keep-alive")
        // Intentionally do NOT set Accept-Encoding manually so OkHttp transparently handles gzip decoding

        when (mode) {
            RequestMode.HOME_NAVIGATION -> {
                builder
                    .header("Accept", HTML_ACCEPT)
                    .header("Cache-Control", "no-cache")
                    .header("Pragma", "no-cache")
                    .header("Sec-Fetch-Dest", "document")
                    .header("Sec-Fetch-Mode", "navigate")
                    .header("Sec-Fetch-Site", "none")
                    .header("Sec-Fetch-User", "?1")
                    .header("Upgrade-Insecure-Requests", "1")
            }
            RequestMode.SAME_ORIGIN_HTML -> {
                builder
                    .header("Accept", HTML_ACCEPT)
                    .header("Referer", "$BASE_URL/")
                    .header("Sec-Fetch-Dest", "document")
                    .header("Sec-Fetch-Mode", "navigate")
                    .header("Sec-Fetch-Site", "same-origin")
                    .header("Sec-Fetch-User", "?1")
                    .header("Upgrade-Insecure-Requests", "1")
            }
            RequestMode.AJAX_JSON -> {
                builder
                    .header("Accept", "application/json, text/javascript, */*; q=0.01")
                    .header("Referer", "$BASE_URL/")
                    .header("X-Requested-With", "XMLHttpRequest")
                    .header("Sec-Fetch-Dest", "empty")
                    .header("Sec-Fetch-Mode", "cors")
                    .header("Sec-Fetch-Site", "same-origin")
            }
        }
        return builder.build()
    }

    private suspend fun <T> executeGet(
        url: String,
        mode: RequestMode,
        transform: (String) -> NetworkResult<T>,
    ): NetworkResult<T> = requestMutex.withLock {
        withContext(Dispatchers.IO) {
            val elapsed = System.currentTimeMillis() - lastRequestEndMillis
            if (lastRequestEndMillis > 0L && elapsed < MIN_GAP_MS) {
                delay(MIN_GAP_MS - elapsed)
            }

            val request = buildBrowserRequest(url, mode)

            try {
                client.newCall(request).execute().use { response ->
                    lastRequestEndMillis = System.currentTimeMillis()
                    if (!response.isSuccessful) {
                        return@withContext NetworkResult.Error(
                            NetworkErrorType.HTTP_ERROR,
                            "Court website returned error (${response.code}). Saved dates shown.",
                        )
                    }
                    val body = response.body?.string().orEmpty()
                    if (body.isBlank()) {
                        return@withContext NetworkResult.Error(
                            NetworkErrorType.PARSE_FAILED,
                            "Empty response from court portal. Saved dates shown.",
                        )
                    }
                    transform(body)
                }
            } catch (_: UnknownHostException) {
                lastRequestEndMillis = System.currentTimeMillis()
                NetworkResult.Error(NetworkErrorType.OFFLINE, "No internet. Showing saved dates.")
            } catch (_: SocketTimeoutException) {
                lastRequestEndMillis = System.currentTimeMillis()
                NetworkResult.Error(NetworkErrorType.TIMEOUT, "Court website not responding. Saved dates shown.")
            } catch (_: IOException) {
                lastRequestEndMillis = System.currentTimeMillis()
                NetworkResult.Error(NetworkErrorType.OFFLINE, "Could not reach court website. Saved dates shown.")
            }
        }
    }

    private enum class RequestMode {
        HOME_NAVIGATION,
        SAME_ORIGIN_HTML,
        AJAX_JSON,
    }

    companion object {
        const val BASE_URL = "https://dsj.punjab.gov.pk"
        const val MIN_GAP_MS = 2000L
        private const val HTML_ACCEPT =
            "text/html,application/xhtml+xml,application/xml;q=0.9,image/avif,image/webp,image/apng,*/*;q=0.8"
        private const val BROWSER_USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
    }
}
