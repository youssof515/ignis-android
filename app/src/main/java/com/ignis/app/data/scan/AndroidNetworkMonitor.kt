package com.ignis.app.data.scan

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import com.ignis.app.domain.repository.NetworkMonitor
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Online = the default network says it has internet. Airplane mode / no Wi-Fi and no data = offline.
 * One callback for the whole app (a singleton), so screens only read [isOnline].
 */
@Singleton
class AndroidNetworkMonitor @Inject constructor(
    @ApplicationContext context: Context,
) : NetworkMonitor {
    private val manager = context.getSystemService(ConnectivityManager::class.java)
    private val state = MutableStateFlow(current())
    override val isOnline: StateFlow<Boolean> = state.asStateFlow()

    init {
        runCatching {
            manager?.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
                override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
                    state.value = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                }

                // Not current(): while onLost runs, activeNetwork can still be the lost network (seen on
                // the A12 in airplane mode). A new default network always reports itself through
                // onCapabilitiesChanged (API 26+), which turns this back on.
                override fun onLost(network: Network) {
                    state.value = false
                }

                override fun onUnavailable() {
                    state.value = false
                }
            })
        }
    }

    private fun current(): Boolean {
        val m = manager ?: return true
        val caps = runCatching { m.getNetworkCapabilities(m.activeNetwork) }.getOrNull() ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }
}
