package com.absolute.maginx.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

internal object CodexColors {
    val Background = Color(0xFF000000)
    val Surface = Color(0xFF171717)
    val Raised = Color(0xFF291719)
    val Outline = Color(0xFF8D292C)
    val Accent = Color(0xFFFF6A6C)
    val Muted = Color(0xFFB3A7A7)
}

/** The buttons operate on actual app state; the labels are actions, not unsupported slash commands. */
@Composable
internal fun CodexHeader(
    projectName: String?, agentMode: Boolean, expanded: Boolean,
    onMenu: () -> Unit, onStatus: () -> Unit, onSettings: () -> Unit, onNewChat: () -> Unit,
    onExpand: () -> Unit, onAgent: () -> Unit, onProjects: () -> Unit, onAttach: () -> Unit, onHelp: () -> Unit
) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val wordmark = if (maxWidth < 345.dp) 23.dp else 27.dp
            Row(Modifier.fillMaxWidth().heightIn(min = 54.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f).heightIn(min = 48.dp).clickable(onClick = onMenu)
                    .semantics { contentDescription = "Open menu" }, contentAlignment = Alignment.CenterStart) {
                    PixelWordmark(wordmark, red = true)
                }
                RoundIcon(Icons.Outlined.GraphicEq, "Connection status", onStatus, size = 44.dp, bg = Color.Transparent, tint = Color.White)
                RoundIcon(Icons.Outlined.EditNote, "New chat", onNewChat, size = 44.dp, bg = Color.Transparent, tint = Color.White)
                RoundIcon(Icons.Outlined.Settings, "Settings", onSettings, size = 44.dp, bg = Color.Transparent, tint = Color.White)
            }
        }
        Column(Modifier.fillMaxWidth().border(1.dp, CodexColors.Outline, RoundedCornerShape(3.dp))) {
            Row(Modifier.fillMaxWidth().heightIn(min = 42.dp).clickable(onClick = onExpand).padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("AI CODING WORKSPACE", color = Color.White, fontSize = 14.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                    Text("ANDROID  ·  PROJECTS", color = CodexColors.Muted, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                }
                Text(if (expanded) "−" else "+", color = CodexColors.Accent, fontSize = 21.sp,
                    modifier = Modifier.semantics { contentDescription = if (expanded) "Collapse workspace actions" else "Expand workspace actions" })
            }
            if (expanded) {
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(start = 4.dp, end = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    CodexAction("AGENT", onAgent)
                    CodexAction("PROJECTS", onProjects)
                    CodexAction("ATTACH", onAttach)
                    CodexAction("/help", onHelp)
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 7.dp).clip(RoundedCornerShape(3.dp))
            .background(CodexColors.Raised).horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically) {
            Text(" projects ", color = Color.White, fontSize = 12.sp, fontFamily = FontFamily.Monospace,
                modifier = Modifier.clickable(onClick = onProjects).padding(vertical = 6.dp))
            Text("| ${projectName ?: "no project open"} | ${if (agentMode) "agent" else "chat"} ",
                color = Color.White, fontSize = 12.sp, fontFamily = FontFamily.Monospace, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun CodexAction(label: String, action: () -> Unit) {
    Text(label, color = Color.White, fontSize = 12.sp, fontFamily = FontFamily.Monospace,
        modifier = Modifier.clip(RoundedCornerShape(3.dp)).clickable(onClick = action)
            .heightIn(min = 44.dp).padding(horizontal = 9.dp, vertical = 14.dp))
}

/** Separate message lanes keep conversation orientation independent of rich content rendering. */
@Composable
internal fun CodexMessageLane(isUser: Boolean, content: @Composable () -> Unit) {
    Box(Modifier.fillMaxWidth(), contentAlignment = if (isUser) Alignment.CenterStart else Alignment.CenterEnd) {
        Column(Modifier.fillMaxWidth(0.92f).testTag(if (isUser) "user-message-lane" else "assistant-message-lane")
            .clip(RoundedCornerShape(12.dp)).background(if (isUser) Color(0xFF181818) else Color(0xFF1D1515))
            .padding(12.dp)) { content() }
    }
}
