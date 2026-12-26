package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.core.ConnectionSnapshot
import com.example.core.DeviceProfile
import com.example.core.PermissionStatusLabel
import com.example.core.PermissionsSnapshot
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CobaltSecondary
import com.example.ui.theme.EmeraldOnline
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.TextMuted

@Composable
fun PermissionDashboardPanel(
    permissionsSnapshot: PermissionsSnapshot,
    connectionSnapshot: ConnectionSnapshot,
    deviceProfile: DeviceProfile,
    onRequestMic: () -> Unit,
    onOpenSettings: () -> Unit,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            SectionHeader(
                title = "Permission & Policy Dashboard",
                subtitle = "Live Android 15 capability status and v1.0 security guardrails",
                trailing = {
                    OutlinedButton(
                        onClick = onRefresh,
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("permissions_refresh_button"),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp),
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Check")
                    }
                },
            )
        }

        items(permissionsSnapshot.items, key = { it.id }) { item ->
            val tone = when (item.status) {
                PermissionStatusLabel.GRANTED -> EmeraldOnline
                PermissionStatusLabel.DENIED -> AmberWarning
                PermissionStatusLabel.DECLARED -> CobaltSecondary
                PermissionStatusLabel.POLICY_DISABLED -> TextMuted
            }
            val icon = when (item.status) {
                PermissionStatusLabel.GRANTED -> Icons.Rounded.CheckCircle
                PermissionStatusLabel.DENIED -> Icons.Rounded.Warning
                PermissionStatusLabel.DECLARED -> Icons.Rounded.Security
                PermissionStatusLabel.POLICY_DISABLED -> Icons.Rounded.Block
            }

            NexaPanelCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top,
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        IconBadge(icon = icon, tint = tone, contentDescription = item.title, sizeDp = 38)
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = item.title,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = item.permissionKey,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    StatusPill(label = item.status.title, toneColor = tone)
                }

                Text(
                    text = item.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                if (item.isRuntimeRequestable && item.status == PermissionStatusLabel.DENIED) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Button(
                            onClick = onRequestMic,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("perm_request_mic_button"),
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Icon(Icons.Rounded.Mic, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Grant Access")
                        }
                        OutlinedButton(
                            onClick = onOpenSettings,
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("perm_open_settings_button"),
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Icon(Icons.Rounded.Settings, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Settings")
                        }
                    }
                } else if (item.isRuntimeRequestable) {
                    OutlinedButton(
                        onClick = onOpenSettings,
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("perm_manage_mic_button"),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Icon(Icons.Rounded.Settings, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Manage in App Settings")
                    }
                }
            }
        }

        item {
            NexaPanelCard {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    IconBadge(
                        icon = Icons.Rounded.PhoneAndroid,
                        tint = CobaltSecondary,
                        contentDescription = "Device Metadata",
                    )
                    Column {
                        Text(
                            text = "Target Runtime Profile",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "Live hardware and WebView diagnostics",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                MetadataRow("Device", "${deviceProfile.manufacturer} ${deviceProfile.model}")
                HorizontalDivider(color = HairlineBorder)
                MetadataRow("Android OS", "${deviceProfile.androidRelease} (API ${deviceProfile.sdkInt})")
                HorizontalDivider(color = HairlineBorder)
                MetadataRow("Package ID", deviceProfile.packageName)
                HorizontalDivider(color = HairlineBorder)
                MetadataRow("Engine Version", "v${deviceProfile.appVersionName}")
                HorizontalDivider(color = HairlineBorder)
                MetadataRow(
                    "Network",
                    "${connectionSnapshot.transport.displayLabel} · " +
                        if (connectionSnapshot.isValidated) "Validated" else if (connectionSnapshot.isConnected) "Unvalidated" else "No Internet",
                )
                HorizontalDivider(color = HairlineBorder)
                MetadataRow("WebView Engine", deviceProfile.webViewPackage)
            }
        }
    }
}

@Composable
private fun MetadataRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.width(12.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}
