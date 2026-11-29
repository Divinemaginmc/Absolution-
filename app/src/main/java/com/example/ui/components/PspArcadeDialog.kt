package com.example.ui.components

import android.content.Context
import android.content.Intent
import android.net.Uri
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.MainActivity
import com.example.data.PspFpsPreset
import com.example.data.PspGameEntry
import com.example.data.PspStorageMode
import com.example.data.PspVaultStore
import com.example.ui.theme.IchigoCyan
import com.example.ui.theme.ObsidianCanvas
import com.example.ui.theme.ObsidianMemoryAmber
import com.example.ui.theme.ObsidianMutedText
import com.example.ui.theme.ObsidianPrimaryText
import com.example.ui.theme.YtEmerald
import com.example.ui.theme.YtRed
import com.example.util.TimeUtils
import com.example.util.triggerHapticPulse
import com.example.util.BitmapStudioUtils
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File

private val PspChromeBorder = Brush.linearGradient(
    listOf(
        Color.White.copy(alpha = 0.56f),
        Color(0xFF64748B).copy(alpha = 0.30f),
        IchigoCyan.copy(alpha = 0.50f)
    )
)

private val PPSSPP_PACKAGES = listOf("org.ppsspp.ppsspp", "org.ppsspp.ppssppgold")

private fun findInstalledPpssppPackage(context: Context): String? {
    val pm = context.packageManager
    for (pkg in PPSSPP_PACKAGES) {
        val installed = runCatching {
            pm.getPackageInfo(pkg, 0)
            true
        }.getOrDefault(false)
        if (installed) return pkg
    }
    return null
}

private fun launchGameInNativePpsspp(
    context: Context,
    game: PspGameEntry
): Boolean {
    if (MainActivity.launchEmbeddedPsp(context, game.uriOrPath)) {
        return true
    }
    val targetPackage = findInstalledPpssppPackage(context) ?: return false
    return runCatching {
        val uri: Uri = if (game.storageMode == PspStorageMode.COPY || game.uriOrPath.startsWith("/")) {
            val file = File(game.uriOrPath)
            if (!file.exists()) return false
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        } else {
            Uri.parse(game.uriOrPath)
        }

        val viewIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "*/*")
            setPackage(targetPackage)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        try {
            context.startActivity(viewIntent)
            true
        } catch (_: Exception) {
            val fallbackLaunch = context.packageManager.getLaunchIntentForPackage(targetPackage)?.apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (fallbackLaunch != null) {
                context.startActivity(fallbackLaunch)
                true
            } else {
                false
            }
        }
    }.getOrDefault(false)
}

