package eu.kelosocial.android

import android.annotation.SuppressLint
import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.compose.AsyncImagePainter
import kotlinx.coroutines.delay

private const val KELO_URL = "https://kelosocial.eu"
private const val KELO_LOGO_URL = "https://kelosocial.sirv.com/logo.png"

class MainActivity : ComponentActivity() {
    private var keloWebView: WebView? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setFlags(
            WindowManager.LayoutParams.FLAG_FULLSCREEN,
            WindowManager.LayoutParams.FLAG_FULLSCREEN
        )

        setContent {
            KeloApp(
                onWebViewCreated = { webView -> keloWebView = webView }
            )
        }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                val webView = keloWebView
                if (webView != null && webView.canGoBack()) {
                    webView.goBack()
                } else {
                    finish()
                }
            }
        })
    }

    override fun onSaveInstanceState(outState: Bundle) {
        keloWebView?.saveState(outState)
        super.onSaveInstanceState(outState)
    }

    override fun onDestroy() {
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
private fun KeloApp(onWebViewCreated: (WebView) -> Unit) {
    var showWebsite by remember { mutableStateOf(false) }
    var logoLoaded by remember { mutableStateOf(false) }
    var logoFailed by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        // Keep the animated brand screen visible briefly, but never block startup on the CDN.
        delay(2600)
        showWebsite = true
    }

    androidx.compose.animation.Crossfade(
        targetState = showWebsite,
        animationSpec = tween(durationMillis = 450),
        label = "startup-to-website"
    ) { websiteVisible ->
        if (websiteVisible) {
            KeloWebViewScreen(onWebViewCreated)
        } else {
            KeloSplashScreen(
                onLogoLoaded = { logoLoaded = true },
                onLogoFailed = { logoFailed = true }
            )
        }
    }
}

@Composable
private fun KeloSplashScreen(
    onLogoLoaded: () -> Unit,
    onLogoFailed: () -> Unit
) {
    var logoReady by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (logoReady) 1f else 0.82f,
        animationSpec = tween(850, easing = FastOutSlowInEasing),
        label = "logo-scale"
    )
    val alpha by animateFloatAsState(
        targetValue = if (logoReady) 1f else 0.25f,
        animationSpec = tween(850),
        label = "logo-alpha"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.White),
        contentAlignment = Alignment.Center
    ) {
        AsyncImage(
            model = KELO_LOGO_URL,
            contentDescription = "Kelo Social",
            modifier = Modifier
                .size(156.dp)
                .scale(scale)
                .graphicsLayer { this.alpha = alpha },
            contentScale = ContentScale.Fit,
            onState = { state ->
                when (state) {
                    is AsyncImagePainter.State.Success -> {
                        logoReady = true
                        onLogoLoaded()
                    }
                    is AsyncImagePainter.State.Error -> onLogoFailed()
                    else -> Unit
                }
            }
        )
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun KeloWebViewScreen(onWebViewCreated: (WebView) -> Unit) {
    AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { context ->
            val webView = WebView(context)
            CookieManager.getInstance().apply {
                setAcceptCookie(true)
                setAcceptThirdPartyCookies(webView, true)
            }
            webView.apply {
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
                webChromeClient = WebChromeClient()
                webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(
                        view: WebView,
                        request: WebResourceRequest
                    ): Boolean {
                        val uri = request.url
                        return when (uri.scheme?.lowercase()) {
                            "http", "https" -> false
                            "mailto", "tel", "sms" -> {
                                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, uri)) }
                                true
                            }
                            else -> true
                        }
                    }
                }
                onWebViewCreated(this)
                loadUrl(KELO_URL)
            }
        }
    )
}
