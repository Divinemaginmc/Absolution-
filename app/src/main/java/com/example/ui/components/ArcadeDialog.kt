package com.example.ui.components

import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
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
import com.example.data.GamePixFeed
import com.example.data.GamePixGame
import com.example.ui.theme.IchigoCyan
import com.example.ui.theme.ObsidianCanvas
import com.example.ui.theme.ObsidianMemoryAmber
import com.example.ui.theme.ObsidianMutedText
import com.example.ui.theme.ObsidianPrimaryText
import com.example.ui.theme.YtRed
import com.example.util.WebNavigationDecision
import com.example.util.WebViewSafety
import com.example.util.triggerHapticPulse
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Keeps the loaded catalogue alive for the app process so re-opening the Arcade is instant
 * and the user keeps their place after browsing several "Load More" pages.
 */
private object ArcadeSessionCache {
    var games: List<GamePixGame> = emptyList()
    var nextUrl: String? = GamePixFeed.FIRST_PAGE_URL
    var pagesLoaded: Int = 0
}

private const val ALL_CATEGORIES = "__all__"

/**
 * Online HTML5 arcade powered by the GamePix v2 JSON feed. Shows a responsive grid of game
 * cards (96 per page) with a "Load More Games" button that follows `next_url`. Tapping a card
 * opens the game's embed `url` in a fullscreen iframe player with a top-left "Exit Game" button.
 */
