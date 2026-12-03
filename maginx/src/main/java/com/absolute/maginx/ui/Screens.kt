package com.absolute.maginx.ui

import android.widget.Toast
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.InsertDriveFile
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.Favorite
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.absolute.maginx.BuildConfig
import com.absolute.maginx.MxViewModel
import com.absolute.maginx.ai.Gateways
import com.absolute.maginx.ai.ImageGen
import com.absolute.maginx.ai.Personas
import com.absolute.maginx.util.Media
import java.io.File
import java.net.URLEncoder

/** All pages of the app (simple state navigation, no nav library). */
sealed class Page {
    object Home : Page()
    object Images : Page()
    object Library : Page()
    object Customize : Page()
    object Plugins : Page()
    object Explore : Page()
    object Projects : Page()
    data class ProjectDetail(val id: String) : Page()
    object Settings : Page()
    object Memory : Page()
    object Instructions : Page()
    object Personality : Page()
    object Connect : Page()
    object Voice : Page()
}

// =========================================================================== Images

private data class Style(val name: String, val prompt: String)

private val trending = listOf(
    Style("Anime portrait", "anime portrait, studio ghibli style, soft light"),
    Style("Cyberpunk Nairobi", "cyberpunk Nairobi skyline at night, neon, rain"),
    Style("Clay figure", "cute claymation figure, pastel background, 3d render"),
    Style("Oil painting", "classical oil painting, dramatic lighting, museum"),
    Style("Sticker", "die-cut sticker, bold outline, white border, vector"),
    Style("Pixel art", "16-bit pixel art scene, vibrant colours"),
    Style("Watercolor", "loose watercolor illustration, paper texture"),
    Style("Product shot", "premium product photo, studio light, reflections"),
    Style("Fantasy map", "hand-drawn fantasy world map, parchment"),
    Style("Cinematic", "cinematic film still, anamorphic, golden hour")
)

private val templates = listOf(
    Style("Profile picture", "stylish profile picture avatar of a confident person, gradient background"),
    Style("Logo", "minimal modern logo mark, flat vector, centered, white background"),
    Style("Phone wallpaper", "abstract liquid glass phone wallpaper, deep blue and purple"),
    Style("Birthday card", "colourful birthday card illustration with balloons and confetti"),
    Style("YouTube thumbnail", "bold YouTube thumbnail background, high contrast, dramatic"),
    Style("Poster", "retro concert poster, bold typography space, grain"),
    Style("Tattoo design", "fine line tattoo design, black ink on white"),
    Style("Interior", "cozy modern living room interior, warm light, plants")
)

private fun thumbUrl(prompt: String, seed: Int): String =
    "https://image.pollinations.ai/prompt/${URLEncoder.encode(prompt, "UTF-8")}?width=384&height=384&seed=$seed&nologo=true&model=flux"

