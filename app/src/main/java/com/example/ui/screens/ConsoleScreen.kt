package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.ActivityLogEntry
import com.example.core.ConnectionSnapshot
import com.example.core.DeviceProfile
import com.example.core.LogSeverity
import com.example.core.PermissionsSnapshot
import com.example.ui.ConsoleTab
import com.example.ui.components.ActivityLogsPanel
import com.example.ui.components.PermissionDashboardPanel
import com.example.ui.components.VoiceDiagnosticsPanel
import com.example.ui.theme.CyanElectric
import com.example.ui.theme.ObsidianBase
import com.example.ui.theme.ObsidianSurfaceHigh
import com.example.voice.SttState
import com.example.voice.TtsState

@Composable
fun ConsoleScreen(
    selectedTab: ConsoleTab,
    ttsState: TtsState,
    sttState: SttState,
    permissions: PermissionsSnapshot,
    connection: ConnectionSnapshot,
    deviceProfile: DeviceProfile,
    logEntries: List<ActivityLogEntry>,
    logFilter: LogSeverity?,
    onSelectTab: (ConsoleTab) -> Unit,
    onSpeak: (String) -> Unit,
    onStopSpeak: () -> Unit,
    onRateChange: (Float) -> Unit,
    onPitchChange: (Float) -> Unit,
    onStartStt: () -> Unit,
    onStopStt: () -> Unit,
    onRequestMic: () -> Unit,
    onOpenSettings: () -> Unit,
    onRefreshPermissions: () -> Unit,
    onSelectLogFilter: (LogSeverity?) -> Unit,
    onClearLogs: () -> Unit,
    buildExportText: () -> String,
    onNotify: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current

    Column(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "Engine Console",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground,
            )

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = ObsidianBase,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    ConsoleSegmentButton(
                        label = stringResource(R.string.console_tab_voice),
                        selected = selectedTab == ConsoleTab.VOICE,
                        testTag = "console_tab_voice",
                        onClick = { onSelectTab(ConsoleTab.VOICE) },
                        modifier = Modifier.weight(1f),
                    )
                    ConsoleSegmentButton(
                        label = stringResource(R.string.console_tab_permissions),
                        selected = selectedTab == ConsoleTab.PERMISSIONS,
                        testTag = "console_tab_permissions",
                        onClick = { onSelectTab(ConsoleTab.PERMISSIONS) },
                        modifier = Modifier.weight(1f),
                    )
                    ConsoleSegmentButton(
                        label = stringResource(R.string.console_tab_logs),
                        selected = selectedTab == ConsoleTab.LOGS,
                        testTag = "console_tab_logs",
                        onClick = { onSelectTab(ConsoleTab.LOGS) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        when (selectedTab) {
            ConsoleTab.VOICE -> VoiceDiagnosticsPanel(
                ttsState = ttsState,
                sttState = sttState,
                microphoneGranted = permissions.microphoneGranted,
                onSpeak = onSpeak,
                onStopSpeak = onStopSpeak,
                onRateChange = onRateChange,
                onPitchChange = onPitchChange,
                onStartStt = onStartStt,
                onStopStt = onStopStt,
                onRequestMic = onRequestMic,
                modifier = Modifier.weight(1f),
            )
            ConsoleTab.PERMISSIONS -> PermissionDashboardPanel(
                permissionsSnapshot = permissions,
                connectionSnapshot = connection,
                deviceProfile = deviceProfile,
                onRequestMic = onRequestMic,
                onOpenSettings = onOpenSettings,
                onRefresh = onRefreshPermissions,
                modifier = Modifier.weight(1f),
            )
            ConsoleTab.LOGS -> ActivityLogsPanel(
                entries = logEntries,
                activeFilter = logFilter,
                onSelectFilter = onSelectLogFilter,
                onCopyLogs = {
                    val text = buildExportText()
                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                    if (clipboard != null && text.isNotBlank()) {
                        clipboard.setPrimaryClip(ClipData.newPlainText("NEXA AI Engine Logs", text))
                        onNotify("Copied activity logs to clipboard")
                    } else {
                        onNotify("No logs to copy")
                    }
                },
                onClearLogs = onClearLogs,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun ConsoleSegmentButton(
    label: String,
    selected: Boolean,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        modifier = modifier
            .height(48.dp)
            .testTag(testTag),
        shape = RoundedCornerShape(12.dp),
        color = if (selected) ObsidianSurfaceHigh else ObsidianBase,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) CyanElectric else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
