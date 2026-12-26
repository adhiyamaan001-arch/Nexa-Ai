package com.example

import com.example.bridge.BridgeConfig
import com.example.bridge.BridgeErrorCode
import com.example.bridge.BridgeValidationResult
import com.example.bridge.BridgeValidator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BridgeValidatorTest {

    @Test
    fun `allows exact pinned HTTPS origin and subpaths`() {
        assertTrue(BridgeValidator.isAllowedUrl("https://nexa-ai-2405.ai.studio"))
        assertTrue(BridgeValidator.isAllowedUrl("https://nexa-ai-2405.ai.studio/"))
        assertTrue(BridgeValidator.isAllowedUrl("https://nexa-ai-2405.ai.studio/chat?mode=voice"))
        assertTrue(BridgeValidator.isAllowedUrl("https://nexa-ai-2405.ai.studio:443/app"))
    }

    @Test
    fun `rejects spoofed, insecure, and dangerous URLs`() {
        assertFalse(BridgeValidator.isAllowedUrl("http://nexa-ai-2405.ai.studio/"))
        assertFalse(BridgeValidator.isAllowedUrl("https://nexa-ai-2405.ai.studio.evil.com/"))
        assertFalse(BridgeValidator.isAllowedUrl("https://evil.com/?next=https://nexa-ai-2405.ai.studio"))
        assertFalse(BridgeValidator.isAllowedUrl("https://user@nexa-ai-2405.ai.studio/"))
        assertFalse(BridgeValidator.isAllowedUrl("https://nexa-ai-2405.ai.studio:8443/"))
        assertFalse(BridgeValidator.isAllowedUrl("javascript:alert(1)"))
        assertFalse(BridgeValidator.isAllowedUrl("file:///android_asset/index.html"))
        assertFalse(BridgeValidator.isAllowedUrl("data:text/html,<h1>hi</h1>"))
    }

    @Test
    fun `accepts valid typed envelope on allowlisted origin`() {
        val raw = """
            {
              "protocol": "${BridgeConfig.PROTOCOL}",
              "version": ${BridgeConfig.PROTOCOL_VERSION},
              "id": "req-01",
              "action": "device.status",
              "payload": { "verbose": true }
            }
        """.trimIndent()

        val result = BridgeValidator.parseAndValidate(raw, BridgeConfig.PWA_URL)
        assertTrue(result is BridgeValidationResult.Valid)
        val valid = result as BridgeValidationResult.Valid
        assertEquals("req-01", valid.request.id)
        assertEquals("device.status", valid.request.action)
        assertEquals(true, valid.request.payload.getBoolean("verbose"))
        assertEquals(BridgeConfig.ALLOWED_ORIGIN, valid.request.origin)
    }

    @Test
    fun `rejects message from untrusted origin even with valid envelope`() {
        val raw = """{"protocol":"nexa-bridge","version":1,"id":"r1","action":"engine.ping","payload":{}}"""
        val result = BridgeValidator.parseAndValidate(raw, "https://attacker.example/")
        assertTrue(result is BridgeValidationResult.Invalid)
        assertEquals(BridgeErrorCode.ORIGIN_REJECTED, (result as BridgeValidationResult.Invalid).errorCode)
    }

    @Test
    fun `rejects oversized payload`() {
        val padding = "a".repeat(BridgeConfig.MAX_PAYLOAD_BYTES + 100)
        val raw = """{"protocol":"nexa-bridge","version":1,"id":"r1","action":"tts.speak","payload":{"text":"$padding"}}"""
        val result = BridgeValidator.parseAndValidate(raw, BridgeConfig.PWA_URL)
        assertTrue(result is BridgeValidationResult.Invalid)
        assertEquals(BridgeErrorCode.PAYLOAD_TOO_LARGE, (result as BridgeValidationResult.Invalid).errorCode)
    }

    @Test
    fun `rejects invalid payload type and wrong version`() {
        val badPayload = """{"protocol":"nexa-bridge","version":1,"id":"r1","action":"tts.speak","payload":"not-an-object"}"""
        val res1 = BridgeValidator.parseAndValidate(badPayload, BridgeConfig.PWA_URL)
        assertEquals(BridgeErrorCode.INVALID_PAYLOAD, (res1 as BridgeValidationResult.Invalid).errorCode)

        val badVersion = """{"protocol":"nexa-bridge","version":99,"id":"r1","action":"engine.ping","payload":{}}"""
        val res2 = BridgeValidator.parseAndValidate(badVersion, BridgeConfig.PWA_URL)
        assertEquals(BridgeErrorCode.INVALID_ENVELOPE, (res2 as BridgeValidationResult.Invalid).errorCode)
    }

    @Test
    fun `safe external URL filter blocks non-http schemes`() {
        assertTrue(BridgeValidator.isSafeExternalUrl("https://developer.android.com"))
        assertTrue(BridgeValidator.isSafeExternalUrl("http://example.com"))
        assertFalse(BridgeValidator.isSafeExternalUrl("javascript:void(0)"))
        assertFalse(BridgeValidator.isSafeExternalUrl("intent://scan/#Intent;end"))
        assertFalse(BridgeValidator.isSafeExternalUrl("content://settings/system"))
    }
}
