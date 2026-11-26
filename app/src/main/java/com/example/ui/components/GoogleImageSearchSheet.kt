package com.example.ui.components

import android.annotation.SuppressLint
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.model.GoogleSearchMode
import com.example.model.SearchEngineOption
import com.example.model.YouTubeUtils
import com.example.ui.theme.YtEmerald
import com.example.util.WebSearchUtils
import com.example.util.WebViewSafety
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private class ImageClickJsBridge(
    private val onImagePicked: (String) -> Unit
) {
    private val mainHandler = Handler(Looper.getMainLooper())

    @JavascriptInterface
    fun onImageClicked(url: String?) {
        val clean = url?.trim().orEmpty()
        if (clean.isNotBlank() && (clean.startsWith("http") || clean.startsWith("data:image"))) {
            mainHandler.post { onImagePicked(clean) }
        }
    }
}

private const val IMAGE_CLICK_INJECT_JS = """
(function() {
  if (window.__maginImgHooked) return;
  window.__maginImgHooked = true;
  document.addEventListener('click', function(e) {
    try {
      var target = e.target;
      var img = (target && target.tagName === 'IMG') ? target : (target && target.closest ? target.closest('img') : null);
      var aTag = (target && target.closest) ? target.closest('a') : null;
      var resolved = '';
      if (aTag && aTag.href && aTag.href.indexOf('imgurl=') !== -1) {
        var m = aTag.href.match(/[?&]imgurl=([^&]+)/);
        if (m && m[1]) {
          resolved = decodeURIComponent(m[1]);
        }
      }
      if (!resolved && img) {
        var rect = img.getBoundingClientRect();
        if (rect.width >= 36 && rect.height >= 36) {
          resolved = img.getAttribute('data-iurl') || img.getAttribute('data-src') || img.currentSrc || img.src || '';
        }
      }
      if (resolved && (resolved.indexOf('http') === 0 || resolved.indexOf('data:image') === 0)) {
        if (window.MaginImageBridge && window.MaginImageBridge.onImageClicked) {
          window.MaginImageBridge.onImageClicked(resolved);
        }
      }
    } catch (_) {}
  }, true);
})();
"""

/**
 * Full-screen in-app Google Search / Image Search experience.
 * Clicking any image pops a floating shrunken thumbnail in the top-right corner;
 * tapping that thumbnail plays a 360° spin animation and saves the image + context directly into Memories.
 */
