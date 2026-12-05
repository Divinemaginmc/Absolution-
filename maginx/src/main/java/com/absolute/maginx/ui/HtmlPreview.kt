package com.absolute.maginx.ui

import android.annotation.SuppressLint
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.LaptopMac
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Smartphone
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.absolute.maginx.util.Media
import java.io.File

/** True when a code block is a runnable web page (the MAGIN X answer to ChatGPT's website-builder apps). */
fun isRunnableHtml(lang: String, code: String): Boolean {
    val l = lang.trim().lowercase()
    val c = code.trimStart()
    return l == "html" || l == "htm" || c.startsWith("<!doctype html", ignoreCase = true) || c.startsWith("<html", ignoreCase = true)
}

/** Full-screen live preview of AI-written HTML/CSS/JS with reload, responsive viewport toggle, and .html share. */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun HtmlPreviewDialog(html: String, onClose: () -> Unit) {
    val ctx = LocalContext.current
    var webRef by remember { mutableStateOf<WebView?>(null) }
    var progress by remember { mutableIntStateOf(0) }
    var mobileFrame by remember { mutableStateOf(false) }
    var canGoBack by remember { mutableStateOf(false) }

    BackHandler(enabled = canGoBack) {
        webRef?.goBack()
    }
    DisposableEffect(Unit) {
        onDispose {
            webRef?.apply {
                stopLoading()
                loadUrl("about:blank")
                destroy()
            }
            webRef = null
        }
    }

    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(Modifier.fillMaxSize().background(Mx.Bg)) {
            Row(
                Modifier.fillMaxWidth().background(Mx.Surface2).statusBarsPadding().padding(horizontal = 6.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onClose, modifier = Modifier.testTag("html_preview_close_button")) {
                    Icon(Icons.Outlined.Close, "Close preview", tint = Mx.Text)
                }
                Text("Preview", color = Mx.Text, fontSize = 16.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                IconButton(
                    onClick = { mobileFrame = !mobileFrame },
                    modifier = Modifier.testTag("html_preview_viewport_toggle")
                ) {
                    Icon(
                        if (mobileFrame) Icons.Outlined.LaptopMac else Icons.Outlined.Smartphone,
                        if (mobileFrame) "Full width" else "Phone width",
                        tint = if (mobileFrame) Mx.Blue else Mx.Text
                    )
                }
                IconButton(
                    onClick = { webRef?.loadDataWithBaseURL("https://preview.maginx.app/", html, "text/html", "utf-8", null) },
                    modifier = Modifier.testTag("html_preview_reload_button")
                ) {
                    Icon(Icons.Outlined.Refresh, "Reload", tint = Mx.Text)
                }
                IconButton(
                    onClick = {
                        runCatching {
                            val out = File(ctx.cacheDir, "maginx_preview.html")
                            out.writeText(html)
                            Media.share(ctx, out, "text/html")
                        }
                    },
                    modifier = Modifier.testTag("html_preview_share_button")
                ) {
                    Icon(Icons.Outlined.Share, "Share HTML", tint = Mx.Text)
                }
            }
            if (progress in 1..99) {
                LinearProgressIndicator(
                    progress = { progress / 100f },
                    color = Mx.Blue,
                    trackColor = Mx.Surface2,
                    modifier = Modifier.fillMaxWidth().height(2.dp)
                )
            }
            Box(
                Modifier.weight(1f).fillMaxWidth().background(if (mobileFrame) Color(0xFF141418) else Color.White).navigationBarsPadding(),
                contentAlignment = Alignment.TopCenter
            ) {
                val frameModifier = if (mobileFrame) Modifier.widthIn(max = 390.dp).fillMaxWidth().fillMaxHeight() else Modifier.fillMaxSize()
                AndroidView(
                    factory = { c ->
                        WebView(c).apply {
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            settings.allowFileAccess = false
                            settings.allowContentAccess = false
                            webViewClient = object : WebViewClient() {
                                override fun onPageFinished(view: WebView?, url: String?) {
                                    canGoBack = view?.canGoBack() == true
                                }
                            }
                            webChromeClient = object : WebChromeClient() {
                                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                    progress = newProgress
                                }
                            }
                            loadDataWithBaseURL("https://preview.maginx.app/", html, "text/html", "utf-8", null)
                            webRef = this
                        }
                    },
                    modifier = frameModifier
                )
            }
        }
    }
}
