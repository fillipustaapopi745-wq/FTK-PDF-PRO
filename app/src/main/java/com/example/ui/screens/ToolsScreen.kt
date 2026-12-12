package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.CallSplit
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Compress
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.MergeType
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.model.ConvertFormat
import com.example.data.model.FileCategory
import com.example.data.model.WorkspaceFile
import com.example.ui.WorkspaceUiState
import com.example.ui.components.ErrorBanner
import com.example.ui.components.formatFileSize
import com.example.ui.theme.ToolAccents
import kotlin.math.roundToInt

private enum class PdfToolAction(
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val accent: Color,
    val testTag: String
) {
    MERGE("Merge PDF", "Combine multiple files", Icons.Rounded.MergeType, ToolAccents.OcrCobalt, "tool_merge"),
    SPLIT("Split PDF", "Separate pages", Icons.AutoMirrored.Rounded.CallSplit, ToolAccents.VoiceEmerald, "tool_split"),
    COMPRESS("Compress PDF", "Reduce file size", Icons.Rounded.Compress, ToolAccents.CreateAmber, "tool_compress"),
    CONVERT("Convert PDF", "PDF to Word, Excel, Image", Icons.Rounded.SwapHoriz, ToolAccents.MoreTeal, "tool_convert"),
    PROTECT("Protect PDF", "Add password", Icons.Rounded.Lock, ToolAccents.EditRose, "tool_protect"),
    UNLOCK("Unlock PDF", "Remove password", Icons.Rounded.LockOpen, ToolAccents.DrawViolet, "tool_unlock")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ToolsScreen(
    uiState: WorkspaceUiState,
    onDismissError: () -> Unit,
    onImportUri: (Uri, (WorkspaceFile) -> Unit) -> Unit,
    onMergePdfs: (List<String>, String, (WorkspaceFile) -> Unit) -> Unit,
    onSplitPdf: (WorkspaceFile, String, String?, (List<WorkspaceFile>) -> Unit) -> Unit,
    onCompressPdf: (WorkspaceFile, Int, String?, (WorkspaceFile, Long) -> Unit) -> Unit,
    onConvertPdf: (WorkspaceFile, ConvertFormat, String?, (List<WorkspaceFile>) -> Unit) -> Unit,
    onProtectPdf: (WorkspaceFile, String, (WorkspaceFile) -> Unit) -> Unit,
    onUnlockPdf: (WorkspaceFile, String, (WorkspaceFile) -> Unit) -> Unit,
    onOpenPdf: (WorkspaceFile) -> Unit,
    modifier: Modifier = Modifier
) {
    var activeTool by remember { mutableStateOf<PdfToolAction?>(null) }
    val pdfFiles = remember(uiState.files) {
        uiState.files.filter { it.category == FileCategory.PDF }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text(
                text = "More Tools",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "Select any utility to process workspace or imported PDF files",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        if (!uiState.errorMessage.isNullOrBlank()) {
            item {
                ErrorBanner(
                    message = uiState.errorMessage,
                    onDismiss = onDismissError
                )
            }
        }

        items(PdfToolAction.entries) { tool ->
            Card(
                onClick = { activeTool = tool },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag(tool.testTag),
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
                        modifier = Modifier
                            .size(46.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(tool.accent.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = tool.icon,
                            contentDescription = tool.title,
                            tint = tool.accent,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = tool.title,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = tool.subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }

    activeTool?.let { tool ->
        ModalBottomSheet(onDismissRequest = { activeTool = null }) {
            ToolWorkflowSheet(
                tool = tool,
                pdfFiles = pdfFiles,
                onDismiss = { activeTool = null },
                onImportUri = onImportUri,
                onMergePdfs = onMergePdfs,
                onSplitPdf = onSplitPdf,
                onCompressPdf = onCompressPdf,
                onConvertPdf = onConvertPdf,
                onProtectPdf = onProtectPdf,
                onUnlockPdf = onUnlockPdf,
                onOpenPdf = onOpenPdf
            )
        }
    }
}

@Composable
private fun ToolWorkflowSheet(
    tool: PdfToolAction,
    pdfFiles: List<WorkspaceFile>,
    onDismiss: () -> Unit,
    onImportUri: (Uri, (WorkspaceFile) -> Unit) -> Unit,
    onMergePdfs: (List<String>, String, (WorkspaceFile) -> Unit) -> Unit,
    onSplitPdf: (WorkspaceFile, String, String?, (List<WorkspaceFile>) -> Unit) -> Unit,
    onCompressPdf: (WorkspaceFile, Int, String?, (WorkspaceFile, Long) -> Unit) -> Unit,
    onConvertPdf: (WorkspaceFile, ConvertFormat, String?, (List<WorkspaceFile>) -> Unit) -> Unit,
    onProtectPdf: (WorkspaceFile, String, (WorkspaceFile) -> Unit) -> Unit,
    onUnlockPdf: (WorkspaceFile, String, (WorkspaceFile) -> Unit) -> Unit,
    onOpenPdf: (WorkspaceFile) -> Unit
) {
    val selectedPaths = remember { mutableStateListOf<String>() }
    var selectedSingle by remember(pdfFiles) {
        mutableStateOf(
            when (tool) {
                PdfToolAction.UNLOCK -> pdfFiles.firstOrNull { it.isEncrypted } ?: pdfFiles.firstOrNull()
                else -> pdfFiles.firstOrNull()
            }
        )
    }
    var mergeOutputName by remember { mutableStateOf("Merged_${System.currentTimeMillis() % 10000}.pdf") }
    var splitRange by remember { mutableStateOf("1") }
    var qualitySlider by remember { mutableFloatStateOf(65f) }
    var convertFormat by remember { mutableStateOf(ConvertFormat.IMAGES_PNG) }
    var password by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var validationError by remember { mutableStateOf<String?>(null) }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri?.let {
            onImportUri(it) { imported ->
                if (tool == PdfToolAction.MERGE) {
                    if (!selectedPaths.contains(imported.path)) selectedPaths.add(imported.path)
                } else {
                    selectedSingle = imported
                }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = tool.title,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            OutlinedButton(
                onClick = { importLauncher.launch(arrayOf("application/pdf")) },
                modifier = Modifier.minimumInteractiveComponentSize()
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("Import")
            }
        }

        if (!validationError.isNullOrBlank()) {
            ErrorBanner(message = validationError!!, onDismiss = { validationError = null })
        }

        if (pdfFiles.isEmpty()) {
            Text(
                text = "No PDF files in workspace. Tap Import above to pick a PDF from your device.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else if (tool == PdfToolAction.MERGE) {
            Text(
                text = "Select 2 or more unencrypted PDFs to merge:",
                style = MaterialTheme.typography.labelLarge
            )
            pdfFiles.forEach { file ->
                val checked = selectedPaths.contains(file.path)
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable {
                            if (checked) selectedPaths.remove(file.path) else selectedPaths.add(file.path)
                        },
                    color = if (checked) MaterialTheme.colorScheme.primaryContainer
                    else MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(checked = checked, onCheckedChange = null)
                        Spacer(Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(file.name, style = MaterialTheme.typography.bodyMedium)
                            Text(
                                "${formatFileSize(file.sizeBytes)} • ${file.pageCount} pg",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
            OutlinedTextField(
                value = mergeOutputName,
                onValueChange = { mergeOutputName = it },
                label = { Text("Output file name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        } else {
            Text("Choose PDF:", style = MaterialTheme.typography.labelLarge)
            pdfFiles.forEach { file ->
                val selected = selectedSingle?.path == file.path
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { selectedSingle = file },
                    color = if (selected) MaterialTheme.colorScheme.primaryContainer
                    else MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(selected = selected, onClick = null)
                        Spacer(Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(file.name, style = MaterialTheme.typography.bodyMedium)
                            val lockLabel = if (file.isEncrypted) "Protected" else "${file.pageCount} pg"
                            Text(
                                "${formatFileSize(file.sizeBytes)} • $lockLabel",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            when (tool) {
                PdfToolAction.SPLIT -> {
                    OutlinedTextField(
                        value = splitRange,
                        onValueChange = { splitRange = it },
                        label = { Text("Pages (e.g. 1-2, 3, or all)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                PdfToolAction.COMPRESS -> {
                    Text(
                        text = "Image Quality: ${qualitySlider.roundToInt()}%",
                        style = MaterialTheme.typography.labelLarge
                    )
                    Slider(
                        value = qualitySlider,
                        onValueChange = { qualitySlider = it },
                        valueRange = 25f..90f
                    )
                }

                PdfToolAction.CONVERT -> {
                    Text("Target Format:", style = MaterialTheme.typography.labelLarge)
                    ConvertFormat.entries.forEach { fmt ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { convertFormat = fmt }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(selected = convertFormat == fmt, onClick = null)
                            Spacer(Modifier.width(8.dp))
                            Text(fmt.label, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }

                PdfToolAction.PROTECT, PdfToolAction.UNLOCK -> {
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = {
                            Text(
                                if (tool == PdfToolAction.PROTECT) "New password (min 4 chars)"
                                else "Current PDF password"
                            )
                        },
                        singleLine = true,
                        visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { showPassword = !showPassword }) {
                                Icon(
                                    imageVector = if (showPassword) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                    contentDescription = "Toggle password visibility"
                                )
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                PdfToolAction.MERGE -> {}
            }

            if (selectedSingle?.isEncrypted == true && tool != PdfToolAction.UNLOCK && tool != PdfToolAction.PROTECT) {
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("Password for protected PDF") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        Spacer(Modifier.height(4.dp))

        Button(
            onClick = {
                validationError = null
                when (tool) {
                    PdfToolAction.MERGE -> {
                        if (selectedPaths.size < 2) {
                            validationError = "Select at least 2 PDFs to merge"
                            return@Button
                        }
                        onMergePdfs(selectedPaths.toList(), mergeOutputName) { created ->
                            onDismiss()
                            onOpenPdf(created)
                        }
                    }

                    PdfToolAction.SPLIT -> {
                        val target = selectedSingle ?: run {
                            validationError = "Choose a PDF first"
                            return@Button
                        }
                        onSplitPdf(target, splitRange, password.takeIf { it.isNotEmpty() }) { parts ->
                            onDismiss()
                            parts.firstOrNull()?.let(onOpenPdf)
                        }
                    }

                    PdfToolAction.COMPRESS -> {
                        val target = selectedSingle ?: run {
                            validationError = "Choose a PDF first"
                            return@Button
                        }
                        onCompressPdf(
                            target,
                            qualitySlider.roundToInt(),
                            password.takeIf { it.isNotEmpty() }
                        ) { compressed, _ ->
                            onDismiss()
                            onOpenPdf(compressed)
                        }
                    }

                    PdfToolAction.CONVERT -> {
                        val target = selectedSingle ?: run {
                            validationError = "Choose a PDF first"
                            return@Button
                        }
                        onConvertPdf(target, convertFormat, password.takeIf { it.isNotEmpty() }) {
                            onDismiss()
                        }
                    }

                    PdfToolAction.PROTECT -> {
                        val target = selectedSingle ?: run {
                            validationError = "Choose a PDF first"
                            return@Button
                        }
                        if (password.length < 4) {
                            validationError = "Password must be at least 4 characters"
                            return@Button
                        }
                        onProtectPdf(target, password) {
                            onDismiss()
                        }
                    }

                    PdfToolAction.UNLOCK -> {
                        val target = selectedSingle ?: run {
                            validationError = "Choose a PDF first"
                            return@Button
                        }
                        if (password.isEmpty()) {
                            validationError = "Enter the PDF password"
                            return@Button
                        }
                        onUnlockPdf(target, password) { unlocked ->
                            onDismiss()
                            onOpenPdf(unlocked)
                        }
                    }
                }
            },
            enabled = pdfFiles.isNotEmpty(),
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .testTag("tool_execute_button")
        ) {
            Text("Run ${tool.title}")
        }
        Spacer(Modifier.height(16.dp))
    }
}