@Composable
fun ImagesScreen(vm: MxViewModel, onBack: () -> Unit, onImage: (String) -> Unit) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var prompt by rememberSaveable { mutableStateOf("") }
    var aspect by remember { mutableStateOf(ImageGen.aspects[0]) }
    var lastPrompt by remember { mutableStateOf("") }
    val styles = if (tab == 0) trending else templates
    val mine = vm.library.filter { it.kind == "image" && it.name.startsWith("mx_") }

    Column(Modifier.fillMaxSize().background(Mx.Bg).imePadding()) {
        PageBar("Images", onBack)
        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(16.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (vm.imageBusy || vm.lastImage != null || vm.imageError != null) {
                item(span = { GridItemSpan(2) }) {
                    Box(Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(20.dp)).background(Mx.Surface), contentAlignment = Alignment.Center) {
                        when {
                            vm.imageBusy -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                CircularProgressIndicator(color = Mx.Blue)
                                Spacer(Modifier.height(12.dp))
                                Text("Creating image…", color = Mx.Sub)
                            }
                            vm.imageError != null -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(vm.imageError.orEmpty(), color = Mx.Sub, textAlign = TextAlign.Center, modifier = Modifier.padding(16.dp))
                                TextButton(onClick = { vm.generateImage(lastPrompt, aspect) }) { Text("Retry") }
                            }
                            else -> vm.lastImage?.let { p ->
                                AsyncImage(File(p), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize().clickable { onImage(p) })
                            }
                        }
                    }
                }
                if (vm.lastImage != null && !vm.imageBusy) {
                    item(span = { GridItemSpan(2) }) {
                        ImageActions(vm, vm.lastImage.orEmpty(), onRegenerate = { vm.generateImage(lastPrompt.ifBlank { prompt }, aspect) })
                    }
                }
            }
            item(span = { GridItemSpan(2) }) { TextTabs(listOf("Trending", "Templates"), tab, { tab = it }, Modifier.padding(start = 0.dp)) }
            items(styles, key = { it.name }) { s ->
                Box(
                    Modifier.fillMaxWidth().aspectRatio(0.8f).clip(RoundedCornerShape(18.dp)).background(Mx.Surface)
                        .clickable { prompt = if (prompt.isBlank()) s.prompt else "$prompt, ${s.prompt}" }
                ) {
                    AsyncImage(thumbUrl(s.prompt, s.name.length * 97), s.name, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xCC000000)))))
                    Text(s.name, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, modifier = Modifier.align(Alignment.BottomStart).padding(12.dp))
                }
            }
            if (mine.isNotEmpty()) {
                item(span = { GridItemSpan(2) }) { Text("My images", color = Mx.Sub, fontSize = 14.sp, modifier = Modifier.padding(top = 10.dp)) }
                items(mine, key = { it.path }) { it2 ->
                    AsyncImage(
                        File(it2.path), null, contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(16.dp)).clickable { onImage(it2.path) }
                    )
                }
            }
        }
        // composer
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 12.dp, vertical = 8.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(bottom = 8.dp)) {
                ImageGen.aspects.forEach { a -> Chip(a.label, a == aspect) { aspect = a } }
            }
            Row(verticalAlignment = Alignment.Bottom) {
                Box(
                    Modifier.weight(1f).clip(RoundedCornerShape(24.dp)).background(Mx.Surface2).padding(horizontal = 16.dp, vertical = 12.dp)
                ) {
                    if (prompt.isEmpty()) Text("Describe an image", color = Mx.Sub, fontSize = 16.sp)
                    BasicTextField(
                        prompt, { prompt = it }, maxLines = 4,
                        textStyle = TextStyle(color = Mx.Text, fontSize = 16.sp), cursorBrush = SolidColor(Mx.Blue),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Spacer(Modifier.width(8.dp))
                RoundIcon(
                    Icons.Outlined.ArrowUpward, "Create",
                    { if (prompt.isNotBlank()) { lastPrompt = prompt; vm.generateImage(prompt, aspect) } },
                    size = 46.dp, bg = if (prompt.isBlank()) Mx.Pill else Color.White, tint = if (prompt.isBlank()) Mx.Sub else Color.Black
                )
            }
        }
    }
}

@Composable
private fun ImageActions(vm: MxViewModel, path: String, onRegenerate: () -> Unit) {
    val ctx = LocalContext.current
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Chip("⬇ Download") {
            val ok = Media.saveToGallery(ctx, File(path))
            Toast.makeText(ctx, if (ok) "Saved to Pictures/MAGIN X" else "Saved in Library", Toast.LENGTH_SHORT).show()
        }
        Chip("↻ Regenerate", onClick = onRegenerate)
        Chip("Share") { Media.share(ctx, File(path), "image/jpeg") }
    }
}

