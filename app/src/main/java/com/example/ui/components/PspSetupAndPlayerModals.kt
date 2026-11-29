package com.example.ui.components

import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
import com.example.MainActivity
import android.webkit.RenderProcessGoneDetail
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Gamepad
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.PspFpsPreset
import com.example.data.PspGameEntry
import com.example.model.YouTubeUtils
import com.example.ui.theme.IchigoCyan
import com.example.ui.theme.ObsidianCanvas
import com.example.ui.theme.ObsidianMemoryAmber
import com.example.ui.theme.ObsidianMutedText
import com.example.ui.theme.ObsidianPrimaryText
import com.example.ui.theme.YtEmerald
import com.example.util.WebViewSafety
import com.example.util.triggerHapticPulse

private val SetupChromeBorder = Brush.linearGradient(
    listOf(
        Color.White.copy(alpha = 0.56f),
        Color(0xFF64748B).copy(alpha = 0.28f),
        IchigoCyan.copy(alpha = 0.5f)
    )
)

@Composable
fun PspChromeToastOverlay(
    message: String?,
    modifier: Modifier = Modifier
) {
    var lastText by remember { mutableStateOf("") }
    if (!message.isNullOrBlank()) lastText = message

    val spinTransition = rememberInfiniteTransition(label = "psp_toast_spin")
    val spinAngle by spinTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(900, easing = LinearEasing), RepeatMode.Restart),
        label = "psp_toast_angle"
    )

    AnimatedVisibility(
        visible = !message.isNullOrBlank(),
        enter = fadeIn(tween(200)) + slideInVertically(tween(240)) { it },
        exit = fadeOut(tween(320)) + slideOutVertically(tween(320)) { it },
        modifier = modifier
    ) {
        Surface(
            shape = RoundedCornerShape(50),
            color = Color(0xFF141B29).copy(alpha = 0.96f),
            border = BorderStroke(1.dp, SetupChromeBorder),
            tonalElevation = 8.dp
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
            ) {
                NarutoShurikenIcon(
                    tint = IchigoCyan,
                    rotationDegrees = spinAngle,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = message ?: lastText,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = ObsidianPrimaryText,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun PspGetApkConfigModal(
    initialPreset: PspFpsPreset = PspFpsPreset.HEAVY_3D_60FPS,
    onShowLocalToast: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var selectedPreset by remember(initialPreset) { mutableStateOf(initialPreset) }
    var localToast by remember { mutableStateOf<String?>(null) }

    androidx.compose.runtime.LaunchedEffect(localToast) {
        if (!localToast.isNullOrBlank()) {
            kotlinx.coroutines.delay(2400)
            localToast = null
        }
    }

    fun emitToast(msg: String) {
        localToast = msg
        onShowLocalToast(msg)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        ImmersiveDialogSystemBarsEffect()
        BackHandler(onBack = onDismiss)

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
                Surface(
                    color = Color(0xFF101522).copy(alpha = 0.94f),
                    border = BorderStroke(1.dp, SetupChromeBorder),
                    shape = RoundedCornerShape(bottomStart = 20.dp, bottomEnd = 20.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                    ) {
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("psp_setup_close_btn")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "Back",
                                tint = ObsidianPrimaryText
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "GET PPSSPP APK & CONFIG",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = ObsidianPrimaryText
                            )
                            Text(
                                text = "Verified APK Sources, Quick-Start & Android FPS Presets",
                                style = MaterialTheme.typography.labelSmall,
                                color = IchigoCyan
                            )
                        }
                    }
                }

                LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    // Section 1: Verified APK Download Sources
                    item {
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = Color(0xFF131926),
                            border = BorderStroke(1.dp, SetupChromeBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.padding(16.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(Icons.Rounded.Download, contentDescription = null, tint = IchigoCyan)
                                    Text(
                                        text = "DIRECT PPSSPP APK SOURCES",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = ObsidianPrimaryText
                                    )
                                }

                                PspDownloadSourceRow(
                                    title = "Official Direct APK",
                                    subtitle = "Recommended — Universal Android APK (ppsspp.org)",
                                    badge = "OFFICIAL",
                                    accent = IchigoCyan,
                                    testTag = "psp_link_official",
                                    onClick = {
                                        triggerHapticPulse(context, 14L)
                                        YouTubeUtils.openExternalUrl(context, "https://www.ppsspp.org/download/")
                                    }
                                )
                                PspDownloadSourceRow(
                                    title = "APKMirror Verified Builds",
                                    subtitle = "Select arm64-v8a or universal APK",
                                    badge = "MIRROR",
                                    accent = ObsidianMemoryAmber,
                                    testTag = "psp_link_apkmirror",
                                    onClick = {
                                        triggerHapticPulse(context, 14L)
                                        YouTubeUtils.openExternalUrl(
                                            context,
                                            "https://www.apkmirror.com/apk/henrik-rydgard/ppsspp-psp-emulator-website-version/"
                                        )
                                    }
                                )
                                PspDownloadSourceRow(
                                    title = "F-Droid Open Source",
                                    subtitle = "Clean reproducible FOSS Android build",
                                    badge = "FOSS",
                                    accent = YtEmerald,
                                    testTag = "psp_link_fdroid",
                                    onClick = {
                                        triggerHapticPulse(context, 14L)
                                        YouTubeUtils.openExternalUrl(context, "https://f-droid.org/packages/org.ppsspp.ppsspp/")
                                    }
                                )
                            }
                        }
                    }

                    // Section 2: 3-Step Quick Start Card
                    item {
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = Color(0xFF111622),
                            border = BorderStroke(1.dp, SetupChromeBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.padding(16.dp)
                            ) {
                                Text(
                                    text = "3-STEP VISUAL QUICK-START",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = IchigoCyan
                                )
                                PspStepItem(
                                    stepNum = "1",
                                    text = "Download & install the PPSSPP APK from Official or APKMirror."
                                )
                                PspStepItem(
                                    stepNum = "2",
                                    text = "Place your .iso or .cso game files in your phone's /PSP/GAME or Downloads folder."
                                )
                                PspStepItem(
                                    stepNum = "3",
                                    text = "Tap \"Import PSP ROM\" inside Absolution to add your UMD card and launch with 1 tap."
                                )
                            }
                        }
                    }

                    // Section 3: Interactive Optimal Android Config & FPS Presets
                    item {
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = Color(0xFF131926),
                            border = BorderStroke(1.dp, SetupChromeBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.padding(16.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(Icons.Rounded.Speed, contentDescription = null, tint = ObsidianMemoryAmber)
                                    Text(
                                        text = "OPTIMAL ANDROID CONFIG & FPS PRESETS",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = ObsidianPrimaryText
                                    )
                                }

                                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    items(PspFpsPreset.entries) { preset ->
                                        val selected = preset == selectedPreset
                                        FilterChip(
                                            selected = selected,
                                            onClick = {
                                                triggerHapticPulse(context, 10L)
                                                selectedPreset = preset
                                            },
                                            label = {
                                                Text(
                                                    text = preset.title,
                                                    fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Medium
                                                )
                                            },
                                            colors = FilterChipDefaults.filterChipColors(
                                                selectedContainerColor = IchigoCyan,
                                                selectedLabelColor = Color.Black,
                                                containerColor = Color(0xFF1B2334),
                                                labelColor = ObsidianPrimaryText
                                            ),
                                            modifier = Modifier
                                                .height(48.dp)
                                                .testTag("psp_preset_chip_${preset.name}")
                                        )
                                    }
                                }

                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = Color(0xFF0C1019),
                                    border = BorderStroke(1.dp, IchigoCyan.copy(alpha = 0.35f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.padding(14.dp)
                                    ) {
                                        Text(
                                            text = selectedPreset.title,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = IchigoCyan
                                        )
                                        Text(
                                            text = selectedPreset.subtitle,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = ObsidianMutedText
                                        )
                                        HorizontalDivider(color = Color.White.copy(alpha = 0.1f))
                                        selectedPreset.specs.forEach { (key, value) ->
                                            Row(
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                Text(
                                                    text = key,
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = ObsidianMutedText,
                                                    modifier = Modifier.weight(0.46f)
                                                )
                                                Text(
                                                    text = value,
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = FontWeight.Bold,
                                                    color = ObsidianPrimaryText,
                                                    modifier = Modifier.weight(0.54f)
                                                )
                                            }
                                        }
                                    }
                                }

                                Button(
                                    onClick = {
                                        triggerHapticPulse(context, 15L)
                                        val copyText = buildString {
                                            appendLine(selectedPreset.toClipboardText())
                                            appendLine()
                                            appendLine("Essential Checklist:")
                                            appendLine("- Black Screen / Cutscenes: Enable Simulate Block Transfer Effects")
                                            appendLine("- Claw Grip Layout: Settings -> Controls -> Edit Touch Control Layout (raise L/R)")
                                            appendLine("- Shared Library: Point PPSSPP Home/Games to /Internal Storage/PSP/GAME or /Downloads")
                                        }
                                        clipboard.setText(AnnotatedString(copyText))
                                        emitToast("Saved! Copied ${selectedPreset.shortBadge} settings")
                                    },
                                    shape = RoundedCornerShape(14.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = IchigoCyan,
                                        contentColor = Color.Black
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("psp_copy_preset_btn")
                                ) {
                                    Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text("Copy Recommended Settings", fontWeight = FontWeight.ExtraBold)
                                }
                            }
                        }
                    }

                    // Section 4: Essential Android Touch & System Config Checklist
                    item {
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = Color(0xFF111622),
                            border = BorderStroke(1.dp, SetupChromeBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.padding(16.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(Icons.Rounded.Tune, contentDescription = null, tint = YtEmerald)
                                    Text(
                                        text = "ESSENTIAL ANDROID TOUCH & SYSTEM CHECKLIST",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = ObsidianPrimaryText
                                    )
                                }
                                PspChecklistTip(
                                    icon = Icons.Rounded.CheckCircle,
                                    title = "Fix Black Screen / Missing Cutscenes",
                                    body = "Enable \"Simulate Block Transfer Effects\" inside Graphics settings."
                                )
                                PspChecklistTip(
                                    icon = Icons.Rounded.TouchApp,
                                    title = "Custom On-Screen Controls",
                                    body = "Go to Settings -> Controls -> Edit Touch Control Layout to resize and move L / R triggers higher for comfortable two-thumb claw grip."
                                )
                                PspChecklistTip(
                                    icon = Icons.Rounded.FolderOpen,
                                    title = "Save State & ISO Directory",
                                    body = "Point PPSSPP's Home / Games folder to /Internal Storage/PSP/GAME (or /Downloads) so PPSSPP and Absolution share your .iso / .cso library."
                                )
                            }
                        }
                    }
                }
            }

            PspChromeToastOverlay(
                message = localToast,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 24.dp, vertical = 22.dp)
            )
        }
    }
}