@SuppressLint("SetJavaScriptEnabled", "ClickableViewAccessibility")
@Composable
fun GoogleImageSearchSheet(
    initialQuery: String,
    searchEngine: SearchEngineOption,
    searchMode: GoogleSearchMode = GoogleSearchMode.IMAGE_SEARCH,
    onAttachReferenceToMemory: (query: String, currentPageUrl: String?) -> Unit,
    onSaveImageToMemory: (imageUrl: String, query: String) -> Unit = { _, _ -> },
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val defaultQuery = if (searchMode == GoogleSearchMode.IMAGE_SEARCH) "inspiration photography" else "latest ideas"
    var query by remember { mutableStateOf(initialQuery.ifBlank { defaultQuery }) }

    fun buildTargetUrl(q: String): String {
        return when (searchMode) {
            GoogleSearchMode.IMAGE_SEARCH -> {
                if (searchEngine == SearchEngineOption.GOOGLE) {
                    WebSearchUtils.buildGoogleImagesUrl(q)
                } else {
                    WebSearchUtils.buildFactCheckUrl(q, searchEngine)
                }
            }
            GoogleSearchMode.WEB_SEARCH -> WebSearchUtils.buildFactCheckUrl(q, searchEngine)
        }
    }

    var activeUrl by remember { mutableStateOf(buildTargetUrl(query)) }
    var currentWebUrl by remember { mutableStateOf(activeUrl) }
    var progress by remember { mutableIntStateOf(0) }
    var canGoBack by remember { mutableStateOf(false) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var webViewInstanceKey by remember { mutableIntStateOf(0) }
    var rendererCrashCount by remember { mutableIntStateOf(0) }
    var useSoftwareLayer by remember { mutableStateOf(false) }
    var webViewUnavailable by remember { mutableStateOf(false) }

    var selectedImageUrl by remember { mutableStateOf<String?>(null) }
    var isSavingImage by remember { mutableStateOf(false) }
    var savedConfirm by remember { mutableStateOf(false) }
    val spinRotation = remember { Animatable(0f) }
    val thumbScale = remember { Animatable(1f) }

    BackHandler(enabled = true) {
        if (canGoBack && webViewRef?.canGoBack() == true) {
            webViewRef?.goBack()
        } else {
            onDismiss()
        }
    }

    fun submitSearch() {
        val target = buildTargetUrl(query)
        activeUrl = target
        webViewRef?.loadUrl(target)
    }

    fun triggerFloatingThumbnailSave(url: String) {
        if (isSavingImage) return
        scope.launch {
            isSavingImage = true
            savedConfirm = true
            onSaveImageToMemory(url, query)
            launch {
                thumbScale.animateTo(1.18f, tween(180))
                thumbScale.animateTo(1f, tween(220))
            }
            spinRotation.snapTo(0f)
            spinRotation.animateTo(
                targetValue = 360f,
                animationSpec = tween(durationMillis = 560, easing = FastOutSlowInEasing)
            )
            delay(650L)
            savedConfirm = false
            isSavingImage = false
            selectedImageUrl = null
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        ImmersiveDialogSystemBarsEffect()

        Surface(
            color = MaterialTheme.colorScheme.background,
            shape = RoundedCornerShape(0.dp),
            modifier = Modifier
                .fillMaxSize()
                .testTag("google_image_search_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
            ) {
                // Compact Top Google Search Bar
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        if (canGoBack) {
                            IconButton(
                                onClick = { webViewRef?.goBack() },
                                modifier = Modifier.size(38.dp)
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                            }
                        }

                        OutlinedTextField(
                            value = query,
                            onValueChange = { query = it },
                            placeholder = {
                                Text(
                                    if (searchMode == GoogleSearchMode.IMAGE_SEARCH) {
                                        "Search Google Images…"
                                    } else {
                                        "Search Google…"
                                    }
                                )
                            },
                            singleLine = true,
                            leadingIcon = { GoogleGLogo(size = 18.dp) },
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(onSearch = { submitSearch() }),
                            shape = RoundedCornerShape(26.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("image_search_modal_input")
                        )

                        Button(
                            onClick = { submitSearch() },
                            shape = CircleShape,
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp),
                            modifier = Modifier.size(44.dp)
                        ) {
                            Icon(Icons.Rounded.Search, contentDescription = "Search", modifier = Modifier.size(20.dp))
                        }

                        IconButton(
                            onClick = { YouTubeUtils.openExternalUrl(context, currentWebUrl) },
                            modifier = Modifier.size(38.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                contentDescription = "Open in browser",
                                modifier = Modifier.size(19.dp)
                            )
                        }

                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .size(38.dp)
                                .testTag("close_image_search_btn")
                        ) {
                            Icon(Icons.Rounded.Close, contentDescription = "Close")
                        }
                    }
                }

                if (progress in 1..99) {
                    LinearProgressIndicator(
                        progress = { progress / 100f },
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    HorizontalDivider()
                }

                // Full-screen WebView + Floating Shrunken Corner Image Saver
                Box(modifier = Modifier.weight(1f)) {
                    if (webViewUnavailable) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(24.dp)
                        ) {
                            GlassSurface(
                                shape = RoundedCornerShape(22.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(12.dp),
                                    modifier = Modifier.padding(24.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Refresh,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(36.dp)
                                    )
                                    Text(
                                        text = "Search Renderer Paused",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "The embedded web renderer stopped on this device. Reload in safe software mode or open in your browser.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center
                                    )
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        FilledTonalButton(
                                            onClick = {
                                                rendererCrashCount = 0
                                                useSoftwareLayer = true
                                                webViewUnavailable = false
                                                webViewInstanceKey++
                                            },
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text("Reload Safe")
                                        }
                                        Button(
                                            onClick = { YouTubeUtils.openExternalUrl(context, currentWebUrl) },
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text("Open Browser")
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        key(webViewInstanceKey) {
                            AndroidView(
                                factory = { ctx ->
                                    try {
                                        WebView(ctx).apply {
                                            layoutParams = ViewGroup.LayoutParams(
                                                ViewGroup.LayoutParams.MATCH_PARENT,
                                                ViewGroup.LayoutParams.MATCH_PARENT
                                            )
                                            isNestedScrollingEnabled = true
                                            overScrollMode = View.OVER_SCROLL_ALWAYS
                                            WebViewSafety.configureLayerAndRenderer(this, useSoftwareLayer)
                                            settings.javaScriptEnabled = true
                                            settings.domStorageEnabled = true
                                            settings.allowFileAccess = false
                                            settings.loadWithOverviewMode = true
                                            settings.useWideViewPort = true
                                            settings.cacheMode = WebSettings.LOAD_DEFAULT
                                            addJavascriptInterface(
                                                ImageClickJsBridge { imgUrl ->
                                                    selectedImageUrl = imgUrl
                                                },
                                                "MaginImageBridge"
                                            )
                                            setOnTouchListener { v, event ->
                                                v.parent?.requestDisallowInterceptTouchEvent(true)
                                                if (event.action == MotionEvent.ACTION_UP) {
                                                    val hit = (v as WebView).hitTestResult
                                                    if (hit.type == WebView.HitTestResult.IMAGE_TYPE ||
                                                        hit.type == WebView.HitTestResult.SRC_IMAGE_ANCHOR_TYPE
                                                    ) {
                                                        val extraUrl = hit.extra?.trim()
                                                        if (!extraUrl.isNullOrBlank() &&
                                                            (extraUrl.startsWith("http") || extraUrl.startsWith("data:image"))
                                                        ) {
                                                            selectedImageUrl = extraUrl
                                                        }
                                                    }
                                                }
                                                false
                                            }
                                            webChromeClient = object : WebChromeClient() {
                                                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                                    progress = newProgress
                                                }
                                            }
                                            webViewClient = object : WebViewClient() {
                                                override fun shouldOverrideUrlLoading(
                                                    view: WebView?,
                                                    request: WebResourceRequest?
                                                ): Boolean = false

                                                override fun onPageFinished(view: WebView?, url: String?) {
                                                    currentWebUrl = url ?: currentWebUrl
                                                    canGoBack = view?.canGoBack() == true
                                                    view?.evaluateJavascript(IMAGE_CLICK_INJECT_JS, null)
                                                }

                                                override fun doUpdateVisitedHistory(view: WebView?, url: String?, isReload: Boolean) {
                                                    super.doUpdateVisitedHistory(view, url, isReload)
                                                    currentWebUrl = url ?: currentWebUrl
                                                    canGoBack = view?.canGoBack() == true
                                                    view?.evaluateJavascript(IMAGE_CLICK_INJECT_JS, null)
                                                }

                                                override fun onRenderProcessGone(
                                                    view: WebView?,
                                                    detail: RenderProcessGoneDetail?
                                                ): Boolean {
                                                    val crashed = WebViewSafety.didRenderProcessCrash(detail)
                                                    Log.e(
                                                        "GoogleImageSearch",
                                                        "WebView renderer process gone (didCrash=$crashed, crashCount=$rendererCrashCount)"
                                                    )
                                                    WebViewSafety.destroyWebViewSafely(view, "MaginImageBridge")
                                                    if (webViewRef === view) {
                                                        webViewRef = null
                                                    }
                                                    if (rendererCrashCount < 2) {
                                                        rendererCrashCount += 1
                                                        useSoftwareLayer = true
                                                        webViewInstanceKey += 1
                                                    } else {
                                                        webViewUnavailable = true
                                                    }
                                                    return true
                                                }
                                            }
                                            loadUrl(activeUrl)
                                            webViewRef = this
                                        }
                                    } catch (t: Throwable) {
                                        Log.e("GoogleImageSearch", "Failed to initialize WebView", t)
                                        webViewUnavailable = true
                                        FrameLayout(ctx)
                                    }
                                },
                                onRelease = { view ->
                                    (view as? WebView)?.let { wv ->
                                        WebViewSafety.destroyWebViewSafely(wv, "MaginImageBridge")
                                        if (webViewRef === wv) {
                                            webViewRef = null
                                        }
                                    }
                                },
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }

                    // Floating Shrunken Clicked Image at the Top Corner -> Tap to Spin & Save to Memories
                    androidx.compose.animation.AnimatedVisibility(
                        visible = !selectedImageUrl.isNullOrBlank(),
                        enter = fadeIn() + scaleIn(),
                        exit = fadeOut() + scaleOut(),
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(top = 12.dp, end = 12.dp)
                    ) {
                        val pickedUrl = selectedImageUrl.orEmpty()
                        val req = remember(pickedUrl, context) {
                            ImageRequest.Builder(context).data(pickedUrl).build()
                        }
                        Column(
                            horizontalAlignment = Alignment.End,
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surface,
                                shadowElevation = 10.dp,
                                border = BorderStroke(
                                    2.dp,
                                    if (savedConfirm) YtEmerald else MaterialTheme.colorScheme.primary
                                ),
                                modifier = Modifier
                                    .size(72.dp)
                                    .graphicsLayer {
                                        rotationZ = spinRotation.value
                                        scaleX = thumbScale.value
                                        scaleY = thumbScale.value
                                    }
                                    .clip(RoundedCornerShape(16.dp))
                                    .clickable { triggerFloatingThumbnailSave(pickedUrl) }
                                    .testTag("floating_shrunken_image_save_btn")
                            ) {
                                Box(modifier = Modifier.fillMaxSize()) {
                                    AsyncImage(
                                        model = req,
                                        contentDescription = "Tap to save clicked image to Memories",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.BottomCenter)
                                            .fillMaxWidth()
                                            .background(
                                                if (savedConfirm) YtEmerald.copy(alpha = 0.9f)
                                                else Color.Black.copy(alpha = 0.68f)
                                            )
                                            .padding(vertical = 2.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                                        ) {
                                            Icon(
                                                imageVector = if (savedConfirm) Icons.Rounded.Check else Icons.Rounded.BookmarkAdd,
                                                contentDescription = null,
                                                tint = Color.White,
                                                modifier = Modifier.size(11.dp)
                                            )
                                            Text(
                                                text = if (savedConfirm) "Saved" else "Save",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = Color.White
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Bottom Save Discovery to Memory bar
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (selectedImageUrl != null) "Tap the top-corner image to spin & save" else "Tap any image to preview & save",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = currentWebUrl,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Button(
                            onClick = {
                                val currentImg = selectedImageUrl
                                if (!currentImg.isNullOrBlank()) {
                                    triggerFloatingThumbnailSave(currentImg)
                                } else {
                                    onAttachReferenceToMemory(query, currentWebUrl)
                                    onDismiss()
                                }
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = Color.White
                            ),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.testTag("save_image_search_to_memory")
                        ) {
                            Icon(Icons.Rounded.BookmarkAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (selectedImageUrl != null) "Save Image" else "Attach Note")
                        }
                    }
                }
            }
        }
    }
}
