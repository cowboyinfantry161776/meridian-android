package me.grok.meridian

import com.google.common.truth.Truth.assertThat
import me.grok.meridian.data.UpdateCheckResult
import me.grok.meridian.data.UpdateChecker
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Before
import org.junit.Test

class UpdateCheckerTest {
    private lateinit var server: MockWebServer
    private lateinit var checker: UpdateChecker

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        checker = UpdateChecker(http = OkHttpClient())
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun parsesManifestJson() {
        val manifest = checker.parse(
            """
            {
              "versionCode": 2,
              "versionName": "1.0.1",
              "apkUrl": "https://dailybriefing-fa.grok.me/downloads/meridian-android.apk",
              "notes": "All tab, scrollable menus, Civil state & county maps, and built-in updater."
            }
            """.trimIndent(),
        )
        assertThat(manifest.versionCode).isEqualTo(2)
        assertThat(manifest.versionName).isEqualTo("1.0.1")
        assertThat(manifest.apkUrl).contains("meridian-android.apk")
        assertThat(manifest.notes).contains("built-in updater")
    }

    @Test
    fun comparesRemoteVersionAgainstLocal() {
        val remote = checker.parse(
            """{"versionCode":3,"versionName":"2.1.0","apkUrl":"https://example.test/app.apk","notes":""}""",
        )
        assertThat(checker.isNewer(remote, 2)).isTrue()
        assertThat(checker.isNewer(remote, 3)).isFalse()
        assertThat(checker.isNewer(remote, 4)).isFalse()
    }

    @Test
    fun treats404AsUnavailable() {
        server.enqueue(MockResponse().setResponseCode(404).setBody("missing"))
        val result = checker.fetch(server.url("/").toString(), localVersionCode = 2)
        assertThat(result).isInstanceOf(UpdateCheckResult.Unavailable::class.java)
    }

    @Test
    fun treatsNetworkFailureAsUnavailable() {
        server.shutdown()
        val result = checker.fetch("https://127.0.0.1:1", localVersionCode = 2)
        assertThat(result).isInstanceOf(UpdateCheckResult.Unavailable::class.java)
    }

    @Test
    fun reportsAvailableWhenRemoteIsNewer() {
        server.enqueue(
            MockResponse().setBody(
                """{"versionCode":3,"versionName":"2.1.0","apkUrl":"https://example.test/app.apk","notes":"Next"}""",
            ),
        )
        val result = checker.fetch(server.url("/").toString(), localVersionCode = 2)
        assertThat(result).isInstanceOf(UpdateCheckResult.Available::class.java)
        val available = result as UpdateCheckResult.Available
        assertThat(available.manifest.versionCode).isEqualTo(3)
    }

    @Test
    fun rejectsCleartextApkUrls() {
        server.enqueue(
            MockResponse().setBody(
                """{"versionCode":3,"versionName":"1.0.2","apkUrl":"http://example.test/app.apk","notes":""}""",
            ),
        )
        val result = checker.fetch(server.url("/").toString(), localVersionCode = 2)
        assertThat(result).isInstanceOf(UpdateCheckResult.Unavailable::class.java)
    }

    @Test
    fun reportsUpToDateWhenRemoteIsNotNewer() {
        server.enqueue(
            MockResponse().setBody(
                """{"versionCode":2,"versionName":"1.0.1","apkUrl":"https://example.test/app.apk","notes":""}""",
            ),
        )
        val result = checker.fetch(server.url("/").toString(), localVersionCode = 2)
        assertThat(result).isEqualTo(UpdateCheckResult.UpToDate)
    }
}
