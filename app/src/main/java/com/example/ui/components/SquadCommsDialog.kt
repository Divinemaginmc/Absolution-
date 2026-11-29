package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Login
import androidx.compose.material.icons.rounded.PersonSearch
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SmartDisplay
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.model.MemoryItem
import com.example.model.OnlineHuman
import com.example.model.SquadConnectionStatus
import com.example.model.SquadMessage
import com.example.model.SquadPinPayload
import com.example.model.SquadReactionType
import com.example.model.YouTubeUtils
import com.example.ui.theme.IchigoCyan
import com.example.ui.theme.ObsidianCanvas
import com.example.ui.theme.ObsidianMemoryAmber
import com.example.ui.theme.ObsidianMutedText
import com.example.ui.theme.ObsidianPrimaryText
import com.example.ui.theme.YtEmerald
import com.example.ui.theme.YtRed
import com.example.util.TimeUtils
import com.example.util.triggerHapticPulse
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class SquadDialogSection {
    ACTIVE_HUMANS,
    ROOM_CHAT
}

private val ChromeSpecularBorder = Brush.linearGradient(
    listOf(
        Color.White.copy(alpha = 0.58f),
        Color(0xFF94A3B8).copy(alpha = 0.25f),
        IchigoCyan.copy(alpha = 0.48f)
    )
)

private val OutgoingChromeBrush = Brush.verticalGradient(
    listOf(
        Color(0xFF14384A),
        Color(0xFF0A1926),
        Color(0xFF07111A)
    )
)

private val IncomingGlassBrush = Brush.verticalGradient(
    listOf(
        Color(0xFF282D38),
        Color(0xFF1A1E26),
        Color(0xFF13161D)
    )
)

