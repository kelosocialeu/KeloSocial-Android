package eu.kelosocial.android

import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.webkit.CookieManager
import android.webkit.ConsoleMessage
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceError
import android.webkit.WebResourceResponse
import android.webkit.WebChromeClient
import android.webkit.PermissionRequest
import android.webkit.ValueCallback
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.webkit.JavaScriptReplyProxy
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import coil.compose.AsyncImage
import kotlinx.coroutines.delay
import org.json.JSONObject

private const val KELO_URL = "https://kelosocial.eu"
private const val KELO_LOGO_URL = "https://kelosocial.sirv.com/logo.png"

class MainActivity : ComponentActivity() {
    private var keloWebView: WebView? = null
    private var pendingUrl by mutableStateOf<String?>(null)
    private var pendingPushReply: JavaScriptReplyProxy? = null
    private var permissionRequestInFlight = false
    private var pendingFileChooser: ValueCallback<Array<Uri>>? = null
    private var pendingWebPermissionRequest: PermissionRequest? = null

    private val fileChooserLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            val callback = pendingFileChooser
            pendingFileChooser = null
            val files = WebChromeClient.FileChooserParams.parseResult(result.resultCode, result.data)
            callback?.onReceiveValue(files)
        }

    private val mediaPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { grants ->
            val request = pendingWebPermissionRequest
            pendingWebPermissionRequest = null
            if (request != null) {
                val allowed = request.resources.filter { resource ->
                    when (resource) {
                        PermissionRequest.RESOURCE_VIDEO_CAPTURE ->
                            grants[Manifest.permission.CAMERA] == true ||
                                ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
                        PermissionRequest.RESOURCE_AUDIO_CAPTURE ->
                            grants[Manifest.permission.RECORD_AUDIO] == true ||
                                ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                        else -> false
                    }
                }
                if (allowed.isNotEmpty()) request.grant(allowed.toTypedArray()) else request.deny()
            }
        }

    private val notificationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            permissionRequestInFlight = false
            val reply = pendingPushReply
            pendingPushReply = null
            if (granted && reply != null) {
                sendFcmToken(reply)
            } else {
                runCatching {
                    reply?.postMessage(JSONObject().put("type", "permission-denied").toString())
                }
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Keep Android's status and navigation bars visible.
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.statusBarColor = android.graphics.Color.BLACK
        window.navigationBarColor = android.graphics.Color.BLACK
        window.setBackgroundDrawableResource(android.R.color.black)
        if (Build.VERSION.SDK_INT >= 29) {
            window.isNavigationBarContrastEnforced = false
            window.isStatusBarContrastEnforced = false
        }
        WindowInsetsControllerCompat(window, window.decorView).apply {
            show(WindowInsetsCompat.Type.systemBars())
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = false
        }

        KeloPush.ensureChannels(this)
        pendingUrl = KeloPush.consumeUrl(intent)
        KeloPush.consumeNotificationId(intent)?.let { KeloPush.acknowledgeNotification(this, it) }

        setContent {
            KeloApp(
                pendingUrl = pendingUrl,
                onPendingUrlConsumed = { pendingUrl = null },
                onWebViewCreated = { webView -> keloWebView = webView },
                webChromeClient = createKeloWebChromeClient(),
                onPushMessage = { message, reply -> handlePushMessage(message, reply) }
            )
        }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                val webView = keloWebView
                if (webView != null && webView.canGoBack()) webView.goBack() else finish()
            }
        })
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        KeloPush.consumeUrl(intent)?.let { pendingUrl = it }
        KeloPush.consumeNotificationId(intent)?.let { KeloPush.acknowledgeNotification(this, it) }
    }

    private fun handlePushMessage(message: String?, reply: JavaScriptReplyProxy) {
        if (message?.startsWith("{") == true) {
            val payload = runCatching { JSONObject(message) }.getOrNull()
            when (payload?.optString("type")) {
                "session:store" -> {
                    val session = payload.optJSONObject("session") ?: return
                    val did = session.optString("did")
                    val handle = session.optString("handle")
                    val accessJwt = session.optString("accessJwt")
                    val refreshJwt = session.optString("refreshJwt")
                    val pdsUrl = session.optString("pdsUrl")
                    if (did.startsWith("did:") && handle.isNotBlank() &&
                        accessJwt.isNotBlank() && refreshJwt.isNotBlank() &&
                        pdsUrl.startsWith("https://")
                    ) {
                        runCatching {
                            SecureSessionStore.save(
                                this,
                                KeloSession(did, handle, accessJwt, refreshJwt, pdsUrl)
                            )
                        }
                    }
                    return
                }
                "session:clear" -> {
                    SecureSessionStore.clear(this)
                    return
                }
            }
        }

        when (message) {
            "push:register" -> {
                if (Build.VERSION.SDK_INT >= 33 &&
                    ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                    != PackageManager.PERMISSION_GRANTED
                ) {
                    pendingPushReply = reply
                    if (!permissionRequestInFlight) {
                        permissionRequestInFlight = true
                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                } else {
                    sendFcmToken(reply)
                }
            }

            "push:unregister" -> {
                KeloPush.deleteToken {
                    runCatching {
                        reply.postMessage(JSONObject().put("type", "fcm-token-deleted").toString())
                    }
                }
            }
        }
    }

    private fun createKeloWebChromeClient(): WebChromeClient = object : WebChromeClient() {
        override fun onConsoleMessage(message: ConsoleMessage): Boolean {
            if (message.messageLevel() == ConsoleMessage.MessageLevel.ERROR ||
                message.messageLevel() == ConsoleMessage.MessageLevel.WARNING
            ) {
                // Do not log page contents, credentials, or message text.
                Log.w("KeloWebView", "JS ${message.messageLevel()} at ${message.sourceId().substringAfterLast('/')}: ${message.lineNumber()}")
            }
            return true
        }

        override fun onShowFileChooser(
            webView: WebView?,
            filePathCallback: ValueCallback<Array<Uri>>?,
            fileChooserParams: FileChooserParams?
        ): Boolean {
            pendingFileChooser?.onReceiveValue(null)
            pendingFileChooser = filePathCallback ?: return false
            return try {
                val intent = fileChooserParams?.createIntent()
                    ?: Intent(Intent.ACTION_GET_CONTENT).apply { type = "*/*"; addCategory(Intent.CATEGORY_OPENABLE) }
                fileChooserLauncher.launch(intent)
                true
            } catch (_: Exception) {
                pendingFileChooser?.onReceiveValue(null)
                pendingFileChooser = null
                false
            }
        }

        override fun onPermissionRequest(request: PermissionRequest) {
            runOnUiThread {
                val trusted = request.origin.scheme.equals("https", true) &&
                    request.origin.host.equals("kelosocial.eu", true) &&
                    (request.origin.port == -1 || request.origin.port == 443)
                if (!trusted) {
                    request.deny()
                    return@runOnUiThread
                }

                val requested = request.resources.filter {
                    it == PermissionRequest.RESOURCE_VIDEO_CAPTURE ||
                        it == PermissionRequest.RESOURCE_AUDIO_CAPTURE
                }
                if (requested.isEmpty()) {
                    request.deny()
                    return@runOnUiThread
                }

                val missing = buildList {
                    if (PermissionRequest.RESOURCE_VIDEO_CAPTURE in requested &&
                        ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED
                    ) add(Manifest.permission.CAMERA)
                    if (PermissionRequest.RESOURCE_AUDIO_CAPTURE in requested &&
                        ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED
                    ) add(Manifest.permission.RECORD_AUDIO)
                }

                if (missing.isEmpty()) {
                    request.grant(requested.toTypedArray())
                } else {
                    pendingWebPermissionRequest?.deny()
                    pendingWebPermissionRequest = request
                    mediaPermissionLauncher.launch(missing.toTypedArray())
                }
            }
        }

        override fun onPermissionRequestCanceled(request: PermissionRequest) {
            if (pendingWebPermissionRequest == request) pendingWebPermissionRequest = null
        }
    }

    private fun sendFcmToken(reply: JavaScriptReplyProxy) {
        KeloPush.fetchToken { token ->
            val response = if (token != null) {
                JSONObject().put("type", "fcm-token").put("token", token)
            } else {
                JSONObject().put("type", "fcm-token-error")
            }
            // The token is returned only to the authenticated page that requested it.
            runCatching { reply.postMessage(response.toString()) }
        }
    }

    override fun onDestroy() {
        pendingPushReply = null
        pendingFileChooser?.onReceiveValue(null)
        pendingFileChooser = null
        pendingWebPermissionRequest?.deny()
        pendingWebPermissionRequest = null
        keloWebView?.apply {
            stopLoading()
            webChromeClient = null
            destroy()
        }
        keloWebView = null
        super.onDestroy()
    }
}

