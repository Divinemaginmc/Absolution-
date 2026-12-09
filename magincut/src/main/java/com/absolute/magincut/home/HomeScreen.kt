package com.absolute.magincut.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.ClosedCaption
import androidx.compose.material.icons.filled.Compress
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FaceRetouchingNatural
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Photo
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.absolute.magincut.data.ProjectEntity
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Bottom destinations of the CapCut-style home. */
enum class HomeTab { Edit, Templates, AiLab, Projects, Inbox, Me }

private val Ink = Color(0xFF101114)
private val CardBlue = Color(0xFFE9F2FC)
private val MutedGray = Color(0xFF8A8F98)
private val TabGray = Color(0xFF9AA0A6)
private val PlaceholderGray = Color(0xFFF1F4F8)
private val Hairline = Color(0xFFE6E9EE)

private val HeaderGradient = Brush.verticalGradient(
    0.00f to Color(0xFF0B54CB),
    0.28f to Color(0xFF1466DE),
    0.52f to Color(0xFF3EA6EE),
    0.72f to Color(0xFF9FD8F7),
    0.88f to Color(0xFFE3F2FD),
    1.00f to Color.White,
)

private val HeaderGlow = Brush.horizontalGradient(
    0.35f to Color.Transparent,
    0.80f to Color(0xFF54C1F3).copy(alpha = 0.32f),
    1.00f to Color(0xFF66CCF6).copy(alpha = 0.42f),
)

private data class ToolSpec(val label: String, val icon: ImageVector)

// The visible CapCut tool grid. Each tile reports honestly until the feature exists.
private val HomeTools = listOf(
    ToolSpec("AutoCut", Icons.Default.ContentCut),
    ToolSpec("Space", Icons.Default.Cloud),
    ToolSpec("Retouch", Icons.Default.FaceRetouchingNatural),
    ToolSpec("AI generator", Icons.Default.AutoAwesome),
    ToolSpec("Photo tools", Icons.Default.Photo),
    ToolSpec("Audio tools", Icons.Default.GraphicEq),
    ToolSpec("Auto enhance", Icons.Default.AutoFixHigh),
    ToolSpec("Marketing tools", Icons.Default.ShoppingBag),
    ToolSpec("Auto captions", Icons.Default.ClosedCaption),
    ToolSpec("Script to video", Icons.Default.Description),
    ToolSpec("Auto subtitle", Icons.Default.Subtitles),
    ToolSpec("Video compressor", Icons.Default.Compress),
)

/**
 * CapCut-inspired home: gradient hero, action cards, recent projects and a tool grid,
 * above a six-item bottom bar. Everything wired to real Room/SAF behavior; unbuilt
 * tools surface a "coming soon" message instead of pretending to work.
 */
@Composable
fun HomeScreen(
    projects: List<ProjectEntity>,
    busy: Boolean,
    onCreateProject: () -> Unit,
    onOpenProject: (String) -> Unit,
    onDeleteProject: (String) -> Unit,
    onRenameProject: (String, String) -> Unit,
    onImport: () -> Unit,
    onInfo: (String) -> Unit,
) {
    var tab by rememberSaveable { mutableStateOf(HomeTab.Edit) }
    var searching by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var deleteId by remember { mutableStateOf<String?>(null) }
    val visibleProjects = if (query.isBlank()) projects
    else projects.filter { it.name.contains(query.trim(), ignoreCase = true) }

    Column(Modifier.fillMaxSize().background(Color.White)) {
        Box(Modifier.weight(1f)) {
            when (tab) {
                HomeTab.Edit -> EditTab(
                    projects = visibleProjects,
                    query = query,
                    searching = searching,
                    busy = busy,
                    onSearchToggle = { searching = !searching; if (!searching) query = "" },
                    onQueryChange = { query = it },
                    onCreateProject = onCreateProject,
                    onOpenProject = onOpenProject,
                    onImport = onImport,
                    onInfo = onInfo,
                    onShowProjects = { tab = HomeTab.Projects },
                )
                HomeTab.Projects -> ProjectsTab(
                    projects = visibleProjects,
                    onOpenProject = onOpenProject,
                    onDeleteRequest = { deleteId = it },
                    onRenameRequest = onRenameProject,
                )
                HomeTab.Templates -> PlaceholderTab("Templates", Icons.Default.Dashboard)
                HomeTab.AiLab -> PlaceholderTab("AI Lab", Icons.Default.Psychology)
                HomeTab.Inbox -> PlaceholderTab("Inbox", Icons.Default.Notifications)
                HomeTab.Me -> MeTab()
            }
        }
        HomeBottomBar(current = tab, onSelect = { tab = it })
    }

    if (deleteId != null) AlertDialog(
        onDismissRequest = { deleteId = null },
        title = { Text("Delete project?") },
        text = { Text("The project and its edits will be deleted. Original media is not deleted.") },
        confirmButton = { TextButton(onClick = { deleteId?.let(onDeleteProject); deleteId = null }) { Text("Delete") } },
        dismissButton = { TextButton(onClick = { deleteId = null }) { Text("Cancel") } },
    )
}

