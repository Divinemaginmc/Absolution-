package com.absolute.maginx.ui

import android.content.Intent
import android.speech.RecognizerIntent
import android.widget.Toast
import androidx.compose.ui.platform.LocalContext
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDrawerState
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
import com.absolute.maginx.ai.PromptBuilder
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun MxApp(vm: MxViewModel) {
    var splash by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) { delay(900); splash = false }
    Box(Modifier.fillMaxSize().background(Mx.Bg)) {
        AnimatedContent(
            targetState = when { splash -> 0; !vm.welcomeDone -> 1; else -> 2 },
            transitionSpec = { fadeIn(tween(260)) togetherWith fadeOut(tween(200)) },
            label = "root"
        ) { stage ->
            when (stage) {
                0 -> Splash()
                1 -> {
                    val act = LocalContext.current as? android.app.Activity
                    Welcome(
                        onContinue = { name -> if (name != null) vm.saveInstructions(name, vm.aboutWork, vm.aboutMore, vm.style); vm.finishWelcome() },
                        onGoogle = if (vm.cloudReady && act != null) ({ vm.signInWithGoogle(act); vm.finishWelcome() }) else null
                    )
                }
                else -> Shell(vm)
            }
        }
    }
}

@Composable
private fun Splash() {
    Box(Modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center) {
        MxOrb(84.dp)
    }
}

@Composable
private fun Welcome(onContinue: (String?) -> Unit, onGoogle: (() -> Unit)? = null) {
    var askName by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize().background(Color.Black).statusBarsPadding().navigationBarsPadding().padding(24.dp)) {
        Column(Modifier.weight(1f).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            MxOrb(72.dp, glow = true)
            Spacer(Modifier.height(18.dp))
            Text("MAGIN X", color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            Text("Your fun, brilliant AI bestie. Mentor, tutor, roast master, psychologist, or any vibe you want.", color = Mx.Sub, fontSize = 15.sp, textAlign = TextAlign.Center)
        }
        if (askName) {
            MxField(name, { name = it }, "Your name (optional)")
            Spacer(Modifier.height(12.dp))
            WelcomeButton("Continue", Color.White, Color.Black) { onContinue(name.trim().ifBlank { null }) }
        } else {
            if (onGoogle != null) {
                WelcomeButton("Continue with Google", Color.White, Color.Black) { onGoogle() }
                Spacer(Modifier.height(10.dp))
                WelcomeButton("Get started without an account", Mx.Surface2, Color.White) { askName = true }
            } else {
                WelcomeButton("Get started", Color.White, Color.Black) { askName = true }
            }
            Spacer(Modifier.height(4.dp))
            Text(
                "Skip",
                color = Mx.Sub, fontSize = 16.sp, textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(50)).clickable { onContinue(null) }.padding(14.dp)
            )
        }
        Text(
            "By continuing, you agree to the Terms and acknowledge the Privacy Policy. Chats stay on this phone unless you " +
                "sign in with Google to save them to your account; messages are sent to free AI engines to get answers.",
            color = Mx.Faint, fontSize = 12.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
        )
    }
}

@Composable
private fun WelcomeButton(label: String, bg: Color, fg: Color, onClick: () -> Unit) {
    Text(
        label, color = fg, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(50)).background(bg).clickable(onClick = onClick).padding(vertical = 16.dp)
    )
}

