package com.example.pdftools.ui.screens

import android.text.format.DateUtils
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.InsertDriveFile
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.outlined.History
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.example.pdftools.R
import com.example.pdftools.data.PdfTool
import com.example.pdftools.data.RecentFile
import com.example.pdftools.theme.LocalDarkTheme
import com.example.pdftools.ui.viewmodels.HomeViewModel
import com.example.pdftools.ui.viewmodels.RecentViewModel
import java.util.Locale

private val shortcutIds = listOf(
    "merge_pdf", "split_pdf", "compress_pdf",
    "organize_pdf", "rotate_pdf", "sign_pdf"
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    scanTool: PdfTool?,
    onToolClick: (PdfTool) -> Unit,
    onViewAllClick: () -> Unit,
    onBrowseTools: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: HomeViewModel = hiltViewModel(),
    recentViewModel: RecentViewModel = hiltViewModel()
) {
    val recents by recentViewModel.recents.collectAsState()
    val query by viewModel.searchQuery.collectAsState()
    val focus = LocalFocusManager.current
    val searching = query.isNotBlank()
    val results = remember(query, viewModel) {
        if (searching) viewModel.getFilteredTools(query).values.flatten() else emptyList()
    }
    val shortcuts = remember(viewModel) {
        shortcutIds.mapNotNull { id -> viewModel.allTools.firstOrNull { it.id == id } }
    }
    val homeScroll = rememberLazyListState()
    val resultScroll = rememberLazyListState()

    LaunchedEffect(query) {
        if (searching) resultScroll.scrollToItem(0)
    }

    Scaffold(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                TopAppBar(
                    title = {
                        Text(stringResource(R.string.app_name), Modifier.semantics { heading() })
                    },
                    modifier = Modifier.widthIn(max = 800.dp).fillMaxWidth(),
                    // MainScreen applies the system bar insets around the tabs.
                    windowInsets = WindowInsets(0, 0, 0, 0),
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background
                    )
                )
            }
        }
    ) { innerPadding ->
        Box(Modifier.fillMaxSize().padding(innerPadding), contentAlignment = Alignment.TopCenter) {
            Column(
                modifier = Modifier.widthIn(max = 800.dp).fillMaxSize().padding(horizontal = 16.dp)
            ) {
                ToolSearchField(query, viewModel::updateSearchQuery)
                if (searching) {
                    LazyColumn(
                        state = resultScroll,
                        modifier = Modifier.fillMaxWidth().weight(1f),
                        contentPadding = PaddingValues(vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (results.isEmpty()) {
                            item {
                                Column(
                                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(
                                        stringResource(R.string.no_tools_match),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    TextButton(onClick = { viewModel.updateSearchQuery("") }) {
                                        Text(stringResource(R.string.clear_search))
                                    }
                                }
                            }
                        }
                        items(results, key = { it.id }) { tool ->
                            Card(
                                onClick = {
                                    focus.clearFocus()
                                    onToolClick(tool)
                                },
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                                )
                            ) {
                                ListItem(
                                    headlineContent = { Text(tool.name) },
                                    supportingContent = { Text(tool.description) },
                                    leadingContent = { ToolIcon(tool) },
                                    colors = ListItemDefaults.colors(
                                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                                    )
                                )
                            }
                        }
                    }
                } else {
                    LazyColumn(
                        state = homeScroll,
                        modifier = Modifier.fillMaxWidth().weight(1f),
                        contentPadding = PaddingValues(top = 16.dp, bottom = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (scanTool != null) {
                            item {
                                ScanCard(scanTool, onClick = { onToolClick(scanTool) })
                            }
                        }
                        item {
                            Column(Modifier.padding(top = 4.dp)) {
                                HomeSectionHeader(
                                    title = stringResource(R.string.home_quick_actions),
                                    action = stringResource(R.string.all_tools),
                                    onAction = onBrowseTools
                                )
                                ShortcutGrid(shortcuts, onToolClick)
                            }
                        }
                        item {
                            HomeSectionHeader(
                                title = stringResource(R.string.recent_files),
                                action = stringResource(R.string.home_view_all),
                                onAction = onViewAllClick,
                                modifier = Modifier.padding(top = 4.dp)
                            )
                        }
                        if (recents.isEmpty()) {
                            item { EmptyHomeRecents() }
                        } else {
                            items(recents.take(3), key = { it.id }) { recent ->
                                HomeRecentFile(
                                    recent = recent,
                                    onRemove = { recentViewModel.deleteRecent(recent.id) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ScanCard(tool: PdfTool, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Card(
        onClick = onClick,
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = colors.primaryContainer,
            contentColor = colors.onPrimaryContainer
        )
    ) {
        ListItem(
            headlineContent = {
                Text(tool.name, style = MaterialTheme.typography.titleMedium)
            },
            supportingContent = { Text(stringResource(R.string.home_scan_description)) },
            leadingContent = {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = colors.primary,
                    contentColor = colors.onPrimary
                ) {
                    Icon(tool.icon, contentDescription = null, modifier = Modifier.padding(12.dp).size(24.dp))
                }
            },
            trailingContent = { Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null) },
            colors = ListItemDefaults.colors(
                containerColor = colors.primaryContainer,
                headlineColor = colors.onPrimaryContainer,
                supportingColor = colors.onPrimaryContainer,
                trailingIconColor = colors.onPrimaryContainer
            )
        )
    }
}

@Composable
private fun HomeSectionHeader(
    title: String,
    action: String,
    onAction: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            title,
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.weight(1f).semantics { heading() }
        )
        TextButton(onClick = onAction) { Text(action) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ShortcutGrid(tools: List<PdfTool>, onToolClick: (PdfTool) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val minTileWidth = 100.dp * LocalDensity.current.fontScale.coerceAtLeast(1f)
        val columns = when {
            maxWidth >= minTileWidth * 6 + 40.dp -> 6
            maxWidth >= minTileWidth * 3 + 16.dp -> 3
            maxWidth >= minTileWidth * 2 + 8.dp -> 2
            else -> 1
        }
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            maxItemsInEachRow = columns,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            tools.forEach { tool ->
                Card(
                    onClick = { onToolClick(tool) },
                    modifier = Modifier.weight(1f).fillMaxRowHeight(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                    )
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        ToolIcon(tool)
                        Text(
                            text = tool.name,
                            style = MaterialTheme.typography.labelMedium,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ToolIcon(tool: PdfTool) {
    val category = tool.category
    val dark = LocalDarkTheme.current
    Surface(
        shape = MaterialTheme.shapes.small,
        color = if (dark) category.darkContainerColor else category.containerColor,
        contentColor = if (dark) category.darkAccentColor else category.accentColor
    ) {
        Icon(tool.icon, contentDescription = null, modifier = Modifier.padding(8.dp).size(20.dp))
    }
}

@Composable
private fun EmptyHomeRecents() {
    ListItem(
        headlineContent = { Text(stringResource(R.string.home_no_recent_files)) },
        supportingContent = { Text(stringResource(R.string.home_no_recent_files_detail)) },
        leadingContent = { Icon(Icons.Outlined.History, contentDescription = null) },
        colors = ListItemDefaults.colors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
        modifier = Modifier.clip(MaterialTheme.shapes.medium)
    )
}

@Composable
private fun HomeRecentFile(recent: RecentFile, onRemove: () -> Unit) {
    val context = LocalContext.current
    val details by rememberRecentFileDetails(recent.filePath)
    val available = details?.available == true
    val date = remember(recent.timestamp) {
        DateUtils.getRelativeTimeSpanString(recent.timestamp, System.currentTimeMillis(), DateUtils.DAY_IN_MILLIS).toString()
    }
    var menu by remember { mutableStateOf(false) }

    val icon = when (recent.fileName.substringAfterLast('.', "").lowercase(Locale.ROOT)) {
        "pdf" -> Icons.Filled.PictureAsPdf
        "jpg", "jpeg", "png", "webp" -> Icons.Filled.Image
        else -> Icons.AutoMirrored.Filled.InsertDriveFile
    }
    val subtitle = when (val file = details) {
        null -> date
        else -> when {
            !file.available -> stringResource(R.string.home_file_unavailable)
            file.size != null -> stringResource(R.string.home_recent_file_metadata, date, file.size)
            else -> date
        }
    }
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ListItem(
                headlineContent = {
                    Text(recent.fileName, maxLines = 2, overflow = TextOverflow.Ellipsis)
                },
                supportingContent = { Text(subtitle) },
                leadingContent = {
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                    ) {
                        Icon(icon, contentDescription = null, modifier = Modifier.padding(8.dp).size(20.dp))
                    }
                },
                colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                modifier = Modifier.weight(1f).clickable(enabled = available) { openRecentFile(context, recent) }
            )
            Box(Modifier.padding(end = 4.dp)) {
                IconButton(onClick = { menu = true }) {
                    Icon(
                        Icons.Filled.MoreVert,
                        contentDescription = stringResource(R.string.home_recent_file_options, recent.fileName)
                    )
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.open_file)) },
                        enabled = available,
                        onClick = {
                            menu = false
                            openRecentFile(context, recent)
                        }
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.share_file)) },
                        enabled = available,
                        onClick = {
                            menu = false
                            shareRecentFile(context, recent)
                        }
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.home_remove_from_recents)) },
                        onClick = {
                            menu = false
                            onRemove()
                        }
                    )
                }
            }
        }
    }
}
