package com.example.ui.chat

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.siege.SiegeChatLog

/** Bubble look per speaker: Herobrine = storm-grey + lightning edge, Entity 303 = crimson glitch… */
private data class MobStyle(val bg: List<Color>, val border: Color, val name: Color, val text: Color, val glitch: Boolean = false)

private fun styleOf(who: String): MobStyle = when (who) {
    "herobrine" -> MobStyle(listOf(Color(0xF01B2130), Color(0xF02A3344)), Color(0xFF7FE9FF), Color(0xFF9FF0FF), Color(0xFFE8FBFF))
    "e303" -> MobStyle(listOf(Color(0xF0240810), Color(0xF03A0C18)), Color(0xFFFF2442), Color(0xFFFF5A6E), Color(0xFFFFE3E6), glitch = true)
    "magin" -> MobStyle(listOf(Color(0xF00A1A24), Color(0xF0102A36)), Color(0xFF2EF2FF), Color(0xFF2EF2FF), Color(0xFFE6FDFF))
    "twin" -> MobStyle(listOf(Color(0xF00E2014), Color(0xF0143020)), Color(0xFF7DFF3A), Color(0xFF9DFF6A), Color(0xFFEFFFE6))
    else -> {
        val ring = MobFaces.ring(who)
        MobStyle(listOf(Color(0xE6120C1E), Color(0xE61A1228)), ring.copy(alpha = 0.7f), ring, Color(0xFFF2F0FA))
    }
}

/**
 * 💬 One battle line from a mob, in the thread: logo + name tag + a bubble styled per character.
 * Smaller than human bubbles so the conversation stays the star.
 */
@Composable
fun MobChatLine(line: SiegeChatLog.Line, firstInGroup: Boolean, modifier: Modifier = Modifier) {
    val st = remember(line.who) { styleOf(line.who) }
    val shape = RoundedCornerShape(topStart = if (firstInGroup) 4.dp else 14.dp, topEnd = 14.dp, bottomEnd = 14.dp, bottomStart = 14.dp)
    Row(
        verticalAlignment = Alignment.Top,
        modifier = modifier.fillMaxWidth().padding(top = if (firstInGroup) 6.dp else 1.dp, end = 48.dp).testTag("mob_line_${line.who}")
    ) {
        if (firstInGroup) MobLogo(line.who, 28.dp) else Spacer(Modifier.width(28.dp))
        Spacer(Modifier.width(6.dp))
        Column(Modifier.widthIn(max = 280.dp)) {
            if (firstInGroup) {
                Text(
                    MobFaces.name(line.who),
                    color = st.name,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 1.sp,
                    modifier = Modifier.padding(start = 4.dp, bottom = 2.dp)
                )
            }
            Box(
                Modifier
                    .background(Brush.linearGradient(st.bg), shape)
                    .border(1.dp, st.border.copy(alpha = 0.75f), shape)
                    .padding(horizontal = 11.dp, vertical = 7.dp)
            ) {
                Text(
                    text = remember(line.text) { ChatMarkdown.render(line.text) },
                    color = st.text,
                    fontSize = 13.5.sp,
                    lineHeight = 18.sp,
                    style = if (st.glitch) TextStyle(shadow = Shadow(Color(0x992EF2FF), Offset(1.5f, 0f), 0f)) else TextStyle.Default
                )
            }
        }
    }
}

/**
 * 👁️ FINAL BATTLE · VILLAIN COUNCIL. When both villains are enraged, Herobrine, Entity 303 and
 * MAGIN-X still think with their own brains, but their lines arrive together on one shared card:
 * Herobrine's portrait leads, the other two sit beside him, and each line keeps its speaker's colour.
 */
@Composable
fun VillainCouncilCard(lines: List<SiegeChatLog.Line>, modifier: Modifier = Modifier) {
    val pulse by rememberInfiniteTransition(label = "council").animateFloat(
        0.55f, 1f, infiniteRepeatable(tween(1400, easing = LinearEasing), RepeatMode.Reverse), label = "council_a"
    )
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp, horizontal = 2.dp)
            .background(Brush.verticalGradient(listOf(Color(0xF0100A1C), Color(0xF0180A16))), shape)
            .border(
                1.5.dp,
                Brush.linearGradient(listOf(Color(0xFF7FE9FF), Color(0xFFC04DFF), Color(0xFFFF2442))),
                shape
            )
            .padding(12.dp)
            .testTag("villain_council")
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            // Herobrine leads (big portrait), Entity 303 + MAGIN-X tucked in beside him.
            Box(Modifier.width(76.dp).height(46.dp)) {
                MobLogo("herobrine", 46.dp, Modifier.graphicsLayer { shadowElevation = 8f * pulse })
                MobLogo("e303", 26.dp, Modifier.offset(x = 36.dp, y = 22.dp))
                MobLogo("magin", 26.dp, Modifier.offset(x = 50.dp, y = 0.dp))
            }
            Spacer(Modifier.width(8.dp))
            Column {
                Text(
                    "FINAL BATTLE",
                    color = Color(0xFFFF5A6E).copy(alpha = pulse),
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 2.sp
                )
                Text("VILLAIN COUNCIL", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Black, letterSpacing = 1.2.sp)
                Text("Herobrine · Entity 303 · MAGIN-X", color = Color(0xFFB9B3CC), fontSize = 10.sp)
            }
        }
        Spacer(Modifier.height(10.dp))
        Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
            lines.forEach { l ->
                val st = styleOf(l.who)
                Row(verticalAlignment = Alignment.Top) {
                    MobLogo(l.who, 20.dp)
                    Spacer(Modifier.width(7.dp))
                    Column {
                        Text(MobFaces.name(l.who), color = st.name, fontSize = 9.sp, fontWeight = FontWeight.Black, letterSpacing = 1.sp)
                        Text(
                            text = remember(l.text) { ChatMarkdown.render(l.text) },
                            color = st.text,
                            fontSize = 13.5.sp,
                            lineHeight = 18.sp,
                            style = if (st.glitch) TextStyle(shadow = Shadow(Color(0x992EF2FF), Offset(1.5f, 0f), 0f)) else TextStyle.Default
                        )
                    }
                }
            }
        }
    }
}
