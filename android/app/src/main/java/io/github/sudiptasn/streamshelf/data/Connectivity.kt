package io.github.sudiptasn.streamshelf.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

/** is there a network with internet access. */
object Connectivity {
    /** The network in use. [metered]: it costs money by the byte (mobile data, a phone's hotspot). */
    data class State(val online: Boolean, val metered: Boolean)

    internal val OFFLINE = State(online = false, metered = false)

    private val _networkKey = MutableStateFlow(0L)
    /** Monotonic counter incremented whenever the validated active network changes or connectivity transitions. */
    val networkKey: StateFlow<Long> = _networkKey.asStateFlow()

    internal class NetworkKeyTracker {
        private var lastOnline: Boolean? = null
        private var lastValidatedId: Long? = null

        @Synchronized
        fun record(online: Boolean, networkId: Long?): Boolean {
            val prevOnline = lastOnline
            val prevId = lastValidatedId
            lastOnline = online
            if (online && networkId != null) lastValidatedId = networkId
            else if (!online) lastValidatedId = null

            if (prevOnline == null) return false
            return prevOnline != online || (online && networkId != null && prevId != null && prevId != networkId)
        }
    }

    private val tracker = NetworkKeyTracker()

    /** True if the device has a validated network with internet access right now. */
    fun isOnline(context: Context): Boolean = state(context).online

    /** True if that network is a metered one. */
    fun isMetered(context: Context): Boolean = state(context).metered

    fun state(context: Context): State {
        val cm = context.getSystemService(ConnectivityManager::class.java) ?: return State(online = true, metered = false)
        val active = cm.activeNetwork ?: return OFFLINE
        val caps = cm.getNetworkCapabilities(active) ?: return OFFLINE
        return stateOf(caps)
    }

    internal fun evaluateState(hasInternet: Boolean, isValidated: Boolean, isNotMetered: Boolean): State {
        val online = hasInternet && isValidated
        return State(online = online, metered = online && !isNotMetered)
    }

    internal fun stateOnLost(lostId: Long, activeId: Long?, activeState: State): State =
        if (activeId == null || activeId == lostId) OFFLINE else activeState

    private fun stateOf(caps: NetworkCapabilities): State = evaluateState(
        hasInternet = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET),
        isValidated = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED),
        isNotMetered = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED),
    )

    private fun updateKey(online: Boolean, network: Network?) {
        if (tracker.record(online, network?.networkHandle)) {
            _networkKey.update { it + 1L }
        }
    }

    /** Emits whether there is a connection now, then every change. */
    fun observe(context: Context): Flow<Boolean> = observeState(context).map { it.online }.distinctUntilChanged()

    /** Emits the current state, then every change. */
    fun observeState(context: Context): Flow<State> = callbackFlow {
        val app = context.applicationContext
        val cm = app.getSystemService(ConnectivityManager::class.java)
        if (cm == null) {
            val s = state(app)
            updateKey(s.online, null)
            trySend(s)
            awaitClose { }
            return@callbackFlow
        }

        fun emitActive() {
            val active = cm.activeNetwork
            val s = active?.let { cm.getNetworkCapabilities(it)?.let(::stateOf) } ?: OFFLINE
            updateKey(s.online, active)
            trySend(s)
        }

        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                emitActive()
            }

            override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
                val active = cm.activeNetwork
                if (active == null || active == network) {
                    val s = stateOf(caps)
                    updateKey(s.online, network)
                    trySend(s)
                } else {
                    emitActive()
                }
            }

            override fun onLost(network: Network) {
                val active = cm.activeNetwork
                val activeState = active?.takeIf { it != network }?.let { cm.getNetworkCapabilities(it)?.let(::stateOf) } ?: OFFLINE
                val next = stateOnLost(network.networkHandle, active?.networkHandle, activeState)
                updateKey(next.online, active?.takeIf { next.online })
                trySend(next)
            }
        }
        emitActive()
        val registered = runCatching { cm.registerDefaultNetworkCallback(callback) }.isSuccess
        awaitClose { if (registered) runCatching { cm.unregisterNetworkCallback(callback) } }
    }.conflate().distinctUntilChanged()
}
