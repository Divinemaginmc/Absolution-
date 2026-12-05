package com.absolute.maginx.ui

import android.content.Intent
import android.net.Uri
import android.speech.RecognizerIntent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.CallSplit
import androidx.compose.material.icons.automirrored.outlined.InsertDriveFile
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.ThumbDown
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Photo
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SelectAll
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.outlined.StopCircle
import androidx.compose.material.icons.outlined.ThumbDown
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import coil.compose.AsyncImage
import com.absolute.maginx.MxViewModel
import com.absolute.maginx.ai.Persona
import com.absolute.maginx.ai.Personas
import com.absolute.maginx.ai.SlashCommand
import com.absolute.maginx.ai.SlashCommands
import com.absolute.maginx.data.ChatMsg
import com.absolute.maginx.util.Media
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(vm: MxViewModel, onMenu: () -> Unit, onVoice: () -> Unit, onImage: (String) -> Unit) {
    val ctx = LocalContext.current
    val thread = vm.current
    val messages = thread?.messages.orEmpty()
    val persona = Personas.byId(vm.currentPersonaId)
    var text by rememberSaveable { mutableStateOf("") }
    var showPlus by remember { mutableStateOf(false) }
    var showPersona by remember { mutableStateOf(false) }
    var showTopMenu by remember { mutableStateOf(false) }
    var searchOpen by rememberSaveable { mutableStateOf(false) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var camUri by remember { mutableStateOf<Uri?>(null) }

    LaunchedEffect(vm.draftInput) {
        if (vm.draftInput.isNotEmpty()) {
            text = vm.draftInput
            vm.draftInput = ""
        }
    }
    LaunchedEffect(vm.currentId) {
        if (vm.currentId == null) {
            searchOpen = false
            searchQuery = ""
        }
    }

    val speech = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        val said = r.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
        if (!said.isNullOrBlank()) text = if (text.isBlank()) said else "$text $said"
    }
    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) Media.importPhoto(ctx, uri, vm.store.photosDir)?.let { vm.pendingPhotos.add(it.absolutePath) }
    }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val u = camUri
        if (ok && u != null) Media.importPhoto(ctx, u, vm.store.photosDir)?.let { vm.pendingPhotos.add(it.absolutePath) }
    }
    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            Media.importFile(ctx, uri, vm.store.libraryDir)?.let { f ->
                if (Media.isImage(f.path)) vm.pendingPhotos.add(f.absolutePath) else vm.pendingFile = f
                vm.refreshLibrary()
            }
        }
    }

    Column(Modifier.fillMaxSize().background(Mx.Bg).windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))) {
        // ---------------------------------------------------------------- top bar
        Row(
            Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Pill(modifier = Modifier.testTag("menu_button"), onClick = onMenu) {
                Icon(Icons.Outlined.Menu, "Menu", tint = Mx.Text, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.weight(1f))
            Pill(modifier = Modifier.testTag("persona_pill"), onClick = { showPersona = true }) {
                Text(persona.emoji, fontSize = 14.sp)
                Text(persona.name, color = Mx.Text, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                Icon(Icons.Outlined.ExpandMore, null, tint = Mx.Sub, modifier = Modifier.size(18.dp))
            }
            Spacer(Modifier.weight(1f))
            if (messages.isNotEmpty()) {
                RoundIcon(
                    Icons.Outlined.Search,
                    "Search chat",
                    {
                        searchOpen = !searchOpen
                        if (!searchOpen) searchQuery = ""
                    },
                    bg = if (searchOpen) Mx.Pill else Color.Transparent
                )
            }
            RoundIcon(Icons.Outlined.EditNote, "New chat", { vm.newChat() }, bg = Color.Transparent)
            if (messages.isNotEmpty()) {
                Box {
                    RoundIcon(Icons.Outlined.MoreVert, "Chat options", { showTopMenu = true }, bg = Color.Transparent)
                    DropdownMenu(expanded = showTopMenu, onDismissRequest = { showTopMenu = false }, modifier = Modifier.background(Mx.Surface2)) {
                        DropdownMenuItem(
                            text = { Text("Export chat (.md)") },
                            leadingIcon = { Icon(Icons.Outlined.Share, null) },
                            onClick = {
                                showTopMenu = false
                                val md = vm.exportChatMarkdown()
                                if (md != null) Media.shareText(ctx, md)
                                else Toast.makeText(ctx, "Nothing to export yet.", Toast.LENGTH_SHORT).show()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(if (searchOpen) "Hide search" else "Find in chat") },
                            leadingIcon = { Icon(Icons.Outlined.Search, null) },
                            onClick = {
                                showTopMenu = false
                                searchOpen = !searchOpen
                                if (!searchOpen) searchQuery = ""
                            }
                        )
                    }
                }
            }
        }

        if (searchOpen && messages.isNotEmpty()) {
            val q = searchQuery.trim().lowercase()
            val hits = if (q.isEmpty()) messages.size else messages.count { it.text.lowercase().contains(q) }
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp).clip(RoundedCornerShape(50))
                    .background(Mx.Surface2).padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Outlined.Search, null, tint = Mx.Sub, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Box(Modifier.weight(1f)) {
                    if (searchQuery.isEmpty()) Text("Find in this chat…", color = Mx.Sub, fontSize = 14.sp)
                    BasicTextField(
                        searchQuery, { searchQuery = it }, singleLine = true,
                        textStyle = TextStyle(color = Mx.Text, fontSize = 14.sp),
                        cursorBrush = SolidColor(Mx.Blue),
                        modifier = Modifier.fillMaxWidth().testTag("in_chat_search_input")
                    )
                }
                if (q.isNotEmpty()) {
                    Text("$hits match${if (hits == 1) "" else "es"}", color = Mx.Sub, fontSize = 12.sp, modifier = Modifier.padding(end = 6.dp))
                }
                Icon(
                    Icons.Outlined.Close, "Close search", tint = Mx.Sub,
                    modifier = Modifier.size(20.dp).clickable { searchQuery = ""; searchOpen = false }
                )
            }
        }

        // ---------------------------------------------------------------- body
        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (messages.isEmpty()) {
                EmptyState(persona, vm.aboutName, vm.currentId) { prompt -> vm.send(prompt) }
            } else {
                MessageList(vm, messages, searchQuery, onImage)
            }
        }

        // ---------------------------------------------------------------- composer
        Composer(
            vm = vm,
            text = text,
            onText = { text = it },
            persona = persona,
            onPlus = { showPlus = true },
            onPersona = { showPersona = true },
            onMic = {
                val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                    .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    .putExtra(RecognizerIntent.EXTRA_PROMPT, "Talk to MAGIN X")
                runCatching { speech.launch(i) }
            },
            onSend = {
                vm.send(text)
                text = ""
            },
            onVoice = onVoice
        )
    }

    if (showPlus) {
        ModalBottomSheet(onDismissRequest = { showPlus = false }, sheetState = rememberModalBottomSheetState(), containerColor = Mx.Surface) {
            PlusSheet(
                vm = vm,
                onCamera = {
                    showPlus = false
                    val f = File(vm.store.photosDir, "cam_${System.currentTimeMillis()}.jpg")
                    val u = runCatching { FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f) }.getOrNull()
                    if (u != null) {
                        camUri = u
                        runCatching { camera.launch(u) }
                    } else {
                        Toast.makeText(ctx, "Camera not available", Toast.LENGTH_SHORT).show()
                    }
                },
                onPhotos = { showPlus = false; photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                onFiles = { showPlus = false; filePicker.launch("*/*") },
                onPersona = { showPlus = false; showPersona = true },
                onDone = { showPlus = false }
            )
        }
    }
    if (showPersona) {
        ModalBottomSheet(onDismissRequest = { showPersona = false }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = Mx.Surface) {
            PersonaSheet(selected = persona.id, heat = vm.heat, onHeat = { vm.setHeatPref(it) }) { id ->
                vm.setPersona(id)
                showPersona = false
            }
        }
    }
}

