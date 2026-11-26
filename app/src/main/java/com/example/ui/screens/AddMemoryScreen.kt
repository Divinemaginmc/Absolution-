package com.example.ui.screens

import android.Manifest
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.AddCircleOutline
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.ImageSearch
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.model.AiOrganizedResult
import com.example.model.AppSettings
import com.example.model.GoogleSearchMode
import com.example.model.SharedList
import com.example.model.SpaceAccent
import com.example.model.SpaceCategory
import com.example.model.TrendingSuggestion
import com.example.ui.components.AbsoluteMaginCodex
import com.example.ui.components.GeminiSparkleBotIcon
import com.example.ui.components.GlassSurface
import com.example.ui.components.GoogleGLogo
import com.example.ui.components.GoogleImageSearchSheet
import com.example.ui.components.GuideTarget
import com.example.ui.components.registerGuideTarget
import com.example.ui.theme.YtBlue
import com.example.ui.theme.YtRed
import com.example.ui.theme.fontFamilyForPreset
import com.example.util.ReminderPreset
import com.example.util.TimeUtils
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalFoundationApi::class)
@Suppress("UNUSED_PARAMETER")
@Composable
fun AddMemoryScreen(
    displayName: String,
    avatarUri: String?,
    captureText: String,
    pendingPhotoUri: String?,
    pendingVideoUri: String?,
    pendingYouTubeUrl: String?,
    pendingReminderMillis: Long?,
    spaces: List<SharedList>,
    pendingSpace: SharedList?,
    aiAutoOrganizeEnabled: Boolean,
    isCapturing: Boolean,
    settings: AppSettings,
    trendingSuggestions: List<TrendingSuggestion>,
    previewInsightProvider: (String, Boolean, String?) -> AiOrganizedResult,
    onTextChange: (String) -> Unit,
    onPhotoPicked: (String?) -> Unit,
    onVideoPicked: (String?) -> Unit,
    onYouTubeUrlChange: (String?) -> Unit,
    onSelectSpace: (SharedList?) -> Unit,
    onCreateSpace: (name: String, description: String, accent: SpaceAccent, category: SpaceCategory, collaboratorUid: String?) -> Unit,
    onToggleAi: () -> Unit,
    onCycleFont: () -> Unit,
    onSelectReminderPreset: (ReminderPreset?) -> Unit,
    onSelectReminderMillis: (Long?) -> Unit,
    onApplyTrendingSuggestion: (TrendingSuggestion) -> Unit,
    onSaveMemory: () -> Unit,
    onGoToMemTab: () -> Unit,
    onOpenAssistant: () -> Unit = {},
    onUpdateAvatar: (String) -> Unit,
    onSaveImageMemory: (imageUrl: String, query: String) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scrollState = rememberScrollState()
    val coroutineScope = rememberCoroutineScope()
    val inputBringIntoView = remember { BringIntoViewRequester() }
    val activeFontFamily = remember(settings.fontStylePreset) {
        fontFamilyForPreset(settings.fontStylePreset)
    }

    var isComposerExpanded by rememberSaveable { mutableStateOf(false) }
    var showLeftMediaMenu by remember { mutableStateOf(false) }
    var showRightGoogleMenu by remember { mutableStateOf(false) }
    var showYouTubeField by remember(pendingYouTubeUrl) { mutableStateOf(!pendingYouTubeUrl.isNullOrBlank()) }
    var youtubeInput by remember(pendingYouTubeUrl) { mutableStateOf(pendingYouTubeUrl.orEmpty()) }
    var activeGoogleLaunch by remember { mutableStateOf<Pair<String, GoogleSearchMode>?>(null) }

    // Voice dictation state for microphone button
    var isListening by remember { mutableStateOf(false) }
    var partialSpeech by remember { mutableStateOf("") }
    var speechHint by remember { mutableStateOf<String?>(null) }
    val latestCaptureText by rememberUpdatedState(captureText)

    fun appendSpokenText(spoken: String) {
        val cleaned = spoken.trim()
        if (cleaned.isEmpty()) return
        val base = latestCaptureText.trimEnd()
        val combined = if (base.isEmpty()) cleaned else "$base $cleaned"
        onTextChange(combined)
        isComposerExpanded = true
        speechHint = null
    }

    val voiceActivityLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        isListening = false
        if (result.resultCode == Activity.RESULT_OK) {
            val matches = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            val transcript = matches?.firstOrNull().orEmpty()
            if (transcript.isNotBlank()) {
                appendSpokenText(transcript)
            }
        }
    }

    val speechRecognizer = remember(context) {
        if (SpeechRecognizer.isRecognitionAvailable(context)) {
            runCatching { SpeechRecognizer.createSpeechRecognizer(context) }.getOrNull()
        } else {
            null
        }
    }

    DisposableEffect(speechRecognizer) {
        if (speechRecognizer != null) {
            speechRecognizer.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    isListening = true
                    partialSpeech = ""
                    speechHint = "Listening…"
                }

                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() {}

                override fun onError(error: Int) {
                    isListening = false
                    partialSpeech = ""
                    speechHint = when (error) {
                        SpeechRecognizer.ERROR_NO_MATCH,
                        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "Didn't catch that — tap mic to try again."
                        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission required."
                        else -> "Voice input unavailable right now."
                    }
                }

                override fun onResults(results: Bundle?) {
                    isListening = false
                    val list = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    val spoken = list?.firstOrNull().orEmpty()
                    partialSpeech = ""
                    if (spoken.isNotBlank()) {
                        appendSpokenText(spoken)
                    } else {
                        speechHint = null
                    }
                }

                override fun onPartialResults(partialResults: Bundle?) {
                    val partial = partialResults
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()
                        .orEmpty()
                    if (partial.isNotBlank()) {
                        partialSpeech = partial
                    }
                }

                override fun onEvent(eventType: Int, params: Bundle?) {}
            })
        }
        onDispose {
            runCatching {
                speechRecognizer?.cancel()
                speechRecognizer?.destroy()
            }
        }
    }

    fun startSpeechCapture() {
        speechHint = null
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak a memory or reminder…")
        }
        if (speechRecognizer != null) {
            try {
                isListening = true
                speechRecognizer.startListening(intent)
                return
            } catch (_: SecurityException) {
                isListening = false
            } catch (_: Exception) {
                isListening = false
            }
        }
        try {
            voiceActivityLauncher.launch(intent)
        } catch (_: ActivityNotFoundException) {
            isListening = false
            speechHint = "Speech recognition service not available on this device."
        }
    }

    val audioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            startSpeechCapture()
        } else {
            speechHint = "Allow microphone access to dictate memories."
        }
    }

    fun onMicButtonClick() {
        showLeftMediaMenu = false
        showRightGoogleMenu = false
        if (isListening) {
            isListening = false
            partialSpeech = ""
            speechHint = null
            runCatching { speechRecognizer?.stopListening() }
            return
        }
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            startSpeechCapture()
        } else {
            audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    val imagePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            onPhotoPicked(uri.toString())
            isComposerExpanded = true
            showLeftMediaMenu = false
        }
    }

    val videoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            onVideoPicked(uri.toString())
            isComposerExpanded = true
            showLeftMediaMenu = false
        }
    }

    val hasAnyMedia = !pendingPhotoUri.isNullOrBlank() || !pendingVideoUri.isNullOrBlank()
    val expandedNow = isComposerExpanded || captureText.isNotBlank() || hasAnyMedia || !pendingYouTubeUrl.isNullOrBlank()
    val canSave = (captureText.isNotBlank() || hasAnyMedia || !pendingYouTubeUrl.isNullOrBlank()) && !isCapturing

    LaunchedEffect(expandedNow) {
        if (expandedNow) {
            delay(180L)
            runCatching { inputBringIntoView.bringIntoView() }
        }
    }

    // 650ms typing pause debounce before evaluating live AI suggestions
    var settledCaptureText by remember { mutableStateOf(captureText) }
    LaunchedEffect(captureText) {
        if (captureText.isBlank()) {
            settledCaptureText = ""
        } else {
            delay(650L)
            settledCaptureText = captureText
        }
    }

    val liveInsight = remember(settledCaptureText, pendingPhotoUri, pendingVideoUri, pendingYouTubeUrl) {
        previewInsightProvider(settledCaptureText, hasAnyMedia, pendingYouTubeUrl)
    }

    // Rotating Codex quotes shown inside top Magin Assistant card
    val codexHighlights = remember {
        AbsoluteMaginCodex.chapters.flatMap { ch ->
            ch.subsections.map { sub -> "${ch.roman}. ${sub.title}: ${sub.summary}" }
        }
    }
    var codexIdx by remember { mutableIntStateOf(0) }
    LaunchedEffect(codexHighlights.size) {
        if (codexHighlights.isEmpty()) return@LaunchedEffect
        while (true) {
            delay(5400L)
            codexIdx = (codexIdx + 1) % codexHighlights.size
        }
    }
    val activeCodexLine = codexHighlights.getOrNull(
        if (codexHighlights.isEmpty()) 0 else codexIdx % codexHighlights.size
    )

    val sparkleScale = if (settings.reducedMotion) {
        1f
    } else {
        val pulseTransition = rememberInfiniteTransition(label = "assistant_badge_pulse")
        pulseTransition.animateFloat(
            initialValue = 0.94f,
            targetValue = 1.08f,
            animationSpec = infiniteRepeatable(
                animation = tween(1400, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "sparkle_scale"
        ).value
    }

    val conversationalFeedback = remember(
        settledCaptureText,
        pendingPhotoUri,
        pendingVideoUri,
        pendingYouTubeUrl,
        pendingReminderMillis,
        liveInsight,
        displayName
    ) {
        when {
            !pendingVideoUri.isNullOrBlank() && settledCaptureText.isBlank() ->
                "Video attached and ready. Tap the bar to add a quick caption or save it straight to your Memories board."
            !pendingPhotoUri.isNullOrBlank() && settledCaptureText.isBlank() ->
                "Image attached! Add context or a reminder phrase like \"review tomorrow at 5pm\", then hit Save."
            !pendingYouTubeUrl.isNullOrBlank() && settledCaptureText.isBlank() ->
                "YouTube link linked cleanly. I'll file it under Starred YT so you can jump back anytime."
            settledCaptureText.isBlank() ->
                "Ready whenever you are, ${displayName.ifBlank { "Creator" }}. Tap the center bar to write, Mic to dictate, ⊕ for photos & videos, or G to search."
            else -> buildString {
                append("Filed under ${liveInsight.category.displayName}")
                if (liveInsight.tags.isNotEmpty()) {
                    append(" • ")
                    append(liveInsight.tags.take(3).joinToString(" ") { "#$it" })
                }
                append(". ${liveInsight.aiNote}")
            }
        }
    }

    // Ink-writing cycling suggestion state (compact 1-2 line strip)
    var suggestionIdx by rememberIntStateOfCompat(trendingSuggestions.size)
    val inkProgress = remember { Animatable(0f) }
    val suggestionAlpha = remember { Animatable(0f) }

    LaunchedEffect(trendingSuggestions, settings.aiTrendingSuggestions, settings.reducedMotion) {
        if (!settings.aiTrendingSuggestions || trendingSuggestions.isEmpty()) return@LaunchedEffect
        while (true) {
            if (settings.reducedMotion) {
                inkProgress.snapTo(1f)
                suggestionAlpha.snapTo(1f)
                delay(4200L)
            } else {
                inkProgress.snapTo(0f)
                suggestionAlpha.snapTo(1f)
                inkProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 900, easing = FastOutSlowInEasing)
                )
                delay(2800L)
                suggestionAlpha.animateTo(
                    targetValue = 0f,
                    animationSpec = tween(durationMillis = 480, easing = FastOutSlowInEasing)
                )
                delay(420L)
            }
            suggestionIdx = (suggestionIdx + 1) % trendingSuggestions.size
        }
    }

    val currentSuggestion = trendingSuggestions.getOrNull(
        if (trendingSuggestions.isEmpty()) 0 else suggestionIdx % trendingSuggestions.size
    )

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 680.dp)
                .fillMaxSize()
                .imePadding()
                .verticalScroll(scrollState)
                .padding(start = 18.dp, end = 18.dp, top = 54.dp, bottom = 92.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // 1. TOP: ChatGPT / Gemini-Style Feedback Response Card + Switch Font + Compact Ink Suggestion
            GlassSurface(
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .registerGuideTarget(GuideTarget.MAGIN_ASSISTANT)
                    .testTag("add_top_gemini_feedback_card")
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.padding(16.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Surface(
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                                shape = CircleShape,
                                modifier = Modifier
                                    .size(30.dp)
                                    .scale(sparkleScale)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    GeminiSparkleBotIcon(size = 18.dp)
                                }
                            }
                            Column {
                                Text(
                                    text = "Magin Assistant",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Live memory response",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Surface(
                            onClick = onToggleAi,
                            shape = RoundedCornerShape(50),
                            color = if (aiAutoOrganizeEnabled) {
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant
                            }
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AutoAwesome,
                                    contentDescription = "Toggle Auto-Organize",
                                    tint = if (aiAutoOrganizeEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = if (aiAutoOrganizeEnabled) "Auto AI" else "Manual",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (aiAutoOrganizeEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    // Conversational ChatGPT/Gemini style response text with smooth transition
                    AnimatedContent(
                        targetState = conversationalFeedback,
                        transitionSpec = {
                            (fadeIn(tween(220)) + slideInVertically(tween(220)) { it / 4 })
                                .togetherWith(fadeOut(tween(160)) + slideOutVertically(tween(160)) { -it / 4 })
                        },
                        label = "assistant_feedback_transition"
                    ) { feedbackText ->
                        Text(
                            text = feedbackText,
                            style = MaterialTheme.typography.bodyMedium.copy(fontFamily = activeFontFamily),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    if (activeCodexLine != null) {
                        AnimatedContent(
                            targetState = activeCodexLine,
                            transitionSpec = {
                                (fadeIn(tween(260)) + slideInVertically(tween(260)) { it / 3 })
                                    .togetherWith(fadeOut(tween(180)) + slideOutVertically(tween(180)) { -it / 3 })
                            },
                            label = "codex_quote_cycle"
                        ) { quote ->
                            Text(
                                text = "Codex • $quote",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = activeFontFamily),
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.90f),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    if (liveInsight.suggestedReminderMillis != null && pendingReminderMillis == null && captureText.isNotBlank()) {
                        Surface(
                            onClick = { onSelectReminderMillis(liveInsight.suggestedReminderMillis) },
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.NotificationsActive,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = "Set detected recall: ${liveInsight.suggestedReminderLabel ?: "Scheduled"}",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }

                    // Shrunk 1-2 line ink-writing cycling suggestion
                    if (settings.aiTrendingSuggestions && currentSuggestion != null) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    onApplyTrendingSuggestion(currentSuggestion)
                                    isComposerExpanded = true
                                }
                                .padding(vertical = 2.dp)
                                .alpha(suggestionAlpha.value.coerceIn(0f, 1f))
                                .testTag("ink_cycling_suggestion")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.EditNote,
                                contentDescription = "Writing suggestion",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .drawWithContent {
                                        clipRect(right = size.width * inkProgress.value.coerceIn(0f, 1f)) {
                                            this@drawWithContent.drawContent()
                                        }
                                    }
                            ) {
                                Text(
                                    text = "${currentSuggestion.title} — ${currentSuggestion.body}",
                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = activeFontFamily),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    // Bottom bar inside feedback card: Switch Font button (Aa)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Surface(
                            onClick = onCycleFont,
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.testTag("plus_switch_font_btn")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = settings.fontStylePreset.badge,
                                    style = MaterialTheme.typography.labelLarge.copy(fontFamily = activeFontFamily),
                                    fontWeight = FontWeight.ExtraBold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = "Font: ${settings.fontStylePreset.displayName}",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (pendingReminderMillis != null) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Alarm,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Text(
                                        text = TimeUtils.formatReminderRelative(pendingReminderMillis),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }

                            Surface(
                                onClick = onOpenAssistant,
                                shape = RoundedCornerShape(50),
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                                modifier = Modifier.testTag("plus_open_fullscreen_ai_btn")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                ) {
                                    Text(
                                        text = "Full AI",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                        contentDescription = "Open Full-Screen Gemini AI",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(13.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 2. MIDDLE: Unified 3-Zone Pill Bar ([ ⊕ ] Input bar [ G ]) + Popups + Inline Composer
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                GlassSurface(
                    shape = RoundedCornerShape(28.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .registerGuideTarget(GuideTarget.UNIFIED_CAPTURE_BAR)
                        .testTag("plus_unified_input_bar")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 6.dp)
                    ) {
                        // Left Input Logo (⊕) -> Add Images / Add Videos
                        IconButton(
                            onClick = {
                                showLeftMediaMenu = !showLeftMediaMenu
                                showRightGoogleMenu = false
                            },
                            modifier = Modifier
                                .size(46.dp)
                                .clip(CircleShape)
                                .background(
                                    if (showLeftMediaMenu) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                                    else Color.Transparent
                                )
                                .registerGuideTarget(GuideTarget.MEDIA_ATTACH)
                                .testTag("plus_left_media_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AddCircleOutline,
                                contentDescription = "Add images or videos",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(23.dp)
                            )
                        }

                        // Center Bar -> Click to expand inline text composer
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(20.dp))
                                .clickable {
                                    showLeftMediaMenu = false
                                    showRightGoogleMenu = false
                                    isComposerExpanded = !expandedNow || !isComposerExpanded
                                }
                                .padding(horizontal = 10.dp, vertical = 12.dp)
                                .testTag("plus_center_input_trigger")
                        ) {
                            val summaryText = when {
                                captureText.isNotBlank() -> captureText.lineSequence().firstOrNull().orEmpty()
                                !pendingPhotoUri.isNullOrBlank() -> "Photo attached — tap to add notes…"
                                !pendingVideoUri.isNullOrBlank() -> "Video attached — tap to add notes…"
                                !pendingYouTubeUrl.isNullOrBlank() -> "YouTube linked — tap to edit…"
                                else -> "Tap to write in ${settings.fontStylePreset.displayName}…"
                            }
                            Text(
                                text = summaryText,
                                style = MaterialTheme.typography.bodyMedium.copy(fontFamily = activeFontFamily),
                                color = if (captureText.isNotBlank() || hasAnyMedia) {
                                    MaterialTheme.colorScheme.onSurface
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        // Voice Dictation Microphone Button
                        IconButton(
                            onClick = { onMicButtonClick() },
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(
                                    if (isListening) MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)
                                    else Color.Transparent
                                )
                                .testTag("composer_mic_button")
                        ) {
                            Icon(
                                imageVector = if (isListening) Icons.Rounded.GraphicEq else Icons.Rounded.Mic,
                                contentDescription = if (isListening) "Stop voice input" else "Start voice dictation",
                                tint = if (isListening) YtRed else MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(22.dp)
                            )
                        }

                        // Right Google Logo (G) -> Search Image / Normal Search
                        IconButton(
                            onClick = {
                                showRightGoogleMenu = !showRightGoogleMenu
                                showLeftMediaMenu = false
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(
                                    if (showRightGoogleMenu) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                                    else Color.Transparent
                                )
                                .registerGuideTarget(GuideTarget.GOOGLE_SEARCH)
                                .testTag("plus_right_google_btn")
                        ) {
                            GoogleGLogo(size = 20.dp)
                        }
                    }
                }

                // Live listening / voice feedback indicator
                AnimatedVisibility(visible = isListening || speechHint != null) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Icon(
                                imageVector = if (isListening) Icons.Rounded.GraphicEq else Icons.Rounded.Mic,
                                contentDescription = null,
                                tint = if (isListening) YtRed else MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = when {
                                    partialSpeech.isNotBlank() -> "Hearing: $partialSpeech"
                                    speechHint != null -> speechHint!!
                                    else -> "Listening for voice input…"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                // Left Popup Menu: Add Images | Add Videos
                AnimatedVisibility(
                    visible = showLeftMediaMenu,
                    enter = fadeIn(tween(180)) + expandVertically(tween(200)),
                    exit = fadeOut(tween(150)) + shrinkVertically(tween(180))
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        OutlinedButton(
                            onClick = {
                                imagePickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            shape = RoundedCornerShape(16.dp),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("add_tab_pick_photo")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AddPhotoAlternate,
                                contentDescription = null,
                                tint = YtBlue,
                                modifier = Modifier.size(19.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("Add Images", fontWeight = FontWeight.SemiBold)
                        }

                        OutlinedButton(
                            onClick = {
                                videoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                                )
                            },
                            shape = RoundedCornerShape(16.dp),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("add_tab_pick_video")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.VideoLibrary,
                                contentDescription = null,
                                tint = YtRed,
                                modifier = Modifier.size(19.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("Add Videos", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }

                // Right Popup Menu: Search Image | Normal Search
                AnimatedVisibility(
                    visible = showRightGoogleMenu,
                    enter = fadeIn(tween(180)) + expandVertically(tween(200)),
                    exit = fadeOut(tween(150)) + shrinkVertically(tween(180))
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        OutlinedButton(
                            onClick = {
                                showRightGoogleMenu = false
                                val q = captureText.trim().take(48).ifBlank { "inspiration photography" }
                                activeGoogleLaunch = q to GoogleSearchMode.IMAGE_SEARCH
                            },
                            shape = RoundedCornerShape(16.dp),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("add_google_image_search_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ImageSearch,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(19.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("Search Image", fontWeight = FontWeight.SemiBold)
                        }

                        OutlinedButton(
                            onClick = {
                                showRightGoogleMenu = false
                                val q = captureText.trim().take(60).ifBlank { "trending ideas" }
                                activeGoogleLaunch = q to GoogleSearchMode.WEB_SEARCH
                            },
                            shape = RoundedCornerShape(16.dp),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("add_google_normal_search_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Search,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(19.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("Normal Search", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }

                // Expanded Inline Composer Card
                AnimatedVisibility(
                    visible = expandedNow,
                    enter = fadeIn(tween(220)) + expandVertically(tween(240)),
                    exit = fadeOut(tween(180)) + shrinkVertically(tween(200))
                ) {
                    GlassSurface(
                        shape = RoundedCornerShape(24.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("add_middle_composer_card")
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.padding(16.dp)
                        ) {
                            if (!pendingPhotoUri.isNullOrBlank()) {
                                val photoRequest = remember(pendingPhotoUri, context) {
                                    ImageRequest.Builder(context).data(pendingPhotoUri).build()
                                }
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .aspectRatio(16f / 10f)
                                ) {
                                    AsyncImage(
                                        model = photoRequest,
                                        contentDescription = "Selected memory picture",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .clip(RoundedCornerShape(16.dp))
                                    )
                                    IconButton(
                                        onClick = { onPhotoPicked(null) },
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(8.dp)
                                            .size(34.dp)
                                            .clip(CircleShape)
                                            .background(Color.Black.copy(alpha = 0.65f))
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = "Remove picture",
                                            tint = Color.White,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }

                            if (!pendingVideoUri.isNullOrBlank()) {
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Surface(
                                                color = YtRed.copy(alpha = 0.14f),
                                                shape = CircleShape,
                                                modifier = Modifier.size(38.dp)
                                            ) {
                                                Box(contentAlignment = Alignment.Center) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.Videocam,
                                                        contentDescription = null,
                                                        tint = YtRed,
                                                        modifier = Modifier.size(20.dp)
                                                    )
                                                }
                                            }
                                            Column {
                                                Text(
                                                    text = "Gallery Video Attached",
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = FontWeight.Bold
                                                )
                                                Text(
                                                    text = "Tap preview in Memories to watch",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                        IconButton(onClick = { onVideoPicked(null) }) {
                                            Icon(Icons.Rounded.Close, contentDescription = "Remove video")
                                        }
                                    }
                                }
                            }

                            OutlinedTextField(
                                value = captureText,
                                onValueChange = onTextChange,
                                placeholder = {
                                    Text(
                                        text = "Write notes, quotes, or paste a link…",
                                        fontFamily = activeFontFamily,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                },
                                textStyle = MaterialTheme.typography.bodyLarge.copy(
                                    fontFamily = activeFontFamily,
                                    color = MaterialTheme.colorScheme.onSurface
                                ),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedTextColor = MaterialTheme.colorScheme.onSurface,
                                    unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
                                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                                    cursorColor = MaterialTheme.colorScheme.primary
                                ),
                                minLines = 3,
                                maxLines = 7,
                                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                                shape = RoundedCornerShape(18.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .bringIntoViewRequester(inputBringIntoView)
                                    .onFocusChanged { focus ->
                                        if (focus.isFocused) {
                                            coroutineScope.launch {
                                                delay(120L)
                                                runCatching { inputBringIntoView.bringIntoView() }
                                            }
                                        }
                                    }
                                    .testTag("add_memory_text_input")
                            )

                            if (showYouTubeField) {
                                OutlinedTextField(
                                    value = youtubeInput,
                                    onValueChange = {
                                        youtubeInput = it
                                        onYouTubeUrlChange(it)
                                    },
                                    label = { Text("YouTube Link (optional)") },
                                    placeholder = { Text("https://youtu.be/... or @handle") },
                                    singleLine = true,
                                    trailingIcon = {
                                        IconButton(onClick = {
                                            youtubeInput = ""
                                            onYouTubeUrlChange(null)
                                            showYouTubeField = false
                                        }) {
                                            Icon(Icons.Rounded.Close, contentDescription = "Remove link")
                                        }
                                    },
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }

                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState())
                            ) {
                                if (!showYouTubeField) {
                                    FilterChip(
                                        selected = false,
                                        onClick = { showYouTubeField = true },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.Rounded.PlayCircle,
                                                contentDescription = null,
                                                tint = YtRed,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        },
                                        label = { Text("YouTube Link") }
                                    )
                                }
                                FilterChip(
                                    selected = pendingReminderMillis != null,
                                    onClick = {
                                        onSelectReminderPreset(
                                            if (pendingReminderMillis == null) ReminderPreset.TOMORROW_MORNING else null
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Rounded.NotificationsActive,
                                            contentDescription = null,
                                            modifier = Modifier.size(15.dp)
                                        )
                                    },
                                    label = { Text(if (pendingReminderMillis == null) "Remind Tomorrow" else "Clear Recall") }
                                )
                            }

                            Button(
                                onClick = onSaveMemory,
                                enabled = canSave,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = Color.White
                                ),
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(50.dp)
                                    .testTag("add_tab_save_button")
                            ) {
                                if (isCapturing) {
                                    CircularProgressIndicator(
                                        color = Color.White,
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(20.dp)
                                    )
                                } else {
                                    Icon(Icons.Rounded.BookmarkAdd, contentDescription = null, modifier = Modifier.size(20.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text("Save to Memories", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }

            // 3. BOTTOM: Clean "Go to Mem tab ->" Pill
            OutlinedButton(
                onClick = onGoToMemTab,
                shape = RoundedCornerShape(50),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
                modifier = Modifier.testTag("go_to_mem_tab_btn")
            ) {
                Text(
                    text = "Go to Mem tab",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.width(6.dp))
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }

    activeGoogleLaunch?.let { (query, mode) ->
        GoogleImageSearchSheet(
            initialQuery = query,
            searchEngine = settings.searchEngine,
            searchMode = mode,
            onAttachReferenceToMemory = { searchedQuery, pageUrl ->
                val noteAppend = buildString {
                    if (captureText.isNotBlank()) {
                        append(captureText.trim())
                        append("\n\n")
                    }
                    append("Google reference: $searchedQuery")
                    if (!pageUrl.isNullOrBlank()) {
                        append("\n$pageUrl")
                    }
                }
                onTextChange(noteAppend)
                isComposerExpanded = true
            },
            onSaveImageToMemory = { imageUrl, searchedQuery ->
                onSaveImageMemory(imageUrl, searchedQuery)
            },
            onDismiss = { activeGoogleLaunch = null }
        )
    }
}

@Composable
private fun rememberIntStateOfCompat(sizeKey: Int) = remember(sizeKey) { mutableIntStateOf(0) }

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CreateSpaceDialog(
    onCreate: (name: String, description: String, accent: SpaceAccent, category: SpaceCategory, collaboratorUid: String?) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var collaboratorUid by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf(SpaceCategory.PERSONAL) }
    var selectedAccent by remember { mutableStateOf(SpaceAccent.FOREST) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New Album / Space", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.verticalScroll(rememberScrollState())
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Album name") },
                    placeholder = { Text("e.g. Family Recipes, Trip Photos") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("create_space_name_input")
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Description (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    text = "Category",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SpaceCategory.entries.forEach { cat ->
                        FilterChip(
                            selected = selectedCategory == cat,
                            onClick = { selectedCategory = cat },
                            label = { Text(cat.displayName) }
                        )
                    }
                }
                Text(
                    text = "Accent",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SpaceAccent.entries.forEach { accent ->
                        FilterChip(
                            selected = selectedAccent == accent,
                            onClick = { selectedAccent = accent },
                            label = { Text(accent.displayName) }
                        )
                    }
                }
                OutlinedTextField(
                    value = collaboratorUid,
                    onValueChange = { collaboratorUid = it },
                    label = { Text("Collaborator User ID (optional)") },
                    placeholder = { Text("Paste friend's User ID from Account") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onCreate(
                        name.trim(),
                        description.trim(),
                        selectedAccent,
                        selectedCategory,
                        collaboratorUid.trim().ifBlank { null }
                    )
                },
                enabled = name.trim().isNotEmpty(),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary, contentColor = Color.White),
                modifier = Modifier.testTag("create_space_confirm_btn")
            ) {
                Text("Create")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
