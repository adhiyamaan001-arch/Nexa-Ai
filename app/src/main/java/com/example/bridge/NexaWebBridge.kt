package com.example.bridge

import android.os.Handler
import android.os.Looper
import android.webkit.JavascriptInterface
import android.webkit.WebView
import com.example.core.ActivityLogRepository
import com.example.core.LogCategory
import java.lang.ref.WeakReference
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONObject

data class BridgeTrafficRecord(
    val id: Long,
    val direction: String,
    val name: String,
    val ok: Boolean,
    val summary: String,
    val timestampMs: Long = System.currentTimeMillis(),
)

class NexaWebBridge(
    private val actionRegistry: ActionRegistry,
    private val logRepository: ActivityLogRepository,
    private val scope: CoroutineScope,
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private var webViewRef: WeakReference<WebView>? = null
    private val recentMessageTimestamps = ArrayDeque<Long>()
    private var trafficCounter = 1L

    private val _recentTraffic = MutableStateFlow<List<BridgeTrafficRecord>>(emptyList())
    val recentTraffic: StateFlow<List<BridgeTrafficRecord>> = _recentTraffic.asStateFlow()

    private val _isAttached = MutableStateFlow(false)
    val isAttached: StateFlow<Boolean> = _isAttached.asStateFlow()

    fun attach(webView: WebView) {
        webViewRef = WeakReference(webView)
        _isAttached.value = true
    }

    fun detach(webView: WebView? = null) {
        if (webView == null || webViewRef?.get() === webView) {
            webViewRef = null
            _isAttached.value = false
        }
    }

    fun listActions(): List<BridgeActionSpec> = actionRegistry.listSpecs()

    @JavascriptInterface
    fun postMessage(rawJson: String?) {
        if (!allowByRateLimit()) {
            logRepository.warn(
                LogCategory.BRIDGE,
                "Rate limit exceeded (>${BridgeConfig.MAX_MESSAGES_PER_SECOND} msgs/sec)",
            )
            emitResponse(
                BridgeResponse.failure(
                    id = "rate-limited",
                    action = "unknown",
                    errorCode = BridgeErrorCode.RATE_LIMITED,
                    message = "Bridge rate limit exceeded",
                ),
            )
            return
        }

        mainHandler.post {
            val webView = webViewRef?.get()
            val currentUrl = webView?.url
            when (val result = BridgeValidator.parseAndValidate(rawJson, currentUrl)) {
                is BridgeValidationResult.Invalid -> {
                    logRepository.warn(
                        LogCategory.BRIDGE,
                        "Rejected bridge message (${result.errorCode.code})",
                        result.reason,
                    )
                    recordTraffic("W→N", result.action, false, result.reason)
                    if (result.errorCode != BridgeErrorCode.ORIGIN_REJECTED) {
                        emitResponse(
                            BridgeResponse.failure(
                                id = result.id,
                                action = result.action,
                                errorCode = result.errorCode,
                                message = result.reason,
                            ),
                        )
                    }
                }
                is BridgeValidationResult.Valid -> {
                    val req = result.request
                    recordTraffic("W→N", req.action, true, "id=${req.id}")
                    scope.launch {
                        val response = actionRegistry.dispatch(req)
                        recordTraffic(
                            "N→W",
                            req.action,
                            response.ok,
                            response.errorMessage ?: "ok",
                        )
                        emitResponse(response)
                    }
                }
            }
        }
    }

    fun sendEventToWeb(eventName: String, payload: JSONObject = JSONObject()): Boolean {
        val webView = webViewRef?.get() ?: run {
            logRepository.warn(LogCategory.BRIDGE, "Cannot emit '$eventName': WebView not attached")
            return false
        }
        val eventJson = BridgeEvent(event = eventName, data = payload).toJsonString()
        mainHandler.post {
            if (!BridgeValidator.isAllowedUrl(webView.url)) {
                val reason = "Suppressed event '$eventName': active origin is not allowlisted"
                logRepository.warn(LogCategory.BRIDGE, reason, "url=${webView.url ?: "none"}")
                recordTraffic("N→W", eventName, false, "Blocked untrusted origin")
                return@post
            }
            val quoted = JSONObject.quote(eventJson)
            val script = "window.dispatchEvent(new CustomEvent('nexa:native-event', { detail: JSON.parse($quoted) }));"
            webView.evaluateJavascript(script, null)
            logRepository.bridge("Emitted event '$eventName' to PWA")
            recordTraffic("N→W", eventName, true, "event dispatched")
        }
        return true
    }

    fun injectBootstrapShim(webView: WebView) {
        if (!BridgeValidator.isAllowedUrl(webView.url)) return
        val script = """
            (function() {
              if (window.nexaNative && window.nexaNative.__version === ${BridgeConfig.PROTOCOL_VERSION}) return;
              window.nexaNative = Object.freeze({
                __version: ${BridgeConfig.PROTOCOL_VERSION},
                engineVersion: ${JSONObject.quote(BridgeConfig.ENGINE_VERSION)},
                protocol: ${JSONObject.quote(BridgeConfig.PROTOCOL)},
                post: function(action, payload, id) {
                  var envelope = {
                    protocol: ${JSONObject.quote(BridgeConfig.PROTOCOL)},
                    version: ${BridgeConfig.PROTOCOL_VERSION},
                    id: id || ('req-' + Date.now() + '-' + Math.floor(Math.random() * 100000)),
                    action: action,
                    payload: payload || {}
                  };
                  window.${BridgeConfig.JS_INTERFACE_NAME}.postMessage(JSON.stringify(envelope));
                  return envelope.id;
                }
              });
              window.dispatchEvent(new CustomEvent('nexa:bridge-ready', {
                detail: { protocol: ${JSONObject.quote(BridgeConfig.PROTOCOL)}, version: ${BridgeConfig.PROTOCOL_VERSION} }
              }));
            })();
        """.trimIndent()
        webView.evaluateJavascript(script, null)
    }

    private fun emitResponse(response: BridgeResponse) {
        val webView = webViewRef?.get() ?: return
        mainHandler.post {
            if (!BridgeValidator.isAllowedUrl(webView.url)) return@post
            val quoted = JSONObject.quote(response.toJsonString())
            val script = "window.dispatchEvent(new CustomEvent('nexa:bridge-response', { detail: JSON.parse($quoted) }));"
            webView.evaluateJavascript(script, null)
        }
    }

    @Synchronized
    private fun allowByRateLimit(): Boolean {
        val now = System.currentTimeMillis()
        while (recentMessageTimestamps.isNotEmpty() && now - recentMessageTimestamps.first() > 1000L) {
            recentMessageTimestamps.removeFirst()
        }
        if (recentMessageTimestamps.size >= BridgeConfig.MAX_MESSAGES_PER_SECOND) {
            return false
        }
        recentMessageTimestamps.addLast(now)
        return true
    }

    private fun recordTraffic(direction: String, name: String, ok: Boolean, summary: String) {
        val entry = BridgeTrafficRecord(
            id = trafficCounter++,
            direction = direction,
            name = name,
            ok = ok,
            summary = summary,
        )
        _recentTraffic.update { current -> (listOf(entry) + current).take(40) }
    }
}
