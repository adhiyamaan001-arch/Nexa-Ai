package com.example.bridge

import com.example.apps.AppDiscoveryRepository
import com.example.apps.AppLaunchResult
import com.example.core.ActivityLogRepository
import com.example.core.DeviceMonitor
import com.example.core.LogCategory
import com.example.core.PermissionManager
import com.example.voice.SttEngine
import com.example.voice.SttStartResult
import com.example.voice.TtsEngine
import com.example.voice.TtsSpeakResult
import org.json.JSONArray
import org.json.JSONObject

fun interface BridgeActionHandler {
    suspend fun handle(request: BridgeRequest): BridgeResponse
}

private data class RegisteredAction(
    val spec: BridgeActionSpec,
    val handler: BridgeActionHandler,
)

class ActionRegistry(
    private val logRepository: ActivityLogRepository,
) {
    private val registry = LinkedHashMap<String, RegisteredAction>()

    fun register(spec: BridgeActionSpec, handler: BridgeActionHandler) {
        registry[spec.name] = RegisteredAction(spec = spec, handler = handler)
    }

    fun listSpecs(): List<BridgeActionSpec> = registry.values.map { it.spec }

    suspend fun dispatch(request: BridgeRequest): BridgeResponse {
        val entry = registry[request.action]
        if (entry == null) {
            logRepository.warn(
                LogCategory.BRIDGE,
                "Rejected unknown action: ${request.action}",
                "id=${request.id}, origin=${request.origin}",
            )
            return BridgeResponse.failure(
                id = request.id,
                action = request.action,
                errorCode = BridgeErrorCode.UNKNOWN_ACTION,
                message = "Action '${request.action}' is not registered in NEXA Engine v${BridgeConfig.ENGINE_VERSION}",
            )
        }

        return try {
            val response = entry.handler.handle(request)
            logRepository.bridge(
                "${request.action} → ${if (response.ok) "OK" else response.errorCode}",
                "id=${request.id}",
            )
            response
        } catch (e: SecurityException) {
            val msg = e.message ?: "Security exception executing action"
            logRepository.error(LogCategory.BRIDGE, "Security error in ${request.action}", msg)
            BridgeResponse.failure(request.id, request.action, BridgeErrorCode.PERMISSION_DENIED, msg)
        } catch (e: Exception) {
            val msg = e.message ?: e::class.simpleName ?: "Unhandled action exception"
            logRepository.error(LogCategory.BRIDGE, "Exception in ${request.action}", msg)
            BridgeResponse.failure(request.id, request.action, BridgeErrorCode.EXECUTION_FAILED, msg)
        }
    }
}

