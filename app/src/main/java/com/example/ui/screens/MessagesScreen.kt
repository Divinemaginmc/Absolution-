package com.example.ui.screens

import com.example.ui.components.nexusCutShape
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Done
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Tag
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.chat.ChatKind
import com.example.chat.ChatMessage
import com.example.chat.ChatProtocol
import com.example.chat.Conversation
import com.example.chat.MessageStatus
import com.example.chat.MqttConnectionState
import com.example.chat.PeerPresence
import com.example.ui.theme.IchigoCyan
import com.example.ui.theme.IchigoViolet
import com.example.ui.theme.NeonMagenta
import kotlinx.coroutines.flow.Flow
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * Messages tab: inbox ⇄ thread. The open conversation id is hoisted so deep links
 * (absolution://chat?user=...) and the profile sheet can jump straight into a DM.
 */
@Composable
fun MessagesScreen(
    myChatId: String,
    connectionState: MqttConnectionState,
    conversations: List<Conversation>,
    typing: Map<String, String>,
    presence: Map<String, PeerPresence>,
    openConversationId: String?,
    onOpenConversation: (String?) -> Unit,
    messagesFor: (String) -> Flow<List<ChatMessage>>,
    onSend: (conversationId: String, text: String) -> Unit,
    onTyping: (conversationId: String, typing: Boolean) -> Unit,
    onThreadMounted: (String) -> Unit,
    onThreadUnmounted: (String) -> Unit,
    onStartDm: (String) -> String,
    onJoinRoom: (String) -> String,
    onDeleteConversation: (String) -> Unit,
    onRetryConnection: () -> Unit,
    onBackToHome: () -> Unit,
    onShowToast: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var showNewChat by rememberSaveable { mutableStateOf(false) }

    AnimatedContent(
        targetState = openConversationId,
        transitionSpec = {
            if (targetState != null) {
                (slideInHorizontally(tween(260)) { it / 3 } + fadeIn(tween(200))) togetherWith fadeOut(tween(120))
            } else {
                fadeIn(tween(200)) togetherWith (slideOutHorizontally(tween(220)) { it / 3 } + fadeOut(tween(160)))
            }
        },
        label = "messages_inbox_thread",
        modifier = modifier.fillMaxSize()
    ) { conversationId ->
        if (conversationId == null) {
            ChatInbox(
                myChatId = myChatId,
                connectionState = connectionState,
                conversations = conversations,
                typing = typing,
                onOpen = { onOpenConversation(it) },
                onNewChat = { showNewChat = true },
                onDelete = onDeleteConversation,
                onRetry = onRetryConnection,
                onBack = onBackToHome,
                onShowToast = onShowToast
            )
        } else {
            BackHandler { onOpenConversation(null) }
            ChatThread(
                conversationId = conversationId,
                conversation = conversations.firstOrNull { it.id == conversationId },
                myChatId = myChatId,
                connectionState = connectionState,
                typingName = typing[conversationId],
                presence = conversations.firstOrNull { it.id == conversationId }
                    ?.takeIf { it.kind == ChatKind.DM }
                    ?.let { presence[it.targetId] },
                messagesFor = messagesFor,
                onSend = onSend,
                onTyping = onTyping,
                onMounted = onThreadMounted,
                onUnmounted = onThreadUnmounted,
                onRetry = onRetryConnection,
                onBack = { onOpenConversation(null) }
            )
        }
    }

    if (showNewChat) {
        NewChatDialog(
            myChatId = myChatId,
            onDismiss = { showNewChat = false },
            onStartDm = { id ->
                showNewChat = false
                onOpenConversation(onStartDm(id))
            },
            onJoinRoom = { room ->
                showNewChat = false
                onOpenConversation(onJoinRoom(room))
            }
        )
    }
}

// ============================================================================ inbox

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ChatInbox(
    myChatId: String,
    connectionState: MqttConnectionState,
    conversations: List<Conversation>,
    typing: Map<String, String>,
    onOpen: (String) -> Unit,
    onNewChat: () -> Unit,
    onDelete: (String) -> Unit,
    onRetry: () -> Unit,
    onBack: () -> Unit,
    onShowToast: (String) -> Unit
) {
    val clipboard = LocalClipboardManager.current
    var pendingDelete by remember { mutableStateOf<Conversation?>(null) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .testTag("messages_inbox")
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(start = 6.dp, end = 14.dp, top = 8.dp, bottom = 4.dp)
            ) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("messages_back_home_btn")) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back to Plus tab")
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Messages",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .clickable(enabled = myChatId.isNotBlank()) {
                                clipboard.setText(AnnotatedString(myChatId))
                                onShowToast("Chat ID copied: $myChatId")
                            }
                            .padding(vertical = 2.dp)
                            .testTag("messages_my_id")
                    ) {
                        Text(
                            text = "Your ID: ${myChatId.ifBlank { "…" }}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.width(4.dp))
                        Icon(
                            Icons.Rounded.ContentCopy,
                            contentDescription = "Copy chat ID",
                            modifier = Modifier.size(13.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                ConnectionPill(state = connectionState, onRetry = onRetry)
            }

            if (conversations.isEmpty()) {
                EmptyInbox(onNewChat = onNewChat, modifier = Modifier.weight(1f))
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(start = 10.dp, end = 10.dp, top = 6.dp, bottom = 110.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("messages_conversation_list")
                ) {
                    items(conversations, key = { it.id }) { conversation ->
                        ConversationRow(
                            conversation = conversation,
                            typingName = typing[conversation.id],
                            modifier = Modifier
                                .animateItem()
                                .clip(nexusCutShape(11.dp))
                                .combinedClickable(
                                    onClick = { onOpen(conversation.id) },
                                    onLongClick = { pendingDelete = conversation }
                                )
                                .testTag("conversation_row_${conversation.id}")
                        )
                    }
                }
            }
        }

        ExtendedFloatingActionButton(
            onClick = onNewChat,
            icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
            text = { Text("New Chat", fontWeight = FontWeight.Bold) },
            containerColor = IchigoCyan,
            contentColor = Color(0xFF002026),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .navigationBarsPadding()
                .padding(end = 18.dp, bottom = 22.dp)
                .testTag("messages_new_chat_btn")
        )
    }

    pendingDelete?.let { conversation ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Delete chat?") },
            text = { Text("Remove “${conversation.title}” and its history from this device?") },
            confirmButton = {
                TextButton(onClick = {
                    onDelete(conversation.id)
                    pendingDelete = null
                }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { pendingDelete = null }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun EmptyInbox(onNewChat: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 36.dp)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(84.dp)
                .clip(CircleShape)
                .background(Brush.linearGradient(listOf(IchigoCyan.copy(alpha = 0.25f), NeonMagenta.copy(alpha = 0.25f))))
        ) {
            Icon(Icons.Rounded.Forum, contentDescription = null, tint = IchigoCyan, modifier = Modifier.size(40.dp))
        }
        Spacer(Modifier.height(16.dp))
        Text("No chats yet", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        Text(
            text = "Share your ID with a friend, or tap New Chat to message a username or join a room like “general”.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center
        )
        Spacer(Modifier.height(18.dp))
        TextButton(onClick = onNewChat) { Text("Start a chat") }
    }
}

@Composable
private fun ConversationRow(
    conversation: Conversation,
    typingName: String?,
    modifier: Modifier = Modifier
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.72f),
        shape = nexusCutShape(11.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            InitialsAvatar(name = conversation.title, isRoom = conversation.kind == ChatKind.ROOM, size = 48)
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = conversation.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = if (conversation.unread > 0) FontWeight.ExtraBold else FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = formatListTime(conversation.lastTimestampMillis),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (conversation.unread > 0) IchigoCyan else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.height(2.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (typingName != null) {
                        Text(
                            text = if (conversation.kind == ChatKind.ROOM) "$typingName is typing…" else "typing…",
                            style = MaterialTheme.typography.bodyMedium,
                            color = IchigoCyan,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            modifier = Modifier.weight(1f)
                        )
                    } else {
                        if (conversation.lastOutgoing && conversation.lastStatus != null) {
                            StatusTick(conversation.lastStatus, onBubble = false)
                            Spacer(Modifier.width(4.dp))
                        }
                        val preview = when {
                            conversation.lastText.isBlank() -> if (conversation.kind == ChatKind.ROOM) "Room joined — say hi!" else "Say hi 👋"
                            conversation.lastOutgoing -> "You: ${conversation.lastText}"
                            conversation.kind == ChatKind.ROOM -> "${conversation.lastSenderName}: ${conversation.lastText}"
                            else -> conversation.lastText
                        }
                        Text(
                            text = preview,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    if (conversation.unread > 0) {
                        Spacer(Modifier.width(8.dp))
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .heightIn(min = 22.dp)
                                .widthIn(min = 22.dp)
                                .clip(CircleShape)
                                .background(IchigoCyan)
                                .padding(horizontal = 6.dp)
                                .testTag("conversation_unread_badge")
                        ) {
                            Text(
                                text = if (conversation.unread > 99) "99+" else conversation.unread.toString(),
                                color = Color(0xFF002026),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                    }
                }
            }
        }
    }
}

// ============================================================================ thread

@Composable
private fun ChatThread(
    conversationId: String,
    conversation: Conversation?,
    myChatId: String,
    connectionState: MqttConnectionState,
    typingName: String?,
    presence: PeerPresence?,
    messagesFor: (String) -> Flow<List<ChatMessage>>,
    onSend: (String, String) -> Unit,
    onTyping: (String, Boolean) -> Unit,
    onMounted: (String) -> Unit,
    onUnmounted: (String) -> Unit,
    onRetry: () -> Unit,
    onBack: () -> Unit
) {
    // Subscribe on mount / unsubscribe on unmount (typing + presence topics).
    val latestMounted by rememberUpdatedState(onMounted)
    val latestUnmounted by rememberUpdatedState(onUnmounted)
    DisposableEffect(conversationId) {
        latestMounted(conversationId)
        onDispose { latestUnmounted(conversationId) }
    }

    val messagesFlow = remember(conversationId) { messagesFor(conversationId) }
    val messages by messagesFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val listState = rememberLazyListState()
    var draft by rememberSaveable(conversationId) { mutableStateOf("") }
    val title = conversation?.title ?: conversationId.substringAfter(':')
    val isRoom = conversation?.kind == ChatKind.ROOM || conversationId.startsWith("room:")
    val rows = remember(messages) { buildThreadRows(messages) }

    // Auto-scroll to the newest message (and to the typing indicator when it appears).
    LaunchedEffect(rows.size, typingName != null) {
        val last = rows.size + (if (typingName != null) 1 else 0) - 1
        if (last >= 0) listState.animateScrollToItem(last)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .imePadding()
            .testTag("chat_thread_$conversationId")
    ) {
        // Header
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.92f),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .statusBarsPadding()
                    .padding(start = 4.dp, end = 12.dp, top = 6.dp, bottom = 6.dp)
            ) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("chat_thread_back_btn")) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back to inbox")
                }
                InitialsAvatar(name = title, isRoom = isRoom, size = 40)
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.testTag("chat_thread_title")
                    )
                    val subtitle = when {
                        typingName != null -> if (isRoom) "$typingName is typing…" else "typing…"
                        isRoom -> "Room · ${conversation?.targetId ?: conversationId.substringAfter(':')}"
                        presence?.online == true -> "online"
                        presence?.lastSeenMillis != null -> "last seen ${formatListTime(presence.lastSeenMillis)}"
                        else -> "@${conversation?.targetId ?: conversationId.substringAfter(':')}"
                    }
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (typingName != null || presence?.online == true) IchigoCyan else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                ConnectionPill(state = connectionState, onRetry = onRetry)
            }
        }

        // Messages
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .testTag("chat_message_list")
        ) {
            if (rows.isEmpty()) {
                item(key = "empty") {
                    Text(
                        text = if (isRoom) "Welcome to #$title. Messages here are public to everyone in the room."
                        else "Say hi to $title 👋\nMessages are stored on this device.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 40.dp, start = 24.dp, end = 24.dp)
                    )
                }
            }
            items(rows, key = { it.key }) { row ->
                when (row) {
                    is ThreadRow.DayHeader -> DayChip(row.label)
                    is ThreadRow.Bubble -> MessageBubble(
                        message = row.message,
                        showSender = isRoom && !row.message.outgoing && row.firstInGroup,
                        firstInGroup = row.firstInGroup
                    )
                }
            }
            if (typingName != null) {
                item(key = "typing_indicator") {
                    TypingBubble(name = typingName)
                }
            }
        }

        // Input bar
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.96f),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                verticalAlignment = Alignment.Bottom,
                modifier = Modifier
                    .navigationBarsPadding()
                    .padding(horizontal = 10.dp, vertical = 8.dp)
            ) {
                OutlinedTextField(
                    value = draft,
                    onValueChange = { value ->
                        draft = value
                        onTyping(conversationId, value.isNotBlank())
                    },
                    placeholder = { Text(if (myChatId.isBlank()) "Setting up your chat ID…" else "Message") },
                    minLines = 1,
                    maxLines = 6,
                    shape = nexusCutShape(14.dp),
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Sentences,
                        imeAction = ImeAction.Default
                    ),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = IchigoCyan,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("chat_input_field")
                )
                Spacer(Modifier.width(8.dp))
                val canSend = draft.isNotBlank() && myChatId.isNotBlank()
                FilledIconButton(
                    onClick = {
                        val text = draft.trim()
                        if (text.isNotEmpty()) {
                            onSend(conversationId, text)
                            draft = ""
                        }
                    },
                    enabled = canSend,
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = IchigoCyan,
                        contentColor = Color(0xFF002026)
                    ),
                    modifier = Modifier
                        .padding(bottom = 4.dp)
                        .size(48.dp)
                        .testTag("chat_send_btn")
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Send")
                }
            }
        }
    }
}

