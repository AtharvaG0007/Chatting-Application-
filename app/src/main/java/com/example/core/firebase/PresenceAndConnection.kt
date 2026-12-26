package com.example.core.firebase

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import com.example.data.repository.ProfileRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.concurrent.TimeUnit

enum class PresenceStatus {
    ONLINE,
    RECENT,
    OFFLINE
}

data class PresenceState(
    val status: PresenceStatus,
    val label: String
) {
    val isOnline: Boolean get() = status == PresenceStatus.ONLINE
}

/**
 * Pure-Kotlin lease-based presence evaluation.
 *
 * A user is NEVER shown as "Online" merely because a profile boolean says online=true;
 * they must also have a server-confirmed heartbeat inside [ONLINE_LEASE_MS].
 * Stale sessions from force-stops, crashes, or dropped networks automatically fall back
 * to "Last seen recently" or "Offline".
 */
object PresenceHelper {
    const val HEARTBEAT_INTERVAL_MS = 35_000L
    const val ONLINE_LEASE_MS = 90_000L
    const val RECENT_WINDOW_MS = 10 * 60_000L

    fun evaluate(
        onlineFlag: Boolean,
        lastHeartbeatAtMs: Long,
        lastSeenAtMs: Long,
        nowMs: Long = System.currentTimeMillis()
    ): PresenceState {
        val effectiveHeartbeatMs = when {
            lastHeartbeatAtMs > 0L -> lastHeartbeatAtMs
            else -> lastSeenAtMs
        }
        val effectiveSeenMs = maxOf(lastHeartbeatAtMs, lastSeenAtMs)

        if (onlineFlag && effectiveHeartbeatMs > 0L) {
            val ageMs = (nowMs - effectiveHeartbeatMs).coerceAtLeast(0L)
            if (ageMs <= ONLINE_LEASE_MS) {
                return PresenceState(PresenceStatus.ONLINE, "Online")
            }
        }

        if (effectiveSeenMs <= 0L) {
            return PresenceState(PresenceStatus.OFFLINE, "Offline")
        }

        val ageMs = (nowMs - effectiveSeenMs).coerceAtLeast(0L)
        if (ageMs <= RECENT_WINDOW_MS) {
            return PresenceState(PresenceStatus.RECENT, "Last seen recently")
        }

        val mins = TimeUnit.MILLISECONDS.toMinutes(ageMs)
        val hours = TimeUnit.MILLISECONDS.toHours(ageMs)
        val label = when {
            mins < 60 -> "Offline • ${mins}m ago"
            hours < 24 -> "Offline • ${hours}h ago"
            else -> {
                val formatted = SimpleDateFormat("MMM d", Locale.getDefault()).format(Date(effectiveSeenMs))
                "Offline • $formatted"
            }
        }
        return PresenceState(PresenceStatus.OFFLINE, label)
    }

    fun isCurrentlyOnline(
        onlineFlag: Boolean,
        lastHeartbeatAtMs: Long,
        lastSeenAtMs: Long,
        nowMs: Long = System.currentTimeMillis()
    ): Boolean = evaluate(onlineFlag, lastHeartbeatAtMs, lastSeenAtMs, nowMs).isOnline
}

/**
 * Pure-Kotlin multi-device session evaluator.
 * Account stays online as long as AT LEAST ONE device session is active with a fresh heartbeat
 * inside [PresenceHelper.ONLINE_LEASE_MS], so Device A going to background/signing out never
 * falsely marks Device B offline.
 */
object PresenceSessionResolver {
    data class SessionSnapshot(
        val sessionId: String,
        val active: Boolean,
        val lastHeartbeatAtMs: Long
    )

    fun hasOtherActiveSession(
        sessions: List<SessionSnapshot>,
        excludingSessionId: String,
        nowMs: Long = System.currentTimeMillis(),
        leaseMs: Long = PresenceHelper.ONLINE_LEASE_MS
    ): Boolean = sessions.any { session ->
        session.sessionId != excludingSessionId &&
            session.active &&
            session.lastHeartbeatAtMs > 0L &&
            (nowMs - session.lastHeartbeatAtMs).coerceAtLeast(0L) <= leaseMs
    }

    fun isAccountOnline(
        sessions: List<SessionSnapshot>,
        nowMs: Long = System.currentTimeMillis(),
        leaseMs: Long = PresenceHelper.ONLINE_LEASE_MS
    ): Boolean = hasOtherActiveSession(sessions, excludingSessionId = "", nowMs = nowMs, leaseMs = leaseMs)
}

