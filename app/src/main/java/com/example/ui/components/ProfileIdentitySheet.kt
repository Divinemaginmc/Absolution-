package com.example.ui.components

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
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
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.Bookmarks
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import coil.request.ImageRequest
import com.example.model.SquadConnectionStatus
import com.example.ui.theme.IchigoCyan
import com.example.ui.theme.ObsidianCanvas
import com.example.ui.theme.ObsidianMemoryAmber
import com.example.ui.theme.ObsidianMutedText
import com.example.ui.theme.ObsidianPrimaryText
import com.example.ui.theme.YtEmerald
import com.example.ui.theme.YtRed
import com.example.util.triggerHapticPulse
import kotlinx.coroutines.delay

private val ProfileChromeBorder = Brush.linearGradient(
    listOf(
        Color.White.copy(alpha = 0.58f),
        Color(0xFF94A3B8).copy(alpha = 0.25f),
        IchigoCyan.copy(alpha = 0.52f)
    )
)

@Composable
fun ProfileIdentitySheet(
    absUid: String,
    shinobiHandle: String,
    avatarUri: String?,
    roomCode: String,
    mqttStatus: SquadConnectionStatus,
    onlineHumansCount: Int,
    totalSavedPins: Int,
    totalPspRoms: Int,
    onUpdateShinobiHandle: (String) -> Unit,
    onUpdateAvatarUri: (String) -> Unit,
    onReconnectMqtt: () -> Unit,
    onOpenSquadLobby: () -> Unit,
    onShowToast: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var handleInput by remember(shinobiHandle) { mutableStateOf(shinobiHandle) }
    var localToast by remember { mutableStateOf<String?>(null) }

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

    val avatarPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            onUpdateAvatarUri(uri.toString())
            emitToast("Synced profile avatar across vault & MQTT")
        }
    }

    val pulseTransition = rememberInfiniteTransition(label = "profile_mqtt_pulse")
    val pulseAlpha by pulseTransition.animateFloat(
        initialValue = 0.45f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(900, easing = LinearEasing), RepeatMode.Reverse),
        label = "profile_mqtt_alpha"
    )

    val statusColor = when (mqttStatus) {
        SquadConnectionStatus.CONNECTED_EMQX,
        SquadConnectionStatus.CONNECTED_HIVEMQ -> YtEmerald
        SquadConnectionStatus.CONNECTING -> ObsidianMemoryAmber
        SquadConnectionStatus.OFFLINE -> YtRed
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
                .imePadding()
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Surface(
                    color = Color(0xFF101522).copy(alpha = 0.94f),
                    border = BorderStroke(1.dp, ProfileChromeBorder),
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
                                .testTag("profile_sheet_close_btn")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "Back",
                                tint = ObsidianPrimaryText
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "SHINOBI IDENTITY // 3D CHROME",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = ObsidianPrimaryText
                            )
                            Text(
                                text = "Unified Avatar & Live MQTT Presence",
                                style = MaterialTheme.typography.labelSmall,
                                color = IchigoCyan
                            )
                        }
                    }
                }

                Column(
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp)
                ) {
                    // Hero Avatar & Handle Card
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = Color(0xFF121826),
                        border = BorderStroke(1.dp, ProfileChromeBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.padding(20.dp)
                        ) {
                            Box(
                                contentAlignment = Alignment.BottomEnd,
                                modifier = Modifier
                                    .size(96.dp)
                                    .clip(CircleShape)
                                    .clickable {
                                        triggerHapticPulse(context, 14L)
                                        avatarPicker.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    }
                                    .testTag("profile_sheet_avatar_picker")
                            ) {
                                ProfileAvatar(
                                    avatarUri = avatarUri,
                                    displayName = shinobiHandle,
                                    size = 96.dp,
                                    borderWidth = 2.dp,
                                    borderColor = IchigoCyan,
                                    showBrandLogoFallback = true,
                                    contentDescription = "Profile Avatar",
                                    modifier = Modifier.fillMaxSize()
                                )
                                Surface(
                                    shape = CircleShape,
                                    color = IchigoCyan,
                                    border = BorderStroke(1.5.dp, Color.Black),
                                    modifier = Modifier.size(30.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Rounded.AddPhotoAlternate,
                                            contentDescription = "Pick Avatar",
                                            tint = Color.Black,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }

                            Text(
                                text = "@$shinobiHandle",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.ExtraBold,
                                color = ObsidianPrimaryText
                            )
                            Text(
                                text = "UID: ${absUid.ifBlank { "local" }}",
                                style = MaterialTheme.typography.labelSmall,
                                color = ObsidianMutedText
                            )

                            // Live MQTT Connection Status Pill
                            Surface(
                                onClick = {
                                    if (mqttStatus == SquadConnectionStatus.OFFLINE) {
                                        onReconnectMqtt()
                                    }
                                },
                                shape = RoundedCornerShape(50),
                                color = statusColor.copy(alpha = 0.14f),
                                border = BorderStroke(1.dp, statusColor.copy(alpha = 0.55f)),
                                modifier = Modifier.testTag("profile_mqtt_status_pill")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(9.dp)
                                            .alpha(pulseAlpha)
                                            .clip(CircleShape)
                                            .background(statusColor)
                                    )
                                    Text(
                                        text = when (mqttStatus) {
                                            SquadConnectionStatus.CONNECTED_EMQX -> "LIVE // Connected to EMQX ($roomCode)"
                                            SquadConnectionStatus.CONNECTED_HIVEMQ -> "LIVE // Connected to HiveMQ ($roomCode)"
                                            SquadConnectionStatus.CONNECTING -> "Connecting to WSS Relay..."
                                            SquadConnectionStatus.OFFLINE -> "Offline — Tap to Reconnect"
                                        },
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = statusColor,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            // Stats Row: Pins & PSP ROMs
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                ProfileStatBox(
                                    icon = Icons.Rounded.Bookmarks,
                                    label = "Saved Pins",
                                    value = "$totalSavedPins",
                                    accent = IchigoCyan,
                                    modifier = Modifier.weight(1f)
                                )
                                ProfileStatBox(
                                    icon = Icons.Rounded.SportsEsports,
                                    label = "PSP ROMs",
                                    value = "$totalPspRoms",
                                    accent = ObsidianMemoryAmber,
                                    modifier = Modifier.weight(1f)
                                )
                                ProfileStatBox(
                                    icon = Icons.Rounded.Group,
                                    label = "Humans",
                                    value = "$onlineHumansCount",
                                    accent = YtEmerald,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }

                    // Edit Shinobi Handle
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = Color(0xFF121826),
                        border = BorderStroke(1.dp, ProfileChromeBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.padding(16.dp)
                        ) {
                            Text(
                                text = "UPDATE SHINOBI HANDLE",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = IchigoCyan
                            )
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
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedTextColor = ObsidianPrimaryText,
                                        unfocusedTextColor = ObsidianPrimaryText,
                                        focusedBorderColor = IchigoCyan,
                                        unfocusedBorderColor = Color.White.copy(alpha = 0.22f)
                                    ),
                                    modifier = Modifier.weight(1f)
                                )
                                Button(
                                    onClick = {
                                        triggerHapticPulse(context, 12L)
                                        onUpdateShinobiHandle(handleInput)
                                        emitToast("Updated Shinobi Handle")
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = IchigoCyan,
                                        contentColor = Color.Black
                                    ),
                                    modifier = Modifier.height(50.dp)
                                ) {
                                    Icon(Icons.Rounded.Check, contentDescription = "Save handle", modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Save", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }

                    // Direct Invite Link & Active Humans Shortcut
                    Button(
                        onClick = {
                            triggerHapticPulse(context, 14L)
                            val directInvite = "absolution://comms?room=$roomCode&uid=$absUid&handle=$shinobiHandle"
                            clipboard.setText(AnnotatedString(directInvite))
                            emitToast("Copied direct invite link!")
                        },
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = IchigoCyan,
                            contentColor = Color.Black
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("profile_copy_invite_btn")
                    ) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Copy My Direct Invite Link", fontWeight = FontWeight.ExtraBold)
                    }

                    OutlinedButton(
                        onClick = {
                            triggerHapticPulse(context, 12L)
                            onDismiss()
                            onOpenSquadLobby()
                        },
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, ProfileChromeBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("profile_open_humans_btn")
                    ) {
                        Icon(Icons.Rounded.Group, contentDescription = null, tint = YtEmerald, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Open Active Humans ($onlineHumansCount online)", color = ObsidianPrimaryText, fontWeight = FontWeight.Bold)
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
private fun ProfileStatBox(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = Color(0xFF0C101A),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
        modifier = modifier
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.padding(vertical = 10.dp, horizontal = 6.dp)
        ) {
            Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.ExtraBold,
                color = ObsidianPrimaryText
            )
            Text(
                text = label,
                fontSize = 11.sp,
                color = ObsidianMutedText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
