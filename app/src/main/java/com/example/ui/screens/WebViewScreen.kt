package com.example.ui.screens

import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.net.http.SslError
import android.view.ViewGroup
import android.webkit.ConsoleMessage
import android.webkit.PermissionRequest
import android.webkit.SslErrorHandler
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.GppBad
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.R
import com.example.bridge.BridgeActionSpec
import com.example.bridge.BridgeConfig
import com.example.bridge.BridgeTrafficRecord
import com.example.bridge.BridgeValidator
import com.example.bridge.NexaWebBridge
import com.example.core.ActivityLogRepository
import com.example.core.LogCategory
import com.example.ui.WebViewUiState
import com.example.ui.components.StatusPill
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CoralError
import com.example.ui.theme.CyanElectric
import com.example.ui.theme.EmeraldOnline
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.ObsidianBase
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianSurfaceHigh
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.TextMuted

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun rememberNexaWebView(
    webBridge: NexaWebBridge,
    logRepository: ActivityLogRepository,
    isMicrophoneGranted: () -> Boolean,
    onStateChange: ((WebViewUiState) -> WebViewUiState) -> Unit,
    onNotify: (String) -> Unit,
): WebView {
    val context = LocalContext.current
    val webView = remember {
        WebView(context).apply {
            setBackgroundColor(android.graphics.Color.parseColor("#070A0F"))
            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                @Suppress("DEPRECATION")
                databaseEnabled = true
                allowFileAccess = false
                allowContentAccess = false
                mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                javaScriptCanOpenWindowsAutomatically = false
                setSupportMultipleWindows(false)
                mediaPlaybackRequiresUserGesture = false
                cacheMode = WebSettings.LOAD_DEFAULT
                useWideViewPort = true
                loadWithOverviewMode = true
                val rawUa = userAgentString.orEmpty()
                val chromeVersion = Regex("Chrome/([0-9.]+)").find(rawUa)?.groupValues?.getOrNull(1)
                if (!chromeVersion.isNullOrBlank()) {
                    onStateChange { it.copy(engineLabel = "Chromium $chromeVersion") }
                }
                userAgentString = "$rawUa NexaAndroidEngine/${BridgeConfig.ENGINE_VERSION}"
            }

            addJavascriptInterface(webBridge, BridgeConfig.JS_INTERFACE_NAME)

            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(
                    view: WebView?,
                    request: WebResourceRequest?,
                ): Boolean {
                    val targetUrl = request?.url?.toString() ?: return true
                    if (BridgeValidator.isAllowedUrl(targetUrl)) {
                        return false
                    }
                    logRepository.warn(
                        LogCategory.WEBVIEW,
                        "Blocked cross-origin navigation inside WebView",
                        "target=$targetUrl",
                    )
                    if (BridgeValidator.isSafeExternalUrl(targetUrl)) {
                        onStateChange { it.copy(blockedAttemptUrl = targetUrl) }
                    } else {
                        onNotify("Blocked unsupported link scheme")
                    }
                    return true
                }

                override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                    val safe = BridgeValidator.isAllowedUrl(url)
                    onStateChange {
                        it.copy(
                            currentUrl = url ?: it.currentUrl,
                            isLoading = true,
                            isOriginTrusted = safe,
                            errorBanner = null,
                            blockedAttemptUrl = null,
                            canGoBack = view?.canGoBack() == true,
                        )
                    }
                }

                override fun onPageFinished(view: WebView?, url: String?) {
                    val safe = BridgeValidator.isAllowedUrl(url)
                    if (view != null && safe) {
                        webBridge.injectBootstrapShim(view)
                        logRepository.info(LogCategory.WEBVIEW, "Loaded NEXA PWA and injected bridge shim", url)
                    } else if (!safe) {
                        logRepository.warn(LogCategory.WEBVIEW, "Skipped bridge injection on non-allowlisted URL", url)
                    }
                    onStateChange {
                        it.copy(
                            currentUrl = url ?: it.currentUrl,
                            isLoading = false,
                            progress = 100,
                            isOriginTrusted = safe,
                            canGoBack = view?.canGoBack() == true,
                        )
                    }
                }

                override fun onReceivedError(
                    view: WebView?,
                    request: WebResourceRequest?,
                    error: WebResourceError?,
                ) {
                    if (request?.isForMainFrame == true) {
                        val description = error?.description?.toString() ?: "Connection error"
                        val code = error?.errorCode ?: -1
                        logRepository.error(
                            LogCategory.WEBVIEW,
                            "WebView load error: $description",
                            "code=$code, url=${request.url}",
                        )
                        onStateChange {
                            it.copy(
                                isLoading = false,
                                errorBanner = "$description (code $code)",
                            )
                        }
                    }
                }

                override fun onReceivedHttpError(
                    view: WebView?,
                    request: WebResourceRequest?,
                    errorResponse: WebResourceResponse?,
                ) {
                    if (request?.isForMainFrame == true) {
                        val status = errorResponse?.statusCode ?: 0
                        logRepository.warn(
                            LogCategory.WEBVIEW,
                            "HTTP $status from NEXA PWA",
                            request.url?.toString(),
                        )
                        if (status >= 400) {
                            onStateChange {
                                it.copy(errorBanner = "Server returned HTTP $status")
                            }
                        }
                    }
                }

                override fun onReceivedSslError(
                    view: WebView?,
                    handler: SslErrorHandler?,
                    error: SslError?,
                ) {
                    // Never proceed on TLS/SSL errors — fail closed for security.
                    handler?.cancel()
                    val reason = "TLS certificate validation failed (primaryError=${error?.primaryError})"
                    logRepository.error(LogCategory.WEBVIEW, reason, error?.url)
                    onStateChange {
                        it.copy(
                            isLoading = false,
                            isOriginTrusted = false,
                            errorBanner = reason,
                        )
                    }
                }
            }

            webChromeClient = object : WebChromeClient() {
                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                    onStateChange { it.copy(progress = newProgress) }
                }

                override fun onReceivedTitle(view: WebView?, title: String?) {
                    if (!title.isNullOrBlank()) {
                        onStateChange { it.copy(pageTitle = title) }
                    }
                }

                override fun onPermissionRequest(request: PermissionRequest?) {
                    val req = request ?: return
                    val originUrl = req.origin?.toString()
                    val trusted = BridgeValidator.isAllowedUrl(originUrl)
                    val wantsAudio = req.resources.contains(PermissionRequest.RESOURCE_AUDIO_CAPTURE)
                    if (trusted && wantsAudio && isMicrophoneGranted()) {
                        req.grant(arrayOf(PermissionRequest.RESOURCE_AUDIO_CAPTURE))
                        logRepository.info(LogCategory.PERMISSION, "Granted WebView audio capture to allowlisted origin")
                    } else {
                        req.deny()
                        logRepository.warn(
                            LogCategory.PERMISSION,
                            "Denied WebView permission request",
                            "origin=$originUrl, trusted=$trusted, micGranted=${isMicrophoneGranted()}",
                        )
                        if (trusted && wantsAudio && !isMicrophoneGranted()) {
                            onNotify("Grant Microphone permission in Console to use voice inside NEXA PWA")
                        }
                    }
                }

                override fun onConsoleMessage(consoleMessage: ConsoleMessage?): Boolean {
                    val msg = consoleMessage ?: return false
                    when (msg.messageLevel()) {
                        ConsoleMessage.MessageLevel.ERROR -> logRepository.error(
                            LogCategory.WEBVIEW,
                            "JS Error: ${msg.message()}",
                            "${msg.sourceId()}:${msg.lineNumber()}",
                        )
                        ConsoleMessage.MessageLevel.WARNING -> logRepository.warn(
                            LogCategory.WEBVIEW,
                            "JS Warn: ${msg.message()}",
                            "${msg.sourceId()}:${msg.lineNumber()}",
                        )
                        else -> Unit
                    }
                    return true
                }
            }

            loadUrl(BridgeConfig.PWA_URL)
        }
    }

    DisposableEffect(webView) {
        webBridge.attach(webView)
        onDispose {
            webBridge.detach(webView)
            (webView.parent as? ViewGroup)?.removeView(webView)
            webView.stopLoading()
            webView.destroy()
        }
    }

    return webView
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WebViewScreen(
    webView: WebView,
    uiState: WebViewUiState,
    isOnline: Boolean,
    actions: List<BridgeActionSpec>,
    traffic: List<BridgeTrafficRecord>,
    onSendPing: () -> Unit,
    onSendDeviceStatus: () -> Unit,
    onDismissBlockedUrl: () -> Unit,
    onBackOut: () -> Unit,
    onNotify: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var showInspector by remember { mutableStateOf(false) }

    BackHandler {
        if (webView.canGoBack()) {
            webView.goBack()
        } else {
            onBackOut()
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianVoid),
    ) {
        // Hardened Browser Control Bar
        Surface(
            color = ObsidianBase,
            border = BorderStroke(1.dp, HairlineBorder),
        ) {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        imageVector = if (uiState.isOriginTrusted) Icons.Rounded.Lock else Icons.Rounded.GppBad,
                        contentDescription = if (uiState.isOriginTrusted) "Origin locked" else "Untrusted origin",
                        tint = if (uiState.isOriginTrusted) EmeraldOnline else CoralError,
                        modifier = Modifier
                            .padding(start = 8.dp)
                            .size(18.dp),
                    )
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 6.dp),
                    ) {
                        Text(
                            text = if (uiState.isOriginTrusted) stringResource(R.string.webview_origin_locked) else stringResource(R.string.webview_origin_untrusted),
                            style = MaterialTheme.typography.titleSmall,
                            color = if (uiState.isOriginTrusted) MaterialTheme.colorScheme.onSurface else CoralError,
                            maxLines = 1,
                        )
                        Text(
                            text = BridgeConfig.ALLOWED_HOST,
                            style = MaterialTheme.typography.labelSmall,
                            color = TextMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    IconButton(
                        onClick = { webView.loadUrl(BridgeConfig.PWA_URL) },
                        modifier = Modifier.testTag("webview_home_button"),
                    ) {
                        Icon(Icons.Rounded.Home, contentDescription = stringResource(R.string.webview_go_home))
                    }
                    IconButton(
                        onClick = { webView.reload() },
                        modifier = Modifier.testTag("webview_reload_button"),
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = stringResource(R.string.webview_reload))
                    }
                    IconButton(
                        onClick = { showInspector = true },
                        modifier = Modifier.testTag("webview_inspector_button"),
                    ) {
                        Icon(
                            Icons.Rounded.Code,
                            contentDescription = stringResource(R.string.webview_bridge_inspector),
                            tint = CyanElectric,
                        )
                    }
                }
                if (uiState.isLoading && uiState.progress in 1..99) {
                    LinearProgressIndicator(
                        progress = { uiState.progress / 100f },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(2.dp),
                        color = CyanElectric,
                        trackColor = ObsidianSurfaceHigh,
                    )
                }
            }
        }

        // Cross-origin blocked banner
        AnimatedVisibility(visible = !uiState.blockedAttemptUrl.isNullOrBlank()) {
            val blocked = uiState.blockedAttemptUrl.orEmpty()
            Surface(
                color = AmberWarning.copy(alpha = 0.14f),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "External link held outside WebView bridge.",
                        style = MaterialTheme.typography.bodySmall,
                        color = AmberWarning,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedButton(
                        onClick = {
                            try {
                                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(blocked))
                                context.startActivity(intent)
                            } catch (e: Exception) {
                                onNotify("Unable to open external browser: ${e.message}")
                            }
                            onDismissBlockedUrl()
                        },
                        modifier = Modifier.height(48.dp),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp),
                    ) {
                        Icon(Icons.Rounded.OpenInBrowser, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Open")
                    }
                }
            }
        }

        // Main WebView Container
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            AndroidView(
                factory = {
                    (webView.parent as? ViewGroup)?.removeView(webView)
                    webView.layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT,
                    )
                    webView
                },
                update = { view ->
                    if (view.parent == null) {
                        view.layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT,
                        )
                    }
                },
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("nexa_webview"),
            )

            // Real error/offline overlay (never hides load failures)
            if (uiState.errorBanner != null || !isOnline) {
                Surface(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(24.dp),
                    shape = RoundedCornerShape(22.dp),
                    color = ObsidianSurface.copy(alpha = 0.96f),
                    border = BorderStroke(1.dp, CoralError.copy(alpha = 0.4f)),
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.WifiOff,
                            contentDescription = "Connection error",
                            tint = CoralError,
                            modifier = Modifier.size(36.dp),
                        )
                        Text(
                            text = if (!isOnline) "Device is Offline" else "Unable to Load NEXA PWA",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = uiState.errorBanner
                                ?: "Reconnect to Wi-Fi or mobile data to reach ${BridgeConfig.ALLOWED_HOST}.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Button(
                            onClick = { webView.loadUrl(BridgeConfig.PWA_URL) },
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("webview_retry_button"),
                            shape = RoundedCornerShape(14.dp),
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Retry Connection")
                        }
                    }
                }
            }
        }
    }

    if (showInspector) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showInspector = false },
            sheetState = sheetState,
            containerColor = ObsidianBase,
        ) {
            BridgeInspectorSheet(
                actions = actions,
                traffic = traffic,
                isOriginTrusted = uiState.isOriginTrusted,
                onSendPing = onSendPing,
                onSendDeviceStatus = onSendDeviceStatus,
            )
        }
    }
}