@Composable
private fun KeloApp(
    pendingUrl: String?,
    onPendingUrlConsumed: () -> Unit,
    onWebViewCreated: (WebView) -> Unit,
    webChromeClient: WebChromeClient,
    onPushMessage: (String?, JavaScriptReplyProxy) -> Unit
) {
    var showWebsite by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        // Keep the existing temporary logo screen; the custom animation can be added later.
        delay(900)
        showWebsite = true
    }

    if (showWebsite) {
        KeloWebViewScreen(
            pendingUrl,
            onPendingUrlConsumed,
            onWebViewCreated,
            webChromeClient,
            onPushMessage
        )
    } else {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.White)
                .windowInsetsPadding(WindowInsets.safeDrawing),
            contentAlignment = Alignment.Center
        ) {
            AsyncImage(
                model = KELO_LOGO_URL,
                contentDescription = "Logo Kelo Social",
                modifier = Modifier.size(156.dp),
                contentScale = ContentScale.Fit
            )
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun KeloWebViewScreen(
    pendingUrl: String?,
    onPendingUrlConsumed: () -> Unit,
    onWebViewCreated: (WebView) -> Unit,
    webChromeClient: WebChromeClient,
    onPushMessage: (String?, JavaScriptReplyProxy) -> Unit
) {
    val appContext = LocalContext.current
    var externalPage by remember { mutableStateOf(false) }
    var currentWebView by remember { mutableStateOf<WebView?>(null) }
    var menuExpanded by remember { mutableStateOf(false) }

    Box(modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
    AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { context ->
            val webView = WebView(context)
            // Conserver le cache HTTP normal : les ressources Next.js sont versionnées
            // et peuvent être réutilisées entre les écrans, ce qui accélère la navigation.
            CookieManager.getInstance().apply {
                setAcceptCookie(true)
                setAcceptThirdPartyCookies(webView, true)
            }
            webView.apply {
                // Fetch a fresh page after a website deployment without clearing login cookies,
                // localStorage, or the user's saved display preferences.
                clearCache(true)
                settings.cacheMode = WebSettings.LOAD_NO_CACHE
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.databaseEnabled = true
                settings.loadsImagesAutomatically = true
                settings.javaScriptCanOpenWindowsAutomatically = true
                settings.setSupportMultipleWindows(false)
                settings.cacheMode = WebSettings.LOAD_DEFAULT
                settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                settings.allowFileAccess = false
                settings.allowContentAccess = true
                this.webChromeClient = webChromeClient
                webViewClient = object : WebViewClient() {
                    override fun onPageStarted(view: WebView, url: String, favicon: android.graphics.Bitmap?) {
                        val host = Uri.parse(url).host.orEmpty().lowercase()
                        externalPage = !(host == "kelosocial.eu" || host.endsWith(".kelosocial.eu"))
                        Log.i("KeloWebView", "Page started: ${Uri.parse(url).path}")
                    }

                    override fun onPageFinished(view: WebView, url: String) {
                        Log.i("KeloWebView", "Page finished: ${Uri.parse(url).path}")
                        // The first document load bypasses stale HTTP cache; subsequent navigation
                        // returns to normal caching. Cookies and DOM/local storage remain untouched.
                        view.settings.cacheMode = WebSettings.LOAD_DEFAULT
                        if (Uri.parse(url).host.equals("kelosocial.eu", true)) {
                            view.evaluateJavascript(
                                "(function(){var e=document.querySelector('.kelo-christmas-active');var h=document.documentElement;var s=e?getComputedStyle(e):null;return JSON.stringify({christmasElement:!!e,christmasPreference:(function(){try{return JSON.parse(localStorage.getItem('kelo.display.preferences')||'{}').christmasMode||'auto'}catch(_){return 'unreadable'}})(),rootClass:h.className,overlayDisplay:s?s.display:null,overlayVisibility:s?s.visibility:null,overlayZIndex:s?s.zIndex:null,viewportWidth:innerWidth,viewportHeight:innerHeight})})()"
                            ) { result -> Log.i("KeloWebView", "Christmas display: $result") }
                        }
                        // Capture only layout diagnostics for the conversation header and message area.
                        if (Uri.parse(url).host.equals("kelosocial.eu", true) &&
                            Uri.parse(url).path.orEmpty().startsWith("/messages/")
                        ) {
                            view.evaluateJavascript(
                                "(function(){var sels=['header','main','[data-testid*=message]','[class*=message]','textarea','[contenteditable=true]'];return JSON.stringify(sels.map(function(s){var e=document.querySelector(s);if(!e)return {selector:s,found:false};var r=e.getBoundingClientRect();var st=getComputedStyle(e);return {selector:s,found:true,w:Math.round(r.width),h:Math.round(r.height),display:st.display,visibility:st.visibility,opacity:st.opacity}}))})()"
                            ) { result -> Log.i("KeloWebView", "Conversation layout: $result") }
                        }
                    }

                    override fun onReceivedError(
                        view: WebView,
                        request: WebResourceRequest,
                        error: WebResourceError
                    ) {
                        if (request.isForMainFrame) {
                            Log.e("KeloWebView", "Main-frame load error: ${error.errorCode} ${error.description}")
                        }
                    }

                    override fun onReceivedHttpError(
                        view: WebView,
                        request: WebResourceRequest,
                        response: WebResourceResponse
                    ) {
                        if (request.isForMainFrame) {
                            Log.e("KeloWebView", "Main-frame HTTP error: ${response.statusCode} for ${request.url.path}")
                        }
                    }

                    override fun onRenderProcessGone(
                        view: WebView,
                        detail: RenderProcessGoneDetail
                    ): Boolean {
                        Log.e("KeloWebView", "WebView renderer exited; crashed=${detail.didCrash()}")
                        return true
                    }

                    override fun shouldOverrideUrlLoading(
                        view: WebView,
                        request: WebResourceRequest
                    ): Boolean {
                        val uri = request.url
                        return when (uri.scheme?.lowercase()) {
                            "http", "https" -> false
                            "mailto", "tel", "sms" -> {
                                runCatching {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, uri))
                                }
                                true
                            }
                            else -> true
                        }
                    }
                }

                // Secure bridge: exact site origin and main frame only.
                if (WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)) {
                    WebViewCompat.addWebMessageListener(
                        this,
                        "KeloAndroid",
                        setOf("https://kelosocial.eu")
                    ) { _, message, sourceOrigin, isMainFrame, replyProxy ->
                        val trustedOrigin = sourceOrigin.scheme.equals("https", true) &&
                            sourceOrigin.host.equals("kelosocial.eu", true) &&
                            (sourceOrigin.port == -1 || sourceOrigin.port == 443)
                        if (isMainFrame && trustedOrigin) {
                            onPushMessage(message.data, replyProxy)
                        }
                    }
                }

                currentWebView = this
                onWebViewCreated(this)
                tag = "init"
            }
        },
        update = { view ->
            val target = pendingUrl
            if (view.tag == "init") {
                view.tag = "ready"
                view.loadUrl(target ?: KELO_URL)
                if (target != null) onPendingUrlConsumed()
            } else if (target != null) {
                view.loadUrl(target)
                onPendingUrlConsumed()
            }
        }
    )
    if (externalPage) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF171923))
                .padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            androidx.compose.material3.Text(
                text = "×",
                color = Color.White,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.clickable {
                    externalPage = false
                    currentWebView?.loadUrl(KELO_URL)
                }.padding(horizontal = 14.dp, vertical = 4.dp)
            )
            androidx.compose.material3.Text(
                text = Uri.parse(currentWebView?.url.orEmpty()).host.orEmpty(),
                color = Color.White,
                modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
                maxLines = 1
            )
            androidx.compose.material3.Text(
                text = "↻",
                color = Color.White,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.clickable { currentWebView?.reload() }.padding(horizontal = 12.dp, vertical = 4.dp)
            )
            Box {
                androidx.compose.material3.Text(
                    text = "⋮",
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.clickable { menuExpanded = true }.padding(horizontal = 12.dp, vertical = 4.dp)
                )
                androidx.compose.material3.DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false }
                ) {
                    androidx.compose.material3.DropdownMenuItem(
                        text = { androidx.compose.material3.Text("Actualiser") },
                        onClick = { menuExpanded = false; currentWebView?.reload() }
                    )
                    androidx.compose.material3.DropdownMenuItem(
                        text = { androidx.compose.material3.Text("Ouvrir dans le navigateur") },
                        onClick = {
                            menuExpanded = false
                            currentWebView?.url?.let { link ->
                                runCatching { appContext.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(link))) }
                            }
                        }
                    )
                }
            }
        }
    }
    }
}
