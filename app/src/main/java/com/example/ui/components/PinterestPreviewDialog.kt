package com.example.ui.components

import android.annotation.SuppressLint
import android.content.Intent
import android.media.MediaPlayer
import android.net.Uri
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.MediaController
import android.widget.VideoView
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkAdded
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.ImageSearch
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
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
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.model.AppSettings
import com.example.model.MemoryItem
import com.example.model.MemoryStatus
import com.example.model.YouTubeUtils
import com.example.ui.theme.YtRed
import com.example.ui.theme.fontFamilyForPreset
import com.example.util.MaginMusicEngine
import com.example.util.TimeUtils
import com.example.util.WebSearchUtils
import com.example.util.WebViewSafety
import kotlinx.coroutines.launch

/**
 * Full-screen Pinterest-inspired Pin Detail Preview matching the user's reference:
 * Overlaid circular `<` back arrow & visual search icon, tall rounded hero visual
 * that immediately auto-plays local videos or embedded YouTube videos,
 * metadata + creator row with Share, `...`, bold `#E60023` Save pill,
 * expandable `v` note chevron, and "More to explore" 2-column grid below.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun PinterestPinDetailDialog(
    item: MemoryItem,
    allMemories: List<MemoryItem>,
    creatorName: String,
    creatorAvatarUri: String?,
    settings: AppSettings,
    onSelectRelated: (MemoryItem) -> Unit,
    onOpenComplexSettings: (MemoryItem) -> Unit,
    onToggleArchive: (MemoryItem) -> Unit,
    onOpenReminderPicker: (MemoryItem) -> Unit,
    onOpenYouTube: ((String) -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val activeFont = remember(settings.fontStylePreset) { fontFamilyForPreset(settings.fontStylePreset) }
    val scaleAnim = remember(item.id) { Animatable(if (settings.reducedMotion) 1f else 0.94f) }
    val alphaAnim = remember(item.id) { Animatable(if (settings.reducedMotion) 1f else 0f) }

    val ytVideoId = remember(item.youtubeUrl) { YouTubeUtils.extractVideoId(item.youtubeUrl) }
    val ytThumb = remember(item.youtubeUrl) { YouTubeUtils.getThumbnailUrl(item.youtubeUrl) }
    val hasPlayableMedia = !item.videoUri.isNullOrBlank() || ytVideoId != null

    DisposableEffect(item.id, hasPlayableMedia) {
        if (hasPlayableMedia) {
            MaginMusicEngine.pauseForMedia(scope)
        }
        onDispose {
            if (hasPlayableMedia) {
                MaginMusicEngine.resumeAfterMedia()
            }
        }
    }

    LaunchedEffect(item.id, settings.reducedMotion) {
        if (!settings.reducedMotion) {
            launch {
                scaleAnim.animateTo(
                    targetValue = 1f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioLowBouncy,
                        stiffness = Spring.StiffnessMediumLow
                    )
                )
            }
            launch {
                alphaAnim.animateTo(1f, tween(200))
            }
        }
    }

    BackHandler(onBack = onDismiss)

    val relatedPins = remember(item.id, allMemories) {
        allMemories.filter { it.id != item.id }.take(8)
    }
    val leftRelated = remember(relatedPins) { relatedPins.filterIndexed { i, _ -> i % 2 == 0 } }
    val rightRelated = remember(relatedPins) { relatedPins.filterIndexed { i, _ -> i % 2 == 1 } }
    val isArchived = item.statusEnum == MemoryStatus.COMPLETED
    var expandNotes by remember(item.id) { mutableStateOf(false) }
    var customWebFullscreenView by remember(item.id) { mutableStateOf<View?>(null) }
    var customWebFullscreenCallback by remember(item.id) { mutableStateOf<WebChromeClient.CustomViewCallback?>(null) }
    var isLocalVideoFullscreen by remember(item.id) { mutableStateOf(false) }
    var isYouTubeInlineFullscreen by remember(item.id) { mutableStateOf(false) }

    fun exitWebFullscreen() {
        val v = customWebFullscreenView
        (v?.parent as? ViewGroup)?.removeView(v)
        runCatching { customWebFullscreenCallback?.onCustomViewHidden() }
        customWebFullscreenView = null
        customWebFullscreenCallback = null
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
                .graphicsLayer {
                    scaleX = scaleAnim.value
                    scaleY = scaleAnim.value
                    alpha = alphaAnim.value
                }
                .testTag("pinterest_pin_detail_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(bottom = 32.dp)
            ) {
                Spacer(Modifier.height(6.dp))

                // Tall Rounded Hero Visual with overlaid circular `<` Back & Visual Search buttons
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp)
                        .clip(RoundedCornerShape(20.dp))
                ) {
                    when {
                        !item.videoUri.isNullOrBlank() -> {
                            var isPlayingVideo by remember(item.videoUri) { mutableStateOf(true) }
                            var isMuted by remember(item.videoUri) { mutableStateOf(false) }
                            var mediaPlayerRef by remember(item.videoUri) { mutableStateOf<MediaPlayer?>(null) }
                            var hasVideoError by remember(item.videoUri) { mutableStateOf(false) }

                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(9f / 14f)
                                    .background(Color.Black),
                                contentAlignment = Alignment.Center
                            ) {
                                if (hasVideoError) {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.padding(20.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.PlayCircle,
                                            contentDescription = null,
                                            tint = Color.White.copy(alpha = 0.8f),
                                            modifier = Modifier.size(44.dp)
                                        )
                                        Text(
                                            text = "Video preview unavailable on this device",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = Color.White.copy(alpha = 0.85f)
                                        )
                                    }
                                } else {
                                    if (!isLocalVideoFullscreen) {
                                        AndroidView(
                                            factory = { ctx ->
                                                VideoView(ctx).apply {
                                                    layoutParams = ViewGroup.LayoutParams(
                                                        ViewGroup.LayoutParams.MATCH_PARENT,
                                                        ViewGroup.LayoutParams.MATCH_PARENT
                                                    )
                                                    val controller = MediaController(ctx)
                                                    controller.setAnchorView(this)
                                                    setMediaController(controller)
                                                    setOnErrorListener { _, _, _ ->
                                                        hasVideoError = true
                                                        true
                                                    }
                                                    setOnPreparedListener { mp ->
                                                        mediaPlayerRef = mp
                                                        mp.isLooping = true
                                                        val vol = if (isMuted) 0f else 1f
                                                        runCatching { mp.setVolume(vol, vol) }
                                                        if (isPlayingVideo) start()
                                                    }
                                                    setVideoURI(Uri.parse(item.videoUri))
                                                }
                                            },
                                            update = { vv ->
                                                mediaPlayerRef?.let { mp ->
                                                    val vol = if (isMuted) 0f else 1f
                                                    runCatching { mp.setVolume(vol, vol) }
                                                }
                                                if (!hasVideoError) {
                                                    if (isPlayingVideo && !vv.isPlaying) {
                                                        vv.start()
                                                    } else if (!isPlayingVideo && vv.isPlaying) {
                                                        vv.pause()
                                                    }
                                                }
                                            },
                                            onRelease = { vv ->
                                                mediaPlayerRef = null
                                                runCatching { vv.stopPlayback() }
                                            },
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    }

                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier
                                            .align(Alignment.BottomStart)
                                            .padding(14.dp)
                                    ) {
                                        Surface(
                                            onClick = { isMuted = !isMuted },
                                            shape = CircleShape,
                                            color = Color.Black.copy(alpha = 0.56f),
                                            modifier = Modifier.size(38.dp)
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(
                                                    imageVector = if (isMuted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                                                    contentDescription = if (isMuted) "Unmute video" else "Mute video",
                                                    tint = Color.White,
                                                    modifier = Modifier.size(19.dp)
                                                )
                                            }
                                        }
                                        Surface(
                                            onClick = { isLocalVideoFullscreen = true },
                                            shape = CircleShape,
                                            color = Color.Black.copy(alpha = 0.56f),
                                            modifier = Modifier
                                                .size(38.dp)
                                                .testTag("pinterest_detail_video_fullscreen_btn")
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Fullscreen,
                                                    contentDescription = "Fullscreen video",
                                                    tint = Color.White,
                                                    modifier = Modifier.size(21.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        ytVideoId != null -> {
                            val iframeHtml = remember(ytVideoId) {
                                buildYouTubeEmbedHtml(ytVideoId)
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(16f / 11f)
                                    .background(Color.Black),
                                contentAlignment = Alignment.Center
                            ) {
                                if (!isYouTubeInlineFullscreen && customWebFullscreenView == null) {
                                    AndroidView(
                                        factory = { ctx ->
                                            WebView(ctx).apply {
                                                layoutParams = ViewGroup.LayoutParams(
                                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                                    ViewGroup.LayoutParams.MATCH_PARENT
                                                )
                                                WebViewSafety.configureLayerAndRenderer(this, useSoftwareLayer = false)
                                                val webView = this
                                                runCatching {
                                                    CookieManager.getInstance().apply {
                                                        setAcceptCookie(true)
                                                        setAcceptThirdPartyCookies(webView, true)
                                                    }
                                                }
                                                getSettings().apply {
                                                    javaScriptEnabled = true
                                                    domStorageEnabled = true
                                                    allowFileAccess = false
                                                    mediaPlaybackRequiresUserGesture = false
                                                    loadWithOverviewMode = true
                                                    useWideViewPort = true
                                                    cacheMode = WebSettings.LOAD_DEFAULT
                                                }
                                                webChromeClient = object : WebChromeClient() {
                                                    override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                                                        if (view == null) {
                                                            callback?.onCustomViewHidden()
                                                            return
                                                        }
                                                        if (customWebFullscreenView != null) {
                                                            callback?.onCustomViewHidden()
                                                            return
                                                        }
                                                        customWebFullscreenView = view
                                                        customWebFullscreenCallback = callback
                                                    }

                                                    override fun onHideCustomView() {
                                                        exitWebFullscreen()
                                                    }
                                                }
                                                webViewClient = WebViewClient()
                                                loadDataWithBaseURL(
                                                    "https://www.youtube.com",
                                                    iframeHtml,
                                                    "text/html",
                                                    "UTF-8",
                                                    null
                                                )
                                            }
                                        },
                                        onRelease = { wv ->
                                            WebViewSafety.destroyWebViewSafely(wv)
                                        },
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .testTag("pinterest_detail_yt_autoplay_webview")
                                    )
                                }

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier
                                        .align(Alignment.BottomStart)
                                        .padding(12.dp)
                                ) {
                                    if (onOpenYouTube != null && !item.youtubeUrl.isNullOrBlank()) {
                                        Surface(
                                            onClick = {
                                                onDismiss()
                                                onOpenYouTube(item.youtubeUrl)
                                            },
                                            shape = RoundedCornerShape(50),
                                            color = Color.Black.copy(alpha = 0.72f)
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.PlayArrow,
                                                    contentDescription = null,
                                                    tint = YtRed,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                                Text(
                                                    text = "Watch Tab",
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = Color.White
                                                )
                                            }
                                        }
                                    }

                                    Surface(
                                        onClick = { isYouTubeInlineFullscreen = true },
                                        shape = CircleShape,
                                        color = Color.Black.copy(alpha = 0.72f),
                                        modifier = Modifier
                                            .size(34.dp)
                                            .testTag("pinterest_detail_yt_fullscreen_btn")
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.Rounded.Fullscreen,
                                                contentDescription = "Fullscreen YouTube video",
                                                tint = Color.White,
                                                modifier = Modifier.size(19.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        !item.photoUri.isNullOrBlank() -> {
                            val req = remember(item.photoUri, context) {
                                ImageRequest.Builder(context).data(item.photoUri).build()
                            }
                            AsyncImage(
                                model = req,
                                contentDescription = item.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(3f / 4f)
                            )
                        }

                        !ytThumb.isNullOrBlank() -> {
                            val req = remember(ytThumb, context) {
                                ImageRequest.Builder(context).data(ytThumb).build()
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(16f / 11f)
                                    .background(Color.Black)
                                    .clickable {
                                        item.youtubeUrl?.let { yt ->
                                            if (onOpenYouTube != null) {
                                                onDismiss()
                                                onOpenYouTube(yt)
                                            } else {
                                                YouTubeUtils.openExternalUrl(context, yt)
                                            }
                                        }
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                AsyncImage(
                                    model = req,
                                    contentDescription = item.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(Color.Black.copy(alpha = 0.28f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Surface(
                                        color = YtRed,
                                        shape = CircleShape,
                                        modifier = Modifier.size(58.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.Rounded.PlayArrow,
                                                contentDescription = "Open on YouTube",
                                                tint = Color.White,
                                                modifier = Modifier.size(32.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        else -> {
                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(
                                            Brush.linearGradient(
                                                colors = listOf(
                                                    MaterialTheme.colorScheme.surfaceContainerLow,
                                                    MaterialTheme.colorScheme.surfaceContainerHigh
                                                )
                                            )
                                        )
                                        .padding(start = 24.dp, end = 24.dp, top = 62.dp, bottom = 28.dp)
                                ) {
                                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                        Text(
                                            text = item.categoryEnum.displayName.uppercase(),
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        Text(
                                            text = item.title.ifBlank { "Saved Note" },
                                            style = MaterialTheme.typography.headlineSmall.copy(fontFamily = activeFont),
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        if (item.content.isNotBlank() && item.content != item.title) {
                                            Text(
                                                text = item.content,
                                                style = MaterialTheme.typography.bodyLarge.copy(fontFamily = activeFont),
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Overlaid circular `<` Back button matching Pinterest detail screenshot 3
                    Surface(
                        onClick = onDismiss,
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.56f),
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(12.dp)
                            .size(40.dp)
                            .testTag("pinterest_detail_back_btn")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "Back to Memories",
                                tint = Color.White,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }

                    if (item.reminderAtMillis != null) {
                        Surface(
                            onClick = { onOpenReminderPicker(item) },
                            shape = RoundedCornerShape(50),
                            color = Color.Black.copy(alpha = 0.68f),
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(12.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.NotificationsActive,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = TimeUtils.formatReminderRelative(item.reminderAtMillis),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color.White
                                )
                            }
                        }
                    }

                    // Visual Search floating icon bottom-end inside hero visual
                    Surface(
                        onClick = {
                            val q = item.title.ifBlank { item.content }.take(60)
                            WebSearchUtils.openGoogleImages(context, q)
                        },
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.58f),
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(12.dp)
                            .size(38.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.ImageSearch,
                                contentDescription = "Search similar images",
                                tint = Color.White,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                }

                Spacer(Modifier.height(14.dp))

                // Pinterest Bottom Action Row: Metadata Left + Share + `•••` + `#E60023` Save Pill
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                ) {
                    Text(
                        text = buildString {
                            append(item.categoryEnum.displayName)
                            if (item.tags.isNotEmpty()) {
                                append(" · ")
                                append(item.tags.take(2).joinToString(" ") { "#$it" })
                            }
                        },
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        IconButton(
                            onClick = {
                                val shareText = buildString {
                                    append(item.title)
                                    if (item.content.isNotBlank() && item.content != item.title) {
                                        append("\n\n")
                                        append(item.content)
                                    }
                                    item.youtubeUrl?.let { append("\n$it") }
                                    item.photoUri?.let { append("\n$it") }
                                }
                                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, shareText)
                                }
                                context.startActivity(Intent.createChooser(sendIntent, "Share Memory"))
                            },
                            modifier = Modifier.testTag("pinterest_detail_share_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Share,
                                contentDescription = "Share Memory",
                                tint = MaterialTheme.colorScheme.onBackground
                            )
                        }

                        IconButton(
                            onClick = { onOpenComplexSettings(item) },
                            modifier = Modifier.testTag("pinterest_detail_more_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MoreHoriz,
                                contentDescription = "More image settings & edit",
                                tint = MaterialTheme.colorScheme.onBackground
                            )
                        }

                        Button(
                            onClick = { onToggleArchive(item) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isArchived) MaterialTheme.colorScheme.surfaceVariant else Color(0xFFE60023),
                                contentColor = if (isArchived) MaterialTheme.colorScheme.onSurface else Color.White
                            ),
                            shape = RoundedCornerShape(50),
                            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
                            modifier = Modifier.testTag("pinterest_detail_save_pill")
                        ) {
                            Icon(
                                imageVector = if (isArchived) Icons.Rounded.BookmarkAdded else Icons.Rounded.Bookmark,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(5.dp))
                            Text(
                                text = if (isArchived) "Saved" else "Save",
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                // Creator avatar + uppercase creator name + bold Pin title + expandable `v` chevron
                Column(
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ProfileAvatar(
                            avatarUri = creatorAvatarUri,
                            displayName = creatorName.ifBlank { item.sharedListName },
                            size = 26.dp
                        )
                        Text(
                            text = creatorName.ifBlank { item.sharedListName }.uppercase(),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { expandNotes = !expandNotes }
                            .padding(vertical = 2.dp)
                    ) {
                        Text(
                            text = item.title.ifBlank { item.sharedListName }.uppercase(),
                            style = MaterialTheme.typography.titleMedium.copy(fontFamily = activeFont),
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Icon(
                            imageVector = if (expandNotes) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = if (expandNotes) "Collapse details" else "Expand details",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(22.dp)
                        )
                    }

                    AnimatedVisibility(visible = expandNotes || (item.photoUri.isNullOrBlank() && item.videoUri.isNullOrBlank() && ytThumb.isNullOrBlank())) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (item.content.isNotBlank() && item.content != item.title) {
                                Text(
                                    text = item.content,
                                    style = MaterialTheme.typography.bodyMedium.copy(fontFamily = activeFont),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (!item.aiNote.isNullOrBlank()) {
                                Text(
                                    text = item.aiNote,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }

                if (relatedPins.isNotEmpty()) {
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                        modifier = Modifier.padding(vertical = 10.dp)
                    )
                    Text(
                        text = "More to explore",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                    )

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp)
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            leftRelated.forEach { rel ->
                                RelatedExplorePin(item = rel, onClick = { onSelectRelated(rel) })
                            }
                        }
                        Column(
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            rightRelated.forEach { rel ->
                                RelatedExplorePin(item = rel, onClick = { onSelectRelated(rel) })
                            }
                        }
                    }
                }
            }
        }
    }

    // Native HTML5 Fullscreen Dialog for WebChromeClient.onShowCustomView
    val fsView = customWebFullscreenView
    if (fsView != null) {
        Dialog(
            onDismissRequest = { exitWebFullscreen() },
            properties = DialogProperties(
                usePlatformDefaultWidth = false,
                decorFitsSystemWindows = false
            )
        ) {
            ImmersiveDialogSystemBarsEffect()
            BackHandler { exitWebFullscreen() }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black)
                    .testTag("pinterest_yt_native_fullscreen_dialog")
            ) {
                AndroidView(
                    factory = { ctx ->
                        FrameLayout(ctx).apply {
                            (fsView.parent as? ViewGroup)?.removeView(fsView)
                            addView(
                                fsView,
                                FrameLayout.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT
                                )
                            )
                        }
                    },
                    onRelease = { container -> container.removeAllViews() },
                    modifier = Modifier.fillMaxSize()
                )
                IconButton(
                    onClick = { exitWebFullscreen() },
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .statusBarsPadding()
                        .padding(16.dp)
                        .size(48.dp)
                        .background(Color.Black.copy(alpha = 0.68f), CircleShape)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Exit Fullscreen",
                        tint = Color.White,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
        }
    }

    // Dedicated Compose Fullscreen Player Dialog for YouTube embed inside Memory tab
    if (isYouTubeInlineFullscreen && ytVideoId != null) {
        val fsHtml = remember(ytVideoId) { buildYouTubeEmbedHtml(ytVideoId) }
        Dialog(
            onDismissRequest = { isYouTubeInlineFullscreen = false },
            properties = DialogProperties(
                usePlatformDefaultWidth = false,
                decorFitsSystemWindows = false
            )
        ) {
            ImmersiveDialogSystemBarsEffect()
            BackHandler { isYouTubeInlineFullscreen = false }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black)
                    .testTag("pinterest_yt_compose_fullscreen_dialog")
            ) {
                AndroidView(
                    factory = { ctx ->
                        WebView(ctx).apply {
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                            WebViewSafety.configureLayerAndRenderer(this, useSoftwareLayer = false)
                            val webView = this
                            runCatching {
                                CookieManager.getInstance().apply {
                                    setAcceptCookie(true)
                                    setAcceptThirdPartyCookies(webView, true)
                                }
                            }
                            getSettings().apply {
                                javaScriptEnabled = true
                                domStorageEnabled = true
                                allowFileAccess = false
                                mediaPlaybackRequiresUserGesture = false
                                loadWithOverviewMode = true
                                useWideViewPort = true
                                cacheMode = WebSettings.LOAD_DEFAULT
                            }
                            webChromeClient = WebChromeClient()
                            webViewClient = WebViewClient()
                            loadDataWithBaseURL(
                                "https://www.youtube.com",
                                fsHtml,
                                "text/html",
                                "UTF-8",
                                null
                            )
                        }
                    },
                    onRelease = { wv -> WebViewSafety.destroyWebViewSafely(wv) },
                    modifier = Modifier.fillMaxSize()
                )
                IconButton(
                    onClick = { isYouTubeInlineFullscreen = false },
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .statusBarsPadding()
                        .padding(16.dp)
                        .size(48.dp)
                        .background(Color.Black.copy(alpha = 0.68f), CircleShape)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Exit Fullscreen",
                        tint = Color.White,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
        }
    }

    // Dedicated Compose Fullscreen Player Dialog for local VideoView inside Memory tab
    if (isLocalVideoFullscreen && !item.videoUri.isNullOrBlank()) {
        Dialog(
            onDismissRequest = { isLocalVideoFullscreen = false },
            properties = DialogProperties(
                usePlatformDefaultWidth = false,
                decorFitsSystemWindows = false
            )
        ) {
            ImmersiveDialogSystemBarsEffect()
            BackHandler { isLocalVideoFullscreen = false }
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black)
                    .testTag("pinterest_local_video_fullscreen_dialog")
            ) {
                AndroidView(
                    factory = { ctx ->
                        VideoView(ctx).apply {
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                            val controller = MediaController(ctx)
                            controller.setAnchorView(this)
                            setMediaController(controller)
                            setOnPreparedListener { mp ->
                                mp.isLooping = true
                                start()
                            }
                            setVideoURI(Uri.parse(item.videoUri))
                        }
                    },
                    onRelease = { vv -> runCatching { vv.stopPlayback() } },
                    modifier = Modifier.fillMaxSize()
                )
                IconButton(
                    onClick = { isLocalVideoFullscreen = false },
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .statusBarsPadding()
                        .padding(16.dp)
                        .size(48.dp)
                        .background(Color.Black.copy(alpha = 0.68f), CircleShape)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Exit Fullscreen",
                        tint = Color.White,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
        }
    }
}

private fun buildYouTubeEmbedHtml(videoId: String): String {
    val safeId = videoId.replace(Regex("[^A-Za-z0-9_-]"), "")
    return """
        <!DOCTYPE html>
        <html>
        <head>
            <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no">
            <style>
                html, body { margin: 0; padding: 0; width: 100%; height: 100%; background: #000000; overflow: hidden; }
                iframe { width: 100%; height: 100%; border: 0; display: block; }
            </style>
        </head>
        <body>
            <iframe
                src="https://www.youtube.com/embed/$safeId?autoplay=1&playsinline=1&rel=0&enablejsapi=1"
                title="YouTube video player"
                referrerpolicy="strict-origin-when-cross-origin"
                allow="accelerometer; autoplay; clipboard-write; encrypted-media; gyroscope; picture-in-picture; web-share; fullscreen"
                allowfullscreen>
            </iframe>
        </body>
        </html>
    """.trimIndent()
}

@Composable
private fun RelatedExplorePin(
    item: MemoryItem,
    onClick: () -> Unit
) {
    val context = LocalContext.current
    val mediaUrl = remember(item.photoUri, item.youtubeUrl) {
        item.photoUri?.takeIf { it.isNotBlank() } ?: YouTubeUtils.getThumbnailUrl(item.youtubeUrl)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
    ) {
        if (!mediaUrl.isNullOrBlank()) {
            val req = remember(mediaUrl, context) {
                ImageRequest.Builder(context).data(mediaUrl).build()
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(if (item.id.hashCode() % 2 == 0) 0.78f else 0.96f)
                    .clip(RoundedCornerShape(16.dp))
            ) {
                AsyncImage(
                    model = req,
                    contentDescription = item.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                if (!item.youtubeUrl.isNullOrBlank() && item.photoUri.isNullOrBlank()) {
                    Icon(
                        imageVector = Icons.Rounded.PlayCircle,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier
                            .align(Alignment.Center)
                            .size(30.dp)
                    )
                }
            }
        } else {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = item.title.ifBlank { item.content },
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(12.dp)
                )
            }
        }
    }
}