@Composable
private fun BridgeInspectorSheet(
    actions: List<BridgeActionSpec>,
    traffic: List<BridgeTrafficRecord>,
    isOriginTrusted: Boolean,
    onSendPing: () -> Unit,
    onSendDeviceStatus: () -> Unit,
) {
    LazyColumn(
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text(
                        text = stringResource(R.string.webview_bridge_inspector),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "Protocol ${BridgeConfig.PROTOCOL} v${BridgeConfig.PROTOCOL_VERSION} · ${BridgeConfig.JS_INTERFACE_NAME}",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted,
                    )
                }
                StatusPill(
                    label = if (isOriginTrusted) "Locked" else "Untrusted",
                    toneColor = if (isOriginTrusted) EmeraldOnline else CoralError,
                )
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Button(
                    onClick = onSendPing,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("bridge_send_ping_button"),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Icon(Icons.Rounded.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Send Ping")
                }
                OutlinedButton(
                    onClick = onSendDeviceStatus,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("bridge_send_status_button"),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Text("Push Status")
                }
            }
        }

        item {
            Text(
                text = "Recent Bridge Traffic (${traffic.size})",
                style = MaterialTheme.typography.titleSmall,
                color = CyanElectric,
            )
        }
        if (traffic.isEmpty()) {
            item {
                Text(
                    text = "No messages exchanged yet. Send a ping or invoke window.nexaNative.post(...) from the PWA.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            items(traffic.take(8), key = { it.id }) { rec ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = ObsidianSurfaceHigh,
                    border = BorderStroke(1.dp, HairlineBorder),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${rec.direction}  ${rec.name}",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (rec.ok) CyanElectric else CoralError,
                            )
                            Text(
                                text = rec.summary,
                                style = MaterialTheme.typography.labelSmall,
                                color = TextMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        StatusPill(
                            label = if (rec.ok) "OK" else "ERR",
                            toneColor = if (rec.ok) EmeraldOnline else CoralError,
                            showDot = false,
                        )
                    }
                }
            }
        }

        item {
            HorizontalDivider(color = HairlineBorder)
            Text(
                text = "Typed Action Registry (${actions.size})",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }

        items(actions, key = { it.name }) { spec ->
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = ObsidianSurface,
                border = BorderStroke(1.dp, HairlineBorder),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Text(
                        text = spec.name,
                        style = MaterialTheme.typography.labelMedium,
                        color = CyanElectric,
                    )
                    Text(
                        text = spec.summary,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = spec.payloadSchema,
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted,
                    )
                }
            }
        }
    }
}
