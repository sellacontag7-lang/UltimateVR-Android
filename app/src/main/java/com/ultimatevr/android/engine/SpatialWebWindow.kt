package com.ultimatevr.android.engine

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.SurfaceTexture
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import android.view.Surface
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import kotlin.math.abs

@SuppressLint("SetJavaScriptEnabled")
class SpatialWebWindow(
    context: Context,
    val id: String,
    val title: String,
    val initialUrl: String,
    val oesTextureId: Int,
    val widthPx: Int = 1280,
    val heightPx: Int = 720
) {
    var posX: Float = 0f
    var posY: Float = 0f
    var posZ: Float = -2.2f
    var rotationY: Float = 0f
    var baseScale: Float = 1.0f
    var isPinned: Boolean = false

    private var savedPosX: Float = 0f
    private var savedPosY: Float = 0f
    private var savedPosZ: Float = -2.2f

    var currentComputedScale: Float = 1.0f
    var currentAlpha: Float = 1.0f
    var isVisibleInFrustum: Boolean = true
    var isHovered: Boolean = false

    val surfaceTexture = SurfaceTexture(oesTextureId).apply {
        setDefaultBufferSize(widthPx, heightPx)
    }
    private val surface = Surface(surfaceTexture)
    private val mainHandler = Handler(Looper.getMainLooper())

    val webView: WebView = WebView(context).apply {
        layout(0, 0, widthPx, heightPx)
        settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            databaseEnabled = true
            mediaPlaybackRequiresUserGesture = false
            useWideViewPort = true
            loadWithOverviewMode = true
            setSupportZoom(true)
            builtInZoomControls = true
            displayZoomControls = false
            userAgentString = "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
            mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
        }
        CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
        webViewClient = WebViewClient()
        webChromeClient = WebChromeClient()
        loadUrl(initialUrl)
    }

    fun saveAnchor() {
        savedPosX = posX
        savedPosY = posY
        savedPosZ = posZ
    }

    fun restoreAnchor() {
        posX = savedPosX
        posY = savedPosY
        posZ = savedPosZ
        baseScale = 1.0f
    }

    fun updateSpatialPhysics(userZ: Float = 0f) {
        val distance = abs(posZ - userZ).coerceAtLeast(0.55f)
        val distanceFactor = (2.2f / distance).coerceIn(0.42f, 2.1f)
        val targetScale = baseScale * distanceFactor
        currentComputedScale += (targetScale - currentComputedScale) * 0.16f

        currentAlpha = when {
            distance < 4.2f -> 1.0f
            distance in 4.2f..6.0f -> 1.0f - ((distance - 4.2f) / 1.8f)
            else -> 0.0f
        }
        isVisibleInFrustum = currentAlpha > 0.02f
    }

    fun renderWebViewToTexture() {
        if (!surface.isValid || !isVisibleInFrustum) return
        try {
            val canvas = surface.lockHardwareCanvas()
            webView.draw(canvas)
            surface.unlockCanvasAndPost(canvas)
            surfaceTexture.updateTexImage()
        } catch (_: Exception) {
        }
    }

    fun injectPointerEvent(u: Float, v: Float, action: Int) {
        val pixelX = u.coerceIn(0f, 1f) * widthPx
        val pixelY = v.coerceIn(0f, 1f) * heightPx
        mainHandler.post {
            val now = SystemClock.uptimeMillis()
            val event = MotionEvent.obtain(now, now, action, pixelX, pixelY, 0)
            webView.dispatchTouchEvent(event)
            event.recycle()
        }
    }

    fun destroy() {
        mainHandler.post {
            webView.stopLoading()
            webView.destroy()
            surface.release()
            surfaceTexture.release()
        }
    }
}
