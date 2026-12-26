package me.grok.meridian.data

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException

@Serializable
data class AndroidVersionManifest(
    val versionCode: Int,
    val versionName: String,
    val apkUrl: String,
    val notes: String = "",
)

sealed class UpdateCheckResult {
    data class Available(val manifest: AndroidVersionManifest) : UpdateCheckResult()
    data object UpToDate : UpdateCheckResult()
    data class Unavailable(val reason: String) : UpdateCheckResult()
}

class UpdateChecker(
    private val http: OkHttpClient = MeridianClient.defaultClient(),
    private val json: Json = Json { ignoreUnknownKeys = true },
) {
    fun manifestUrl(baseUrl: String): String =
        "${BriefingFilters.normalizeBaseUrl(baseUrl)}/downloads/android-version.json"

    fun parse(text: String): AndroidVersionManifest = json.decodeFromString(text)

    fun isNewer(remote: AndroidVersionManifest, localVersionCode: Int): Boolean =
        remote.versionCode > localVersionCode

    fun fetch(baseUrl: String, localVersionCode: Int): UpdateCheckResult {
        val url = manifestUrl(baseUrl)
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", MeridianClient.USER_AGENT)
            .header("Accept", "application/json")
            .get()
            .build()
        return try {
            http.newCall(request).execute().use { response ->
                if (response.code == 404) {
                    return UpdateCheckResult.Unavailable("No update manifest is published yet.")
                }
                if (!response.isSuccessful) {
                    return UpdateCheckResult.Unavailable("Update check failed with HTTP ${response.code}.")
                }
                val body = response.body?.string().orEmpty()
                if (body.isBlank()) {
                    return UpdateCheckResult.Unavailable("The update manifest was empty.")
                }
                val manifest = parse(body)
                if (!DeskUrlPolicy.isHttps(manifest.apkUrl)) {
                    return UpdateCheckResult.Unavailable("The update APK URL must use HTTPS.")
                }
                if (isNewer(manifest, localVersionCode)) {
                    UpdateCheckResult.Available(manifest)
                } else {
                    UpdateCheckResult.UpToDate
                }
            }
        } catch (_: IOException) {
            UpdateCheckResult.Unavailable("Could not reach the update manifest.")
        } catch (error: Exception) {
            UpdateCheckResult.Unavailable(error.message ?: "Could not read the update manifest.")
        }
    }

    fun downloadApk(apkUrl: String, destination: File) {
        if (!DeskUrlPolicy.isHttps(apkUrl)) {
            throw MeridianException("The update APK URL must use HTTPS.")
        }
        destination.parentFile?.mkdirs()
        val request = Request.Builder()
            .url(apkUrl)
            .header("User-Agent", MeridianClient.USER_AGENT)
            .get()
            .build()
        http.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw MeridianException("Could not download the update (HTTP ${response.code}).")
            }
            val body = response.body ?: throw MeridianException("The update download was empty.")
            destination.outputStream().use { output ->
                body.byteStream().copyTo(output)
            }
        }
        if (!destination.exists() || destination.length() == 0L) {
            throw MeridianException("The update download was empty.")
        }
    }
}
