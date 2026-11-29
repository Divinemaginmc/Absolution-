package com.example.ui.components

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.webkit.ConsoleMessage
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil.compose.AsyncImage
import com.example.R
import com.example.data.ArcadeCatalog
import com.example.data.ArcadeCatalogSnapshot
import com.example.data.ArcadeCatalogSource
import com.example.data.ArcadeEmbedMode
import com.example.data.ArcadeGame
import com.example.ui.theme.IchigoCyan
import com.example.ui.theme.ObsidianCanvas
import com.example.ui.theme.ObsidianMemoryAmber
import com.example.ui.theme.ObsidianMutedText
import com.example.ui.theme.ObsidianPrimaryText
import com.example.util.WebNavigationDecision
import com.example.util.WebViewSafety
import com.example.util.triggerHapticPulse
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale

private const val ALL_CATEGORIES = "__all__"

/** Thumbnails shipped inside the APK, referenced from Supabase as `bundled:<name>`. */
private val BundledThumbnails: Map<String, Int> = mapOf(
    "thumb_astray" to R.drawable.thumb_astray,
    "thumb_tower_stack" to R.drawable.thumb_tower_stack
)

/**
 * Arcade of curated, WebView-compatible HTML5 games. The list comes from the Supabase `games`
 * table (so new games can be added without rebuilding the APK), with the last synced list and a
 * built-in curated list as instant offline fallbacks.
 */
@Composable
fun ArcadeDialog(
    onShowToast: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var snapshot by remember { mutableStateOf(ArcadeCatalog.initialSnapshot(context)) }
    var isRefreshing by remember { mutableStateOf(false) }
    var selectedCategory by remember { mutableStateOf(ALL_CATEGORIES) }
    var activeGame by remember { mutableStateOf<ArcadeGame?>(null) }
    var localToast by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(localToast) {
        if (!localToast.isNullOrBlank()) {
            delay(2400)
            localToast = null
        }
    }

    fun refresh(userInitiated: Boolean) {
        if (isRefreshing) return
        if (!ArcadeCatalog.isSupabaseConfigured) {
            if (userInitiated) localToast = "Supabase isn't configured — showing built-in games"
            return
        }
        isRefreshing = true
        scope.launch {
            ArcadeCatalog.refreshFromSupabase(context)
                .onSuccess { fresh: ArcadeCatalogSnapshot ->
                    snapshot = fresh
                    if (userInitiated) localToast = "Synced ${fresh.games.size} games"
                }
                .onFailure {
                    if (userInitiated) localToast = "Offline — showing saved games"
                }
            isRefreshing = false
        }
    }

    LaunchedEffect(Unit) { refresh(userInitiated = false) }

    val games = snapshot.games
    val categories = remember(games) { games.map { it.category }.filter { it.isNotBlank() }.distinct() }
    // If a refresh removes the selected category, fall back to "All" without writing state here.
    val activeCategory = if (selectedCategory in categories) selectedCategory else ALL_CATEGORIES
    val visibleGames = remember(games, activeCategory) {
        if (activeCategory == ALL_CATEGORIES) games else games.filter { it.category == activeCategory }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        ImmersiveDialogSystemBarsEffect()
        BackHandler {
            if (activeGame != null) activeGame = null else onDismiss()
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(Color(0xFF070B14), ObsidianCanvas, Color(0xFF04060A))
                    )
                )
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                ArcadeHeader(
                    gameCount = games.size,
                    source = snapshot.source,
                    isRefreshing = isRefreshing,
                    onBack = onDismiss,
                    onRefresh = {
                        triggerHapticPulse(context, 12L)
                        refresh(userInitiated = true)
                    }
                )

                if (categories.size > 1) {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        item(key = ALL_CATEGORIES) {
                            ArcadeCategoryChip(
                                label = "All",
                                selected = activeCategory == ALL_CATEGORIES,
                                onClick = { selectedCategory = ALL_CATEGORIES }
                            )
                        }
                        items(categories, key = { "cat_$it" }) { category ->
                            ArcadeCategoryChip(
                                label = category,
                                selected = activeCategory == category,
                                onClick = {
                                    triggerHapticPulse(context, 10L)
                                    selectedCategory = category
                                }
                            )
                        }
                    }
                }

                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 160.dp),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 32.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .testTag("arcade_game_grid")
                ) {
                    items(visibleGames, key = { it.id }) { game ->
                        ArcadeGameCard(
                            game = game,
                            onClick = {
                                triggerHapticPulse(context, 14L)
                                activeGame = game
                            }
                        )
                    }
                }
            }

            ChromeToastOverlay(
                message = localToast,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 20.dp)
            )
        }
    }

    activeGame?.let { game ->
        GamePlayerModal(
            game = game,
            onShowToast = onShowToast,
            onExit = { activeGame = null }
        )
    }
}

