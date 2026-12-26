package me.grok.meridian

import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.test.runTest
import me.grok.meridian.data.MeshOutbox
import me.grok.meridian.data.OutboxBackoff
import me.grok.meridian.data.OutboxKind
import me.grok.meridian.data.OutboxState
import me.grok.meridian.data.OutboxStore
import me.grok.meridian.data.RadioPassParser
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import kotlin.random.Random

class OutboxStoreTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private fun store(
        now: () -> Long = { 1_000_000L },
        random: Random = Random(1),
    ): OutboxStore = OutboxStore(
        storageFile = tmp.newFile("outbox-${System.nanoTime()}.json").also { it.delete() },
        clock = now,
        random = random,
        idFactory = { "id-${ids++}" },
    )

    private var ids = 0

    @Test
    fun persistsAtomicallyAndReloads() = runTest {
        val file = tmp.newFile("persist.json").also { it.delete() }
        val first = OutboxStore(file, clock = { 50L }, idFactory = { "evt-1" })
        first.enqueueCivilReport("flood", 38.9, -77.0, "note", "tok")
        assertThat(file.exists()).isTrue()
        val second = OutboxStore(file, clock = { 50L })
        val snapshot = second.snapshot()
        assertThat(snapshot.pending).hasSize(1)
        assertThat(snapshot.pending.first().clientEventId).isEqualTo("evt-1")
        assertThat(snapshot.pending.first().civil?.category).isEqualTo("flood")
    }

    @Test
    fun coalescesMeshPositionsByNodeKeepingNewestObservation() = runTest {
        val outbox = store()
        outbox.enqueueMesh(MeshOutbox(nodeId = "n1", lat = 1.0, lon = 2.0, observedAtEpochMs = 10L))
        outbox.enqueueMesh(MeshOutbox(nodeId = "n1", lat = 3.0, lon = 4.0, observedAtEpochMs = 20L))
        outbox.enqueueMesh(MeshOutbox(nodeId = "n1", lat = 0.0, lon = 0.0, observedAtEpochMs = 5L))
        val pending = outbox.snapshot().pending
        assertThat(pending).hasSize(1)
        assertThat(pending.first().mesh?.lat).isEqualTo(3.0)
        assertThat(pending.first().observedAtEpochMs).isEqualTo(20L)
    }

    @Test
    fun capsPendingAtFiveHundredByEvictingOldestMeshThenQuarantine() = runTest {
        val outbox = store()
        repeat(500) { index ->
            outbox.enqueueMesh(
                MeshOutbox(nodeId = "node-$index", lat = 1.0, lon = 1.0, observedAtEpochMs = index.toLong()),
            )
        }
        outbox.enqueueCivilReport("flood", 38.0, -77.0, null, null)
        val snapshot = outbox.snapshot()
        assertThat(snapshot.pendingCount).isEqualTo(500)
        assertThat(snapshot.pending.any { it.kind == OutboxKind.CIVIL_REPORT }).isTrue()
        assertThat(snapshot.pending.count { it.kind == OutboxKind.MESH_POSITION }).isEqualTo(499)
        assertThat(snapshot.pending.none { it.mesh?.nodeId == "node-0" }).isTrue()
    }

    @Test
    fun neverDropsPendingCivilOrMr1WhenOverCap() = runTest {
        val outbox = store()
        repeat(500) {
            outbox.enqueueCivilReport("other", 1.0, 2.0, "n$it", null)
        }
        outbox.enqueueMr1(RadioPassParser.parse("MR1 F 3853.82N/07702.16W"))
        val snapshot = outbox.snapshot()
        assertThat(snapshot.pendingCount).isEqualTo(501)
        assertThat(snapshot.pending.count { it.kind == OutboxKind.CIVIL_REPORT }).isEqualTo(500)
        assertThat(snapshot.pending.any { it.kind == OutboxKind.MR1_PASS }).isTrue()
    }

    @Test
    fun expiresPendingAfterFourteenDaysAndQuarantineAfterThirty() = runTest {
        var now = 0L
        val file = tmp.newFile("ttl.json").also { it.delete() }
        val outbox = OutboxStore(file, clock = { now }, idFactory = { "ttl-${ids++}" })
        val pending = outbox.enqueueCivilReport("flood", 1.0, 2.0, null, null)
        val doomed = outbox.enqueueCivilReport("medical", 1.0, 2.0, null, null)
        outbox.markQuarantined(doomed.clientEventId, "HTTP 400")
        now = OutboxBackoff.PENDING_TTL_MS + 1
        var snapshot = outbox.snapshot()
        assertThat(snapshot.pending.none { it.clientEventId == pending.clientEventId }).isTrue()
        assertThat(snapshot.quarantined.any { it.clientEventId == doomed.clientEventId }).isTrue()
        now = OutboxBackoff.QUARANTINE_TTL_MS + 1
        snapshot = outbox.snapshot()
        assertThat(snapshot.items).isEmpty()
    }

    @Test
    fun schedulesBackoffAndHonorsDueOrder() = runTest {
        var now = 10_000L
        val outbox = OutboxStore(
            tmp.newFile("due.json").also { it.delete() },
            clock = { now },
            random = Random(0),
            idFactory = { "due-${ids++}" },
        )
        val first = outbox.enqueueCivilReport("flood", 1.0, 2.0, null, null)
        now = 11_000L
        val second = outbox.enqueueCivilDispute("rep-1", null)
        outbox.markRetry(first.clientEventId, "timeout")
        val dueNow = outbox.duePending(now)
        assertThat(dueNow.map { it.clientEventId }).containsExactly(second.clientEventId)
        now += OutboxBackoff.baseDelayMs(1) + 10_000L
        val later = outbox.duePending(now)
        assertThat(later.map { it.clientEventId }).containsExactly(first.clientEventId, second.clientEventId).inOrder()
    }

    @Test
    fun retriesAndDeletesQuarantinedItems() = runTest {
        val outbox = store()
        val item = outbox.enqueueCivilReport("flood", 1.0, 2.0, null, null)
        outbox.markQuarantined(item.clientEventId, "HTTP 422")
        assertThat(outbox.snapshot().quarantined).hasSize(1)
        outbox.retryQuarantined(item.clientEventId)
        assertThat(outbox.snapshot().pending).hasSize(1)
        assertThat(outbox.snapshot().pending.first().state).isEqualTo(OutboxState.PENDING)
        outbox.markQuarantined(item.clientEventId, "HTTP 422")
        outbox.delete(item.clientEventId)
        assertThat(outbox.snapshot().items).isEmpty()
    }

    @Test
    fun resetDueBackoffMakesPendingItemsImmediatelyDue() = runTest {
        var now = 5_000L
        val outbox = OutboxStore(
            tmp.newFile("reset.json").also { it.delete() },
            clock = { now },
            random = Random(2),
            idFactory = { "rst-${ids++}" },
        )
        val item = outbox.enqueueCivilReport("flood", 1.0, 2.0, null, null)
        outbox.markRetry(item.clientEventId, "offline")
        assertThat(outbox.duePending(now)).isEmpty()
        outbox.resetDueBackoff()
        assertThat(outbox.duePending(now).map { it.clientEventId }).containsExactly(item.clientEventId)
    }
}
