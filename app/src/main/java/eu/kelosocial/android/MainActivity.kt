package eu.kelosocial.android

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.ContentValues
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.core.view.WindowCompat

class MainActivity : ComponentActivity() {
    private lateinit var webView: WebView
    private var fileChooserCallback: android.webkit.ValueCallback<Array<Uri>>? = null
    private var pendingCaptureUri: Uri? = null
    private var pendingCaptureIsVideo = false
    private var captureWaitingForPermission = false
    private var initialPageLoaded = false

    private val takePicture = registerForActivityResult(ActivityResultContracts.TakePicture()) { success ->
        completeFileChooser(success)
    }

    private val captureVideo = registerForActivityResult(ActivityResultContracts.CaptureVideo()) { success ->
        completeFileChooser(success)
    }

    private val filePicker = registerForActivityResult(ActivityResultContracts.GetMultipleContents()) { uris ->
        fileChooserCallback?.onReceiveValue(uris.toTypedArray())
        clearFileChooser()
    }

    private val cameraPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted && captureWaitingForPermission) {
            launchCapture(pendingCaptureIsVideo)
        } else if (captureWaitingForPermission) {
            Toast.makeText(this, "L'autorisation de la caméra est nécessaire pour prendre une photo ou une vidéo.", Toast.LENGTH_LONG).show()
            finishFileChooser(null)
        }
        captureWaitingForPermission = false
    }

    private val notificationPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        val splashScreen = installSplashScreen()
        splashScreen.setKeepOnScreenCondition { !initialPageLoaded }
        Handler(Looper.getMainLooper()).postDelayed({ initialPageLoaded = true }, 12_000)
        super.onCreate(savedInstanceState)
        WindowCompat.enableEdgeToEdge(window)
        createNotificationChannel()
        requestNotificationPermission()

        webView = WebView(this).apply {
            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                mediaPlaybackRequiresUserGesture = true
                allowFileAccess = false
                allowContentAccess = true
                javaScriptCanOpenWindowsAutomatically = false
                setSupportMultipleWindows(false)
                cacheMode = WebSettings.LOAD_DEFAULT
                mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                userAgentString = "$userAgentString KeloSocialAndroid/1.0"
            }

            CookieManager.getInstance().setAcceptCookie(true)
            CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)

            webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView, url: String?) {
                    super.onPageFinished(view, url)
                    initialPageLoaded = true
                }

                override fun onReceivedError(
                    view: WebView,
                    request: WebResourceRequest,
                    error: android.webkit.WebResourceError
                ) {
                    super.onReceivedError(view, request, error)
                    if (request.isForMainFrame) initialPageLoaded = true
                }

                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                    val uri = request.url
                    val scheme = uri.scheme?.lowercase() ?: return true
                    if (scheme != "http" && scheme != "https") {
                        return try {
                            startActivity(Intent(Intent.ACTION_VIEW, uri))
                            true
                        } catch (_: Exception) {
                            true
                        }
                    }

                    val host = uri.host?.lowercase() ?: return true
                    if (isTrustedKeloHost(host)) return false

                    return try {
                        startActivity(Intent(Intent.ACTION_VIEW, uri))
                        true
                    } catch (_: Exception) {
                        true
                    }
                }
            }

            webChromeClient = object : WebChromeClient() {
                override fun onShowFileChooser(
                    webView: WebView?,
                    filePathCallback: android.webkit.ValueCallback<Array<Uri>>?,
                    fileChooserParams: FileChooserParams?
                ): Boolean {
                    this@MainActivity.fileChooserCallback?.onReceiveValue(null)
                    this@MainActivity.fileChooserCallback = filePathCallback

                    val acceptTypes = fileChooserParams?.acceptTypes
                        ?.filter { it.isNotBlank() }
                        ?: emptyList()
                    val wantsVideo = acceptTypes.any { it.startsWith("video/") }
                    val wantsImage = acceptTypes.any { it.startsWith("image/") } || !wantsVideo
                    val captureRequested = fileChooserParams?.isCaptureEnabled == true

                    if (captureRequested && (wantsImage || wantsVideo)) {
                        pendingCaptureIsVideo = wantsVideo
                        if (ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
                            launchCapture(wantsVideo)
                        } else {
                            captureWaitingForPermission = true
                            cameraPermission.launch(Manifest.permission.CAMERA)
                        }
                        return true
                    }

                    return try {
                        filePicker.launch(
                            when {
                                wantsVideo -> "video/*"
                                wantsImage -> "image/*"
                                else -> "*/*"
                            }
                        )
                        true
                    } catch (_: Exception) {
                        finishFileChooser(null)
                        Toast.makeText(this@MainActivity, "Impossible d'ouvrir les fichiers.", Toast.LENGTH_SHORT).show()
                        false
                    }
                }
            }

            if (savedInstanceState == null) {
                loadUrl("https://kelosocial.eu")
            } else {
                restoreState(savedInstanceState)
            }
        }

        setContentView(webView)

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (::webView.isInitialized && webView.canGoBack()) {
                    webView.goBack()
                } else {
                    finish()
                }
            }
        })
    }

    private fun isTrustedKeloHost(host: String): Boolean {
        return host == "kelosocial.eu" ||
            host.endsWith(".kelosocial.eu") ||
            host == "kelo-id.eu" ||
            host.endsWith(".kelo-id.eu")
    }

    private fun launchCapture(video: Boolean) {
        val uri = createCaptureUri(video)
        if (uri == null) {
            finishFileChooser(null)
            Toast.makeText(this, "Impossible de préparer le fichier média.", Toast.LENGTH_SHORT).show()
            return
        }
        pendingCaptureUri = uri
        try {
            if (video) captureVideo.launch(uri) else takePicture.launch(uri)
        } catch (_: Exception) {
            contentResolver.delete(uri, null, null)
            pendingCaptureUri = null
            finishFileChooser(null)
            Toast.makeText(this, "Impossible d'ouvrir la caméra.", Toast.LENGTH_SHORT).show()
        }
    }

    private fun completeFileChooser(success: Boolean) {
        val uri = pendingCaptureUri
        if (success && uri != null) {
            fileChooserCallback?.onReceiveValue(arrayOf(uri))
            clearFileChooser()
        } else {
            if (uri != null) contentResolver.delete(uri, null, null)
            finishFileChooser(null)
        }
        pendingCaptureUri = null
    }

    private fun finishFileChooser(value: Array<Uri>?) {
        fileChooserCallback?.onReceiveValue(value)
        clearFileChooser()
        pendingCaptureUri = null
    }

    private fun clearFileChooser() {
        fileChooserCallback = null
        pendingCaptureUri = null
        captureWaitingForPermission = false
    }

    private fun createCaptureUri(video: Boolean): Uri? {
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, "kelo_" + System.currentTimeMillis() + if (video) ".mp4" else ".jpg")
            put(MediaStore.MediaColumns.MIME_TYPE, if (video) "video/mp4" else "image/jpeg")
        }
        val collection = if (video) MediaStore.Video.Media.EXTERNAL_CONTENT_URI else MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        return contentResolver.insert(collection, values)
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                "kelo_social",
                "Kelo Social",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Notifications de Kelo Social"
            }
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    private fun requestNotificationPermission() {
        if (
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        if (::webView.isInitialized) webView.saveState(outState)
        super.onSaveInstanceState(outState)
    }

    override fun onDestroy() {
        if (::webView.isInitialized) {
            webView.stopLoading()
            webView.webChromeClient = null
            webView.webViewClient = WebViewClient()
            webView.destroy()
        }
        fileChooserCallback?.onReceiveValue(null)
        fileChooserCallback = null
        super.onDestroy()
    }
}