@Composable
private fun ArcadeHeader(
    gameCount: Int,
    source: ArcadeCatalogSource,
    isRefreshing: Boolean,
    onBack: () -> Unit,
    onRefresh: () -> Unit
) {
    Surface(
        color = Color(0xFF101420).copy(alpha = 0.94f),
        border = BorderStroke(1.dp, ChromeBorderBrush),
        shape = RoundedCornerShape(bottomStart = 20.dp, bottomEnd = 20.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp)
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("arcade_close_btn")
            ) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = ObsidianPrimaryText)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "ARCADE",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 0.8.sp,
                    color = ObsidianPrimaryText
                )
                Text(
                    text = "$gameCount games • " + when (source) {
                        ArcadeCatalogSource.SUPABASE -> "Synced from Supabase"
                        ArcadeCatalogSource.CACHED -> "Saved list"
                        ArcadeCatalogSource.BUILT_IN -> "Built-in list"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = ObsidianMutedText
                )
            }
            IconButton(
                onClick = onRefresh,
                enabled = !isRefreshing,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("arcade_refresh_btn")
            ) {
                if (isRefreshing) {
                    CircularProgressIndicator(color = IchigoCyan, strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
                } else {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Refresh games", tint = IchigoCyan)
                }
            }
        }
    }
}

@Composable
private fun ArcadeCategoryChip(label: String, selected: Boolean, onClick: () -> Unit) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = {
            Text(
                text = label,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                maxLines = 1
            )
        },
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = IchigoCyan.copy(alpha = 0.22f),
            selectedLabelColor = IchigoCyan,
            containerColor = Color(0xFF141925),
            labelColor = ObsidianMutedText
        )
    )
}

