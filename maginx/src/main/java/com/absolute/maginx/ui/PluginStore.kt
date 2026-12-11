package com.absolute.maginx.ui

import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import com.absolute.maginx.plugins.InstaDmLoginActivity
import com.absolute.maginx.plugins.InstaDmSession
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.absolute.maginx.MxViewModel
import com.absolute.maginx.plugins.Catalog
import com.absolute.maginx.plugins.Manifest
import com.absolute.maginx.plugins.PluginDef
import kotlinx.coroutines.launch

/** Visual language shared by the approved plugin screens; actions still use the existing plugin host. */
internal object PluginStyle {
    val Background get() = if (Mx.isDark) Color(0xFF090B11) else Color(0xFFF7F7FB)
    val Surface get() = if (Mx.isDark) Color(0xFF151B27) else Color(0xFFFFFFFF)
    val Outline get() = if (Mx.isDark) Color(0xFF303849) else Color(0xFFD5D9E5)
    val Accent get() = if (Mx.isDark) Color(0xFFAAB8FF) else Color(0xFF4959A9)
    val Muted get() = if (Mx.isDark) Color(0xFFA0ACBE) else Color(0xFF555F70)
    val White get() = if (Mx.isDark) Color(0xFFF2F4FB) else Color(0xFF1A2030)
    val Gradient = Brush.linearGradient(listOf(Color(0xFF282E59), Color(0xFF1B1C33)))
}

@Composable
internal fun PluginHeader(onBack: () -> Unit) {
    Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        RoundIcon(Icons.AutoMirrored.Outlined.ArrowBack, "Back", onBack, bg = PluginStyle.Surface)
        Column(Modifier.padding(start = 12.dp)) {
            Text("MAGIN X / WORKSPACE", color = PluginStyle.Accent, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
            Text("Plugins", color = PluginStyle.White, fontSize = 23.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
internal fun PluginTabs(selected: Int, onSelect: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf("Installed", "Discover", "Skills", "Add", "Codex").forEachIndexed { index, name ->
            val active = selected == index
            Text(name, color = if (active) Color(0xFF1B2030) else PluginStyle.Muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.clip(RoundedCornerShape(50)).background(if (active) Color(0xFFF0F2FF) else PluginStyle.Surface)
                    .selectable(selected = active, role = Role.Tab, onClick = { onSelect(index) }).padding(horizontal = 16.dp, vertical = 10.dp))
        }
    }
}

@Composable
internal fun PluginIntro(kicker: String, title: String, description: String) {
    Column(Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
        if (kicker.isNotBlank()) Text(kicker, color = PluginStyle.Accent, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
        Text(title, color = PluginStyle.White, fontSize = 25.sp, fontWeight = FontWeight.Bold, lineHeight = 30.sp, modifier = Modifier.padding(top = 5.dp))
        Text(description, color = PluginStyle.Muted, fontSize = 13.sp, lineHeight = 19.sp, modifier = Modifier.padding(top = 7.dp))
    }
}

@Composable
internal fun PluginBanner(title: String, description: String, trailing: @Composable (() -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(19.dp)).background(PluginStyle.Gradient)
        .border(1.dp, Color(0xFF444A79), RoundedCornerShape(19.dp)).padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(42.dp).clip(RoundedCornerShape(13.dp)).background(Color(0xFF7F8EF0)), contentAlignment = Alignment.Center) {
            Text("✦", color = Color(0xFF151733), fontSize = 22.sp)
        }
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            Text(title, color = Color(0xFFF2F4FB), fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Text(description, color = Color(0xFFB6BED8), fontSize = 12.sp, lineHeight = 17.sp, modifier = Modifier.padding(top = 4.dp))
        }
        trailing?.invoke()
    }
}

@Composable
internal fun PluginSearch(value: String, onChange: (String) -> Unit, label: String, onSearch: () -> Unit = {}) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(PluginStyle.Surface)
        .border(1.dp, PluginStyle.Outline, RoundedCornerShape(16.dp)).padding(horizontal = 14.dp, vertical = 13.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Outlined.Search, null, tint = PluginStyle.Muted, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(10.dp))
        Box(Modifier.weight(1f)) {
            if (value.isEmpty()) Text(label, color = PluginStyle.Muted, fontSize = 14.sp)
            BasicTextField(value, onChange, singleLine = true, textStyle = TextStyle(color = PluginStyle.White, fontSize = 14.sp),
                cursorBrush = SolidColor(PluginStyle.Accent), keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { onSearch() }), modifier = Modifier.fillMaxWidth().semantics { contentDescription = label })
        }
    }
}

@Composable
internal fun PluginListCard(p: PluginDef, status: String?, onClick: () -> Unit, onTry: ((String) -> Unit)? = null, trailing: @Composable () -> Unit) {
    val look = com.absolute.maginx.plugins.Looks.of(p)
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(PluginStyle.Surface)
        .border(1.dp, PluginStyle.Outline, RoundedCornerShape(18.dp)).clickable(onClick = onClick).padding(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(46.dp).clip(RoundedCornerShape(14.dp)).background(Color(look.accent).copy(alpha = 0.18f)), contentAlignment = Alignment.Center) {
                Text(p.icon, fontSize = 21.sp)
            }
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text(p.name, color = PluginStyle.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(p.description, color = PluginStyle.Muted, fontSize = 12.sp, lineHeight = 17.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp))
            }
            trailing()
        }
        if (!status.isNullOrBlank()) Text(status, color = if (status.startsWith("⚠") || status.startsWith("Needs")) Color(0xFFFFB74D) else PluginStyle.Muted, fontSize = 11.sp, modifier = Modifier.padding(top = 8.dp))
        if (onTry != null) Text("Try: “${look.example}”", color = PluginStyle.Accent, fontSize = 12.sp, maxLines = 2,
            modifier = Modifier.padding(top = 10.dp).clip(RoundedCornerShape(50)).clickable { onTry(look.example) }.padding(vertical = 4.dp))
    }
}