private sealed class ThreadRow(val key: String) {
    class DayHeader(val label: String) : ThreadRow("day_$label")
    class Bubble(val message: ChatMessage, val firstInGroup: Boolean) : ThreadRow(message.id)
}

private fun buildThreadRows(messages: List<ChatMessage>): List<ThreadRow> {
    val rows = ArrayList<ThreadRow>(messages.size + 4)
    var lastDay = ""
    var previous: ChatMessage? = null
    messages.forEach { m ->
        val day = formatDay(m.timestampMillis)
        var newDay = false
        if (day != lastDay) {
            rows += ThreadRow.DayHeader(day)
            lastDay = day
            newDay = true
        }
        val first = newDay || previous == null || previous!!.senderId != m.senderId ||
            m.timestampMillis - previous!!.timestampMillis > 5 * 60_000L
        rows += ThreadRow.Bubble(m, first)
        previous = m
    }
    return rows
}

@Composable
private fun DayChip(label: String) {
    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.8f),
            shape = RoundedCornerShape(50),
            modifier = Modifier.padding(vertical = 8.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
            )
        }
    }
}

@Composable
private fun MessageBubble(message: ChatMessage, showSender: Boolean, firstInGroup: Boolean) {
    val outgoing = message.outgoing
    val shape = if (outgoing) {
        RoundedCornerShape(topStart = 18.dp, topEnd = if (firstInGroup) 4.dp else 18.dp, bottomStart = 18.dp, bottomEnd = 18.dp)
    } else {
        RoundedCornerShape(topStart = if (firstInGroup) 4.dp else 18.dp, topEnd = 18.dp, bottomStart = 18.dp, bottomEnd = 18.dp)
    }
    Row(
        horizontalArrangement = if (outgoing) Arrangement.End else Arrangement.Start,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = if (firstInGroup) 6.dp else 0.dp)
    ) {
        Box(
            modifier = Modifier
                .widthIn(max = 300.dp)
                .clip(shape)
                .then(
                    if (outgoing) {
                        Modifier.background(
                            Brush.linearGradient(listOf(IchigoCyan.copy(alpha = 0.92f), IchigoViolet.copy(alpha = 0.85f)))
                        )
                    } else {
                        Modifier
                            .background(MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.92f))
                            .border(BorderStroke(0.6.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)), shape)
                    }
                )
                .padding(start = 12.dp, end = 10.dp, top = 7.dp, bottom = 6.dp)
                .testTag(if (outgoing) "chat_bubble_outgoing" else "chat_bubble_incoming")
        ) {
            Column {
                if (showSender) {
                    Text(
                        text = message.senderName,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = colorForName(message.senderName)
                    )
                }
                val textColor = if (outgoing) Color(0xFF04121A) else MaterialTheme.colorScheme.onSurface
                Text(text = message.text, style = MaterialTheme.typography.bodyLarge, color = textColor)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.align(Alignment.End)
                ) {
                    Text(
                        text = formatTime(message.timestampMillis),
                        fontSize = 10.sp,
                        color = textColor.copy(alpha = 0.65f)
                    )
                    if (outgoing) {
                        Spacer(Modifier.width(3.dp))
                        StatusTick(message.status, onBubble = true)
                    }
                }
            }
        }
    }
}