private fun greetingFor(personaId: String, name: String): String {
    val n = name.trim().substringBefore(' ')
    val hey = if (n.isNotBlank()) "Hey $n" else "Hey"
    val options = when (personaId) {
        "psychology" -> listOf("What would you like to understand about the mind today?", "Ask me anything about psychology.", "$hey. Which part of human behaviour are we exploring?")
        "roast" -> listOf("Who are we roasting today? 🔥", "$hey. Name the target. 😏", "Give me a name and one detail. I'll cook. 🔥")
        "learning" -> listOf("What do you want to learn today? 🎓", "$hey! Pick a topic, I'll make it click.")
        "coder" -> listOf("What are we building? 💻", "$hey. Paste the bug, let's squash it.")
        "story" -> listOf("Once upon a time… you tell me. 📖", "What world are we creating today?")
        else -> listOf(
            "$hey 👋 what are we getting into today?",
            "$hey! What's on your mind?",
            "What's good${if (n.isNotBlank()) ", $n" else ""}? ✨",
            "$hey, tell me everything. 😄",
            "Ready when you are${if (n.isNotBlank()) ", $n" else ""}. 🚀"
        )
    }
    return options.random()
}

@Composable
private fun EmptyState(persona: Persona, name: String, chatKey: String?, onPick: (String) -> Unit) {
    val greeting = remember(persona.id, chatKey, name) { greetingFor(persona.id, name) }
    val picks = remember(persona.id, chatKey) { persona.suggestions.shuffled().take(3) }
    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
        Column(Modifier.weight(1f).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            MxOrb(54.dp, glow = true)
            Spacer(Modifier.height(16.dp))
            Text(greeting, color = Mx.Text, fontSize = 26.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
            if (persona.id != "default") {
                Spacer(Modifier.height(6.dp))
                Text("${persona.emoji}  ${persona.name} · ${persona.tagline}", color = Mx.Sub, fontSize = 14.sp, textAlign = TextAlign.Center)
            }
            if (persona.id == "psychology") {
                Spacer(Modifier.height(10.dp))
                Text(
                    "Not a therapist. In a crisis, call your local emergency number.",
                    color = Mx.Faint, fontSize = 12.sp, textAlign = TextAlign.Center
                )
            }
        }
        Column(Modifier.padding(bottom = 8.dp)) {
            picks.forEach { (emoji, prompt) ->
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable { onPick(prompt) }.padding(horizontal = 6.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(emoji, fontSize = 18.sp)
                    Spacer(Modifier.size(14.dp))
                    Text(prompt, color = Mx.Text, fontSize = 16.sp)
                }
            }
        }
    }
}

