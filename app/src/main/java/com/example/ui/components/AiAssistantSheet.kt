package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.FactCheck
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ImageSearch
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AssistChip
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import coil.compose.AsyncImage
import coil.request.ImageRequest
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.Summarize
import androidx.compose.ui.graphics.vector.ImageVector
import com.example.R
import com.example.model.AssistantMessage
import com.example.model.SearchEngineOption
import com.example.ui.AssistantUiState
import com.example.ui.theme.YtBlue
import com.example.ui.theme.YtRed
import com.example.util.WebSearchUtils

/**
 * Full-screen Magin AI panel in the neon-anime style of the reference mockups: near-black canvas
 * with drifting ink glows, an art hero, glass cards and a floating capsule composer.
 * Rendered directly in the main Activity window so imePadding() keeps the composer above the
 * keyboard.
 */
@Composable
fun AiAssistantSheet(
    messages: List<AssistantMessage>,
    assistantState: AssistantUiState,
    searchEngine: SearchEngineOption,
    activeModelLabel: String = "Auto Model • Vault recall",
    onAsk: (question: String, attachedImageUri: String?) -> Unit,
    onResetChat: () -> Unit,
    onClearError: () -> Unit,
    onSaveImageToMemory: (imageUrl: String, query: String) -> Unit = { _, _ -> },
    onUndoAutoSavedMemory: (memoryId: String, messageId: String) -> Unit = { _, _ -> },
    onSaveIdeaAsMemory: (String) -> Unit = {},
    onDismiss: () -> Unit
) {
    BackHandler(onBack = onDismiss)
    SystemBarIconsEffect(darkIcons = false)

    NeonAnimeTheme {
        Box(
            contentAlignment = Alignment.TopCenter,
            modifier = Modifier
                .fillMaxSize()
                .zIndex(99f)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                )
                .testTag("ai_assistant_fullscreen")
        ) {
            InkRevealBox(key = "ai_panel", origin = androidx.compose.ui.geometry.Offset(0.5f, 0.15f), modifier = Modifier.fillMaxSize()) {
                NeonAnimeBackdrop {
                    Box(contentAlignment = Alignment.TopCenter, modifier = Modifier.fillMaxSize()) {
                        AiAssistantContent(
                            messages = messages,
                            assistantState = assistantState,
                            searchEngine = searchEngine,
                            activeModelLabel = activeModelLabel,
                            onAsk = onAsk,
                            onResetChat = onResetChat,
                            onClearError = onClearError,
                            onSaveImageToMemory = onSaveImageToMemory,
                            onUndoAutoSavedMemory = onUndoAutoSavedMemory,
                            onSaveIdeaAsMemory = onSaveIdeaAsMemory,
                            onDismiss = onDismiss,
                            modifier = Modifier
                                .widthIn(max = 760.dp)
                                .fillMaxSize()
                        )
                    }
                }
            }
        }
    }
}

private data class QuickPrompt(val text: String, val icon: ImageVector, val color: Color)