// =========================================================================== Library

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun LibraryScreen(vm: MxViewModel, onBack: () -> Unit, onImage: (String) -> Unit, onAsk: () -> Unit) {
    val ctx = LocalContext.current
    var tab by rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { vm.refreshLibrary() }
    val favs = vm.store.favorites()
    val shown = when (tab) {
        0 -> vm.library.take(12)
        1 -> vm.library.filter { it.path in favs }
        else -> vm.library.toList()
    }
    Column(Modifier.fillMaxSize().background(Mx.Bg)) {
        PageBar("Library", onBack)
        TextTabs(listOf("Suggested", "Favorites", "All"), tab, { tab = it })
        Spacer(Modifier.height(12.dp))
        if (shown.isEmpty()) {
            Column(Modifier.fillMaxSize().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Icon(Icons.Outlined.Image, null, tint = Mx.Faint, modifier = Modifier.size(48.dp))
                Spacer(Modifier.height(12.dp))
                Text(
                    if (tab == 1) "Long-press anything to add it to Favorites." else "Images you create and files you upload will appear here.",
                    color = Mx.Sub, textAlign = TextAlign.Center
                )
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 24.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.navigationBarsPadding()
            ) {
                items(shown, key = { it.path }) { item ->
                    var menu by remember { mutableStateOf(false) }
                    Box(
                        Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(12.dp)).background(Mx.Surface)
                            .combinedClickable(
                                onClick = { if (item.kind == "image") onImage(item.path) else { vm.askAbout(item); onAsk() } },
                                onLongClick = { menu = true }
                            )
                    ) {
                        if (item.kind == "image") {
                            AsyncImage(File(item.path), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                        } else {
                            Column(Modifier.fillMaxSize().padding(10.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(Icons.AutoMirrored.Outlined.InsertDriveFile, null, tint = Mx.Sub, modifier = Modifier.size(30.dp))
                                Spacer(Modifier.height(6.dp))
                                Text(item.name, color = Mx.Text, fontSize = 11.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                            }
                        }
                        if (item.path in favs) {
                            Icon(Icons.Outlined.Favorite, null, tint = Color(0xFFFF5C7A), modifier = Modifier.align(Alignment.TopEnd).padding(6.dp).size(16.dp))
                        }
                        androidx.compose.material3.DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            androidx.compose.material3.DropdownMenuItem(
                                text = { Text(if (item.path in favs) "Remove favorite" else "Add to favorites") },
                                leadingIcon = { Icon(if (item.path in favs) Icons.Outlined.FavoriteBorder else Icons.Outlined.Favorite, null) },
                                onClick = { menu = false; vm.toggleFavorite(item.path) }
                            )
                            androidx.compose.material3.DropdownMenuItem(
                                text = { Text("Ask MAGIN X about it") },
                                leadingIcon = { Icon(Icons.Outlined.ChatBubbleOutline, null) },
                                onClick = { menu = false; vm.askAbout(item); onAsk() }
                            )
                            androidx.compose.material3.DropdownMenuItem(
                                text = { Text("Share") },
                                leadingIcon = { Icon(Icons.Outlined.Share, null) },
                                onClick = { menu = false; Media.share(ctx, File(item.path), if (item.kind == "image") "image/jpeg" else "*/*") }
                            )
                            androidx.compose.material3.DropdownMenuItem(
                                text = { Text("Delete", color = Mx.Danger) },
                                leadingIcon = { Icon(Icons.Outlined.Delete, null, tint = Mx.Danger) },
                                onClick = { menu = false; vm.deleteLibraryItem(item.path) }
                            )
                        }
                    }
                }
            }
        }
    }
}

// =========================================================================== Customize & friends

@Composable
fun CustomizeScreen(vm: MxViewModel, onBack: () -> Unit, go: (Page) -> Unit) {
    val persona = Personas.byId(vm.store.str("persona", "default"))
    Column(Modifier.fillMaxSize().background(Mx.Bg).verticalScroll(rememberScrollState())) {
        PageBar("Customize", onBack)
        Spacer(Modifier.height(8.dp))
        Group {
            ListRow(Icons.Outlined.Extension, "Plugins", "Web search, images, voice and more") { go(Page.Plugins) }
            RowDivider()
            ListRow(Icons.Outlined.Memory, "Memory", if (vm.memoryOn) "On · ${vm.memories.size} saved" else "Off") { go(Page.Memory) }
            RowDivider()
            ListRow(Icons.Outlined.Psychology, "Personality", "${persona.emoji} ${persona.name}") { go(Page.Personality) }
            RowDivider()
            ListRow(Icons.Outlined.Person, "Custom instructions", vm.aboutName.ifBlank { "Tell MAGIN X about you" }) { go(Page.Instructions) }
            RowDivider()
            ListRow(Icons.Outlined.Hub, "Connect", "AI engines & your own keys") { go(Page.Connect) }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
fun PersonalityScreen(vm: MxViewModel, onBack: () -> Unit) {
    var selected by remember { mutableStateOf(vm.store.str("persona", "default")) }
    Column(Modifier.fillMaxSize().background(Mx.Bg)) {
        PageBar("Personality", onBack)
        Text(
            "Default personality for new chats. You can also switch any time from the pill at the top or the chip above the composer.",
            color = Mx.Sub, fontSize = 14.sp, modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)
        )
        Box(Modifier.weight(1f)) {
            PersonaSheet(selected) { id ->
                selected = id
                vm.setDefaultPersona(id)
            }
        }
    }
}

@Composable
fun ExploreScreen(vm: MxViewModel, onBack: () -> Unit, onStart: () -> Unit) {
    Column(Modifier.fillMaxSize().background(Mx.Bg)) {
        PageBar("Explore", onBack)
        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.navigationBarsPadding()) {
            item { Text("Personalities", color = Mx.Text, fontSize = 22.sp, fontWeight = FontWeight.Bold) }
            item { Text("Each one thinks differently. Tap to start a chat.", color = Mx.Sub, fontSize = 14.sp) }
            items(Personas.all, key = { it.id }) { p ->
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Mx.Surface)
                        .clickable { vm.newChat(); vm.setPersona(p.id); onStart() }.padding(16.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(48.dp).clip(CircleShape).background(Mx.Pill), contentAlignment = Alignment.Center) { Text(p.emoji, fontSize = 24.sp) }
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(p.name, color = Mx.Text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                            Text(p.tagline, color = Mx.Sub, fontSize = 14.sp)
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        p.suggestions.take(3).forEach { (e, s) ->
                            Text("$e $s", color = Mx.Text, fontSize = 13.sp, modifier = Modifier.clip(RoundedCornerShape(50)).background(Mx.Surface2).padding(horizontal = 12.dp, vertical = 6.dp))
                        }
                    }
                }
            }
        }
    }
}