/**
 * The plugin store: Installed / Discover / Add for real plugins (tools the AI calls: built-in MCP servers, remote MCP
 * servers, plugin packages, GitHub repos), and Codex for the instant keyword skills.
 */
@Composable
fun PluginsScreen(vm: MxViewModel, onBack: () -> Unit, onTry: (String) -> Unit = {}) {
    var tab by rememberSaveable { mutableStateOf(0) }
    var detail by remember { mutableStateOf<String?>(null) }
    var setup by remember { mutableStateOf<PluginDef?>(null) }
    var toast by remember { mutableStateOf<String?>(null) }

    fun startInstall(p: PluginDef) {
        val needs = p.settings.any { it.required && !it.hint.startsWith("set:") }
        if (needs) setup = p
        else {
            toast = "Installing ${p.name}…"
            vm.installPlugin(p) { err -> toast = err ?: if (p.id == Catalog.instaDmExperimental.id) "Experimental adapter installed; a special core-enabled build is required." else "${p.name} installed. MAGIN X can use it now." }
        }
    }

    Column(Modifier.fillMaxSize().background(PluginStyle.Background)) {
        PluginHeader(onBack)
        PluginTabs(tab) { tab = it }
        Spacer(Modifier.height(8.dp))
        toast?.let { t ->
            Row(
                Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Mx.BlueSoft)
                    .clickable { toast = null }.padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(t, color = Color.White, fontSize = 13.sp, modifier = Modifier.weight(1f))
                Text("✕", color = Color.White, fontSize = 13.sp)
            }
            Spacer(Modifier.height(6.dp))
        }
        when (tab) {
            0 -> InstalledTab(vm, onOpen = { detail = it }, onDiscover = { tab = 1 }, modifier = Modifier.weight(1f))
            1 -> DiscoverTab(vm, onInstall = ::startInstall, onOpen = { detail = it }, onTry = onTry, onToast = { toast = it }, modifier = Modifier.weight(1f))
            2 -> SkillsTab(vm, Modifier.weight(1f))
            3 -> AddTab(vm, onInstall = ::startInstall, modifier = Modifier.weight(1f))
            else -> CodexTab(vm, onTry, Modifier.weight(1f))
        }
    }

    detail?.let { id ->
        PluginDetail(vm, id, onClose = { detail = null }, onTry = { ex -> detail = null; onTry(ex) }, onToast = { toast = it })
    }
    setup?.let { p ->
        SetupDialog(p, onClose = { setup = null }) { values ->
            setup = null
            toast = "Installing ${p.name}…"
            vm.installPlugin(p, values) { err -> toast = err ?: "${p.name} installed. MAGIN X can use it now." }
        }
    }
}

// ---------------------------------------------------------------------------------------------------- Installed

@Composable
private fun InstalledTab(vm: MxViewModel, onOpen: (String) -> Unit, onDiscover: () -> Unit, modifier: Modifier) {
    var query by rememberSaveable { mutableStateOf("") }
    val all = vm.installedPlugins()
    val list = all.filter { query.isBlank() || it.first.name.contains(query.trim(), true) || it.first.description.contains(query.trim(), true) }
    val tools = vm.exposedToolCount()
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp), modifier = modifier.navigationBarsPadding()) {
        item { PluginIntro("", "Make more possible.", "Find the right tools and skills for your conversations, all in one place.") }
        item { PluginSearch(query, { query = it }, "Search installed plugins") }
        item {
            PluginBanner("Your tools, your choice.", if (vm.pluginsOn) "$tools tools ready · Turn off tools you don't need." else "Plugins are off · MAGIN X answers without tools.") {
                Box(Modifier.semantics(mergeDescendants = true) { contentDescription = "All plugins" }) {
                    NeonToggle(vm.pluginsOn, PluginStyle.Accent) { vm.setPluginsOnPref(it) }
                }
            }
        }
        item { Section("Installed · ${list.size}") }
        if (list.isEmpty()) item { Text(if (all.isEmpty()) "No installed plugins yet, or still loading." else "No installed plugins match your search.", color = PluginStyle.Muted, modifier = Modifier.padding(8.dp)) }
        items(list, key = { it.first.id }) { (p, on) ->
            PluginListCard(p, vm.pluginStatus(p.id), onClick = { onOpen(p.id) }) {
                Box(Modifier.semantics(mergeDescendants = true) { contentDescription = "Enable ${p.name}" }) {
                    NeonToggle(on, PluginStyle.Accent) { vm.setPluginEnabled(p.id, it) }
                }
            }
        }
        item {
            Text(
                "+ Find more plugins", color = Mx.Text, fontSize = 14.sp, fontWeight = FontWeight.Medium,
                modifier = Modifier.padding(top = 4.dp).clip(RoundedCornerShape(50)).background(Mx.Pill).clickable(onClick = onDiscover)
                    .padding(horizontal = 16.dp, vertical = 9.dp)
            )
        }
    }
}

// ---------------------------------------------------------------------------------------------------- Discover

