package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.core.ActivityLogEntry
import com.example.core.ConnectionSnapshot
import com.example.core.DeviceProfile
import com.example.core.LogSeverity
import com.example.core.PermissionsSnapshot
import com.example.ui.ConsoleTab
import com.example.ui.NexaDestination
import com.example.ui.components.IconBadge
import com.example.ui.components.NexaPanelCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CobaltSecondary
import com.example.ui.theme.CoralError
import com.example.ui.theme.CyanElectric
import com.example.ui.theme.EmeraldOnline
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.HairlineCyan
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.TextMuted
import com.example.voice.TtsReadiness
import com.example.voice.TtsState

@Composable
fun HomeScreen(
    connection: ConnectionSnapshot,
    permissions: PermissionsSnapshot,
    deviceProfile: DeviceProfile,
    ttsState: TtsState,
    bridgeAttached: Boolean,
    discoveredAppCount: Int,
    recentLogs: List<ActivityLogEntry>,
    onNavigate: (NexaDestination, ConsoleTab?) -> Unit,
    onRefreshStatus: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val previewHero = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_nexa_hero_1798305703718)
    } else {
        null
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Top Brand Bar
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text(
                        text = "NEXA AI",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Text(
                        text = stringResource(R.string.engine_subtitle),
                        style = MaterialTheme.typography.labelMedium,
                        color = CyanElectric,
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    StatusPill(
                        label = if (connection.isConnected) connection.transport.displayLabel else "Offline",
                        toneColor = if (connection.isConnected) EmeraldOnline else CoralError,
                    )
                    IconButton(
                        onClick = onRefreshStatus,
                        modifier = Modifier.testTag("home_refresh_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Refresh status",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        // Hero Branding Card with generated obsidian cyan neural artwork
        item {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("home_hero_card"),
                shape = RoundedCornerShape(24.dp),
                color = ObsidianSurface,
                border = BorderStroke(1.dp, HairlineCyan),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 9.8f),
                ) {
                    AsyncImage(
                        model = R.drawable.img_nexa_hero_1798305703718,
                        contentDescription = "NEXA AI neural engine banner",
                        placeholder = previewHero,
                        error = previewHero,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.horizontalGradient(
                                    colors = listOf(
                                        ObsidianVoid.copy(alpha = 0.94f),
                                        ObsidianVoid.copy(alpha = 0.72f),
                                        Color.Transparent,
                                    ),
                                ),
                            ),
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(20.dp),
                        verticalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            StatusPill(
                                label = "Android ${deviceProfile.androidRelease}",
                                toneColor = CyanElectric,
                                showDot = false,
                            )
                            StatusPill(
                                label = if (bridgeAttached) "Bridge Active" else "Bridge Ready",
                                toneColor = if (bridgeAttached) EmeraldOnline else CobaltSecondary,
                            )
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "NEXA Engine Core",
                                style = MaterialTheme.typography.headlineSmall,
                                color = MaterialTheme.colorScheme.onBackground,
                            )
                            Text(
                                text = stringResource(R.string.hero_tagline),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.fillMaxWidth(0.76f),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Spacer(Modifier.height(4.dp))
                            Button(
                                onClick = { onNavigate(NexaDestination.ASSISTANT, null) },
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("home_open_assistant_button"),
                                shape = RoundedCornerShape(14.dp),
                            ) {
                                Icon(
                                    Icons.Rounded.Language,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(stringResource(R.string.action_open_assistant))
                                Spacer(Modifier.width(6.dp))
                                Icon(
                                    Icons.AutoMirrored.Rounded.ArrowForward,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                    }
                }
            }
        }

        // System Status Telemetry Grid
        item {
            SectionHeader(
                title = "Engine Telemetry",
                subtitle = "${deviceProfile.manufacturer} ${deviceProfile.model} · ${deviceProfile.packageName}",
            )
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                TelemetryTile(
                    icon = if (connection.isConnected) Icons.Rounded.Wifi else Icons.Rounded.WifiOff,
                    title = "Network",
                    value = if (connection.isConnected) connection.transport.displayLabel else "Offline",
                    sublabel = if (connection.isValidated) "HTTPS Validated" else if (connection.isConnected) "Checking..." else "Disconnected",
                    tone = if (connection.isConnected) EmeraldOnline else CoralError,
                    onClick = onRefreshStatus,
                    modifier = Modifier.weight(1f),
                )
                TelemetryTile(
                    icon = if (permissions.microphoneGranted) Icons.Rounded.Mic else Icons.Rounded.MicOff,
                    title = "Microphone",
                    value = if (permissions.microphoneGranted) "Granted" else "Required",
                    sublabel = "RECORD_AUDIO",
                    tone = if (permissions.microphoneGranted) EmeraldOnline else AmberWarning,
                    onClick = { onNavigate(NexaDestination.CONSOLE, ConsoleTab.PERMISSIONS) },
                    modifier = Modifier.weight(1f),
                )
            }
            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                TelemetryTile(
                    icon = Icons.Rounded.Hub,
                    title = "Voice Engine",
                    value = ttsState.readiness.label,
                    sublabel = ttsState.activeLocale,
                    tone = if (ttsState.readiness == TtsReadiness.READY) CyanElectric else AmberWarning,
                    onClick = { onNavigate(NexaDestination.CONSOLE, ConsoleTab.VOICE) },
                    modifier = Modifier.weight(1f),
                )
                TelemetryTile(
                    icon = Icons.Rounded.Apps,
                    title = "Visible Apps",
                    value = "$discoveredAppCount apps",
                    sublabel = "Scoped <queries>",
                    tone = CobaltSecondary,
                    onClick = { onNavigate(NexaDestination.APPS, null) },
                    modifier = Modifier.weight(1f),
                )
            }
        }

        // Quick Module Launchers
        item {
            SectionHeader(title = "Foundation Modules")
            Spacer(Modifier.height(10.dp))
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                QuickModuleRow(
                    icon = Icons.Rounded.Mic,
                    title = stringResource(R.string.action_voice_diagnostics),
                    subtitle = "Test Android TextToSpeech synthesis & SpeechRecognizer",
                    tint = CyanElectric,
                    testTag = "home_quick_voice",
                    onClick = { onNavigate(NexaDestination.CONSOLE, ConsoleTab.VOICE) },
                )
                QuickModuleRow(
                    icon = Icons.Rounded.Apps,
                    title = stringResource(R.string.action_discover_apps),
                    subtitle = "Browse visible launchable packages & safe launch",
                    tint = CobaltSecondary,
                    testTag = "home_quick_apps",
                    onClick = { onNavigate(NexaDestination.APPS, null) },
                )
                QuickModuleRow(
                    icon = Icons.Rounded.Security,
                    title = stringResource(R.string.action_permissions_logs),
                    subtitle = "Runtime permissions, origin lock & error activity logs",
                    tint = EmeraldOnline,
                    testTag = "home_quick_permissions",
                    onClick = { onNavigate(NexaDestination.CONSOLE, ConsoleTab.PERMISSIONS) },
                )
            }
        }

        // Recent Activity Preview
        item {
            NexaPanelCard {
                SectionHeader(
                    title = "Recent Activity",
                    subtitle = "Live native engine & bridge log feed",
                    trailing = {
                        Surface(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onNavigate(NexaDestination.CONSOLE, ConsoleTab.LOGS) }
                                .padding(horizontal = 10.dp, vertical = 12.dp),
                            color = Color.Transparent,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(
                                    Icons.Rounded.ReceiptLong,
                                    contentDescription = "Open logs",
                                    tint = CyanElectric,
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    text = "View All",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = CyanElectric,
                                )
                            }
                        }
                    },
                )
                val preview = recentLogs.take(4)
                if (preview.isEmpty()) {
                    Text(
                        text = "No activity recorded yet.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    preview.forEachIndexed { idx, entry ->
                        val tone = when (entry.severity) {
                            LogSeverity.INFO -> CobaltSecondary
                            LogSeverity.BRIDGE -> CyanElectric
                            LogSeverity.WARN -> AmberWarning
                            LogSeverity.ERROR -> CoralError
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(RoundedCornerShape(50))
                                    .background(tone),
                            )
                            Text(
                                text = entry.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = entry.formattedTime().substringBefore('.'),
                                style = MaterialTheme.typography.labelSmall,
                                color = TextMuted,
                            )
                        }
                        if (idx < preview.lastIndex) {
                            HorizontalDivider(color = HairlineBorder)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TelemetryTile(
    icon: ImageVector,
    title: String,
    value: String,
    sublabel: String,
    tone: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, HairlineBorder),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconBadge(icon = icon, tint = tone, contentDescription = title, sizeDp = 34)
                Text(
                    text = title.uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted,
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = value,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = sublabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = tone.copy(alpha = 0.9f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun QuickModuleRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    tint: Color,
    testTag: String,
    onClick: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .testTag(testTag),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, HairlineBorder),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            IconBadge(icon = icon, tint = tint, contentDescription = title, sizeDp = 42)
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                contentDescription = null,
                tint = TextMuted,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}
