package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ApplicationProvider
import com.example.apps.AppDiscoveryRepository
import com.example.apps.AppLaunchResult
import com.example.core.ActivityLogRepository
import com.example.core.ConnectionSnapshot
import com.example.core.DeviceProfile
import com.example.core.NetworkTransport
import com.example.core.PermissionManager
import com.example.core.PermissionStatusLabel
import com.example.ui.screens.HomeScreen
import com.example.ui.theme.NexaAiTheme
import com.example.voice.TtsReadiness
import com.example.voice.TtsState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp-xxhdpi")
class ExampleRobolectricTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun `app name matches NEXA AI`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("NEXA AI", context.getString(R.string.app_name))
    }

    @Test
    fun `permission dashboard explicitly marks accessibility automation disabled by policy`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val manager = PermissionManager(context, ActivityLogRepository())
        val snapshot = manager.refresh()
        val accessibility = snapshot.items.first { it.id == "accessibility" }
        assertEquals(PermissionStatusLabel.POLICY_DISABLED, accessibility.status)
    }

    @Test
    fun `safeLaunchApp rejects invalid package names and unlisted apps`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repo = AppDiscoveryRepository(context, ActivityLogRepository())

        val invalid = repo.safeLaunchApp("bad package;rm -rf /")
        assertTrue(invalid is AppLaunchResult.Failed)

        val unlisted = repo.safeLaunchApp("com.unknown.unlisted")
        assertTrue(unlisted is AppLaunchResult.Failed)
    }

    @Test
    fun `home screen displays branding and open assistant action`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val permissions = PermissionManager(context, ActivityLogRepository()).refresh()
        val connection = ConnectionSnapshot(
            isConnected = true,
            isValidated = true,
            isMetered = false,
            transport = NetworkTransport.WIFI,
        )
        val profile = DeviceProfile(
            manufacturer = "Motorola",
            model = "moto g67 power",
            androidRelease = "15",
            sdkInt = 35,
            packageName = "com.nexaai.assistant",
            appVersionName = "1.0",
            webViewPackage = "com.google.android.webview",
        )

        composeTestRule.setContent {
            NexaAiTheme {
                HomeScreen(
                    connection = connection,
                    permissions = permissions,
                    deviceProfile = profile,
                    ttsState = TtsState(readiness = TtsReadiness.READY),
                    bridgeAttached = false,
                    discoveredAppCount = 12,
                    recentLogs = emptyList(),
                    onNavigate = { _, _ -> },
                    onRefreshStatus = {},
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("NEXA AI").assertIsDisplayed()
        composeTestRule.onNodeWithTag("home_open_assistant_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("home_quick_voice").assertIsDisplayed()
        composeTestRule.onNodeWithTag("home_quick_apps").assertIsDisplayed()
        composeTestRule.onNodeWithTag("home_quick_permissions").assertIsDisplayed()
    }
}
