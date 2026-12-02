package com.example.ui.chat

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * 🧱 Pixel-art logos for the whole cast: 8×8 Minecraft faces drawn straight onto a Canvas
 * (no bitmaps, no assets, ~free on weak phones). MAGIN-X keeps his cyan X badge.
 */
object MobFaces {
    data class Face(val rows: List<String>, val palette: Map<Char, Color>, val ring: Color, val name: String)

    private val HAIR = Color(0xFF3B2A1A)
    private val SKIN = Color(0xFFB8875F)
    private val NOSE = Color(0xFF8A5A3C)
    private val BEARD = Color(0xFF5A3A22)

    val faces: Map<String, Face> = mapOf(
        "herobrine" to Face(
            listOf("HHHHHHHH", "HHHHHHHH", "HSSSSSSH", "SSSSSSSS", "SWWSSWWS", "SSSNNSSS", "SSBBBBSS", "SSBSSBSS"),
            mapOf('H' to HAIR, 'S' to SKIN, 'W' to Color.White, 'N' to NOSE, 'B' to BEARD),
            Color(0xFF7FE9FF), "HEROBRINE"
        ),
        "twin" to Face(
            listOf("HHHHHHHH", "HHHHHHHH", "HSSSSSSH", "SSSSSSSS", "SWBSSBWS", "SSSNNSSS", "SSBBBBSS", "SSSSSSSS"),
            mapOf('H' to Color(0xFF6B4A2A), 'S' to Color(0xFFC99A72), 'W' to Color.White, 'B' to Color(0xFF3F5BD8), 'N' to NOSE),
            Color(0xFF7DFF3A), "PLAYER TWIN"
        ),
        "e303" to Face(
            listOf("WWWWWWWW", "WWWWWWWW", "WKKKKKKW", "WKKKKKKW", "WKRKKRKW", "WKKKKKKW", "WKKKKKKW", "WWKKKKWW"),
            mapOf('W' to Color(0xFFEDEDED), 'K' to Color(0xFF0E0E10), 'R' to Color(0xFFFF2442)),
            Color(0xFFFF2442), "ENTITY 303"
        ),
        "creeper_w" to Face(
            listOf("GGGLGGGG", "GLGGGGLG", "GKKGGKKG", "GKKGGKKG", "GGGKKGGG", "GGKKKKGG", "GGKKKKGG", "GGKGGKGG"),
            mapOf('G' to Color(0xFF4FB548), 'L' to Color(0xFF79D06E), 'K' to Color(0xFF101010)),
            Color(0xFF7DFF3A), "WILD CREEPER"
        ),
        "creeper_s" to Face(
            listOf("GGGLGGGG", "GLGGGGLG", "KKKKKKKK", "GKKGGKKG", "GGGKKGGG", "GGKKKKGG", "GGKKKKGG", "GGKGGKGG"),
            mapOf('G' to Color(0xFF4FB548), 'L' to Color(0xFF79D06E), 'K' to Color(0xFF101010)),
            Color(0xFF2EF2FF), "SHADES CREEPER"
        ),
        "skeleton" to Face(
            listOf("LLLLLLLL", "LLLLLLLL", "LLLLLLLL", "LDDLLDDL", "LLLLLLLL", "LLLDDLLL", "LDDDDDDL", "LLLLLLLL"),
            mapOf('L' to Color(0xFFCFCFCF), 'D' to Color(0xFF3A3A3A)),
            Color(0xFFE6E6E6), "SKELETON"
        ),
        "warden" to Face(
            listOf("TTTTTTTT", "TCTTTTCT", "TTTTTTTT", "TTTTTTTT", "TTCCCCTT", "TTTDDTTT", "TTDDDDTT", "TTTTTTTT"),
            mapOf('T' to Color(0xFF0B3B46), 'C' to Color(0xFF2EF2FF), 'D' to Color(0xFF052028)),
            Color(0xFF2EF2FF), "WARDEN"
        ),
        "dragon" to Face(
            listOf("KKKKKKKK", "KGKKKKGK", "KKKKKKKK", "KPPKKPPK", "KKKKKKKK", "KKGGGGKK", "KKKKKKKK", "KGKGKGKK"),
            mapOf('K' to Color(0xFF151515), 'G' to Color(0xFF2B2B2B), 'P' to Color(0xFFC04DFF)),
            Color(0xFFC04DFF), "ENDER DRAGON"
        ),
        "golem" to Face(
            listOf("IIIIIIII", "IIIIIIII", "IIIIIIII", "IRRIIRRI", "IIINNIII", "IIINNIII", "IVIIIIVI", "IIIIIIII"),
            mapOf('I' to Color(0xFFD8D3C8), 'R' to Color(0xFF8A2A1E), 'N' to Color(0xFFB9B1A3), 'V' to Color(0xFF4F8F3A)),
            Color(0xFFFFD84D), "IRON GOLEM"
        ),
        "allay" to Face(
            listOf("AAAAAAAA", "AAAAAAAA", "ALLAALLA", "ADDAADDA", "AAAAAAAA", "AAALLAAA", "AAAAAAAA", "AAAAAAAA"),
            mapOf('A' to Color(0xFF6FD3FF), 'L' to Color(0xFFBFF0FF), 'D' to Color(0xFF1F4FA8)),
            Color(0xFF86E0FF), "ALLAY"
        ),
        "villager" to Face(
            listOf("SSSSSSSS", "SSSSSSSS", "SBBBBBBS", "SWGSSGWS", "SSSNNSSS", "SSSNNSSS", "SSSNNSSS", "SSSSSSSS"),
            mapOf('S' to Color(0xFFB98A64), 'B' to Color(0xFF4A3220), 'W' to Color.White, 'G' to Color(0xFF2E8B3A), 'N' to Color(0xFF9C6A48)),
            Color(0xFF7DFF3A), "VILLAGER"
        )
    )

    fun ring(who: String): Color = faces[who]?.ring ?: Color(0xFF2EF2FF)
    fun name(who: String): String = faces[who]?.name ?: if (who == "magin") "MAGIN-X" else who.uppercase()
}

/** Round logo for [who] (character id, e.g. "herobrine", "e303", "magin"). */
@Composable
fun MobLogo(who: String, size: Dp, modifier: Modifier = Modifier) {
    val face = MobFaces.faces[who]
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(Color(0xFF0B0614))
            .border(1.5.dp, MobFaces.ring(who), CircleShape),
        contentAlignment = Alignment.Center
    ) {
        if (face == null) {
            // MAGIN-X (and anyone unknown): the cyan X badge.
            Text("X", color = Color(0xFF2EF2FF), fontSize = (size.value * 0.5f).sp, fontWeight = FontWeight.Black)
        } else {
            Canvas(Modifier.size(size * 0.62f).clip(RoundedCornerShape(2.dp))) {
                val px = this.size.width / 8f
                face.rows.forEachIndexed { y, row ->
                    row.forEachIndexed { x, ch ->
                        val c = face.palette[ch] ?: return@forEachIndexed
                        drawRect(c, topLeft = Offset(x * px, y * px), size = Size(px + 0.5f, px + 0.5f))
                    }
                }
            }
        }
    }
}
