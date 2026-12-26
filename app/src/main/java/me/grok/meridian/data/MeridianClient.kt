package me.grok.meridian.data

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.concurrent.TimeUnit

class MeridianClient(
    private val http: OkHttpClient = defaultClient(),
) {
    fun getText(baseUrl: String, path: String): String {
        val url = resolve(baseUrl, path)
        val request = browserRequest(baseUrl, url).get().build()
        return execute(request)
    }

    fun callGet(baseUrl: String, functionId: String): JsonObject {
        val url = resolve(baseUrl, "/_serverFn/$functionId")
        val request = serverFnRequest(baseUrl, url).get().build()
        return Seroval.decodeResult(execute(request)).jsonObject
    }

    fun callPost(baseUrl: String, functionId: String, body: String): JsonObject {
        val url = resolve(baseUrl, "/_serverFn/$functionId")
        val request = serverFnRequest(baseUrl, url)
            .post(body.toRequestBody(JSON))
            .build()
        return Seroval.decodeResult(execute(request)).jsonObject
    }

    /**
     * POST a TanStack Start server function and return the HTTP status plus body.
     * Non-2xx responses are returned instead of thrown so callers can tell
     * retryable 408/429/5xx apart from quarantine-worthy 4xx.
     */
    fun callPostForStatus(baseUrl: String, functionId: String, body: String): HttpPostResult {
        val url = resolve(baseUrl, "/_serverFn/$functionId")
        val request = serverFnRequest(baseUrl, url)
            .post(body.toRequestBody(JSON))
            .build()
        return executeForStatus(request)
    }

    /**
     * POST JSON to an arbitrary path on [baseUrl] and return status + body
     * without throwing on non-2xx. Used for MR1 and mesh ingest endpoints.
     */
    fun postJsonForStatus(baseUrl: String, path: String, body: String): HttpPostResult {
        val url = resolve(baseUrl, path)
        val root = BriefingFilters.normalizeBaseUrl(baseUrl)
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
            .header("Accept", "application/json")
            .header("Origin", root)
            .header("Referer", "$root/")
            .post(body.toRequestBody(JSON))
            .build()
        return executeForStatus(request)
    }

    fun fetchViews(baseUrl: String, functionId: String): Int? {
        val result = callPost(baseUrl, functionId, Seroval.encodeUndefined())
        return result["total"]?.jsonPrimitive?.intOrNull
            ?: result["total"]?.jsonPrimitive?.content?.toDoubleOrNull()?.toInt()
    }

    private fun execute(request: Request): String {
        val result = executeForStatus(request)
        if (result.status !in 200..299) {
            throw MeridianException("HTTP ${result.status} for ${request.url.encodedPath}")
        }
        if (result.body.isBlank()) throw MeridianException("Empty response from ${request.url.encodedPath}")
        return result.body
    }

    private fun executeForStatus(request: Request): HttpPostResult {
        http.newCall(request).execute().use { response ->
            return HttpPostResult(
                status = response.code,
                body = response.body?.string().orEmpty(),
            )
        }
    }

    private fun resolve(baseUrl: String, path: String): HttpUrl {
        val root = BriefingFilters.normalizeBaseUrl(baseUrl)
        return if (path.startsWith("http")) path.toHttpUrl() else "$root$path".toHttpUrl()
    }

    private fun browserRequest(baseUrl: String, url: HttpUrl): Request.Builder {
        val root = BriefingFilters.normalizeBaseUrl(baseUrl)
        return Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
            .header("Accept", "text/html,application/javascript,application/json;q=0.9,*/*;q=0.8")
            .header("Referer", "$root/")
    }

    private fun serverFnRequest(baseUrl: String, url: HttpUrl): Request.Builder {
        val root = BriefingFilters.normalizeBaseUrl(baseUrl)
        return Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
            .header("Accept", "application/json")
            .header("Origin", root)
            .header("Referer", "$root/")
            .header("x-tsr-serverFn", "true")
            .header("Sec-Fetch-Site", "same-origin")
            .header("Sec-Fetch-Mode", "cors")
            .header("Sec-Fetch-Dest", "empty")
    }

    companion object {
        private val JSON = "application/json; charset=utf-8".toMediaType()
        const val USER_AGENT =
            "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36 MeridianAndroid/1.0.1"

        fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .cookieJar(MemoryCookieJar())
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(40, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)
            .callTimeout(60, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }
}

private class MemoryCookieJar : CookieJar {
    private val store = mutableListOf<Cookie>()

    @Synchronized
    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        cookies.forEach { incoming ->
            store.removeAll { it.name == incoming.name && it.domain == incoming.domain }
            store += incoming
        }
    }

    @Synchronized
    override fun loadForRequest(url: HttpUrl): List<Cookie> =
        store.filter { it.matches(url) }
}

data class HttpPostResult(
    val status: Int,
    val body: String,
) {
    val successful: Boolean get() = status in 200..299
}

fun ioMessage(error: Throwable): String = when (error) {
    is MeridianException -> error.message ?: "The desk returned an error."
    is IOException -> "Could not reach the desk. Check the connection or the base URL."
    else -> error.message ?: "Something went wrong while loading the briefing."
}
