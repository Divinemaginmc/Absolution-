package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.MemoryCategory
import com.example.model.MemoryItem
import com.example.ui.theme.CyanGlowPrimary
import com.example.ui.theme.EmberSecondary
import com.example.ui.theme.IndigoAiTertiary
import com.example.ui.theme.ObsidianGlassElevated
import com.example.ui.theme.ObsidianSurface

@Composable
fun ProactiveBriefingCard(
    memories: List<MemoryItem>,
    briefingText: String?,
    onRefreshBriefing: () -> Unit,
    onStartFocusTimer: (MemoryItem) -> Unit,
    modifier: Modifier = Modifier
) {
    val now = System.currentTimeMillis()
    val overdueItems = memories.filter { it.isOverdue(now) }
    val urgentItems = memories.filter { it.categoryEnum == MemoryCategory.URGENT && it.status == "ACTIVE" }
    val topPriority = overdueItems.firstOrNull() ?: urgentItems.firstOrNull() ?: memories.firstOrNull { it.actionableTask && it.status == "ACTIVE" }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .testTag("proactive_briefing_card"),
        color = ObsidianSurface,
        border = BorderStroke(1.dp, Color(0xFF3F4147)),
        shadowElevation = 4.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp)
        ) {
            // Top Header: Label + Refresh Button
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(
                                Brush.linearGradient(listOf(CyanGlowPrimary, IndigoAiTertiary))
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "DAILY FOCUS & BRIEFING",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 1.5.sp,
                        color = CyanGlowPrimary
                    )
                }

                IconButton(
                    onClick = onRefreshBriefing,
                    modifier = Modifier
                        .size(32.dp)
                        .testTag("refresh_briefing_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = "Refresh Advice",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // AI Insight Quote
            Text(
                text = briefingText ?: "Reviewing your active priorities and reminders...",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
                lineHeight = 22.sp
            )

            Spacer(modifier = Modifier.height(14.dp))

            // Status Metric Pills
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (overdueItems.isNotEmpty()) {
                    StatusPill(
                        text = "${overdueItems.size} Overdue",
                        badgeColor = Color(0xFFF23F43),
                        containerColor = Color(0xFF4A181A)
                    )
                }
                if (urgentItems.isNotEmpty()) {
                    StatusPill(
                        text = "${urgentItems.size} Urgent",
                        badgeColor = EmberSecondary,
                        containerColor = Color(0xFF3F3510)
                    )
                }
                val activeCount = memories.count { it.status == "ACTIVE" }
                StatusPill(
                    text = "$activeCount Active",
                    badgeColor = IndigoAiTertiary,
                    containerColor = Color(0xFF133821)
                )
            }

            // Quick Focus Call to Action
            if (topPriority != null) {
                Spacer(modifier = Modifier.height(14.dp))
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = ObsidianGlassElevated,
                    border = BorderStroke(1.dp, Color(0xFF35373C)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "RECOMMENDED ACTION",
                                style = MaterialTheme.typography.labelSmall,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                letterSpacing = 1.sp
                            )
                            Text(
                                text = topPriority.title,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1
                            )
                        }

                        Button(
                            onClick = { onStartFocusTimer(topPriority) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = CyanGlowPrimary,
                                contentColor = Color.White
                            ),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.testTag("start_focus_timer_briefing")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Focus 25m", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatusPill(
    text: String,
    badgeColor: Color,
    containerColor: Color
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(containerColor)
            .padding(horizontal = 10.dp, vertical = 4.dp)
    ) {
        Text(
            text = text,
            color = badgeColor,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold
        )
    }
}