private data class Plugin(val icon: ImageVector, val name: String, val by: String, val desc: String, val key: String)

private val plugins = listOf(
    Plugin(Icons.Outlined.Language, "Web Search", "MAGIN X", "Looks things up live and cites sources.", "web"),
    Plugin(Icons.Outlined.Image, "Image Creator", "Pollinations", "Draw anything: type /image or \"draw a …\".", "image"),
    Plugin(Icons.AutoMirrored.Outlined.VolumeUp, "Voice Replies", "Android TTS", "Reads every answer out loud.", "voice"),
    Plugin(Icons.Outlined.Memory, "Memory", "MAGIN X", "Remembers what you tell it to (\"Remember that…\").", "memory"),
    Plugin(Icons.Outlined.Lightbulb, "Think Longer", "Reasoning models", "Slower, deeper answers for hard problems.", "deep"),
    Plugin(Icons.Outlined.Mic, "Dictation", "Android", "Talk instead of typing with the mic.", "always"),
    Plugin(Icons.AutoMirrored.Outlined.InsertDriveFile, "File Reader", "MAGIN X", "Attach text, code or CSV files and ask about them.", "always"),
    Plugin(Icons.Outlined.AutoAwesome, "Vision", "Gemini · Kilo · LLM7", "Send photos and ask what's in them.", "always")
)