@Composable
fun PspArcadeDialog(
    onShowToast: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current
    val vaultStore = remember(context) { PspVaultStore(context.applicationContext) }

    val games by vaultStore.gamesFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val storageMode by vaultStore.storageModeFlow.collectAsStateWithLifecycle(initialValue = PspStorageMode.LINK)

    var installedPackage by remember { mutableStateOf(findInstalledPpssppPackage(context)) }
    var isImporting by remember { mutableStateOf(false) }
    var showSetupModal by remember { mutableStateOf(false) }
    var setupInitialPreset by remember { mutableStateOf(PspFpsPreset.HEAVY_3D_60FPS) }
    var activeWebGame by remember { mutableStateOf<PspGameEntry?>(null) }
    var editingGame by remember { mutableStateOf<PspGameEntry?>(null) }
    var coverTargetGame by remember { mutableStateOf<PspGameEntry?>(null) }
    var localToast by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(localToast) {
        if (!localToast.isNullOrBlank()) {
            delay(2400)
            localToast = null
        }
    }

    fun emitToast(msg: String) {
        localToast = msg
        onShowToast(msg)
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                installedPackage = findInstalledPpssppPackage(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val romPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            isImporting = true
            scope.launch {
                vaultStore.importRomFromUri(uri, storageMode)
                    .onSuccess { entry ->
                        emitToast("UMD Loaded: ${entry.fileName}")
                    }
                    .onFailure { err ->
                        emitToast(err.localizedMessage ?: "Pick a valid .ISO, .CSO, or .PBP file")
                    }
                isImporting = false
            }
        }
    }

    val coverPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        val target = coverTargetGame
        coverTargetGame = null
        if (uri != null && target != null) {
            scope.launch {
                val persistedCover = BitmapStudioUtils.compressImageToVaultWebP(
                    context = context,
                    sourceUri = uri.toString(),
                    maxDimension = 720,
                    quality = 85
                ) ?: uri.toString()
                vaultStore.updateGame(target.copy(coverArtUri = persistedCover))
                emitToast("Saved custom UMD cover art")
            }
        }
    }

    fun bootNative(game: PspGameEntry) {
        scope.launch { vaultStore.markPlayed(game.id) }
        val ok = launchGameInNativePpsspp(context, game)
        if (ok) {
            emitToast("Booting ${game.title} in PPSSPP")
        } else {
            installedPackage = findInstalledPpssppPackage(context)
            emitToast("PPSSPP not installed — open Get PPSSPP APK")
            setupInitialPreset = game.fpsPreset
            showSetupModal = true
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
                editingGame != null -> editingGame = null
                activeWebGame != null -> activeWebGame = null
                showSetupModal -> showSetupModal = false
                else -> onDismiss()
            }
        }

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
                // Header with Get PPSSPP APK button & Live Engine Pill
                Surface(
                    color = Color(0xFF101420).copy(alpha = 0.94f),
                    border = BorderStroke(1.dp, PspChromeBorder),
                    shape = RoundedCornerShape(bottomStart = 20.dp, bottomEnd = 20.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            IconButton(
                                onClick = onDismiss,
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("psp_close_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                    contentDescription = "Back",
                                    tint = ObsidianPrimaryText
                                )
                            }

                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "PSP ARCADE // UMD VAULT",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.ExtraBold,
                                    letterSpacing = 0.8.sp,
                                    color = ObsidianPrimaryText
                                )
                                Text(
                                    text = "${games.size} Manual ROMs • Native & Web Deck",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ObsidianMutedText
                                )
                            }

                            Surface(
                                onClick = {
                                    triggerHapticPulse(context, 14L)
                                    showSetupModal = true
                                },
                                shape = RoundedCornerShape(50),
                                color = IchigoCyan.copy(alpha = 0.18f),
                                border = BorderStroke(1.dp, IchigoCyan.copy(alpha = 0.72f)),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("psp_get_apk_pill_btn")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.padding(horizontal = 12.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Download,
                                        contentDescription = "Get PPSSPP APK",
                                        tint = IchigoCyan,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = "Get PPSSPP APK",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = IchigoCyan
                                    )
                                }
                            }
                        }

                        val embeddedReady = remember(context) { MainActivity.isEmbeddedPspAvailable(context) }
                        val isReady = embeddedReady || installedPackage != null
                        Surface(
                            onClick = {
                                triggerHapticPulse(context, 12L)
                                installedPackage = findInstalledPpssppPackage(context)
                                showSetupModal = true
                            },
                            shape = RoundedCornerShape(50),
                            color = if (isReady) YtEmerald.copy(alpha = 0.16f) else YtRed.copy(alpha = 0.16f),
                            border = BorderStroke(
                                1.dp,
                                if (isReady) YtEmerald.copy(alpha = 0.55f) else YtRed.copy(alpha = 0.55f)
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("psp_engine_status_pill")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                            ) {
                                Icon(
                                    imageVector = if (isReady) Icons.Rounded.SportsEsports else Icons.Rounded.Tune,
                                    contentDescription = null,
                                    tint = if (isReady) YtEmerald else YtRed,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = when {
                                        embeddedReady -> "Embedded PPSSPP Core: READY • Tap for FPS Presets"
                                        installedPackage != null -> {
                                            val flavor = if (installedPackage?.contains("gold") == true) "Gold" else "Native"
                                            "PPSSPP $flavor Engine: READY • Tap for FPS Presets"
                                        }
                                        else -> "PPSSPP Not Installed — Tap for APK Links & Config"
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isReady) YtEmerald else YtRed
                                )
                            }
                        }
                    }
                }

                // Storage Mode Selector + Import Button
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        PspStorageMode.entries.forEach { mode ->
                            val selected = storageMode == mode
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    triggerHapticPulse(context, 10L)
                                    scope.launch { vaultStore.setStorageMode(mode) }
                                },
                                label = {
                                    Text(
                                        text = mode.shortLabel,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                        maxLines = 1
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = IchigoCyan.copy(alpha = 0.22f),
                                    selectedLabelColor = IchigoCyan,
                                    containerColor = Color(0xFF141925),
                                    labelColor = ObsidianMutedText
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("psp_storage_mode_${mode.name}")
                            )
                        }
                    }

                    Button(
                        onClick = {
                            triggerHapticPulse(context, 16L)
                            romPickerLauncher.launch(arrayOf("*/*"))
                        },
                        enabled = !isImporting,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = IchigoCyan,
                            contentColor = Color.Black
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("psp_import_rom_btn")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (isImporting) "Importing UMD ROM..." else "Import PSP ROM (.ISO / .CSO / .PBP)",
                            fontWeight = FontWeight.ExtraBold
                        )
                    }

                    if (isImporting) {
                        LinearProgressIndicator(
                            color = IchigoCyan,
                            trackColor = Color(0xFF1B2333),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(4.dp))
                        )
                    }
                }

                LazyColumn(
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 92.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    if (games.isEmpty()) {
                        item(key = "psp_empty") {
                            PspEmptyVaultCard(
                                onImportClick = { romPickerLauncher.launch(arrayOf("*/*")) },
                                onOpenSetupClick = { showSetupModal = true }
                            )
                        }
                    }

                    items(games, key = { it.id }) { game ->
                        PspUmdGameCard(
                            game = game,
                            onPickCoverArt = {
                                coverTargetGame = game
                                coverPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            onEditCard = { editingGame = game },
                            onDeleteCard = {
                                scope.launch {
                                    vaultStore.deleteGame(game.id)
                                    emitToast("Removed ${game.title} from UMD Vault")
                                }
                            },
                            onCyclePreset = {
                                val presets = PspFpsPreset.entries
                                val next = presets[(presets.indexOf(game.fpsPreset) + 1) % presets.size]
                                scope.launch {
                                    vaultStore.updateGame(game.copy(fpsPreset = next))
                                    emitToast("Preset: ${next.shortBadge}")
                                }
                            },
                            onBootNative = {
                                triggerHapticPulse(context, 18L)
                                bootNative(game)
                            },
                            onPlayWeb = {
                                triggerHapticPulse(context, 12L)
                                scope.launch { vaultStore.markPlayed(game.id) }
                                activeWebGame = game
                            }
                        )
                    }
                }
            }

            PspChromeToastOverlay(
                message = localToast,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 24.dp, vertical = 20.dp)
            )
        }
    }

    if (showSetupModal) {
        PspGetApkConfigModal(
            initialPreset = setupInitialPreset,
            onShowLocalToast = { emitToast(it) },
            onDismiss = {
                showSetupModal = false
                installedPackage = findInstalledPpssppPackage(context)
            }
        )
    }

    activeWebGame?.let { target ->
        PspInAppWebPlayerModal(
            game = target,
            onBootNativeInstead = { bootNative(target) },
            onDismiss = { activeWebGame = null }
        )
    }

    editingGame?.let { target ->
        PspEditGameDialog(
            game = target,
            onSave = { updatedTitle, updatedPreset ->
                scope.launch {
                    vaultStore.updateGame(
                        target.copy(
                            title = updatedTitle.ifBlank { target.title },
                            fpsPreset = updatedPreset
                        )
                    )
                    emitToast("Saved UMD card")
                }
                editingGame = null
            },
            onDismiss = { editingGame = null }
        )
    }
}