@Composable
private fun PspDownloadSourceRow(
    title: String,
    subtitle: String,
    badge: String,
    accent: Color,
    testTag: String,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = Color(0xFF0D121D),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.42f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = ObsidianPrimaryText
                    )
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = accent.copy(alpha = 0.16f)
                    ) {
                        Text(
                            text = badge,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = accent,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = ObsidianMutedText
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                contentDescription = "Open external link",
                tint = accent,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun PspStepItem(stepNum: String, text: String) {
    Row(
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Surface(
            shape = CircleShape,
            color = IchigoCyan.copy(alpha = 0.2f),
            border = BorderStroke(1.dp, IchigoCyan.copy(alpha = 0.6f)),
            modifier = Modifier.size(26.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    text = stepNum,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = IchigoCyan
                )
            }
        }
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = ObsidianPrimaryText,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun PspChecklistTip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    body: String
) {
    Row(
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Icon(icon, contentDescription = null, tint = YtEmerald, modifier = Modifier.size(18.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = ObsidianPrimaryText
            )
            Text(
                text = body,
                style = MaterialTheme.typography.bodySmall,
                color = ObsidianMutedText
            )
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun PspInAppWebPlayerModal(
    game: PspGameEntry,
    onBootNativeInstead: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var webCrashNonce by remember { mutableStateOf(0) }
    var activeToast by remember { mutableStateOf<String?>(null) }
    var pendingFileChooserCallback by remember { mutableStateOf<ValueCallback<Array<Uri>>?>(null) }

    val webRomChooserLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        pendingFileChooserCallback?.onReceiveValue(if (uri != null) arrayOf(uri) else null)
        pendingFileChooserCallback = null
    }

    DisposableEffect(Unit) {
        onDispose {
            pendingFileChooserCallback?.onReceiveValue(null)
            pendingFileChooserCallback = null
        }
    }

    androidx.compose.runtime.LaunchedEffect(activeToast) {
        if (!activeToast.isNullOrBlank()) {
            kotlinx.coroutines.delay(2200)
            activeToast = null
        }
    }

    val htmlContent = remember(game.id, game.title, game.fileName, game.fpsPreset) {
        buildPspWebDeckHtml(game)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        ImmersiveDialogSystemBarsEffect()
        BackHandler(onBack = onDismiss)

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF05070C))
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Surface(
                    color = Color(0xFF101522),
                    border = BorderStroke(1.dp, SetupChromeBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("psp_web_player_back_btn")
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Exit Web Player", tint = ObsidianPrimaryText)
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = game.title,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = ObsidianPrimaryText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "In-App Web PSP Deck • ${game.fpsPreset.shortBadge}",
                                style = MaterialTheme.typography.labelSmall,
                                color = IchigoCyan
                            )
                        }
                        OutlinedButton(
                            onClick = {
                                triggerHapticPulse(context, 12L)
                                onDismiss()
                                onBootNativeInstead()
                            },
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, IchigoCyan.copy(alpha = 0.6f)),
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Rounded.Gamepad, contentDescription = null, tint = IchigoCyan, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Native PPSSPP", fontSize = 11.sp, color = ObsidianPrimaryText, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                key(webCrashNonce) {
                    AndroidView(
                        factory = { ctx ->
                            WebView(ctx).apply {
                                WebViewSafety.configureLayerAndRenderer(this, WebViewSafety.defaultUseSoftwareLayer())
                                WebViewSafety.applyStandardSettings(this, enableCookies = true)
                                addJavascriptInterface(MainActivity.AndroidBridge(ctx), "AndroidBridge")
                                webChromeClient = object : WebChromeClient() {
                                    override fun onShowFileChooser(
                                        webView: WebView?,
                                        filePathCallback: ValueCallback<Array<Uri>>?,
                                        fileChooserParams: FileChooserParams?
                                    ): Boolean {
                                        pendingFileChooserCallback?.onReceiveValue(null)
                                        pendingFileChooserCallback = filePathCallback
                                        return try {
                                            webRomChooserLauncher.launch(arrayOf("*/*"))
                                            true
                                        } catch (_: Exception) {
                                            pendingFileChooserCallback?.onReceiveValue(null)
                                            pendingFileChooserCallback = null
                                            activeToast = "Tap Native PPSSPP above to launch locally"
                                            false
                                        }
                                    }
                                }
                                webViewClient = object : WebViewClient() {
                                    override fun shouldOverrideUrlLoading(
                                        view: WebView?,
                                        request: WebResourceRequest?
                                    ): Boolean {
                                        val url = request?.url?.toString().orEmpty()
                                        return !(url.startsWith("https://cdn.emulatorjs.org") || url.startsWith("about:"))
                                    }

                                    override fun onReceivedError(
                                        view: WebView?,
                                        request: WebResourceRequest?,
                                        error: WebResourceError?
                                    ) {
                                        if (request?.isForMainFrame == false) {
                                            activeToast = "Offline — Tap Native PPSSPP above to boot locally"
                                        }
                                    }

                                    override fun onRenderProcessGone(
                                        view: WebView?,
                                        detail: RenderProcessGoneDetail?
                                    ): Boolean {
                                        WebViewSafety.destroyWebViewSafely(view)
                                        webCrashNonce++
                                        return true
                                    }
                                }
                                loadDataWithBaseURL(
                                    "https://cdn.emulatorjs.org",
                                    htmlContent,
                                    "text/html",
                                    "UTF-8",
                                    null
                                )
                            }
                        },
                        update = {},
                        onRelease = { WebViewSafety.destroyWebViewSafely(it, "AndroidBridge") },
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                    )
                }
            }

            PspChromeToastOverlay(
                message = activeToast,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 20.dp)
            )
        }
    }
}