@Composable
fun PluginsScreen(vm: MxViewModel, onBack: () -> Unit) {
    var webAuto by remember { mutableStateOf(vm.store.bool("web_auto", false)) }
    Column(Modifier.fillMaxSize().background(Mx.Bg)) {
        PageBar("Plugins", onBack)
        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.navigationBarsPadding()) {
            item {
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Brush.linearGradient(listOf(Color(0xFF1B2A4A), Color(0xFF3A1F4F)))).padding(20.dp)) {
                    Text("Plugin store", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    Text("Give MAGIN X new powers. All free.", color = Color(0xFFCFD8FF), fontSize = 14.sp)
                }
            }
            items(plugins, key = { it.name }) { p ->
                val on = when (p.key) {
                    "web" -> webAuto
                    "voice" -> vm.autoSpeak
                    "memory" -> vm.memoryOn
                    "deep" -> vm.deep
                    "image" -> vm.imageMode
                    else -> true
                }
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Mx.Surface).padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(Modifier.size(46.dp).clip(RoundedCornerShape(14.dp)).background(Mx.Surface2), contentAlignment = Alignment.Center) {
                        Icon(p.icon, null, tint = Mx.Text, modifier = Modifier.size(24.dp))
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(p.name, color = Mx.Text, fontSize = 16.sp, fontWeight = FontWeight.Medium)
                        Text(p.by, color = Mx.Faint, fontSize = 12.sp)
                        Text(p.desc, color = Mx.Sub, fontSize = 13.sp)
                    }
                    Spacer(Modifier.width(8.dp))
                    val locked = p.key == "always"
                    Text(
                        if (locked) "Built in" else if (on) "On" else "Add",
                        color = if (on && !locked) Color.Black else Mx.Text,
                        fontSize = 13.sp, fontWeight = FontWeight.Medium,
                        modifier = Modifier.clip(RoundedCornerShape(50)).background(if (on && !locked) Color.White else Mx.Pill)
                            .clickable(enabled = !locked) {
                                when (p.key) {
                                    "web" -> { webAuto = !webAuto; vm.store.putBool("web_auto", webAuto); vm.webToggle = webAuto }
                                    "voice" -> vm.setAutoSpeakPref(!vm.autoSpeak)
                                    "memory" -> vm.setMemoryPref(!vm.memoryOn)
                                    "deep" -> vm.setDeepPref(!vm.deep)
                                    "image" -> { vm.imageMode = !vm.imageMode }
                                }
                            }.padding(horizontal = 14.dp, vertical = 7.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun MemoryScreen(vm: MxViewModel, onBack: () -> Unit) {
    var adding by remember { mutableStateOf(false) }
    var confirmClear by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().background(Mx.Bg)) {
        PageBar("Memory", onBack) {
            RoundIcon(Icons.Outlined.Add, "Add memory", { adding = true }, bg = Color.Transparent)
        }
        Group {
            ToggleRow(Icons.Outlined.Memory, "Reference saved memories", "Say \"Remember that…\" in any chat", vm.memoryOn) { vm.setMemoryPref(it) }
        }
        SectionLabel("Saved memories (${vm.memories.size})")
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (vm.memories.isEmpty()) {
                item { Text("Nothing saved yet. Try: \"Remember that I'm learning Kotlin.\"", color = Mx.Faint, fontSize = 14.sp, modifier = Modifier.padding(4.dp)) }
            }
            items(vm.memories, key = { it.id }) { m ->
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Mx.Surface).padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(m.text, color = Mx.Text, fontSize = 15.sp, modifier = Modifier.weight(1f))
                    Icon(Icons.Outlined.Delete, "Delete", tint = Mx.Sub, modifier = Modifier.size(20.dp).clickable { vm.deleteMemory(m.id) })
                }
            }
            if (vm.memories.isNotEmpty()) {
                item {
                    Text("Clear all memories", color = Mx.Danger, fontSize = 15.sp, modifier = Modifier.padding(vertical = 16.dp).clickable { confirmClear = true })
                }
            }
        }
    }
    if (adding) {
        var t by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { adding = false }, containerColor = Mx.Surface2,
            title = { Text("Add memory", color = Mx.Text) },
            text = { MxField(t, { t = it }, "Something MAGIN X should remember", minLines = 2) },
            confirmButton = { TextButton(onClick = { vm.addMemory(t); adding = false }) { Text("Save") } },
            dismissButton = { TextButton(onClick = { adding = false }) { Text("Cancel") } }
        )
    }
    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false }, containerColor = Mx.Surface2,
            title = { Text("Clear all memories?", color = Mx.Text) },
            text = { Text("MAGIN X will forget everything it saved about you.", color = Mx.Sub) },
            confirmButton = { TextButton(onClick = { vm.clearMemories(); confirmClear = false }) { Text("Clear", color = Mx.Danger) } },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Cancel") } }
        )
    }
}

@Composable
fun InstructionsScreen(vm: MxViewModel, onBack: () -> Unit) {
    var name by remember { mutableStateOf(vm.aboutName) }
    var work by remember { mutableStateOf(vm.aboutWork) }
    var more by remember { mutableStateOf(vm.aboutMore) }
    var style by remember { mutableStateOf(vm.style) }
    Column(Modifier.fillMaxSize().background(Mx.Bg).imePadding()) {
        PageBar("Custom instructions", onBack) {
            TextButton(onClick = { vm.saveInstructions(name, work, more, style); onBack() }) { Text("Save", color = Mx.Blue) }
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            MxField(name, { name = it }, "What should MAGIN X call you?")
            MxField(work, { work = it }, "What do you do?")
            MxField(more, { more = it }, "Anything else MAGIN X should know about you?", minLines = 3)
            MxField(style, { style = it }, "How should MAGIN X respond? (e.g. short, funny, Swahili)", minLines = 3)
        }
    }
}