@Composable
private fun ArcadeGameCard(game: ArcadeGame, onClick: () -> Unit) {
    val imageModel: Any? = remember(game.thumbnail) {
        val bundled = game.bundledThumbnailName
        when {
            bundled != null -> BundledThumbnails[bundled]
            game.thumbnail.isNotBlank() -> game.thumbnail
            else -> null
        }
    }
    var imageFailed by remember(game.thumbnail) { mutableStateOf(false) }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = Color(0xFF111622).copy(alpha = 0.96f),
        border = BorderStroke(1.dp, ChromeBorderBrush),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .testTag("arcade_game_card_${game.id}")
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 10f)
                    .background(placeholderBrush(game.title))
            ) {
                if (imageModel == null || imageFailed) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.align(Alignment.Center)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SportsEsports,
                            contentDescription = null,
                            tint = Color.White.copy(alpha = 0.85f),
                            modifier = Modifier.size(34.dp)
                        )
                        Text(
                            text = game.title,
                            color = Color.White,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 8.dp)
                        )
                    }
                } else {
                    AsyncImage(
                        model = imageModel,
                        contentDescription = game.title,
                        contentScale = ContentScale.Crop,
                        onError = { imageFailed = true },
                        modifier = Modifier.fillMaxSize()
                    )
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = Color.Black.copy(alpha = 0.62f),
                    border = BorderStroke(1.dp, ObsidianMemoryAmber.copy(alpha = 0.5f)),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp)
                ) {
                    Text(
                        text = game.category,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = ObsidianMemoryAmber,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                    )
                }
            }
            Column(
                verticalArrangement = Arrangement.spacedBy(3.dp),
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp)
            ) {
                Text(
                    text = game.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.ExtraBold,
                    color = ObsidianPrimaryText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (game.description.isNotBlank()) {
                    Text(
                        text = game.description,
                        style = MaterialTheme.typography.labelSmall,
                        color = ObsidianMutedText,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

private fun placeholderBrush(seed: String): Brush {
    val palettes = listOf(
        Color(0xFF0EA5E9) to Color(0xFF6366F1),
        Color(0xFFF97316) to Color(0xFFDB2777),
        Color(0xFF10B981) to Color(0xFF0EA5E9),
        Color(0xFFA855F7) to Color(0xFFEC4899),
        Color(0xFFF59E0B) to Color(0xFFEF4444)
    )
    val (a, b) = palettes[(seed.hashCode() and Int.MAX_VALUE) % palettes.size]
    return Brush.linearGradient(listOf(a, b))
}

// ------------------------------------------------------------------------------ Game player

private enum class PlayMode { IFRAME, DIRECT }

/**
 * Full-screen game player. In IFRAME mode a local HTML shell hosts a single edge-to-edge
 * `<iframe>` with NO `sandbox` attribute (100vw × 100vh). If the site forbids being framed
 * (detected from its response headers, a "Refused to display … in a frame" console error, or a
 * frame-busting redirect) the player switches to DIRECT mode and loads the URL straight into the
 * WebView, so the game never sits on a black screen. There is no loading overlay.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun GamePlayerModal(
    game: ArcadeGame,
    onShowToast: (String) -> Unit,
    onExit: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var webView by remember { mutableStateOf<WebView?>(null) }
    var crashNonce by remember(game.id) { mutableStateOf(0) }
    var playMode by remember(game.id) {
        mutableStateOf(
            when (game.embedMode) {
                ArcadeEmbedMode.DIRECT -> PlayMode.DIRECT
                ArcadeEmbedMode.IFRAME -> PlayMode.IFRAME
                ArcadeEmbedMode.AUTO ->
                    if (ArcadeCatalog.cachedFramingBlocked(game.url) == true) PlayMode.DIRECT else PlayMode.IFRAME
            }
        )
    }
    val gameBaseDomain = remember(game.url) { baseDomain(game.host) }

    // AUTO: check the site's framing headers in parallel with the iframe load (no added delay).
    LaunchedEffect(game.id) {
        if (game.embedMode == ArcadeEmbedMode.AUTO && playMode == PlayMode.IFRAME) {
            if (ArcadeCatalog.isFramingBlocked(game.url)) playMode = PlayMode.DIRECT
        }
    }

    DisposableEffect(lifecycleOwner, webView) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> webView?.onPause()
                Lifecycle.Event.ON_RESUME -> webView?.onResume()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Dialog(
        onDismissRequest = onExit,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
            dismissOnClickOutside = false
        )
    ) {
        ImmersiveDialogSystemBarsEffect()
        BackHandler(onBack = onExit)

        // w-screen h-screen container: the WebView (and the iframe inside it) fill 100% of the screen.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
        ) {
            key(crashNonce, playMode) {
                val mode = playMode
                AndroidView(
                    factory = { ctx ->
                        WebView(ctx).apply {
                            setBackgroundColor(android.graphics.Color.BLACK)
                            // Games need GPU compositing (WebGL / canvas): never force a software layer.
                            WebViewSafety.configureLayerAndRenderer(this, useSoftwareLayer = false)
                            WebViewSafety.applyStandardSettings(this, enableCookies = true)
                            settings.apply {
                                setSupportZoom(false)
                                builtInZoomControls = false
                                displayZoomControls = false
                                javaScriptCanOpenWindowsAutomatically = false
                                setSupportMultipleWindows(false)
                                loadsImagesAutomatically = true
                            }
                            isVerticalScrollBarEnabled = false
                            isHorizontalScrollBarEnabled = false

                            webChromeClient = object : WebChromeClient() {
                                override fun onConsoleMessage(consoleMessage: ConsoleMessage?): Boolean {
                                    val msg = consoleMessage?.message().orEmpty()
                                    if (mode == PlayMode.IFRAME &&
                                        (msg.contains("Refused to display", ignoreCase = true) ||
                                            msg.contains("Refused to frame", ignoreCase = true))
                                    ) {
                                        playMode = PlayMode.DIRECT
                                    }
                                    return super.onConsoleMessage(consoleMessage)
                                }
                            }

                            webViewClient = object : WebViewClient() {
                                override fun shouldOverrideUrlLoading(
                                    view: WebView?,
                                    request: WebResourceRequest?
                                ): Boolean {
                                    // Anything inside the game iframe stays inside it.
                                    if (request?.isForMainFrame == false) return false
                                    val target = request?.url?.toString().orEmpty()
                                    when (val decision = WebViewSafety.resolveNavigationUrl(target)) {
                                        WebNavigationDecision.Block -> return true
                                        is WebNavigationDecision.LoadRedirect -> {
                                            openInBrowser(ctx, decision.safeUrl)
                                            return true
                                        }
                                        WebNavigationDecision.AllowInWebView -> Unit
                                    }
                                    if (target.startsWith("about:")) return false
                                    val targetHost = request?.url?.host?.lowercase(Locale.US).orEmpty()
                                    val sameGame = gameBaseDomain.isNotEmpty() && baseDomain(targetHost) == gameBaseDomain
                                    return when {
                                        // Frame-busting game (top.location = itself): play it directly instead.
                                        mode == PlayMode.IFRAME && sameGame -> {
                                            playMode = PlayMode.DIRECT
                                            true
                                        }
                                        // Direct mode: let the game redirect / navigate within its own site.
                                        mode == PlayMode.DIRECT && (sameGame || request?.isRedirect == true) -> false
                                        // Ads and external links open in the browser instead of replacing the game.
                                        else -> {
                                            openInBrowser(ctx, target)
                                            true
                                        }
                                    }
                                }

                                override fun onRenderProcessGone(
                                    view: WebView?,
                                    detail: RenderProcessGoneDetail?
                                ): Boolean {
                                    WebViewSafety.destroyWebViewSafely(view)
                                    if (webView === view) webView = null
                                    crashNonce++
                                    return true
                                }
                            }

                            if (mode == PlayMode.DIRECT) {
                                loadUrl(game.url)
                            } else {
                                loadDataWithBaseURL(GAME_SHELL_BASE_URL, buildGameIframeHtml(game), "text/html", "UTF-8", null)
                            }
                            webView = this
                        }
                    },
                    onRelease = {
                        if (webView === it) webView = null
                        WebViewSafety.destroyWebViewSafely(it)
                    },
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("arcade_game_webview")
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .safeDrawingPadding()
                    .padding(10.dp)
            ) {
                PlayerPillButton(
                    text = "Exit Game",
                    icon = { Icon(Icons.Rounded.Close, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp)) },
                    testTag = "arcade_exit_game_btn",
                    onClick = {
                        triggerHapticPulse(context, 12L)
                        onExit()
                    }
                )
                PlayerPillButton(
                    text = "Play Fullscreen in New Tab",
                    icon = { Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, tint = Color.White, modifier = Modifier.size(15.dp)) },
                    testTag = "arcade_open_new_tab_btn",
                    onClick = {
                        triggerHapticPulse(context, 12L)
                        if (!openInBrowser(context, game.url)) onShowToast("No browser available to open this game")
                    }
                )
            }
        }
    }
}

@Composable
private fun PlayerPillButton(
    text: String,
    icon: @Composable () -> Unit,
    testTag: String,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(50),
        color = Color.Black.copy(alpha = 0.62f),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.35f)),
        modifier = Modifier
            .heightIn(min = 40.dp)
            .testTag(testTag)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            icon()
            Text(
                text = text,
                color = Color.White,
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1
            )
        }
    }
}

/** Origin reported to embedded games by the local player shell. */
private const val GAME_SHELL_BASE_URL = "https://appassets.androidplatform.net/arcade/"

/** "games.cdn.famobi.com" -> "famobi.com" (good enough to keep a game's own redirects in-app). */
private fun baseDomain(host: String): String {
    val parts = host.lowercase(Locale.US).split('.').filter { it.isNotBlank() }
    return if (parts.size <= 2) parts.joinToString(".") else parts.takeLast(2).joinToString(".")
}

private fun openInBrowser(context: Context, url: String): Boolean = runCatching {
    context.startActivity(
        Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    )
    true
}.getOrDefault(false)

private fun escapeHtmlAttribute(value: String): String = value
    .replace("&", "&amp;")
    .replace("\"", "&quot;")
    .replace("<", "&lt;")
    .replace(">", "&gt;")

/** Full-screen iframe shell. Deliberately has NO `sandbox` attribute. */
internal fun buildGameIframeHtml(game: ArcadeGame): String {
    val src = escapeHtmlAttribute(game.url)
    val title = escapeHtmlAttribute(game.title)
    return """
<!DOCTYPE html>
<html>
<head>
<meta charset="utf-8" />
<meta name="viewport" content="width=device-width, initial-scale=1, maximum-scale=1, user-scalable=no, viewport-fit=cover" />
<title>$title</title>
<style>
  html, body { margin: 0; padding: 0; width: 100vw; height: 100vh; height: 100dvh; overflow: hidden; background: #000; }
  .w-screen { width: 100vw; }
  .h-screen { height: 100vh; height: 100dvh; }
  .w-full { width: 100%; }
  .h-full { height: 100%; }
  .border-0 { border: 0; }
  #player { position: fixed; inset: 0; }
  iframe { display: block; background: #000; }
</style>
</head>
<body>
<div id="player" class="w-screen h-screen">
  <iframe class="w-full h-full border-0" src="$src" title="$title"
    allow="autoplay; fullscreen; gamepad; accelerometer; gyroscope; payment; clipboard-write"
    allowfullscreen></iframe>
</div>
</body>
</html>
""".trimIndent()
}
