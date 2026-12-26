package com.example.core

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class PermissionStatusLabel(val title: String) {
    GRANTED("Granted"),
    DENIED("Not Granted"),
    DECLARED("Manifest Active"),
    POLICY_DISABLED("Disabled by Policy"),
}

data class PermissionItemState(
    val id: String,
    val title: String,
    val permissionKey: String,
    val description: String,
    val status: PermissionStatusLabel,
    val isRuntimeRequestable: Boolean = false,
)

data class PermissionsSnapshot(
    val microphoneGranted: Boolean,
    val internetGranted: Boolean,
    val networkStateGranted: Boolean,
    val items: List<PermissionItemState>,
)

class PermissionManager(
    private val context: Context,
    private val logRepository: ActivityLogRepository,
) {
    private val _snapshot = MutableStateFlow(buildSnapshot())
    val snapshot: StateFlow<PermissionsSnapshot> = _snapshot.asStateFlow()

    fun isMicrophoneGranted(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED

    fun refresh(): PermissionsSnapshot {
        val next = buildSnapshot()
        _snapshot.value = next
        return next
    }

    fun onMicrophoneResult(granted: Boolean, shouldShowRationale: Boolean) {
        val next = refresh()
        if (granted) {
            logRepository.info(LogCategory.PERMISSION, "Microphone permission granted (RECORD_AUDIO)")
        } else {
            val detail = if (shouldShowRationale) {
                "User denied runtime request; can prompt again."
            } else {
                "Denied (may require opening system App Settings)."
            }
            logRepository.warn(
                LogCategory.PERMISSION,
                "Microphone permission denied (RECORD_AUDIO)",
                detail,
            )
        }
        _snapshot.value = next
    }

    fun openAppSettings() {
        try {
            val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.fromParts("package", context.packageName, null)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            logRepository.info(LogCategory.PERMISSION, "Opened Android app settings screen")
        } catch (e: Exception) {
            logRepository.error(LogCategory.PERMISSION, "Failed to open app settings", e.message)
        }
    }

    private fun isGranted(permission: String): Boolean =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    private fun buildSnapshot(): PermissionsSnapshot {
        val mic = isGranted(Manifest.permission.RECORD_AUDIO)
        val internet = isGranted(Manifest.permission.INTERNET)
        val networkState = isGranted(Manifest.permission.ACCESS_NETWORK_STATE)

        val items = listOf(
            PermissionItemState(
                id = "mic",
                title = "Microphone",
                permissionKey = "android.permission.RECORD_AUDIO",
                description = "Required for SpeechRecognizer tests and authorized NEXA PWA voice capture.",
                status = if (mic) PermissionStatusLabel.GRANTED else PermissionStatusLabel.DENIED,
                isRuntimeRequestable = true,
            ),
            PermissionItemState(
                id = "internet",
                title = "Internet Access",
                permissionKey = "android.permission.INTERNET",
                description = "Install-time permission enabling HTTPS connection to nexa-ai-2405.ai.studio.",
                status = if (internet) PermissionStatusLabel.GRANTED else PermissionStatusLabel.DENIED,
            ),
            PermissionItemState(
                id = "network_state",
                title = "Network State",
                permissionKey = "android.permission.ACCESS_NETWORK_STATE",
                description = "Reads live Wi-Fi / Cellular transport and validation status via ConnectivityManager.",
                status = if (networkState) PermissionStatusLabel.GRANTED else PermissionStatusLabel.DENIED,
            ),
            PermissionItemState(
                id = "queries",
                title = "Scoped App Discovery",
                permissionKey = "<queries> LAUNCHER / TTS / STT",
                description = "Android 15 least-privilege visibility for launchable apps and voice engines (no QUERY_ALL_PACKAGES).",
                status = PermissionStatusLabel.DECLARED,
            ),
            PermissionItemState(
                id = "origin_lock",
                title = "WebView Origin Lock",
                permissionKey = "https://nexa-ai-2405.ai.studio",
                description = "Bridge accepts messages strictly from the pinned HTTPS origin with TLS error rejection.",
                status = PermissionStatusLabel.DECLARED,
            ),
            PermissionItemState(
                id = "accessibility",
                title = "Accessibility Automation",
                permissionKey = "BIND_ACCESSIBILITY_SERVICE",
                description = "Unrestricted screen automation is intentionally excluded from NEXA Engine v1.0.",
                status = PermissionStatusLabel.POLICY_DISABLED,
            ),
        )

        return PermissionsSnapshot(
            microphoneGranted = mic,
            internetGranted = internet,
            networkStateGranted = networkState,
            items = items,
        )
    }
}
