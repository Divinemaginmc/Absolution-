package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ExitToApp
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BrandingWatermark
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.FormatSize
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material.icons.rounded.WavingHand
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.model.AccentPalette
import com.example.model.AlarmSoundPreference
import com.example.model.AppSettings
import com.example.model.AppThemeMode
import com.example.model.BackdropMode
import com.example.model.FontScalePreset
import com.example.model.MemoriesLayoutMode
import com.example.model.SearchEngineOption
import com.example.model.UserProfile
import com.example.model.YouTubePlaybackMode
import com.example.model.YouTubeStarBehavior
import com.example.ui.RecallViewModel
import com.example.ui.theme.YtBlue
import com.example.ui.theme.YtEmerald
import com.example.ui.theme.YtRed
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsSheet(
    userProfile: UserProfile?,
    displayName: String,
    userId: String,
    isGuestMode: Boolean,
    settings: AppSettings,
    viewModel: RecallViewModel,
    onOpenCommunity: () -> Unit,
    onConnectGoogle: () -> Unit,
    onSignOut: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var nameInput by remember(userProfile?.displayName, displayName) {
        mutableStateOf(userProfile?.displayName?.ifBlank { displayName } ?: displayName)
    }
    var watermarkInput by remember(settings.watermarkText) {
        mutableStateOf(settings.watermarkText)
    }
    var confirmClearVault by remember { mutableStateOf(false) }

    val avatarPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            viewModel.updateProfileAvatar(uri.toString())
        }
    }

    val customBackdropPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            viewModel.setCustomBackdropUri(uri.toString())
        }
    }

    BackHandler(onBack = onDismiss)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Header
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column {
                    Text(
                        text = "Studio Settings",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Transform every layer, theme, Star behavior & recall flow",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("settings_close_btn")
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close Settings")
                }
            }

            // Profile & Account Sync Card
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier.size(60.dp),
                            contentAlignment = Alignment.BottomEnd
                        ) {
                            val avatar = userProfile?.avatarUri ?: settings.guestAvatarUri
                            if (!avatar.isNullOrBlank()) {
                                AsyncImage(
                                    model = remember(avatar, context) {
                                        ImageRequest.Builder(context).data(avatar).build()
                                    },
                                    contentDescription = "Profile photo",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(60.dp)
                                        .clip(CircleShape)
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .size(60.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.primaryContainer),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = nameInput.take(1).uppercase().ifBlank { "M" },
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                            }
                            Box(
                                modifier = Modifier
                                    .size(24.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary)
                                    .clickable {
                                        avatarPickerLauncher.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.CameraAlt,
                                    contentDescription = "Change avatar",
                                    tint = Color.White,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = nameInput.ifBlank { "Creator" },
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = if (isGuestMode) Icons.Rounded.CloudUpload else Icons.Rounded.CloudDone,
                                    contentDescription = null,
                                    tint = if (isGuestMode) YtBlue else YtEmerald,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = if (isGuestMode) "Local Mode • Stored on device" else "Google Sync Active · ${userId.take(6)}…",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = nameInput,
                            onValueChange = { nameInput = it },
                            label = { Text("Your Name") },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            onClick = { viewModel.updateDisplayName(nameInput) },
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("Save")
                        }
                    }

                    if (isGuestMode) {
                        Button(
                            onClick = {
                                onDismiss()
                                onConnectGoogle()
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = Color.White
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_connect_google_btn")
                        ) {
                            Icon(Icons.Rounded.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Sign in with Google & Sync Vault", fontWeight = FontWeight.Bold)
                        }
                    } else {
                        OutlinedButton(
                            onClick = {
                                onDismiss()
                                onOpenCommunity()
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Rounded.Group, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Connected Friends & Collaborators")
                        }
                    }
                }
            }

            HorizontalDivider()

            // Section 1: Theme & Global Accent
            SettingsSectionHeader(icon = Icons.Rounded.Palette, title = "Theme & Accent Color")

            Text("Visual Theme", style = MaterialTheme.typography.labelLarge)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AppThemeMode.entries.forEach { mode ->
                    FilterChip(
                        selected = settings.themeMode == mode,
                        onClick = { viewModel.setThemeMode(mode) },
                        label = { Text(mode.displayName) },
                        modifier = Modifier.testTag("theme_chip_${mode.name}")
                    )
                }
            }

            Text("Accent Palette", style = MaterialTheme.typography.labelLarge)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AccentPalette.entries.forEach { accent ->
                    FilterChip(
                        selected = settings.accentPalette == accent,
                        onClick = { viewModel.setAccentPalette(accent) },
                        label = { Text(accent.displayName) },
                        modifier = Modifier.testTag("accent_chip_${accent.name}")
                    )
                }
            }

            HorizontalDivider()

            // Section 2: Transformative Backdrop, Blur & Watermark
            SettingsSectionHeader(icon = Icons.Rounded.Image, title = "Background, Blur & Watermark")

            Text("App Backdrop", style = MaterialTheme.typography.labelLarge)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                BackdropMode.entries.forEach { mode ->
                    FilterChip(
                        selected = settings.backdropMode == mode,
                        onClick = {
                            if (mode == BackdropMode.CUSTOM_PHOTO && settings.customBackdropUri.isNullOrBlank()) {
                                customBackdropPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            } else {
                                viewModel.setBackdropMode(mode)
                            }
                        },
                        label = { Text(mode.displayName) },
                        modifier = Modifier.testTag("backdrop_chip_${mode.name}")
                    )
                }
            }

            OutlinedButton(
                onClick = {
                    customBackdropPickerLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Rounded.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Choose Custom Background Photo")
            }

            if (settings.backdropMode != BackdropMode.CLEAN_SURFACE) {
                SettingsSliderRow(
                    title = "Background Blur",
                    valueLabel = "${settings.backdropBlurDp.roundToInt()} dp",
                    value = settings.backdropBlurDp,
                    range = 0f..24f,
                    onValueChange = { viewModel.setBackdropBlurDp(it) }
                )

                SettingsSliderRow(
                    title = "Background Dim / Contrast",
                    valueLabel = "${(settings.backdropDimAlpha * 100).roundToInt()}%",
                    value = settings.backdropDimAlpha,
                    range = 0f..0.85f,
                    onValueChange = { viewModel.setBackdropDimAlpha(it) }
                )

                SettingsSliderRow(
                    title = "Card Glass Opacity",
                    valueLabel = "${(settings.cardOpacity * 100).roundToInt()}%",
                    value = settings.cardOpacity,
                    range = 0.55f..1.0f,
                    onValueChange = { viewModel.setCardOpacity(it) }
                )
            }

            SettingsSwitchRow(
                icon = Icons.Rounded.BrandingWatermark,
                title = "Faint Watermark Overlay",
                subtitle = "Shows subtle diagonal '${settings.watermarkText}' stamp across canvas",
                checked = settings.watermarkEnabled,
                onCheckedChange = { viewModel.setWatermarkEnabled(it) }
            )

            if (settings.watermarkEnabled) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = watermarkInput,
                        onValueChange = { watermarkInput = it },
                        label = { Text("Watermark Text") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = { viewModel.setWatermarkText(watermarkInput) },
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("Apply")
                    }
                }

                SettingsSliderRow(
                    title = "Watermark Visibility",
                    valueLabel = "${(settings.watermarkOpacity * 100).roundToInt()}%",
                    value = settings.watermarkOpacity,
                    range = 0.02f..0.35f,
                    onValueChange = { viewModel.setWatermarkOpacity(it) }
                )
            }

            HorizontalDivider()

            // Section 3: Welcome, Layout & Typography
            SettingsSectionHeader(icon = Icons.Rounded.FormatSize, title = "Layout, Welcome & Typography")

            Text("Memories View", style = MaterialTheme.typography.labelLarge)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MemoriesLayoutMode.entries.forEach { layout ->
                    FilterChip(
                        selected = settings.memoriesLayout == layout,
                        onClick = { viewModel.setMemoriesLayout(layout) },
                        label = { Text(layout.displayName) }
                    )
                }
            }

            Text("Text Size", style = MaterialTheme.typography.labelLarge)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FontScalePreset.entries.forEach { preset ->
                    FilterChip(
                        selected = settings.fontScalePreset == preset,
                        onClick = { viewModel.setFontScalePreset(preset) },
                        label = { Text(preset.displayName) }
                    )
                }
            }

            SettingsSwitchRow(
                icon = Icons.Rounded.WavingHand,
                title = "Welcome Greeting on Launch",
                subtitle = "Greet you with your name and photo when opening the app",
                checked = settings.showWelcomeOnLaunch,
                onCheckedChange = { viewModel.setShowWelcomeOnLaunch(it) }
            )

            SettingsSwitchRow(
                icon = Icons.Rounded.WavingHand,
                title = "Welcome Banner in Add Tab",
                subtitle = "Keep a compact Welcome 🙏 header card in Tab 1",
                checked = settings.showWelcomeBanner,
                onCheckedChange = { viewModel.setShowWelcomeBanner(it) }
            )

            SettingsSwitchRow(
                icon = Icons.Rounded.Speed,
                title = "Smooth / Reduced Motion Mode",
                subtitle = "Zero transition animations for maximum raw speed",
                checked = settings.reducedMotion,
                onCheckedChange = { viewModel.setReducedMotion(it) }
            )

            OutlinedButton(
                onClick = {
                    onDismiss()
                    viewModel.replayManifesto()
                },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Replay Neon First-Launch Statement")
            }

            HorizontalDivider()

            // Section 4: YouTube Star & Playback Behavior
            SettingsSectionHeader(icon = Icons.Rounded.Star, title = "YouTube & Star (★) Behavior")

            Text("When tapping Star (★) in YouTube tab", style = MaterialTheme.typography.labelLarge)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                YouTubeStarBehavior.entries.forEach { behavior ->
                    val selected = settings.youtubeStarBehavior == behavior
                    Surface(
                        color = if (selected) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerLow
                        },
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(
                            width = 1.dp,
                            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { viewModel.setYouTubeStarBehavior(behavior) }
                            .testTag("yt_star_behavior_${behavior.name}")
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(
                                text = behavior.displayName,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = behavior.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            Text("Saved Clip Open Behavior", style = MaterialTheme.typography.labelLarge)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                YouTubePlaybackMode.entries.forEach { mode ->
                    FilterChip(
                        selected = settings.youtubePlaybackMode == mode,
                        onClick = { viewModel.setYouTubePlaybackMode(mode) },
                        label = { Text(mode.displayName) }
                    )
                }
            }

            HorizontalDivider()

            // Section 5: Local AI & Search Engine
            SettingsSectionHeader(icon = Icons.Rounded.AutoAwesome, title = "Local AI & Image Search")

            SettingsSwitchRow(
                icon = Icons.Rounded.AutoAwesome,
                title = "Local AI Auto-Organize",
                subtitle = "Automatically tag, categorize & add helpful offline tips",
                checked = settings.aiAutoOrganize,
                onCheckedChange = { viewModel.setAiAutoOrganizeSetting(it) }
            )

            SettingsSwitchRow(
                icon = Icons.Rounded.AutoAwesome,
                title = "Trending AI Suggestions in Add Tab",
                subtitle = "Show dynamic AI inspiration prompts below the memory composer",
                checked = settings.aiTrendingSuggestions,
                onCheckedChange = { viewModel.setAiTrendingSuggestions(it) }
            )

            SettingsSwitchRow(
                icon = Icons.Rounded.NotificationsActive,
                title = "Proactive Memory Recall Banner",
                subtitle = "Surface upcoming & scheduled recalls at the top of Memories",
                checked = settings.aiProactiveReminders,
                onCheckedChange = { viewModel.setAiProactiveReminders(it) }
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                Text("Image Search & Fact Check Engine", style = MaterialTheme.typography.labelLarge)
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SearchEngineOption.entries.forEach { engine ->
                    FilterChip(
                        selected = settings.searchEngine == engine,
                        onClick = { viewModel.setSearchEngine(engine) },
                        label = { Text(engine.displayName) }
                    )
                }
            }

            HorizontalDivider()

            // Section 6: Alarm & Recall Sound
            SettingsSectionHeader(icon = Icons.Rounded.VolumeUp, title = "Self-Reminder Alarm Sound")
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AlarmSoundPreference.entries.forEach { sound ->
                    FilterChip(
                        selected = settings.alarmSound == sound,
                        onClick = {
                            viewModel.setAlarmSoundPreference(sound)
                            viewModel.previewAlarmSound(context, sound)
                        },
                        label = { Text(sound.displayName) }
                    )
                }
            }

            HorizontalDivider()

            // Section 7: Vault Actions & Account Exit
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                OutlinedButton(
                    onClick = { confirmClearVault = true },
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f)),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.DeleteForever, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Clear Vault")
                }

                Button(
                    onClick = {
                        onDismiss()
                        onSignOut()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = YtRed, contentColor = Color.White),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("sign_out_button")
                ) {
                    Icon(Icons.AutoMirrored.Rounded.ExitToApp, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (isGuestMode) "Switch Account" else "Sign Out",
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }

    if (confirmClearVault) {
        AlertDialog(
            onDismissRequest = { confirmClearVault = false },
            title = { Text("Clear All Saved Memories?") },
            text = { Text("This deletes all memories in your vault. This cannot be undone.") },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.clearAllMemories()
                        confirmClearVault = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Delete All")
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmClearVault = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun SettingsSectionHeader(icon: ImageVector, title: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(20.dp)
        )
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun SettingsSwitchRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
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
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
            Column {
                Text(text = title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                Text(text = subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun SettingsSliderRow(
    title: String,
    valueLabel: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(text = title, style = MaterialTheme.typography.labelLarge)
            Text(
                text = valueLabel,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold
            )
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onValueChange,
            valueRange = range,
            modifier = Modifier.fillMaxWidth()
        )
    }
}