@Composable
fun ConnectScreen(vm: MxViewModel, onBack: () -> Unit) {
    val ctx = LocalContext.current
    var editing by remember { mutableStateOf<String?>(null) }
    var tick by remember { mutableIntStateOf(0) }
    Column(Modifier.fillMaxSize().background(Mx.Bg).verticalScroll(rememberScrollState())) {
        PageBar("Connect", onBack)
        Text(
            "MAGIN X tries free AI engines in order and shows which one answered under each reply. Pick Auto for the fastest, or pin one.",
            color = Mx.Sub, fontSize = 14.sp, modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)
        )
        SectionLabel("Engine")
        Group {
            EngineRow("Auto (recommended)", "Gemini → GrexLabs → Runcrate → … → Pollinations", vm.gateway == "auto", true) { vm.setGatewayPref("auto") }
            Gateways.all.forEach { g ->
                RowDivider()
                val ready = tick >= 0 && vm.gatewayReady(g.id)
                EngineRow(g.label, if (ready) (if (g.keyName == null) "Free · no key" else "Key ready") else "Needs a key", vm.gateway == g.id, ready) {
                    if (ready) vm.setGatewayPref(g.id) else editing = g.keyName
                }
            }
        }
        SectionLabel("Your own keys (optional, stored only on this phone)")
        Group {
            listOf("GEMINI_API_KEY" to "Gemini", "OPENROUTER_API_KEY" to "OpenRouter", "GROQ_API_KEY" to "Groq", "RUNCRATE_API_KEY" to "Runcrate", "PLUGSKY_API_KEY" to "Plugsky", "POLLINATIONS_API_KEY" to "Pollinations")
                .forEachIndexed { i, (k, label) ->
                    if (i > 0) RowDivider()
                    val mine = vm.userKey(k).isNotBlank()
                    ListRow(Icons.Outlined.Key, label, if (mine) "Your key ✓" else if (tick >= 0 && vm.keyFor(k).isNotBlank()) "Built-in key" else "Not set") { editing = k }
                }
        }
        Spacer(Modifier.height(24.dp))
    }
    editing?.let { k ->
        var v by remember(k) { mutableStateOf(vm.userKey(k)) }
        AlertDialog(
            onDismissRequest = { editing = null }, containerColor = Mx.Surface2,
            title = { Text(k.removeSuffix("_API_KEY").lowercase().replaceFirstChar { it.uppercase() } + " key", color = Mx.Text) },
            text = { MxField(v, { v = it }, "Paste key (leave empty to use built-in)") },
            confirmButton = {
                TextButton(onClick = {
                    vm.setKey(k, v); editing = null; tick++
                    Toast.makeText(ctx, "Saved", Toast.LENGTH_SHORT).show()
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { editing = null }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun EngineRow(title: String, sub: String, selected: Boolean, ready: Boolean, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 13.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(if (ready) Color(0xFF3DDC84) else Mx.Faint))
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = Mx.Text, fontSize = 16.sp)
            Text(sub, color = Mx.Sub, fontSize = 13.sp)
        }
        if (selected) Text("✓", color = Mx.Blue, fontSize = 18.sp)
    }
}

// =========================================================================== Projects

@Composable
fun ProjectsScreen(vm: MxViewModel, onBack: () -> Unit, open: (String) -> Unit) {
    var creating by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().background(Mx.Bg)) {
        PageBar("Projects", onBack) { RoundIcon(Icons.Outlined.Add, "New project", { creating = true }, bg = Color.Transparent) }
        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                Text(
                    "Projects keep chats, and instructions that apply to all of them, in one place.",
                    color = Mx.Sub, fontSize = 14.sp
                )
            }
            item {
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Mx.Surface).clickable { creating = true }.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Outlined.Add, null, tint = Mx.Text)
                    Spacer(Modifier.width(12.dp))
                    Text("New project", color = Mx.Text, fontSize = 16.sp)
                }
            }
            items(vm.projects, key = { it.id }) { p ->
                val count = vm.threads.count { it.projectId == p.id }
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Mx.Surface).clickable { open(p.id) }.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(p.emoji, fontSize = 24.sp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(p.name, color = Mx.Text, fontSize = 16.sp, fontWeight = FontWeight.Medium)
                        Text("$count chat${if (count == 1) "" else "s"}", color = Mx.Sub, fontSize = 13.sp)
                    }
                }
            }
        }
    }
    if (creating) {
        ProjectDialog(null, onDismiss = { creating = false }) { n, e, i ->
            val p = vm.createProject(n, e, i)
            creating = false
            open(p.id)
        }
    }
}