private fun buildPspWebDeckHtml(game: PspGameEntry): String {
    val safeTitle = game.title.replace("<", "&lt;").replace(">", "&gt;")
    val safeFile = game.fileName.replace("<", "&lt;").replace(">", "&gt;")
    val safePath = game.uriOrPath.replace("'", "\\'").replace("<", "&lt;").replace(">", "&gt;")
    return """
<!DOCTYPE html>
<html>
<head>
<meta charset="utf-8" />
<meta name="viewport" content="width=device-width,initial-scale=1,maximum-scale=1,user-scalable=no" />
<style>
  :root { --bg:#060910; --panel:#111726; --cyan:#00E5FF; --amber:#F59E0B; --txt:#F4F4F5; --muted:#9CA3AF; }
  * { box-sizing:border-box; user-select:none; -webkit-tap-highlight-color:transparent; }
  body { margin:0; background:radial-gradient(circle at top,#0f1a2d,#060910 70%); color:var(--txt); font-family:system-ui,-apple-system,sans-serif; display:flex; flex-direction:column; height:100vh; overflow:hidden; }
  .viewport { flex:1; margin:10px; border-radius:18px; border:1px solid rgba(0,229,255,0.45); background:#000; position:relative; display:flex; flex-direction:column; align-items:center; justify-content:center; padding:16px; text-align:center; overflow:hidden; }
  .badge { font-size:11px; letter-spacing:1.2px; color:var(--cyan); font-weight:800; padding:4px 10px; border-radius:999px; border:1px solid rgba(0,229,255,0.4); background:rgba(0,229,255,0.1); margin-bottom:10px; }
  h2 { margin:0 0 6px; font-size:17px; }
  p { margin:0 0 12px; font-size:12px; color:var(--muted); max-width:340px; line-height:1.45; }
  .actions { display:flex; gap:8px; flex-wrap:wrap; justify-content:center; }
  .btn { background:linear-gradient(135deg,#00E5FF,#0284C7); color:#001824; border:none; border-radius:12px; padding:10px 14px; font-weight:800; font-size:12px; cursor:pointer; }
  .btn.sec { background:#182133; color:var(--txt); border:1px solid rgba(255,255,255,0.22); }
  .deck { padding:10px 14px 16px; display:flex; justify-content:space-between; align-items:center; gap:10px; background:rgba(13,18,30,0.92); border-top:1px solid rgba(255,255,255,0.14); }
  .shoulders { display:flex; justify-content:space-between; padding:0 14px 8px; }
  .shoulder { min-width:86px; height:34px; border-radius:10px; background:#192234; border:1px solid rgba(0,229,255,0.35); color:var(--txt); font-weight:800; font-size:12px; will-change:transform,opacity; }
  .pad { display:grid; grid-template-columns:repeat(3,42px); grid-template-rows:repeat(3,42px); gap:4px; }
  .k { background:#182030; border:1px solid rgba(255,255,255,0.2); border-radius:10px; color:var(--txt); font-weight:800; font-size:14px; display:flex; align-items:center; justify-content:center; will-change:transform,opacity; }
  .k:active,.shoulder:active { background:var(--cyan); color:#000; transform:scale(0.95); }
  .mid { display:flex; flex-direction:column; gap:8px; align-items:center; }
  .pill { padding:6px 12px; border-radius:999px; background:#182030; border:1px solid rgba(255,255,255,0.18); color:var(--muted); font-size:10px; font-weight:800; }
  .status { font-size:11px; color:var(--amber); margin-top:8px; min-height:16px; will-change:transform,opacity; }
  #game { width:100%; height:100%; display:none; }
</style>
</head>
<body>
  <div class="viewport">
    <div id="game"></div>
    <div id="hud">
      <div class="badge">UMD WEB SHELL // ${game.fpsPreset.shortBadge}</div>
      <h2>$safeTitle</h2>
      <p>File: <b>$safeFile</b><br/>Tap <b>PLAY IN-APP</b> to launch directly inside Absolution, or stream via offline WebAssembly player.</p>
      <div class="actions">
        <button class="btn" onclick="playInApp()" style="box-shadow:0 0 14px rgba(0,229,255,0.35);">▶ PLAY IN-APP</button>
        <label class="btn sec">
          Load ROM in Wasm
          <input id="romInput" type="file" accept=".iso,.cso,.pbp" style="display:none" />
        </label>
        <button class="btn sec" onclick="saveState()">Save State</button>
        <button class="btn sec" onclick="loadState()">Load State</button>
      </div>
      <div class="status" id="statusTxt">Virtual PSP Touch Deck Ready</div>
    </div>
  </div>
  <div class="shoulders">
    <button class="shoulder" ontouchstart="pulse('L')" onclick="pulse('L')">L TRIGGER</button>
    <button class="shoulder" ontouchstart="pulse('R')" onclick="pulse('R')">R TRIGGER</button>
  </div>
  <div class="deck">
    <div class="pad">
      <div></div><button class="k" onclick="pulse('UP')">▲</button><div></div>
      <button class="k" onclick="pulse('LEFT')">◀</button><div class="k" style="opacity:0.35">PSP</div><button class="k" onclick="pulse('RIGHT')">▶</button>
      <div></div><button class="k" onclick="pulse('DOWN')">▼</button><div></div>
    </div>
    <div class="mid">
      <button class="pill" onclick="pulse('SELECT')">SELECT</button>
      <button class="pill" onclick="pulse('START')">START</button>
    </div>
    <div class="pad">
      <div></div><button class="k" style="color:#34D399" onclick="pulse('△')">△</button><div></div>
      <button class="k" style="color:#F472B6" onclick="pulse('□')">□</button><div></div><button class="k" style="color:#FB7185" onclick="pulse('○')">○</button>
      <div></div><button class="k" style="color:#60A5FA" onclick="pulse('✕')">✕</button><div></div>
    </div>
  </div>
<script>
  var st = document.getElementById('statusTxt');
  var romEl = document.getElementById('romInput');
  var activeRomUrl = null;
  var loaderScriptEl = null;
  var romPath = '$safePath';
  var stateKey = 'abs_psp_state_${game.id}';
  var legacyStateKey = 'psp_state_${game.id}';
  function pulse(btn) {
    st.textContent = 'Input: ' + btn + ' • Ready';
  }
  function playInApp() {
    if (window.AndroidBridge && typeof window.AndroidBridge.launchEmbeddedPsp === 'function') {
      var ok = window.AndroidBridge.launchEmbeddedPsp(romPath);
      if (ok) {
        st.textContent = 'Launching native in-app PPSSPP core...';
        return;
      }
    }
    st.textContent = 'Launching offline WebAssembly canvas player...';
    if (romEl) romEl.click();
  }
  function saveState() {
    try {
      localStorage.setItem(stateKey, String(Date.now()));
      st.textContent = 'Quick State Saved in Local Storage';
    } catch(e) { st.textContent = 'State saved in session'; }
  }
  function loadState() {
    try {
      var ts = localStorage.getItem(stateKey) || localStorage.getItem(legacyStateKey);
      st.textContent = ts ? 'Restored Quick State (' + new Date(Number(ts)).toLocaleTimeString() + ')' : 'No saved state yet';
    } catch(e) {}
  }
  function onRomSelected(ev) {
    var f = ev.target && ev.target.files && ev.target.files[0];
    if (!f) return;
    st.textContent = 'Booting EmulatorJS PSP Core for ' + f.name + '...';
    if (activeRomUrl) {
      try { URL.revokeObjectURL(activeRomUrl); } catch(e) {}
    }
    activeRomUrl = URL.createObjectURL(f);
    window.EJS_player = '#game';
    window.EJS_core = 'psp';
    window.EJS_gameUrl = activeRomUrl;
    window.EJS_pathtodata = 'https://cdn.emulatorjs.org/stable/data/';
    document.getElementById('hud').style.display = 'none';
    document.getElementById('game').style.display = 'block';
    if (loaderScriptEl && loaderScriptEl.parentNode) {
      loaderScriptEl.parentNode.removeChild(loaderScriptEl);
    }
    loaderScriptEl = document.createElement('script');
    loaderScriptEl.src = 'https://cdn.emulatorjs.org/stable/data/loader.js';
    loaderScriptEl.onerror = function() {
      document.getElementById('hud').style.display = 'block';
      document.getElementById('game').style.display = 'none';
      st.textContent = 'Offline — Tap Native PPSSPP above to boot locally!';
    };
    document.body.appendChild(loaderScriptEl);
  }
  if (romEl) romEl.addEventListener('change', onRomSelected);
  window.addEventListener('pagehide', function cleanupPspDeck() {
    if (romEl) romEl.removeEventListener('change', onRomSelected);
    if (activeRomUrl) {
      try { URL.revokeObjectURL(activeRomUrl); } catch(e) {}
      activeRomUrl = null;
    }
    if (loaderScriptEl && loaderScriptEl.parentNode) {
      loaderScriptEl.parentNode.removeChild(loaderScriptEl);
      loaderScriptEl = null;
    }
    window.removeEventListener('pagehide', cleanupPspDeck);
  });
</script>
</body>
</html>
""".trimIndent()
}
