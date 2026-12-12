package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.model.FileCategory
import com.example.data.model.FileFilter
import com.example.data.model.StorageStats
import com.example.data.model.WorkspaceFile
import com.example.ui.WorkspaceUiState
import com.example.ui.components.EmptyWorkspaceCard
import com.example.ui.components.ErrorBanner
import com.example.ui.components.RenameFileDialog
import com.example.ui.components.WorkspaceFileRow
import com.example.ui.components.formatFileSize
import com.example.ui.theme.ToolAccents
import kotlin.math.roundToInt

@Composable
fun FilesScreen(
    uiState: WorkspaceUiState,
    filteredFiles: List<WorkspaceFile>,
    onFilterChange: (FileFilter) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onDismissError: () -> Unit,
    onImportUri: (Uri) -> Unit,
    onRefresh: () -> Unit,
    onOpenEditPdf: (WorkspaceFile) -> Unit,
    onOpenDrawAnnotate: (WorkspaceFile) -> Unit,
    onShareFile: (WorkspaceFile) -> Unit,
    onRenameFile: (WorkspaceFile, String) -> Unit,
    onDeleteFile: (WorkspaceFile) -> Unit,
    modifier: Modifier = Modifier
) {
    var searchVisible by remember { mutableStateOf(false) }
    var menuExpanded by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<WorkspaceFile?>(null) }
    var showStorageDialog by remember { mutableStateOf(false) }

    val openPdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri?.let(onImportUri)
    }

    val pickImageLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        uri?.let(onImportUri)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "My Files",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = {
                        searchVisible = !searchVisible
                        if (!searchVisible) onSearchQueryChange("")
                    },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("files_search_toggle")
                ) {
                    Icon(
                        imageVector = if (searchVisible) Icons.Rounded.Close else Icons.Rounded.Search,
                        contentDescription = "Search files"
                    )
                }
                IconButton(
                    onClick = { openPdfLauncher.launch(arrayOf("application/pdf", "text/plain")) },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("files_import_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = "Import document"
                    )
                }
                Box {
                    IconButton(
                        onClick = { menuExpanded = true },
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MoreVert,
                            contentDescription = "More file options"
                        )
                    }
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("Import PDF or Document") },
                            onClick = {
                                menuExpanded = false
                                openPdfLauncher.launch(arrayOf("application/pdf", "text/plain"))
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Import Photo") },
                            onClick = {
                                menuExpanded = false
                                pickImageLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Refresh List") },
                            onClick = {
                                menuExpanded = false
                                onRefresh()
                            }
                        )
                    }
                }
            }
        }

        AnimatedVisibility(visible = searchVisible) {
            OutlinedTextField(
                value = uiState.searchQuery,
                onValueChange = onSearchQueryChange,
                placeholder = { Text("Search by filename...") },
                singleLine = true,
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                trailingIcon = {
                    if (uiState.searchQuery.isNotEmpty()) {
                        IconButton(onClick = { onSearchQueryChange("") }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Clear search")
                        }
                    }
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 4.dp)
                    .testTag("files_search_input")
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FileFilter.entries.forEach { filter ->
                val selected = uiState.filter == filter
                FilterChip(
                    selected = selected,
                    onClick = { onFilterChange(filter) },
                    label = { Text(filter.label) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier.testTag("files_filter_${filter.name.lowercase()}")
                )
            }
        }

        if (!uiState.errorMessage.isNullOrBlank()) {
            ErrorBanner(
                message = uiState.errorMessage,
                onDismiss = onDismissError,
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 6.dp)
            )
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (filteredFiles.isEmpty()) {
                item {
                    EmptyWorkspaceCard(
                        icon = Icons.Rounded.FolderOpen,
                        title = "No matching files",
                        subtitle = if (uiState.searchQuery.isNotBlank()) {
                            "Try a different search term or switch the category filter."
                        } else {
                            "Import a PDF or image from your device to start working."
                        },
                        primaryLabel = "Import PDF",
                        onPrimaryClick = {
                            openPdfLauncher.launch(arrayOf("application/pdf"))
                        }
                    )
                }
            } else {
                items(filteredFiles, key = { it.path }) { file ->
                    WorkspaceFileRow(
                        file = file,
                        onClick = {
                            if (file.category == FileCategory.PDF) onOpenEditPdf(file)
                            else onShareFile(file)
                        },
                        onEdit = { onOpenEditPdf(file) },
                        onDraw = { onOpenDrawAnnotate(file) },
                        onShare = { onShareFile(file) },
                        onRename = { renameTarget = file },
                        onDelete = { onDeleteFile(file) }
                    )
                }
            }
        }

        StorageSummaryCard(
            stats = uiState.storageStats,
            onClick = { showStorageDialog = true },
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp)
        )
    }

    renameTarget?.let { target ->
        RenameFileDialog(
            currentName = target.name,
            onConfirm = { newName ->
                onRenameFile(target, newName)
                renameTarget = null
            },
            onDismiss = { renameTarget = null }
        )
    }

    if (showStorageDialog) {
        val stats = uiState.storageStats
        AlertDialog(
            onDismissRequest = { showStorageDialog = false },
            title = { Text("Storage Breakdown") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Total Files: ${stats.fileCount}")
                    Text("PDF Documents: ${stats.pdfCount}")
                    Text("Images: ${stats.imageCount}")
                    Text("Other Exports: ${stats.otherCount}")
                    Text("App Workspace Size: ${formatFileSize(stats.workspaceUsedBytes)}")
                    Text("Device Used: ${formatFileSize(stats.deviceUsedBytes)} / ${formatFileSize(stats.deviceTotalBytes)}")
                }
            },
            confirmButton = {
                TextButton(onClick = { showStorageDialog = false }) {
                    Text("Close")
                }
            }
        )
    }
}

@Composable
private fun StorageSummaryCard(
    stats: StorageStats,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val pct = (stats.usedPercent * 100f).roundToInt().coerceIn(0, 100)
    val trackColor = MaterialTheme.colorScheme.outlineVariant
    val progressColor = ToolAccents.VoiceEmerald

    Card(
        onClick = onClick,
        modifier = modifier
            .fillMaxWidth()
            .testTag("storage_summary_card"),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier.size(52.dp),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val strokeWidth = 5.dp.toPx()
                    drawArc(
                        color = trackColor,
                        startAngle = 0f,
                        sweepAngle = 360f,
                        useCenter = false,
                        style = Stroke(width = strokeWidth)
                    )
                    drawArc(
                        color = progressColor,
                        startAngle = -90f,
                        sweepAngle = 360f * stats.usedPercent.coerceIn(0.02f, 1f),
                        useCenter = false,
                        style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                    )
                }
                Text(
                    text = "$pct%",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Storage Used",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "${formatFileSize(stats.deviceUsedBytes)} / ${formatFileSize(stats.deviceTotalBytes)}  •  Workspace ${formatFileSize(stats.workspaceUsedBytes)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = "Storage breakdown",
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
