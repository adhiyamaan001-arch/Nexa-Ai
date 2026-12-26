package com.example.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.apps.AppDiscoveryRepository
import com.example.apps.AppLaunchResult
import com.example.apps.InstalledAppInfo
import com.example.bridge.BridgeActionSpec
import com.example.bridge.BridgeConfig
import com.example.bridge.BridgeTrafficRecord
import com.example.bridge.NexaWebBridge
import com.example.core.ActivityLogEntry
import com.example.core.ActivityLogRepository
import com.example.core.ConnectionSnapshot
import com.example.core.DeviceProfile
import com.example.core.LogCategory
import com.example.core.LogSeverity
import com.example.core.NexaAppContainer
import com.example.core.PermissionsSnapshot
import com.example.voice.SttStartResult
import com.example.voice.SttState
import com.example.voice.TtsSpeakResult
import com.example.voice.TtsState
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONObject

enum class NexaDestination(val route: String) {
    HOME("home"),
    ASSISTANT("assistant"),
    APPS("apps"),
    CONSOLE("console"),
}

enum class ConsoleTab {
    VOICE,
    PERMISSIONS,
    LOGS,
}

enum class AppFilter {
    ALL,
    USER,
    SYSTEM,
}

data class AppsUiState(
    val isLoading: Boolean = false,
    val apps: List<InstalledAppInfo> = emptyList(),
    val query: String = "",
    val filter: AppFilter = AppFilter.ALL,
) {
    val visibleApps: List<InstalledAppInfo>
        get() {
            val q = query.trim().lowercase()
            return apps.filter { app ->
                val matchesFilter = when (filter) {
                    AppFilter.ALL -> true
                    AppFilter.USER -> !app.isSystemApp
                    AppFilter.SYSTEM -> app.isSystemApp
                }
                val matchesQuery = q.isEmpty() ||
                    app.label.lowercase().contains(q) ||
                    app.packageName.lowercase().contains(q)
                matchesFilter && matchesQuery
            }
        }
}

data class WebViewUiState(
    val currentUrl: String = BridgeConfig.PWA_URL,
    val pageTitle: String = "NEXA AI",
    val progress: Int = 0,
    val isLoading: Boolean = false,
    val isOriginTrusted: Boolean = true,
    val errorBanner: String? = null,
    val blockedAttemptUrl: String? = null,
    val canGoBack: Boolean = false,
    val engineLabel: String = "System WebView (on demand)",
)

