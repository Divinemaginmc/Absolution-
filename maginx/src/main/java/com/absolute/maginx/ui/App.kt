package com.absolute.maginx.ui

import android.content.Intent
import android.speech.RecognizerIntent
import android.widget.Toast
import androidx.compose.ui.platform.LocalContext
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.absolute.maginx.MxViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun MxApp(vm: MxViewModel) {
    var splash by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) { delay(900); splash = false }
    val ctx = LocalContext.current
    // Authentication feedback must also be visible while the shell is locked.
    LaunchedEffect(vm.toast) {
        vm.toast?.let { Toast.makeText(ctx, it, Toast.LENGTH_LONG).show(); vm.toast = null }
    }
    Box(Modifier.fillMaxSize().background(Mx.Bg)) {
        when {
            splash -> Splash()
            vm.account == null -> SignInGate(vm)
            else -> Shell(vm)
        }
    }
}

@Composable
private fun Splash() {
    Box(Modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            MxFace(120.dp)
            Spacer(Modifier.height(18.dp))
            PixelWordmark(24.dp)
        }
    }
}

/** Both methods establish the same MAGIN X session. There is no guest/skip path. */
@Composable
internal fun SignInGate(vm: MxViewModel) {
    var emailOpen by remember { mutableStateOf(false) }
    val ctx = LocalContext.current
    SignInGateContent(
        configured = vm.cloudReady,
        busy = vm.signingIn,
        error = vm.signInError,
        onGoogle = { ctx.activityForSignIn()?.let { vm.signInWithGoogle(it) }
            ?: run { vm.signInError = "Couldn't open Google sign-in. Try again." } },
        onEmail = { emailOpen = true }
    )
    if (emailOpen) EmailSignInDialog(vm) { emailOpen = false }
}

private fun android.content.Context.activityForSignIn(): android.app.Activity? {
    var current: android.content.Context? = this
    while (current is android.content.ContextWrapper) {
        if (current is android.app.Activity) return current
        current = current.baseContext
    }
    return null
}

@Composable
internal fun SignInGateContent(configured: Boolean, busy: Boolean, error: String?, onGoogle: () -> Unit, onEmail: () -> Unit) {
    Column(
        Modifier.fillMaxSize().background(Color.Black).statusBarsPadding().navigationBarsPadding()
            .verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        MxFace(88.dp)
        Spacer(Modifier.height(18.dp))
        PixelWordmark(22.dp)
        Spacer(Modifier.height(18.dp))
        Text("Sign in to continue", color = Mx.Text, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
        Spacer(Modifier.height(8.dp))
        Text("Use your MAGIN X account or continue with Google.", color = Mx.Sub, fontSize = 15.sp, textAlign = TextAlign.Center)
        Spacer(Modifier.height(24.dp))
        SignInButton(if (busy) "Signing in…" else "Continue with Google", Color.White, Color.Black, configured && !busy, onGoogle)
        Spacer(Modifier.height(10.dp))
        SignInButton("Use a MAGIN X account", Mx.Surface2, Color.White, configured && !busy, onEmail)
        if (!configured) {
            Spacer(Modifier.height(14.dp))
            Text("Account sign-in isn't configured in this build. Your local chats have not been deleted.",
                color = Mx.Danger, fontSize = 13.sp, textAlign = TextAlign.Center)
        } else if (!error.isNullOrBlank()) {
            Spacer(Modifier.height(14.dp))
            Text(error, color = Mx.Danger, fontSize = 13.sp, textAlign = TextAlign.Center)
        }
        Spacer(Modifier.height(20.dp))
        Text("Sign-in needs an internet connection. Existing chats on this phone will be synced to the account you choose. " +
            "A saved session can be used offline; your local chats are not deleted when you sign out.",
            color = Mx.Faint, fontSize = 12.sp, textAlign = TextAlign.Center)
    }
}

@Composable
private fun SignInButton(label: String, bg: Color, fg: Color, enabled: Boolean, onClick: () -> Unit) {
    Text(
        label, color = if (enabled) fg else Mx.Faint, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(50)).background(if (enabled) bg else Mx.Pill)
            .clickable(enabled = enabled, onClick = onClick).padding(vertical = 16.dp)
    )
}

