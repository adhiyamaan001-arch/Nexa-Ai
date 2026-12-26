package com.example

import com.example.bridge.ActionRegistry
import com.example.bridge.BridgeActionSpec
import com.example.bridge.BridgeConfig
import com.example.bridge.BridgeErrorCode
import com.example.bridge.BridgeRequest
import com.example.bridge.BridgeResponse
import com.example.core.ActivityLogRepository
import kotlinx.coroutines.test.runTest
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ActionRegistryTest {

    @Test
    fun `dispatches registered typed action and serializes response`() = runTest {
        val logs = ActivityLogRepository()
        val registry = ActionRegistry(logs)
        registry.register(
            BridgeActionSpec("engine.ping", "Ping engine", "{}"),
        ) { req ->
            BridgeResponse.success(req.id, req.action, JSONObject().put("pong", true))
        }

        val response = registry.dispatch(
            BridgeRequest(
                id = "ping-1",
                action = "engine.ping",
                payload = JSONObject(),
                origin = BridgeConfig.ALLOWED_ORIGIN,
            ),
        )

        assertTrue(response.ok)
        val parsed = JSONObject(response.toJsonString())
        assertEquals("nexa-bridge", parsed.getString("protocol"))
        assertEquals("ping-1", parsed.getString("id"))
        assertTrue(parsed.getJSONObject("data").getBoolean("pong"))
    }

    @Test
    fun `returns UNKNOWN_ACTION error for unregistered action instead of fake success`() = runTest {
        val logs = ActivityLogRepository()
        val registry = ActionRegistry(logs)

        val response = registry.dispatch(
            BridgeRequest(
                id = "bad-1",
                action = "accessibility.tap_anywhere",
                payload = JSONObject(),
                origin = BridgeConfig.ALLOWED_ORIGIN,
            ),
        )

        assertFalse(response.ok)
        assertEquals(BridgeErrorCode.UNKNOWN_ACTION.code, response.errorCode)
        assertTrue(logs.entries.value.any { it.message.contains("Rejected unknown action") })
    }

    @Test
    fun `catches handler exception and returns structured failure`() = runTest {
        val logs = ActivityLogRepository()
        val registry = ActionRegistry(logs)
        registry.register(
            BridgeActionSpec("boom.test", "Throws", "{}"),
        ) {
            throw IllegalStateException("Hardware unavailable")
        }

        val response = registry.dispatch(
            BridgeRequest("e-1", "boom.test", JSONObject(), BridgeConfig.ALLOWED_ORIGIN),
        )

        assertFalse(response.ok)
        assertEquals(BridgeErrorCode.EXECUTION_FAILED.code, response.errorCode)
        assertEquals("Hardware unavailable", response.errorMessage)
    }
}
