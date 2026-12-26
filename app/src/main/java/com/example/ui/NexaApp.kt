package com.example.ui

import android.Manifest
import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.ui.screens.AppsScreen
import com.example.ui.screens.ConsoleScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.WebViewScreen
import com.example.ui.screens.rememberNexaWebView
import com.example.ui.theme.CyanDeepContainer
import com.example.ui.theme.CyanElectric
import com.example.ui.theme.ObsidianBase
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.TextMuted

private data class NavItem(
    val destination: NexaDestination,
    val labelRes: Int,
    val activeIcon: ImageVector,
    val inactiveIcon: ImageVector,
    val testTag: String,
)

private val TopNavItems = listOf(
    NavItem(NexaDestination.HOME, R.string.nav_home, Icons.Rounded.Home, Icons.Outlined.Home, "nav_home"),
    NavItem(NexaDestination.ASSISTANT, R.string.nav_assistant, Icons.Rounded.Language, Icons.Outlined.Language, "nav_assistant"),
    NavItem(NexaDestination.APPS, R.string.nav_apps, Icons.Rounded.Apps, Icons.Outlined.Apps, "nav_apps"),
    NavItem(NexaDestination.CONSOLE, R.string.nav_console, Icons.Rounded.Terminal, Icons.Outlined.Terminal, "nav_console"),
)

