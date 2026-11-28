package com.example.ui.components

import android.annotation.SuppressLint
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.model.MemoryItem
import com.example.model.YouTubeUtils
import com.example.ui.theme.IchigoCyan
import com.example.util.WebViewSafety
import kotlin.math.roundToInt

/**
 * Floating draggable corner YouTube mini-player that stays active across the feed
 * while keeping chrome cropped out via 135% youtube-nocookie iframe scaling.
 */
@Composable
fun FloatingMiniPlayer(
    memory: MemoryItem,
    initialOffsetX: Float,
    initialOffsetY: Float,
    onOffsetSaved: (Float, Float) -> Unit,
    onExpand: (MemoryItem) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val videoId = remember(memory.youtubeUrl) { YouTubeUtils.extractVideoId(memory.youtubeUrl) } ?: return
    var offsetX by remember { mutableFloatStateOf(initialOffsetX) }
    var offsetY by remember { mutableFloatStateOf(initialOffsetY) }
    var isMuted by remember(memory.id) { mutableStateOf(false) }
    var isPaused by remember(memory.id) { mutableStateOf(false) }
    var webRef by remember { mutableStateOf<WebView?>(null) }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = Color(0xFF0D1017),
        border = BorderStroke(1.5.dp, IchigoCyan.copy(alpha = 0.7f)),
        shadowElevation = 10.dp,
        modifier = modifier
            .offset { IntOffset(offsetX.roundToInt(), offsetY.roundToInt()) }
            .width(196.dp)
            .pointerInput(Unit) {
                detectDragGestures(
                    onDrag = { change, dragAmount ->
                        change.consume()
                        offsetX = (offsetX + dragAmount.x).coerceIn(-450f, 450f)
                        offsetY = (offsetY + dragAmount.y).coerceIn(-850f, 350f)
                    },
                    onDragEnd = { onOffsetSaved(offsetX, offsetY) },
                    onDragCancel = { onOffsetSaved(offsetX, offsetY) }
                )
            }
            .testTag("floating_mini_player")
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp))
                    .background(Color.Black)
            ) {
                CroppedYouTubeMiniWebView(
                    videoId = videoId,
                    isMuted = isMuted,
                    onWebViewReady = { webRef = it },
                    modifier = Modifier.fillMaxSize()
                )
                IconButton(
                    onClick = onClose,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(2.dp)
                        .size(36.dp)
                        .background(Color.Black.copy(alpha = 0.65f), CircleShape)
                        .testTag("mini_player_close_btn")
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close mini player", tint = Color.White, modifier = Modifier.size(16.dp))
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Text(
                    text = memory.title.ifBlank { "Playing Clip" },
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = {
                        isMuted = !isMuted
                        val cmd = if (isMuted) "mute" else "unMute"
                        webRef?.evaluateJavascript("window.postMiniYt && window.postMiniYt('$cmd', []);", null)
                    },
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = if (isMuted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                        contentDescription = "Mute toggle",
                        tint = IchigoCyan,
                        modifier = Modifier.size(16.dp)
                    )
                }
                IconButton(
                    onClick = {
                        isPaused = !isPaused
                        val cmd = if (isPaused) "pauseVideo" else "playVideo"
                        webRef?.evaluateJavascript("window.postMiniYt && window.postMiniYt('$cmd', []);", null)
                    },
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = if (isPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                        contentDescription = "Play pause",
                        tint = Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                }
                IconButton(
                    onClick = { onExpand(memory) },
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.OpenInFull,
                        contentDescription = "Expand player",
                        tint = IchigoCyan,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun CroppedYouTubeMiniWebView(
    videoId: String,
    isMuted: Boolean,
    onWebViewReady: (WebView) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val safeId = remember(videoId) { videoId.replace(Regex("[^A-Za-z0-9_-]"), "") }
    val muteFlag = if (isMuted) 1 else 0
    val html = remember(safeId) {
        val embed =
            "https://www.youtube-nocookie.com/embed/$safeId?autoplay=1&mute=$muteFlag&loop=1&playlist=$safeId&controls=0&modestbranding=1&rel=0&showinfo=0&iv_load_policy=3&playsinline=1&disablekb=1&enablejsapi=1"
        """
            <!DOCTYPE html><html><head>
            <meta name="viewport" content="width=device-width,initial-scale=1,maximum-scale=1,user-scalable=no">
            <style>
            html,body{margin:0;padding:0;width:100%;height:100%;background:#000;overflow:hidden}
            .wrap{position:relative;width:100%;height:100%;overflow:hidden;background:#000}
            #ytmini{position:absolute;width:135%;height:135%;left:-17.5%;top:-17.5%;border:0;pointer-events:none}
            </style></head><body><div class="wrap">
            <iframe id="ytmini" src="$embed" allow="autoplay; encrypted-media; picture-in-picture" allowfullscreen></iframe>
            </div><script>
            window.postMiniYt = function(f, a){
              var el = document.getElementById('ytmini');
              if(el && el.contentWindow){
                el.contentWindow.postMessage(JSON.stringify({event:'command',func:f,args:a||[]}), '*');
              }
            };
            </script></body></html>
        """.trimIndent()
    }

    AndroidView(
        factory = { ctx ->
            runCatching {
                WebView(ctx).apply {
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                    setBackgroundColor(android.graphics.Color.BLACK)
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.mediaPlaybackRequiresUserGesture = false
                    settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                    runCatching { CookieManager.getInstance().setAcceptCookie(true) }
                    webViewClient = WebViewClient()
                    loadDataWithBaseURL("https://www.youtube-nocookie.com", html, "text/html", "UTF-8", null)
                    onWebViewReady(this)
                }
            }.getOrElse { FrameLayout(ctx) }
        },
        onRelease = { view ->
            (view as? WebView)?.let { wv ->
                WebViewSafety.destroyWebViewSafely(wv)
            }
        },
        modifier = modifier
    )
}