@Composable
private fun DiscoverTab(vm: MxViewModel, onInstall: (PluginDef) -> Unit, onOpen: (String) -> Unit, onTry: (String) -> Unit, onToast: (String) -> Unit, modifier: Modifier) {
    var category by rememberSaveable { mutableStateOf("ALL") }
    var query by rememberSaveable { mutableStateOf("") }
    var submitted by rememberSaveable { mutableStateOf("") }
    var results by remember { mutableStateOf<List<PluginDef>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(false) }
    LaunchedEffect(submitted) {
        loading = true
        error = null
        vm.searchRegistry(submitted).fold({ results = it }, { e -> error = e.message ?: "Couldn't reach the MCP Registry." })
        loading = false
    }
    val q = query.trim().lowercase()
    fun match(p: PluginDef) = q.isEmpty() || p.name.lowercase().contains(q) || p.description.lowercase().contains(q)

    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp), modifier = modifier.navigationBarsPadding()) {
        item { PluginIntro("EXPLORE", "Make more possible.", "Find the right tools for your conversations. Review setup before connecting.") }
        item { PluginSearch(query, { query = it }, "Search plugins and the MCP Registry") { submitted = query.trim() } }
        item { PluginBanner("Your tools, your choice.", "Connections and permissions depend on the plugin and its server.") }
        val cats = (Catalog.starter + Catalog.code + listOf(Catalog.instaDmExperimental) + Catalog.featuredAll).map { com.absolute.maginx.plugins.Looks.of(it).category }.distinct()
        item {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                (listOf("ALL") + cats).forEach { c -> Chip(c, selected = c == category) { category = c } }
            }
        }
        fun inCat(p: PluginDef) = category == "ALL" || com.absolute.maginx.plugins.Looks.of(p).category == category
        val code = Catalog.code.filter { match(it) && inCat(it) }
        if (code.isNotEmpty()) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Section("Code pack · ${Catalog.code.size} developer tools")
                        Text("Keyless, run on your phone: docs, packages, security, repo digests, diagrams, testing.", color = Mx.Faint, fontSize = 12.sp, modifier = Modifier.padding(start = 4.dp))
                    }
                    GlassChip("Install all", Pro.Green) { onToast("Installing the Code pack…"); vm.installCodePack { n -> onToast(if (n == 0) "The Code pack is already installed." else "Installed $n Code plugins. Turn off any you don't need to keep replies fast.") } }
                }
            }
            items(code, key = { "c_" + it.id }) { p -> StoreCard(vm, p, onInstall, onOpen, onTry) }
        }
        val experiments = listOf(Catalog.instaDmExperimental).filter { match(it) && inCat(it) }
        if (experiments.isNotEmpty()) {
            item { Section("Experimental · not connected") }
            items(experiments, key = { "x_" + it.id }) { p -> StoreCard(vm, p, onInstall, onOpen) }
        }
        val starter = Catalog.starter.filter { match(it) && inCat(it) }
        if (starter.isNotEmpty()) {
            item { Section("Starter pack · runs on your phone") }
            items(starter, key = { "s_" + it.id }) { p -> StoreCard(vm, p, onInstall, onOpen, onTry) }
        }
        val featured = Catalog.featuredAll.filter { match(it) && inCat(it) }
        if (featured.isNotEmpty()) {
            item { Section("Featured MCP servers · free") }
            items(featured, key = { "f_" + it.id }) { p -> StoreCard(vm, p, onInstall, onOpen, onTry) }
        }
        item { Section(if (submitted.isBlank()) "From the official MCP Registry" else "Registry results for \"$submitted\"") }
        when {
            loading -> item {
                Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = Mx.Sub)
                    Spacer(Modifier.width(10.dp))
                    Text("Searching the registry…", color = Mx.Sub, fontSize = 13.sp)
                }
            }
            error != null -> item { Text("⚠ $error", color = Mx.Danger, fontSize = 13.sp, modifier = Modifier.padding(8.dp)) }
            else -> {
                val known = (Catalog.starter + Catalog.code + Catalog.featuredAll).mapNotNull { it.url?.trimEnd('/') }.toSet()
                val list = results.orEmpty().filter { it.url?.trimEnd('/') !in known }
                if (list.isEmpty()) item { Text("No remote servers found. Press search on the keyboard to look up more.", color = Mx.Sub, fontSize = 13.sp, modifier = Modifier.padding(8.dp)) }
                items(list, key = { "r_" + it.id + it.url }) { p -> StoreCard(vm, p, onInstall, onOpen) }
            }
        }
        item {
            Text(
                "Registry servers are made by other people. Only servers with a web address can run on a phone; " +
                    "MAGIN X sends them just what the AI passes to their tools.",
                color = Mx.Faint, fontSize = 12.sp, modifier = Modifier.padding(4.dp)
            )
        }
    }
}

@Composable
private fun StoreCard(vm: MxViewModel, p: PluginDef, onInstall: (PluginDef) -> Unit, onOpen: (String) -> Unit, onTry: ((String) -> Unit)? = null) {
    val installed = vm.isPluginInstalled(p)
    PluginListCard(
        p, null,
        onClick = { if (installed) vm.installedPlugins().firstOrNull { it.first.id == p.id || (p.url != null && it.first.url == p.url) }?.let { onOpen(it.first.id) } },
        onTry = if (installed) onTry else null
    ) {
        Text(
            if (installed) "Installed" else "Install",
            color = if (installed) Mx.Sub else Color.Black, fontSize = 13.sp, fontWeight = FontWeight.Medium,
            modifier = Modifier.clip(RoundedCornerShape(50)).background(if (installed) Mx.Pill else Color.White)
                .clickable(enabled = !installed) { onInstall(p) }.padding(horizontal = 14.dp, vertical = 7.dp)
        )
    }
}

// ---------------------------------------------------------------------------------------------------- Add

