package com.example.core

import android.content.Context
import com.example.apps.AppDiscoveryRepository
import com.example.bridge.ActionRegistry
import com.example.bridge.DefaultActionRegistryFactory
import com.example.bridge.NexaWebBridge
import com.example.voice.SttEngine
import com.example.voice.TtsEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.json.JSONObject

class NexaAppContainer(context: Context) {
    private val appContext = context.applicationContext
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    val logRepository = ActivityLogRepository()
    val deviceMonitor = DeviceMonitor(appContext, logRepository)
    val permissionManager = PermissionManager(appContext, logRepository)
    val appDiscoveryRepository = AppDiscoveryRepository(appContext, logRepository)
    val ttsEngine = TtsEngine(appContext, logRepository)

    lateinit var webBridge: NexaWebBridge
        private set

    val sttEngine = SttEngine(
        context = appContext,
        permissionManager = permissionManager,
        logRepository = logRepository,
        onTranscriptEvent = { isFinal, text ->
            if (::webBridge.isInitialized && webBridge.isAttached.value) {
                webBridge.sendEventToWeb(
                    if (isFinal) "stt.final" else "stt.partial",
                    JSONObject().put("text", text),
                )
            }
        },
    )

    val actionRegistry: ActionRegistry = DefaultActionRegistryFactory.create(
        logRepository = logRepository,
        deviceMonitor = deviceMonitor,
        permissionManager = permissionManager,
        ttsEngine = ttsEngine,
        sttEngine = sttEngine,
        appDiscoveryRepository = appDiscoveryRepository,
    )

    init {
        webBridge = NexaWebBridge(
            actionRegistry = actionRegistry,
            logRepository = logRepository,
            scope = appScope,
        )
        val profile = deviceMonitor.readDeviceProfile()
        logRepository.info(
            LogCategory.ENGINE,
            "NEXA AI Android Engine v1.0 initialized",
            "${profile.manufacturer} ${profile.model} · Android ${profile.androidRelease} (API ${profile.sdkInt}) · ${profile.packageName}",
        )
        deviceMonitor.start()
        ttsEngine.initialize()
    }

    fun release() {
        deviceMonitor.stop()
        sttEngine.release()
        ttsEngine.release()
        appScope.cancel()
    }
}
