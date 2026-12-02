package com.example.ui.chat

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.components.EdgeToEdgeDialog

// light airy neon (matches the Messages tab)
private val CsInk = Color(0xFF16213E)
private val CsMid = Color(0xFF3E4C6B)
private val CsLow = Color(0xFF7A88A6)
private val CsPink = Color(0xFFF2338F)
private val CsCyan = Color(0xFF0098C9)
private val CsViolet = Color(0xFF7C4DFF)
private val CsGlass = Color(0xEDFFFFFF)
private val CsBorder = Color(0x335B7BD6)

/**
 * 🪄 Live autocomplete above the chat input while the draft starts with "/": tappable code chips
 * (name + one-line description). Tapping fills the input; codes without arguments run at once.
 */
@Composable
fun CheatSuggestStrip(draft: String, onFill: (String) -> Unit, onRun: (String) -> Unit, modifier: Modifier = Modifier) {
    val list = remember(draft) { CheatCodes.suggest(draft) }
    AnimatedVisibility(visible = list.isNotEmpty(), enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut(), modifier = modifier) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xF2F2F7FF))
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 10.dp, vertical = 6.dp)
                .testTag("cheat_suggest_strip")
        ) {
            list.forEach { c ->
                Column(
                    modifier = Modifier
                        .width(168.dp)
                        .background(CsGlass, RoundedCornerShape(14.dp))
                        .border(1.dp, Brush.linearGradient(listOf(CsPink.copy(alpha = 0.6f), CsCyan.copy(alpha = 0.6f))), RoundedCornerShape(14.dp))
                        .clickable { if (c.args.isBlank()) onRun("/${c.name}") else onFill("/${c.name} ") }
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(c.cat.emoji, fontSize = 12.sp)
                        Spacer(Modifier.width(4.dp))
                        Text(c.usage, color = CsInk, fontSize = 12.sp, fontWeight = FontWeight.Black, fontFamily = FontFamily.Monospace, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Text(c.desc, color = CsMid, fontSize = 10.5.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 13.sp)
                }
            }
        }
    }
}

/** 📜 The full cheat sheet (/help): searchable, grouped by category; tap a code to use it. */
@Composable
fun CheatSheetDialog(onPick: (String) -> Unit, onDismiss: () -> Unit) {
    var q by remember { mutableStateOf("") }
    EdgeToEdgeDialog(onDismissRequest = onDismiss, dimBehind = true) {
        BackHandler { onDismiss() }
        Box(Modifier.fillMaxSize().background(Color(0x6616213E)).clickable(onClick = onDismiss)) {
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .fillMaxHeight(0.86f)
                    .statusBarsPadding()
                    .background(Brush.verticalGradient(listOf(Color(0xFFF8FBFF), Color(0xFFEFF4FF))), RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp))
                    .border(1.dp, CsBorder, RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp))
                    .clickable(enabled = false) {}
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp)
                    .testTag("cheat_sheet")
            ) {
                Box(Modifier.align(Alignment.CenterHorizontally).width(40.dp).height(4.dp).background(CsLow.copy(alpha = 0.4f), RoundedCornerShape(2.dp)))
                Spacer(Modifier.height(10.dp))
                Text("🪄 CHEAT CODES", color = CsInk, fontSize = 20.sp, fontWeight = FontWeight.Black, letterSpacing = 1.5.sp)
                Text("${CheatCodes.ALL.size} codes · type them in any chat · tap to use", color = CsLow, fontSize = 12.sp)
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = q,
                    onValueChange = { q = it.take(30) },
                    singleLine = true,
                    placeholder = { Text("Search: summon, war, dragon, game…", color = CsLow, fontSize = 13.sp) },
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = CsPink, unfocusedBorderColor = CsBorder, focusedTextColor = CsInk, unfocusedTextColor = CsInk, cursorColor = CsPink),
                    modifier = Modifier.fillMaxWidth().testTag("cheat_search")
                )
                Spacer(Modifier.height(6.dp))
                val ql = q.trim().lowercase().removePrefix("/")
                val shown = CheatCodes.ALL.filter { c ->
                    ql.isEmpty() || c.name.contains(ql) || c.aliases.any { it.contains(ql) } || c.desc.lowercase().contains(ql) || c.cat.label.lowercase().contains(ql)
                }
                val rows = buildList<Any> {
                    CheatCodes.Cat.entries.forEach { cat ->
                        val inCat = shown.filter { it.cat == cat }
                        if (inCat.isNotEmpty()) { add(cat); addAll(inCat) }
                    }
                }
                LazyColumn(modifier = Modifier.fillMaxWidth().weight(1f)) {
                    items(rows, key = { if (it is CheatCodes.Cat) "cat_${it.name}" else "code_${(it as CheatCodes.Code).name}" }) { row ->
                        if (row is CheatCodes.Cat) {
                            Text(
                                "${row.emoji}  ${row.label.uppercase()}",
                                color = CsViolet, fontSize = 12.sp, fontWeight = FontWeight.Black, letterSpacing = 1.4.sp,
                                modifier = Modifier.padding(top = 14.dp, bottom = 4.dp)
                            )
                        } else {
                            val c = row as CheatCodes.Code
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 3.dp)
                                    .background(CsGlass, RoundedCornerShape(14.dp))
                                    .border(1.dp, CsBorder, RoundedCornerShape(14.dp))
                                    .clickable { onPick(if (c.args.isBlank()) "/${c.name}" else "/${c.name} ") }
                                    .padding(horizontal = 12.dp, vertical = 8.dp)
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(c.usage, color = CsPink, fontSize = 13.sp, fontWeight = FontWeight.Black, fontFamily = FontFamily.Monospace)
                                    Text(c.desc, color = CsMid, fontSize = 12.sp, lineHeight = 15.sp)
                                    if (c.aliases.isNotEmpty()) Text("also " + c.aliases.take(5).joinToString(" ") { "/$it" }, color = CsLow, fontSize = 10.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                Text(if (c.args.isBlank()) "RUN ▶" else "USE ✎", color = CsCyan, fontSize = 11.sp, fontWeight = FontWeight.Black)
                            }
                        }
                    }
                }
            }
        }
    }
}
