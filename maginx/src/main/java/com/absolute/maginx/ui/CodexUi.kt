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
    val Background get() = Mx.Bg
    val Surface get() = Mx.Surface
    val Raised get() = Mx.Surface2
    val Outline get() = Mx.Line
    val Accent get() = if (Mx.isDark) Color(0xFFFF8588) else Color(0xFF9B343A)
    val Muted get() = Mx.Sub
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
                Text("MAGIN X", color = Mx.Text, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            }
            RoundIcon(Icons.Outlined.EditNote, "New chat", onNewChat, size = 44.dp, bg = Color.Transparent, tint = Mx.Text)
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
            Text(if (working) status.ifBlank { "Working…" } else "Idle", color = Mx.Text,
                fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, fontFamily = FontFamily.Monospace,
                modifier = Modifier.weight(1f).clickable(onClick = onStatus).padding(vertical = 9.dp))
            Text(mcpLabel, color = CodexColors.Muted, fontSize = 10.sp, maxLines = 1,
                fontFamily = FontFamily.Monospace, modifier = Modifier.clickable(onClick = onStatus)
                    .padding(horizontal = 9.dp, vertical = 9.dp).semantics { contentDescription = "Open connection status" })
        }
    }
}

/** User turns sit on the right; assistant answers use the conversation width without a bubble. */
@Composable
internal fun CodexMessageLane(isUser: Boolean, content: @Composable () -> Unit) {
    Box(Modifier.fillMaxWidth(), contentAlignment = if (isUser) Alignment.CenterEnd else Alignment.CenterStart) {
        val lane = if (isUser) Modifier.fillMaxWidth(0.84f).clip(RoundedCornerShape(22.dp))
            .background(Mx.UserBubble).padding(horizontal = 16.dp, vertical = 13.dp)
        else Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 5.dp)
        Column(lane.testTag(if (isUser) "user-message-lane" else "assistant-message-lane")) { content() }
    }
}