@Composable
fun AiAssistantContent(
    messages: List<AssistantMessage>,
    assistantState: AssistantUiState,
    searchEngine: SearchEngineOption,
    activeModelLabel: String = "Auto Model • Vault recall",
    onAsk: (question: String, attachedImageUri: String?) -> Unit,
    onResetChat: () -> Unit,
    onClearError: () -> Unit,
    onSaveImageToMemory: (imageUrl: String, query: String) -> Unit = { _, _ -> },
    onUndoAutoSavedMemory: (memoryId: String, messageId: String) -> Unit = { _, _ -> },
    onSaveIdeaAsMemory: (String) -> Unit = {},
    onDismiss: (() -> Unit)?,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var promptInput by remember { mutableStateOf("") }
    var attachedImageUri by remember { mutableStateOf<String?>(null) }
    var activeGoogleImageQuery by remember { mutableStateOf<String?>(null) }
    val listState = rememberLazyListState()
    val isBusy = assistantState is AssistantUiState.Loading || assistantState is AssistantUiState.Streaming

    val imagePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) attachedImageUri = uri.toString()
    }

    val showHero = messages.isEmpty() && assistantState is AssistantUiState.Idle
    var showMemoryCore by remember { mutableStateOf(false) }
    var showCoreSettings by remember { mutableStateOf(false) }
    var openedMaginImage by remember { mutableStateOf<String?>(null) }
    val lastCore by com.example.ai.magin.MaginX.lastCore.collectAsState()
    val isOnline by com.example.ai.magin.MaginConnectivity.online.collectAsState()
    MaginAutoPreload()

    // MAGIN-X THINKING pulse sound + Minecraft typing ticks while the reply streams in.
    LaunchedEffect(assistantState is AssistantUiState.Loading) {
        if (assistantState is AssistantUiState.Loading) maginSfx(context, com.example.ui.chat.Sfx.AI_PULSE, 0.7f)
    }
    var lastTickLen by remember { mutableStateOf(0) }
    var lastTickAt by remember { mutableStateOf(0L) }
    LaunchedEffect(assistantState) {
        val st = assistantState
        if (st is AssistantUiState.Streaming) {
            val now = System.currentTimeMillis()
            if (st.text.length - lastTickLen >= 12 && now - lastTickAt > 90L) {
                lastTickLen = st.text.length
                lastTickAt = now
                maginSfx(context, com.example.ui.chat.Sfx.TYPE_TICK, 0.35f)
            }
        } else {
            if (lastTickLen > 0 && st is AssistantUiState.Idle) maginSfx(context, com.example.ui.chat.Sfx.XP_ORB, 0.5f)
            lastTickLen = 0
        }
    }
    LaunchedEffect(messages.size, assistantState) {
        val total = (if (showHero) 1 else 0) + messages.size + if (assistantState !is AssistantUiState.Idle) 1 else 0
        if (total > 0) listState.animateScrollToItem(total - 1)
    }

    val canSend = (promptInput.isNotBlank() || !attachedImageUri.isNullOrBlank()) && !isBusy
    val sendAction = {
        if (canSend) {
            val q = promptInput
            val img = attachedImageUri
            promptInput = ""
            attachedImageUri = null
            onAsk(q, img)
        }
    }

    Box(modifier = modifier) {
    Column(modifier = Modifier.fillMaxSize()) {
        // ---------------------------------------------------------------- Header
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            if (onDismiss != null) {
                GlassCircleButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("assistant_back_btn")
                ) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = NeonInk.TextHigh)
                }
            }
            MaginAvatarOrb(size = 44.dp, busy = isBusy)
            Column(modifier = Modifier.weight(1f)) {
                NeonAccentTitle(
                    lead = "MAGIN-",
                    accent = "X",
                    fontSize = 21.sp,
                    accentBrush = Brush.linearGradient(listOf(NeonInk.Magenta, NeonInk.Cyan))
                )
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(if (isBusy) NeonInk.Amber else if (isOnline) Color(0xFF22E5FF) else Color(0xFFFFB347))
                    )
                    Text(
                        text = if (isBusy) "MAGIN-X thinking…" else (lastCore?.tag ?: if (isOnline) "⚡ ONLINE CORE" else "📴 LOCAL CORE") + " · " + activeModelLabel.substringAfter(" • ", activeModelLabel),
                        color = NeonInk.TextLow,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            GlassCircleButton(onClick = { showMemoryCore = true }, modifier = Modifier.testTag("magin_memory_core_btn")) {
                Text("🧠", fontSize = 18.sp)
            }
            GlassCircleButton(onClick = { showCoreSettings = true }, modifier = Modifier.testTag("magin_core_settings_btn")) {
                Text("⚙️", fontSize = 16.sp)
            }
            GlassCircleButton(onClick = onResetChat) {
                Icon(Icons.Rounded.Refresh, contentDescription = "New conversation", tint = NeonInk.Cyan)
            }
        }
        MaginCoreLoadingBar()

        // ---------------------------------------------------------------- Conversation
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            if (showHero) {
                item(key = "hero") {
                    AssistantHero(onAsk = { onAsk(it, null) })
                }
            }

            items(messages, key = { it.id }) { msg ->
                InkRiseIn(key = msg.id) {
                  Column {
                    AssistantBubble(
                        text = msg.text,
                        isUser = msg.isUser,
                        suggestedQuery = msg.suggestedQuery,
                        imageThumbnails = msg.imageThumbnails,
                        autoSavedMemoryId = msg.autoSavedMemoryId,
                        autoSavedReminderLabel = msg.autoSavedReminderLabel,
                        autoSaveUndone = msg.autoSaveUndone,
                        onGoogleImages = { q -> activeGoogleImageQuery = q },
                        onFactCheck = { q -> WebSearchUtils.openFactCheck(context, q, searchEngine) },
                        onSaveImage = { imgUrl ->
                            onSaveImageToMemory(imgUrl, msg.suggestedQuery ?: "AI Assistant Image")
                        },
                        onUndoAutoSaved = {
                            msg.autoSavedMemoryId?.let { memId -> onUndoAutoSavedMemory(memId, msg.id) }
                        },
                        onSaveIdea = { onSaveIdeaAsMemory(msg.text) }
                    )
                    if (!msg.isUser) {
                        MaginReplyExtras(
                            coreTag = msg.coreTag,
                            engineLabel = msg.engineLabel,
                            actionChips = msg.actionChips,
                            imageQuery = msg.maginImageQuery,
                            imageUrl = msg.maginImageUrl,
                            imageLoading = msg.maginImageLoading,
                            onOpenImage = { openedMaginImage = it },
                            modifier = Modifier.padding(top = 6.dp)
                        )
                    }
                  }
                }
            }

            when (assistantState) {
                is AssistantUiState.Loading -> item(key = "loading") {
                    InkRiseIn(key = "loading") {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            MaginAvatarOrb(size = 30.dp, busy = true)
                            com.example.ui.chat.MaginThinkingPulse()
                        }
                    }
                }
                is AssistantUiState.Streaming -> item(key = "streaming") {
                    AssistantBubble(
                        text = assistantState.text,
                        isUser = false,
                        suggestedQuery = null,
                        imageThumbnails = emptyList(),
                        onGoogleImages = {},
                        onFactCheck = {},
                        onSaveImage = {}
                    )
                }
                is AssistantUiState.Error -> item(key = "error") {
                    InkRiseIn(key = assistantState.message) {
                        NeonGlassCard(accent = Color(0xFFFF6B8B), modifier = Modifier.fillMaxWidth()) {
                            Text(text = assistantState.message, color = Color(0xFFFFD9E0), fontSize = 13.sp)
                            Spacer(Modifier.height(10.dp))
                            NeonPillAction(text = "Dismiss", icon = Icons.Rounded.Close, color = Color(0xFFFF6B8B), onClick = onClearError)
                        }
                    }
                }
                AssistantUiState.Idle -> Unit
            }
        }

        // ---------------------------------------------------------------- Composer
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .padding(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 10.dp)
                .testTag("assistant_bottom_input_bar")
        ) {
            if (!attachedImageUri.isNullOrBlank()) {
                NeonGlassCard(corner = 18.dp, contentPadding = 8.dp, accent = NeonInk.Violet, modifier = Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        AsyncImage(
                            model = ImageRequest.Builder(context).data(attachedImageUri).build(),
                            imageLoader = com.example.ui.chat.ChatImages.loader(context),
                            contentDescription = "Attached image preview",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(44.dp)
                                .clip(nexusCutShape(7.dp))
                        )
                        Text(
                            text = if (context.contentResolver.getType(android.net.Uri.parse(attachedImageUri.orEmpty()))?.startsWith("video/") == true)
                                "Video ready — MAGIN-X will watch the key frames" else "Ready for MAGIN-X vision 👁️",
                            color = NeonInk.TextHigh,
                            fontSize = 13.sp,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = { attachedImageUri = null }, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.Rounded.Close, contentDescription = "Remove attached photo", tint = NeonInk.TextLow, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }

            val capsule = nexusCutShape(16.dp)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(capsule)
                    .background(NeonInk.PanelGlass)
                    .border(
                        1.dp,
                        Brush.linearGradient(
                            listOf(NeonInk.Magenta.copy(alpha = 0.55f), NeonInk.Violet.copy(alpha = 0.25f), NeonInk.Cyan.copy(alpha = 0.55f))
                        ),
                        capsule
                    )
                    .padding(horizontal = 6.dp, vertical = 6.dp)
            ) {
                IconButton(
                    onClick = {
                        imagePickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
                    },
                    enabled = !isBusy,
                    modifier = Modifier
                        .size(44.dp)
                        .testTag("assistant_attach_image_btn")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AddPhotoAlternate,
                        contentDescription = "Attach photo for MAGIN-X vision",
                        tint = if (isBusy) NeonInk.TextLow else NeonInk.Cyan
                    )
                }

                TextField(
                    value = promptInput,
                    onValueChange = { promptInput = it },
                    placeholder = { Text("Ask MAGIN-X anything…", color = NeonInk.TextLow, maxLines = 1) },
                    maxLines = 4,
                    enabled = !isBusy,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = NeonInk.TextHigh),
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = Color.Transparent,
                        unfocusedContainerColor = Color.Transparent,
                        disabledContainerColor = Color.Transparent,
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent,
                        disabledIndicatorColor = Color.Transparent,
                        cursorColor = NeonInk.Cyan,
                        focusedTextColor = NeonInk.TextHigh,
                        unfocusedTextColor = NeonInk.TextHigh,
                        disabledTextColor = NeonInk.TextLow
                    ),
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Sentences,
                        imeAction = ImeAction.Send
                    ),
                    keyboardActions = KeyboardActions(onSend = { sendAction() }),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("assistant_prompt_input")
                )

                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(46.dp)
                        .clip(CircleShape)
                        .background(
                            if (canSend) NeonInk.SendBrush
                            else Brush.linearGradient(listOf(NeonInk.PanelHigh, NeonInk.PanelHigh))
                        )
                        .clickable(enabled = canSend, onClick = sendAction)
                        .testTag("assistant_send_button")
                ) {
                    if (isBusy) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = NeonInk.Cyan)
                    } else {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Send,
                            contentDescription = "Send prompt",
                            tint = if (canSend) Color.White else NeonInk.TextLow,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
    MaginDragonHost()
    }

    if (showMemoryCore) MaginMemoryCoreSheet(onDismiss = { showMemoryCore = false })
    if (showCoreSettings) MaginCoreSettingsSheet(onDismiss = { showCoreSettings = false })
    openedMaginImage?.let { url ->
        EdgeToEdgeDialog(onDismissRequest = { openedMaginImage = null }) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.94f))
                    .clickable { openedMaginImage = null }
            ) {
                AsyncImage(
                    model = ImageRequest.Builder(context).data(url).crossfade(true).build(),
                    contentDescription = "MAGIN exclusive image",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize()
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(16.dp)
                ) {
                    com.example.ui.chat.MaginExclusiveBadge()
                    SheetButton("Save to Memories", Color(0xFF22E5FF)) {
                        onSaveImageToMemory(url, "MAGIN exclusive")
                        openedMaginImage = null
                    }
                }
            }
        }
    }

    activeGoogleImageQuery?.let { query ->
        GoogleImageSearchSheet(
            initialQuery = query,
            searchEngine = searchEngine,
            onAttachReferenceToMemory = { _, _ -> },
            onSaveImageToMemory = onSaveImageToMemory,
            onDismiss = { activeGoogleImageQuery = null }
        )
    }
}