@Composable
fun SquadCommsDialog(
    shinobiHandle: String,
    roomCode: String,
    localPeerId: String,
    connectionStatus: SquadConnectionStatus,
    peerCount: Int,
    onlineHumans: List<OnlineHuman>,
    messages: List<SquadMessage>,
    savedMemories: List<MemoryItem>,
    initialSection: SquadDialogSection = SquadDialogSection.ACTIVE_HUMANS,
    onUpdateShinobiHandle: (String) -> Unit,
    onCreateNewRoom: () -> Unit,
    onJoinRoom: (String) -> Unit,
    onStartChatWithHuman: (OnlineHuman) -> Unit,
    onReconnectMqtt: () -> Unit,
    onSendText: (String) -> Unit,
    onDropPin: (MemoryItem) -> Unit,
    onToggleReaction: (String, SquadReactionType) -> Unit,
    onSaveSharedPin: (SquadPinPayload) -> Unit,
    onOpenSharedYouTube: (String) -> Unit,
    onShowToast: (String) -> Unit,
    onOpenCloudFriends: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val listState = rememberLazyListState()

    var activeSection by remember(initialSection) { mutableStateOf(initialSection) }
    var showRoomDeck by remember { mutableStateOf(false) }
    var showPinPicker by remember { mutableStateOf(false) }
    var reactionTargetMessageId by remember { mutableStateOf<String?>(null) }
    var localToast by remember { mutableStateOf<String?>(null) }

    var handleInput by remember(shinobiHandle) { mutableStateOf(shinobiHandle) }
    var joinRoomInput by remember { mutableStateOf("") }
    var messageInput by remember { mutableStateOf("") }

    LaunchedEffect(localToast) {
        if (!localToast.isNullOrBlank()) {
            delay(2300)
            localToast = null
        }
    }

    fun emitToast(msg: String) {
        localToast = msg
        onShowToast(msg)
    }

    val pulseTransition = rememberInfiniteTransition(label = "squad_status_pulse")
    val pulseAlpha by pulseTransition.animateFloat(
        initialValue = 0.45f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(tween(950, easing = LinearEasing), RepeatMode.Reverse),
        label = "squad_status_alpha"
    )

    val statusDotColor = when (connectionStatus) {
        SquadConnectionStatus.CONNECTED_EMQX,
        SquadConnectionStatus.CONNECTED_HIVEMQ -> YtEmerald
        SquadConnectionStatus.CONNECTING -> ObsidianMemoryAmber
        SquadConnectionStatus.OFFLINE -> YtRed
    }

    LaunchedEffect(messages.size, activeSection) {
        if (activeSection == SquadDialogSection.ROOM_CHAT && messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.size - 1)
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        ImmersiveDialogSystemBarsEffect()
        BackHandler {
            when {
                showPinPicker -> showPinPicker = false
                reactionTargetMessageId != null -> reactionTargetMessageId = null
                showRoomDeck -> showRoomDeck = false
                else -> onDismiss()
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color(0xFF0A0D14),
                            ObsidianCanvas,
                            Color(0xFF06080D)
                        )
                    )
                )
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // 3D Liquid Chrome Glass Header
                Surface(
                    color = Color(0xFF11151F).copy(alpha = 0.92f),
                    border = BorderStroke(1.dp, ChromeSpecularBorder),
                    shape = RoundedCornerShape(bottomStart = 20.dp, bottomEnd = 20.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            IconButton(
                                onClick = onDismiss,
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("squad_close_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                    contentDescription = "Back",
                                    tint = ObsidianPrimaryText
                                )
                            }

                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = "SQUAD COMMS",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.ExtraBold,
                                        letterSpacing = 1.sp,
                                        color = ObsidianPrimaryText
                                    )
                                    Surface(
                                        onClick = { showRoomDeck = !showRoomDeck },
                                        shape = RoundedCornerShape(50),
                                        color = IchigoCyan.copy(alpha = 0.14f),
                                        border = BorderStroke(1.dp, IchigoCyan.copy(alpha = 0.55f)),
                                        modifier = Modifier.testTag("squad_room_badge_btn")
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                        ) {
                                            Text(
                                                text = roomCode,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = IchigoCyan
                                            )
                                            Icon(
                                                imageVector = if (showRoomDeck) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                                contentDescription = "Toggle room controls",
                                                tint = IchigoCyan,
                                                modifier = Modifier.size(14.dp)
                                            )
                                        }
                                    }
                                }

                                // Live 3D Liquid Chrome Connection Pill
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .alpha(pulseAlpha)
                                            .clip(CircleShape)
                                            .background(statusDotColor)
                                    )
                                    val statusLine = when (connectionStatus) {
                                        SquadConnectionStatus.CONNECTING -> "Connecting to WSS Relay..."
                                        SquadConnectionStatus.CONNECTED_EMQX -> "LIVE // Connected to EMQX ($roomCode) • $peerCount in room"
                                        SquadConnectionStatus.CONNECTED_HIVEMQ -> "LIVE // Connected to HiveMQ ($roomCode) • $peerCount in room"
                                        SquadConnectionStatus.OFFLINE -> "Offline / Reconnecting..."
                                    }
                                    Text(
                                        text = statusLine,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = statusDotColor,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    if (connectionStatus == SquadConnectionStatus.OFFLINE) {
                                        Surface(
                                            onClick = {
                                                triggerHapticPulse(context, 12L)
                                                onReconnectMqtt()
                                                emitToast("Reconnecting to WSS relay...")
                                            },
                                            shape = RoundedCornerShape(50),
                                            color = YtRed.copy(alpha = 0.22f),
                                            border = BorderStroke(1.dp, YtRed.copy(alpha = 0.65f)),
                                            modifier = Modifier
                                                .heightIn(min = 48.dp)
                                                .testTag("squad_reconnect_btn")
                                        ) {
                                            Box(
                                                contentAlignment = Alignment.Center,
                                                modifier = Modifier.padding(horizontal = 10.dp)
                                            ) {
                                                Text(
                                                    text = "Reconnect",
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.ExtraBold,
                                                    color = ObsidianPrimaryText
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            if (onOpenCloudFriends != null) {
                                IconButton(
                                    onClick = onOpenCloudFriends,
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("squad_cloud_friends_btn")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.PersonSearch,
                                        contentDescription = "Cloud Friends Directory",
                                        tint = ObsidianMutedText
                                    )
                                }
                            }
                        }

                        // Section Switcher: Active Humans vs Room Chat
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 6.dp)
                        ) {
                            val humansSelected = activeSection == SquadDialogSection.ACTIVE_HUMANS
                            Surface(
                                onClick = {
                                    triggerHapticPulse(context, 10L)
                                    activeSection = SquadDialogSection.ACTIVE_HUMANS
                                },
                                shape = RoundedCornerShape(12.dp),
                                color = if (humansSelected) YtEmerald.copy(alpha = 0.18f) else Color(0xFF171C28),
                                border = BorderStroke(
                                    1.dp,
                                    if (humansSelected) YtEmerald.copy(alpha = 0.7f) else Color.White.copy(alpha = 0.16f)
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("squad_tab_active_humans")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(YtEmerald)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = "Active Humans (${onlineHumans.size})",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = if (humansSelected) YtEmerald else ObsidianPrimaryText
                                    )
                                }
                            }

                            val chatSelected = activeSection == SquadDialogSection.ROOM_CHAT
                            Surface(
                                onClick = {
                                    triggerHapticPulse(context, 10L)
                                    activeSection = SquadDialogSection.ROOM_CHAT
                                },
                                shape = RoundedCornerShape(12.dp),
                                color = if (chatSelected) IchigoCyan.copy(alpha = 0.18f) else Color(0xFF171C28),
                                border = BorderStroke(
                                    1.dp,
                                    if (chatSelected) IchigoCyan.copy(alpha = 0.7f) else Color.White.copy(alpha = 0.16f)
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("squad_tab_room_chat")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Group,
                                        contentDescription = null,
                                        tint = if (chatSelected) IchigoCyan else ObsidianMutedText,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = "Room Chat",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = if (chatSelected) IchigoCyan else ObsidianPrimaryText
                                    )
                                }
                            }
                        }

                        // Collapsible Room & Shinobi Handle Deck
                        AnimatedVisibility(
                            visible = showRoomDeck,
                            enter = expandVertically() + fadeIn(),
                            exit = shrinkVertically() + fadeOut()
                        ) {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = Color(0xFF0C1018),
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 10.dp, start = 4.dp, end = 4.dp, bottom = 4.dp)
                            ) {
                                Column(
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.padding(12.dp)
                                ) {
                                    // Shinobi Handle Row
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        OutlinedTextField(
                                            value = handleInput,
                                            onValueChange = { handleInput = it },
                                            singleLine = true,
                                            label = { Text("Shinobi Handle") },
                                            placeholder = { Text("Shadow_01") },
                                            colors = squadInputColors(),
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("squad_handle_input")
                                        )
                                        Button(
                                            onClick = {
                                                triggerHapticPulse(context, 12L)
                                                onUpdateShinobiHandle(handleInput)
                                            },
                                            shape = RoundedCornerShape(12.dp),
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = IchigoCyan,
                                                contentColor = Color.Black
                                            ),
                                            modifier = Modifier
                                                .height(50.dp)
                                                .testTag("squad_save_handle_btn")
                                        ) {
                                            Icon(Icons.Rounded.Check, contentDescription = "Save handle", modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Set", fontWeight = FontWeight.Bold)
                                        }
                                    }

                                    // Secret Room Actions Row
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        OutlinedButton(
                                            onClick = {
                                                triggerHapticPulse(context, 14L)
                                                onCreateNewRoom()
                                            },
                                            shape = RoundedCornerShape(12.dp),
                                            border = BorderStroke(1.dp, IchigoCyan.copy(alpha = 0.5f)),
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(48.dp)
                                                .testTag("squad_new_room_btn")
                                        ) {
                                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = IchigoCyan, modifier = Modifier.size(17.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text("New Room", color = ObsidianPrimaryText, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }

                                        OutlinedButton(
                                            onClick = {
                                                triggerHapticPulse(context, 14L)
                                                val inviteLink = "absolution://comms?room=$roomCode"
                                                clipboard.setText(AnnotatedString(inviteLink))
                                                emitToast("Copied invite link for $roomCode")
                                            },
                                            shape = RoundedCornerShape(12.dp),
                                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.28f)),
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(48.dp)
                                                .testTag("squad_copy_invite_btn")
                                        ) {
                                            Icon(Icons.Rounded.ContentCopy, contentDescription = null, tint = ObsidianPrimaryText, modifier = Modifier.size(17.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text("Copy Invite", color = ObsidianPrimaryText, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                    }

                                    // Join Friend's Room Code
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        OutlinedTextField(
                                            value = joinRoomInput,
                                            onValueChange = { joinRoomInput = it.uppercase() },
                                            singleLine = true,
                                            label = { Text("Join Room Code") },
                                            placeholder = { Text("e.g. KAGE-904") },
                                            colors = squadInputColors(),
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("squad_join_room_input")
                                        )
                                        Button(
                                            onClick = {
                                                triggerHapticPulse(context, 15L)
                                                onJoinRoom(joinRoomInput)
                                                joinRoomInput = ""
                                            },
                                            shape = RoundedCornerShape(12.dp),
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = Color(0xFF232936),
                                                contentColor = ObsidianPrimaryText
                                            ),
                                            border = BorderStroke(1.dp, ChromeSpecularBorder),
                                            modifier = Modifier
                                                .height(50.dp)
                                                .testTag("squad_join_room_btn")
                                        ) {
                                            Icon(Icons.Rounded.Login, contentDescription = "Join room", tint = IchigoCyan, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Join", fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                if (activeSection == SquadDialogSection.ACTIVE_HUMANS) {
                    LazyColumn(
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                    ) {
                        if (onlineHumans.isEmpty()) {
                            item(key = "no_humans_online") {
                                ActiveHumansEmptyCard(
                                    connectionStatus = connectionStatus,
                                    roomCode = roomCode,
                                    onReconnect = onReconnectMqtt,
                                    onOpenRoomChat = { activeSection = SquadDialogSection.ROOM_CHAT }
                                )
                            }
                        } else {
                            items(onlineHumans, key = { it.userId }) { human ->
                                ActiveHumanChromeCard(
                                    human = human,
                                    onStartChat = {
                                        triggerHapticPulse(context, 14L)
                                        onStartChatWithHuman(human)
                                        activeSection = SquadDialogSection.ROOM_CHAT
                                        emitToast("Invited @${human.handle} to private DM")
                                    }
                                )
                            }
                        }
                    }
                } else {
                    // Live MQTT Messages Stream
                    LazyColumn(
                        state = listState,
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                    ) {
                        if (messages.isEmpty()) {
                            item(key = "squad_empty") {
                                SquadEmptyStateCard(
                                    roomCode = roomCode,
                                    onDropPinClick = { showPinPicker = true },
                                    onSendGreeting = {
                                        onSendText("Squad link active in $roomCode — drop your favorite YouTube or Anime pins!")
                                    }
                                )
                            }
                        }

                        items(messages, key = { it.id }) { msg ->
                            val isMine = msg.senderId == localPeerId
                            SquadChromeMessageBubble(
                                message = msg,
                                isMine = isMine,
                                currentHandle = shinobiHandle,
                                showReactionPicker = reactionTargetMessageId == msg.id,
                                onToggleReactionPicker = {
                                    reactionTargetMessageId = if (reactionTargetMessageId == msg.id) null else msg.id
                                },
                                onSelectReaction = { reaction ->
                                    triggerHapticPulse(context, 10L)
                                    onToggleReaction(msg.id, reaction)
                                    reactionTargetMessageId = null
                                },
                                onSaveSharedPin = { pin ->
                                    triggerHapticPulse(context, 18L)
                                    onSaveSharedPin(pin)
                                    emitToast("Saved pin to My Board")
                                },
                                onOpenYouTubePin = { ytUrl ->
                                    onOpenSharedYouTube(ytUrl)
                                }
                            )
                        }
                    }
                }

                // Bottom Frosted Glass Chrome Composer (Room Chat only)
                if (activeSection == SquadDialogSection.ROOM_CHAT) {
                    Surface(
                        color = Color(0xFF10141D).copy(alpha = 0.94f),
                        border = BorderStroke(1.dp, ChromeSpecularBorder),
                        shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                        ) {
                            Surface(
                                onClick = {
                                    triggerHapticPulse(context, 12L)
                                    showPinPicker = true
                                },
                                shape = CircleShape,
                                color = Color(0xFF1D2330),
                                border = BorderStroke(1.dp, ChromeSpecularBorder),
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("squad_drop_pin_btn")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Rounded.Add,
                                        contentDescription = "Drop Memory Pin",
                                        tint = IchigoCyan,
                                        modifier = Modifier.size(24.dp)
                                    )
                                }
                            }

                            OutlinedTextField(
                                value = messageInput,
                                onValueChange = { messageInput = it },
                                placeholder = { Text("Message @$roomCode...", color = ObsidianMutedText) },
                                maxLines = 3,
                                shape = RoundedCornerShape(22.dp),
                                colors = squadInputColors(),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("squad_message_input")
                            )

                            Surface(
                                onClick = {
                                    val text = messageInput.trim()
                                    if (text.isNotBlank()) {
                                        triggerHapticPulse(context, 12L)
                                        onSendText(text)
                                        messageInput = ""
                                    }
                                },
                                shape = CircleShape,
                                color = if (messageInput.isNotBlank()) IchigoCyan else Color(0xFF1F2532),
                                border = BorderStroke(1.dp, ChromeSpecularBorder),
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("squad_send_btn")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.Send,
                                        contentDescription = "Send message",
                                        tint = if (messageInput.isNotBlank()) Color.Black else ObsidianMutedText,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Pin Picker Overlay to Drop Any Saved YouTube or Anime Art Pin
            if (showPinPicker) {
                SquadPinPickerOverlay(
                    memories = savedMemories,
                    onSelectMemory = { selected ->
                        triggerHapticPulse(context, 16L)
                        onDropPin(selected)
                        showPinPicker = false
                    },
                    onDismiss = { showPinPicker = false }
                )
            }

            PspChromeToastOverlay(
                message = localToast,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 24.dp, vertical = 84.dp)
            )
        }
    }
}

@Composable
private fun ActiveHumanChromeCard(
    human: OnlineHuman,
    onStartChat: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = Color(0xFF131825),
        border = BorderStroke(1.dp, ChromeSpecularBorder),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("active_human_card_${human.userId}")
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp)
        ) {
            Box(contentAlignment = Alignment.BottomEnd) {
                ProfileAvatar(
                    avatarUri = human.avatarUrl,
                    displayName = human.handle,
                    size = 48.dp,
                    borderWidth = 1.5.dp,
                    borderColor = YtEmerald.copy(alpha = 0.75f),
                    contentDescription = human.handle
                )
                Box(
                    modifier = Modifier
                        .size(12.dp)
                        .clip(CircleShape)
                        .background(YtEmerald)
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "@${human.handle}",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.ExtraBold,
                    color = ObsidianPrimaryText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${human.activity} • ${TimeUtils.formatRelative(human.lastSeenTs)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = ObsidianMutedText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Button(
                onClick = onStartChat,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = IchigoCyan,
                    contentColor = Color.Black
                ),
                modifier = Modifier
                    .height(48.dp)
                    .testTag("start_chat_${human.userId}")
            ) {
                Text("Start Chat", fontWeight = FontWeight.ExtraBold, fontSize = 12.sp)
            }
        }
    }
}

