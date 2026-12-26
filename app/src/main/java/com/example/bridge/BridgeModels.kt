package com.example.bridge

import java.net.URI
import org.json.JSONArray
import org.json.JSONObject

object BridgeConfig {
    const val PWA_URL = "https://nexa-ai-2405.ai.studio/"
    const val ALLOWED_HOST = "nexa-ai-2405.ai.studio"
    const val ALLOWED_ORIGIN = "https://nexa-ai-2405.ai.studio"
    const val PROTOCOL = "nexa-bridge"
    const val PROTOCOL_VERSION = 1
    const val ENGINE_VERSION = "1.0.0"
    const val JS_INTERFACE_NAME = "NexaNativeBridge"
    const val MAX_PAYLOAD_BYTES = 16 * 1024
    const val MAX_TTS_TEXT_LENGTH = 400
    const val MAX_MESSAGES_PER_SECOND = 30
}

enum class BridgeErrorCode(val code: String) {
    ORIGIN_REJECTED("ORIGIN_REJECTED"),
    RATE_LIMITED("RATE_LIMITED"),
    PAYLOAD_TOO_LARGE("PAYLOAD_TOO_LARGE"),
    INVALID_JSON("INVALID_JSON"),
    INVALID_ENVELOPE("INVALID_ENVELOPE"),
    INVALID_PAYLOAD("INVALID_PAYLOAD"),
    UNKNOWN_ACTION("UNKNOWN_ACTION"),
    PERMISSION_DENIED("PERMISSION_DENIED"),
    UNAVAILABLE("UNAVAILABLE"),
    EXECUTION_FAILED("EXECUTION_FAILED"),
}

data class BridgeRequest(
    val id: String,
    val action: String,
    val payload: JSONObject,
    val origin: String,
)

data class BridgeResponse(
    val id: String,
    val action: String,
    val ok: Boolean,
    val data: JSONObject? = null,
    val errorCode: String? = null,
    val errorMessage: String? = null,
    val timestampMs: Long = System.currentTimeMillis(),
) {
    fun toJsonString(): String {
        val root = JSONObject()
        root.put("protocol", BridgeConfig.PROTOCOL)
        root.put("version", BridgeConfig.PROTOCOL_VERSION)
        root.put("id", id)
        root.put("action", action)
        root.put("ok", ok)
        root.put("timestamp", timestampMs)
        if (ok) {
            root.put("data", data ?: JSONObject())
        } else {
            val err = JSONObject()
            err.put("code", errorCode ?: BridgeErrorCode.EXECUTION_FAILED.code)
            err.put("message", errorMessage ?: "Action failed")
            root.put("error", err)
        }
        return root.toString()
    }

    companion object {
        fun success(id: String, action: String, data: JSONObject = JSONObject()): BridgeResponse =
            BridgeResponse(id = id, action = action, ok = true, data = data)

        fun failure(
            id: String,
            action: String,
            errorCode: BridgeErrorCode,
            message: String,
        ): BridgeResponse = BridgeResponse(
            id = id,
            action = action,
            ok = false,
            errorCode = errorCode.code,
            errorMessage = message,
        )
    }
}

data class BridgeEvent(
    val event: String,
    val data: JSONObject = JSONObject(),
    val timestampMs: Long = System.currentTimeMillis(),
) {
    fun toJsonString(): String = JSONObject()
        .put("protocol", BridgeConfig.PROTOCOL)
        .put("version", BridgeConfig.PROTOCOL_VERSION)
        .put("event", event)
        .put("data", data)
        .put("timestamp", timestampMs)
        .toString()
}

data class BridgeActionSpec(
    val name: String,
    val summary: String,
    val payloadSchema: String,
    val requiredPermission: String? = null,
) {
    fun toJsonObject(): JSONObject = JSONObject()
        .put("name", name)
        .put("summary", summary)
        .put("payloadSchema", payloadSchema)
        .apply {
            if (requiredPermission != null) put("requiredPermission", requiredPermission)
        }
}

sealed interface BridgeValidationResult {
    data class Valid(val request: BridgeRequest) : BridgeValidationResult
    data class Invalid(
        val id: String,
        val action: String,
        val errorCode: BridgeErrorCode,
        val reason: String,
    ) : BridgeValidationResult
}

object BridgeValidator {
    private val REQUEST_ID_REGEX = Regex("^[a-zA-Z0-9._:-]{1,64}$")
    private val ACTION_NAME_REGEX = Regex("^[a-z][a-z0-9._-]{1,63}$")

    fun extractOrigin(rawUrl: String?): String? {
        if (rawUrl.isNullOrBlank()) return null
        return try {
            val uri = URI(rawUrl.trim())
            val scheme = uri.scheme?.lowercase() ?: return null
            val host = uri.host?.lowercase() ?: return null
            if (uri.userInfo != null) return null
            val defaultPort = when (scheme) {
                "https" -> 443
                "http" -> 80
                else -> return null
            }
            val effectivePort = if (uri.port == -1) defaultPort else uri.port
            if (effectivePort == defaultPort) "$scheme://$host" else "$scheme://$host:$effectivePort"
        } catch (_: Exception) {
            null
        }
    }

