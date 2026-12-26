package com.example.core

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Build
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class NetworkTransport(val displayLabel: String) {
    WIFI("Wi-Fi"),
    CELLULAR("Cellular"),
    ETHERNET("Ethernet"),
    VPN("VPN"),
    OTHER("Connected"),
    OFFLINE("Offline"),
}

data class ConnectionSnapshot(
    val isConnected: Boolean,
    val isValidated: Boolean,
    val isMetered: Boolean,
    val transport: NetworkTransport,
    val updatedAtMs: Long = System.currentTimeMillis(),
)

data class DeviceProfile(
    val manufacturer: String,
    val model: String,
    val androidRelease: String,
    val sdkInt: Int,
    val packageName: String,
    val appVersionName: String,
    val webViewPackage: String,
)

class DeviceMonitor(
    private val context: Context,
    private val logRepository: ActivityLogRepository,
) {
    private val connectivityManager =
        context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager

    private val _connectionState = MutableStateFlow(readCurrentConnection())
    val connectionState: StateFlow<ConnectionSnapshot> = _connectionState.asStateFlow()

    private var callbackRegistered = false

    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            updateConnectionState("Network interface available")
        }

        override fun onLost(network: Network) {
            updateConnectionState("Network connection lost")
        }

        override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
            val snapshot = snapshotFromCapabilities(networkCapabilities)
            val previous = _connectionState.value
            if (snapshot.isConnected != previous.isConnected ||
                snapshot.transport != previous.transport ||
                snapshot.isValidated != previous.isValidated
            ) {
                _connectionState.value = snapshot
                logRepository.info(
                    LogCategory.NETWORK,
                    "Connectivity updated: ${snapshot.transport.displayLabel}",
                    "connected=${snapshot.isConnected}, validated=${snapshot.isValidated}, metered=${snapshot.isMetered}",
                )
            }
        }
    }

    fun start() {
        if (callbackRegistered) return
        val manager = connectivityManager ?: run {
            logRepository.warn(LogCategory.NETWORK, "ConnectivityManager unavailable")
            return
        }
        try {
            manager.registerDefaultNetworkCallback(networkCallback)
            callbackRegistered = true
            _connectionState.value = readCurrentConnection()
        } catch (e: SecurityException) {
            logRepository.error(LogCategory.NETWORK, "Failed to register network callback", e.message)
        } catch (e: RuntimeException) {
            logRepository.error(LogCategory.NETWORK, "Network callback error", e.message)
        }
    }

    fun stop() {
        if (!callbackRegistered) return
        try {
            connectivityManager?.unregisterNetworkCallback(networkCallback)
        } catch (_: RuntimeException) {
            // Already unregistered by system
        } finally {
            callbackRegistered = false
        }
    }

    fun refreshNow(): ConnectionSnapshot {
        val snapshot = readCurrentConnection()
        _connectionState.value = snapshot
        return snapshot
    }

    fun readDeviceProfile(): DeviceProfile {
        val versionName = try {
            val pkgInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageInfo(
                    context.packageName,
                    android.content.pm.PackageManager.PackageInfoFlags.of(0),
                )
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageInfo(context.packageName, 0)
            }
            pkgInfo.versionName ?: "1.0"
        } catch (_: Exception) {
            "1.0"
        }

        val webViewInfo = "System WebView (on demand)"

        return DeviceProfile(
            manufacturer = Build.MANUFACTURER.replaceFirstChar { it.uppercase() },
            model = Build.MODEL,
            androidRelease = Build.VERSION.RELEASE ?: "Unknown",
            sdkInt = Build.VERSION.SDK_INT,
            packageName = context.packageName,
            appVersionName = versionName,
            webViewPackage = webViewInfo,
        )
    }

    private fun updateConnectionState(reason: String) {
        val next = readCurrentConnection()
        _connectionState.value = next
        logRepository.info(
            LogCategory.NETWORK,
            "$reason → ${next.transport.displayLabel}",
            "validated=${next.isValidated}, metered=${next.isMetered}",
        )
    }

    private fun readCurrentConnection(): ConnectionSnapshot {
        val manager = connectivityManager ?: return ConnectionSnapshot(
            isConnected = false,
            isValidated = false,
            isMetered = false,
            transport = NetworkTransport.OFFLINE,
        )
        return try {
            val activeNetwork = manager.activeNetwork ?: return ConnectionSnapshot(
                isConnected = false,
                isValidated = false,
                isMetered = false,
                transport = NetworkTransport.OFFLINE,
            )
            val capabilities = manager.getNetworkCapabilities(activeNetwork)
                ?: return ConnectionSnapshot(
                    isConnected = false,
                    isValidated = false,
                    isMetered = false,
                    transport = NetworkTransport.OFFLINE,
                )
            snapshotFromCapabilities(capabilities)
        } catch (_: Exception) {
            ConnectionSnapshot(
                isConnected = false,
                isValidated = false,
                isMetered = false,
                transport = NetworkTransport.OFFLINE,
            )
        }
    }

    private fun snapshotFromCapabilities(capabilities: NetworkCapabilities): ConnectionSnapshot {
        val hasInternet = capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        val isValidated = capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        val isMetered = !capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
        val transport = when {
            !hasInternet -> NetworkTransport.OFFLINE
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> NetworkTransport.WIFI
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> NetworkTransport.CELLULAR
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> NetworkTransport.ETHERNET
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> NetworkTransport.VPN
            else -> NetworkTransport.OTHER
        }
        return ConnectionSnapshot(
            isConnected = hasInternet,
            isValidated = isValidated,
            isMetered = isMetered,
            transport = transport,
        )
    }
}