@Composable
private fun ProjectDialog(initial: com.absolute.maginx.data.Project?, onDismiss: () -> Unit, onSave: (String, String, String) -> Unit) {
    var name by remember { mutableStateOf(initial?.name.orEmpty()) }
    var emoji by remember { mutableStateOf(initial?.emoji ?: "📁") }
    var instr by remember { mutableStateOf(initial?.instructions.orEmpty()) }
    AlertDialog(
        onDismissRequest = onDismiss, containerColor = Mx.Surface2,
        title = { Text(if (initial == null) "New project" else "Edit project", color = Mx.Text) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                    listOf("📁", "💼", "📚", "🎮", "🎬", "💡", "🧪", "✈️", "💪", "🎵").forEach { e ->
                        Text(e, fontSize = 22.sp, modifier = Modifier.clip(CircleShape).background(if (e == emoji) Mx.BlueSoft else Color.Transparent).clickable { emoji = e }.padding(6.dp))
                    }
                }
                MxField(name, { name = it }, "Project name")
                MxField(instr, { instr = it }, "Instructions for every chat in this project", minLines = 3)
            }
        },
        confirmButton = { TextButton(onClick = { onSave(name, emoji, instr) }) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
fun ProjectDetailScreen(vm: MxViewModel, id: String, onBack: () -> Unit, onOpenChat: () -> Unit) {
    val p = vm.projects.firstOrNull { it.id == id }
    if (p == null) { LaunchedEffect(Unit) { onBack() }; return }
    var editing by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    val chats = vm.threads.filter { it.projectId == id }
    Column(Modifier.fillMaxSize().background(Mx.Bg)) {
        PageBar("${p.emoji}  ${p.name}", onBack) {
            RoundIcon(Icons.Outlined.Edit, "Edit", { editing = true }, bg = Color.Transparent)
            RoundIcon(Icons.Outlined.Delete, "Delete", { confirmDelete = true }, bg = Color.Transparent)
        }
        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(50)).background(Mx.Blue).clickable { vm.newChat(id); onOpenChat() }.padding(14.dp),
                    horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Outlined.Add, null, tint = Color.White)
                    Spacer(Modifier.width(8.dp))
                    Text("New chat in ${p.name}", color = Color.White, fontWeight = FontWeight.SemiBold)
                }
            }
            if (p.instructions.isNotBlank()) {
                item {
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Mx.Surface).padding(14.dp)) {
                        Text("Instructions", color = Mx.Sub, fontSize = 13.sp)
                        Text(p.instructions, color = Mx.Text, fontSize = 15.sp)
                    }
                }
            }
            items(chats, key = { it.id }) { t ->
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Mx.Surface).clickable { vm.open(t.id); onOpenChat() }.padding(14.dp)
                ) {
                    Text(t.title, color = Mx.Text, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(t.messages.lastOrNull()?.text.orEmpty().take(90), color = Mx.Sub, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
    if (editing) {
        ProjectDialog(p, onDismiss = { editing = false }) { n, e, i ->
            vm.updateProject(p.copy(name = n.ifBlank { p.name }, emoji = e, instructions = i))
            editing = false
        }
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false }, containerColor = Mx.Surface2,
            title = { Text("Delete project?", color = Mx.Text) },
            text = { Text("Chats stay, they just leave the project.", color = Mx.Sub) },
            confirmButton = { TextButton(onClick = { confirmDelete = false; vm.deleteProject(id); onBack() }) { Text("Delete", color = Mx.Danger) } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } }
        )
    }
}

// =========================================================================== Settings