/** Empty-state hero: anime art banner with an accent headline, then 2x2 prompt cards. */
@Composable
private fun AssistantHero(onAsk: (String) -> Unit) {
    val prompts = remember {
        listOf(
            QuickPrompt("What do I have to eat today?", Icons.Rounded.Restaurant, NeonInk.Amber),
            QuickPrompt("Summarize my recent saved memories", Icons.Rounded.Summarize, NeonInk.Cyan),
            QuickPrompt("What reminders do I have coming up?", Icons.Rounded.NotificationsActive, NeonInk.Magenta),
            QuickPrompt("Help me brainstorm a creative story concept", Icons.Rounded.Lightbulb, NeonInk.Lime)
        )
    }
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        InkRiseIn(key = "hero_banner") {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(210.dp)
                    .clip(nexusCutShape(16.dp))
                    .border(
                        1.dp,
                        Brush.linearGradient(listOf(NeonInk.Magenta.copy(alpha = 0.6f), Color.Transparent, NeonInk.Cyan.copy(alpha = 0.6f))),
                        nexusCutShape(16.dp)
                    )
            ) {
                Image(
                    painter = painterResource(R.drawable.bg_nexus_pink),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                0f to Color.Transparent,
                                0.45f to NeonInk.Bg.copy(alpha = 0.35f),
                                1f to NeonInk.Bg.copy(alpha = 0.95f)
                            )
                        )
                )
                Column(
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(18.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        NexusDangerTag(text = "Smart routing")
                        NexusChevrons(count = 4)
                    }
                    NexusKicker("Lvl up your vault")
                    NeonAccentTitle(lead = "Your vault, ", accent = "awakened.", fontSize = 30.sp)
                    Text(
                        text = "Quick questions get instant answers; code, analysis, planning, writing and photos go to the Pro AI automatically.",
                        color = NeonInk.TextHigh.copy(alpha = 0.78f),
                        fontSize = 13.sp,
                        lineHeight = 18.sp
                    )
                }
            }
        }

        Text(
            text = "TRY ASKING",
            color = NeonInk.TextLow,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.6.sp,
            modifier = Modifier.padding(start = 4.dp, top = 4.dp)
        )
        prompts.chunked(2).forEachIndexed { row, pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                pair.forEachIndexed { col, prompt ->
                    InkRiseIn(key = prompt.text, delayMillis = 80 + (row * 2 + col) * 60, modifier = Modifier.weight(1f)) {
                        NeonGlassCard(
                            accent = prompt.color,
                            corner = 22.dp,
                            contentPadding = 14.dp,
                            onClick = { onAsk(prompt.text) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(118.dp)
                        ) {
                            NeonIconOrb(icon = prompt.icon, colors = listOf(prompt.color, NeonInk.Violet), size = 36.dp, iconSize = 18.dp)
                            Spacer(Modifier.weight(1f))
                            Text(
                                text = prompt.text,
                                color = NeonInk.TextHigh,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                lineHeight = 17.sp,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Magin avatar: crest inside a slowly turning neon ring (spins faster while thinking). */
@Composable
private fun MaginAvatarOrb(size: androidx.compose.ui.unit.Dp, busy: Boolean) {
    val tr = rememberInfiniteTransition(label = "magin_orb")
    val angle by tr.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(if (busy) 1800 else 7000, easing = LinearEasing)),
        label = "magin_orb_angle"
    )
    Box(contentAlignment = Alignment.Center, modifier = Modifier.size(size)) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { rotationZ = angle }
                .clip(CircleShape)
                .background(Brush.sweepGradient(listOf(NeonInk.Magenta, NeonInk.Violet, NeonInk.Cyan, NeonInk.Lime, NeonInk.Magenta)))
        )
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .padding(2.dp)
                .fillMaxSize()
                .clip(CircleShape)
                .background(NeonInk.Panel)
        ) {
            GeminiSparkleBotIcon(size = size * 0.48f)
        }
    }
}

@Composable
private fun GlassCircleButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(42.dp)
            .clip(CircleShape)
            .background(NeonInk.PanelGlass)
            .border(1.dp, NeonInk.Hairline, CircleShape)
            .clickable(onClick = onClick)
    ) {
        content()
    }
}

