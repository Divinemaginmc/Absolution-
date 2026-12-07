package com.absolute.maginx.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.absolute.maginx.MxViewModel
import com.absolute.maginx.agent.AgentService

/**
 * The right-edge panel of the command-bar shell: live facts only (phone link, fast lane, engines, memory,
 * voice, mode) — no settings buried here, every row jumps to the page that owns the toggle.
 */
@Composable
fun StatusPanel(vm: MxViewModel, onGo: (Page) -> Unit, onClose: () -> Unit) {
    LaunchedEffect(vm.pluginsTick) { vm.refreshLinkChip() }
    val fastLane = AgentService.live != null
    val engines = vm.installedPlugins()
    val active = engines.count { it.second }
    Column(
        Modifier.fillMaxHeight().width(304.dp).background(Mx.Surface)
            .border(1.dp, Mx.Line).statusBarsPadding().navigationBarsPadding()
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("STATUS", color = Mx.Sub, fontSize = 12.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace, letterSpacing = 2.sp)
            Spacer(Modifier.weight(1f))
            Icon(Icons.Outlined.Close, "Close", tint = Mx.Faint, modifier = Modifier.size(20.dp).clip(CircleShape).clickable(onClick = onClose).padding(2.dp))
        }
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 12.dp)) {
            StatusRow("phone link", if (vm.phoneLinkUp) "live" else "off", if (vm.phoneLinkUp) Mx.Ok else Mx.Faint, "adb + tools") { onGo(Page.Connect) }
            StatusRow("fast lane", if (fastLane) "on · ms actions" else "off · adb only", if (fastLane) Mx.Ok else Mx.Faint, "agent service") { onGo(Page.Connect) }
            StatusRow("engines", "$active active · ${engines.size} installed", if (active > 0) Mx.Text else Mx.Faint, "plugins") { onGo(Page.Plugins) }
            StatusRow("memory", if (vm.memoryOn) "on" else "off", if (vm.memoryOn) Mx.Ok else Mx.Faint, "what MAGIN X remembers") { onGo(Page.Memory) }
            StatusRow("voice", vm.activeVoice.name, Mx.Text, "taps to change") { onGo(Page.Voices) }
            StatusRow("mode", if (vm.agentMode) "agent" else "chat", if (vm.agentMode) Mx.Brand else Mx.Text, "tap to switch") {
                vm.setAgentModePref(!vm.agentMode)
                vm.toast = if (vm.agentMode) "Agent mode: jobs run step by step until done." else "Chat mode"
            }
            StatusRow("deep think", if (vm.deep) "on" else "off", if (vm.deep) Mx.Ok else Mx.Faint, "longer, heavier answers") { vm.setDeepPref(!vm.deep) }
            StatusRow("terminal", "$ cmd in chat", Mx.Teal, "runs on this phone's Termux") { vm.toast = "Type \$ <command> in the chat — it runs on Termux, then MAGIN X explains the output." }
        }
        Row(
            Modifier.fillMaxWidth().clickable { onGo(Page.Settings) }.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("settings ›", color = Mx.Sub, fontSize = 13.sp, fontFamily = FontFamily.Monospace)
            Spacer(Modifier.weight(1f))
            Text("MAGIN X", color = Mx.Brand, fontSize = 11.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
        }
    }
}

@Composable
private fun StatusRow(label: String, value: String, dot: Color, hint: String, onClick: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(7.dp).clip(CircleShape).background(dot))
            Spacer(Modifier.size(10.dp))
            Text(label, color = Mx.Sub, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
            Spacer(Modifier.weight(1f))
            Text(value, color = Mx.Text, fontSize = 13.sp, fontWeight = FontWeight.Medium)
        }
        Text(hint, color = Mx.Faint, fontSize = 10.sp, modifier = Modifier.padding(start = 17.dp, top = 3.dp))
    }
}