@Composable
private fun Shell(vm: MxViewModel) {
    val drawer = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val stack = remember { mutableStateListOf<Page>(Page.Home) }
    var viewer by remember { mutableStateOf<String?>(null) }
    val page = stack.last()

    fun go(p: Page) {
        scope.launch { drawer.close() }
        if (p == Page.Home) { while (stack.size > 1) stack.removeAt(stack.lastIndex) } else stack.add(p)
    }
    fun back() { if (stack.size > 1) stack.removeAt(stack.lastIndex) }
    fun home() { while (stack.size > 1) stack.removeAt(stack.lastIndex); scope.launch { drawer.close() } }

    BackHandler(enabled = drawer.isOpen || stack.size > 1) {
        if (drawer.isOpen) scope.launch { drawer.close() } else back()
    }

    ModalNavigationDrawer(
        drawerState = drawer,
        gesturesEnabled = page == Page.Home,
        scrimColor = Color(0x99000000),
        drawerContent = { DrawerContent(vm, go = { go(it) }, close = { home() }) }
    ) {
        AnimatedContent(targetState = page, transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(140)) }, label = "page") { p ->
            when (p) {
                Page.Home -> ChatScreen(vm, onMenu = { scope.launch { drawer.open() } }, onVoice = { go(Page.Voice) }, onImage = { viewer = it })
                Page.Images -> ImagesScreen(vm, onBack = { back() }, onImage = { viewer = it })
                Page.Library -> LibraryScreen(vm, onBack = { back() }, onImage = { viewer = it }, onAsk = { home() })
                Page.Saved -> SavedRepliesScreen(vm, onBack = { back() }, onOpenChat = { home() })
                Page.Prompts -> PromptsScreen(vm, onBack = { back() }, onUsePrompt = { prompt -> vm.draftInput = prompt; home() })
                Page.Customize -> CustomizeScreen(vm, onBack = { back() }, go = { go(it) })
                Page.Plugins -> PluginsScreen(vm, onBack = { back() }, onTry = { ex -> vm.newChat(); vm.send(ex); home() })
                Page.Explore -> ExploreScreen(vm, onBack = { back() }, onStart = { home() })
                Page.Projects -> ProjectsScreen(vm, onBack = { back() }, open = { go(Page.ProjectDetail(it)) })
                is Page.ProjectDetail -> ProjectDetailScreen(vm, p.id, onBack = { back() }, onOpenChat = { home() })
                Page.Settings -> SettingsScreen(vm, onBack = { back() }, go = { go(it) })
                Page.Memory -> MemoryScreen(vm, onBack = { back() })
                Page.Instructions -> InstructionsScreen(vm, onBack = { back() })
                Page.Personality -> PersonalityScreen(vm, onBack = { back() })
                Page.Connect -> ConnectScreen(vm, onBack = { back() })
                Page.Voice -> VoiceScreen(vm, onClose = { back() }, onVoices = { go(Page.Voices) })
                Page.Voices -> VoicesScreen(vm, onBack = { back() })
                Page.Owner -> OwnerScreen(vm, onBack = { back() })
            }
        }
    }
    viewer?.let { path -> ImageViewer(vm, path) { viewer = null } }
    if (page == Page.Home) AnnouncementDialog(vm)
    val ctx = LocalContext.current
    LaunchedEffect(vm.toast) {
        vm.toast?.let { Toast.makeText(ctx, it, Toast.LENGTH_LONG).show(); vm.toast = null }
    }
}

