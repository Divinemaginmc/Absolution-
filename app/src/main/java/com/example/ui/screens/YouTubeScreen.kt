package com.example.ui.screens

import android.annotation.SuppressLint
import android.view.ViewGroup
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Subscriptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.model.AppSettings
import com.example.model.UserProfile
import com.example.model.YouTubeStarBehavior
import com.example.model.YouTubeUtils
import com.example.ui.components.GlassSurface
import com.example.ui.theme.YtAmber
import com.example.ui.theme.YtBlue
import com.example.ui.theme.YtRed

private val YT_EXPLORE_PILLS = listOf(
    "Home" to null,
    "Trending" to "trending",
    "Music" to "music",
    "Shorts" to "shorts",
    "Cooking" to "cooking",
    "Tech" to "technology"
)

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun YouTubeScreen(
    userProfile: UserProfile?,
    settings: AppSettings,
    initialSubTabSaved: Boolean = false,
    onStarYouTube: (
        url: String,
        pageTitle: String?,
        note: String,
        saveToMemories: Boolean,
        saveToFavorites: Boolean
    ) -> Unit,
    onRemoveVideo: (String) -> Unit,
    onMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val savedItems = userProfile?.savedVideos ?: emptyList()

    var showSavedLibrary by rememberSaveable(initialSubTabSaved) { mutableStateOf(initialSubTabSaved) }
    var searchInput by remember { mutableStateOf("") }
    var selectedTopic by remember { mutableStateOf("Home") }
    var currentWebUrl by remember { mutableStateOf(YouTubeUtils.buildMobileHomeUrl()) }
    var currentWebTitle by remember { mutableStateOf("YouTube") }
    var webProgress by remember { mutableIntStateOf(0) }
    var canGoBack by remember { mutableStateOf(false) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    // For ASK_NOTE_FIRST behavior
    var pendingStarDialogUrl by remember { mutableStateOf<String?>(null) }
    var pendingStarDialogTitle by remember { mutableStateOf<String?>(null) }
    var starNoteInput by remember { mutableStateOf("") }
    var starSaveMemories by remember { mutableStateOf(true) }
    var starSaveFavorites by remember { mutableStateOf(true) }

    BackHandler(enabled = !showSavedLibrary && canGoBack) {
        webViewRef?.goBack()
    }

    DisposableEffect(Unit) {
        onDispose {
            webViewRef?.stopLoading()
            webViewRef?.destroy()
            webViewRef = null
        }
    }

    fun loadUrlInBrowser(url: String) {
        showSavedLibrary = false
        currentWebUrl = url
        webViewRef?.loadUrl(url)
    }

    fun submitYouTubeSearch() {
        val q = searchInput.trim()
        if (q.isBlank()) {
            loadUrlInBrowser(YouTubeUtils.buildMobileHomeUrl())
            return
        }
        val directTarget = YouTubeUtils.normalizeStarTarget(q)
        val targetUrl = if (directTarget != null && (q.startsWith("http", ignoreCase = true) || q.startsWith("@") || YouTubeUtils.extractVideoId(q) != null)) {
            directTarget.replace("://www.youtube.com", "://m.youtube.com")
        } else {
            YouTubeUtils.buildMobileSearchUrl(q)
        }
        loadUrlInBrowser(targetUrl)
    }

    fun handleStarAction() {
        val activeUrl = currentWebUrl
        val isSearchPage = activeUrl.contains("results?", ignoreCase = true) || activeUrl.contains("/results", ignoreCase = true)
        if (isSearchPage) {
            onMessage("Cannot save search results—star a video or @channel instead")
            return
        }

        val isSaveable = YouTubeUtils.extractVideoId(activeUrl) != null ||
            YouTubeUtils.isYouTubeChannelUrl(activeUrl) ||
            activeUrl.contains("youtube.com", ignoreCase = true)
        if (!isSaveable) {
            onMessage("Open any YouTube video or @channel first, then tap Star ★")
            return
        }

        when (settings.youtubeStarBehavior) {
            YouTubeStarBehavior.SAVE_IMMEDIATELY -> {
                onStarYouTube(
                    activeUrl,
                    currentWebTitle,
                    "",
                    true,
                    false
                )
            }
            YouTubeStarBehavior.SAVE_MEMORY_AND_FAVORITES -> {
                onStarYouTube(
                    activeUrl,
                    currentWebTitle,
                    "",
                    true,
                    true
                )
            }
            YouTubeStarBehavior.ASK_NOTE_FIRST -> {
                pendingStarDialogUrl = activeUrl
                pendingStarDialogTitle = currentWebTitle
                starNoteInput = ""
                starSaveMemories = true
                starSaveFavorites = true
            }
        }
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 920.dp)
                .fillMaxSize()
        ) {
            // YouTube-Identical Search & Sub-navigation Header
            Surface(
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Surface(
                            color = YtRed,
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier
                                .size(30.dp)
                                .clickable {
                                    selectedTopic = "Home"
                                    loadUrlInBrowser(YouTubeUtils.buildMobileHomeUrl())
                                }
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.PlayArrow,
                                    contentDescription = "YouTube Home",
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }

                        OutlinedTextField(
                            value = searchInput,
                            onValueChange = { searchInput = it },
                            placeholder = { Text("Search YouTube…", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            singleLine = true,
                            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                            trailingIcon = {
                                if (searchInput.isNotEmpty()) {
                                    IconButton(onClick = { searchInput = "" }) {
                                        Icon(Icons.Rounded.Close, contentDescription = "Clear")
                                    }
                                }
                            },
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(onSearch = { submitYouTubeSearch() }),
                            shape = RoundedCornerShape(24.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("youtube_search_or_paste_input")
                        )

                        // Toggle between Live Browser and Starred Saved Items
                        Surface(
                            color = if (showSavedLibrary) YtRed else MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .clip(RoundedCornerShape(16.dp))
                                .clickable { showSavedLibrary = !showSavedLibrary }
                                .testTag("youtube_saved_toggle_btn")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Star,
                                    contentDescription = "Starred YouTube",
                                    tint = if (showSavedLibrary) Color.White else YtAmber,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "${savedItems.size}",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = if (showSavedLibrary) Color.White else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }

                    // Horizontal Topic & Browser Controls Strip
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                    ) {
                        if (!showSavedLibrary) {
                            IconButton(
                                onClick = { if (canGoBack) webViewRef?.goBack() },
                                enabled = canGoBack,
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", modifier = Modifier.size(18.dp))
                            }
                            IconButton(
                                onClick = { loadUrlInBrowser(YouTubeUtils.buildMobileHomeUrl()) },
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(Icons.Rounded.Home, contentDescription = "YouTube Home", modifier = Modifier.size(18.dp))
                            }
                            IconButton(
                                onClick = { webViewRef?.reload() },
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(Icons.Rounded.Refresh, contentDescription = "Reload", modifier = Modifier.size(18.dp))
                            }
                        }

                        YT_EXPLORE_PILLS.forEach { (label, query) ->
                            val selected = !showSavedLibrary && selectedTopic == label
                            Surface(
                                color = if (selected) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.surfaceVariant,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        selectedTopic = label
                                        if (query == null) {
                                            loadUrlInBrowser(YouTubeUtils.buildMobileHomeUrl())
                                        } else {
                                            loadUrlInBrowser(YouTubeUtils.buildMobileSearchUrl(query))
                                        }
                                    }
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (selected) MaterialTheme.colorScheme.background else MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                }
            }

            if (!showSavedLibrary && webProgress in 1..99) {
                LinearProgressIndicator(
                    progress = { webProgress / 100f },
                    color = YtRed,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            // Body: Saved ★ Library OR Live Official YouTube WebView
            if (showSavedLibrary) {
                SavedYouTubeLibrary(
                    savedItems = savedItems,
                    onOpenInBrowser = { targetUrl ->
                        loadUrlInBrowser(targetUrl.replace("://www.youtube.com", "://m.youtube.com"))
                    },
                    onOpenExternal = { url -> YouTubeUtils.openExternalUrl(context, url) },
                    onRemove = onRemoveVideo,
                    onBackToYouTube = { showSavedLibrary = false },
                    modifier = Modifier.weight(1f)
                )
            } else {
                Box(modifier = Modifier.weight(1f)) {
                    AndroidView(
                        factory = { ctx ->
                            WebView(ctx).apply {
                                layoutParams = ViewGroup.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT
                                )
                                this@apply.getSettings().apply {
                                    javaScriptEnabled = true
                                    domStorageEnabled = true
                                    allowFileAccess = false
                                    mediaPlaybackRequiresUserGesture = false
                                    loadWithOverviewMode = true
                                    useWideViewPort = true
                                    cacheMode = WebSettings.LOAD_DEFAULT
                                }
                                webChromeClient = object : WebChromeClient() {
                                    override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                        webProgress = newProgress
                                    }

                                    override fun onReceivedTitle(view: WebView?, title: String?) {
                                        if (!title.isNullOrBlank()) {
                                            currentWebTitle = title
                                        }
                                    }
                                }
                                webViewClient = object : WebViewClient() {
                                    override fun shouldOverrideUrlLoading(
                                        view: WebView?,
                                        request: WebResourceRequest?
                                    ): Boolean = false

                                    override fun doUpdateVisitedHistory(
                                        view: WebView?,
                                        url: String?,
                                        isReload: Boolean
                                    ) {
                                        if (!url.isNullOrBlank()) {
                                            currentWebUrl = url
                                        }
                                        canGoBack = view?.canGoBack() == true
                                    }

                                    override fun onPageFinished(view: WebView?, url: String?) {
                                        if (!url.isNullOrBlank()) {
                                            currentWebUrl = url
                                        }
                                        if (!view?.title.isNullOrBlank()) {
                                            currentWebTitle = view?.title ?: currentWebTitle
                                        }
                                        canGoBack = view?.canGoBack() == true
                                    }
                                }
                                loadUrl(currentWebUrl)
                                webViewRef = this
                            }
                        },
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("youtube_live_webview")
                    )

                    // Pinned Star (★) Save Button + Open App pill
                    FloatingActionButton(
                        onClick = { handleStarAction() },
                        containerColor = YtRed,
                        contentColor = Color.White,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(end = 16.dp, bottom = 18.dp)
                            .testTag("youtube_star_fab")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.padding(horizontal = 16.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Star,
                                contentDescription = "Star to Memories",
                                tint = YtAmber,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "Star",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                    }
                }
            }
        }
    }

    // Optional ASK_NOTE_FIRST Dialog when Star is tapped
    pendingStarDialogUrl?.let { targetUrl ->
        val isChannel = YouTubeUtils.isYouTubeChannelUrl(targetUrl)
        AlertDialog(
            onDismissRequest = { pendingStarDialogUrl = null },
            title = {
                Text(
                    text = if (isChannel) "Star YouTube Channel ★" else "Star YouTube Video ★",
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = pendingStarDialogTitle ?: targetUrl,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    OutlinedTextField(
                        value = starNoteInput,
                        onValueChange = { starNoteInput = it },
                        label = { Text("Memory note (optional)") },
                        placeholder = { Text("Why do you want to remember this?") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { starSaveMemories = !starSaveMemories }
                    ) {
                        Checkbox(checked = starSaveMemories, onCheckedChange = { starSaveMemories = it })
                        Text("Save into Memories", style = MaterialTheme.typography.bodyMedium)
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { starSaveFavorites = !starSaveFavorites }
                    ) {
                        Checkbox(checked = starSaveFavorites, onCheckedChange = { starSaveFavorites = it })
                        Text("Save to Starred Favorites", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onStarYouTube(
                            targetUrl,
                            pendingStarDialogTitle,
                            starNoteInput,
                            starSaveMemories,
                            starSaveFavorites
                        )
                        pendingStarDialogUrl = null
                    },
                    enabled = starSaveMemories || starSaveFavorites,
                    colors = ButtonDefaults.buttonColors(containerColor = YtRed, contentColor = Color.White)
                ) {
                    Text("Save ★")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingStarDialogUrl = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun SavedYouTubeLibrary(
    savedItems: List<String>,
    onOpenInBrowser: (String) -> Unit,
    onOpenExternal: (String) -> Unit,
    onRemove: (String) -> Unit,
    onBackToYouTube: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    LazyColumn(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier.fillMaxSize()
    ) {
        item {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column {
                    Text(
                        text = "Starred YouTube (${savedItems.size})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = "Videos and channels saved with the Star ★ button",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                FilledTonalButton(onClick = onBackToYouTube) {
                    Text("Browse YouTube")
                }
            }
        }

        if (savedItems.isEmpty()) {
            item {
                GlassSurface(
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(28.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Star,
                            contentDescription = null,
                            tint = YtAmber,
                            modifier = Modifier.size(40.dp)
                        )
                        Text(
                            text = "No Starred Videos or Channels Yet",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Search and watch inside the YouTube tab, then tap Star ★ to save any video or creator channel here and into Memories.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        } else {
            items(savedItems, key = { it }) { targetUrl ->
                val isChannel = remember(targetUrl) { YouTubeUtils.isYouTubeChannelUrl(targetUrl) }
                val channelLabel = remember(targetUrl) { YouTubeUtils.extractChannelDisplayLabel(targetUrl) }
                val videoId = remember(targetUrl) { YouTubeUtils.extractVideoId(targetUrl) }
                val thumbUrl = remember(targetUrl) { YouTubeUtils.getThumbnailUrl(targetUrl) }

                GlassSurface(
                    shape = RoundedCornerShape(16.dp),
                    onClick = { onOpenInBrowser(targetUrl) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column {
                        if (!thumbUrl.isNullOrBlank()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(16f / 9f)
                                    .background(Color.Black)
                            ) {
                                AsyncImage(
                                    model = remember(thumbUrl, context) {
                                        ImageRequest.Builder(context).data(thumbUrl).build()
                                    },
                                    contentDescription = "Video thumbnail",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(Color.Black.copy(alpha = 0.24f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Surface(
                                        color = YtRed,
                                        shape = CircleShape,
                                        modifier = Modifier.size(46.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(Icons.Rounded.PlayArrow, contentDescription = "Watch", tint = Color.White, modifier = Modifier.size(26.dp))
                                        }
                                    }
                                }
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(YtRed.copy(alpha = 0.14f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (isChannel) Icons.Rounded.Subscriptions else Icons.Rounded.PlayArrow,
                                    contentDescription = null,
                                    tint = YtRed,
                                    modifier = Modifier.size(20.dp)
                                )
                            }

                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = when {
                                        isChannel -> channelLabel ?: "YouTube Channel"
                                        videoId != null -> "YouTube Video · $videoId"
                                        else -> targetUrl
                                    },
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = targetUrl,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            IconButton(onClick = { onOpenExternal(targetUrl) }) {
                                Icon(Icons.Rounded.OpenInNew, contentDescription = "Open in YouTube App", tint = YtBlue)
                            }
                            IconButton(onClick = { onRemove(targetUrl) }) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Remove")
                            }
                        }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(24.dp)) }
    }
}