object DefaultActionRegistryFactory {
    fun create(
        logRepository: ActivityLogRepository,
        deviceMonitor: DeviceMonitor,
        permissionManager: PermissionManager,
        ttsEngine: TtsEngine,
        sttEngine: SttEngine,
        appDiscoveryRepository: AppDiscoveryRepository,
    ): ActionRegistry {
        val registry = ActionRegistry(logRepository)

        registry.register(
            BridgeActionSpec(
                name = "engine.ping",
                summary = "Verify live native engine connectivity and version",
                payloadSchema = "{}",
            ),
        ) { req ->
            val data = JSONObject()
                .put("engineVersion", BridgeConfig.ENGINE_VERSION)
                .put("protocol", BridgeConfig.PROTOCOL)
                .put("protocolVersion", BridgeConfig.PROTOCOL_VERSION)
                .put("allowedOrigin", BridgeConfig.ALLOWED_ORIGIN)
                .put("accessibilityAutomation", false)
            BridgeResponse.success(req.id, req.action, data)
        }

        registry.register(
            BridgeActionSpec(
                name = "bridge.actions",
                summary = "Return the typed action catalog exposed by this native build",
                payloadSchema = "{}",
            ),
        ) { req ->
            val data = JSONObject().put("actions", BridgeValidator.specsToJsonArray(registry.listSpecs()))
            BridgeResponse.success(req.id, req.action, data)
        }

        registry.register(
            BridgeActionSpec(
                name = "device.status",
                summary = "Read real ConnectivityManager status and Android device profile",
                payloadSchema = "{}",
            ),
        ) { req ->
            val conn = deviceMonitor.refreshNow()
            val profile = deviceMonitor.readDeviceProfile()
            val data = JSONObject()
                .put("connected", conn.isConnected)
                .put("validated", conn.isValidated)
                .put("metered", conn.isMetered)
                .put("transport", conn.transport.displayLabel)
                .put("manufacturer", profile.manufacturer)
                .put("model", profile.model)
                .put("androidRelease", profile.androidRelease)
                .put("sdkInt", profile.sdkInt)
                .put("packageName", profile.packageName)
            BridgeResponse.success(req.id, req.action, data)
        }

        registry.register(
            BridgeActionSpec(
                name = "permissions.status",
                summary = "Inspect live runtime and install-time permission states",
                payloadSchema = "{}",
            ),
        ) { req ->
            val snap = permissionManager.refresh()
            val data = JSONObject()
                .put("microphoneGranted", snap.microphoneGranted)
                .put("internetGranted", snap.internetGranted)
                .put("networkStateGranted", snap.networkStateGranted)
                .put("accessibilityAutomationEnabled", false)
            BridgeResponse.success(req.id, req.action, data)
        }

        registry.register(
            BridgeActionSpec(
                name = "tts.speak",
                summary = "Synthesize speech using Android TextToSpeech",
                payloadSchema = "{ text: string (1..400), rate?: 0.5..2.0, pitch?: 0.5..1.5 }",
            ),
        ) { req ->
            val text = req.payload.optString("text", "").trim()
            if (text.isEmpty() || text.length > BridgeConfig.MAX_TTS_TEXT_LENGTH) {
                return@register BridgeResponse.failure(
                    req.id,
                    req.action,
                    BridgeErrorCode.INVALID_PAYLOAD,
                    "Field 'text' must be 1..${BridgeConfig.MAX_TTS_TEXT_LENGTH} characters",
                )
            }
            val rate = req.payload.optDouble("rate", ttsEngine.state.value.speechRate.toDouble()).toFloat()
            val pitch = req.payload.optDouble("pitch", ttsEngine.state.value.pitch.toDouble()).toFloat()
            if (rate.isNaN() || rate < 0.5f || rate > 2.0f || pitch.isNaN() || pitch < 0.5f || pitch > 1.5f) {
                return@register BridgeResponse.failure(
                    req.id,
                    req.action,
                    BridgeErrorCode.INVALID_PAYLOAD,
                    "Speech 'rate' must be 0.5..2.0 and 'pitch' must be 0.5..1.5",
                )
            }
            when (val result = ttsEngine.speak(text, rate, pitch)) {
                is TtsSpeakResult.Started -> BridgeResponse.success(
                    req.id,
                    req.action,
                    JSONObject().put("utteranceId", result.utteranceId),
                )
                is TtsSpeakResult.Error -> BridgeResponse.failure(
                    req.id,
                    req.action,
                    if (result.code == "TTS_UNAVAILABLE") BridgeErrorCode.UNAVAILABLE else BridgeErrorCode.EXECUTION_FAILED,
                    result.message,
                )
            }
        }

        registry.register(
            BridgeActionSpec(
                name = "tts.stop",
                summary = "Interrupt active TextToSpeech playback",
                payloadSchema = "{}",
            ),
        ) { req ->
            ttsEngine.stop()
            BridgeResponse.success(req.id, req.action, JSONObject().put("stopped", true))
        }

        registry.register(
            BridgeActionSpec(
                name = "stt.start",
                summary = "Begin on-device SpeechRecognizer listening session",
                payloadSchema = "{}",
                requiredPermission = "android.permission.RECORD_AUDIO",
            ),
        ) { req ->
            when (val result = sttEngine.startListening()) {
                is SttStartResult.Started -> BridgeResponse.success(
                    req.id,
                    req.action,
                    JSONObject().put("listening", true),
                )
                is SttStartResult.Error -> {
                    val code = when (result.code) {
                        "PERMISSION_DENIED" -> BridgeErrorCode.PERMISSION_DENIED
                        "STT_UNAVAILABLE" -> BridgeErrorCode.UNAVAILABLE
                        else -> BridgeErrorCode.EXECUTION_FAILED
                    }
                    BridgeResponse.failure(req.id, req.action, code, result.message)
                }
            }
        }

        registry.register(
            BridgeActionSpec(
                name = "stt.stop",
                summary = "Stop active SpeechRecognizer session",
                payloadSchema = "{}",
            ),
        ) { req ->
            sttEngine.stopListening()
            BridgeResponse.success(req.id, req.action, JSONObject().put("stopping", true))
        }

        registry.register(
            BridgeActionSpec(
                name = "apps.list",
                summary = "List launchable apps visible via scoped Android <queries>",
                payloadSchema = "{}",
            ),
        ) { req ->
            val apps = appDiscoveryRepository.discoverLaunchableApps()
            val arr = JSONArray()
            apps.forEach { app ->
                arr.put(
                    JSONObject()
                        .put("packageName", app.packageName)
                        .put("label", app.label)
                        .put("versionName", app.versionName)
                        .put("isSystemApp", app.isSystemApp),
                )
            }
            BridgeResponse.success(
                req.id,
                req.action,
                JSONObject().put("count", apps.size).put("apps", arr),
            )
        }

        registry.register(
            BridgeActionSpec(
                name = "app.launch",
                summary = "Safely launch a discovered app by verified package name",
                payloadSchema = "{ packageName: string }",
            ),
        ) { req ->
            val packageName = req.payload.optString("packageName", "").trim()
            if (!AppDiscoveryRepository.PACKAGE_NAME_REGEX.matches(packageName)) {
                return@register BridgeResponse.failure(
                    req.id,
                    req.action,
                    BridgeErrorCode.INVALID_PAYLOAD,
                    "Invalid 'packageName' format",
                )
            }
            if (appDiscoveryRepository.getCachedApps().isEmpty()) {
                appDiscoveryRepository.discoverLaunchableApps()
            }
            when (val result = appDiscoveryRepository.safeLaunchApp(packageName)) {
                is AppLaunchResult.Launched -> BridgeResponse.success(
                    req.id,
                    req.action,
                    JSONObject()
                        .put("launched", true)
                        .put("packageName", result.packageName)
                        .put("label", result.label),
                )
                is AppLaunchResult.Failed -> BridgeResponse.failure(
                    req.id,
                    req.action,
                    BridgeErrorCode.EXECUTION_FAILED,
                    result.reason,
                )
            }
        }

        return registry
    }
}
