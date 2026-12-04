package com.absolute.maginx.ui

import android.annotation.SuppressLint
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

/** True when a code block is a runnable web page (the MAGIN X answer to ChatGPT's website-builder apps). */
fun isRunnableHtml(lang: String, code: String): Boolean {
    val l = lang.trim().lowercase()
    val c = code.trimStart()
    return l == "html" || l == "htm" || c.startsWith("<!doctype html", ignoreCase = true) || c.startsWith("<html", ignoreCase = true)
}

/** Full-screen live preview of AI-written HTML/CSS/JS. Sandboxed: no file access and no JavaScript bridge. */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun HtmlPreviewDialog(html: String, onClose: () -> Unit) {
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(Modifier.fillMaxSize().background(Color.White)) {
            Row(
                Modifier.fillMaxWidth().background(Mx.Surface2).padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Preview", color = Mx.Text, fontSize = 16.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f).padding(start = 8.dp))
                Text(
                    "Close", color = Mx.Blue, fontSize = 15.sp,
                    modifier = Modifier.clip(RoundedCornerShape(50)).clickable { onClose() }.padding(horizontal = 14.dp, vertical = 8.dp)
                )
            }
            AndroidView(
                factory = { ctx ->
                    WebView(ctx).apply {
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.allowFileAccess = false
                        settings.allowContentAccess = false
                        webViewClient = WebViewClient()
                        webChromeClient = WebChromeClient()
                        loadDataWithBaseURL("https://preview.maginx.app/", html, "text/html", "utf-8", null)
                    }
                },
                modifier = Modifier.fillMaxSize().navigationBarsPadding()
            )
        }
    }
}