@Composable
private fun StatusTick(status: MessageStatus, onBubble: Boolean) {
    val (icon, label) = when (status) {
        MessageStatus.SENDING -> Icons.Rounded.Schedule to "Sending"
        MessageStatus.SENT -> Icons.Rounded.Done to "Sent"
        MessageStatus.DELIVERED -> Icons.Rounded.DoneAll to "Delivered"
    }
    val tint = when {
        onBubble && status == MessageStatus.DELIVERED -> Color(0xFF1A0B3D)
        onBubble -> Color(0xFF04121A).copy(alpha = 0.6f)
        status == MessageStatus.DELIVERED -> IchigoCyan
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Icon(
        imageVector = icon,
        contentDescription = label,
        tint = tint,
        modifier = Modifier
            .size(15.dp)
            .testTag("status_${status.wire}")
    )
}

@Composable
private fun TypingBubble(name: String) {
    val transition = rememberInfiniteTransition(label = "typing_dots")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 3f,
        animationSpec = infiniteRepeatable(tween(1100, easing = LinearEasing), RepeatMode.Restart),
        label = "typing_phase"
    )
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .padding(top = 6.dp)
            .clip(nexusCutShape(11.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.92f))
            .padding(horizontal = 12.dp, vertical = 9.dp)
            .testTag("chat_typing_indicator")
    ) {
        repeat(3) { i ->
            val active = phase.toInt() == i
            Box(
                modifier = Modifier
                    .padding(end = 3.dp)
                    .size(7.dp)
                    .alpha(if (active) 1f else 0.35f)
                    .clip(CircleShape)
                    .background(IchigoCyan)
            )
        }
        Spacer(Modifier.width(6.dp))
        Text(
            text = "$name is typing…",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

// ============================================================================ shared bits

@Composable
fun ConnectionPill(state: MqttConnectionState, onRetry: () -> Unit, modifier: Modifier = Modifier) {
    val (label, color) = when (state) {
        MqttConnectionState.CONNECTED -> "Connected" to Color(0xFF22C55E)
        MqttConnectionState.CONNECTING -> "Connecting..." to Color(0xFFF59E0B)
        MqttConnectionState.OFFLINE -> "Offline" to Color(0xFFEF4444)
    }
    val pulse = rememberInfiniteTransition(label = "conn_pulse")
    val dotAlpha by pulse.animateFloat(
        initialValue = 1f,
        targetValue = if (state == MqttConnectionState.CONNECTING) 0.25f else 1f,
        animationSpec = infiniteRepeatable(tween(650), RepeatMode.Reverse),
        label = "conn_dot_alpha"
    )
    Surface(
        shape = RoundedCornerShape(50),
        color = color.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.55f)),
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .clickable(enabled = state == MqttConnectionState.OFFLINE, onClick = onRetry)
            .testTag("chat_connection_pill")
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .alpha(dotAlpha)
                    .clip(CircleShape)
                    .background(color)
            )
            Spacer(Modifier.width(6.dp))
            Text(label, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = color)
        }
    }
}

