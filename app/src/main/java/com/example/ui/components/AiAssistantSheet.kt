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
import com.example.model.AssistantMessage
import com.example.model.SearchEngineOption
import com.example.ui.AssistantUiState
import com.example.ui.theme.YtBlue
import com.example.ui.theme.YtRed
import com.example.util.WebSearchUtils

/**
 * Full-Screen Gemini AI Overlay rendered directly in the main Activity window
 * so imePadding() and the pinned bottom prompt input bar always remain visible
 * and adjust smoothly above the soft keyboard.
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

    val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val solidBg = if (isDark) Color(0xFF0A0D12) else Color(0xFFF8FAFC)

    Surface(
        color = solidBg,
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
        Box(
            contentAlignment = Alignment.TopCenter,
            modifier = Modifier.fillMaxSize()
        ) {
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

@OptIn(ExperimentalLayoutApi::class)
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
        if (uri != null) {
            attachedImageUri = uri.toString()
        }
    }

    LaunchedEffect(messages.size, assistantState) {
        val total = messages.size + if (assistantState !is AssistantUiState.Idle) 1 else 0
        if (total > 0) {
            listState.animateScrollToItem(total - 1)
        }
    }

    val sendAction = {
        if ((promptInput.isNotBlank() || !attachedImageUri.isNullOrBlank()) && !isBusy) {
            val q = promptInput
            val img = attachedImageUri
            promptInput = ""
            attachedImageUri = null
            onAsk(q, img)
        }
    }

    val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val solidBg = if (isDark) Color(0xFF0A0D12) else Color(0xFFF8FAFC)

    Scaffold(
        containerColor = solidBg,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(solidBg)
                    .statusBarsPadding()
                    .padding(top = 8.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        if (onDismiss != null) {
                            IconButton(
                                onClick = onDismiss,
                                modifier = Modifier.testTag("assistant_back_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                    contentDescription = "Back"
                                )
                            }
                        }

                        Surface(
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                            shape = CircleShape,
                            modifier = Modifier.size(34.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                GeminiSparkleBotIcon(size = 19.dp)
                            }
                        }

                        Column {
                            Text(
                                text = "Magin AI",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "$activeModelLabel • Vault recall",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    IconButton(onClick = onResetChat) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "New conversation"
                        )
                    }
                }
                HorizontalDivider()
            }
        },
        bottomBar = {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                tonalElevation = 3.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .imePadding()
                    .testTag("assistant_bottom_input_bar")
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    HorizontalDivider()

                    if (!attachedImageUri.isNullOrBlank()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 8.dp)
                        ) {
                            AsyncImage(
                                model = ImageRequest.Builder(context).data(attachedImageUri).build(),
                                contentDescription = "Attached image preview",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(10.dp))
                            )
                            Text(
                                text = "Photo ready for Gemini Vision",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = { attachedImageUri = null },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Remove attached photo",
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                    ) {
                        IconButton(
                            onClick = {
                                imagePickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            enabled = !isBusy,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("assistant_attach_image_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AddPhotoAlternate,
                                contentDescription = "Attach photo for Gemini Vision",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }

                        OutlinedTextField(
                            value = promptInput,
                            onValueChange = { promptInput = it },
                            placeholder = { Text("Ask Gemini AI anything or analyze a photo…") },
                            maxLines = 4,
                            enabled = !isBusy,
                            textStyle = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = MaterialTheme.colorScheme.onSurface,
                                unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
                                focusedContainerColor = MaterialTheme.colorScheme.surface,
                                unfocusedContainerColor = MaterialTheme.colorScheme.surface
                            ),
                            keyboardOptions = KeyboardOptions(
                                capitalization = KeyboardCapitalization.Sentences,
                                imeAction = ImeAction.Send
                            ),
                            keyboardActions = KeyboardActions(onSend = { sendAction() }),
                            shape = RoundedCornerShape(24.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("assistant_prompt_input")
                        )

                        IconButton(
                            onClick = sendAction,
                            enabled = (promptInput.isNotBlank() || !attachedImageUri.isNullOrBlank()) && !isBusy,
                            colors = IconButtonDefaults.filledIconButtonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = Color.White,
                                disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                                disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant
                            ),
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("assistant_send_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Send,
                                contentDescription = "Send prompt"
                            )
                        }
                    }
                }
            }
        },
        modifier = modifier
    ) { innerPadding ->
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            if (messages.isEmpty() && assistantState is AssistantUiState.Idle) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(
                            text = "Ask anything with real Gemini 3.8 Flash — summarize your saved photos & notes, answer questions, brainstorm ideas, or attach a photo to analyze.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        val quickPrompts = listOf(
                            "What do I have to eat today?",
                            "Summarize my recent saved memories",
                            "What reminders do I have coming up?",
                            "Help me brainstorm a creative story concept"
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            quickPrompts.forEach { sample ->
                                AssistChip(
                                    onClick = { onAsk(sample, null) },
                                    label = { Text(sample) }
                                )
                            }
                        }
                    }
                }
            }

            items(messages, key = { it.id }) { msg ->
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
                        msg.autoSavedMemoryId?.let { memId ->
                            onUndoAutoSavedMemory(memId, msg.id)
                        }
                    },
                    onSaveIdea = { onSaveIdeaAsMemory(msg.text) }
                )
            }

            when (assistantState) {
                is AssistantUiState.Loading -> {
                    item {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(8.dp)
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            Text(
                                text = "Magin AI is thinking…",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                is AssistantUiState.Streaming -> {
                    item {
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
                }
                is AssistantUiState.Error -> {
                    item {
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = assistantState.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                                OutlinedButton(onClick = onClearError) {
                                    Text("Dismiss")
                                }
                            }
                        }
                    }
                }
                AssistantUiState.Idle -> Unit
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
    Row(
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start,
        modifier = Modifier.fillMaxWidth()
    ) {
        Surface(
            color = if (isUser) {
                YtBlue.copy(alpha = 0.22f)
            } else {
                MaterialTheme.colorScheme.surfaceContainerLow
            },
            shape = RoundedCornerShape(
                topStart = 16.dp,
                topEnd = 16.dp,
                bottomStart = if (isUser) 16.dp else 4.dp,
                bottomEnd = if (isUser) 4.dp else 16.dp
            ),
            border = BorderStroke(
                1.dp,
                if (isUser) YtBlue.copy(alpha = 0.4f) else MaterialTheme.colorScheme.outlineVariant
            ),
            modifier = Modifier.fillMaxWidth(0.92f)
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (!isUser && autoSavedMemoryId != null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.AutoAwesome,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Text(
                                        text = "AI · Automatic",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                            if (!autoSavedReminderLabel.isNullOrBlank()) {
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = MaterialTheme.colorScheme.surfaceVariant
                                ) {
                                    Text(
                                        text = autoSavedReminderLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }

                        if (autoSaveUndone) {
                            Text(
                                text = "Undone",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            OutlinedButton(
                                onClick = onUndoAutoSaved,
                                shape = RoundedCornerShape(50),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                modifier = Modifier.testTag("assistant_undo_autosave_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.Undo,
                                    contentDescription = "Undo automatic AI memory",
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text("Undo", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }

                Text(
                    text = text,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )

                if (!isUser && imageThumbnails.isNotEmpty()) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .testTag("assistant_image_gallery")
                    ) {
                        imageThumbnails.forEach { imageUrl ->
                            val req = remember(imageUrl, context) {
                                ImageRequest.Builder(context).data(imageUrl).build()
                            }
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier
                                    .size(width = 136.dp, height = 96.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { onSaveImage(imageUrl) }
                            ) {
                                AsyncImage(
                                    model = req,
                                    contentDescription = "Tap to save image to Memories",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }
                    }
                    Text(
                        text = "Tap any image above to save it to Memories",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                if (!isUser && (!suggestedQuery.isNullOrBlank() || (autoSavedMemoryId == null && text.isNotBlank()))) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (autoSavedMemoryId == null && text.isNotBlank()) {
                            OutlinedButton(
                                onClick = onSaveIdea,
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.BookmarkAdd,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text("Save Idea", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                        if (!suggestedQuery.isNullOrBlank()) {
                            OutlinedButton(
                                onClick = { onGoogleImages(suggestedQuery) },
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ImageSearch,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text("Google Images", style = MaterialTheme.typography.labelSmall)
                            }
                            OutlinedButton(
                                onClick = { onFactCheck(suggestedQuery) },
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.FactCheck,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text("Fact Check", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
            }
        }
    }
}
