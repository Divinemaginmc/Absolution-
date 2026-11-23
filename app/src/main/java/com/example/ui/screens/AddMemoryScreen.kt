package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AddBox
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FactCheck
import androidx.compose.material.icons.rounded.FolderShared
import androidx.compose.material.icons.rounded.ImageSearch
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.model.AiOrganizedResult
import com.example.model.AppSettings
import com.example.model.SharedList
import com.example.model.SpaceAccent
import com.example.model.SpaceCategory
import com.example.model.TrendingSuggestion
import com.example.ui.components.DailyConsistencyCard
import com.example.ui.components.GlassSurface
import com.example.ui.components.GoogleGLogo
import com.example.ui.components.GoogleImageSearchSheet
import com.example.ui.components.ReminderPickerDialog
import com.example.ui.theme.CapCutHeroCardSky
import com.example.ui.theme.YtBlue
import com.example.ui.theme.YtEmerald
import com.example.ui.theme.YtRed
import com.example.util.ReminderPreset
import com.example.util.TimeUtils
import com.example.util.WebSearchUtils
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AddMemoryScreen(
    displayName: String,
    avatarUri: String?,
    captureText: String,
    pendingPhotoUri: String?,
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
    onYouTubeUrlChange: (String?) -> Unit,
    onSelectSpace: (SharedList?) -> Unit,
    onCreateSpace: (name: String, description: String, accent: SpaceAccent, category: SpaceCategory, collaboratorUid: String?) -> Unit,
    onToggleAi: () -> Unit,
    onSelectReminderPreset: (ReminderPreset?) -> Unit,
    onSelectReminderMillis: (Long?) -> Unit,
    onApplyTrendingSuggestion: (TrendingSuggestion) -> Unit,
    onSaveMemory: () -> Unit,
    onUpdateAvatar: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scrollState = rememberScrollState()
    val scope = rememberCoroutineScope()
    val composerFocusRequester = remember { FocusRequester() }
    val isLight = MaterialTheme.colorScheme.background.luminance() > 0.5f

    var showReminderDialog by remember { mutableStateOf(false) }
    var showCreateSpaceDialog by remember { mutableStateOf(false) }
    var showYouTubeField by remember(pendingYouTubeUrl) { mutableStateOf(!pendingYouTubeUrl.isNullOrBlank()) }
    var youtubeInput by remember(pendingYouTubeUrl) { mutableStateOf(pendingYouTubeUrl.orEmpty()) }

    var imageSearchQuery by remember { mutableStateOf("") }
    var activeImageSearchSheetQuery by remember { mutableStateOf<String?>(null) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) onPhotoPicked(uri.toString())
    }

    val avatarPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) onUpdateAvatar(uri.toString())
    }

    val livePreview = remember(captureText, pendingPhotoUri, pendingYouTubeUrl, aiAutoOrganizeEnabled) {
        if (aiAutoOrganizeEnabled && (captureText.isNotBlank() || pendingPhotoUri != null || !pendingYouTubeUrl.isNullOrBlank())) {
            previewInsightProvider(captureText, pendingPhotoUri != null, pendingYouTubeUrl)
        } else {
            null
        }
    }

    val canSave = (captureText.isNotBlank() || pendingPhotoUri != null || !pendingYouTubeUrl.isNullOrBlank()) && !isCapturing

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 720.dp)
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Welcome 🙏 Greeting Banner with User Photo
            if (settings.showWelcomeBanner) {
                GlassSurface(
                    shape = RoundedCornerShape(18.dp),
                    containerColor = if (isLight) CapCutHeroCardSky else MaterialTheme.colorScheme.surfaceContainerLow,
                    borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.22f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("add_welcome_banner")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.padding(14.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f))
                                .border(1.5.dp, MaterialTheme.colorScheme.primary, CircleShape)
                                .clickable {
                                    avatarPickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            if (!avatarUri.isNullOrBlank()) {
                                AsyncImage(
                                    model = remember(avatarUri, context) {
                                        ImageRequest.Builder(context).data(avatarUri).build()
                                    },
                                    contentDescription = "Your photo",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Text(
                                    text = displayName.take(1).uppercase().ifBlank { "M" },
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Welcome 🙏, ${displayName.ifBlank { "Creator" }}",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Save notes, photos, and recalls • 100% private Local AI",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            DailyConsistencyCard(consecutiveDays = 5, weeklyGoalDays = 7)

            // CapCut-Inspired Dual Hero Tiles: Add Memory & Add Picture
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                GlassSurface(
                    shape = RoundedCornerShape(18.dp),
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                    onClick = {
                        scope.launch {
                            scrollState.animateScrollTo(140)
                            composerFocusRequester.requestFocus()
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .height(104.dp)
                        .testTag("add_hero_memory_tile")
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AddBox,
                                contentDescription = "Add Memory",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "Add Memory",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                GlassSurface(
                    shape = RoundedCornerShape(18.dp),
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                    onClick = {
                        photoPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    modifier = Modifier
                        .weight(1f)
                        .height(104.dp)
                        .testTag("add_tab_pick_photo")
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(YtBlue.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AddPhotoAlternate,
                                contentDescription = "Add Picture",
                                tint = YtBlue,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = if (pendingPhotoUri == null) "Add Picture" else "Change Picture",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            // Selected Photo Preview
            if (!pendingPhotoUri.isNullOrBlank()) {
                val photoRequest = remember(pendingPhotoUri, context) {
                    ImageRequest.Builder(context).data(pendingPhotoUri).build()
                }
                GlassSurface(
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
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
                                .size(36.dp)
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
            }

            // Free Google Image Search Card ("Search by Absolute Magin")
            GlassSurface(
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(14.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        GoogleGLogo(size = 18.dp)
                        Text(
                            text = "Free Image Search for Memories",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        OutlinedTextField(
                            value = imageSearchQuery,
                            onValueChange = { imageSearchQuery = it },
                            placeholder = { Text("Search images (recipes, art, places)…") },
                            singleLine = true,
                            leadingIcon = { GoogleGLogo(size = 16.dp) },
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(
                                onSearch = {
                                    activeImageSearchSheetQuery = imageSearchQuery.ifBlank {
                                        captureText.take(48).ifBlank { "inspiration photography" }
                                    }
                                }
                            ),
                            shape = RoundedCornerShape(24.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("add_free_image_search_input")
                        )
                        Button(
                            onClick = {
                                activeImageSearchSheetQuery = imageSearchQuery.ifBlank {
                                    captureText.take(48).ifBlank { "inspiration photography" }
                                }
                            },
                            shape = RoundedCornerShape(16.dp),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 14.dp),
                            modifier = Modifier.testTag("add_free_image_search_btn")
                        ) {
                            Icon(Icons.Rounded.ImageSearch, contentDescription = "Search images", modifier = Modifier.size(18.dp))
                        }
                    }

                    // Faint "Search by Absolute Magin" caption with tiny Google mark
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        modifier = Modifier.padding(start = 4.dp)
                    ) {
                        GoogleGLogo(size = 11.dp)
                        Text(
                            text = "Search by Absolute Magin",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.58f)
                        )
                    }
                }
            }

            // Writing / Memory Input
            OutlinedTextField(
                value = captureText,
                onValueChange = onTextChange,
                label = { Text("Write a memory, thought, or recipe…") },
                placeholder = { Text("e.g. Grandma's slow-roasted tomato garlic soup, or remember concert tickets Friday at 7pm") },
                minLines = 3,
                maxLines = 7,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(composerFocusRequester)
                    .testTag("add_memory_text_input")
            )

            // Optional YouTube Link Attachment
            if (showYouTubeField) {
                OutlinedTextField(
                    value = youtubeInput,
                    onValueChange = {
                        youtubeInput = it
                        onYouTubeUrlChange(it)
                    },
                    label = { Text("YouTube Video or @Channel Link (optional)") },
                    placeholder = { Text("https://youtu.be/... or youtube.com/@handle") },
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

            // Self-Reminder Picker Row
            GlassSurface(
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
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
                            Icon(
                                imageVector = Icons.Rounded.NotificationsActive,
                                contentDescription = null,
                                tint = YtRed,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Self-Reminder",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        if (pendingReminderMillis != null) {
                            Text(
                                text = TimeUtils.formatReminderRelative(pendingReminderMillis),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (pendingReminderMillis != null) {
                            FilterChip(
                                selected = true,
                                onClick = { onSelectReminderPreset(null) },
                                label = { Text("Clear (${TimeUtils.formatReminderRelative(pendingReminderMillis)})") },
                                trailingIcon = {
                                    Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(14.dp))
                                }
                            )
                        } else {
                            ReminderPreset.entries.forEach { preset ->
                                FilterChip(
                                    selected = false,
                                    onClick = { onSelectReminderPreset(preset) },
                                    label = { Text(preset.label) },
                                    leadingIcon = {
                                        Icon(Icons.Rounded.Schedule, contentDescription = null, modifier = Modifier.size(15.dp))
                                    }
                                )
                            }
                        }
                        FilterChip(
                            selected = false,
                            onClick = { showReminderDialog = true },
                            label = { Text("Pick Date & Time") },
                            leadingIcon = {
                                Icon(Icons.Rounded.NotificationsActive, contentDescription = null, modifier = Modifier.size(15.dp))
                            }
                        )
                    }
                }
            }

            // Album / Space Selector Row
            GlassSurface(
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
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
                            Icon(
                                imageVector = Icons.Rounded.FolderShared,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Album / Space",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Text(
                            text = pendingSpace?.name ?: "Personal",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = pendingSpace == null,
                            onClick = { onSelectSpace(null) },
                            label = { Text("Personal") },
                            modifier = Modifier.testTag("add_space_personal_chip")
                        )
                        spaces.forEach { space ->
                            FilterChip(
                                selected = pendingSpace?.id == space.id,
                                onClick = {
                                    onSelectSpace(if (pendingSpace?.id == space.id) null else space)
                                },
                                label = { Text(space.name) }
                            )
                        }
                        FilterChip(
                            selected = false,
                            onClick = { showCreateSpaceDialog = true },
                            label = { Text("New Album") },
                            leadingIcon = {
                                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(15.dp))
                            },
                            modifier = Modifier.testTag("add_space_new_chip")
                        )
                    }
                }
            }

            // Local AI Toggle + Live Preview
            GlassSurface(
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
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
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Column {
                                Text(
                                    text = "Local AI Tips & Auto-Tagging",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "100% offline • No API key needed",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Switch(
                            checked = aiAutoOrganizeEnabled,
                            onCheckedChange = { onToggleAi() }
                        )
                    }

                    if (livePreview != null) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "AI Preview • ${livePreview.category.displayName}",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = YtEmerald
                                )
                                Text(
                                    text = livePreview.aiNote,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                if (livePreview.tags.isNotEmpty()) {
                                    Text(
                                        text = livePreview.tags.joinToString(" ") { "#$it" },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Quick Actions: Attach YouTube Link, Fact Check
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                if (!showYouTubeField) {
                    FilterChip(
                        selected = false,
                        onClick = { showYouTubeField = true },
                        label = { Text("Attach YouTube") },
                        leadingIcon = {
                            Icon(Icons.Rounded.PlayCircle, contentDescription = null, tint = YtRed, modifier = Modifier.size(16.dp))
                        }
                    )
                }
                OutlinedButton(
                    onClick = {
                        WebSearchUtils.openFactCheck(context, captureText.ifBlank { "fact check" }, settings.searchEngine)
                    },
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Icon(Icons.Rounded.FactCheck, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Fact Check")
                }
            }

            // Save Button
            Button(
                onClick = onSaveMemory,
                enabled = canSave,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = Color.White
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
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

            // Trending Local AI Suggestions
            if (settings.aiTrendingSuggestions && trendingSuggestions.isNotEmpty()) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.padding(top = 6.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Trending Local AI Suggestions",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        trendingSuggestions.forEach { suggestion ->
                            GlassSurface(
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier
                                    .width(248.dp)
                                    .testTag("trending_suggestion_${suggestion.id}")
                            ) {
                                Column(
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.padding(14.dp)
                                ) {
                                    Surface(
                                        color = MaterialTheme.colorScheme.primaryContainer,
                                        shape = RoundedCornerShape(8.dp)
                                    ) {
                                        Text(
                                            text = suggestion.badge,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }

                                    Text(
                                        text = suggestion.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = suggestion.body,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 3,
                                        overflow = TextOverflow.Ellipsis
                                    )

                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Button(
                                            onClick = { onApplyTrendingSuggestion(suggestion) },
                                            shape = RoundedCornerShape(10.dp),
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text("Use", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                                        }
                                        OutlinedButton(
                                            onClick = { activeImageSearchSheetQuery = suggestion.imageQuery },
                                            shape = RoundedCornerShape(10.dp),
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(14.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Images", style = MaterialTheme.typography.labelSmall)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(24.dp))
        }
    }

    if (showReminderDialog) {
        ReminderPickerDialog(
            initialMillis = pendingReminderMillis,
            onSelectMillis = onSelectReminderMillis,
            onDismiss = { showReminderDialog = false }
        )
    }

    if (showCreateSpaceDialog) {
        CreateSpaceDialog(
            onCreate = { name, description, accent, category, collaboratorUid ->
                onCreateSpace(name, description, accent, category, collaboratorUid)
                showCreateSpaceDialog = false
            },
            onDismiss = { showCreateSpaceDialog = false }
        )
    }

    activeImageSearchSheetQuery?.let { query ->
        GoogleImageSearchSheet(
            initialQuery = query,
            searchEngine = settings.searchEngine,
            onAttachReferenceToMemory = { searchedQuery, pageUrl ->
                val noteAppend = buildString {
                    if (captureText.isNotBlank()) {
                        append(captureText.trim())
                        append("\n\n")
                    }
                    append("Image reference: $searchedQuery")
                    if (!pageUrl.isNullOrBlank()) {
                        append("\n$pageUrl")
                    }
                }
                onTextChange(noteAppend)
            },
            onDismiss = { activeImageSearchSheetQuery = null }
        )
    }
}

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
