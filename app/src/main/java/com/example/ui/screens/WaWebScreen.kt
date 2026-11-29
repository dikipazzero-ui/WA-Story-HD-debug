package com.example.ui.screens

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.PermissionRequest
import android.webkit.RenderProcessGoneDetail
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FitScreen
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.FileProvider
import com.example.data.MediaStorageHelper
import com.example.ui.ReadyUploadMedia
import com.example.ui.theme.WaBg
import com.example.ui.theme.WaBorder
import com.example.ui.theme.WaCard
import com.example.ui.theme.WaGreen
import com.example.ui.theme.WaMuted
import com.example.ui.theme.WaPanel
import com.example.ui.theme.WaText

private const val WA_WEB_URL = "https://web.whatsapp.com/"
private const val DESKTOP_CHROME_UA =
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun WaWebScreen(
    isActive: Boolean,
    latestReadyMedia: ReadyUploadMedia?,
    onShowMessage: (String) -> Unit,
    onRegisterWebView: (WebView?) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val currentReadyMedia by rememberUpdatedState(latestReadyMedia)
    val currentOnShowMessage by rememberUpdatedState(onShowMessage)

    var loadProgress by remember { mutableIntStateOf(0) }
    var isLoading by remember { mutableStateOf(true) }
    var canGoBack by remember { mutableStateOf(false) }
    var desktopFit by remember { mutableStateOf(true) }
    var showTipBanner by remember { mutableStateOf(true) }
    var rendererGeneration by remember { mutableIntStateOf(0) }

    var pendingFileCallback by remember { mutableStateOf<ValueCallback<Array<Uri>>?>(null) }
    var pendingAllowMultiple by remember { mutableStateOf(false) }
    var showSourceDialog by remember { mutableStateOf(false) }
    var activeWebView by remember { mutableStateOf<WebView?>(null) }

    val singlePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        pendingFileCallback?.onReceiveValue(if (uri != null) arrayOf(uri) else null)
        pendingFileCallback = null
    }

    val multiPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia()
    ) { uris ->
        pendingFileCallback?.onReceiveValue(if (uris.isNotEmpty()) uris.toTypedArray() else null)
        pendingFileCallback = null
    }

    fun launchGalleryPicker(allowMultiple: Boolean) {
        val request = PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
        runCatching {
            if (allowMultiple) {
                multiPickerLauncher.launch(request)
            } else {
                singlePickerLauncher.launch(request)
            }
        }.onFailure {
            pendingFileCallback?.onReceiveValue(null)
            pendingFileCallback = null
            currentOnShowMessage("Gagal membuka galeri perangkat.")
        }
    }

    LaunchedEffect(isActive, activeWebView) {
        val wv = activeWebView ?: return@LaunchedEffect
        if (isActive) {
            wv.onResume()
            wv.resumeTimers()
            wv.evaluateJavascript(buildDesktopViewportJs(desktopFit), null)
            wv.requestLayout()
            wv.invalidate()
        }
    }

    BackHandler(enabled = isActive && canGoBack) {
        activeWebView?.goBack()
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(WaBg)
    ) {
        // Compact WA Web Toolbar
        Surface(
            color = WaCard,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(if (isLoading) Color(0xFFF59E0B) else WaGreen)
                        )
                        Icon(
                            imageVector = Icons.Default.Language,
                            contentDescription = null,
                            tint = WaGreen,
                            modifier = Modifier.size(16.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "WhatsApp Web (Desktop)",
                                color = Color.White,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val ready = latestReadyMedia?.takeIf { it.file.exists() }
                            if (ready != null) {
                                Text(
                                    text = "Siap pilih: ${ready.fileName}",
                                    color = WaGreen,
                                    fontSize = 10.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            } else {
                                Text(
                                    text = "Upload Story tanpa kompresi WA HP",
                                    color = WaMuted,
                                    fontSize = 10.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(0.dp)
                    ) {
                        IconButton(
                            onClick = {
                                val nextFit = !desktopFit
                                desktopFit = nextFit
                                activeWebView?.let { wv ->
                                    wv.settings.loadWithOverviewMode = nextFit
                                    wv.setInitialScale(if (nextFit) 0 else 75)
                                    wv.evaluateJavascript(buildDesktopViewportJs(nextFit), null)
                                    if (nextFit) {
                                        repeat(6) { wv.zoomOut() }
                                    } else {
                                        wv.zoomIn()
                                    }
                                    currentOnShowMessage(
                                        if (nextFit) "Tampilan desktop muat layar (1280px)"
                                        else "Mode zoom detail aktif (cubit untuk atur)"
                                    )
                                }
                            },
                            enabled = isActive,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("wa_web_fit_toggle_button")
                        ) {
                            Icon(
                                imageVector = if (desktopFit) Icons.Default.ZoomIn else Icons.Default.FitScreen,
                                contentDescription = if (desktopFit) "Perbesar Tampilan" else "Muat Layar",
                                tint = WaText,
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        IconButton(
                            onClick = {
                                activeWebView?.let { wv ->
                                    isLoading = true
                                    wv.reload()
                                }
                            },
                            enabled = isActive,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("wa_web_reload_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = "Muat Ulang WA Web",
                                tint = WaGreen,
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        IconButton(
                            onClick = {
                                runCatching {
                                    context.startActivity(
                                        Intent(Intent.ACTION_VIEW, Uri.parse(WA_WEB_URL))
                                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    )
                                }.onFailure {
                                    currentOnShowMessage("Tidak dapat membuka browser eksternal.")
                                }
                            },
                            enabled = isActive,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("wa_web_open_browser_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                contentDescription = "Buka di Browser Eksternal",
                                tint = WaMuted,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                }

                if (isLoading && loadProgress in 1..99) {
                    LinearProgressIndicator(
                        progress = { loadProgress / 100f },
                        color = WaGreen,
                        trackColor = WaPanel,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(2.dp)
                    )
                } else {
                    HorizontalDivider(color = WaBorder)
                }
            }
        }

        // Dismissible Usage Guide Strip
        if (showTipBanner) {
            Surface(
                color = WaPanel,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Info,
                        contentDescription = null,
                        tint = WaGreen,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "Tautkan WA -> tab Status -> tekan (+) untuk upload hasil HD. Geser/cubit jika layar perlu disesuaikan, atau tekan Muat Ulang.",
                        color = WaText,
                        fontSize = 11.sp,
                        lineHeight = 14.sp,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = { showTipBanner = false },
                        enabled = isActive,
                        modifier = Modifier
                            .size(36.dp)
                            .testTag("wa_web_dismiss_tip_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Tutup panduan",
                            tint = WaMuted,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
            HorizontalDivider(color = WaBorder)
        }

        // Embedded Desktop WebView (kept permanently attached to avoid GPU blank screen on tab switches)
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            androidx.compose.runtime.key(rendererGeneration) {
                AndroidView(
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("wa_web_webview"),
                    factory = { ctx ->
                        createConfiguredWaWebView(ctx).apply {
                            webViewClient = object : WebViewClient() {
                                override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                                    isLoading = true
                                    canGoBack = view?.canGoBack() == true
                                }

                                override fun onPageCommitVisible(view: WebView?, url: String?) {
                                    view?.evaluateJavascript(buildDesktopViewportJs(desktopFit), null)
                                }

                                override fun onPageFinished(view: WebView?, url: String?) {
                                    isLoading = false
                                    loadProgress = 100
                                    canGoBack = view?.canGoBack() == true
                                    CookieManager.getInstance().flush()
                                    view?.let { wv ->
                                        val script = buildDesktopViewportJs(desktopFit)
                                        wv.evaluateJavascript(script, null)
                                        wv.postDelayed({ wv.evaluateJavascript(script, null) }, 1200L)
                                    }
                                }

                                override fun onRenderProcessGone(
                                    view: WebView?,
                                    detail: RenderProcessGoneDetail?
                                ): Boolean {
                                    (view?.parent as? ViewGroup)?.removeView(view)
                                    view?.destroy()
                                    activeWebView = null
                                    onRegisterWebView(null)
                                    rendererGeneration++
                                    currentOnShowMessage("Menyegarkan tampilan WA Web…")
                                    return true
                                }

                                override fun shouldOverrideUrlLoading(
                                    view: WebView?,
                                    request: WebResourceRequest?
                                ): Boolean {
                                    val uri = request?.url ?: return false
                                    val host = uri.host.orEmpty().lowercase()
                                    if (host.endsWith("whatsapp.com") || host.endsWith("whatsapp.net")) {
                                        return false
                                    }
                                    if (uri.scheme == "http" || uri.scheme == "https") {
                                        runCatching {
                                            ctx.startActivity(
                                                Intent(Intent.ACTION_VIEW, uri)
                                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                            )
                                        }
                                        return true
                                    }
                                    return false
                                }
                            }

                            webChromeClient = object : WebChromeClient() {
                                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                    loadProgress = newProgress
                                    if (newProgress >= 100) isLoading = false
                                }

                                override fun onPermissionRequest(request: PermissionRequest?) {
                                    request?.deny()
                                }

                                override fun onShowFileChooser(
                                    webView: WebView?,
                                    filePathCallback: ValueCallback<Array<Uri>>?,
                                    fileChooserParams: FileChooserParams?
                                ): Boolean {
                                    if (filePathCallback == null) return false

                                    pendingFileCallback?.onReceiveValue(null)
                                    pendingFileCallback = filePathCallback

                                    val allowMulti =
                                        fileChooserParams?.mode == FileChooserParams.MODE_OPEN_MULTIPLE
                                    pendingAllowMultiple = allowMulti

                                    val ready = currentReadyMedia?.takeIf { it.file.exists() }
                                    if (ready != null) {
                                        showSourceDialog = true
                                    } else {
                                        launchGalleryPicker(allowMulti)
                                    }
                                    return true
                                }
                            }

                            activeWebView = this
                            onRegisterWebView(this)
                            loadUrl(WA_WEB_URL)
                        }
                    },
                    update = { wv ->
                        wv.visibility = if (isActive) View.VISIBLE else View.INVISIBLE
                    }
                )
            }
        }
    }

    val readyDialogMedia = latestReadyMedia?.takeIf { it.file.exists() }
    if (isActive && showSourceDialog && readyDialogMedia != null) {
        AlertDialog(
            onDismissRequest = {
                showSourceDialog = false
                pendingFileCallback?.onReceiveValue(null)
                pendingFileCallback = null
            },
            containerColor = WaCard,
            titleContentColor = Color.White,
            textContentColor = WaText,
            title = {
                Text(
                    text = "Pilih Media untuk WA Web",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Anda dapat langsung melampirkan hasil optimasi HD terakhir atau memilih file lain dari galeri perangkat.",
                        style = MaterialTheme.typography.bodySmall,
                        color = WaMuted
                    )
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = WaPanel,
                        border = BorderStroke(1.dp, WaGreen.copy(alpha = 0.4f))
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = readyDialogMedia.fileName,
                                color = WaGreen,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = MediaStorageHelper.formatBytes(readyDialogMedia.file.length()),
                                color = WaMuted,
                                fontSize = 11.sp
                            )
                        }
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                showSourceDialog = false
                                runCatching {
                                    val uri = FileProvider.getUriForFile(
                                        context,
                                        "${context.packageName}.fileprovider",
                                        readyDialogMedia.file
                                    )
                                    pendingFileCallback?.onReceiveValue(arrayOf(uri))
                                }.onFailure {
                                    pendingFileCallback?.onReceiveValue(null)
                                    currentOnShowMessage("Gagal melampirkan file hasil optimasi.")
                                }
                                pendingFileCallback = null
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = WaGreen,
                                contentColor = WaBg
                            ),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("wa_web_use_ready_media_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.AttachFile,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Gunakan Hasil Terakhir",
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp
                            )
                        }

                        OutlinedButton(
                            onClick = {
                                showSourceDialog = false
                                launchGalleryPicker(pendingAllowMultiple)
                            },
                            border = BorderStroke(1.dp, WaBorder),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = WaText),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("wa_web_pick_gallery_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.PhotoLibrary,
                                contentDescription = null,
                                tint = WaGreen,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Pilih dari Galeri",
                                fontWeight = FontWeight.Medium,
                                fontSize = 13.sp
                            )
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(
                    onClick = {
                        showSourceDialog = false
                        pendingFileCallback?.onReceiveValue(null)
                        pendingFileCallback = null
                    },
                    modifier = Modifier.testTag("wa_web_cancel_picker_button")
                ) {
                    Text("Batal", color = WaMuted)
                }
            }
        )
    }
}

private fun buildDesktopViewportJs(fitToScreen: Boolean): String {
    val content = if (fitToScreen) {
        "width=1280, minimum-scale=0.2, maximum-scale=4.0, user-scalable=yes"
    } else {
        "width=1024, initial-scale=0.75, minimum-scale=0.25, maximum-scale=4.0, user-scalable=yes"
    }
    return """
        (function() {
            try {
                var meta = document.querySelector('meta[name="viewport"]');
                if (!meta) {
                    meta = document.createElement('meta');
                    meta.name = 'viewport';
                    (document.head || document.documentElement).appendChild(meta);
                }
                if (meta.getAttribute('content') !== '$content') {
                    meta.setAttribute('content', '$content');
                }
            } catch (e) {}
        })();
    """.trimIndent()
}

@SuppressLint("SetJavaScriptEnabled")
private fun createConfiguredWaWebView(context: Context): WebView {
    val cookieManager = CookieManager.getInstance()
    cookieManager.setAcceptCookie(true)

    return WebView(context).apply {
        setBackgroundColor(android.graphics.Color.parseColor("#111B21"))
        setLayerType(View.LAYER_TYPE_HARDWARE, null)
        isFocusable = true
        isFocusableInTouchMode = true

        settings.apply {
            userAgentString = DESKTOP_CHROME_UA
            javaScriptEnabled = true
            javaScriptCanOpenWindowsAutomatically = true
            setSupportMultipleWindows(false)
            domStorageEnabled = true
            databaseEnabled = true
            allowFileAccess = true
            allowContentAccess = true
            mediaPlaybackRequiresUserGesture = false
            useWideViewPort = true
            loadWithOverviewMode = true
            layoutAlgorithm = WebSettings.LayoutAlgorithm.NORMAL
            setSupportZoom(true)
            builtInZoomControls = true
            displayZoomControls = false
            mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
            cacheMode = WebSettings.LOAD_DEFAULT
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                safeBrowsingEnabled = true
            }
        }

        cookieManager.setAcceptThirdPartyCookies(this, true)
    }
}