@Composable
private fun InitialsAvatar(name: String, isRoom: Boolean, size: Int) {
    val base = colorForName(name)
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(size.dp)
            .clip(CircleShape)
            .background(Brush.linearGradient(listOf(base, base.copy(alpha = 0.55f))))
    ) {
        if (isRoom) {
            Icon(Icons.Rounded.Tag, contentDescription = null, tint = Color.White, modifier = Modifier.size((size * 0.5f).dp))
        } else {
            Text(
                text = initialsOf(name),
                color = Color.White,
                fontWeight = FontWeight.ExtraBold,
                fontSize = (size * 0.36f).sp
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NewChatDialog(
    myChatId: String,
    onDismiss: () -> Unit,
    onStartDm: (String) -> Unit,
    onJoinRoom: (String) -> Unit
) {
    var roomMode by rememberSaveable { mutableStateOf(false) }
    var input by rememberSaveable { mutableStateOf("") }
    val normalized = ChatProtocol.normalizeId(input)
    val isSelf = !roomMode && normalized.isNotBlank() && normalized == ChatProtocol.normalizeId(myChatId)
    val valid = normalized.length >= 2 && !isSelf

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.ChatBubbleOutline, contentDescription = null, tint = IchigoCyan) },
        title = { Text("New Chat") },
        text = {
            Column {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    SegmentedButton(
                        selected = !roomMode,
                        onClick = { roomMode = false },
                        shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                        modifier = Modifier.testTag("new_chat_mode_dm")
                    ) { Text("Direct") }
                    SegmentedButton(
                        selected = roomMode,
                        onClick = { roomMode = true },
                        shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                        modifier = Modifier.testTag("new_chat_mode_room")
                    ) { Text("Room") }
                }
                Spacer(Modifier.height(14.dp))
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it.take(40) },
                    singleLine = true,
                    label = { Text(if (roomMode) "Room ID (e.g. general)" else "Username / chat ID") },
                    prefix = { Text(if (roomMode) "#" else "@") },
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.None,
                        imeAction = ImeAction.Go
                    ),
                    keyboardActions = androidx.compose.foundation.text.KeyboardActions(onGo = {
                        if (valid) if (roomMode) onJoinRoom(normalized) else onStartDm(normalized)
                    }),
                    isError = isSelf,
                    supportingText = {
                        Text(
                            when {
                                isSelf -> "That's your own ID."
                                roomMode -> "Anyone with the same room ID joins the same room."
                                else -> "Ask your friend for their ID (Profile → Chat ID). Yours: $myChatId"
                            }
                        )
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("new_chat_input")
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = valid,
                onClick = { if (roomMode) onJoinRoom(normalized) else onStartDm(normalized) },
                modifier = Modifier.testTag("new_chat_start_btn")
            ) { Text(if (roomMode) "Join room" else "Start chat") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

// ============================================================================ formatting

private val avatarPalette = listOf(
    Color(0xFF00B8D4), Color(0xFFA855F7), Color(0xFFFF3DCB), Color(0xFFF59E0B),
    Color(0xFF22C55E), Color(0xFF3B82F6), Color(0xFFEF4444), Color(0xFF14B8A6)
)

private fun colorForName(name: String): Color =
    avatarPalette[(name.lowercase(Locale.ROOT).hashCode() and Int.MAX_VALUE) % avatarPalette.size]

internal fun initialsOf(name: String): String {
    val parts = name.trim().removePrefix("@").removePrefix("#")
        .split(Regex("[\\s_.-]+")).filter { it.isNotBlank() }
    return when {
        parts.isEmpty() -> "?"
        parts.size == 1 -> parts[0].take(2).uppercase(Locale.ROOT)
        else -> (parts[0].take(1) + parts[1].take(1)).uppercase(Locale.ROOT)
    }
}

private fun formatTime(millis: Long): String =
    SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(millis))

private fun formatDay(millis: Long): String {
    val now = Calendar.getInstance()
    val then = Calendar.getInstance().apply { timeInMillis = millis }
    val sameYear = now.get(Calendar.YEAR) == then.get(Calendar.YEAR)
    val dayDiff = now.get(Calendar.DAY_OF_YEAR) - then.get(Calendar.DAY_OF_YEAR)
    return when {
        sameYear && dayDiff == 0 -> "Today"
        sameYear && dayDiff == 1 -> "Yesterday"
        sameYear -> SimpleDateFormat("EEE, d MMM", Locale.getDefault()).format(Date(millis))
        else -> SimpleDateFormat("d MMM yyyy", Locale.getDefault()).format(Date(millis))
    }
}

private fun formatListTime(millis: Long): String {
    val now = Calendar.getInstance()
    val then = Calendar.getInstance().apply { timeInMillis = millis }
    val sameYear = now.get(Calendar.YEAR) == then.get(Calendar.YEAR)
    val dayDiff = now.get(Calendar.DAY_OF_YEAR) - then.get(Calendar.DAY_OF_YEAR)
    return when {
        sameYear && dayDiff == 0 -> formatTime(millis)
        sameYear && dayDiff == 1 -> "Yesterday"
        sameYear && dayDiff in 2..6 -> SimpleDateFormat("EEE", Locale.getDefault()).format(Date(millis))
        else -> SimpleDateFormat("dd/MM/yy", Locale.getDefault()).format(Date(millis))
    }
}