@Composable
private fun MessageList(vm: MxViewModel, messages: List<ChatMsg>, searchQuery: String, onImage: (String) -> Unit) {
    val state = rememberLazyListState()
    val q = searchQuery.trim().lowercase()
    val shown = if (q.isEmpty()) messages else messages.filter { it.text.lowercase().contains(q) }
    val lastLen = messages.lastOrNull()?.text?.length ?: 0
    LaunchedEffect(messages.size, lastLen / 80, q) {
        if (q.isEmpty() && messages.isNotEmpty()) state.animateScrollToItem(messages.size - 1, scrollOffset = 100_000)
    }
    val lastAssistantId = messages.lastOrNull { it.role == "assistant" }?.id
    if (shown.isEmpty()) {
        Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            Text("No messages match \"$searchQuery\".", color = Mx.Sub, fontSize = 15.sp, textAlign = TextAlign.Center)
        }
        return
    }
    LazyColumn(
        state = state,
        modifier = Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        items(shown, key = { it.id }) { m ->
            if (m.role == "user") UserBubble(vm, m, onImage)
            else AssistantMessage(vm, m, isLast = m.id == lastAssistantId, onImage = onImage)
        }
    }
}

/** User message. Long-press: Copy / Select text / Edit message / Share prompt. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun UserBubble(vm: MxViewModel, m: ChatMsg, onImage: (String) -> Unit) {
    val ctx = LocalContext.current
    val clip = LocalClipboardManager.current
    var menu by remember { mutableStateOf(false) }
    var selecting by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.End) {
        if (m.images.isNotEmpty()) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                m.images.forEach { p ->
                    AsyncImage(
                        model = File(p), contentDescription = null, contentScale = ContentScale.Crop,
                        modifier = Modifier.size(120.dp).clip(RoundedCornerShape(16.dp)).clickable { onImage(p) }
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
        }
        if (m.fileName != null) {
            FileChip(m.fileName)
            Spacer(Modifier.height(6.dp))
        }
        if (m.text.isNotBlank()) {
            Box {
                Text(
                    m.text,
                    color = Mx.Text,
                    fontSize = 16.sp,
                    lineHeight = 23.sp,
                    modifier = Modifier.widthIn(max = 300.dp).clip(RoundedCornerShape(22.dp)).background(Mx.UserBubble)
                        .combinedClickable(onClick = {}, onLongClick = { menu = true })
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                )
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }, modifier = Modifier.background(Mx.Surface2)) {
                    DropdownMenuItem(text = { Text("Copy") }, leadingIcon = { Icon(Icons.Outlined.ContentCopy, null) }, onClick = { menu = false; clip.setText(AnnotatedString(m.text)) })
                    DropdownMenuItem(text = { Text("Select text") }, leadingIcon = { Icon(Icons.Outlined.SelectAll, null) }, onClick = { menu = false; selecting = true })
                    DropdownMenuItem(
                        text = { Text("Edit message") }, leadingIcon = { Icon(Icons.Outlined.Edit, null) },
                        enabled = !vm.streaming, onClick = { menu = false; editing = true }
                    )
                    DropdownMenuItem(text = { Text("Share prompt") }, leadingIcon = { Icon(Icons.Outlined.Share, null) }, onClick = { menu = false; Media.shareText(ctx, m.text) })
                }
            }
        }
    }
    if (selecting) {
        AlertDialog(
            onDismissRequest = { selecting = false },
            containerColor = Mx.Surface2,
            title = { Text("Select text", color = Mx.Text) },
            text = { SelectionContainer { Text(m.text, color = Mx.Text, fontSize = 16.sp, modifier = Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) } },
            confirmButton = { TextButton(onClick = { selecting = false }) { Text("Done") } }
        )
    }
    if (editing) {
        var draft by remember(m.id) { mutableStateOf(m.text) }
        AlertDialog(
            onDismissRequest = { editing = false },
            containerColor = Mx.Surface2,
            title = { Text("Edit message", color = Mx.Text) },
            text = {
                Column {
                    MxField(draft, { draft = it }, "Message", minLines = 3)
                    Spacer(Modifier.height(6.dp))
                    Text("Messages after this one will be replaced by the new answer.", color = Mx.Sub, fontSize = 12.sp)
                }
            },
            confirmButton = { TextButton(onClick = { editing = false; vm.editAndResend(m.id, draft) }, enabled = draft.isNotBlank()) { Text("Send") } },
            dismissButton = { TextButton(onClick = { editing = false }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun FileChip(name: String, onRemove: (() -> Unit)? = null) {
    Row(
        Modifier.clip(RoundedCornerShape(14.dp)).background(Mx.Surface2).padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(32.dp).clip(RoundedCornerShape(8.dp)).background(Color(0xFFE5484D)), contentAlignment = Alignment.Center) {
            Icon(Icons.AutoMirrored.Outlined.InsertDriveFile, null, tint = Color.White, modifier = Modifier.size(18.dp))
        }
        Spacer(Modifier.size(10.dp))
        Text(name, color = Mx.Text, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 180.dp))
        if (onRemove != null) {
            Spacer(Modifier.size(6.dp))
            Icon(Icons.Outlined.Close, "Remove", tint = Mx.Sub, modifier = Modifier.size(18.dp).clickable(onClick = onRemove))
        }
    }
}

@Composable
private fun AssistantMessage(vm: MxViewModel, m: ChatMsg, isLast: Boolean, onImage: (String) -> Unit) {
    val ctx = LocalContext.current
    val clip = LocalClipboardManager.current
    val uri = LocalUriHandler.current
    val live = isLast && vm.streaming
    var showThink by remember { mutableStateOf(false) }
    var more by remember { mutableStateOf(false) }
    var reporting by remember { mutableStateOf(false) }
    var quick by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxWidth()) {
        if (m.reasoning.isNotBlank()) {
            Row(
                Modifier.clip(RoundedCornerShape(10.dp)).clickable { showThink = !showThink }.padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Outlined.Lightbulb, null, tint = Mx.Sub, modifier = Modifier.size(16.dp))
                Spacer(Modifier.size(6.dp))
                Text(if (live && m.text.isEmpty()) "Thinking…" else "Reasoned", color = Mx.Sub, fontSize = 14.sp)
                Icon(if (showThink) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore, null, tint = Mx.Sub, modifier = Modifier.size(18.dp))
            }
            if (showThink) {
                Text(
                    m.reasoning, color = Mx.Sub, fontSize = 14.sp, lineHeight = 20.sp,
                    modifier = Modifier.padding(start = 8.dp, top = 4.dp, bottom = 8.dp)
                )
            }
        }
        if (m.memoryNote != null) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 6.dp)) {
                Icon(Icons.Outlined.Check, null, tint = Mx.Sub, modifier = Modifier.size(14.dp))
                Spacer(Modifier.size(4.dp))
                Text(m.memoryNote, color = Mx.Sub, fontSize = 13.sp)
            }
        }
        if (m.text.isEmpty() && live) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                PulseDot()
                if (vm.status.isNotBlank()) {
                    Spacer(Modifier.size(10.dp))
                    Text(vm.status, color = Mx.Sub, fontSize = 14.sp)
                }
            }
        } else {
            Markdown(m.text)
        }
        if (m.crisis && !live) {
            Spacer(Modifier.height(12.dp))
            CrisisCard()
        }
        m.images.forEach { p ->
            Spacer(Modifier.height(10.dp))
            AsyncImage(
                model = File(p), contentDescription = null, contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp).clip(RoundedCornerShape(18.dp)).clickable { onImage(p) }
            )
        }
        if (m.sources.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                m.sources.forEachIndexed { i, s ->
                    Row(
                        Modifier.clip(RoundedCornerShape(50)).background(Mx.Surface2).clickable { runCatching { uri.openUri(s.url) } }
                            .padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("${i + 1}", color = Mx.Sub, fontSize = 12.sp)
                        Spacer(Modifier.size(6.dp))
                        Text(s.title, color = Mx.Text, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 160.dp))
                    }
                }
            }
        }
        if (m.error && isLast && !vm.streaming) {
            Spacer(Modifier.height(10.dp))
            Row(
                Modifier.clip(RoundedCornerShape(50)).background(Color.White).clickable { vm.regenerate() }.padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Outlined.Refresh, null, tint = Color.Black, modifier = Modifier.size(18.dp))
                Spacer(Modifier.size(6.dp))
                Text("Retry", color = Color.Black, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            }
        }
        if (!live && m.text.isNotBlank() && !m.error) {
            Spacer(Modifier.height(6.dp))
            val speakingThis = vm.speaker.speaking
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SmallAction(Icons.Outlined.ContentCopy, "Copy") { clip.setText(AnnotatedString(m.text)) }
                SmallAction(
                    if (speakingThis) Icons.Outlined.StopCircle else Icons.AutoMirrored.Outlined.VolumeUp,
                    if (speakingThis) "Stop reading" else "Read aloud",
                    tint = if (speakingThis) Mx.Blue else Mx.Sub
                ) { if (vm.speaker.isSpeaking()) vm.speaker.stop() else vm.speaker.speak(m.text) }
                SmallAction(if (m.rating == 1) Icons.Filled.ThumbUp else Icons.Outlined.ThumbUp, "Good", tint = if (m.rating == 1) Mx.Blue else Mx.Sub) { vm.rate(m.id, 1) }
                SmallAction(if (m.rating == -1) Icons.Filled.ThumbDown else Icons.Outlined.ThumbDown, "Bad") { vm.rate(m.id, -1) }
                SmallAction(
                    if (m.bookmarked) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
                    if (m.bookmarked) "Saved" else "Save reply",
                    tint = if (m.bookmarked) Mx.Blue else Mx.Sub
                ) {
                    val wasSaved = m.bookmarked
                    vm.toggleBookmark(m.id)
                    Toast.makeText(ctx, if (wasSaved) "Removed from Saved replies" else "Saved to Saved replies", Toast.LENGTH_SHORT).show()
                }
                if (isLast) SmallAction(Icons.Outlined.Refresh, "Regenerate") { vm.regenerate() }
                SmallAction(Icons.Outlined.Share, "Share") {
                    val img = m.images.firstOrNull()
                    if (img != null) {
                        val f = File(img)
                        Media.share(ctx, f, Media.imageMime(f))
                    } else Media.shareText(ctx, m.text)
                }
                // Quick tasks on this answer: one tap sends the follow-up for you.
                Box {
                    SmallAction(Icons.Outlined.AutoAwesome, "Quick actions") { quick = true }
                    DropdownMenu(expanded = quick, onDismissRequest = { quick = false }, modifier = Modifier.background(Mx.Surface2)) {
                        QUICK_ACTIONS.forEach { (label, prompt) ->
                            DropdownMenuItem(
                                text = { Text(label) }, enabled = !vm.streaming,
                                onClick = { quick = false; vm.send(prompt) }
                            )
                        }
                    }
                }
                Box {
                    SmallAction(Icons.Outlined.MoreHoriz, "More") { more = true }
                    DropdownMenu(expanded = more, onDismissRequest = { more = false }, modifier = Modifier.background(Mx.Surface2)) {
                        DropdownMenuItem(
                            text = { Text("Branch in new chat") }, leadingIcon = { Icon(Icons.AutoMirrored.Outlined.CallSplit, null) },
                            onClick = { more = false; vm.branchFrom(m.id) }
                        )
                        DropdownMenuItem(
                            text = { Text("Retry") }, leadingIcon = { Icon(Icons.Outlined.Refresh, null) },
                            enabled = !vm.streaming, onClick = { more = false; vm.regenerateAt(m.id) }
                        )
                        DropdownMenuItem(
                            text = { Text("Search the web") }, leadingIcon = { Icon(Icons.Outlined.Language, null) },
                            enabled = !vm.streaming, onClick = { more = false; vm.regenerateAt(m.id, web = true) }
                        )
                        listOf("coder", "roast", "mentor", "psychology", "creative").forEach { pid ->
                            val p = Personas.byId(pid)
                            DropdownMenuItem(
                                text = { Text("Retry as ${p.emoji} ${p.name}") },
                                enabled = !vm.streaming,
                                onClick = { more = false; vm.regenerateAt(m.id, personaOverride = pid) }
                            )
                        }
                        DropdownMenuItem(
                            text = { Text("Report", color = Mx.Danger) }, leadingIcon = { Icon(Icons.Outlined.Flag, null, tint = Mx.Danger) },
                            onClick = { more = false; reporting = true }
                        )
                    }
                    if (reporting) ReportDialog(onDismiss = { reporting = false }, onSend = { reason -> vm.reportMessage(m.id, reason) })
                }
            }
            if (m.via.isNotBlank()) {
                Text(
                    m.via + if (m.ms > 0) " · ${"%.1f".format(m.ms / 1000.0)}s" else "",
                    color = Mx.Faint, fontSize = 11.sp, modifier = Modifier.padding(start = 8.dp)
                )
            }
        }
    }
}

/** Shown under a reply when the user's message looked like a crisis. Tapping a number opens the dialer. */
@Composable
private fun CrisisCard() {
    val ctx = LocalContext.current
    fun dial(number: String) {
        runCatching { ctx.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$number")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color(0xFF14233A)).padding(16.dp)
    ) {
        Text("You don't have to go through this alone 💙", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(4.dp))
        Text("Talk to a real person now. It's free and they're there for you.", color = Color(0xFFB9C7E0), fontSize = 13.sp)
        Spacer(Modifier.height(10.dp))
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val lines = if (java.util.Locale.getDefault().country == "JP") {
                listOf("Ambulance 119" to "119", "Yorisoi 0120-279-338" to "0120279338", "TELL Lifeline" to "0357740992")
            } else {
                listOf("Emergency 112" to "112", "Emergency 911" to "911")
            }
            lines.forEach { (label, num) ->
                Text(
                    "📞 $label", color = Color.Black, fontSize = 13.sp, fontWeight = FontWeight.Medium,
                    modifier = Modifier.clip(RoundedCornerShape(50)).background(Color.White).clickable { dial(num) }
                        .padding(horizontal = 12.dp, vertical = 7.dp)
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Text("Use your local emergency number. Free crisis lines for every country: findahelpline.com", color = Color(0xFF8FA0BF), fontSize = 12.sp,
            modifier = Modifier.clickable {
                runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://findahelpline.com")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            })
    }
}

@Composable
private fun SmallAction(icon: ImageVector, desc: String, tint: Color = Mx.Sub, onClick: () -> Unit) {
    Box(Modifier.size(width = 44.dp, height = 48.dp).clip(CircleShape).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(icon, desc, tint = tint, modifier = Modifier.size(19.dp))
    }
}

@Composable
fun PulseDot() {
    val t = rememberInfiniteTransition(label = "pulse")
    val a by t.animateFloat(0.35f, 1f, infiniteRepeatable(tween(650), RepeatMode.Reverse), label = "a")
    Box(Modifier.size(14.dp).alpha(a).clip(CircleShape).background(Mx.Text))
}

@Composable
private fun Composer(
    vm: MxViewModel,
    text: String,
    onText: (String) -> Unit,
    persona: Persona,
    onPlus: () -> Unit,
    onPersona: () -> Unit,
    onMic: () -> Unit,
    onSend: () -> Unit,
    onVoice: () -> Unit
) {
    val hasContent = text.isNotBlank() || vm.pendingPhotos.isNotEmpty() || vm.pendingFile != null
    val slashMatches = remember(text, vm.savedPrompts.size) { SlashCommands.match(text, vm.savedPrompts) }
    Column(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp)) {
        if (slashMatches.isNotEmpty()) {
            SlashPalette(
                items = slashMatches,
                onPick = { cmd ->
                    when (val a = cmd.action) {
                        SlashCommand.Action.ToggleWeb -> { vm.webToggle = !vm.webToggle; onText("") }
                        SlashCommand.Action.ToggleThink -> { vm.setDeepPref(!vm.deep); onText("") }
                        SlashCommand.Action.ToggleImage -> { vm.imageMode = !vm.imageMode; onText("") }
                        SlashCommand.Action.OpenVoice -> { onText(""); onVoice() }
                        SlashCommand.Action.NewChat -> { onText(""); vm.newChat() }
                        is SlashCommand.Action.SwitchPersona -> { vm.setPersona(a.personaId); onText(a.prefill) }
                        is SlashCommand.Action.InsertPrompt -> onText(a.prompt)
                    }
                }
            )
            Spacer(Modifier.height(6.dp))
        }
        // attachments
        if (vm.pendingPhotos.isNotEmpty() || vm.pendingFile != null) {
            Row(
                Modifier.horizontalScroll(rememberScrollState()).padding(start = 52.dp, bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                vm.pendingPhotos.forEach { p ->
                    Box {
                        AsyncImage(File(p), null, contentScale = ContentScale.Crop, modifier = Modifier.size(64.dp).clip(RoundedCornerShape(14.dp)))
                        Box(
                            Modifier.align(Alignment.TopEnd).padding(3.dp).size(22.dp).clip(CircleShape).background(Color.Black).clickable { vm.pendingPhotos.remove(p) },
                            contentAlignment = Alignment.Center
                        ) { Icon(Icons.Outlined.Close, "Remove", tint = Color.White, modifier = Modifier.size(14.dp)) }
                    }
                }
                vm.pendingFile?.let { f -> FileChip(f.name) { vm.pendingFile = null } }
            }
        }
        // mode chips (personality chip always visible)
        Row(
            Modifier.horizontalScroll(rememberScrollState()).padding(start = 52.dp, bottom = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            ModeChip("${persona.emoji} ${persona.name}", true, onPersona)
            val vibe = vm.current?.vibe.orEmpty()
            if (vibe.isNotBlank()) ModeChip("🎭 ${vibe.take(22)} ✕", true) { vm.clearVibe() }
            if (vm.webToggle) ModeChip("🌐 Search", true) { vm.webToggle = false }
            if (vm.imageMode) ModeChip("🎨 Image", true) { vm.imageMode = false }
            if (vm.deep) ModeChip("💡 Think longer", true) { vm.setDeepPref(false) }
        }
        Row(verticalAlignment = Alignment.Bottom) {
            RoundIcon(Icons.Outlined.Add, "Add", onPlus, size = 48.dp, bg = Mx.Surface2)
            Spacer(Modifier.size(8.dp))
            Row(
                Modifier.weight(1f).heightIn(min = 48.dp).clip(RoundedCornerShape(24.dp)).background(Mx.Surface2).padding(start = 16.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.weight(1f).padding(vertical = 11.dp)) {
                    if (text.isEmpty()) Text(if (vm.imageMode) "Describe an image" else "Ask MAGIN X or type /", color = Mx.Sub, fontSize = 16.sp)
                    BasicTextField(
                        value = text,
                        onValueChange = onText,
                        textStyle = TextStyle(color = Mx.Text, fontSize = 16.sp, lineHeight = 22.sp),
                        cursorBrush = SolidColor(Mx.Blue),
                        maxLines = 6,
                        modifier = Modifier.fillMaxWidth().testTag("chat_input")
                    )
                }
                Box(Modifier.size(44.dp).clip(CircleShape).clickable(onClick = onMic), contentAlignment = Alignment.Center) {
                    Icon(Icons.Outlined.Mic, "Dictate", tint = Mx.Text, modifier = Modifier.size(22.dp))
                }
            }
            Spacer(Modifier.size(8.dp))
            when {
                vm.streaming -> RoundIcon(Icons.Outlined.Stop, "Stop", { vm.stop() }, size = 48.dp, bg = Color.White, tint = Color.Black)
                hasContent -> RoundIcon(Icons.Outlined.ArrowUpward, "Send", onSend, size = 48.dp, bg = Color.White, tint = Color.Black)
                else -> RoundIcon(Icons.Outlined.GraphicEq, "Voice mode", onVoice, size = 48.dp, bg = Mx.Blue, tint = Color.White)
            }
        }
    }
}

@Composable
private fun SlashPalette(items: List<SlashCommand>, onPick: (SlashCommand) -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Mx.Surface)
            .border(1.dp, Mx.Line, RoundedCornerShape(18.dp)).heightIn(max = 220.dp)
            .verticalScroll(rememberScrollState()).padding(vertical = 4.dp)
    ) {
        items.forEach { cmd ->
            Row(
                Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp)
                    .clickable { onPick(cmd) }.padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(cmd.emoji, fontSize = 18.sp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(cmd.title, color = Mx.Text, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                    Text(cmd.subtitle, color = Mx.Sub, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Text(cmd.trigger, color = Mx.Blue, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            }
        }
    }
}

@Composable
private fun ModeChip(label: String, on: Boolean, onClick: () -> Unit) {
    Text(
        label,
        color = if (on) Color(0xFF9EC3FF) else Mx.Text,
        fontSize = 13.sp,
        modifier = Modifier.clip(RoundedCornerShape(50)).background(if (on) Color(0xFF16263F) else Mx.Surface2)
            .clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 6.dp)
    )
}

@Composable
private fun PlusSheet(
    vm: MxViewModel,
    onCamera: () -> Unit,
    onPhotos: () -> Unit,
    onFiles: () -> Unit,
    onPersona: () -> Unit,
    onDone: () -> Unit
) {
    Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 16.dp)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PlusTile(Icons.Outlined.CameraAlt, "Camera", Modifier.weight(1f), onCamera)
            PlusTile(Icons.Outlined.Photo, "Photos", Modifier.weight(1f), onPhotos)
            PlusTile(Icons.AutoMirrored.Outlined.InsertDriveFile, "Files", Modifier.weight(1f), onFiles)
        }
        Spacer(Modifier.height(10.dp))
        PlusRow(Icons.Outlined.Image, "Create image", "Turn words into pictures", vm.imageMode) { vm.imageMode = !vm.imageMode; onDone() }
        PlusRow(Icons.Outlined.Language, "Web search", "Look it up and cite sources", vm.webToggle) { vm.webToggle = !vm.webToggle; onDone() }
        PlusRow(Icons.Outlined.Lightbulb, "Think longer", "Deeper reasoning, slower", vm.deep) { vm.setDeepPref(!vm.deep); onDone() }
        PlusRow(Icons.Outlined.Psychology, "Personality", Personas.byId(vm.currentPersonaId).name, false, onPersona)
    }
}

@Composable
private fun PlusTile(icon: ImageVector, label: String, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier.clip(RoundedCornerShape(18.dp)).background(Mx.Surface2).clickable(onClick = onClick).padding(vertical = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(icon, null, tint = Mx.Text, modifier = Modifier.size(26.dp))
        Spacer(Modifier.height(8.dp))
        Text(label, color = Mx.Text, fontSize = 14.sp)
    }
}

@Composable
private fun PlusRow(icon: ImageVector, title: String, sub: String, on: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 20.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, null, tint = if (on) Mx.Blue else Mx.Text, modifier = Modifier.size(24.dp))
        Spacer(Modifier.size(16.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = if (on) Mx.Blue else Mx.Text, fontSize = 16.sp)
            Text(sub, color = Mx.Sub, fontSize = 13.sp)
        }
        if (on) Icon(Icons.Outlined.Check, null, tint = Mx.Blue, modifier = Modifier.size(20.dp))
    }
}

@Composable
fun PersonaSheet(selected: String, heat: String = "", onHeat: (String) -> Unit = {}, onPick: (String) -> Unit) {
    Column(Modifier.fillMaxWidth().navigationBarsPadding().verticalScroll(rememberScrollState()).padding(bottom = 16.dp)) {
        Row(Modifier.padding(horizontal = 20.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.AutoAwesome, null, tint = Mx.Text, modifier = Modifier.size(20.dp))
            Spacer(Modifier.size(8.dp))
            Text("Personality", color = Mx.Text, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
        }
        Text("Auto picks the best mode for every message. Choose any other mode to lock MAGIN X into it.", color = Mx.Sub, fontSize = 14.sp, modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp))
        Spacer(Modifier.height(6.dp))
        Personas.all.forEach { p ->
            val on = p.id == selected
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 3.dp).clip(RoundedCornerShape(16.dp))
                    .background(if (on) Mx.Surface2 else Color.Transparent).clickable { onPick(p.id) }.padding(horizontal = 12.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.size(40.dp).clip(CircleShape).background(Mx.Pill), contentAlignment = Alignment.Center) { Text(p.emoji, fontSize = 20.sp) }
                Spacer(Modifier.size(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(p.name, color = Mx.Text, fontSize = 16.sp, fontWeight = FontWeight.Medium)
                    Text(p.tagline, color = Mx.Sub, fontSize = 13.sp)
                    if (p.id == "psychology") Text("Supportive chat, not therapy or medical advice.", color = Mx.Faint, fontSize = 12.sp)
                    if (p.id == "auto") Text("Recommended · Psychology, Roast, Creative, Code, Study and more, on their own", color = Mx.Faint, fontSize = 12.sp)
                }
                if (on) Icon(Icons.Outlined.Check, null, tint = Mx.Blue, modifier = Modifier.size(22.dp))
            }
            if (p.id == "roast" && on && heat.isNotBlank()) {
                Row(Modifier.padding(start = 78.dp, top = 2.dp, bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("Mild" to "🌶", "Spicy" to "🌶🌶", "Savage" to "🌶🌶🌶").forEach { (level, chilli) ->
                        ModeChip("$chilli $level", heat == level) { onHeat(level) }
                    }
                }
            }
        }
    }
}

/** Quick tasks under every answer (label to the follow-up prompt it sends). */
val QUICK_ACTIONS: List<Pair<String, String>> = listOf(
    "📝 Summarize" to "Summarize your last answer in 5 short bullet points.",
    "✍️ Rewrite" to "Rewrite your last answer so it is clearer, tighter and better written. Keep every fact.",
    "🧒 Explain simply" to "Explain your last answer simply, like I'm 12, with one everyday example.",
    "🗾 Translate to Japanese" to "Translate your last answer into natural Japanese, then add romaji under each line.",
    "🌍 Translate to English" to "Translate your last answer into clear, natural English.",
    "💡 Brainstorm more" to "Brainstorm 10 more fresh ideas building on your last answer. Number them, one line each.",
    "📋 Make it a checklist" to "Turn your last answer into a step-by-step checklist I can follow.",
    "🧐 Second opinion" to "Act as a sharp, independent reviewer of your last answer. List any mistakes, weak points, missing risks " +
        "or better options, then give the corrected final verdict. Be honest even if the answer was mostly right.",
    "🎫 Split into tasks" to "Split your last answer into small, clear tasks (like tickets): title, what done looks like, and priority. Use a table."
)
