package me.grok.meridian.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.UUID
import kotlin.random.Random

class OutboxStore(
    private val storageFile: File,
    private val clock: () -> Long = { System.currentTimeMillis() },
    private val random: Random = Random.Default,
    private val idFactory: () -> String = { UUID.randomUUID().toString() },
) {
    constructor(context: Context) : this(File(context.filesDir, FILE_NAME))

    private val mutex = Mutex()
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = false
    }
    private val _updates = MutableStateFlow(OutboxSnapshot())
    val updates: StateFlow<OutboxSnapshot> = _updates.asStateFlow()

    init {
        storageFile.parentFile?.mkdirs()
        _updates.value = OutboxSnapshot(readUnlocked())
    }

    suspend fun snapshot(): OutboxSnapshot = mutex.withLock {
        val items = prune(readUnlocked())
        persist(items)
        OutboxSnapshot(items)
    }

    suspend fun enqueueCivilReport(
        category: String,
        lat: Double,
        lon: Double,
        note: String?,
        token: String?,
        observedAtEpochMs: Long = clock(),
    ): OutboxItem = enqueue(
        OutboxItem(
            clientEventId = idFactory(),
            kind = OutboxKind.CIVIL_REPORT,
            createdAtEpochMs = clock(),
            observedAtEpochMs = observedAtEpochMs,
            nextAttemptAtEpochMs = clock(),
            civil = CivilOutbox(
                category = category,
                lat = lat,
                lon = lon,
                note = note?.ifBlank { null },
                token = token,
            ),
        ),
    )

    suspend fun enqueueCivilDispute(
        reportId: String,
        token: String?,
        observedAtEpochMs: Long = clock(),
    ): OutboxItem = enqueue(
        OutboxItem(
            clientEventId = idFactory(),
            kind = OutboxKind.CIVIL_DISPUTE,
            createdAtEpochMs = clock(),
            observedAtEpochMs = observedAtEpochMs,
            nextAttemptAtEpochMs = clock(),
            civil = CivilOutbox(reportId = reportId, token = token),
        ),
    )

    suspend fun enqueueMr1(pass: RadioPass, observedAtEpochMs: Long = clock()): OutboxItem = enqueue(
        OutboxItem(
            clientEventId = idFactory(),
            kind = OutboxKind.MR1_PASS,
            createdAtEpochMs = clock(),
            observedAtEpochMs = observedAtEpochMs,
            nextAttemptAtEpochMs = clock(),
            mr1 = Mr1Outbox(
                packet = pass.packet,
                category = pass.category,
                lat = pass.lat,
                lon = pass.lon,
                note = pass.note,
            ),
        ),
    )

    suspend fun enqueueMesh(mesh: MeshOutbox): OutboxItem = mutex.withLock {
        val now = clock()
        val items = prune(readUnlocked()).toMutableList()
        val existingIndex = items.indexOfFirst {
            it.kind == OutboxKind.MESH_POSITION &&
                it.state == OutboxState.PENDING &&
                it.mesh?.nodeId == mesh.nodeId
        }
        val item = if (existingIndex >= 0) {
            val existing = items[existingIndex]
            val existingObserved = existing.mesh?.observedAtEpochMs ?: existing.observedAtEpochMs
            if (mesh.observedAtEpochMs < existingObserved) {
                existing
            } else {
                existing.copy(
                    observedAtEpochMs = mesh.observedAtEpochMs,
                    mesh = mesh,
                    lastError = existing.lastError,
                ).also { items[existingIndex] = it }
            }
        } else {
            OutboxItem(
                clientEventId = idFactory(),
                kind = OutboxKind.MESH_POSITION,
                createdAtEpochMs = now,
                observedAtEpochMs = mesh.observedAtEpochMs,
                nextAttemptAtEpochMs = now,
                mesh = mesh,
            ).also { items += it }
        }
        persist(enforceCap(items))
        item
    }

    suspend fun duePending(now: Long = clock()): List<OutboxItem> = mutex.withLock {
        prune(readUnlocked())
            .filter { it.state == OutboxState.PENDING && it.nextAttemptAtEpochMs <= now }
            .sortedBy { it.createdAtEpochMs }
    }

    suspend fun markSent(clientEventId: String) = mutex.withLock {
        persist(prune(readUnlocked()).filterNot { it.clientEventId == clientEventId })
    }

    suspend fun markRetry(clientEventId: String, error: String) = mutex.withLock {
        val items = prune(readUnlocked()).map { item ->
            if (item.clientEventId != clientEventId) item
            else {
                val attempts = item.attempts + 1
                val delay = OutboxBackoff.delayMs(attempts, 0.8 + random.nextDouble() * 0.4)
                item.copy(
                    attempts = attempts,
                    nextAttemptAtEpochMs = clock() + delay,
                    lastError = error,
                    state = OutboxState.PENDING,
                )
            }
        }
        persist(items)
    }

    suspend fun markQuarantined(clientEventId: String, error: String) = mutex.withLock {
        val items = prune(readUnlocked()).map { item ->
            if (item.clientEventId != clientEventId) item
            else item.copy(
                state = OutboxState.QUARANTINED,
                lastError = error,
                attempts = item.attempts + 1,
            )
        }
        persist(items)
    }

    suspend fun retryQuarantined(clientEventId: String) = mutex.withLock {
        val items = prune(readUnlocked()).map { item ->
            if (item.clientEventId != clientEventId || item.state != OutboxState.QUARANTINED) item
            else item.copy(
                state = OutboxState.PENDING,
                nextAttemptAtEpochMs = clock(),
                lastError = null,
            )
        }
        persist(enforceCap(items))
    }

    suspend fun delete(clientEventId: String) = mutex.withLock {
        persist(prune(readUnlocked()).filterNot { it.clientEventId == clientEventId })
    }

    suspend fun resetDueBackoff() = mutex.withLock {
        val now = clock()
        val items = prune(readUnlocked()).map { item ->
            if (item.state == OutboxState.PENDING) item.copy(nextAttemptAtEpochMs = now) else item
        }
        persist(items)
    }

    suspend fun nextPendingAt(): Long? = mutex.withLock {
        prune(readUnlocked())
            .filter { it.state == OutboxState.PENDING }
            .minOfOrNull { it.nextAttemptAtEpochMs }
    }

    private suspend fun enqueue(item: OutboxItem): OutboxItem = mutex.withLock {
        val items = prune(readUnlocked()) + item
        persist(enforceCap(items))
        item
    }

    private fun prune(items: List<OutboxItem>): List<OutboxItem> {
        val now = clock()
        return items.filter { item ->
            val age = now - item.createdAtEpochMs
            when (item.state) {
                OutboxState.PENDING -> age <= OutboxBackoff.PENDING_TTL_MS
                OutboxState.QUARANTINED -> age <= OutboxBackoff.QUARANTINE_TTL_MS
            }
        }
    }

    private fun enforceCap(items: List<OutboxItem>): List<OutboxItem> {
        val next = items.toMutableList()
        fun pendingCount() = next.count { it.state == OutboxState.PENDING }
        while (pendingCount() > OutboxBackoff.MAX_PENDING) {
            val oldestMesh = next
                .filter { it.state == OutboxState.PENDING && it.kind == OutboxKind.MESH_POSITION }
                .minByOrNull { it.createdAtEpochMs }
            if (oldestMesh != null) {
                next.removeAll { it.clientEventId == oldestMesh.clientEventId }
                continue
            }
            val oldestQuarantine = next
                .filter { it.state == OutboxState.QUARANTINED }
                .minByOrNull { it.createdAtEpochMs }
            if (oldestQuarantine != null) {
                next.removeAll { it.clientEventId == oldestQuarantine.clientEventId }
                continue
            }
            // Never silently drop pending Civil or MR1 items.
            break
        }
        return next
    }

    private fun persist(items: List<OutboxItem>) {
        val encoded = json.encodeToString(OutboxFile(items))
        val parent = storageFile.parentFile ?: File(".")
        parent.mkdirs()
        val tmp = File(parent, "${storageFile.name}.tmp")
        tmp.writeText(encoded)
        try {
            Files.move(
                tmp.toPath(),
                storageFile.toPath(),
                StandardCopyOption.ATOMIC_MOVE,
                StandardCopyOption.REPLACE_EXISTING,
            )
        } catch (_: AtomicMoveNotSupportedException) {
            Files.move(
                tmp.toPath(),
                storageFile.toPath(),
                StandardCopyOption.REPLACE_EXISTING,
            )
        }
        _updates.value = OutboxSnapshot(items)
    }

    private fun readUnlocked(): List<OutboxItem> {
        if (!storageFile.exists()) return emptyList()
        return runCatching {
            json.decodeFromString<OutboxFile>(storageFile.readText()).items
        }.getOrDefault(emptyList())
    }

    companion object {
        const val FILE_NAME = "outbox.json"
    }
}

fun OutboxItem.toPendingCivilReport(): CivilReport? {
    val lat: Double?
    val lon: Double?
    val category: String
    val note: String?
    when (kind) {
        OutboxKind.CIVIL_REPORT -> {
            val civil = this.civil ?: return null
            lat = civil.lat
            lon = civil.lon
            category = civil.category ?: "other"
            note = civil.note
        }
        OutboxKind.MR1_PASS -> {
            val mr1 = this.mr1 ?: return null
            lat = mr1.lat
            lon = mr1.lon
            category = mr1.category
            note = mr1.note ?: mr1.packet
        }
        else -> return null
    }
    return CivilReport(
        id = pendingReportId(clientEventId),
        category = category,
        status = "pending",
        own = true,
        county_name = "Waiting to sync",
        note = note,
        created_at = "",
        lat = lat,
        lon = lon,
        pendingSync = true,
    )
}

fun pendingReportId(clientEventId: String): String = "pending-$clientEventId"
