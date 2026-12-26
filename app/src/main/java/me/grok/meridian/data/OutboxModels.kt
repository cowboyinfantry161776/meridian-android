package me.grok.meridian.data

import kotlinx.serialization.Serializable

@Serializable
enum class OutboxKind {
    CIVIL_REPORT,
    CIVIL_DISPUTE,
    MR1_PASS,
    MESH_POSITION,
}

@Serializable
enum class OutboxState {
    PENDING,
    QUARANTINED,
}

@Serializable
data class CivilOutbox(
    val category: String? = null,
    val lat: Double? = null,
    val lon: Double? = null,
    val note: String? = null,
    val reportId: String? = null,
    val token: String? = null,
)

@Serializable
data class Mr1Outbox(
    val packet: String,
    val category: String,
    val lat: Double,
    val lon: Double,
    val note: String? = null,
)

@Serializable
data class MeshOutbox(
    val nodeId: String,
    val lat: Double,
    val lon: Double,
    val observedAtEpochMs: Long,
    val altitudeM: Double? = null,
    val note: String? = null,
)

@Serializable
data class OutboxItem(
    val clientEventId: String,
    val kind: OutboxKind,
    val createdAtEpochMs: Long,
    val observedAtEpochMs: Long,
    val attempts: Int = 0,
    val nextAttemptAtEpochMs: Long = 0L,
    val state: OutboxState = OutboxState.PENDING,
    val lastError: String? = null,
    val civil: CivilOutbox? = null,
    val mr1: Mr1Outbox? = null,
    val mesh: MeshOutbox? = null,
)

@Serializable
data class OutboxFile(
    val items: List<OutboxItem> = emptyList(),
)

data class OutboxSnapshot(
    val items: List<OutboxItem> = emptyList(),
) {
    val pending: List<OutboxItem> get() = items.filter { it.state == OutboxState.PENDING }
    val quarantined: List<OutboxItem> get() = items.filter { it.state == OutboxState.QUARANTINED }
    val pendingCount: Int get() = pending.size
    val quarantinedCount: Int get() = quarantined.size
}

sealed class FlushOutcome {
    data class Sent(val civil: CivilBoard? = null) : FlushOutcome()
    data class Retry(val error: String, val status: Int? = null) : FlushOutcome()
    data class Quarantine(val error: String, val status: Int? = null) : FlushOutcome()
}

object OutboxBackoff {
    const val PENDING_TTL_MS = 14L * 24 * 60 * 60 * 1000
    const val QUARANTINE_TTL_MS = 30L * 24 * 60 * 60 * 1000
    const val MAX_PENDING = 500

    fun baseDelayMs(attempts: Int): Long = when {
        attempts <= 1 -> 30_000L
        attempts == 2 -> 2 * 60_000L
        attempts == 3 -> 10 * 60_000L
        else -> 30 * 60_000L
    }

    fun delayMs(attempts: Int, jitter: Double): Long {
        val clamped = jitter.coerceIn(0.8, 1.2)
        return (baseDelayMs(attempts) * clamped).toLong().coerceAtLeast(1L)
    }

    fun classifyStatus(status: Int): FlushOutcome? = when (status) {
        in 200..299 -> null
        408, 429 -> FlushOutcome.Retry("HTTP $status", status)
        in 500..599 -> FlushOutcome.Retry("HTTP $status", status)
        400, 401, 403, 404, 413, 422 -> FlushOutcome.Quarantine("HTTP $status", status)
        in 400..499 -> FlushOutcome.Quarantine("HTTP $status", status)
        else -> FlushOutcome.Retry("HTTP $status", status)
    }
}
