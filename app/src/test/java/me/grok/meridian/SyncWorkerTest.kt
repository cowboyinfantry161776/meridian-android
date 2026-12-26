package me.grok.meridian

import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.test.runTest
import me.grok.meridian.data.FlushOutcome
import me.grok.meridian.data.MeridianClient
import me.grok.meridian.data.OutboxBackoff
import me.grok.meridian.data.OutboxFlusher
import me.grok.meridian.data.OutboxItem
import me.grok.meridian.data.OutboxKind
import me.grok.meridian.data.OutboxState
import me.grok.meridian.data.OutboxStore
import me.grok.meridian.data.OutboxSync
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.SocketPolicy
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.util.concurrent.TimeUnit

class SyncWorkerTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private lateinit var server: MockWebServer
    private lateinit var store: OutboxStore
    private lateinit var client: MeridianClient
    private var ids = 0

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        store = OutboxStore(
            storageFile = tmp.newFile("sync-outbox.json").also { it.delete() },
            clock = { 1_000L },
            idFactory = { "sync-${ids++}" },
        )
        client = MeridianClient(
            OkHttpClient.Builder()
                .callTimeout(5, TimeUnit.SECONDS)
                .build(),
        )
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun statusHelperReturnsNon2xxWithoutThrowing() {
        server.enqueue(MockResponse().setResponseCode(503).setBody("busy"))
        val result = client.postJsonForStatus(server.url("/").toString(), "/api/mr1", """{"ok":true}""")
        assertThat(result.status).isEqualTo(503)
        assertThat(result.body).isEqualTo("busy")
        assertThat(result.successful).isFalse()
    }

    @Test
    fun flushesDueItemsInCreatedAtOrderAndClearsSent() = runTest {
        store.enqueueCivilReport("flood", 38.9, -77.0, "one", null)
        store.enqueueCivilReport("medical", 38.8, -77.1, "two", null)
        server.enqueue(MockResponse().setResponseCode(200).setBody("""{"ok":true}"""))
        server.enqueue(MockResponse().setResponseCode(200).setBody("""{"ok":true}"""))
        val report = OutboxSync(store, httpFlusher()).flushDue()
        assertThat(report.sent).isEqualTo(2)
        assertThat(report.stoppedOnNetworkError).isFalse()
        assertThat(store.snapshot().items).isEmpty()
        assertThat(server.takeRequest().path).isEqualTo("/flush")
        assertThat(server.takeRequest().path).isEqualTo("/flush")
    }

    @Test
    fun retriesOnServerErrorAndStopsTheBatch() = runTest {
        val first = store.enqueueCivilReport("flood", 1.0, 2.0, null, null)
        store.enqueueCivilReport("medical", 1.0, 2.0, null, null)
        server.enqueue(MockResponse().setResponseCode(503).setBody("nope"))
        val report = OutboxSync(store, httpFlusher()).flushDue()
        assertThat(report.stoppedOnNetworkError).isTrue()
        assertThat(report.retried).isEqualTo(1)
        val snapshot = store.snapshot()
        assertThat(snapshot.pending).hasSize(2)
        val retried = snapshot.pending.first { it.clientEventId == first.clientEventId }
        assertThat(retried.attempts).isEqualTo(1)
        assertThat(retried.nextAttemptAtEpochMs).isGreaterThan(1_000L)
        assertThat(server.requestCount).isEqualTo(1)
    }

    @Test
    fun quarantinesClientErrorsWithoutStoppingLaterItems() = runTest {
        val bad = store.enqueueCivilReport("flood", 1.0, 2.0, null, null)
        store.enqueueCivilReport("medical", 1.0, 2.0, null, null)
        server.enqueue(MockResponse().setResponseCode(422).setBody("bad"))
        server.enqueue(MockResponse().setResponseCode(200).setBody("""{"ok":true}"""))
        val report = OutboxSync(store, httpFlusher()).flushDue()
        assertThat(report.quarantined).isEqualTo(1)
        assertThat(report.sent).isEqualTo(1)
        val snapshot = store.snapshot()
        assertThat(snapshot.quarantined.single().clientEventId).isEqualTo(bad.clientEventId)
        assertThat(snapshot.quarantined.single().state).isEqualTo(OutboxState.QUARANTINED)
        assertThat(snapshot.pending).isEmpty()
    }

    @Test
    fun retriesTimeoutsAndTooManyRequests() {
        assertThat(OutboxBackoff.classifyStatus(408)).isInstanceOf(FlushOutcome.Retry::class.java)
        assertThat(OutboxBackoff.classifyStatus(429)).isInstanceOf(FlushOutcome.Retry::class.java)
        assertThat(OutboxBackoff.classifyStatus(500)).isInstanceOf(FlushOutcome.Retry::class.java)
        assertThat(OutboxBackoff.classifyStatus(400)).isInstanceOf(FlushOutcome.Quarantine::class.java)
        assertThat(OutboxBackoff.classifyStatus(401)).isInstanceOf(FlushOutcome.Quarantine::class.java)
        assertThat(OutboxBackoff.classifyStatus(403)).isInstanceOf(FlushOutcome.Quarantine::class.java)
        assertThat(OutboxBackoff.classifyStatus(404)).isInstanceOf(FlushOutcome.Quarantine::class.java)
        assertThat(OutboxBackoff.classifyStatus(413)).isInstanceOf(FlushOutcome.Quarantine::class.java)
        assertThat(OutboxBackoff.classifyStatus(422)).isInstanceOf(FlushOutcome.Quarantine::class.java)
        assertThat(OutboxBackoff.classifyStatus(200)).isNull()
    }

    @Test
    fun stopsBatchOnDisconnect() = runTest {
        store.enqueueCivilReport("flood", 1.0, 2.0, null, null)
        store.enqueueCivilReport("medical", 1.0, 2.0, null, null)
        server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AT_START))
        val report = OutboxSync(store, httpFlusher()).flushDue()
        assertThat(report.stoppedOnNetworkError).isTrue()
        assertThat(store.snapshot().pending).hasSize(2)
        assertThat(store.snapshot().pending.first().attempts).isEqualTo(1)
    }

    @Test
    fun backoffCapsAtThirtyMinutesWithJitterBand() {
        assertThat(OutboxBackoff.baseDelayMs(1)).isEqualTo(30_000L)
        assertThat(OutboxBackoff.baseDelayMs(2)).isEqualTo(120_000L)
        assertThat(OutboxBackoff.baseDelayMs(3)).isEqualTo(600_000L)
        assertThat(OutboxBackoff.baseDelayMs(4)).isEqualTo(1_800_000L)
        assertThat(OutboxBackoff.delayMs(1, 0.8)).isEqualTo(24_000L)
        assertThat(OutboxBackoff.delayMs(1, 1.2)).isEqualTo(36_000L)
    }

    private fun httpFlusher(): OutboxFlusher = OutboxFlusher { _: OutboxItem ->
        try {
            val result = client.postJsonForStatus(server.url("/").toString(), "/flush", """{"kind":"${OutboxKind.CIVIL_REPORT}"}""")
            OutboxBackoff.classifyStatus(result.status) ?: FlushOutcome.Sent()
        } catch (error: Exception) {
            FlushOutcome.Retry(error.message ?: "Network error")
        }
    }
}