@Composable
private fun AddTab(vm: MxViewModel, onInstall: (PluginDef) -> Unit, modifier: Modifier) {
    var text by rememberSaveable { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<Manifest.Import?>(null) }
    val scope = rememberCoroutineScope()
    val clip = LocalClipboardManager.current
    fun check() {
        if (busy || text.isBlank()) return
        busy = true
        scope.launch { result = vm.previewImport(text); busy = false }
    }
    Column(modifier.verticalScroll(rememberScrollState()).padding(16.dp).navigationBarsPadding()) {
        PluginIntro("ADD TO YOUR WORKSPACE", "Bring your own tools.", "Preview a supported plugin or skill before you choose to add it.")
        Spacer(Modifier.height(4.dp))
        Text(
            "Paste a command, package, GitHub repo, SKILL.md link, MCP server URL or JSON. Checking may contact its source. " +
                "Some tools need the existing external Termux or a reachable server; compatibility varies. Review the result and permissions before installing.",
            color = Mx.Sub, fontSize = 13.sp
        )
        Spacer(Modifier.height(12.dp))
        MxField(text, { text = it; result = null }, "Command, package, repo, link or JSON", minLines = 4)
        Spacer(Modifier.height(8.dp))
        Text("Examples · tap to fill, then choose Check", color = Mx.Faint, fontSize = 12.sp)
        Spacer(Modifier.height(6.dp))
        listOf(
            "npx -y @modelcontextprotocol/server-memory",
            "npx skills add anthropics/skills --skill pdf",
            "/plugin marketplace add anthropics/claude-plugins-official",
            "/plugin install superpowers@superpowers-marketplace",
            "https://github.com/obra/superpowers",
            "uvx mcp-server-time",
            "npm i @upstash/context7-mcp@latest",
            "https://mcp.deepwiki.com/mcp"
        ).forEach { sample ->
            Text(
                sample, color = Mx.Text, fontSize = 12.sp, fontFamily = FontFamily.Monospace, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(bottom = 6.dp).fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Mx.Surface)
                    .clickable { text = sample; result = null }.padding(horizontal = 10.dp, vertical = 8.dp)
            )
        }
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (busy) "Checking…" else "Check",
                color = Color.Black, fontSize = 15.sp, fontWeight = FontWeight.Medium,
                modifier = Modifier.clip(RoundedCornerShape(50)).background(if (text.isBlank()) Mx.Sub else Color.White)
                    .clickable(enabled = !busy && text.isNotBlank()) { check() }.padding(horizontal = 20.dp, vertical = 10.dp)
            )
            if (busy) {
                Spacer(Modifier.width(12.dp))
                CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = Mx.Sub)
            }
        }
        Spacer(Modifier.height(16.dp))
        when (val r = result) {
            is Manifest.Import.Plugins -> {
                Text("Found ${r.list.size} plugin${if (r.list.size == 1) "" else "s"}", color = Mx.Sub, fontSize = 13.sp)
                Spacer(Modifier.height(8.dp))
                r.list.forEach { p ->
                    StoreCard(vm, p, onInstall, onOpen = { })
                    Spacer(Modifier.height(8.dp))
                }
            }
            is Manifest.Import.Command -> {
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Mx.Surface).padding(14.dp)) {
                    Text("“${r.name}” runs as a program", color = Mx.Text, fontSize = 16.sp, fontWeight = FontWeight.Medium)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Phones can't run ${r.command.substringBefore(' ')} servers directly. Run this on a PC or in Termux, then paste the " +
                            "address it prints (http://<that device>:8000/mcp) here. Use your Tailscale name (*.ts.net) or an https tunnel " +
                            "so the phone can reach it.",
                        color = Mx.Sub, fontSize = 13.sp
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        r.bridge, color = Mx.Text, fontSize = 12.sp, fontFamily = FontFamily.Monospace,
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Mx.Bg).padding(10.dp)
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Copy command", color = Mx.Text, fontSize = 13.sp,
                        modifier = Modifier.clip(RoundedCornerShape(50)).background(Mx.Pill).clickable { clip.setText(AnnotatedString(r.bridge)) }
                            .padding(horizontal = 14.dp, vertical = 7.dp)
                    )
                }
            }
            is Manifest.Import.Bundle -> BundleView(vm, r, onInstall)
            is Manifest.Import.Market -> {
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Mx.Surface).padding(14.dp)) {
                    Text("🛒 ${r.name}", color = Mx.Text, fontSize = 16.sp, fontWeight = FontWeight.Medium)
                    Text("Claude Code marketplace · ${r.repo} · ${r.entries.size} plugins", color = Mx.Sub, fontSize = 12.sp)
                    if (r.description.isNotBlank()) Text(r.description, color = Mx.Sub, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))
                    Text("Tap a plugin to see what MAGIN X can take from it (skills, slash commands, cloud servers).", color = Mx.Faint, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
                }
                Spacer(Modifier.height(8.dp))
                r.entries.take(150).forEach { e ->
                    Row(
                        Modifier.fillMaxWidth().padding(bottom = 6.dp).clip(RoundedCornerShape(14.dp)).background(Mx.Surface)
                            .clickable(enabled = !busy && e.supported) {
                                busy = true
                                scope.launch { result = vm.previewMarketPlugin(e, r); busy = false }
                            }.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(e.name, color = if (e.supported) Mx.Text else Mx.Sub, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                            if (e.description.isNotBlank()) Text(e.description, color = Mx.Sub, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                        Text(if (e.supported) "Open ›" else "Local only", color = Mx.Faint, fontSize = 12.sp)
                    }
                }
            }
            is Manifest.Import.Problem -> Text("⚠ ${r.message}", color = Mx.Danger, fontSize = 13.sp)
            is Manifest.Import.Fetch, null -> {}
        }
        Spacer(Modifier.height(20.dp))
        Text("Make your own plugin", color = Mx.Text, fontSize = 15.sp, fontWeight = FontWeight.Medium)
        Spacer(Modifier.height(4.dp))
        Text(
            "Put a maginx-plugin.json in a GitHub repo. Each tool is an HTTP call; {name} is filled from the tool's arguments or the plugin's settings:",
            color = Mx.Sub, fontSize = 13.sp
        )
        Spacer(Modifier.height(6.dp))
        Text(
            MANIFEST_SAMPLE, color = Mx.Text, fontSize = 11.sp, fontFamily = FontFamily.Monospace,
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Mx.Surface).padding(10.dp)
        )
    }
}