@Composable
private fun Shell(vm: MxViewModel) {
    val stack = remember { mutableStateListOf<Page>(Page.Home) }
    var viewer by remember { mutableStateOf<String?>(null) }
    val page = stack.last()
    // The command-bar shell: left edge = menu (chats, pages), right edge = live status panel.
    var menuOpen by remember { mutableStateOf(false) }
    var statusOpen by remember { mutableStateOf(false) }

    fun go(p: Page) {
        menuOpen = false; statusOpen = false
        if (p == Page.Home) { while (stack.size > 1) stack.removeAt(stack.lastIndex) } else stack.add(p)
    }
    fun back() { if (stack.size > 1) stack.removeAt(stack.lastIndex) }
    fun home() { while (stack.size > 1) stack.removeAt(stack.lastIndex); menuOpen = false; statusOpen = false }

    // Back NEVER leaves the app (the owner's rule): panels close first, pages pop, sub-views in Full Termux
    // return to the terminal canvas, and at Home/Terminal the press is consumed and does nothing at all.
    BackHandler(enabled = true) {
        when {
            menuOpen -> menuOpen = false
            statusOpen -> statusOpen = false
            stack.size > 1 -> back()
            vm.termuxMode && vm.termux.tab != com.absolute.maginx.termux.TermuxConsole.TAB_CONSOLE -> {
                vm.termux.tab = com.absolute.maginx.termux.TermuxConsole.TAB_CONSOLE
            }
            else -> { /* Home: stay put — the app does not leave */ }
        }
    }

    // No swipe gestures anywhere (the owner's call): tapping the MAGIN X wordmark opens the left menu,
    // tapping the ADB Live chip opens the right status panel, and tapping `$` toggles Full Isolated Graphical Termux.
    Box(Modifier.fillMaxSize().background(Mx.Bg)) {
        androidx.compose.runtime.CompositionLocalProvider(
            LocalOpenLink provides { url: String -> vm.openLink(url) },
            LocalOpenTermux provides { cmd: String ->
                vm.setTermuxModePref(true)
                home()
                vm.termux.openInteractive(cmd)
            }
        ) {
        // Pages slide like a stack: deeper slides in from the right, back slides in from the left, same-level fades.
        AnimatedContent(targetState = Triple(stack.size, page, page == Page.Home && vm.termuxMode), transitionSpec = {
            val d = targetState.first - initialState.first
            when {
                d > 0 -> (slideInHorizontally(tween(260)) { it / 3 } + fadeIn(tween(260))) togetherWith
                    (slideOutHorizontally(tween(200)) { -it / 5 } + fadeOut(tween(150)))
                d < 0 -> (slideInHorizontally(tween(260)) { -it / 3 } + fadeIn(tween(260))) togetherWith
                    (slideOutHorizontally(tween(200)) { it / 5 } + fadeOut(tween(150)))
                else -> fadeIn(tween(180)) togetherWith fadeOut(tween(140))
            }
        }, label = "page") { st ->
            val p = st.second
            val fullTermux = st.third
            when {
                p == Page.Home && fullTermux -> TermuxConsoleScreen(
                    vm = vm,
                    onBack = { vm.setTermuxModePref(false) },
                    onLinux = { go(Page.Linux) },
                    onChat = { vm.setTermuxModePref(false); home() }
                )
                p == Page.Home -> ChatScreen(vm, onMenu = { menuOpen = true }, onStatus = { statusOpen = true }, onTermux = { vm.setTermuxModePref(true) }, onVoice = { go(Page.Voice) }, onImage = { viewer = it })
                p == Page.Video -> VideoStudioScreen(vm, onBack = { back() }, onLinux = { go(Page.Linux) })
                p == Page.Images -> ImagesScreen(vm, onBack = { back() }, onImage = { viewer = it })
                p == Page.Library -> LibraryScreen(vm, onBack = { back() }, onImage = { viewer = it }, onAsk = { home() })
                p == Page.Customize -> CustomizeScreen(vm, onBack = { back() }, go = { go(it) })
                p == Page.Plugins -> PluginsScreen(vm, onBack = { back() }, onTry = { ex -> vm.setTermuxModePref(false); vm.newChat(); vm.send(ex); home() })
                p == Page.Explore -> ExploreScreen(vm, onBack = { back() }, onStart = { vm.setTermuxModePref(false); home() })
                p == Page.Projects -> ProjectsScreen(vm, onBack = { back() }, open = { go(Page.ProjectDetail(it)) })
                p is Page.ProjectDetail -> ProjectDetailScreen(vm, p.id, onBack = { back() }, onOpenChat = { vm.setTermuxModePref(false); home() })
                p == Page.Settings -> SettingsScreen(vm, onBack = { back() }, go = { go(it) })
                p == Page.UiReferences -> UiReferencesScreen(onBack = { back() })
                p == Page.Memory -> MemoryScreen(vm, onBack = { back() })
                p == Page.Instructions -> InstructionsScreen(vm, onBack = { back() })
                p == Page.Personality -> PersonalityScreen(vm, onBack = { back() })
                p == Page.Connect -> ConnectScreen(vm, onBack = { back() })
                p == Page.Voice -> VoiceScreen(vm, onClose = { back() }, onVoices = { go(Page.Voices) })
                p == Page.Voices -> VoicesScreen(vm, onBack = { back() })
                p == Page.Owner -> OwnerScreen(vm, onBack = { back() })
                p == Page.Linux -> LinuxScreen(vm, onBack = { back() })
                p == Page.Termux -> TermuxConsoleScreen(
                    vm = vm,
                    onBack = { vm.setTermuxModePref(false); back() },
                    onLinux = { go(Page.Linux) },
                    onChat = { vm.setTermuxModePref(false); home() }
                )
            }
        }
        }
        // (Edge gesture strips removed 8 Dec — taps own the menus now.)
        // Scrim + panels: the menu slides from the left edge, the status panel from the right edge.
        if (menuOpen || statusOpen) {
            Box(Modifier.fillMaxSize().background(Color(0x66000000)).clickable(enabled = true) { menuOpen = false; statusOpen = false })
        }
        AnimatedVisibility(
            visible = menuOpen, modifier = Modifier.align(Alignment.CenterStart),
            enter = slideInHorizontally(tween(220)) { -it } + fadeIn(tween(220)),
            exit = slideOutHorizontally(tween(180)) { -it } + fadeOut(tween(140))
        ) {
            Column(
                Modifier.fillMaxHeight().width(316.dp).background(Mx.Surface)
                    .border(width = 1.dp, color = Mx.Line).navigationBarsPadding()
            ) { DrawerContent(vm, go = { go(it) }, close = { home() }) }
        }
        AnimatedVisibility(
            visible = statusOpen, modifier = Modifier.align(Alignment.CenterEnd),
            enter = slideInHorizontally(tween(220)) { it } + fadeIn(tween(220)),
            exit = slideOutHorizontally(tween(180)) { it } + fadeOut(tween(140))
        ) {
            StatusPanel(
                vm,
                onGo = { go(it) },
                onClose = { statusOpen = false },
                onAsk = { cmd ->
                    vm.setTermuxModePref(false)
                    go(Page.Home)
                    vm.send("Explain how `$cmd` works on Termux, compare alternatives, and recommend the best setup.")
                },
                onGuideChat = { g -> vm.setTermuxModePref(false); go(Page.Home); vm.runGuideInChat(g) },
                onGuideTermux = { g -> vm.setTermuxModePref(true); go(Page.Home); vm.termux.install(g, autoRun = true) }
            )
        }
    }
    viewer?.let { path -> ImageViewer(vm, path) { viewer = null } }
    vm.browserUrl?.let { u -> androidx.compose.runtime.key(u) { InAppBrowser(u) { vm.browserUrl = null } } }
    ResearchEditDialog(vm)
    if (page == Page.Home) AnnouncementDialog(vm)
    GitHubDialog(vm)
    ToolConfirmDialog(vm)
}