@Composable
fun NexaApp(viewModel: NexaViewModel) {
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }

    val destination by viewModel.selectedDestination.collectAsStateWithLifecycle()
    val consoleTab by viewModel.selectedConsoleTab.collectAsStateWithLifecycle()
    val connection by viewModel.connectionState.collectAsStateWithLifecycle()
    val permissions by viewModel.permissionsState.collectAsStateWithLifecycle()
    val logEntries by viewModel.logEntries.collectAsStateWithLifecycle()
    val logFilter by viewModel.logSeverityFilter.collectAsStateWithLifecycle()
    val ttsState by viewModel.ttsState.collectAsStateWithLifecycle()
    val sttState by viewModel.sttState.collectAsStateWithLifecycle()
    val appsState by viewModel.appsState.collectAsStateWithLifecycle()
    val webViewState by viewModel.webViewState.collectAsStateWithLifecycle()
    val bridgeTraffic by viewModel.bridgeTraffic.collectAsStateWithLifecycle()
    val bridgeAttached by viewModel.bridgeAttached.collectAsStateWithLifecycle()

    LaunchedEffect(viewModel) {
        viewModel.snackbarMessages.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        val showRationale = (context as? Activity)?.let {
            ActivityCompat.shouldShowRequestPermissionRationale(it, Manifest.permission.RECORD_AUDIO)
        } ?: false
        viewModel.onMicrophonePermissionResult(granted, showRationale)
    }

    var assistantInitialized by rememberSaveable { mutableStateOf(false) }
    if (destination == NexaDestination.ASSISTANT && !assistantInitialized) {
        assistantInitialized = true
    }

    val nexaWebView = if (assistantInitialized) {
        rememberNexaWebView(
            webBridge = viewModel.webBridge,
            logRepository = viewModel.logRepository,
            isMicrophoneGranted = { permissions.microphoneGranted },
            onStateChange = viewModel::updateWebViewState,
            onNotify = viewModel::emitMessage,
        )
    } else {
        null
    }

    // Back handler for secondary tabs when not handled by WebViewScreen
    BackHandler(enabled = destination != NexaDestination.HOME && destination != NexaDestination.ASSISTANT) {
        viewModel.navigateTo(NexaDestination.HOME)
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianVoid)
            .drawBehind {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(CyanElectric.copy(alpha = 0.09f), ObsidianVoid.copy(alpha = 0f)),
                        center = Offset(size.width * 0.85f, size.height * 0.05f),
                        radius = size.maxDimension * 0.55f,
                    ),
                    radius = size.maxDimension * 0.55f,
                    center = Offset(size.width * 0.85f, size.height * 0.05f),
                )
            },
    ) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = androidx.compose.ui.graphics.Color.Transparent,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(
                        containerColor = ObsidianBase,
                        windowInsets = WindowInsets.navigationBars,
                    ) {
                        TopNavItems.forEach { item ->
                            val selected = destination == item.destination
                            NavigationBarItem(
                                selected = selected,
                                onClick = { viewModel.navigateTo(item.destination) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) item.activeIcon else item.inactiveIcon,
                                        contentDescription = stringResource(item.labelRes),
                                    )
                                },
                                label = { Text(stringResource(item.labelRes)) },
                                modifier = Modifier.testTag(item.testTag),
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = CyanElectric,
                                    selectedTextColor = CyanElectric,
                                    indicatorColor = CyanDeepContainer,
                                    unselectedIconColor = TextMuted,
                                    unselectedTextColor = TextMuted,
                                ),
                            )
                        }
                    }
                }
            },
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                if (useRail) {
                    NavigationRail(
                        containerColor = ObsidianBase,
                        modifier = Modifier
                            .fillMaxHeight()
                            .windowInsetsPadding(WindowInsets.navigationBars),
                    ) {
                        TopNavItems.forEach { item ->
                            val selected = destination == item.destination
                            NavigationRailItem(
                                selected = selected,
                                onClick = { viewModel.navigateTo(item.destination) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) item.activeIcon else item.inactiveIcon,
                                        contentDescription = stringResource(item.labelRes),
                                    )
                                },
                                label = { Text(stringResource(item.labelRes)) },
                                modifier = Modifier.testTag(item.testTag),
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = CyanElectric,
                                    selectedTextColor = CyanElectric,
                                    indicatorColor = CyanDeepContainer,
                                    unselectedIconColor = TextMuted,
                                    unselectedTextColor = TextMuted,
                                ),
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    val constrainedModifier = if (destination == NexaDestination.ASSISTANT) {
                        Modifier.fillMaxSize()
                    } else {
                        Modifier
                            .fillMaxSize()
                            .widthIn(max = 760.dp)
                    }

                    when (destination) {
                        NexaDestination.HOME -> HomeScreen(
                            connection = connection,
                            permissions = permissions,
                            deviceProfile = viewModel.deviceProfile,
                            ttsState = ttsState,
                            bridgeAttached = bridgeAttached,
                            discoveredAppCount = appsState.apps.size,
                            recentLogs = logEntries,
                            onNavigate = viewModel::navigateTo,
                            onRefreshStatus = viewModel::refreshDiagnostics,
                            modifier = constrainedModifier,
                        )

                        NexaDestination.ASSISTANT -> if (nexaWebView != null) {
                            WebViewScreen(
                                webView = nexaWebView,
                                uiState = webViewState,
                                isOnline = connection.isConnected,
                                actions = viewModel.registeredActions,
                                traffic = bridgeTraffic,
                                onSendPing = viewModel::sendNativePingToWeb,
                                onSendDeviceStatus = viewModel::sendDeviceStatusEventToWeb,
                                onDismissBlockedUrl = {
                                    viewModel.updateWebViewState { it.copy(blockedAttemptUrl = null) }
                                },
                                onBackOut = { viewModel.navigateTo(NexaDestination.HOME) },
                                onNotify = viewModel::emitMessage,
                                modifier = constrainedModifier,
                            )
                        }

                        NexaDestination.APPS -> AppsScreen(
                            uiState = appsState,
                            repository = viewModel.appDiscoveryRepository,
                            onQueryChange = viewModel::updateAppSearchQuery,
                            onFilterChange = viewModel::updateAppFilter,
                            onRefresh = viewModel::refreshInstalledApps,
                            onLaunchApp = viewModel::launchApp,
                            modifier = constrainedModifier,
                        )

                        NexaDestination.CONSOLE -> ConsoleScreen(
                            selectedTab = consoleTab,
                            ttsState = ttsState,
                            sttState = sttState,
                            permissions = permissions,
                            connection = connection,
                            deviceProfile = viewModel.deviceProfile.copy(webViewPackage = webViewState.engineLabel),
                            logEntries = logEntries,
                            logFilter = logFilter,
                            onSelectTab = viewModel::selectConsoleTab,
                            onSpeak = viewModel::speakTest,
                            onStopSpeak = viewModel::stopSpeaking,
                            onRateChange = viewModel::updateSpeechRate,
                            onPitchChange = viewModel::updatePitch,
                            onStartStt = viewModel::startSpeechRecognition,
                            onStopStt = viewModel::stopSpeechRecognition,
                            onRequestMic = { micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO) },
                            onOpenSettings = viewModel::openAppSettings,
                            onRefreshPermissions = viewModel::refreshDiagnostics,
                            onSelectLogFilter = viewModel::setLogFilter,
                            onClearLogs = viewModel::clearLogs,
                            buildExportText = viewModel::buildExportedLogs,
                            onNotify = viewModel::emitMessage,
                            modifier = constrainedModifier,
                        )
                    }
                }
            }
        }
    }
}