@Composable
private fun ActiveHumansEmptyCard(
    connectionStatus: SquadConnectionStatus,
    roomCode: String,
    onReconnect: () -> Unit,
    onOpenRoomChat: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = Color.Transparent,
        border = BorderStroke(1.dp, ChromeSpecularBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .background(IncomingGlassBrush)
                .padding(22.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Group,
                contentDescription = null,
                tint = IchigoCyan,
                modifier = Modifier.size(34.dp)
            )
            Text(
                text = "Zero Fake Users — Waiting for Real Humans",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.ExtraBold,
                color = ObsidianPrimaryText
            )
            Text(
                text = "Only live devices connected to Absolution appear here. Open Absolution on a second phone or share room $roomCode to chat in real time.",
                style = MaterialTheme.typography.bodySmall,
                color = ObsidianMutedText
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                if (connectionStatus == SquadConnectionStatus.OFFLINE) {
                    OutlinedButton(
                        onClick = onReconnect,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                    ) {
                        Text("Reconnect", color = ObsidianPrimaryText)
                    }
                }
                Button(
                    onClick = onOpenRoomChat,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = IchigoCyan, contentColor = Color.Black),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                ) {
                    Text("Open Room Chat", fontWeight = FontWeight.ExtraBold)
                }
            }
        }
    }
}