class NexaViewModel(
    val container: NexaAppContainer,
) : ViewModel() {

    val connectionState: StateFlow<ConnectionSnapshot> = container.deviceMonitor.connectionState
    val permissionsState: StateFlow<PermissionsSnapshot> = container.permissionManager.snapshot
    val logEntries: StateFlow<List<ActivityLogEntry>> = container.logRepository.entries
    val ttsState: StateFlow<TtsState> = container.ttsEngine.state
    val sttState: StateFlow<SttState> = container.sttEngine.state
    val bridgeTraffic: StateFlow<List<BridgeTrafficRecord>> = container.webBridge.recentTraffic
    val bridgeAttached: StateFlow<Boolean> = container.webBridge.isAttached

    val deviceProfile: DeviceProfile = container.deviceMonitor.readDeviceProfile()
    val registeredActions: List<BridgeActionSpec> = container.webBridge.listActions()
    val webBridge: NexaWebBridge = container.webBridge
    val logRepository: ActivityLogRepository = container.logRepository
    val appDiscoveryRepository: AppDiscoveryRepository = container.appDiscoveryRepository

    private val _selectedDestination = MutableStateFlow(NexaDestination.HOME)
    val selectedDestination: StateFlow<NexaDestination> = _selectedDestination.asStateFlow()

    private val _selectedConsoleTab = MutableStateFlow(ConsoleTab.VOICE)
    val selectedConsoleTab: StateFlow<ConsoleTab> = _selectedConsoleTab.asStateFlow()

    private val _appsState = MutableStateFlow(AppsUiState())
    val appsState: StateFlow<AppsUiState> = _appsState.asStateFlow()

    private val _webViewState = MutableStateFlow(WebViewUiState())
    val webViewState: StateFlow<WebViewUiState> = _webViewState.asStateFlow()

    private val _logSeverityFilter = MutableStateFlow<LogSeverity?>(null)
    val logSeverityFilter: StateFlow<LogSeverity?> = _logSeverityFilter.asStateFlow()

    private val _snackbarMessages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val snackbarMessages: SharedFlow<String> = _snackbarMessages.asSharedFlow()

    init {
        refreshInstalledApps()
    }

    fun navigateTo(destination: NexaDestination, consoleTab: ConsoleTab? = null) {
        _selectedDestination.value = destination
        if (consoleTab != null) {
            _selectedConsoleTab.value = consoleTab
        }
        if (destination == NexaDestination.APPS && _appsState.value.apps.isEmpty()) {
            refreshInstalledApps()
        }
        if (destination == NexaDestination.CONSOLE) {
            container.permissionManager.refresh()
            container.sttEngine.refreshAvailability()
        }
    }

    fun selectConsoleTab(tab: ConsoleTab) {
        _selectedConsoleTab.value = tab
    }

    fun refreshDiagnostics() {
        container.deviceMonitor.refreshNow()
        container.permissionManager.refresh()
        container.sttEngine.refreshAvailability()
        logRepository.info(LogCategory.ENGINE, "Refreshed connectivity, permissions, and voice availability")
    }

    fun onMicrophonePermissionResult(granted: Boolean, shouldShowRationale: Boolean) {
        container.permissionManager.onMicrophoneResult(granted, shouldShowRationale)
        if (webBridge.isAttached.value) {
            webBridge.sendEventToWeb(
                "permissions.updated",
                JSONObject().put("microphoneGranted", granted),
            )
        }
        _snackbarMessages.tryEmit(
            if (granted) "Microphone access granted" else "Microphone access denied",
        )
    }

    fun openAppSettings() {
        container.permissionManager.openAppSettings()
    }

    fun speakTest(text: String) {
        when (val result = container.ttsEngine.speak(text)) {
            is TtsSpeakResult.Started -> Unit
            is TtsSpeakResult.Error -> _snackbarMessages.tryEmit(result.message)
        }
    }

    fun stopSpeaking() {
        container.ttsEngine.stop()
    }

    fun updateSpeechRate(rate: Float) = container.ttsEngine.updateSpeechRate(rate)
    fun updatePitch(pitch: Float) = container.ttsEngine.updatePitch(pitch)

    fun startSpeechRecognition() {
        when (val result = container.sttEngine.startListening()) {
            is SttStartResult.Started -> Unit
            is SttStartResult.Error -> _snackbarMessages.tryEmit(result.message)
        }
    }

    fun stopSpeechRecognition() {
        container.sttEngine.stopListening()
    }

    fun refreshInstalledApps() {
        viewModelScope.launch {
            _appsState.update { it.copy(isLoading = true) }
            val discovered = appDiscoveryRepository.discoverLaunchableApps()
            _appsState.update { it.copy(isLoading = false, apps = discovered) }
        }
    }

    fun updateAppSearchQuery(query: String) {
        _appsState.update { it.copy(query = query) }
    }

    fun updateAppFilter(filter: AppFilter) {
        _appsState.update { it.copy(filter = filter) }
    }

    fun launchApp(packageName: String) {
        when (val result = appDiscoveryRepository.safeLaunchApp(packageName)) {
            is AppLaunchResult.Launched -> {
                _snackbarMessages.tryEmit("Launched ${result.label}")
            }
            is AppLaunchResult.Failed -> {
                _snackbarMessages.tryEmit("Launch failed: ${result.reason}")
            }
        }
    }

    fun setLogFilter(severity: LogSeverity?) {
        _logSeverityFilter.value = severity
    }

    fun clearLogs() {
        logRepository.clear()
        _snackbarMessages.tryEmit("Activity logs cleared")
    }

    fun buildExportedLogs(): String = logRepository.exportText(_logSeverityFilter.value)

    fun updateWebViewState(transform: (WebViewUiState) -> WebViewUiState) {
        _webViewState.update(transform)
    }

    fun sendNativePingToWeb() {
        val conn = container.deviceMonitor.refreshNow()
        val ok = webBridge.sendEventToWeb(
            "native.ping",
            JSONObject()
                .put("engineVersion", BridgeConfig.ENGINE_VERSION)
                .put("connected", conn.isConnected)
                .put("transport", conn.transport.displayLabel)
                .put("microphoneGranted", container.permissionManager.isMicrophoneGranted()),
        )
        if (!ok) {
            _snackbarMessages.tryEmit("Open the Assistant tab first so WebView is attached")
        } else {
            _snackbarMessages.tryEmit("Sent native.ping event to NEXA PWA")
        }
    }

    fun sendDeviceStatusEventToWeb() {
        val conn = container.deviceMonitor.refreshNow()
        val payload = JSONObject()
            .put("connected", conn.isConnected)
            .put("validated", conn.isValidated)
            .put("transport", conn.transport.displayLabel)
            .put("device", "${deviceProfile.manufacturer} ${deviceProfile.model}")
            .put("androidRelease", deviceProfile.androidRelease)
        val ok = webBridge.sendEventToWeb("native.device_status", payload)
        _snackbarMessages.tryEmit(
            if (ok) "Dispatched native.device_status to PWA" else "WebView is not attached",
        )
    }

    fun emitMessage(message: String) {
        _snackbarMessages.tryEmit(message)
    }

    class Factory(private val container: NexaAppContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return NexaViewModel(container) as T
        }
    }
}
