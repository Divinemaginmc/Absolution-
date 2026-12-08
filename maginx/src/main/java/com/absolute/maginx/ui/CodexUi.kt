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

/** Compact controls and live state. Tool counts mean available tools, not a claim that an MCP is connected. */
@Composable
internal fun CodexHeader(
    agentMode: Boolean, working: Boolean, status: String, mcpLabel: String,
    onMenu: () -> Unit, onStatus: () -> Unit, onNewChat: () -> Unit,
    onTermux: () -> Unit, onAgent: () -> Unit
) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f).heightIn(min = 44.dp).clickable(onClick = onMenu)
                .semantics { contentDescription = "Open menu" }, contentAlignment = Alignment.CenterStart) {
                PixelWordmark(20.dp, red = true)
            }
            RoundIcon(Icons.Outlined.EditNote, "New chat", onNewChat, size = 44.dp, bg = Color.Transparent, tint = Color.White)
            Box(Modifier.size(44.dp).clip(RoundedCornerShape(8.dp)).clickable(onClick = onTermux)
                .semantics { contentDescription = "Open full Termux" }, contentAlignment = Alignment.Center) {
                Text("$", color = CodexColors.Accent, fontSize = 23.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
            }
        }
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(5.dp)).background(CodexColors.Raised)
            .heightIn(min = 34.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(if (agentMode) "AGENT" else "CHAT", color = CodexColors.Accent, fontSize = 11.sp,
                fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold,
                modifier = Modifier.clickable(onClick = onAgent).padding(horizontal = 10.dp, vertical = 9.dp)
                    .semantics { contentDescription = "Toggle agent mode" })
            Text(if (working) status.ifBlank { "Working…" } else "Idle", color = Color.White,
                fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, fontFamily = FontFamily.Monospace,
                modifier = Modifier.weight(1f).clickable(onClick = onStatus).padding(vertical = 9.dp))
            Text(mcpLabel, color = CodexColors.Muted, fontSize = 10.sp, maxLines = 1,
                fontFamily = FontFamily.Monospace, modifier = Modifier.clickable(onClick = onStatus)
                    .padding(horizontal = 9.dp, vertical = 9.dp).semantics { contentDescription = "Open connection status" })
        }
    }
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