@Composable
fun SettingsScreen(vm: MxViewModel, onBack: () -> Unit, go: (Page) -> Unit) {
    var confirmClear by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().background(Mx.Bg).verticalScroll(rememberScrollState())) {
        PageBar("Settings", onBack)
        Column(Modifier.fillMaxWidth().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            val name = vm.aboutName.ifBlank { "You" }
            Box(Modifier.size(72.dp).clip(CircleShape).background(Color(0xFF6E56CF)), contentAlignment = Alignment.Center) {
                Text(name.take(1).uppercase(), color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.height(8.dp))
            Text(name, color = Mx.Text, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
            Text("Free · on-device history", color = Mx.Sub, fontSize = 13.sp)
        }
        SectionLabel("Personalization")
        Group {
            ListRow(Icons.Outlined.Tune, "Customize", null) { go(Page.Customize) }
            RowDivider()
            ListRow(Icons.Outlined.Person, "Custom instructions", null) { go(Page.Instructions) }
            RowDivider()
            ListRow(Icons.Outlined.Memory, "Memory", null) { go(Page.Memory) }
        }
        SectionLabel("Chat")
        Group {
            ListRow(Icons.Outlined.Hub, "AI engine", if (vm.gateway == "auto") "Auto" else Gateways.byId(vm.gateway)?.label) { go(Page.Connect) }
            RowDivider()
            ToggleRow(Icons.Outlined.Lightbulb, "Think longer by default", "Deeper reasoning, slower", vm.deep) { vm.setDeepPref(it) }
            RowDivider()
            ToggleRow(Icons.AutoMirrored.Outlined.VolumeUp, "Read answers aloud", "Uses your phone's voice", vm.autoSpeak) { vm.setAutoSpeakPref(it) }
        }
        SectionLabel("Data controls")
        Group {
            ListRow(Icons.Outlined.Delete, "Delete all chats", "${vm.threads.size} chats on this phone", titleColor = Mx.Danger, chevron = false) { confirmClear = true }
        }
        SectionLabel("About")
        Group {
            ListRow(Icons.Outlined.Info, BuildConfig.MX_LABEL, "Part of the Absolution family · free AI engines", chevron = false) {}
        }
        Text(
            "MAGIN X can make mistakes. Check important info. Not affiliated with OpenAI.",
            color = Mx.Faint, fontSize = 12.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(24.dp)
        )
    }
    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false }, containerColor = Mx.Surface2,
            title = { Text("Delete all chats?", color = Mx.Text) },
            text = { Text("This can't be undone.", color = Mx.Sub) },
            confirmButton = { TextButton(onClick = { vm.clearAllChats(); confirmClear = false }) { Text("Delete", color = Mx.Danger) } },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Cancel") } }
        )
    }
}

// =========================================================================== Image viewer

@Composable
fun ImageViewer(vm: MxViewModel, path: String, onClose: () -> Unit) {
    val ctx = LocalContext.current
    var fav by remember(path) { mutableStateOf(vm.isFavorite(path)) }
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            AsyncImage(File(path), null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
            Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                RoundIcon(Icons.Outlined.Close, "Close", onClose, bg = Color(0x88000000))
                Spacer(Modifier.weight(1f))
                RoundIcon(if (fav) Icons.Outlined.Favorite else Icons.Outlined.FavoriteBorder, "Favorite", { vm.toggleFavorite(path); fav = !fav }, bg = Color(0x88000000))
                Spacer(Modifier.width(8.dp))
                RoundIcon(Icons.Outlined.Download, "Download", {
                    val ok = Media.saveToGallery(ctx, File(path))
                    Toast.makeText(ctx, if (ok) "Saved to Pictures/MAGIN X" else "Kept in Library", Toast.LENGTH_SHORT).show()
                }, bg = Color(0x88000000))
                Spacer(Modifier.width(8.dp))
                RoundIcon(Icons.Outlined.Share, "Share", { Media.share(ctx, File(path), "image/jpeg") }, bg = Color(0x88000000))
            }
        }
    }
}

// =========================================================================== Personality picker (sheet entry used by Customize)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PersonaPickerSheet(selected: String, onDismiss: () -> Unit, onPick: (String) -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = Mx.Surface) {
        PersonaSheet(selected, onPick)
    }
}

@Composable
fun RefreshHint(onClick: () -> Unit) {
    Row(Modifier.clip(RoundedCornerShape(50)).background(Mx.Pill).clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 8.dp)) {
        Icon(Icons.Outlined.Refresh, null, tint = Mx.Text, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text("Refresh", color = Mx.Text)
    }
}
