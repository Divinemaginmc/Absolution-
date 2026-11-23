package com.example.ui.screens

import android.annotation.SuppressLint
import android.view.ViewGroup
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.model.AppSettings
import com.example.model.UserProfile
import com.example.model.YouTubePlaybackMode
import com.example.model.YouTubeUtils
import com.example.ui.theme.YtBlue
import com.example.ui.theme.YtRed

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
    var editingChannel by remember { mutableStateOf(false) }
    var channelInput by remember(userProfile?.youtubeChannel) {
        mutableStateOf(userProfile?.youtubeChannel.orEmpty())
    }
    var activePlayerUrl by remember { mutableStateOf<String?>(null) }
    var noteDialogUrl by remember { mutableStateOf<String?>(null) }
    var noteDialogText by remember { mutableStateOf("") }

    val savedVideos = userProfile?.savedVideos ?: emptyList()
    val extractedId = remember(queryOrUrl) { YouTubeUtils.extractVideoId(queryOrUrl) }

    fun playVideo(url: String) {
        val normalized = YouTubeUtils.normalizeVideoUrl(url) ?: url
        if (settings.youtubePlaybackMode == YouTubePlaybackMode.IN_APP && YouTubeUtils.extractVideoId(normalized) != null) {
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
        LazyColumn(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier
                .widthIn(max = 760.dp)
                .fillMaxSize()
        ) {
            // Top YouTube Studio Header + Search / Paste Video Bar
            item(key = "yt_header") {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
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
                                style = MaterialTheme.typography.headlineMedium,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Text(
                                text = "Link your channel, search videos, watch in-app, or save clips to Memories",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    // Search YouTube or Paste Link
                    OutlinedTextField(
                        value = queryOrUrl,
                        onValueChange = { queryOrUrl = it },
                        placeholder = { Text("Paste YouTube link / ID or search YouTube…") },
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
                        shape = RoundedCornerShape(24.dp),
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
                                shape = RoundedCornerShape(12.dp),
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
                                shape = RoundedCornerShape(12.dp),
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
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(if (queryOrUrl.isBlank()) "Open YouTube" else "Search YouTube", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            // Linked Channel Card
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
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Subscriptions,
                                    contentDescription = null,
                                    tint = YtRed,
                                    modifier = Modifier.size(22.dp)
                                )
                                Column {
                                    Text(
                                        text = "My YouTube Channel",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    val linked = userProfile?.youtubeChannel
                                    Text(
                                        text = if (linked.isNullOrBlank()) "Not linked yet" else linked,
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
                                        shape = RoundedCornerShape(10.dp)
                                    ) {
                                        Icon(Icons.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Open")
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
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.weight(1f)
                                )
                                Button(
                                    onClick = {
                                        onUpdateChannel(channelInput)
                                        editingChannel = false
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = YtRed, contentColor = Color.White),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Text("Save")
                                }
                            }
                        }
                    }
                }
            }

            // Saved Videos Section
            if (savedVideos.isEmpty()) {
                item(key = "yt_empty") {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLowest,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(28.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PlayCircle,
                                contentDescription = null,
                                tint = YtRed,
                                modifier = Modifier.size(44.dp)
                            )
                            Text(
                                text = "No saved YouTube videos yet",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Paste any YouTube watch, Shorts, live, or youtu.be link above to watch inside the app or keep for reference.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center
                            )
                        }
                    }
                }
            } else {
                items(
                    items = savedVideos,
                    key = { it },
                    contentType = { "yt_video" }
                ) { videoUrl ->
                    val videoId = remember(videoUrl) { YouTubeUtils.extractVideoId(videoUrl) }
                    val thumbUrl = remember(videoUrl) { YouTubeUtils.getThumbnailUrl(videoUrl) }
                    val thumbRequest = remember(thumbUrl, context) {
                        thumbUrl?.let { ImageRequest.Builder(context).data(it).build() }
                    }

                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLowest,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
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
                                        .background(Color.Black.copy(alpha = 0.25f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Surface(
                                        color = YtRed.copy(alpha = 0.92f),
                                        shape = CircleShape,
                                        modifier = Modifier.size(54.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.Rounded.PlayArrow,
                                                contentDescription = "Play video",
                                                tint = Color.White,
                                                modifier = Modifier.size(32.dp)
                                            )
                                        }
                                    }
                                }
                            }

                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = videoId?.let { "YouTube Video ($it)" } ?: videoUrl,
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

                                Row(
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        FilledTonalButton(
                                            onClick = { playVideo(videoUrl) },
                                            shape = RoundedCornerShape(10.dp)
                                        ) {
                                            Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Play")
                                        }
                                        OutlinedButton(
                                            onClick = {
                                                noteDialogUrl = videoUrl
                                                noteDialogText = ""
                                            },
                                            shape = RoundedCornerShape(10.dp)
                                        ) {
                                            Icon(Icons.Rounded.BookmarkAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Save Note")
                                        }
                                    }

                                    IconButton(onClick = { onRemoveVideo(videoUrl) }) {
                                        Icon(
                                            imageVector = Icons.Rounded.DeleteOutline,
                                            contentDescription = "Remove video",
                                            tint = MaterialTheme.colorScheme.error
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

    // In-App YouTube WebView Player Dialog
    activePlayerUrl?.let { url ->
        InAppYouTubePlayerDialog(
            videoUrl = url,
            onOpenExternal = {
                YouTubeUtils.openExternalUrl(context, url)
                activePlayerUrl = null
            },
            onDismiss = { activePlayerUrl = null }
        )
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
                Button(onClick = {
                    onSaveNoteToMemories(url, noteDialogText)
                    noteDialogUrl = null
                }) {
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
private fun InAppYouTubePlayerDialog(
    videoUrl: String,
    onOpenExternal: () -> Unit,
    onDismiss: () -> Unit
) {
    val embedUrl = remember(videoUrl) { YouTubeUtils.getEmbedUrl(videoUrl) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            color = Color.Black,
            shape = RoundedCornerShape(18.dp),
            border = BorderStroke(1.dp, Color(0xFF333333)),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp)
        ) {
            Column {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = "YouTube Player",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                    Row {
                        TextButton(onClick = onOpenExternal) {
                            Text("Open App", color = YtBlue)
                        }
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Rounded.Close, contentDescription = "Close player", tint = Color.White)
                        }
                    }
                }

                if (embedUrl != null) {
                    AndroidView(
                        factory = { ctx ->
                            WebView(ctx).apply {
                                layoutParams = ViewGroup.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT
                                )
                                settings.javaScriptEnabled = true
                                settings.domStorageEnabled = true
                                settings.mediaPlaybackRequiresUserGesture = false
                                settings.cacheMode = WebSettings.LOAD_DEFAULT
                                webChromeClient = WebChromeClient()
                                webViewClient = WebViewClient()
                                loadUrl(embedUrl)
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(16f / 9f)
                    )
                }
            }
        }
    }
}