@Composable
fun ArcadeDialog(
    onShowToast: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val gridState = rememberLazyGridState()

    val games = remember { mutableStateListOf<GamePixGame>().apply { addAll(ArcadeSessionCache.games) } }
    var nextUrl by remember { mutableStateOf(ArcadeSessionCache.nextUrl) }
    var pagesLoaded by remember { mutableStateOf(ArcadeSessionCache.pagesLoaded) }
    var isLoading by remember { mutableStateOf(false) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var selectedCategory by remember { mutableStateOf(ALL_CATEGORIES) }
    var activeGame by remember { mutableStateOf<GamePixGame?>(null) }
    var localToast by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(localToast) {
        if (!localToast.isNullOrBlank()) {
            delay(2400)
            localToast = null
        }
    }

    fun loadNextPage() {
        val target = nextUrl ?: return
        if (isLoading) return
        isLoading = true
        loadError = null
        scope.launch {
            GamePixFeed.fetchPage(target)
                .onSuccess { page ->
                    val knownIds = games.mapTo(HashSet()) { it.id }
                    val fresh = page.games.filter { knownIds.add(it.id) }
                    games.addAll(fresh)
                    // Stop paginating if the feed points back at the same page or returns nothing new.
                    nextUrl = page.nextUrl?.takeIf { it != target && page.games.isNotEmpty() }
                    pagesLoaded += 1
                    ArcadeSessionCache.games = games.toList()
                    ArcadeSessionCache.nextUrl = nextUrl
                    ArcadeSessionCache.pagesLoaded = pagesLoaded
                    if (pagesLoaded > 1 && fresh.isNotEmpty()) {
                        localToast = "Loaded ${fresh.size} more games"
                    }
                }
                .onFailure { err ->
                    loadError = err.localizedMessage?.takeIf { it.isNotBlank() }
                        ?: "Couldn't reach the GamePix catalogue"
                }
            isLoading = false
        }
    }

    LaunchedEffect(Unit) {
        if (games.isEmpty()) loadNextPage()
    }

    val categories by remember {
        derivedStateOf {
            games.map { it.category }
                .filter { it.isNotBlank() }
                .groupingBy { it }
                .eachCount()
                .entries
                .sortedByDescending { it.value }
                .map { it.key }
        }
    }
    val visibleGames by remember {
        derivedStateOf {
            if (selectedCategory == ALL_CATEGORIES) games.toList()
            else games.filter { it.category == selectedCategory }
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
                    loadedCount = games.size,
                    pagesLoaded = pagesLoaded,
                    hasMore = nextUrl != null,
                    onBack = onDismiss
                )

                if (categories.isNotEmpty()) {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        item(key = ALL_CATEGORIES) {
                            ArcadeCategoryChip(
                                label = "All",
                                selected = selectedCategory == ALL_CATEGORIES,
                                onClick = { selectedCategory = ALL_CATEGORIES }
                            )
                        }
                        items(categories, key = { it }) { category ->
                            ArcadeCategoryChip(
                                label = games.firstOrNull { it.category == category }?.categoryLabel ?: category,
                                selected = selectedCategory == category,
                                onClick = {
                                    triggerHapticPulse(context, 10L)
                                    selectedCategory = category
                                }
                            )
                        }
                    }
                }

                when {
                    games.isEmpty() && isLoading -> ArcadeCenteredStatus {
                        CircularProgressIndicator(color = IchigoCyan)
                        Spacer(Modifier.height(14.dp))
                        Text("Loading games…", color = ObsidianMutedText)
                    }

                    games.isEmpty() && loadError != null -> ArcadeCenteredStatus {
                        ArcadeErrorCard(message = loadError.orEmpty(), onRetry = { loadNextPage() })
                    }

                    else -> LazyVerticalGrid(
                        state = gridState,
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

                        if (visibleGames.isEmpty()) {
                            item(key = "arcade_category_empty", span = { GridItemSpan(maxLineSpan) }) {
                                Text(
                                    text = "No games in this category yet — load more to find some.",
                                    color = ObsidianMutedText,
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.padding(vertical = 24.dp)
                                )
                            }
                        }

                        item(key = "arcade_footer", span = { GridItemSpan(maxLineSpan) }) {
                            ArcadeFooter(
                                isLoading = isLoading,
                                hasMore = nextUrl != null,
                                error = loadError,
                                onLoadMore = {
                                    triggerHapticPulse(context, 16L)
                                    loadNextPage()
                                }
                            )
                        }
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
        GamePixPlayerModal(
            game = game,
            onExternalLinkBlocked = { onShowToast(it) },
            onExit = { activeGame = null }
        )
    }
}

@Composable
private fun ArcadeHeader(
    loadedCount: Int,
    pagesLoaded: Int,
    hasMore: Boolean,
    onBack: () -> Unit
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
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back",
                    tint = ObsidianPrimaryText
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "ARCADE // GAMEPIX",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 0.8.sp,
                    color = ObsidianPrimaryText
                )
                Text(
                    text = buildString {
                        append("$loadedCount games loaded")
                        if (pagesLoaded > 0) append(" • page $pagesLoaded")
                        if (!hasMore && pagesLoaded > 0) append(" • end of catalogue")
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = ObsidianMutedText
                )
            }
            Icon(
                imageVector = Icons.Rounded.SportsEsports,
                contentDescription = null,
                tint = IchigoCyan,
                modifier = Modifier
                    .padding(end = 12.dp)
                    .size(22.dp)
            )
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
private fun ArcadeGameCard(game: GamePixGame, onClick: () -> Unit) {
    // Start with the banner; fall back to the square icon if the banner is missing or fails.
    var imageModel by remember(game.id) { mutableStateOf(game.thumbnailUrl) }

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
                    .background(Color(0xFF0B101A))
            ) {
                if (imageModel.isNotBlank()) {
                    AsyncImage(
                        model = imageModel,
                        contentDescription = game.title,
                        contentScale = ContentScale.Crop,
                        onError = {
                            if (imageModel != game.image && game.image.isNotBlank()) {
                                imageModel = game.image
                            }
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.SportsEsports,
                        contentDescription = null,
                        tint = IchigoCyan.copy(alpha = 0.6f),
                        modifier = Modifier
                            .align(Alignment.Center)
                            .size(36.dp)
                    )
                }
                if (game.categoryLabel.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = Color.Black.copy(alpha = 0.62f),
                        border = BorderStroke(1.dp, ObsidianMemoryAmber.copy(alpha = 0.5f)),
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(8.dp)
                    ) {
                        Text(
                            text = game.categoryLabel,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = ObsidianMemoryAmber,
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }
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

@Composable
private fun ArcadeFooter(
    isLoading: Boolean,
    hasMore: Boolean,
    error: String?,
    onLoadMore: () -> Unit
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp)
    ) {
        when {
            isLoading -> CircularProgressIndicator(color = IchigoCyan, modifier = Modifier.size(32.dp))
            error != null && hasMore -> ArcadeErrorCard(message = error, onRetry = onLoadMore)
            hasMore -> Button(
                onClick = onLoadMore,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = IchigoCyan,
                    contentColor = Color.Black
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .testTag("arcade_load_more_btn")
            ) {
                Icon(Icons.Rounded.ExpandMore, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text("Load More Games", fontWeight = FontWeight.ExtraBold)
            }
            else -> Text(
                text = "You've reached the end of the catalogue",
                style = MaterialTheme.typography.labelMedium,
                color = ObsidianMutedText
            )
        }
    }
}

@Composable
private fun ArcadeErrorCard(message: String, onRetry: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = YtRed.copy(alpha = 0.10f),
        border = BorderStroke(1.dp, YtRed.copy(alpha = 0.45f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(18.dp)
        ) {
            Icon(Icons.Rounded.WifiOff, contentDescription = null, tint = YtRed, modifier = Modifier.size(28.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = ObsidianPrimaryText
            )
            OutlinedButton(
                onClick = onRetry,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, IchigoCyan.copy(alpha = 0.6f)),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("arcade_retry_btn")
            ) {
                Icon(Icons.Rounded.Refresh, contentDescription = null, tint = IchigoCyan, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Retry", color = ObsidianPrimaryText, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun ArcadeCenteredStatus(content: @Composable () -> Unit) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp)
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) { content() }
    }
}

/**
 * Fullscreen game player. Loads a minimal responsive HTML shell whose only content is an
 * edge-to-edge `<iframe>` pointing at the game's GamePix embed `url`.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun GamePixPlayerModal(
    game: GamePixGame,
    onExternalLinkBlocked: (String) -> Unit,
    onExit: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var webView by remember { mutableStateOf<WebView?>(null) }
    var isPageLoading by remember(game.id) { mutableStateOf(true) }
    var crashNonce by remember(game.id) { mutableStateOf(0) }
    val html = remember(game.id, game.url) { buildGameIframeHtml(game) }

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

    // Never leave the spinner up forever if the embed is slow to fire its load event.
    LaunchedEffect(game.id, crashNonce) {
        delay(12_000)
        isPageLoading = false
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

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
        ) {
            key(crashNonce) {
                AndroidView(
                    factory = { ctx ->
                        WebView(ctx).apply {
                            setBackgroundColor(android.graphics.Color.BLACK)
                            // Games need GPU compositing (WebGL / canvas), so never force a software layer.
                            WebViewSafety.configureLayerAndRenderer(this, useSoftwareLayer = false)
                            WebViewSafety.applyStandardSettings(this, enableCookies = true)
                            settings.apply {
                                setSupportZoom(false)
                                builtInZoomControls = false
                                displayZoomControls = false
                                javaScriptCanOpenWindowsAutomatically = false
                                setSupportMultipleWindows(false)
                            }
                            isVerticalScrollBarEnabled = false
                            isHorizontalScrollBarEnabled = false
                            webChromeClient = WebChromeClient()
                            webViewClient = object : WebViewClient() {
                                override fun shouldOverrideUrlLoading(
                                    view: WebView?,
                                    request: WebResourceRequest?
                                ): Boolean {
                                    // Navigation inside the game iframe stays inside it.
                                    if (request?.isForMainFrame == false) return false
                                    // Top-level navigations (ads, "more games" links) would replace the
                                    // player shell, so hand web links to the browser and block the rest.
                                    val target = request?.url?.toString()
                                    when (val decision = WebViewSafety.resolveNavigationUrl(target)) {
                                        is WebNavigationDecision.LoadRedirect -> openExternally(ctx, decision.safeUrl)
                                        WebNavigationDecision.AllowInWebView -> {
                                            if (target != null && !target.startsWith("about:")) {
                                                openExternally(ctx, target)
                                            }
                                        }
                                        WebNavigationDecision.Block -> onExternalLinkBlocked("Blocked an unsupported link")
                                    }
                                    return true
                                }

                                override fun onPageFinished(view: WebView?, url: String?) {
                                    isPageLoading = false
                                }

                                override fun onRenderProcessGone(
                                    view: WebView?,
                                    detail: RenderProcessGoneDetail?
                                ): Boolean {
                                    WebViewSafety.destroyWebViewSafely(view)
                                    if (webView === view) webView = null
                                    isPageLoading = true
                                    crashNonce++
                                    return true
                                }
                            }
                            loadDataWithBaseURL(
                                GAME_SHELL_BASE_URL,
                                html,
                                "text/html",
                                "UTF-8",
                                null
                            )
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

            if (isPageLoading) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.align(Alignment.Center)
                ) {
                    CircularProgressIndicator(color = IchigoCyan)
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = "Loading ${game.title}…",
                        color = ObsidianPrimaryText,
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 24.dp)
                    )
                }
            }

            Surface(
                onClick = {
                    triggerHapticPulse(context, 12L)
                    onExit()
                },
                shape = RoundedCornerShape(50),
                color = Color.Black.copy(alpha = 0.62f),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.35f)),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .safeDrawingPadding()
                    .padding(10.dp)
                    .heightIn(min = 40.dp)
                    .testTag("arcade_exit_game_btn")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "Exit Game",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        }
    }
}

/** Origin reported to the embedded game for the local player shell. */
private const val GAME_SHELL_BASE_URL = "https://appassets.androidplatform.net/arcade/"

private fun openExternally(context: android.content.Context, url: String) {
    runCatching {
        context.startActivity(
            Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }
}

private fun escapeHtmlAttribute(value: String): String = value
    .replace("&", "&amp;")
    .replace("\"", "&quot;")
    .replace("<", "&lt;")
    .replace(">", "&gt;")

private fun buildGameIframeHtml(game: GamePixGame): String {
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
  html, body { margin: 0; padding: 0; width: 100%; height: 100%; overflow: hidden; background: #000; }
  iframe { position: fixed; inset: 0; width: 100vw; height: 100vh; height: 100dvh; border: 0; display: block; background: #000; }
</style>
</head>
<body>
<iframe src="$src" title="$title"
  allow="autoplay; fullscreen; gamepad; accelerometer; gyroscope; clipboard-write"
  allowfullscreen scrolling="no"></iframe>
</body>
</html>
""".trimIndent()
}