/** Voice mode: tap the orb, talk, MAGIN X answers out loud. Tap orb while speaking to stop, or enable Auto-continue. */
@Composable
private fun VoiceScreen(vm: MxViewModel, onClose: () -> Unit, onVoices: () -> Unit) {
    var heard by remember { mutableStateOf("") }
    var waiting by remember { mutableStateOf(false) }
    var listening by remember { mutableStateOf(false) }
    var autoContinue by remember { mutableStateOf(false) }
    var armedForAuto by remember { mutableStateOf(false) }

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
        armedForAuto = false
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
            vm.current?.messages?.lastOrNull { it.role == "assistant" }?.let {
                if (!it.error) {
                    armedForAuto = true
                    vm.speaker.speak(it.text)
                }
            }
        }
    }
    val speaking = vm.speaker.speaking
    // Optional hands-free loop: once spoken reply finishes cleanly, open mic for follow-up.
    var sawSpeaking by remember { mutableStateOf(false) }
    LaunchedEffect(speaking, armedForAuto, autoContinue) {
        if (speaking) {
            sawSpeaking = true
        } else if (sawSpeaking && armedForAuto && autoContinue && !listening && !vm.streaming) {
            sawSpeaking = false
            armedForAuto = false
            delay(400)
            listen()
        }
    }

    val t = rememberInfiniteTransition(label = "orb")
    val pulse by t.animateFloat(
        0.92f,
        if (speaking || vm.streaming) 1.11f else 1.06f,
        infiniteRepeatable(tween(if (speaking || vm.streaming) 380 else 1400), RepeatMode.Reverse),
        label = "p"
    )
    val replyRaw = vm.current?.messages?.lastOrNull { it.role == "assistant" }?.text.orEmpty()
    val replyClean = remember(replyRaw) { PromptBuilder.speakable(replyRaw) }
    val engineLabel = vm.speaker.lastEngine

    Column(Modifier.fillMaxSize().background(Color.Black).statusBarsPadding().navigationBarsPadding().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            when {
                listening -> "Listening…"
                vm.streaming -> "Thinking…"
                speaking -> "Speaking… (tap orb to interrupt)"
                heard.isEmpty() -> "Tap the orb and talk"
                else -> "Tap to reply"
            },
            color = if (speaking) Mx.Blue else Mx.Sub, fontSize = 16.sp, modifier = Modifier.padding(top = 12.dp)
        )
        Row(
            modifier = Modifier.padding(top = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val voice = vm.activeVoice
            Text(
                "${voice.emoji}  ${voice.name}  ›", color = Mx.Text, fontSize = 13.sp,
                modifier = Modifier.clip(RoundedCornerShape(50)).background(Mx.Surface2)
                    .clickable { vm.speaker.stop(); onVoices() }.padding(horizontal = 14.dp, vertical = 7.dp)
            )
            Text(
                if (autoContinue) "Hands-free: On" else "Hands-free: Off",
                color = if (autoContinue) Color.White else Mx.Sub,
                fontSize = 12.sp,
                fontWeight = if (autoContinue) FontWeight.SemiBold else FontWeight.Normal,
                modifier = Modifier.clip(RoundedCornerShape(50))
                    .background(if (autoContinue) Mx.Blue else Mx.Surface2)
                    .clickable { autoContinue = !autoContinue }
                    .padding(horizontal = 12.dp, vertical = 7.dp)
            )
        }
        if (speaking && engineLabel.isNotBlank()) {
            Text(engineLabel, color = Mx.Faint, fontSize = 11.sp, modifier = Modifier.padding(top = 6.dp))
        }
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            if (speaking || listening || vm.streaming) {
                Box(
                    Modifier.size(226.dp).scale(pulse).clip(CircleShape)
                        .border(1.5.dp, Mx.Blue.copy(alpha = 0.45f), CircleShape)
                )
            }
            Box(Modifier.scale(pulse).clip(CircleShape).clickable { if (speaking) vm.speaker.stop() else listen() }) {
                MxOrb(200.dp, glow = true)
            }
        }
        if (heard.isNotEmpty()) Text("“$heard”", color = Mx.Text, fontSize = 15.sp, textAlign = TextAlign.Center)
        if (replyClean.isNotBlank() && heard.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            Box(Modifier.fillMaxWidth().height(120.dp).verticalScroll(rememberScrollState())) {
                Text(replyClean, color = Mx.Sub, fontSize = 14.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            }
        }
        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(40.dp), verticalAlignment = Alignment.CenterVertically) {
            RoundIcon(
                Icons.Outlined.Mic,
                "Talk",
                { if (speaking) vm.speaker.stop() else listen() },
                size = 64.dp,
                bg = if (listening) Mx.Blue else Mx.Surface2
            )
            RoundIcon(Icons.Outlined.Close, "End", { vm.speaker.stop(); onClose() }, size = 64.dp, bg = Color(0xFF3A1212), tint = Color(0xFFFF6B6B))
        }
        Spacer(Modifier.height(12.dp))
    }
}