enum class ConnectionStatus(val label: String) {
    CONNECTING("Connecting..."),
    CONNECTED("Connected"),
    RECONNECTING("Reconnecting..."),
    OFFLINE("Offline")
}

object ConnectionStateResolver {
    fun resolve(
        hasNetwork: Boolean,
        hasReceivedServerSnapshot: Boolean,
        hasListenerError: Boolean,
        wasConnectedBefore: Boolean
    ): ConnectionStatus = when {
        !hasNetwork -> ConnectionStatus.OFFLINE
        hasListenerError -> if (wasConnectedBefore) ConnectionStatus.RECONNECTING else ConnectionStatus.OFFLINE
        hasReceivedServerSnapshot -> ConnectionStatus.CONNECTED
        wasConnectedBefore -> ConnectionStatus.RECONNECTING
        else -> ConnectionStatus.CONNECTING
    }
}

/**
 * Lightweight ConnectivityManager callback flow (requires ACCESS_NETWORK_STATE,
 * already declared in AndroidManifest.xml).
 */
class NetworkMonitor(context: Context) {
    private val connectivityManager =
        context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager

    fun isCurrentlyConnected(): Boolean {
        val cm = connectivityManager ?: return true
        val active = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(active) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }

    val isConnected: Flow<Boolean> = callbackFlow {
        val cm = connectivityManager
        if (cm == null) {
            trySend(true)
            awaitClose { }
            return@callbackFlow
        }

        val emitCurrent = {
            trySend(isCurrentlyConnected())
            Unit
        }

        emitCurrent()

        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) = emitCurrent()
            override fun onLost(network: Network) = emitCurrent()
            override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) = emitCurrent()
        }

        val request = NetworkRequest.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .build()

        runCatching { cm.registerNetworkCallback(request, callback) }
        awaitClose {
            runCatching { cm.unregisterNetworkCallback(callback) }
        }
    }.distinctUntilChanged()
}

/**
 * Manages a unique foreground session lease for the current device so:
 * - Multiple devices signed into the same account don't blindly mark each other offline.
 * - Backgrounding or signing out releases ONLY this device's activeSessionId atomically.
 * - Force-stop / crash / network drop expires cleanly after [PresenceHelper.ONLINE_LEASE_MS].
 */
object PresenceSessionController {
    val sessionId: String = "s_${UUID.randomUUID().toString().replace("-", "").take(24)}"
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var heartbeatJob: Job? = null
    @Volatile
    private var activeUserId: String? = null
    @Volatile
    private var activeRepo: ProfileRepository? = null

    fun startForegroundSession(
        userId: String,
        profileRepository: ProfileRepository,
        networkMonitor: NetworkMonitor
    ) {
        if (activeUserId == userId && heartbeatJob?.isActive == true) return
        heartbeatJob?.cancel()
        activeUserId = userId
        activeRepo = profileRepository

        heartbeatJob = appScope.launch {
            while (isActive) {
                if (networkMonitor.isCurrentlyConnected()) {
                    profileRepository.heartbeatPresence(sessionId)
                }
                delay(PresenceHelper.HEARTBEAT_INTERVAL_MS)
            }
        }
    }

    fun stopForegroundSession(releaseOnlineFlag: Boolean = true) {
        heartbeatJob?.cancel()
        heartbeatJob = null
        val repo = activeRepo
        if (releaseOnlineFlag && repo != null) {
            appScope.launch {
                withContext(NonCancellable) {
                    repo.releasePresence(sessionId)
                }
            }
        }
        activeUserId = null
    }

    fun releaseNowAndClear(profileRepository: ProfileRepository) {
        heartbeatJob?.cancel()
        heartbeatJob = null
        activeUserId = null
        activeRepo = null
    }

    suspend fun releaseBeforeSignOut(profileRepository: ProfileRepository) {
        heartbeatJob?.cancel()
        heartbeatJob = null
        activeUserId = null
        activeRepo = null
        withContext(NonCancellable) {
            profileRepository.releasePresence(sessionId)
        }
    }

    fun runNonCancellableCleanup(block: suspend () -> Unit) {
        appScope.launch {
            withContext(NonCancellable) {
                runCatching { block() }
            }
        }
    }
}
