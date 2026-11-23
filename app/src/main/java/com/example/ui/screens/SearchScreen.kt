package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.MemoryItem
import com.example.ui.SemanticSearchState
import com.example.ui.components.GlassSurface

/**
 * Search: instant keyword matches plus an AI "Ask Magin" pass that ranks by meaning.
 */
@Composable
fun SearchScreen(
    allMemories: List<MemoryItem>,
    semanticState: SemanticSearchState,
    onRunSemanticSearch: (String) -> Unit,
    onClearSemanticSearch: () -> Unit,
    onSelectMemory: (MemoryItem) -> Unit,
    modifier: Modifier = Modifier
) {
    var query by rememberSaveable { mutableStateOf("") }

    val keywordMatches = remember(query, allMemories) {
        val q = query.trim()
        if (q.isBlank()) emptyList()
        else allMemories.filter { m ->
            m.title.contains(q, ignoreCase = true) ||
                m.content.contains(q, ignoreCase = true) ||
                m.tags.any { it.contains(q, ignoreCase = true) }
        }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .testTag("search_screen"),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 140.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Column {
                Text(
                    text = "Search",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "Find it by words, or ask Magin by meaning",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        item {
            OutlinedTextField(
                value = query,
                onValueChange = {
                    query = it
                    onClearSemanticSearch()
                },
                placeholder = { Text("e.g. the thing I wanted to buy next week") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("search_field")
            )
        }

        item {
            GlassSurface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                onClick = if (query.isBlank() || semanticState is SemanticSearchState.Loading) null
                else ({ onRunSemanticSearch(query) })
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.tertiary
                    )
                    Spacer(Modifier.size(12.dp))
                    Text(
                        text = if (semanticState is SemanticSearchState.Loading) "Magin is thinking…"
                        else "Ask Magin to find it",
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                    if (semanticState is SemanticSearchState.Loading) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    }
                }
            }
        }

        when (semanticState) {
            is SemanticSearchState.Error -> item {
                Text(
                    text = semanticState.message,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
            is SemanticSearchState.Results -> {
                item { SectionLabel("Magin matches") }
                if (semanticState.hits.isEmpty()) {
                    item { EmptyHint("Nothing in your memories matches that yet.") }
                }
                items(semanticState.hits, key = { it.first.id }) { (memory, reason) ->
                    ResultRow(
                        modifier = Modifier.animateItem(),
                        memory = memory,
                        subtitle = reason,
                        onClick = { onSelectMemory(memory) }
                    )
                }
            }
            else -> Unit
        }

        if (query.isNotBlank()) {
            item { SectionLabel("Keyword matches (${keywordMatches.size})") }
            if (keywordMatches.isEmpty()) {
                item { EmptyHint("No memories contain \"${query.trim()}\".") }
            }
            items(keywordMatches, key = { it.id }) { memory ->
                ResultRow(
                    modifier = Modifier.animateItem(),
                    memory = memory,
                    subtitle = memory.categoryEnum.displayName,
                    onClick = { onSelectMemory(memory) }
                )
            }
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text.uppercase(),
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 6.dp, top = 6.dp)
    )
}

@Composable
private fun EmptyHint(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 6.dp)
    )
}

@Composable
private fun ResultRow(
    memory: MemoryItem,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    GlassSurface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        onClick = onClick
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = memory.title.ifBlank { "Untitled memory" },
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2
            )
        }
    }
}
