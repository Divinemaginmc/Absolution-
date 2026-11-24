package com.example.util

import android.os.Build
import android.view.View
import android.view.ViewGroup
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebView

/**
 * Hardens embedded WebViews against Chromium renderer terminations (onRenderProcessGone)
 * and avoids forcing hardware FBO/DRM rendernode allocation on virtualized GPUs.
 */
object WebViewSafety {

    fun configureLayerAndRenderer(
        webView: WebView,
        useSoftwareLayer: Boolean
    ) {
        val targetLayer = if (useSoftwareLayer) {
            View.LAYER_TYPE_SOFTWARE
        } else {
            View.LAYER_TYPE_NONE
        }
        webView.setLayerType(targetLayer, null)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            runCatching {
                webView.setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_BOUND, true)
            }
        }
    }

    fun didRenderProcessCrash(detail: RenderProcessGoneDetail?): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            detail?.didCrash() == true
        } else {
            true
        }
    }

    fun destroyWebViewSafely(
        webView: WebView?,
        jsInterfaceName: String? = null
    ) {
        if (webView == null) return
        runCatching { webView.stopLoading() }
        if (!jsInterfaceName.isNullOrBlank()) {
            runCatching { webView.removeJavascriptInterface(jsInterfaceName) }
        }
        runCatching { webView.onPause() }
        runCatching { webView.webChromeClient = null }
        runCatching { webView.clearHistory() }
        runCatching { webView.removeAllViews() }
        runCatching { (webView.parent as? ViewGroup)?.removeView(webView) }
        runCatching { webView.destroy() }
    }
}