/** Voice mode: tap the orb, talk, MAGIN X answers out loud. Loops until closed. */
@Composable
private fun VoiceScreen(vm: MxViewModel, onClose: () -> Unit, onVoices: () -> Unit) {
    var heard by remember { mutableStateOf("") }
    var waiting by remember { mutableStateOf(false) }
    var listening by remember { mutableStateOf(false) }
    val speech = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        listening = false
        val said = r.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
        if (!said.isNullOrBlank()) {
            heard = said
            waiting = true
            vm.send(said)
        }
    }
    fun listen() {
        vm.speaker.stop()
        listening = true
        val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_PROMPT, "Talk to MAGIN X")
        runCatching { speech.launch(i) }.onFailure { listening = false }
    }
    // When the answer finishes, read it aloud.
    LaunchedEffect(vm.streaming, waiting) {
        if (waiting && !vm.streaming) {
            waiting = false
            vm.current?.messages?.lastOrNull { it.role == "assistant" }?.let { if (!it.error) vm.speaker.speak(it.text) }
        }
    }
    val t = rememberInfiniteTransition(label = "orb")
    val pulse by t.animateFloat(0.92f, 1.08f, infiniteRepeatable(tween(if (vm.streaming) 420 else 1400), RepeatMode.Reverse), label = "p")
    val reply = vm.current?.messages?.lastOrNull { it.role == "assistant" }?.text.orEmpty()

    Column(Modifier.fillMaxSize().background(Color.Black).statusBarsPadding().navigationBarsPadding().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            when { listening -> "Listening…"; vm.streaming -> "Thinking…"; heard.isEmpty() -> "Tap the orb and talk"; else -> "Tap to reply" },
            color = Mx.Sub, fontSize = 16.sp, modifier = Modifier.padding(top = 12.dp)
        )
        val voice = vm.activeVoice
        Text(
            "${voice.emoji}  ${voice.name}  ›", color = Mx.Text, fontSize = 13.sp,
            modifier = Modifier.padding(top = 10.dp).clip(RoundedCornerShape(50)).background(Mx.Surface2)
                .clickable { vm.speaker.stop(); onVoices() }.padding(horizontal = 14.dp, vertical = 7.dp)
        )
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            Box(Modifier.scale(pulse).clip(CircleShape).clickable { listen() }) { MxFace(200.dp) }
        }
        if (heard.isNotEmpty()) Text("“$heard”", color = Mx.Text, fontSize = 15.sp, textAlign = TextAlign.Center)
        if (reply.isNotBlank() && heard.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            Box(Modifier.fillMaxWidth().height(120.dp).verticalScroll(rememberScrollState())) {
                Text(reply, color = Mx.Sub, fontSize = 14.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            }
        }
        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(40.dp), verticalAlignment = Alignment.CenterVertically) {
            RoundIcon(Icons.Outlined.Mic, "Talk", { listen() }, size = 64.dp, bg = Mx.Surface2)
            RoundIcon(Icons.Outlined.Close, "End", { vm.speaker.stop(); onClose() }, size = 64.dp, bg = Color(0xFF3A1212), tint = Color(0xFFFF6B6B))
        }
        Spacer(Modifier.height(12.dp))
    }
}
