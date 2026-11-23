package com.example.ui.screens

import android.annotation.SuppressLint
import android.view.ViewGroup
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Subscriptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import com.example.model.YouTubePlaybackMode
import com.example.model.YouTubeUtils
import com.example.ui.theme.YtBlue
import com.example.ui.theme.YtRed

private val YOUTUBE_QUICK_TOPICS = listOf(
    "All Saved" to null,
    "Shorts" to "shorts",
    "Music" to "music",
    "Cooking" to "cooking recipes",
    "Tech" to "android tech",
    "Study" to "study focus"
)

@Composable
fun YouTubeScreen(
    userProfile: UserProfile?,
    settings: AppSettings,
    onUpdateChannel: (String) -> Unit,
    onAddVideo: (String) -> Unit,
    onRemoveVideo: (String) -> Unit,
    onSaveNoteToMemories: (videoUrl: String, note: String) -> Unit,
    onMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var queryOrUrl by remember { mutableStateOf("") }
    var selectedTopic by remember { mutableStateOf("All Saved") }
    var editingChannel by remember { mutableStateOf(false) }
    var channelInput by remember(userProfile?.youtubeChannel) {
        mutableStateOf(userProfile?.youtubeChannel.orEmpty())
    }
    var activePlayerUrl by remember { mutableStateOf<String?>(null) }
    var noteDialogUrl by remember { mutableStateOf<String?>(null) }
    var noteDialogText by remember { mutableStateOf("") }

    val savedVideos = userProfile?.savedVideos ?: emptyList()
    val extractedId = remember(queryOrUrl) { YouTubeUtils.extractVideoId(queryOrUrl) }
    val filteredVideos = remember(savedVideos, selectedTopic) {
        if (selectedTopic == "Shorts") {
            savedVideos.filter { it.contains("shorts", ignoreCase = true) }
        } else {
            savedVideos
        }
    }

    fun playVideo(url: String) {
        val normalized = YouTubeUtils.normalizeVideoUrl(url) ?: url
        if (settings.youtubePlaybackMode == YouTubePlaybackMode.IN_APP &&
            YouTubeUtils.extractVideoId(normalized) != null
        ) {
            activePlayerUrl = normalized
        } else {
            val opened = YouTubeUtils.openExternalUrl(context, normalized)
            if (!opened) {
                onMessage("Could not open YouTube link")
            }
        }
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 820.dp)
                .fillMaxSize()
        ) {
            // Docked YouTube Inline Player (when watching a clip in-app)
            activePlayerUrl?.let { playingUrl ->
                DockedYouTubePlayer(
                    videoUrl = playingUrl,
                    onSaveNote = {
                        noteDialogUrl = playingUrl
                        noteDialogText = ""
                    },
                    onOpenExternal = {
                        YouTubeUtils.openExternalUrl(context, playingUrl)
                    },
                    onClose = { activePlayerUrl = null }
                )
            }

            LazyColumn(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                // YouTube Search & Paste Bar + Topic Pills
                item(key = "yt_header") {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Surface(
                                    color = YtRed,
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Rounded.PlayArrow,
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                }
                                Column {
                                    Text(
                                        text = "YouTube",
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = MaterialTheme.colorScheme.onBackground
                                    )
                                    Text(
                                        text = "${savedVideos.size} saved clip${if (savedVideos.size == 1) "" else "s"} • Channel & Watch",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        OutlinedTextField(
                            value = queryOrUrl,
                            onValueChange = { queryOrUrl = it },
                            placeholder = { Text("Search YouTube or paste video link / ID…") },
                            singleLine = true,
                            leadingIcon = {
                                Icon(Icons.Rounded.Search, contentDescription = null)
                            },
                            trailingIcon = {
                                if (queryOrUrl.isNotEmpty()) {
                                    IconButton(onClick = { queryOrUrl = "" }) {
                                        Icon(Icons.Rounded.Close, contentDescription = "Clear")
                                    }
                                }
                            },
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(
                                onSearch = {
                                    if (extractedId != null) {
                                        onAddVideo(queryOrUrl)
                                        queryOrUrl = ""
                                    } else if (queryOrUrl.isNotBlank()) {
                                        YouTubeUtils.openExternalUrl(context, YouTubeUtils.buildSearchUrl(queryOrUrl))
                                    }
                                }
                            ),
                            shape = RoundedCornerShape(26.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("youtube_search_or_paste_input")
                        )

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            if (extractedId != null) {
                                Button(
                                    onClick = {
                                        onAddVideo(queryOrUrl)
                                        queryOrUrl = ""
                                    },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = YtRed,
                                        contentColor = Color.White
                                    ),
                                    shape = RoundedCornerShape(20.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("youtube_save_video_btn")
                                ) {
                                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Save Video", fontWeight = FontWeight.Bold)
                                }
                                FilledTonalButton(
                                    onClick = { playVideo(queryOrUrl) },
                                    shape = RoundedCornerShape(20.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Rounded.PlayCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Watch Now")
                                }
                            } else {
                                Button(
                                    onClick = {
                                        val q = queryOrUrl.trim()
                                        if (q.isNotBlank()) {
                                            val ok = YouTubeUtils.openExternalUrl(context, YouTubeUtils.buildSearchUrl(q))
                                            if (!ok) onMessage("No browser or YouTube app available")
                                        } else {
                                            YouTubeUtils.openExternalUrl(context, "https://www.youtube.com")
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = YtRed,
                                        contentColor = Color.White
                                    ),
                                    shape = RoundedCornerShape(20.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = if (queryOrUrl.isBlank()) "Explore YouTube" else "Search on YouTube",
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }

                        // YouTube signature high-contrast horizontal chip strip
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            YOUTUBE_QUICK_TOPICS.forEach { (label, searchQuery) ->
                                val isSelected = selectedTopic == label
                                Surface(
                                    color = if (isSelected) {
                                        MaterialTheme.colorScheme.onBackground
                                    } else {
                                        MaterialTheme.colorScheme.surfaceVariant
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable {
                                            selectedTopic = label
                                            if (searchQuery != null && label != "Shorts") {
                                                YouTubeUtils.openExternalUrl(
                                                    context,
                                                    YouTubeUtils.buildSearchUrl(searchQuery)
                                                )
                                            }
                                        }
                                ) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (isSelected) {
                                            MaterialTheme.colorScheme.background
                                        } else {
                                            MaterialTheme.colorScheme.onSurface
                                        },
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // Linked Channel Studio Card
                item(key = "yt_channel_card") {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLowest,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(40.dp)
                                            .clip(CircleShape)
                                            .background(YtRed.copy(alpha = 0.14f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Subscriptions,
                                            contentDescription = null,
                                            tint = YtRed,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                    Column {
                                        Text(
                                            text = "My YouTube Channel",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                        val linked = userProfile?.youtubeChannel
                                        Text(
                                            text = if (linked.isNullOrBlank()) "Tap edit to link your @channel" else linked,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = if (linked.isNullOrBlank()) MaterialTheme.colorScheme.onSurfaceVariant else YtBlue,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    if (!userProfile?.youtubeChannel.isNullOrBlank() && !editingChannel) {
                                        FilledTonalButton(
                                            onClick = {
                                                val url = YouTubeUtils.normalizeChannelUrl(userProfile?.youtubeChannel)
                                                if (url == null || !YouTubeUtils.openExternalUrl(context, url)) {
                                                    onMessage("Could not open channel URL")
                                                }
                                            },
                                            shape = RoundedCornerShape(18.dp),
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                        ) {
                                            Icon(Icons.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(15.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Visit")
                                        }
                                    }
                                    IconButton(onClick = { editingChannel = !editingChannel }) {
                                        Icon(
                                            imageVector = if (editingChannel) Icons.Rounded.Close else Icons.Rounded.Edit,
                                            contentDescription = "Edit channel"
                                        )
                                    }
                                }
                            }

                            if (editingChannel) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    OutlinedTextField(
                                        value = channelInput,
                                        onValueChange = { channelInput = it },
                                        placeholder = { Text("@channel or youtube.com/@handle") },
                                        singleLine = true,
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier.weight(1f)
                                    )
                                    Button(
                                        onClick = {
                                            onUpdateChannel(channelInput)
                                            editingChannel = false
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = YtRed, contentColor = Color.White),
                                        shape = RoundedCornerShape(14.dp)
                                    ) {
                                        Text("Save")
                                    }
                                }
                            }
                        }
                    }
                }

                // Saved Video Feed Cards (YouTube Mobile Layout)
                if (filteredVideos.isEmpty()) {
                    item(key = "yt_empty") {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLowest,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.padding(28.dp)
                            ) {
                                Surface(
                                    color = YtRed.copy(alpha = 0.14f),
                                    shape = CircleShape,
                                    modifier = Modifier.size(56.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Rounded.PlayCircle,
                                            contentDescription = null,
                                            tint = YtRed,
                                            modifier = Modifier.size(32.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = if (savedVideos.isEmpty()) "No saved YouTube videos yet" else "No Shorts saved yet",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Paste any YouTube watch, Shorts, live, or youtu.be link above to watch inside the app or keep notes in Memories.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                } else {
                    items(
                        items = filteredVideos,
                        key = { it },
                        contentType = { "yt_video" }
                    ) { videoUrl ->
                        val videoId = remember(videoUrl) { YouTubeUtils.extractVideoId(videoUrl) }
                        val thumbUrl = remember(videoUrl) { YouTubeUtils.getThumbnailUrl(videoUrl) }
                        val thumbRequest = remember(thumbUrl, context) {
                            thumbUrl?.let { ImageRequest.Builder(context).data(it).build() }
                        }
                        val isShort = remember(videoUrl) { videoUrl.contains("shorts", ignoreCase = true) }
                        val isPlayingThis = activePlayerUrl == (YouTubeUtils.normalizeVideoUrl(videoUrl) ?: videoUrl)

                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLowest,
                            border = BorderStroke(
                                width = if (isPlayingThis) 1.5.dp else 1.dp,
                                color = if (isPlayingThis) YtRed else MaterialTheme.colorScheme.outlineVariant
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .clickable { playVideo(videoUrl) }
                        ) {
                            Column {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .aspectRatio(16f / 9f)
                                        .background(Color.Black)
                                ) {
                                    if (thumbRequest != null) {
                                        AsyncImage(
                                            model = thumbRequest,
                                            contentDescription = "YouTube thumbnail",
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .background(Color.Black.copy(alpha = 0.2f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Surface(
                                            color = YtRed.copy(alpha = 0.92f),
                                            shape = CircleShape,
                                            modifier = Modifier.size(52.dp)
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(
                                                    imageVector = Icons.Rounded.PlayArrow,
                                                    contentDescription = "Play video",
                                                    tint = Color.White,
                                                    modifier = Modifier.size(30.dp)
                                                )
                                            }
                                        }
                                    }

                                    // YouTube corner badge (NOW PLAYING / SHORTS / VIDEO)
                                    Surface(
                                        color = if (isPlayingThis) YtRed else Color.Black.copy(alpha = 0.78f),
                                        shape = RoundedCornerShape(6.dp),
                                        modifier = Modifier
                                            .align(Alignment.BottomEnd)
                                            .padding(10.dp)
                                    ) {
                                        Text(
                                            text = when {
                                                isPlayingThis -> "PLAYING"
                                                isShort -> "SHORTS"
                                                else -> "VIDEO"
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White,
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                        )
                                    }
                                }

                                // YouTube video card metadata row + action bar
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(36.dp)
                                                .clip(CircleShape)
                                                .background(YtRed.copy(alpha = 0.16f)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = "YT",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = YtRed
                                            )
                                        }
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = videoId?.let { "Saved YouTube Clip · $it" } ?: videoUrl,
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = videoUrl,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        IconButton(onClick = { onRemoveVideo(videoUrl) }) {
                                            Icon(
                                                imageVector = Icons.Rounded.DeleteOutline,
                                                contentDescription = "Remove video",
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }

                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        FilledTonalButton(
                                            onClick = { playVideo(videoUrl) },
                                            shape = RoundedCornerShape(18.dp),
                                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                                        ) {
                                            Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text(if (isPlayingThis) "Reload" else "Play")
                                        }
                                        OutlinedButton(
                                            onClick = {
                                                noteDialogUrl = videoUrl
                                                noteDialogText = ""
                                            },
                                            shape = RoundedCornerShape(18.dp),
                                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                                        ) {
                                            Icon(Icons.Rounded.BookmarkAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Save Note")
                                        }
                                        Spacer(Modifier.weight(1f))
                                        IconButton(
                                            onClick = { YouTubeUtils.openExternalUrl(context, videoUrl) }
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.OpenInNew,
                                                contentDescription = "Open in YouTube app",
                                                tint = YtBlue
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                item { Spacer(Modifier.height(24.dp)) }
            }
        }
    }

    // Save Note about Video to Memories Dialog
    noteDialogUrl?.let { url ->
        AlertDialog(
            onDismissRequest = { noteDialogUrl = null },
            title = { Text("Save Note to Memories") },
            text = {
                OutlinedTextField(
                    value = noteDialogText,
                    onValueChange = { noteDialogText = it },
                    label = { Text("What do you want to remember from this video?") },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onSaveNoteToMemories(url, noteDialogText)
                        noteDialogUrl = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = YtRed, contentColor = Color.White)
                ) {
                    Text("Save Memory")
                }
            },
            dismissButton = {
                TextButton(onClick = { noteDialogUrl = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun DockedYouTubePlayer(
    videoUrl: String,
    onSaveNote: () -> Unit,
    onOpenExternal: () -> Unit,
    onClose: () -> Unit
) {
    val embedUrl = remember(videoUrl) { YouTubeUtils.getEmbedUrl(videoUrl) ?: videoUrl }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    DisposableEffect(embedUrl) {
        onDispose {
            webViewRef?.stopLoading()
            webViewRef?.destroy()
            webViewRef = null
        }
    }

    Surface(
        color = Color.Black,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column {
            AndroidView(
                factory = { ctx ->
                    WebView(ctx).apply {
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.allowFileAccess = false
                        settings.mediaPlaybackRequiresUserGesture = false
                        settings.loadWithOverviewMode = true
                        settings.useWideViewPort = true
                        settings.cacheMode = WebSettings.LOAD_DEFAULT
                        webChromeClient = WebChromeClient()
                        webViewClient = object : WebViewClient() {
                            override fun shouldOverrideUrlLoading(
                                view: WebView?,
                                request: WebResourceRequest?
                            ): Boolean = false
                        }
                        loadUrl(embedUrl, mapOf("Referer" to "https://www.youtube.com/"))
                        webViewRef = this
                    }
                },
                update = { view ->
                    if (view.url != embedUrl) {
                        view.loadUrl(embedUrl, mapOf("Referer" to "https://www.youtube.com/"))
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF141414))
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(YtRed)
                    )
                    Text(
                        text = "In-App Player",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = onSaveNote) {
                        Text("Save Note", color = Color.White)
                    }
                    TextButton(onClick = onOpenExternal) {
                        Text("Open App", color = YtBlue)
                    }
                    IconButton(onClick = onClose) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Close player",
                            tint = Color.White
                        )
                    }
                }
            }
            HorizontalDivider(color = Color(0xFF2B2B2B))
        }
    }
}
