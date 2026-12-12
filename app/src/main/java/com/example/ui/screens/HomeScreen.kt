package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.ActivityLogEntry
import com.example.data.model.FileCategory
import com.example.data.model.WorkspaceFile
import com.example.ui.WorkspaceUiState
import com.example.ui.components.EmptyWorkspaceCard
import com.example.ui.components.ErrorBanner
import com.example.ui.components.RenameFileDialog
import com.example.ui.components.WorkspaceFileRow
import com.example.ui.components.formatRelativeDate
import com.example.ui.theme.ToolAccents

private data class QuickToolItem(
    val title: String,
    val icon: ImageVector,
    val accent: Color,
    val testTag: String,
    val onClick: () -> Unit
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    uiState: WorkspaceUiState,
    onDismissError: () -> Unit,
    onOpenEditPdf: (WorkspaceFile?) -> Unit,
    onOpenOcrScan: () -> Unit,
    onOpenVoiceToText: () -> Unit,
    onOpenDrawAnnotate: (WorkspaceFile?) -> Unit,
    onOpenCreatePdf: () -> Unit,
    onOpenMoreTools: () -> Unit,
    onOpenAllFiles: () -> Unit,
    onOpenTemplates: () -> Unit,
    onShareFile: (WorkspaceFile) -> Unit,
    onRenameFile: (WorkspaceFile, String) -> Unit,
    onDeleteFile: (WorkspaceFile) -> Unit,
    modifier: Modifier = Modifier
) {
    var showActivitySheet by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<WorkspaceFile?>(null) }

    val quickTools = remember(uiState.files) {
        val firstPdf = uiState.files.firstOrNull { it.category == FileCategory.PDF }
        listOf(
            QuickToolItem("Edit PDF", Icons.Rounded.EditNote, ToolAccents.EditRose, "quick_edit_pdf") {
                onOpenEditPdf(firstPdf)
            },
            QuickToolItem("OCR Scan", Icons.Rounded.DocumentScanner, ToolAccents.OcrCobalt, "quick_ocr_scan") {
                onOpenOcrScan()
            },
            QuickToolItem("Voice to Text", Icons.Rounded.GraphicEq, ToolAccents.VoiceEmerald, "quick_voice_text") {
                onOpenVoiceToText()
            },
            QuickToolItem("Draw & Annotate", Icons.Rounded.Brush, ToolAccents.DrawViolet, "quick_draw_annotate") {
                onOpenDrawAnnotate(firstPdf)
            },
            QuickToolItem("Create PDF", Icons.Rounded.Add, ToolAccents.CreateAmber, "quick_create_pdf") {
                onOpenCreatePdf()
            },
            QuickToolItem("More Tools", Icons.Rounded.Apps, ToolAccents.MoreTeal, "quick_more_tools") {
                onOpenMoreTools()
            }
        )
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onOpenTemplates,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("home_pro_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.WorkspacePremium,
                        contentDescription = "Document Templates",
                        tint = ToolAccents.CreateAmber,
                        modifier = Modifier.size(26.dp)
                    )
                }

                IconButton(
                    onClick = { showActivitySheet = true },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("home_activity_button")
                ) {
                    Box {
                        Icon(
                            imageVector = Icons.Rounded.Notifications,
                            contentDescription = "Activity Log",
                            tint = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.size(24.dp)
                        )
                        if (uiState.activityLog.isNotEmpty()) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary)
                                    .align(Alignment.TopEnd)
                            )
                        }
                    }
                }
            }
        }

        item {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                Brush.linearGradient(
                                    listOf(
                                        MaterialTheme.colorScheme.secondary,
                                        MaterialTheme.colorScheme.primary
                                    )
                                )
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PictureAsPdf,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "FTK PDF Pro",
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Edit  •  Convert  •  Create  •  More",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (!uiState.errorMessage.isNullOrBlank()) {
            item {
                ErrorBanner(
                    message = uiState.errorMessage,
                    onDismiss = onDismissError
                )
            }
        }

        item {
            Card(
                onClick = onOpenCreatePdf,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("home_hero_banner"),
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = Color.Transparent)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.linearGradient(
                                colors = listOf(
                                    Color(0xFF4F46E5),
                                    Color(0xFF2563EB),
                                    Color(0xFF0EA5E9)
                                )
                            )
                        )
                        .padding(horizontal = 20.dp, vertical = 18.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Your All-in-One\nPDF Toolkit",
                                style = MaterialTheme.typography.titleLarge,
                                color = Color.White,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = "Work smarter, faster with offline PDF tools",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.88f)
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(
                            horizontalAlignment = Alignment.End,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.22f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                    contentDescription = "Create PDF",
                                    tint = Color.White
                                )
                            }
                            Surface(
                                color = Color.White.copy(alpha = 0.16f),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.PictureAsPdf,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        text = "PDF",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        item {
            Text(
                text = "Quick Tools",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground
            )
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                quickTools.chunked(3).forEach { rowTools ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        rowTools.forEach { tool ->
                            QuickToolTile(
                                item = tool,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Recent Files",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                TextButton(
                    onClick = onOpenAllFiles,
                    modifier = Modifier.testTag("home_see_all_files")
                ) {
                    Text("See all")
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        if (uiState.files.isEmpty() && !uiState.isLoading) {
            item {
                EmptyWorkspaceCard(
                    icon = Icons.Rounded.AutoAwesome,
                    title = "No documents yet",
                    subtitle = "Create a PDF from images, scan with OCR, or import an existing file.",
                    primaryLabel = "Create PDF",
                    onPrimaryClick = onOpenCreatePdf
                )
            }
        } else {
            items(uiState.files.take(5), key = { it.path }) { file ->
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

        item { Spacer(Modifier.height(12.dp)) }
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

    if (showActivitySheet) {
        ModalBottomSheet(onDismissRequest = { showActivitySheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Recent Activity",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (uiState.activityLog.isEmpty()) {
                    Text(
                        text = "Operations such as PDF edits, merges, scans, and exports appear here.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 16.dp)
                    )
                } else {
                    uiState.activityLog.take(8).forEach { entry ->
                        ActivityLogRow(entry)
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun QuickToolTile(
    item: QuickToolItem,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = item.onClick)
            .minimumInteractiveComponentSize()
            .testTag(item.testTag),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(item.accent.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = item.icon,
                    contentDescription = item.title,
                    tint = item.accent,
                    modifier = Modifier.size(24.dp)
                )
            }
            Text(
                text = item.title,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun ActivityLogRow(entry: ActivityLogEntry) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = if (entry.isError) Icons.Rounded.ErrorOutline else Icons.Rounded.CheckCircle,
            contentDescription = null,
            tint = if (entry.isError) MaterialTheme.colorScheme.error else ToolAccents.SuccessGreen,
            modifier = Modifier.size(20.dp)
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = entry.title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = entry.detail,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.width(8.dp))
        Text(
            text = formatRelativeDate(entry.timestampMs),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