@Composable
private fun NeonPillAction(
    text: String,
    icon: ImageVector,
    color: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(color.copy(alpha = 0.12f))
            .border(1.dp, color.copy(alpha = 0.45f), RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = color, modifier = Modifier.size(15.dp))
        Text(text = text, color = NeonInk.TextHigh, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AssistantBubble(
    text: String,
    isUser: Boolean,
    suggestedQuery: String?,
    imageThumbnails: List<String>,
    autoSavedMemoryId: String? = null,
    autoSavedReminderLabel: String? = null,
    autoSaveUndone: Boolean = false,
    onGoogleImages: (String) -> Unit,
    onFactCheck: (String) -> Unit,
    onSaveImage: (String) -> Unit,
    onUndoAutoSaved: () -> Unit = {},
    onSaveIdea: () -> Unit = {}
) {
    val context = LocalContext.current
    if (isUser) {
        Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .widthIn(max = 320.dp)
                    .fillMaxWidth(0.86f)
                    .wrapContentWidthEnd()
            ) {
                Text(
                    text = text,
                    color = Color.White,
                    fontSize = 15.sp,
                    lineHeight = 21.sp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp, bottomStart = 22.dp, bottomEnd = 6.dp))
                        .background(Brush.linearGradient(listOf(NeonInk.Magenta.copy(alpha = 0.92f), NeonInk.Violet.copy(alpha = 0.92f))))
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                )
            }
        }
        return
    }

    Row(
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        MaginAvatarOrb(size = 30.dp, busy = false)
        NeonGlassCard(
            corner = 22.dp,
            contentPadding = 14.dp,
            accent = NeonInk.Cyan,
            modifier = Modifier.weight(1f)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (autoSavedMemoryId != null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(1f)) {
                            NeonChip(text = "✦ AI · Automatic", color = NeonInk.Lime)
                            if (!autoSavedReminderLabel.isNullOrBlank()) {
                                NeonChip(text = autoSavedReminderLabel, color = NeonInk.Amber)
                            }
                        }
                        if (autoSaveUndone) {
                            Text("Undone", color = NeonInk.TextLow, fontSize = 11.sp)
                        } else {
                            NeonPillAction(
                                text = "Undo",
                                icon = Icons.AutoMirrored.Rounded.Undo,
                                color = NeonInk.Magenta,
                                onClick = onUndoAutoSaved,
                                modifier = Modifier.testTag("assistant_undo_autosave_btn")
                            )
                        }
                    }
                }

                Text(
                    text = text,
                    color = NeonInk.TextHigh,
                    fontSize = 15.sp,
                    lineHeight = 22.sp
                )

                if (imageThumbnails.isNotEmpty()) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .testTag("assistant_image_gallery")
                    ) {
                        imageThumbnails.forEach { imageUrl ->
                            val req = remember(imageUrl, context) { ImageRequest.Builder(context).data(imageUrl).build() }
                            AsyncImage(
                                model = req,
                                contentDescription = "Tap to save image to Memories",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(width = 140.dp, height = 100.dp)
                                    .clip(nexusCutShape(10.dp))
                                    .border(1.dp, NeonInk.Hairline, nexusCutShape(10.dp))
                                    .clickable { onSaveImage(imageUrl) }
                            )
                        }
                    }
                    Text("Tap any image to save it to Memories", color = NeonInk.Cyan, fontSize = 11.sp)
                }

                if (!suggestedQuery.isNullOrBlank() || (autoSavedMemoryId == null && text.isNotBlank())) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (autoSavedMemoryId == null && text.isNotBlank()) {
                            NeonPillAction(text = "Save Idea", icon = Icons.Rounded.BookmarkAdd, color = NeonInk.Lime, onClick = onSaveIdea)
                        }
                        if (!suggestedQuery.isNullOrBlank()) {
                            NeonPillAction(text = "Images", icon = Icons.Rounded.ImageSearch, color = NeonInk.Cyan, onClick = { onGoogleImages(suggestedQuery) })
                            NeonPillAction(text = "Fact Check", icon = Icons.AutoMirrored.Rounded.FactCheck, color = NeonInk.Magenta, onClick = { onFactCheck(suggestedQuery) })
                        }
                    }
                }
            }
        }
    }
}

private fun Modifier.wrapContentWidthEnd(): Modifier =
    this.then(Modifier.wrapContentWidth(Alignment.End))
