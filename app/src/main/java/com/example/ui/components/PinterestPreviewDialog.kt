package com.example.ui.components

import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.Bitmap
import android.media.MediaPlayer
import android.net.Uri
import android.net.http.SslError
import android.util.Log
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.RenderProcessGoneDetail
import android.webkit.SslErrorHandler
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.MediaController
import android.media.MediaMetadataRetriever
import android.widget.VideoView
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.wrapContentHeight
import com.example.ui.components.NarutoCinematicSaveOverlay
import com.example.ui.components.NarutoShurikenIcon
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
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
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
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.text.style.TextAlign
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
import com.example.util.WebNavigationDecision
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
    var userVideoRatioOverride by remember(item.id) { mutableStateOf<Float?>(null) }
    var showAnimeSaveOverlay by remember { mutableStateOf(false) }

    val isYouTubeShorts = remember(item.youtubeUrl, item.tags, item.title) {
        val url = item.youtubeUrl?.lowercase().orEmpty()
        val title = item.title.lowercase()
        val tags = item.tags.joinToString(" ").lowercase()
        url.contains("/shorts/") || url.contains("shorts") ||
            title.contains("#short") || title.contains("#shorts") || title.contains("#tadc") ||
            tags.contains("short") || tags.contains("shorts") || tags.contains("tiktok") || tags.contains("reel")
    }
    val effectiveYtRatio = userVideoRatioOverride ?: if (isYouTubeShorts) (9f / 16f) else (16f / 9f)

    val detectedLocalRatio = remember(item.videoUri) {
        if (!item.videoUri.isNullOrBlank()) {
            try {
                val retriever = MediaMetadataRetriever()
                retriever.setDataSource(context, Uri.parse(item.videoUri))
                val width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toFloatOrNull()
                val height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toFloatOrNull()
                val rotation = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
                retriever.release()
                if (width != null && height != null && width > 0 && height > 0) {
                    if (rotation == 90 || rotation == 270) (height / width).coerceIn(0.45f, 2.2f)
                    else (width / height).coerceIn(0.45f, 2.2f)
                } else null
            } catch (_: Throwable) { null }
        } else null
    }
    val effectiveLocalRatio = userVideoRatioOverride ?: detectedLocalRatio ?: (9f / 16f)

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
                                    .aspectRatio(effectiveLocalRatio)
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
                                            onClick = {
                                                userVideoRatioOverride = if (effectiveLocalRatio < 1.0f) (16f / 9f) else (9f / 16f)
                                            },
                                            shape = RoundedCornerShape(50),
                                            color = Color.Black.copy(alpha = 0.56f),
                                            modifier = Modifier.height(38.dp)
                                        ) {
                                            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 10.dp)) {
                                                Text(
                                                    text = if (effectiveLocalRatio < 1.0f) "9:16" else "16:9",
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = Color.White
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
                            val mobileWatchUrl = remember(ytVideoId) {
                                YouTubeUtils.buildMobileWatchUrl(ytVideoId)
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(effectiveYtRatio)
                                    .background(Color.Black),
                                contentAlignment = Alignment.Center
                            ) {
                                if (!isYouTubeInlineFullscreen && customWebFullscreenView == null) {
                                    SafeYouTubeWatchWebView(
                                        watchUrl = mobileWatchUrl,
                                        onShowCustomView = { view, callback ->
                                            if (view == null) {
                                                callback?.onCustomViewHidden()
                                            } else if (customWebFullscreenView != null) {
                                                callback?.onCustomViewHidden()
                                            } else {
                                                customWebFullscreenView = view
                                                customWebFullscreenCallback = callback
                                            }
                                        },
                                        onHideCustomView = { exitWebFullscreen() },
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
                                        onClick = {
                                            userVideoRatioOverride = if (effectiveYtRatio < 1.0f) (16f / 9f) else (9f / 16f)
                                        },
                                        shape = RoundedCornerShape(50),
                                        color = Color.Black.copy(alpha = 0.72f),
                                        modifier = Modifier.testTag("pinterest_detail_aspect_toggle_btn")
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                                        ) {
                                            Text(
                                                text = if (effectiveYtRatio < 1.0f) "9:16 Shorts" else "16:9 Wide",
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = Color.White
                                            )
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
                                contentScale = ContentScale.FillWidth,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .wrapContentHeight()
                            )
                        }

                        !ytThumb.isNullOrBlank() -> {
                            val req = remember(ytThumb, context) {
                                ImageRequest.Builder(context).data(ytThumb).build()
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(effectiveYtRatio)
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
                            onClick = {
                                showAnimeSaveOverlay = true
                                onToggleArchive(item)
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isArchived) MaterialTheme.colorScheme.surfaceVariant else Color(0xFFE60023),
                                contentColor = if (isArchived) MaterialTheme.colorScheme.onSurface else Color.White
                            ),
                            shape = RoundedCornerShape(50),
                            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
                            modifier = Modifier.testTag("pinterest_detail_save_pill")
                        ) {
                            NarutoShurikenIcon(
                                modifier = Modifier.size(17.dp),
                                tint = if (isArchived) MaterialTheme.colorScheme.onSurface else Color.White,
                                ringGleam = Color(0xFF22D3EE)
                            )
                            Spacer(Modifier.width(6.dp))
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

    // Dedicated Compose Fullscreen Player Dialog for YouTube inside Memory tab
    if (isYouTubeInlineFullscreen && ytVideoId != null) {
        val fsWatchUrl = remember(ytVideoId) { YouTubeUtils.buildMobileWatchUrl(ytVideoId) }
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
                SafeYouTubeWatchWebView(
                    watchUrl = fsWatchUrl,
                    onShowCustomView = { _, callback -> callback?.onCustomViewHidden() },
                    onHideCustomView = {},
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

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun SafeYouTubeWatchWebView(
    watchUrl: String,
    onShowCustomView: (View?, WebChromeClient.CustomViewCallback?) -> Unit,
    onHideCustomView: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var webViewInstanceKey by remember { mutableIntStateOf(0) }
    var rendererCrashCount by remember { mutableIntStateOf(0) }
    var useSoftwareLayer by remember { mutableStateOf(WebViewSafety.defaultUseSoftwareLayer()) }
    var webViewUnavailable by remember { mutableStateOf(false) }
    var webErrorMessage by remember { mutableStateOf<String?>(null) }

    Box(
        modifier = modifier.background(Color.Black),
        contentAlignment = Alignment.Center
    ) {
        if (webViewUnavailable || webErrorMessage != null) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(20.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = null,
                    tint = YtRed,
                    modifier = Modifier.size(30.dp)
                )
                Text(
                    text = if (webViewUnavailable) "Video Renderer Paused" else "Video Failed to Load",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
                Text(
                    text = webErrorMessage
                        ?: "The embedded player stopped on this device. Reload in safe mode or open YouTube externally.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.78f),
                    textAlign = TextAlign.Center
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilledTonalButton(
                        onClick = {
                            rendererCrashCount = 0
                            useSoftwareLayer = true
                            webErrorMessage = null
                            webViewUnavailable = false
                            webViewInstanceKey++
                        }
                    ) {
                        Text("Reload Safe")
                    }
                    Button(
                        onClick = { YouTubeUtils.openExternalUrl(context, watchUrl) },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = YtRed,
                            contentColor = Color.White
                        )
                    ) {
                        Text("Open YouTube")
                    }
                }
            }
        } else {
            key(watchUrl, webViewInstanceKey) {
                AndroidView(
                    factory = { ctx ->
                        try {
                            WebView(ctx).apply {
                                layoutParams = ViewGroup.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT
                                )
                                WebViewSafety.configureLayerAndRenderer(this, useSoftwareLayer)
                                WebViewSafety.applyStandardSettings(this, enableCookies = true)
                                webChromeClient = object : WebChromeClient() {
                                    override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                                        onShowCustomView(view, callback)
                                    }

                                    override fun onHideCustomView() {
                                        onHideCustomView()
                                    }
                                }
                                webViewClient = object : WebViewClient() {
                                    override fun shouldOverrideUrlLoading(
                                        view: WebView?,
                                        request: WebResourceRequest?
                                    ): Boolean {
                                        return when (val decision = WebViewSafety.resolveNavigationUrl(request?.url?.toString())) {
                                            WebNavigationDecision.AllowInWebView -> false
                                            is WebNavigationDecision.LoadRedirect -> {
                                                view?.loadUrl(decision.safeUrl)
                                                true
                                            }
                                            WebNavigationDecision.Block -> true
                                        }
                                    }

                                    override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                                        webErrorMessage = null
                                    }

                                    override fun onPageFinished(view: WebView?, url: String?) {
                                        runCatching { CookieManager.getInstance().flush() }
                                    }

                                    override fun onReceivedError(
                                        view: WebView?,
                                        request: WebResourceRequest?,
                                        error: WebResourceError?
                                    ) {
                                        val code = error?.errorCode ?: 0
                                        if (WebViewSafety.shouldSurfaceMainFrameError(code, request?.isForMainFrame == true)) {
                                            webErrorMessage = WebViewSafety.formatWebErrorMessage(error)
                                        }
                                    }

                                    override fun onReceivedHttpError(
                                        view: WebView?,
                                        request: WebResourceRequest?,
                                        errorResponse: WebResourceResponse?
                                    ) {
                                        val status = errorResponse?.statusCode ?: 0
                                        if (request?.isForMainFrame == true && status >= 500) {
                                            webErrorMessage = "YouTube returned a temporary server error ($status). Tap Reload Safe to retry."
                                        }
                                    }

                                    override fun onReceivedSslError(
                                        view: WebView?,
                                        handler: SslErrorHandler?,
                                        error: SslError?
                                    ) {
                                        handler?.cancel()
                                        webErrorMessage = "Secure connection to YouTube failed. Please verify your network."
                                    }

                                    override fun onRenderProcessGone(
                                        view: WebView?,
                                        detail: RenderProcessGoneDetail?
                                    ): Boolean {
                                        val crashed = WebViewSafety.didRenderProcessCrash(detail)
                                        Log.e(
                                            "PinterestPreview",
                                            "WebView renderer process gone (didCrash=$crashed, crashCount=$rendererCrashCount)"
                                        )
                                        WebViewSafety.destroyWebViewSafely(view)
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
                                loadUrl(watchUrl)
                            }
                        } catch (t: Throwable) {
                            Log.e("PinterestPreview", "Failed to initialize WebView", t)
                            webViewUnavailable = true
                            FrameLayout(ctx)
                        }
                    },
                    onRelease = { view ->
                        (view as? WebView)?.let { wv ->
                            WebViewSafety.destroyWebViewSafely(wv)
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
    }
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

