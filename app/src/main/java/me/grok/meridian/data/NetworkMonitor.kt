package me.grok.meridian.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.util.concurrent.TimeUnit

class NetworkMonitor(
    context: Context,
    private val outbox: OutboxStore,
) {
    private val appContext = context.applicationContext
    private val connectivity = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var started = false

    private val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            maybeSync(connectivity.getNetworkCapabilities(network))
        }

        override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
            maybeSync(networkCapabilities)
        }
    }

    fun start() {
        if (started) return
        started = true
        connectivity.registerDefaultNetworkCallback(callback)
        if (isValidated()) {
            onValidatedReconnect()
        }
    }

    fun requestSync(replace: Boolean = false, delayMs: Long = 0L) {
        enqueueSyncWork(appContext, replace = replace, delayMs = delayMs)
    }

    private fun maybeSync(capabilities: NetworkCapabilities?) {
        if (capabilities?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true) {
            onValidatedReconnect()
        }
    }

    private fun onValidatedReconnect() {
        scope.launch {
            outbox.resetDueBackoff()
            enqueueSyncWork(appContext, replace = true)
        }
    }

    private fun isValidated(): Boolean {
        val network = connectivity.activeNetwork ?: return false
        val capabilities = connectivity.getNetworkCapabilities(network) ?: return false
        return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }

    companion object {
        const val UNIQUE_WORK = "meridian-outbox-sync"

        fun enqueueSyncWork(context: Context, replace: Boolean = false, delayMs: Long = 0L) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            val request = OneTimeWorkRequestBuilder<SyncWorker>()
                .setConstraints(constraints)
                .setInitialDelay(delayMs.coerceAtLeast(0L), TimeUnit.MILLISECONDS)
                .build()
            WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(
                UNIQUE_WORK,
                if (replace) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.KEEP,
                request,
            )
        }
    }
}