@Composable
private fun EditTab(
    projects: List<ProjectEntity>,
    query: String,
    searching: Boolean,
    busy: Boolean,
    onSearchToggle: () -> Unit,
    onQueryChange: (String) -> Unit,
    onCreateProject: () -> Unit,
    onOpenProject: (String) -> Unit,
    onImport: () -> Unit,
    onInfo: (String) -> Unit,
    onShowProjects: () -> Unit,
) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Box(Modifier.fillMaxWidth().background(HeaderGradient)) {
            Box(Modifier.matchParentSize().background(HeaderGlow))
            Column(
                Modifier.fillMaxWidth().statusBarsPadding()
                    .padding(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 20.dp),
            ) {
                Row(Modifier.fillMaxWidth().height(44.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Import",
                        color = Color.White,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.clickable(enabled = !busy, onClick = onImport).padding(top = 6.dp, end = 16.dp, bottom = 6.dp),
                    )
                    Spacer(Modifier.weight(1f))
                    Box(
                        Modifier.size(40.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.16f))
                            .clickable(onClick = onSearchToggle),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            if (searching) Icons.Default.Close else Icons.Default.Search,
                            contentDescription = if (searching) "Close search" else "Search projects",
                            tint = Color.White,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
                if (searching) {
                    Spacer(Modifier.height(8.dp))
                    BasicTextField(
                        value = query,
                        onValueChange = onQueryChange,
                        singleLine = true,
                        textStyle = TextStyle(color = Ink, fontSize = 15.sp),
                        cursorBrush = SolidColor(Ink),
                        modifier = Modifier.fillMaxWidth(),
                        decorationBox = { inner ->
                            Box(
                                Modifier.fillMaxWidth().height(44.dp).clip(RoundedCornerShape(22.dp))
                                    .background(Color.White.copy(alpha = 0.95f)).padding(horizontal = 16.dp),
                                contentAlignment = Alignment.CenterStart,
                            ) {
                                if (query.isEmpty()) Text("Search projects", color = MutedGray, fontSize = 15.sp)
                                inner()
                            }
                        },
                    )
                } else {
                    Spacer(Modifier.height(24.dp))
                    Text("Video create", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(4.dp))
                    Row(
                        Modifier.fillMaxWidth().clickable(enabled = !busy, onClick = onCreateProject),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Get started", color = Color.White, fontSize = 34.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.width(10.dp))
                        Box(
                            Modifier.size(26.dp).clip(RoundedCornerShape(8.dp)).background(Color.White.copy(alpha = 0.24f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Default.ChevronRight, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                        }
                    }
                }
                Spacer(Modifier.height(18.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    ActionCard("New video", Modifier.weight(1f), enabled = !busy, onClick = onCreateProject)
                    ActionCard("Edit photo", Modifier.weight(1f), enabled = true, onClick = { onInfo("Photo editing is coming soon.") })
                }
                Spacer(Modifier.height(16.dp))
                if (query.isNotBlank() && projects.isEmpty()) {
                    Text("No projects match \"${query.trim()}\".", color = Color.White, fontSize = 13.sp)
                } else {
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (projects.isEmpty()) NewProjectChip(enabled = !busy, onClick = onCreateProject)
                        projects.take(10).forEach { project ->
                            RecentProject(project = project, onClick = { onOpenProject(project.id) })
                        }
                        AllProjectsChip(onClick = onShowProjects)
                    }
                }
            }
        }
        Column(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 14.dp, bottom = 10.dp)) {
            HomeTools.chunked(3).forEach { rowTools ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                    rowTools.forEach { spec ->
                        ToolCell(spec, Modifier.weight(1f)) { onInfo("${spec.label} is coming soon.") }
                    }
                }
                Spacer(Modifier.height(4.dp))
            }
        }
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun ActionCard(label: String, modifier: Modifier, enabled: Boolean, onClick: () -> Unit) {
    Column(
        modifier.height(112.dp).clip(RoundedCornerShape(16.dp)).background(CardBlue)
            .clickable(enabled = enabled, onClick = onClick).padding(vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(Modifier.size(40.dp).clip(RoundedCornerShape(11.dp)).background(Ink), contentAlignment = Alignment.Center) {
            Icon(Icons.Default.Add, contentDescription = null, tint = Color.White, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.height(10.dp))
        Text(label, color = Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun NewProjectChip(enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.size(88.dp).clip(RoundedCornerShape(14.dp)).background(Color.White.copy(alpha = 0.55f))
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(Icons.Default.Add, contentDescription = null, tint = Ink, modifier = Modifier.size(24.dp))
            Spacer(Modifier.height(4.dp))
            Text("New project", color = Ink, fontSize = 11.sp, fontWeight = FontWeight.Medium)
        }
    }
}

@Composable
private fun RecentProject(project: ProjectEntity, onClick: () -> Unit) {
    Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            recentLabel(project.updatedAt),
            color = MutedGray,
            fontSize = 11.sp,
            modifier = Modifier.padding(bottom = 6.dp),
        )
        Box(Modifier.size(88.dp).clip(RoundedCornerShape(14.dp)).background(Color(0xFF0D0E10)).clickable(onClick = onClick)) {
            Icon(
                Icons.Default.Videocam,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.32f),
                modifier = Modifier.size(26.dp).align(Alignment.Center),
            )
            Row(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                    .background(Color.Black.copy(alpha = 0.62f)).padding(horizontal = 6.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Default.ContentCut, contentDescription = null, tint = Color.White, modifier = Modifier.size(11.dp))
                Spacer(Modifier.width(4.dp))
                Text(
                    project.name,
                    color = Color.White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun AllProjectsChip(onClick: () -> Unit) {
    Box(
        Modifier.width(48.dp).height(88.dp).clip(RoundedCornerShape(14.dp)).background(Color(0xFFC9DDF0))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(Icons.Default.ChevronRight, contentDescription = "All projects", tint = Color(0xFF333A44), modifier = Modifier.size(22.dp))
    }
}

@Composable
private fun ToolCell(spec: ToolSpec, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier.clickable(onClick = onClick).padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(spec.icon, contentDescription = null, tint = Ink, modifier = Modifier.size(26.dp))
        Spacer(Modifier.height(8.dp))
        Text(
            spec.label,
            color = Ink,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun ProjectsTab(
    projects: List<ProjectEntity>,
    onOpenProject: (String) -> Unit,
    onDeleteRequest: (String) -> Unit,
    onRenameRequest: (String, String) -> Unit,
) {
    var renameId by remember { mutableStateOf<String?>(null) }
    var renameDraft by remember { mutableStateOf("") }
    if (renameId != null) AlertDialog(
        onDismissRequest = { renameId = null },
        title = { Text("Rename project") },
        text = {
            OutlinedTextField(
                value = renameDraft,
                onValueChange = { renameDraft = it.take(60) },
                label = { Text("Project name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            TextButton(
                onClick = { renameId?.let { onRenameRequest(it, renameDraft) }; renameId = null },
                enabled = renameDraft.isNotBlank(),
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = { renameId = null }) { Text("Cancel") } },
    )
    Column(Modifier.fillMaxSize().background(Color.White).statusBarsPadding()) {
        Text(
            "Projects",
            color = Ink,
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 10.dp),
        )
        if (projects.isEmpty()) {
            Column(
                Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Icon(Icons.Default.Folder, contentDescription = null, tint = TabGray, modifier = Modifier.size(44.dp))
                Spacer(Modifier.height(12.dp))
                Text("Your projects will appear here.", color = MutedGray, fontSize = 14.sp)
            }
        } else {
            LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(projects, key = { it.id }) { project ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color(0xFFF4F6F9))
                            .clickable { onOpenProject(project.id) }.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.size(44.dp).clip(RoundedCornerShape(10.dp)).background(Ink), contentAlignment = Alignment.Center) {
                            Icon(Icons.Default.ContentCut, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                project.name,
                                color = Ink,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Spacer(Modifier.height(2.dp))
                            Text("Edited ${editedLabel(project.updatedAt)}", color = MutedGray, fontSize = 12.sp)
                        }
                        IconButton(onClick = { renameDraft = project.name; renameId = project.id }) {
                            Icon(Icons.Default.Edit, contentDescription = "Rename ${project.name}", tint = MutedGray)
                        }
                        IconButton(onClick = { onDeleteRequest(project.id) }) {
                            Icon(Icons.Default.Delete, contentDescription = "Delete ${project.name}", tint = Color(0xFFD93025))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PlaceholderTab(title: String, icon: ImageVector) {
    Column(
        Modifier.fillMaxSize().background(Color.White).statusBarsPadding(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(Modifier.size(72.dp).clip(CircleShape).background(PlaceholderGray), contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, tint = TabGray, modifier = Modifier.size(34.dp))
        }
        Spacer(Modifier.height(16.dp))
        Text(title, color = Ink, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        Text("Coming soon in MAGIN CUT.", color = MutedGray, fontSize = 14.sp)
    }
}

@Composable
private fun MeTab() {
    Column(
        Modifier.fillMaxSize().background(Color.White).statusBarsPadding(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(Modifier.size(76.dp).clip(CircleShape).background(Ink), contentAlignment = Alignment.Center) {
            Icon(Icons.Default.Person, contentDescription = null, tint = Color.White, modifier = Modifier.size(40.dp))
        }
        Spacer(Modifier.height(16.dp))
        Text("MAGIN CUT", color = Ink, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        Text("YOUR STORIES, YOUR CUT.", color = Color(0xFF0E8C84), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(10.dp))
        Text("Version 0.1-foundation", color = MutedGray, fontSize = 12.sp)
    }
}

@Composable
private fun HomeBottomBar(current: HomeTab, onSelect: (HomeTab) -> Unit) {
    Column {
        Box(Modifier.fillMaxWidth().height(1.dp).background(Hairline))
        NavigationBar(containerColor = Color.White, tonalElevation = 0.dp) {
            BottomBarItem(HomeTab.Edit, "Edit", Icons.Default.ContentCut, current, onSelect)
            BottomBarItem(HomeTab.Templates, "Templates", Icons.Default.Dashboard, current, onSelect)
            BottomBarItem(HomeTab.AiLab, "AI Lab", Icons.Default.Psychology, current, onSelect)
            BottomBarItem(HomeTab.Projects, "Projects", Icons.Default.Folder, current, onSelect)
            BottomBarItem(HomeTab.Inbox, "Inbox", Icons.Default.Notifications, current, onSelect)
            BottomBarItem(HomeTab.Me, "Me", Icons.Default.Person, current, onSelect)
        }
    }
}

@Composable
private fun RowScope.BottomBarItem(
    tab: HomeTab,
    label: String,
    icon: ImageVector,
    current: HomeTab,
    onSelect: (HomeTab) -> Unit,
) {
    NavigationBarItem(
        selected = current == tab,
        onClick = { onSelect(tab) },
        icon = { Icon(icon, contentDescription = label, modifier = Modifier.size(24.dp)) },
        label = { Text(label, fontSize = 11.sp, fontWeight = if (current == tab) FontWeight.SemiBold else FontWeight.Normal) },
        colors = NavigationBarItemDefaults.colors(
            selectedIconColor = Ink,
            unselectedIconColor = TabGray,
            selectedTextColor = Ink,
            unselectedTextColor = TabGray,
            indicatorColor = Color.Transparent,
        ),
    )
}

private fun recentLabel(updatedAt: Long): String =
    SimpleDateFormat("MMdd-HH", Locale.US).format(Date(updatedAt))

private fun editedLabel(updatedAt: Long): String =
    SimpleDateFormat("MMM d, HH:mm", Locale.US).format(Date(updatedAt))