/** What the universal installer found: cloud / built-in plugins (each installs like a store card) and skills (one tap). */
@Composable
private fun BundleView(vm: MxViewModel, r: Manifest.Import.Bundle, onInstall: (PluginDef) -> Unit) {
    var skillMsg by remember(r) { mutableStateOf<String?>(null) }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Mx.Surface).padding(14.dp)) {
        Text(r.title, color = Mx.Text, fontSize = 16.sp, fontWeight = FontWeight.Medium)
        Spacer(Modifier.height(4.dp))
        Text(r.note, color = Mx.Sub, fontSize = 13.sp)
        r.warnings.take(6).forEach { w -> Text("• $w", color = Mx.Faint, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp)) }
    }
    Spacer(Modifier.height(8.dp))
    if (r.plugins.isNotEmpty()) {
        Text("Plugins (upgrades: new tools)", color = Mx.Sub, fontSize = 13.sp)
        Spacer(Modifier.height(6.dp))
        r.plugins.forEach { p ->
            StoreCard(vm, p, onInstall, onOpen = { })
            Spacer(Modifier.height(8.dp))
        }
    }
    if (r.skills.isNotEmpty()) {
        vm.skillTick
        val have = vm.userSkills.map { it.id }.toSet()
        val missing = r.skills.filter { it.id !in have }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Skills (wired into the AI's brain)", color = Mx.Sub, fontSize = 13.sp, modifier = Modifier.weight(1f))
            Text(
                if (missing.isEmpty()) "Added ✓" else if (missing.size == r.skills.size) "Add all ${r.skills.size}" else "Add ${missing.size} more",
                color = Color.Black, fontSize = 13.sp, fontWeight = FontWeight.Medium,
                modifier = Modifier.clip(RoundedCornerShape(50)).background(if (missing.isEmpty()) Mx.Sub else Color.White)
                    .clickable(enabled = missing.isNotEmpty()) {
                        val n = vm.addSkills(r.skills)
                        skillMsg = "$n skill${if (n == 1) "" else "s"} added. They're in Plugins → Skills and join the AI's prompt from your next message."
                    }.padding(horizontal = 14.dp, vertical = 7.dp)
            )
        }
        skillMsg?.let { Text(it, color = Color(0xFFB7F7CF), fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp)) }
        Spacer(Modifier.height(6.dp))
        r.skills.forEach { sk ->
            val added = sk.id in have
            Row(
                Modifier.fillMaxWidth().padding(bottom = 6.dp).clip(RoundedCornerShape(14.dp)).background(Mx.Surface).padding(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(if (sk.kind == "command") "⌨️" else "🧠", fontSize = 18.sp)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(sk.name, color = Mx.Text, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                    if (sk.description.isNotBlank()) Text(sk.description, color = Mx.Sub, fontSize = 12.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
                }
                Text(
                    if (added) "Added" else "Add", color = if (added) Mx.Sub else Mx.Text, fontSize = 12.sp,
                    modifier = Modifier.clip(RoundedCornerShape(50)).background(Mx.Pill).clickable(enabled = !added) { vm.addSkills(listOf(sk)) }
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }
        }
    }
    if (r.plugins.isEmpty() && r.skills.isEmpty()) Text("Nothing MAGIN X can install from this.", color = Mx.Sub, fontSize = 13.sp)
}

private const val MANIFEST_SAMPLE = """{
  "maginx_plugin": 1,
  "id": "cat-facts",
  "name": "Cat Facts",
  "icon": "🐱",
  "description": "Random cat facts.",
  "tools": [{
    "name": "random_fact",
    "description": "Get a random cat fact",
    "input_schema": { "type": "object", "properties": {} },
    "http": { "method": "GET", "url": "https://catfact.ninja/fact" }
  }]
}"""

// ---------------------------------------------------------------------------------------------------- shared

@Composable
private fun Section(text: String) {
    Text(text, color = Mx.Sub, fontSize = 14.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(start = 4.dp, top = 8.dp))
}



@Composable
private fun SettingField(label: String, value: String, secret: Boolean, hint: String, onChange: (String) -> Unit) {
    var show by remember { mutableStateOf(false) }
    val placeholder: (@Composable () -> Unit)? = if (hint.isNotBlank() && !hint.startsWith("set:")) {
        { Text(hint) }
    } else null
    val eye: (@Composable () -> Unit)? = if (secret) {
        { TextButton(onClick = { show = !show }) { Text(if (show) "Hide" else "Show", fontSize = 12.sp) } }
    } else null
    OutlinedTextField(
        value = value, onValueChange = onChange, singleLine = true,
        label = { Text(label) },
        placeholder = placeholder,
        visualTransformation = if (secret && !show) PasswordVisualTransformation() else VisualTransformation.None,
        trailingIcon = eye,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = Mx.Blue, unfocusedBorderColor = Mx.Line, focusedTextColor = Mx.Text, unfocusedTextColor = Mx.Text,
            cursorColor = Mx.Blue, focusedLabelColor = Mx.Blue, unfocusedLabelColor = Mx.Sub
        )
    )
}

