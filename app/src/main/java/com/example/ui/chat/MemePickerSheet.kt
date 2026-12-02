package com.example.ui.chat

import android.content.Intent
import android.net.Uri
import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BrokenImage
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ImageSearch
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.compose.AsyncImagePainter
import com.example.data.MemeCategory
import com.example.data.MemeFeed
import com.example.data.MemeItem
import com.example.data.MemeSortMode
import com.example.data.NonMemeCategory
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Meme & Image Picker drawer modeled after AnimeCharacterSearchSheet:
 * Fetches directly from Google Images + Bing + Reddit in-app, supports sorting
 * (Best / Top / Newest / GIFs / Shuffle), a Non-Meme Mode toggle, live search,
 * topic chips, infinite scroll pagination, and one-tap send into chat.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MemePickerSheet(
    onSend: (MemeItem) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val view = LocalView.current
    val keyboard = LocalSoftwareKeyboardController.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val imageLoader = remember(context) { ChatImages.loader(context) }

    var memeCategory by rememberSaveable { mutableStateOf(MemeCategory.TRENDING) }
    var nonMemeCategory by rememberSaveable { mutableStateOf(NonMemeCategory.TRENDING) }
    var nonMemeMode by rememberSaveable { mutableStateOf(false) }
    var sortMode by rememberSaveable { mutableStateOf(MemeSortMode.RELEVANCE) }
    var query by rememberSaveable { mutableStateOf("") }

    val items = remember { mutableStateListOf<MemeItem>() }
    val seen = remember { HashSet<String>() }
    var loading by remember { mutableStateOf(false) }
    var endReached by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var page by remember { mutableIntStateOf(1) }
    var redditAfter by remember { mutableStateOf<String?>(null) }
    var refreshSeed by remember { mutableIntStateOf(0) }
    var generation by remember { mutableIntStateOf(0) }
    var usedFallback by remember { mutableStateOf(false) }
    val gridState = rememberLazyStaggeredGridState()

    val searching = query.isNotBlank()

    fun loadMore() {
        if (loading || endReached) return
        val gen = generation
        val targetPage = page
        val seedSnapshot = refreshSeed
        val afterSnapshot = redditAfter
        loading = true
        error = null
        scope.launch {
            val result = MemeFeed.discover(
                query = query.trim(),
                memeCategory = memeCategory,
                nonMemeCategory = nonMemeCategory,
                nonMemeMode = nonMemeMode,
                sortMode = sortMode,
                page = targetPage,
                refreshSeed = seedSnapshot,
                redditAfter = afterSnapshot
            )
            if (gen != generation) return@launch

            var added = 0
            result.items.forEach { if (seen.add(it.url)) { items += it; added++ } }
            if (sortMode != MemeSortMode.RELEVANCE && items.isNotEmpty()) {
                val sorted = MemeFeed.sortItems(items.toList(), sortMode, seedSnapshot)
                items.clear()
                items.addAll(sorted)
            }
            ChatImages.warm(context, result.items.take(24))
            redditAfter = result.after
            usedFallback = result.fromFallback
            page = targetPage + 1
            if (result.items.isEmpty() || (targetPage >= 6 && added == 0)) {
                endReached = true
            }
            if (added == 0 && items.isEmpty()) {
                error = if (query.isNotBlank()) {
                    "No results found for “${query.trim()}”"
                } else {
                    "Couldn't load images from Google. Check your connection."
                }
            }
            loading = false
        }
    }

    fun resetAndLoad(incrementSeed: Boolean = false) {
        if (incrementSeed) refreshSeed++
        generation++
        items.clear()
        seen.clear()
        page = 1
        redditAfter = null
        endReached = false
        error = null
        loading = false
        usedFallback = false
        scope.launch { gridState.scrollToItem(0) }
        if (!nonMemeMode && query.isBlank()) {
            val cached = MemeFeed.cached(memeCategory)
            if (cached.isNotEmpty() && !incrementSeed) {
                MemeFeed.sortItems(cached, sortMode, refreshSeed).forEach {
                    if (seen.add(it.url)) items += it
                }
            }
        }
        loadMore()
    }

    // Reload whenever category or Non-Meme mode switches.
    LaunchedEffect(memeCategory, nonMemeCategory, nonMemeMode) {
        MemeFeed.attach(context)
        if (query.isBlank()) {
            resetAndLoad()
        } else if (nonMemeMode || !nonMemeMode) {
            resetAndLoad()
        }
    }

    // Debounced live search when typing.
    var initializedQueryEffect by remember { mutableStateOf(false) }
    LaunchedEffect(query) {
        if (!initializedQueryEffect) {
            initializedQueryEffect = true
            return@LaunchedEffect
        }
        delay(450)
        resetAndLoad()
    }

    // Infinite scroll trigger near the bottom of the grid.
    val nearEnd by remember {
        derivedStateOf {
            val info = gridState.layoutInfo
            val last = info.visibleItemsInfo.maxOfOrNull { it.index } ?: 0
            info.totalItemsCount > 0 && last >= info.totalItemsCount - 7
        }
    }
    LaunchedEffect(nearEnd, items.size) {
        if (nearEnd && items.isNotEmpty() && !loading && !endReached) loadMore()
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = ChatNeon.PlumDeep,
        contentColor = ChatNeon.White,
        scrimColor = Color.Black.copy(alpha = 0.65f),
        dragHandle = {
            Box(
                Modifier
                    .padding(top = 10.dp, bottom = 6.dp)
                    .size(width = 44.dp, height = 4.dp)
                    .clip(RoundedCornerShape(50))
                    .background(Brush.horizontalGradient(listOf(ChatNeon.Pink, ChatNeon.Cyan)))
            )
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.93f)
                .testTag("meme_picker_sheet")
        ) {
            // Header row matching Anime Art rhythm
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 8.dp, bottom = 4.dp)
            ) {
                Icon(
                    imageVector = if (nonMemeMode) Icons.Rounded.ImageSearch else Icons.Rounded.AutoAwesome,
                    contentDescription = null,
                    tint = if (nonMemeMode) ChatNeon.Cyan else ChatNeon.Pink,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (nonMemeMode) "IMAGES & GIFS" else "MEMES",
                        color = ChatNeon.White,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 19.sp,
                        letterSpacing = 1.5.sp
                    )
                    Text(
                        text = if (items.isNotEmpty()) {
                            "${items.size} from Google & web · tap to send"
                        } else {
                            "Google + web discovery · tap to send"
                        },
                        color = ChatNeon.TextLow,
                        fontSize = 11.sp
                    )
                }
                IconButton(
                    onClick = {
                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        resetAndLoad(incrementSeed = true)
                    },
                    modifier = Modifier.size(48.dp).testTag("meme_refresh_btn")
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Refresh results", tint = ChatNeon.Cyan)
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.size(48.dp).testTag("meme_close_btn")
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close", tint = ChatNeon.TextMid)
                }
            }

            // Search bar + Find button + Browser shortcut
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp)
            ) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = {
                        Text(
                            if (nonMemeMode) "Search Google images & GIFs…" else "Search memes on Google…",
                            color = ChatNeon.TextLow,
                            fontSize = 13.sp
                        )
                    },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = ChatNeon.Cyan) },
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            IconButton(onClick = { query = "" }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Clear search", tint = ChatNeon.TextMid)
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = {
                        keyboard?.hide()
                        resetAndLoad()
                    }),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = ChatNeon.White,
                        unfocusedTextColor = ChatNeon.White,
                        focusedBorderColor = if (nonMemeMode) ChatNeon.Cyan else ChatNeon.Pink,
                        unfocusedBorderColor = ChatNeon.GlassBorder,
                        focusedContainerColor = ChatNeon.Glass,
                        unfocusedContainerColor = ChatNeon.Glass,
                        cursorColor = ChatNeon.Pink
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("meme_search_input")
                )

                Button(
                    onClick = {
                        keyboard?.hide()
                        resetAndLoad()
                    },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (nonMemeMode) ChatNeon.Cyan else ChatNeon.Pink,
                        contentColor = Color.Black
                    ),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 14.dp),
                    modifier = Modifier.heightIn(min = 48.dp).testTag("meme_search_submit_btn")
                ) {
                    Text("Find", fontWeight = FontWeight.ExtraBold, fontSize = 13.sp)
                }

                Surface(
                    onClick = {
                        val q = query.trim().ifBlank {
                            if (nonMemeMode) nonMemeCategory.query else memeCategory.label
                        }
                        runCatching {
                            context.startActivity(
                                Intent(Intent.ACTION_VIEW, Uri.parse(MemeFeed.googleSearchUrl(q, nonMemeMode)))
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    color = ChatNeon.Glass,
                    border = BorderStroke(1.dp, ChatNeon.GlassBorder),
                    modifier = Modifier.size(48.dp).testTag("meme_search_web_btn")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Public, contentDescription = "Open in browser", tint = ChatNeon.Cyan, modifier = Modifier.size(20.dp))
                    }
                }
            }

            // Non-Meme Mode toggle + Sort pills row
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                item(key = "non_meme_toggle") {
                    FilterChip(
                        selected = nonMemeMode,
                        onClick = {
                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            nonMemeMode = !nonMemeMode
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.ImageSearch,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        label = {
                            Text(
                                text = if (nonMemeMode) "Non-Meme: ON" else "Non-Meme",
                                fontWeight = if (nonMemeMode) FontWeight.ExtraBold else FontWeight.SemiBold,
                                fontSize = 12.sp
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = ChatNeon.Cyan.copy(alpha = 0.22f),
                            selectedLabelColor = ChatNeon.Cyan,
                            selectedLeadingIconColor = ChatNeon.Cyan,
                            containerColor = ChatNeon.Glass,
                            labelColor = ChatNeon.TextMid,
                            iconColor = ChatNeon.TextMid
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = nonMemeMode,
                            selectedBorderColor = ChatNeon.Cyan,
                            borderColor = ChatNeon.GlassBorder
                        ),
                        modifier = Modifier.testTag("meme_non_meme_toggle")
                    )
                }

                item(key = "sort_label") {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Sort,
                        contentDescription = "Sort",
                        tint = ChatNeon.TextLow,
                        modifier = Modifier.size(16.dp)
                    )
                }

                items(MemeSortMode.entries, key = { it.name }) { mode ->
                    val selected = sortMode == mode
                    FilterChip(
                        selected = selected,
                        onClick = {
                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            val prev = sortMode
                            sortMode = mode
                            when {
                                mode == MemeSortMode.SHUFFLE && items.isNotEmpty() -> {
                                    val shuffled = MemeFeed.sortItems(items.toList(), MemeSortMode.SHUFFLE, ++refreshSeed)
                                    items.clear()
                                    items.addAll(shuffled)
                                }
                                mode == MemeSortMode.GIFS_FIRST || mode == MemeSortMode.NEW || prev == MemeSortMode.GIFS_FIRST -> {
                                    resetAndLoad()
                                }
                                items.isNotEmpty() -> {
                                    val sorted = MemeFeed.sortItems(items.toList(), mode, refreshSeed)
                                    items.clear()
                                    items.addAll(sorted)
                                }
                            }
                        },
                        label = {
                            Text(
                                text = mode.label,
                                fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Medium,
                                fontSize = 12.sp
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = ChatNeon.Pink.copy(alpha = 0.22f),
                            selectedLabelColor = ChatNeon.White,
                            containerColor = ChatNeon.Glass,
                            labelColor = ChatNeon.TextMid
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = selected,
                            selectedBorderColor = ChatNeon.Pink,
                            borderColor = ChatNeon.GlassBorder
                        ),
                        modifier = Modifier.testTag("meme_sort_${mode.name.lowercase()}")
                    )
                }
            }

            // Category / Topic strip (Meme categories OR Non-Meme topics)
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 2.dp),
                modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)
            ) {
                if (nonMemeMode) {
                    items(NonMemeCategory.entries, key = { it.name }) { topic ->
                        val selected = !searching && topic == nonMemeCategory
                        CategoryPill(
                            label = topic.label,
                            selected = selected,
                            accent = ChatNeon.Cyan,
                            tag = "meme_topic_${topic.name.lowercase()}",
                            onClick = {
                                if (searching) query = ""
                                if (topic != nonMemeCategory) nonMemeCategory = topic else resetAndLoad()
                            }
                        )
                    }
                } else {
                    items(MemeCategory.entries, key = { it.name }) { cat ->
                        val selected = !searching && cat == memeCategory
                        CategoryPill(
                            label = cat.label,
                            selected = selected,
                            accent = ChatNeon.Pink,
                            tag = "meme_category_${cat.name.lowercase()}",
                            onClick = {
                                if (searching) query = ""
                                if (cat != memeCategory) memeCategory = cat else resetAndLoad()
                            }
                        )
                    }
                }
            }

            if (usedFallback && items.isNotEmpty()) {
                Text(
                    "Live web results busy — showing matching templates.",
                    color = ChatNeon.TextLow,
                    fontSize = 11.sp,
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 2.dp)
                )
            }

            LazyVerticalStaggeredGrid(
                columns = StaggeredGridCells.Fixed(2),
                state = gridState,
                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 24.dp),
                verticalItemSpacing = 10.dp,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .testTag("meme_grid")
            ) {
                if (items.isEmpty() && loading) {
                    items(8, key = { "skeleton_$it" }) { i ->
                        ShimmerBlock(
                            Modifier
                                .fillMaxWidth()
                                .height(if (i % 3 == 0) 210.dp else 150.dp)
                                .clip(RoundedCornerShape(12.dp))
                        )
                    }
                }

                items(items, key = { it.url }) { meme ->
                    MemeCard(
                        meme = meme,
                        imageLoader = imageLoader,
                        onClick = {
                            view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
                            onSend(meme)
                        },
                        onBroken = { items.remove(meme) }
                    )
                }

                item(span = StaggeredGridItemSpan.FullLine, key = "footer") {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 14.dp)
                    ) {
                        when {
                            loading && items.isNotEmpty() -> {
                                ShimmerBlock(
                                    Modifier
                                        .fillMaxWidth(0.5f)
                                        .height(36.dp)
                                        .clip(RoundedCornerShape(50))
                                )
                            }
                            error != null -> Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(error.orEmpty(), color = ChatNeon.TextMid, textAlign = TextAlign.Center, fontSize = 13.sp)
                                Surface(
                                    onClick = { endReached = false; loadMore() },
                                    shape = RoundedCornerShape(50),
                                    color = ChatNeon.Glass,
                                    border = BorderStroke(1.dp, ChatNeon.Pink)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                                    ) {
                                        Icon(Icons.Rounded.Refresh, contentDescription = null, tint = ChatNeon.Pink, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Retry", color = ChatNeon.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                    }
                                }
                            }
                            !endReached && items.isNotEmpty() -> {
                                OutlinedButton(
                                    onClick = { loadMore() },
                                    shape = RoundedCornerShape(50),
                                    border = BorderStroke(1.dp, ChatNeon.GlassBorder),
                                    modifier = Modifier.testTag("meme_load_more_btn")
                                ) {
                                    Icon(Icons.Rounded.Refresh, contentDescription = null, tint = ChatNeon.Cyan, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Load more", color = ChatNeon.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                }
                            }
                            endReached && items.isNotEmpty() -> {
                                Text("You've reached the end ✦", color = ChatNeon.TextLow, fontSize = 12.sp)
                            }
                            else -> Spacer(Modifier.height(8.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CategoryPill(
    label: String,
    selected: Boolean,
    accent: Color,
    tag: String,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(50),
        color = if (selected) accent.copy(alpha = 0.22f) else ChatNeon.Glass,
        border = BorderStroke(1.dp, if (selected) accent else ChatNeon.GlassBorder),
        modifier = Modifier.testTag(tag)
    ) {
        Text(
            text = label,
            color = if (selected) ChatNeon.White else ChatNeon.TextMid,
            fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Medium,
            fontSize = 13.sp,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
        )
    }
}

@Composable
private fun MemeCard(
    meme: MemeItem,
    imageLoader: coil.ImageLoader,
    onClick: () -> Unit,
    onBroken: () -> Unit = {}
) {
    val context = LocalContext.current
    var state by remember(meme.url) { mutableStateOf<AsyncImagePainter.State?>(null) }
    var attempt by remember(meme.url) { mutableIntStateOf(0) }
    val loaded = state is AsyncImagePainter.State.Success
    val failed = attempt >= 2
    LaunchedEffect(state, attempt) {
        when {
            loaded -> Unit
            state is AsyncImagePainter.State.Error -> { attempt++; state = null }
            else -> {
                delay(if (attempt == 0) 6_000L else 9_000L)
                if (state !is AsyncImagePainter.State.Success) { attempt++; state = null }
            }
        }
    }
    LaunchedEffect(failed) { if (failed) onBroken() }
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = Color(0xFF16161A),
        border = BorderStroke(1.dp, Color(0xFF26262C)),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("meme_card")
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            if (!failed) {
                val ratio = meme.aspect?.coerceIn(0.45f, 2.2f)
                AsyncImage(
                    model = remember(meme.url, attempt) { ChatImages.thumbRequest(context, meme, attempt) },
                    imageLoader = imageLoader,
                    contentDescription = meme.title,
                    contentScale = if (ratio != null) ContentScale.Crop else ContentScale.FillWidth,
                    onState = { state = it },
                    modifier = if (ratio != null) {
                        Modifier.fillMaxWidth().aspectRatio(ratio)
                    } else {
                        Modifier.fillMaxWidth().heightIn(min = if (loaded) 0.dp else 150.dp)
                    }
                )
            }
            if (!loaded && !failed) ShimmerBlock(Modifier.matchParentSize())
            if (failed) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxWidth().height(90.dp)) {
                    Icon(Icons.Rounded.BrokenImage, contentDescription = null, tint = ChatNeon.TextLow)
                }
            }
            if (meme.isGif) {
                Text(
                    "GIF",
                    color = Color.Black,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 10.sp,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(ChatNeon.XpGreen)
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
            if (loaded && meme.source.isNotBlank()) {
                Text(
                    text = meme.source,
                    color = Color(0xFFF4F4F5),
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 10.sp,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(6.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color.Black.copy(alpha = 0.65f))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
        }
    }
}

/** Loading skeleton with a sweeping neon shimmer. */
@Composable
fun ShimmerBlock(modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "shimmer")
    val x by transition.animateFloat(
        initialValue = -1f,
        targetValue = 2f,
        animationSpec = infiniteRepeatable(tween(1200, easing = LinearEasing)),
        label = "shimmer_x"
    )
    Box(
        modifier = modifier
            .background(Color(0xFF222226))
            .drawWithContent {
                drawContent()
                val w = size.width
                drawRect(
                    Brush.linearGradient(
                        listOf(Color.Transparent, ChatNeon.Pink.copy(alpha = 0.10f), ChatNeon.Cyan.copy(alpha = 0.16f), Color.Transparent),
                        start = Offset(w * x - w * 0.6f, 0f),
                        end = Offset(w * x, size.height)
                    )
                )
            }
    )
}