@Composable
private fun PspEmptyVaultCard(
    onImportClick: () -> Unit,
    onOpenSetupClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = Color(0xFF121724),
        border = BorderStroke(1.dp, PspChromeBorder),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("psp_empty_state_card")
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(24.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = IchigoCyan.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, IchigoCyan.copy(alpha = 0.55f)),
                modifier = Modifier.size(60.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.SportsEsports,
                        contentDescription = null,
                        tint = IchigoCyan,
                        modifier = Modifier.size(30.dp)
                    )
                }
            }
            Text(
                text = "Your UMD Vault is Clean",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.ExtraBold,
                color = ObsidianPrimaryText
            )
            Text(
                text = "No dummy ISOs included. Add your own .iso, .cso, or .pbp PSP ROMs from Downloads or /PSP/GAME, customize UMD cover art, and launch in PPSSPP or In-App Web mode.",
                style = MaterialTheme.typography.bodySmall,
                color = ObsidianMutedText
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Button(
                    onClick = onImportClick,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = IchigoCyan,
                        contentColor = Color.Black
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                ) {
                    Text("Import ROM", fontWeight = FontWeight.ExtraBold)
                }
                OutlinedButton(
                    onClick = onOpenSetupClick,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.3f)),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                ) {
                    Text("Setup & Presets", color = ObsidianPrimaryText, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun PspUmdGameCard(
    game: PspGameEntry,
    onPickCoverArt: () -> Unit,
    onEditCard: () -> Unit,
    onDeleteCard: () -> Unit,
    onCyclePreset: () -> Unit,
    onBootNative: () -> Unit,
    onPlayWeb: () -> Unit
) {
    val context = LocalContext.current
    val lastPlayedLabel = remember(game.lastPlayedAtMillis) {
        game.lastPlayedAtMillis?.let { "Played ${TimeUtils.formatRelative(it)}" } ?: "Never played"
    }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = Color(0xFF131824),
        border = BorderStroke(1.dp, PspChromeBorder),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("psp_game_card_${game.id}")
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(14.dp)
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                // 3D Chrome UMD Disc Case Cover Art Slot
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color(0xFF0B101A),
                    border = BorderStroke(1.dp, PspChromeBorder),
                    modifier = Modifier
                        .size(width = 72.dp, height = 96.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable(onClick = onPickCoverArt)
                        .testTag("psp_cover_picker_${game.id}")
                ) {
                    if (!game.coverArtUri.isNullOrBlank()) {
                        val req = remember(game.coverArtUri, context) {
                            ImageRequest.Builder(context).data(game.coverArtUri).build()
                        }
                        AsyncImage(
                            model = req,
                            contentDescription = "${game.title} cover art",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                            modifier = Modifier.fillMaxSize().padding(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AddPhotoAlternate,
                                contentDescription = "Add UMD Cover Art",
                                tint = IchigoCyan,
                                modifier = Modifier.size(24.dp)
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "COVER",
                                fontSize = 9.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = ObsidianMutedText
                            )
                        }
                    }
                }

                Column(
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = game.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = ObsidianPrimaryText,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${game.fileName} • ${game.storageMode.shortLabel}",
                        style = MaterialTheme.typography.labelSmall,
                        color = ObsidianMutedText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Surface(
                            onClick = onCyclePreset,
                            shape = RoundedCornerShape(8.dp),
                            color = ObsidianMemoryAmber.copy(alpha = 0.16f),
                            border = BorderStroke(1.dp, ObsidianMemoryAmber.copy(alpha = 0.5f))
                        ) {
                            Text(
                                text = game.fpsPreset.shortBadge,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = ObsidianMemoryAmber,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                        Text(
                            text = lastPlayedLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = IchigoCyan.copy(alpha = 0.85f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    IconButton(
                        onClick = onEditCard,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("psp_edit_${game.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Edit,
                            contentDescription = "Edit UMD card",
                            tint = ObsidianPrimaryText,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(
                        onClick = onDeleteCard,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("psp_delete_${game.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "Delete UMD card",
                            tint = YtRed,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Button(
                    onClick = onBootNative,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = IchigoCyan,
                        contentColor = Color.Black
                    ),
                    modifier = Modifier
                        .weight(1.15f)
                        .height(48.dp)
                        .testTag("psp_boot_native_${game.id}")
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(5.dp))
                    Text("▶ PLAY IN-APP", fontWeight = FontWeight.ExtraBold, maxLines = 1, fontSize = 12.sp)
                }

                OutlinedButton(
                    onClick = onPlayWeb,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.32f)),
                    modifier = Modifier
                        .weight(0.95f)
                        .height(48.dp)
                        .testTag("psp_play_wasm_${game.id}")
                ) {
                    Icon(Icons.Rounded.Language, contentDescription = null, tint = ObsidianPrimaryText, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(5.dp))
                    Text("Play Web", color = ObsidianPrimaryText, fontWeight = FontWeight.Bold, maxLines = 1, fontSize = 12.sp)
                }
            }
        }
    }
}

@Composable
private fun PspEditGameDialog(
    game: PspGameEntry,
    onSave: (title: String, preset: PspFpsPreset) -> Unit,
    onDismiss: () -> Unit
) {
    var titleInput by remember(game.id) { mutableStateOf(game.title) }
    var preset by remember(game.id) { mutableStateOf(game.fpsPreset) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF141926),
        titleContentColor = ObsidianPrimaryText,
        textContentColor = ObsidianPrimaryText,
        title = { Text("Edit UMD Card", fontWeight = FontWeight.ExtraBold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = titleInput,
                    onValueChange = { titleInput = it },
                    label = { Text("Game Title") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    text = "Per-Game FPS Preset Tag",
                    style = MaterialTheme.typography.labelMedium,
                    color = ObsidianMutedText
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(PspFpsPreset.entries) { candidate ->
                        FilterChip(
                            selected = candidate == preset,
                            onClick = { preset = candidate },
                            label = { Text(candidate.shortBadge) }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(titleInput.trim(), preset) },
                colors = ButtonDefaults.buttonColors(containerColor = IchigoCyan, contentColor = Color.Black)
            ) {
                Text("Save", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = ObsidianMutedText)
            }
        }
    )
}