/** Install-time settings (e.g. an API key a remote server requires). */
@Composable
private fun SetupDialog(p: PluginDef, onClose: () -> Unit, onInstall: (Map<String, String>) -> Unit) {
    val values = remember { mutableStateMapOf<String, String>() }
    val ready = p.settings.all { !it.required || it.hint.startsWith("set:") || values[it.key].orEmpty().isNotBlank() }
    AlertDialog(
        onDismissRequest = onClose,
        containerColor = Mx.Surface,
        title = { Text("${p.icon} ${p.name}", color = Mx.Text) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(p.description, color = Mx.Sub, fontSize = 13.sp)
                p.settings.forEach { s ->
                    SettingField(s.label + if (s.required) "" else " (optional)", values[s.key].orEmpty(), s.secret, s.hint) { values[s.key] = it }
                }
                Text("Keys stay on this phone and are only sent to this plugin's server.", color = Mx.Faint, fontSize = 12.sp)
            }
        },
        confirmButton = { TextButton(onClick = { onInstall(values.toMap()) }, enabled = ready) { Text("Install") } },
        dismissButton = { TextButton(onClick = onClose) { Text("Cancel") } }
    )
}

private val TRY_PROMPTS = mapOf(
    "fetch" to "Read https://modelcontextprotocol.io and tell me what MCP is in 3 bullet points",
    "memory" to "Remember that my favourite anime is Solo Leveling",
    "thinking" to "Think step by step: plan a 7-day study schedule for exams in maths, physics and chemistry",
    "filesystem" to "Write a short packing list for a weekend trip to notes/packing.md",
    "github" to "What are the most starred MCP server repos on GitHub right now?"
)