    fun isAllowedUrl(rawUrl: String?): Boolean {
        val origin = extractOrigin(rawUrl) ?: return false
        return origin == BridgeConfig.ALLOWED_ORIGIN
    }

    fun isSafeExternalUrl(rawUrl: String?): Boolean {
        if (rawUrl.isNullOrBlank()) return false
        return try {
            val uri = URI(rawUrl.trim())
            val scheme = uri.scheme?.lowercase() ?: return false
            (scheme == "https" || scheme == "http") && !uri.host.isNullOrBlank()
        } catch (_: Exception) {
            false
        }
    }

    fun parseAndValidate(
        rawJson: String?,
        currentWebViewUrl: String?,
    ): BridgeValidationResult {
        val verifiedOrigin = extractOrigin(currentWebViewUrl)
        if (verifiedOrigin != BridgeConfig.ALLOWED_ORIGIN) {
            return BridgeValidationResult.Invalid(
                id = "unknown",
                action = "unknown",
                errorCode = BridgeErrorCode.ORIGIN_REJECTED,
                reason = "Untrusted WebView origin: ${verifiedOrigin ?: "none"}",
            )
        }

        if (rawJson.isNullOrBlank()) {
            return BridgeValidationResult.Invalid(
                id = "unknown",
                action = "unknown",
                errorCode = BridgeErrorCode.INVALID_JSON,
                reason = "Bridge message body is empty",
            )
        }

        val byteSize = rawJson.toByteArray(Charsets.UTF_8).size
        if (byteSize > BridgeConfig.MAX_PAYLOAD_BYTES) {
            return BridgeValidationResult.Invalid(
                id = "unknown",
                action = "unknown",
                errorCode = BridgeErrorCode.PAYLOAD_TOO_LARGE,
                reason = "Payload exceeds ${BridgeConfig.MAX_PAYLOAD_BYTES} byte limit ($byteSize bytes)",
            )
        }

        val root = try {
            JSONObject(rawJson)
        } catch (e: Exception) {
            return BridgeValidationResult.Invalid(
                id = "unknown",
                action = "unknown",
                errorCode = BridgeErrorCode.INVALID_JSON,
                reason = "Malformed JSON envelope: ${e.message ?: "parse error"}",
            )
        }

        val protocol = root.optString("protocol", "")
        val version = root.optInt("version", -1)
        val rawId = root.optString("id", "").trim()
        val rawAction = root.optString("action", "").trim()

        val safeId = if (REQUEST_ID_REGEX.matches(rawId)) rawId else "invalid-id"
        val safeAction = if (ACTION_NAME_REGEX.matches(rawAction)) rawAction else "invalid-action"

        if (protocol != BridgeConfig.PROTOCOL) {
            return BridgeValidationResult.Invalid(
                id = safeId,
                action = safeAction,
                errorCode = BridgeErrorCode.INVALID_ENVELOPE,
                reason = "Unsupported protocol: expected '${BridgeConfig.PROTOCOL}'",
            )
        }

        if (version != BridgeConfig.PROTOCOL_VERSION) {
            return BridgeValidationResult.Invalid(
                id = safeId,
                action = safeAction,
                errorCode = BridgeErrorCode.INVALID_ENVELOPE,
                reason = "Unsupported bridge version: $version (expected ${BridgeConfig.PROTOCOL_VERSION})",
            )
        }

        if (!REQUEST_ID_REGEX.matches(rawId)) {
            return BridgeValidationResult.Invalid(
                id = safeId,
                action = safeAction,
                errorCode = BridgeErrorCode.INVALID_ENVELOPE,
                reason = "Missing or invalid message 'id'",
            )
        }

        if (!ACTION_NAME_REGEX.matches(rawAction)) {
            return BridgeValidationResult.Invalid(
                id = rawId,
                action = safeAction,
                errorCode = BridgeErrorCode.INVALID_ENVELOPE,
                reason = "Missing or invalid message 'action'",
            )
        }

        val payload = if (root.has("payload") && !root.isNull("payload")) {
            root.optJSONObject("payload") ?: return BridgeValidationResult.Invalid(
                id = rawId,
                action = rawAction,
                errorCode = BridgeErrorCode.INVALID_PAYLOAD,
                reason = "Field 'payload' must be a JSON object",
            )
        } else {
            JSONObject()
        }

        return BridgeValidationResult.Valid(
            BridgeRequest(
                id = rawId,
                action = rawAction,
                payload = payload,
                origin = verifiedOrigin,
            ),
        )
    }

    fun specsToJsonArray(specs: List<BridgeActionSpec>): JSONArray =
        JSONArray().apply { specs.forEach { put(it.toJsonObject()) } }
}
