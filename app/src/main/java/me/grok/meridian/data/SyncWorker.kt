package me.grok.meridian.data

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import me.grok.meridian.MeridianApplication
import java.io.IOException

class SyncWorker(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext as? MeridianApplication ?: return Result.retry()
        val sync = OutboxSync(app.outbox, app.repository)
        val report = sync.flushDue()
        val nextAt = app.outbox.nextPendingAt()
        if (nextAt != null) {
            val delay = (nextAt - System.currentTimeMillis()).coerceAtLeast(0L)
            NetworkMonitor.enqueueSyncWork(applicationContext, replace = true, delayMs = delay)
        }
        return if (report.stoppedOnNetworkError) Result.retry() else Result.success()
    }
}

data class FlushReport(
    val sent: Int = 0,
    val retried: Int = 0,
    val quarantined: Int = 0,
    val stoppedOnNetworkError: Boolean = false,
    val lastCivil: CivilBoard? = null,
)

class OutboxSync(
    private val store: OutboxStore,
    private val flusher: OutboxFlusher,
    private val clock: () -> Long = { System.currentTimeMillis() },
) {
    suspend fun flushDue(): FlushReport {
        var sent = 0
        var retried = 0
        var quarantined = 0
        var lastCivil: CivilBoard? = null
        val due = store.duePending(clock())
        for (item in due) {
            val outcome = try {
                flusher.flushOutboxItem(item)
            } catch (error: IOException) {
                FlushOutcome.Retry(error.message ?: "Network error")
            } catch (error: Exception) {
                FlushOutcome.Quarantine(error.message ?: "Could not parse the desk response.")
            }
            when (outcome) {
                is FlushOutcome.Sent -> {
                    store.markSent(item.clientEventId)
                    sent += 1
                    if (outcome.civil != null) lastCivil = outcome.civil
                }
                is FlushOutcome.Retry -> {
                    store.markRetry(item.clientEventId, outcome.error)
                    retried += 1
                    return FlushReport(
                        sent = sent,
                        retried = retried,
                        quarantined = quarantined,
                        stoppedOnNetworkError = true,
                        lastCivil = lastCivil,
                    )
                }
                is FlushOutcome.Quarantine -> {
                    store.markQuarantined(item.clientEventId, outcome.error)
                    quarantined += 1
                }
            }
        }
        return FlushReport(sent = sent, retried = retried, quarantined = quarantined, lastCivil = lastCivil)
    }

    suspend fun flushOne(item: OutboxItem): FlushOutcome {
        val outcome = try {
            flusher.flushOutboxItem(item)
        } catch (error: IOException) {
            FlushOutcome.Retry(error.message ?: "Network error")
        } catch (error: Exception) {
            FlushOutcome.Quarantine(error.message ?: "Could not parse the desk response.")
        }
        when (outcome) {
            is FlushOutcome.Sent -> store.markSent(item.clientEventId)
            is FlushOutcome.Retry -> store.markRetry(item.clientEventId, outcome.error)
            is FlushOutcome.Quarantine -> store.markQuarantined(item.clientEventId, outcome.error)
        }
        return outcome
    }
}

fun interface OutboxFlusher {
    suspend fun flushOutboxItem(item: OutboxItem): FlushOutcome
}