@Composable
private fun SquadEmptyStateCard(
    roomCode: String,
    onDropPinClick: () -> Unit,
    onSendGreeting: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = Color.Transparent,
        border = BorderStroke(1.dp, ChromeSpecularBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .background(IncomingGlassBrush)
                .padding(20.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = IchigoCyan.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, IchigoCyan.copy(alpha = 0.5f)),
                modifier = Modifier.size(54.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.Group,
                        contentDescription = null,
                        tint = IchigoCyan,
                        modifier = Modifier.size(28.dp)
                    )
                }
            }
            Text(
                text = "Room $roomCode Ready",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = ObsidianPrimaryText
            )
            Text(
                text = "Share your room invite link with a friend on another phone to chat and drop YouTube or Anime pins in real time with zero login.",
                style = MaterialTheme.typography.bodySmall,
                color = ObsidianMutedText
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                OutlinedButton(
                    onClick = onSendGreeting,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.25f)),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                ) {
                    Text("Ping Squad", color = ObsidianPrimaryText)
                }
                Button(
                    onClick = onDropPinClick,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = IchigoCyan,
                        contentColor = Color.Black
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Drop Pin", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SquadChromeMessageBubble(
    message: SquadMessage,
    isMine: Boolean,
    currentHandle: String,
    showReactionPicker: Boolean,
    onToggleReactionPicker: () -> Unit,
    onSelectReaction: (SquadReactionType) -> Unit,
    onSaveSharedPin: (SquadPinPayload) -> Unit,
    onOpenYouTubePin: (String) -> Unit
) {
    val timeLabel = remember(message.timestampMillis) {
        SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(message.timestampMillis))
    }
    val bubbleShape = if (isMine) {
        RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomStart = 18.dp, bottomEnd = 4.dp)
    } else {
        RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomStart = 4.dp, bottomEnd = 18.dp)
    }

    Column(
        horizontalAlignment = if (isMine) Alignment.End else Alignment.Start,
        modifier = Modifier.fillMaxWidth()
    ) {
        if (showReactionPicker) {
            Surface(
                shape = CircleShape,
                color = Color(0xFF1A202C),
                border = BorderStroke(1.dp, ChromeSpecularBorder),
                modifier = Modifier.padding(bottom = 6.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier.padding(horizontal = 6.dp)
                ) {
                    SquadReactionType.entries.forEach { reaction ->
                        IconButton(
                            onClick = { onSelectReaction(reaction) },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("squad_react_${reaction.key}_${message.id}")
                        ) {
                            Icon(
                                imageVector = reactionIcon(reaction),
                                contentDescription = reaction.label,
                                tint = reactionTint(reaction),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }

        Surface(
            shape = bubbleShape,
            color = Color.Transparent,
            border = BorderStroke(1.dp, ChromeSpecularBorder),
            modifier = Modifier
                .widthIn(max = 310.dp)
                .clip(bubbleShape)
                .combinedClickable(
                    onClick = {},
                    onDoubleClick = onToggleReactionPicker,
                    onLongClick = onToggleReactionPicker
                )
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .background(if (isMine) OutgoingChromeBrush else IncomingGlassBrush)
                    .padding(horizontal = 14.dp, vertical = 10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (!message.senderAvatar.isNullOrBlank()) {
                            ProfileAvatar(
                                avatarUri = message.senderAvatar,
                                displayName = message.senderHandle,
                                size = 22.dp,
                                borderWidth = 1.dp,
                                borderColor = IchigoCyan,
                                borderBrush = if (isMine) null else ChromeSpecularBorder,
                                contentDescription = message.senderHandle
                            )
                        }
                        Text(
                            text = "@${message.senderHandle}",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (isMine) IchigoCyan else Color(0xFFE2E8F0)
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = timeLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = ObsidianMutedText
                        )
                        if (isMine && message.delivered) {
                            Icon(
                                imageVector = Icons.Rounded.DoneAll,
                                contentDescription = "Delivered",
                                tint = IchigoCyan,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                }

                if (message.text.isNotBlank()) {
                    Text(
                        text = message.text,
                        style = MaterialTheme.typography.bodyMedium,
                        color = ObsidianPrimaryText
                    )
                }

                message.sharedPin?.let { pin ->
                    val thumbUrl = remember(pin.youtubeUrl, pin.photoUri) {
                        YouTubeUtils.getThumbnailUrl(pin.youtubeUrl) ?: pin.photoUri
                    }
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = Color(0xFF0A0D14).copy(alpha = 0.85f),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.18f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            if (!thumbUrl.isNullOrBlank()) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .aspectRatio(16f / 9f)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(Color(0xFF161A22))
                                ) {
                                    AsyncImage(
                                        model = thumbUrl,
                                        contentDescription = pin.title,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = if (!pin.youtubeUrl.isNullOrBlank()) YtRed else Color(0xFF1E293B),
                                        modifier = Modifier
                                            .align(Alignment.TopStart)
                                            .padding(6.dp)
                                    ) {
                                        Text(
                                            text = if (!pin.youtubeUrl.isNullOrBlank()) "YOUTUBE PIN" else pin.category,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = Color.White,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                                Spacer(Modifier.height(8.dp))
                            }

                            Text(
                                text = pin.title,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = ObsidianPrimaryText,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )

                            if (pin.content.isNotBlank()) {
                                Spacer(Modifier.height(3.dp))
                                Text(
                                    text = pin.content,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = ObsidianMutedText,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            Spacer(Modifier.height(8.dp))

                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Button(
                                    onClick = { onSaveSharedPin(pin) },
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = IchigoCyan,
                                        contentColor = Color.Black
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("squad_save_pin_${message.id}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.BookmarkAdd,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(5.dp))
                                    Text(
                                        text = "Save to My Board",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                if (!pin.youtubeUrl.isNullOrBlank()) {
                                    OutlinedButton(
                                        onClick = { onOpenYouTubePin(pin.youtubeUrl) },
                                        shape = RoundedCornerShape(10.dp),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.3f)),
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("squad_play_pin_${message.id}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.PlayArrow,
                                            contentDescription = "Watch pin",
                                            tint = ObsidianPrimaryText,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Rendered Reaction Pills
        val activeReactions = message.reactions.entries.filter { it.value.isNotEmpty() }
        if (activeReactions.isNotEmpty()) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(top = 4.dp)
            ) {
                activeReactions.forEach { (key, handles) ->
                    val type = SquadReactionType.fromKey(key) ?: return@forEach
                    val reactedByMe = handles.contains(currentHandle)
                    Surface(
                        onClick = { onSelectReaction(type) },
                        shape = CircleShape,
                        color = if (reactedByMe) IchigoCyan.copy(alpha = 0.2f) else Color(0xFF171B24),
                        border = BorderStroke(
                            1.dp,
                            if (reactedByMe) IchigoCyan else Color.White.copy(alpha = 0.2f)
                        ),
                        modifier = Modifier.heightIn(min = 36.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Icon(
                                imageVector = reactionIcon(type),
                                contentDescription = type.label,
                                tint = reactionTint(type),
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = "${handles.size}",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = ObsidianPrimaryText
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SquadPinPickerOverlay(
    memories: List<MemoryItem>,
    onSelectMemory: (MemoryItem) -> Unit,
    onDismiss: () -> Unit
) {
    val shareable = remember(memories) {
        memories.filter { !it.isShadowVault }
    }
    var filterQuery by remember { mutableStateOf("") }
    val filtered = remember(shareable, filterQuery) {
        val q = filterQuery.trim()
        if (q.isBlank()) shareable else shareable.filter {
            it.title.contains(q, ignoreCase = true) || it.content.contains(q, ignoreCase = true)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.72f))
            .padding(16.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = Color(0xFF10141E),
            border = BorderStroke(1.dp, ChromeSpecularBorder),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 560.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Drop Memory Pin",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = ObsidianPrimaryText
                    )
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close pin picker", tint = ObsidianMutedText)
                    }
                }

                OutlinedTextField(
                    value = filterQuery,
                    onValueChange = { filterQuery = it },
                    singleLine = true,
                    placeholder = { Text("Search YouTube or Anime pins...") },
                    colors = squadInputColors(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp)
                )

                HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

                if (filtered.isEmpty()) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(160.dp)
                    ) {
                        Text(
                            text = "No saved pins match your search yet.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = ObsidianMutedText
                        )
                    }
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(vertical = 12.dp)
                    ) {
                        items(filtered, key = { it.id }) { mem ->
                            val thumb = remember(mem.youtubeUrl, mem.photoUri) {
                                YouTubeUtils.getThumbnailUrl(mem.youtubeUrl) ?: mem.photoUri
                            }
                            Surface(
                                onClick = { onSelectMemory(mem) },
                                shape = RoundedCornerShape(14.dp),
                                color = Color(0xFF171C28),
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("squad_pick_pin_${mem.id}")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    modifier = Modifier.padding(10.dp)
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .size(64.dp, 46.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(Color(0xFF0B0E14))
                                    ) {
                                        if (!thumb.isNullOrBlank()) {
                                            AsyncImage(
                                                model = thumb,
                                                contentDescription = mem.title,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.fillMaxSize()
                                            )
                                        } else {
                                            Icon(
                                                imageVector = if (!mem.youtubeUrl.isNullOrBlank()) Icons.Rounded.SmartDisplay else Icons.Rounded.PhotoLibrary,
                                                contentDescription = null,
                                                tint = IchigoCyan
                                            )
                                        }
                                    }

                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = mem.title.ifBlank { "Untitled Pin" },
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = ObsidianPrimaryText,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = if (!mem.youtubeUrl.isNullOrBlank()) "YouTube Pin" else mem.categoryEnum.displayName,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = ObsidianMutedText
                                        )
                                    }

                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.Send,
                                        contentDescription = "Send pin",
                                        tint = IchigoCyan,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun reactionIcon(type: SquadReactionType): ImageVector = when (type) {
    SquadReactionType.FIRE -> Icons.Rounded.LocalFireDepartment
    SquadReactionType.BOLT -> Icons.Rounded.Bolt
    SquadReactionType.EYES -> Icons.Rounded.Visibility
    SquadReactionType.HEART -> Icons.Rounded.Favorite
}

private fun reactionTint(type: SquadReactionType): Color = when (type) {
    SquadReactionType.FIRE -> Color(0xFFFF6B35)
    SquadReactionType.BOLT -> ObsidianMemoryAmber
    SquadReactionType.EYES -> IchigoCyan
    SquadReactionType.HEART -> YtRed
}

@Composable
private fun squadInputColors() = OutlinedTextFieldDefaults.colors(
    focusedTextColor = ObsidianPrimaryText,
    unfocusedTextColor = ObsidianPrimaryText,
    focusedBorderColor = IchigoCyan,
    unfocusedBorderColor = Color.White.copy(alpha = 0.22f),
    focusedLabelColor = IchigoCyan,
    unfocusedLabelColor = ObsidianMutedText,
    cursorColor = IchigoCyan
)