/** Detail sheet for an installed plugin: settings, tools, status, refresh, uninstall. */
@Composable
private fun PluginDetail(vm: MxViewModel, id: String, onClose: () -> Unit, onTry: (String) -> Unit, onToast: (String) -> Unit) {
    val entry = vm.installedPlugins().firstOrNull { it.first.id == id }
    if (entry == null) {
        LaunchedEffect(id) { onClose() }
        return
    }
    val p = entry.first
    val uri = LocalUriHandler.current
    val values = remember(id) { mutableStateMapOf<String, String>().apply { p.settings.forEach { s -> put(s.key, vm.pluginSetting(id, s.key)) } } }
    var allTools by remember { mutableStateOf(false) }
    var confirmRemove by remember { mutableStateOf(false) }
    var refreshing by remember { mutableStateOf(false) }
    var signingIn by remember { mutableStateOf(false) }
    var signInLink by remember { mutableStateOf<String?>(null) }
    var signInMessage by remember(id) { mutableStateOf<String?>(null) }
    val clip = LocalClipboardManager.current
    val context = LocalContext.current
    fun sessionStatus(): Int = runCatching {
        val snapshot = InstaDmSession(context).snapshot()
        when { snapshot.unreadable -> -1; snapshot.cookies != null -> 1; else -> 0 }
    }.getOrDefault(-1)
    // Keep only a status flag in UI state, not the session cookies.
    var instaSession by remember(id) { mutableStateOf(if (p.native == "instadm-experimental") sessionStatus() else 0) }
    val instaCoreAvailable = remember { runCatching { Class.forName("com.goldrift.instadm.core.mobile.Mobile") }.isSuccess }
    val instaLogin = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        instaSession = sessionStatus()
        onToast(if (it.resultCode == android.app.Activity.RESULT_OK) "Session saved on this phone. A successful inbox read is still needed to verify it." else "Instagram sign-in was not completed.")
    }
    val status = vm.pluginStatus(id)
    val needsSignIn = p.kind == "mcp" && vm.pluginNeedsSignIn(id)
    val signedIn = p.kind == "mcp" && vm.pluginSignedIn(id)
    fun startSignIn() {
        if (signingIn) return
        signingIn = true
        signInMessage = null
        signInLink = null
        vm.signInPlugin(id) { link, err ->
            signingIn = false
            if (link == null) {
                signInMessage = "Couldn't start sign-in: ${err ?: "The server didn't provide a sign-in page."}"
                return@signInPlugin
            }
            signInLink = link
            // OAuth must leave the app, not be routed into its own WebView. Keep failures visible in this dialog.
            val opened = runCatching {
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(link)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }.isSuccess
            signInMessage = if (opened) "Complete sign-in in your browser, then return to MAGIN X."
                else "Couldn't open a browser. Copy the sign-in link below and open it in your browser."
        }
    }
    AlertDialog(
        onDismissRequest = onClose,
        containerColor = PluginStyle.Surface,
        title = {
            Column {
                Text("PLUGIN DETAILS", color = PluginStyle.Accent, fontSize = 10.sp, letterSpacing = 1.5.sp, fontWeight = FontWeight.Bold)
                Text("${p.icon} ${p.name}", color = PluginStyle.White)
                Text(listOf(p.kindLabel, p.author, "v" + p.version).filter { it.isNotBlank() }.joinToString(" · "), color = Mx.Faint, fontSize = 12.sp)
            }
        },
        text = {
            Column(Modifier.heightIn(max = 520.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(p.description, color = Mx.Sub, fontSize = 13.sp)
                val look = com.absolute.maginx.plugins.Looks.of(p)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    CategoryTag(look.category, Color(look.accent))
                    LatencyBadge(com.absolute.maginx.plugins.Looks.latency(look))
                }
                CodeVisual(look)
                Text("Example: “${look.example}”", color = Mx.Sub, fontSize = 12.sp)
                if (status.isNotBlank()) Text(
                    if (refreshing) "Connecting…" else status,
                    color = if (status.startsWith("⚠") || status.startsWith("Needs")) Color(0xFFFFB74D) else Mx.Sub, fontSize = 12.sp
                )
                p.url?.let { u -> Text(u, color = Mx.Faint, fontSize = 12.sp, fontFamily = FontFamily.Monospace) }
                if (needsSignIn) {
                    PluginSignInPanel(p.name, signingIn, signInMessage, signInLink != null, ::startSignIn) {
                        signInLink?.let { clip.setText(AnnotatedString(it)); signInMessage = "Sign-in link copied. Open it in your browser; don't share it." }
                    }
                } else if (signedIn) Text("✓ Signed in", color = Color(0xFF81C784), fontSize = 12.sp)
                if (p.homepage.startsWith("http")) Text(
                    "Website ↗", color = Mx.Blue, fontSize = 13.sp,
                    modifier = Modifier.clickable { runCatching { uri.openUri(p.homepage) } }
                )
                if (p.settings.isNotEmpty()) {
                    Text("Settings", color = Mx.Text, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                    p.settings.forEach { s ->
                        SettingField(s.label + if (s.required) "" else " (optional)", values[s.key].orEmpty(), s.secret, s.hint) { values[s.key] = it }
                    }
                    Text(
                        "Save settings", color = Color.Black, fontSize = 13.sp, fontWeight = FontWeight.Medium,
                        modifier = Modifier.clip(RoundedCornerShape(50)).background(Color.White).clickable {
                            p.settings.forEach { s -> vm.setPluginSetting(id, s.key, values[s.key].orEmpty()) }
                            onToast("Saved ${p.name} settings.")
                        }.padding(horizontal = 14.dp, vertical = 7.dp)
                    )
                }
                if (p.native == "instadm-experimental") {
                    Text(when {
                        !instaCoreAvailable -> "This build does not include the InstaDM core. Sign-in is unavailable."
                        Build.VERSION.SDK_INT < 28 -> "Experimental sign-in requires Android 9 or newer."
                        instaSession == -1 -> "Saved session cannot be read. Delete it or sign in again."
                        instaSession == 1 -> "Session saved on this device; connection not yet verified."
                        else -> "Not signed in. This unofficial connector may expose private messages and Instagram may restrict your account."
                    }, color = Mx.Sub, fontSize = 12.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (instaCoreAvailable && Build.VERSION.SDK_INT >= 28 && entry.second) Chip(if (instaSession == 1) "Change account" else "Connect Instagram") {
                            instaLogin.launch(Intent(context, InstaDmLoginActivity::class.java))
                        }
                        if (instaSession == 1 || instaSession == -1) Chip("Delete session") {
                            val deleted = runCatching { InstaDmSession(context).clear() }.isSuccess
                            instaSession = sessionStatus()
                            onToast(if (deleted) "Local session deleted. This does not revoke Instagram's server-side session." else "Couldn't delete the local session. Try again.")
                        }
                    }
                    Text("Switch off blocks new calls but cannot stop an in-flight request. Experimental direct-message sending requires a full draft review and OK; group sending is unavailable.", color = Mx.Sub, fontSize = 12.sp)
                }
                when (p.native) {
                    "memory" -> {
                        val n = vm.memoryEntityCount()
                        Text("Knows $n thing${if (n == 1) "" else "s"} about you and your world (stored only on this phone).", color = Mx.Sub, fontSize = 12.sp)
                        if (n > 0) Text(
                            "Clear plugin memory", color = Mx.Danger, fontSize = 13.sp,
                            modifier = Modifier.clickable { vm.clearPluginMemory(); onToast("Plugin memory cleared.") }
                        )
                    }
                    "filesystem" -> {
                        val files = vm.workspaceFiles()
                        Text(
                            if (files.isEmpty()) "No files yet. Ask MAGIN X to save notes or code and they appear in /workspace."
                            else "Files in /workspace:\n" + files.take(25).joinToString("\n") { "• $it" } + if (files.size > 25) "\n…and ${files.size - 25} more" else "",
                            color = Mx.Sub, fontSize = 12.sp
                        )
                    }
                }
                Text("Tools (${p.tools.size})", color = Mx.Text, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                if (p.tools.isEmpty()) Text(
                    if (p.kind == "mcp") "Tap Refresh to connect and load this server's tools." else "No tools.",
                    color = Mx.Sub, fontSize = 12.sp
                )
                (if (allTools) p.tools else p.tools.take(5)).forEach { t ->
                    Column {
                        Text(t.name, color = Mx.Text, fontSize = 13.sp, fontFamily = FontFamily.Monospace)
                        if (t.description.isNotBlank()) Text(t.description.lines().first().take(160), color = Mx.Sub, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
                if (p.tools.size > 5) Text(
                    if (allTools) "Show fewer" else "Show all ${p.tools.size}", color = Mx.Blue, fontSize = 13.sp,
                    modifier = Modifier.clickable { allTools = !allTools }
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                    Chip("Try it") { onTry(p.native?.let { n -> TRY_PROMPTS[n] } ?: com.absolute.maginx.plugins.Looks.of(p).example) }
                    if (p.kind == "mcp") Chip(if (refreshing) "Refreshing…" else "Refresh") {
                        if (!refreshing) {
                            refreshing = true
                            vm.refreshPlugin(id) { e -> refreshing = false; onToast(e?.let { "⚠ $it" } ?: "${p.name} connected.") }
                        }
                    }
                    if (signedIn) Chip("Sign out") { vm.signOutPlugin(id) { onToast("Signed out of ${p.name}.") } }
                    else if (p.kind == "mcp" && vm.pluginUsesSignIn(id) && !needsSignIn) Chip(if (signingIn) "Opening…" else "Sign in") { startSignIn() }
                    Chip(if (confirmRemove) "Tap again to remove" else "Uninstall") {
                        if (confirmRemove) { vm.uninstallPlugin(id) { error -> if (error == null) { onToast("${p.name} removed."); onClose() } else onToast(error) } } else confirmRemove = true
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text("Done") } }
    )
}

@Composable
internal fun PluginSignInPanel(name: String, busy: Boolean, message: String?, canCopy: Boolean, onSignIn: () -> Unit, onCopy: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color(0x22FFB74D)).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text("Sign in to connect", color = Mx.Text, fontSize = 14.sp, fontWeight = FontWeight.Medium)
        Text("$name requires sign-in. MAGIN X will open its authorization page in your phone's browser.", color = Mx.Sub, fontSize = 12.sp)
        if (busy) Text("Preparing sign-in… this can take a moment.", color = Mx.Sub, fontSize = 12.sp)
        message?.let { Text(it, color = Color(0xFFFFB74D), fontSize = 12.sp) }
        Text(
            if (busy) "Opening…" else "Sign in", color = Color.Black, fontSize = 13.sp, fontWeight = FontWeight.Medium,
            modifier = Modifier.clip(RoundedCornerShape(50)).background(Color.White)
                .clickable(enabled = !busy, onClick = onSignIn).padding(horizontal = 16.dp, vertical = 8.dp)
        )
        if (canCopy) Text("Copy sign-in link", color = Mx.Blue, fontSize = 13.sp, modifier = Modifier.clickable(onClick = onCopy))
    }
}

// ---------------------------------------------------------------------------------------------------- Skills

/** Skills: expert rule-sets the AI follows when they fit the request (coding, Android, visuals, planning, roast). */
@Composable
private fun SkillsTab(vm: MxViewModel, modifier: Modifier) {
    val count = vm.activeSkillCount()
    vm.skillTick
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp), modifier = modifier.navigationBarsPadding()) {
        item { PluginIntro("YOUR INSTRUCTIONS", "Make every answer yours.", "Skills add guidance when a request fits. Review the rules and choose what is on.") }
        item { PluginBanner("Guidance, not a tool", "$count of ${com.absolute.maginx.ai.Skills.every().size} skills on · Safety, truth and your instructions come first.") }
        com.absolute.maginx.ai.Skills.categories.forEach { cat ->
            item(key = "cat_$cat") { Section(cat) }
            items(com.absolute.maginx.ai.Skills.every().filter { it.category == cat }, key = { "sk_" + it.id }) { sk -> SkillCard(vm, sk) }
            if (cat == "Roast") item(key = "heat") {
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Pro.Card).border(1.dp, Pro.Zinc800, RoundedCornerShape(18.dp)).padding(14.dp)
                ) {
                    Text("Roast tier", color = Mx.Text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    Text("Hot = witty and deadpan · Spicy = ruthless, 3+ quoted exhibits · Savage = hook, receipts, mic-drop verdict", color = Mx.Sub, fontSize = 12.sp)
                    Spacer(Modifier.height(10.dp))
                    HeatBar(vm.heat, { vm.setHeatPref(it) })
                    Spacer(Modifier.height(8.dp))
                    Text("Send a PDF, CV or website link in PSYCHOROAST mode: MAGIN X scans it, pulls exact quotes, then writes the roast around them.", color = Mx.Faint, fontSize = 12.sp)
                }
            }
        }
    }
}

@Composable
private fun SkillCard(vm: MxViewModel, sk: com.absolute.maginx.ai.Skill) {
    val on = vm.skillOn(sk)
    val accent = when (sk.category) {
        "Coding" -> Color(0xFF22C55E); "Android" -> Color(0xFF3DDC84); "Visuals" -> Color(0xFFA78BFA); "Planning" -> Color(0xFFEC4899)
        "Installed" -> Color(0xFF38BDF8); else -> Color(0xFFEF4444)
    }
    var open by remember { mutableStateOf(false) }
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(PluginStyle.Surface)
            .border(1.dp, if (on) PluginStyle.Accent.copy(alpha = 0.45f) else PluginStyle.Outline, RoundedCornerShape(18.dp)).clickable { open = !open }.padding(14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(Pro.Glass).border(1.dp, accent.copy(alpha = 0.4f), RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
                Text(sk.icon, fontSize = 19.sp)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(sk.name, color = Mx.Text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 3.dp)) {
                    CategoryTag(sk.category, accent)
                    Text(sk.id, color = Mx.Faint, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                }
            }
            NeonToggle(on, accent) { vm.setSkill(sk, it) }
        }
        if (sk.installed) Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("From ${sk.source}", color = Mx.Faint, fontSize = 11.sp, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                "Remove", color = Mx.Danger, fontSize = 12.sp,
                modifier = Modifier.clip(RoundedCornerShape(50)).background(Mx.Pill).clickable { vm.removeSkill(sk.id) }.padding(horizontal = 12.dp, vertical = 5.dp)
            )
        }
        Spacer(Modifier.height(8.dp))
        Text(sk.description, color = Mx.Sub, fontSize = 13.sp, lineHeight = 18.sp)
        if (open) {
            Spacer(Modifier.height(8.dp))
            Text(
                sk.instruction, color = Pro.Ink, fontSize = 11.sp, lineHeight = 15.sp, fontFamily = FontFamily.Monospace,
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Pro.Glass).border(1.dp, Pro.GlassLine, RoundedCornerShape(10.dp)).padding(10.dp)
            )
        } else Text("Tap to see the exact rules", color = Mx.Faint, fontSize = 11.sp, modifier = Modifier.padding(top = 4.dp))
    }
}
