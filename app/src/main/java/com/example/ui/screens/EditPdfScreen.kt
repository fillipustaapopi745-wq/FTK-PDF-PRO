package com.example.ui.screens

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.FormatUnderlined
import androidx.compose.material.icons.rounded.Highlight
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.RotateRight
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.StrikethroughS
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.FileCategory
import com.example.data.model.MarkupKind
import com.example.data.model.PdfEditAnnotation
import com.example.data.model.WorkspaceFile
import com.example.data.pdf.PdfEngine
import com.example.data.pdf.PdfInvalidPasswordException
import com.example.data.pdf.PdfPasswordRequiredException
import com.example.ui.components.EmptyWorkspaceCard
import com.example.ui.components.ErrorBanner
import com.example.ui.components.PasswordPromptDialog
import com.example.ui.theme.ToolAccents
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditPdfScreen(
    initialFile: WorkspaceFile?,
    workspaceFiles: List<WorkspaceFile>,
    pdfEngine: PdfEngine,
    onBack: () -> Unit,
    onOpenDraw: (WorkspaceFile) -> Unit,
    onShareFile: (WorkspaceFile) -> Unit,
    onSaved: (WorkspaceFile) -> Unit,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    val pdfCandidates = remember(workspaceFiles) {
        workspaceFiles.filter { it.category == FileCategory.PDF }
    }
    var activeFile by remember(initialFile, pdfCandidates) {
        mutableStateOf(initialFile ?: pdfCandidates.firstOrNull())
    }
    var currentPage by remember { mutableIntStateOf(0) }
    var totalPages by remember { mutableIntStateOf(activeFile?.pageCount?.coerceAtLeast(1) ?: 1) }
    var pageBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var isLoadingPage by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var sessionPassword by remember { mutableStateOf<String?>(null) }
    var showPasswordDialog by remember { mutableStateOf(false) }
    var passwordError by remember { mutableStateOf<String?>(null) }
    var reloadNonce by remember { mutableIntStateOf(0) }

    val annotationsByPage = remember { mutableStateMapOf<Int, MutableList<PdfEditAnnotation>>() }
    var selectedAnnotationId by remember { mutableStateOf<String?>(null) }

    var showTextDialog by remember { mutableStateOf(false) }
    var showLinkDialog by remember { mutableStateOf(false) }
    var showMoreSheet by remember { mutableStateOf(false) }
    var showFilePickerSheet by remember { mutableStateOf(false) }
    var showExtractedTextDialog by remember { mutableStateOf<String?>(null) }
    var topMenuExpanded by remember { mutableStateOf(false) }
    var isSaving by remember { mutableStateOf(false) }

    val imagePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                pdfEngine.copyUriToTempImage(uri)
                    .onSuccess { imgFile ->
                        val list = annotationsByPage.getOrPut(currentPage) { mutableStateListOf() }
                        val newItem = PdfEditAnnotation.ImageOverlay(
                            id = "img_${System.nanoTime()}",
                            pageIndex = currentPage,
                            xNorm = 0.25f,
                            yNorm = 0.25f,
                            imagePath = imgFile.absolutePath
                        )
                        list.add(newItem)
                        selectedAnnotationId = newItem.id
                    }
                    .onFailure { err ->
                        errorMessage = err.message ?: "Unable to load selected image"
                    }
            }
        }
    }

    val importExternalPdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                pdfEngine.importFromUri(uri)
                    .onSuccess { imported ->
                        activeFile = imported
                        currentPage = 0
                        sessionPassword = null
                        annotationsByPage.clear()
                        reloadNonce++
                    }
                    .onFailure { err ->
                        errorMessage = err.message ?: "Failed to import PDF"
                    }
            }
        }
    }

    LaunchedEffect(activeFile?.path, currentPage, sessionPassword, reloadNonce) {
        val file = activeFile ?: return@LaunchedEffect
        isLoadingPage = true
        errorMessage = null
        val javaFile = File(file.path)
        pdfEngine.getPdfPageCount(javaFile, sessionPassword)
            .onSuccess { count ->
                totalPages = count.coerceAtLeast(1)
                if (currentPage >= totalPages) currentPage = totalPages - 1
                pdfEngine.renderPdfPage(javaFile, currentPage, 1200, sessionPassword)
                    .onSuccess { bmp ->
                        pageBitmap = bmp
                        isLoadingPage = false
                    }
                    .onFailure { err ->
                        isLoadingPage = false
                        when (err) {
                            is PdfPasswordRequiredException -> {
                                passwordError = null
                                showPasswordDialog = true
                            }
                            is PdfInvalidPasswordException -> {
                                passwordError = "Incorrect password. Try again."
                                showPasswordDialog = true
                            }
                            else -> errorMessage = err.message ?: "Unable to render PDF page"
                        }
                    }
            }
            .onFailure { err ->
                isLoadingPage = false
                when (err) {
                    is PdfPasswordRequiredException -> {
                        passwordError = null
                        showPasswordDialog = true
                    }
                    is PdfInvalidPasswordException -> {
                        passwordError = "Incorrect password. Try again."
                        showPasswordDialog = true
                    }
                    else -> errorMessage = err.message ?: "Unable to open PDF"
                }
            }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("edit_pdf_back")
            ) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clickable { showFilePickerSheet = true }
            ) {
                Text(
                    text = "Edit PDF",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
                if (activeFile != null) {
                    Text(
                        text = activeFile!!.name,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Box {
                IconButton(
                    onClick = { topMenuExpanded = true },
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(Icons.Rounded.MoreVert, contentDescription = "PDF menu")
                }
                DropdownMenu(
                    expanded = topMenuExpanded,
                    onDismissRequest = { topMenuExpanded = false }
                ) {
                    DropdownMenuItem(
                        text = { Text("Switch Workspace PDF") },
                        onClick = {
                            topMenuExpanded = false
                            showFilePickerSheet = true
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Import PDF from Device") },
                        onClick = {
                            topMenuExpanded = false
                            importExternalPdfLauncher.launch(arrayOf("application/pdf"))
                        }
                    )
                    if (activeFile != null) {
                        DropdownMenuItem(
                            text = { Text("Share PDF") },
                            onClick = {
                                topMenuExpanded = false
                                onShareFile(activeFile!!)
                            }
                        )
                    }
                }
            }
        }

        if (!errorMessage.isNullOrBlank()) {
            ErrorBanner(
                message = errorMessage!!,
                onDismiss = { errorMessage = null },
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
            )
        }

        if (activeFile == null) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .padding(20.dp),
                contentAlignment = Alignment.Center
            ) {
                EmptyWorkspaceCard(
                    icon = Icons.Rounded.TextFields,
                    title = "No PDF Selected",
                    subtitle = "Import a PDF document from your device or create one first.",
                    primaryLabel = "Import PDF",
                    onPrimaryClick = { importExternalPdfLauncher.launch(arrayOf("application/pdf")) }
                )
            }
        } else {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                contentAlignment = Alignment.Center
            ) {
                val bmp = pageBitmap
                val aspect = if (bmp != null && bmp.height > 0) {
                    bmp.width.toFloat() / bmp.height.toFloat()
                } else {
                    0.707f
                }
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(aspect.coerceIn(0.55f, 1.5f))
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color.White)
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp))
                ) {
                    val density = LocalDensity.current
                    val canvasW = with(density) { maxWidth.toPx() }
                    val canvasH = with(density) { maxHeight.toPx() }

                    if (bmp != null) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = "PDF Page ${currentPage + 1}",
                            contentScale = ContentScale.FillBounds,
                            modifier = Modifier.fillMaxSize()
                        )
                    }

                    val pageOverlays = annotationsByPage[currentPage].orEmpty()
                    pageOverlays.forEach { ann ->
                        val isSelected = selectedAnnotationId == ann.id
                        Box(
                            modifier = Modifier
                                .offset {
                                    IntOffset(
                                        (ann.xNorm * canvasW).roundToInt(),
                                        (ann.yNorm * canvasH).roundToInt()
                                    )
                                }
                                .pointerInput(ann.id, canvasW, canvasH) {
                                    detectDragGestures(
                                        onDragStart = { selectedAnnotationId = ann.id },
                                        onDrag = { change, dragAmount ->
                                            change.consume()
                                            val list = annotationsByPage[currentPage] ?: return@detectDragGestures
                                            val idx = list.indexOfFirst { it.id == ann.id }
                                            if (idx >= 0) {
                                                val item = list[idx]
                                                val nx = (item.xNorm + dragAmount.x / canvasW).coerceIn(0f, 0.85f)
                                                val ny = (item.yNorm + dragAmount.y / canvasH).coerceIn(0f, 0.90f)
                                                list[idx] = when (item) {
                                                    is PdfEditAnnotation.TextOverlay -> item.copy(xNorm = nx, yNorm = ny)
                                                    is PdfEditAnnotation.LinkOverlay -> item.copy(xNorm = nx, yNorm = ny)
                                                    is PdfEditAnnotation.ImageOverlay -> item.copy(xNorm = nx, yNorm = ny)
                                                    is PdfEditAnnotation.MarkupBar -> item.copy(xNorm = nx, yNorm = ny)
                                                }
                                            }
                                        }
                                    )
                                }
                                .clickable { selectedAnnotationId = ann.id }
                                .then(
                                    if (isSelected) {
                                        Modifier.border(
                                            1.5.dp,
                                            MaterialTheme.colorScheme.primary,
                                            RoundedCornerShape(6.dp)
                                        )
                                    } else {
                                        Modifier
                                    }
                                )
                                .padding(4.dp)
                        ) {
                            when (ann) {
                                is PdfEditAnnotation.TextOverlay -> {
                                    Text(
                                        text = ann.text,
                                        color = Color(ann.colorArgb),
                                        fontSize = (ann.fontSizeSp * 0.85f).sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }

                                is PdfEditAnnotation.LinkOverlay -> {
                                    Text(
                                        text = ann.label,
                                        color = Color(0xFF2563EB),
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        textDecoration = TextDecoration.Underline
                                    )
                                }

                                is PdfEditAnnotation.ImageOverlay -> {
                                    val stampBmp = remember(ann.imagePath) {
                                        BitmapFactory.decodeFile(ann.imagePath)
                                    }
                                    if (stampBmp != null) {
                                        Image(
                                            bitmap = stampBmp.asImageBitmap(),
                                            contentDescription = "Inserted image",
                                            modifier = Modifier.size(88.dp, 64.dp),
                                            contentScale = ContentScale.Fit
                                        )
                                    }
                                }

                                is PdfEditAnnotation.MarkupBar -> {
                                    when (ann.kind) {
                                        MarkupKind.HIGHLIGHT -> Box(
                                            modifier = Modifier
                                                .size(110.dp, 16.dp)
                                                .background(Color(0xFFFACC15).copy(alpha = 0.45f))
                                        )
                                        MarkupKind.UNDERLINE -> Box(
                                            modifier = Modifier
                                                .padding(top = 10.dp)
                                                .size(110.dp, 3.dp)
                                                .background(Color(0xFF2563EB))
                                        )
                                        MarkupKind.STRIKEOUT -> Box(
                                            modifier = Modifier
                                                .padding(top = 6.dp)
                                                .size(110.dp, 3.dp)
                                                .background(Color(0xFFDC2626))
                                        )
                                    }
                                }
                            }
                            if (isSelected) {
                                Surface(
                                    onClick = {
                                        annotationsByPage[currentPage]?.removeAll { it.id == ann.id }
                                        selectedAnnotationId = null
                                    },
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.error,
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .size(18.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "Remove annotation",
                                        tint = Color.White,
                                        modifier = Modifier.padding(2.dp)
                                    )
                                }
                            }
                        }
                    }

                    if (isLoadingPage) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color.Black.copy(alpha = 0.12f)),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator()
                        }
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = { if (currentPage > 0) currentPage-- },
                    enabled = currentPage > 0,
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, contentDescription = "Previous page")
                }
                Text(
                    text = "${currentPage + 1} / $totalPages",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
                IconButton(
                    onClick = { if (currentPage < totalPages - 1) currentPage++ },
                    enabled = currentPage < totalPages - 1,
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = "Next page")
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    EditorToolChip("Text", Icons.Rounded.TextFields, Modifier.weight(1f), "edit_tool_text") {
                        showTextDialog = true
                    }
                    EditorToolChip("Image", Icons.Rounded.Image, Modifier.weight(1f), "edit_tool_image") {
                        imagePickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    }
                    EditorToolChip("Link", Icons.Rounded.Link, Modifier.weight(1f), "edit_tool_link") {
                        showLinkDialog = true
                    }
                    EditorToolChip("Annotate", Icons.Rounded.Brush, Modifier.weight(1f), "edit_tool_annotate") {
                        activeFile?.let(onOpenDraw)
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    EditorToolChip("Highlight", Icons.Rounded.Highlight, Modifier.weight(1f), "edit_tool_highlight") {
                        val list = annotationsByPage.getOrPut(currentPage) { mutableStateListOf() }
                        val item = PdfEditAnnotation.MarkupBar(
                            id = "hl_${System.nanoTime()}",
                            pageIndex = currentPage,
                            xNorm = 0.2f,
                            yNorm = 0.35f,
                            kind = MarkupKind.HIGHLIGHT
                        )
                        list.add(item)
                        selectedAnnotationId = item.id
                    }
                    EditorToolChip("Underline", Icons.Rounded.FormatUnderlined, Modifier.weight(1f), "edit_tool_underline") {
                        val list = annotationsByPage.getOrPut(currentPage) { mutableStateListOf() }
                        val item = PdfEditAnnotation.MarkupBar(
                            id = "ul_${System.nanoTime()}",
                            pageIndex = currentPage,
                            xNorm = 0.2f,
                            yNorm = 0.45f,
                            kind = MarkupKind.UNDERLINE
                        )
                        list.add(item)
                        selectedAnnotationId = item.id
                    }
                    EditorToolChip("Strikeout", Icons.Rounded.StrikethroughS, Modifier.weight(1f), "edit_tool_strikeout") {
                        val list = annotationsByPage.getOrPut(currentPage) { mutableStateListOf() }
                        val item = PdfEditAnnotation.MarkupBar(
                            id = "so_${System.nanoTime()}",
                            pageIndex = currentPage,
                            xNorm = 0.2f,
                            yNorm = 0.55f,
                            kind = MarkupKind.STRIKEOUT
                        )
                        list.add(item)
                        selectedAnnotationId = item.id
                    }
                    EditorToolChip("More", Icons.Rounded.MoreHoriz, Modifier.weight(1f), "edit_tool_more") {
                        showMoreSheet = true
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            Button(
                onClick = {
                    val file = activeFile ?: return@Button
                    val hasEdits = annotationsByPage.values.any { it.isNotEmpty() }
                    if (!hasEdits) {
                        errorMessage = "Add text, image, link, or markup before saving."
                        return@Button
                    }
                    isSaving = true
                    scope.launch {
                        pdfEngine.saveEditedPdf(
                            sourceFile = File(file.path),
                            annotationsByPage = annotationsByPage.mapValues { it.value.toList() },
                            inkByPage = emptyMap(),
                            password = sessionPassword
                        )
                            .onSuccess { updated ->
                                isSaving = false
                                annotationsByPage.clear()
                                selectedAnnotationId = null
                                activeFile = updated
                                reloadNonce++
                                onSaved(updated)
                            }
                            .onFailure { err ->
                                isSaving = false
                                errorMessage = err.message ?: "Failed to save PDF"
                            }
                    }
                },
                enabled = !isSaving,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp)
                    .height(52.dp)
                    .testTag("edit_pdf_save_button")
            ) {
                if (isSaving) {
                    CircularProgressIndicator(
                        color = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Saving...")
                } else {
                    Icon(Icons.Rounded.Save, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Save PDF")
                }
            }
        }
    }

    if (showPasswordDialog && activeFile != null) {
        PasswordPromptDialog(
            fileName = activeFile!!.name,
            errorMessage = passwordError,
            onConfirm = { entered ->
                sessionPassword = entered
                showPasswordDialog = false
                reloadNonce++
            },
            onDismiss = {
                showPasswordDialog = false
                onBack()
            }
        )
    }

    if (showTextDialog) {
        var textInput by remember { mutableStateOf("") }
        var selectedColor by remember { mutableStateOf(Color(0xFF0F172A)) }
        AlertDialog(
            onDismissRequest = { showTextDialog = false },
            title = { Text("Add Text to Page") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = textInput,
                        onValueChange = { textInput = it },
                        label = { Text("Text content") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        listOf(
                            Color(0xFF0F172A),
                            Color(0xFF2563EB),
                            Color(0xFFE11D48),
                            Color(0xFF16A34A)
                        ).forEach { col ->
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(col)
                                    .border(
                                        width = if (selectedColor == col) 2.5.dp else 1.dp,
                                        color = if (selectedColor == col) MaterialTheme.colorScheme.primary else Color.Gray,
                                        shape = CircleShape
                                    )
                                    .clickable { selectedColor = col }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val list = annotationsByPage.getOrPut(currentPage) { mutableStateListOf() }
                        val item = PdfEditAnnotation.TextOverlay(
                            id = "txt_${System.nanoTime()}",
                            pageIndex = currentPage,
                            xNorm = 0.16f,
                            yNorm = 0.25f,
                            text = textInput.trim(),
                            fontSizeSp = 16f,
                            colorArgb = selectedColor.toArgb()
                        )
                        list.add(item)
                        selectedAnnotationId = item.id
                        showTextDialog = false
                    },
                    enabled = textInput.isNotBlank()
                ) {
                    Text("Place")
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { showTextDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showLinkDialog) {
        var label by remember { mutableStateOf("") }
        var url by remember { mutableStateOf("https://") }
        AlertDialog(
            onDismissRequest = { showLinkDialog = false },
            title = { Text("Add Link") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = label,
                        onValueChange = { label = it },
                        label = { Text("Link label") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = url,
                        onValueChange = { url = it },
                        label = { Text("URL (https://...)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val cleanUrl = if (url.startsWith("http://") || url.startsWith("https://")) {
                            url.trim()
                        } else {
                            "https://${url.trim()}"
                        }
                        val list = annotationsByPage.getOrPut(currentPage) { mutableStateListOf() }
                        val item = PdfEditAnnotation.LinkOverlay(
                            id = "lnk_${System.nanoTime()}",
                            pageIndex = currentPage,
                            xNorm = 0.16f,
                            yNorm = 0.35f,
                            label = label.trim().ifEmpty { cleanUrl },
                            url = cleanUrl
                        )
                        list.add(item)
                        selectedAnnotationId = item.id
                        showLinkDialog = false
                    },
                    enabled = url.trim().length > 8
                ) {
                    Text("Add Link")
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { showLinkDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showMoreSheet && activeFile != null) {
        ModalBottomSheet(onDismissRequest = { showMoreSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Page & Document Actions", style = MaterialTheme.typography.titleLarge)
                MoreActionRow("Undo Last Edit on Page", Icons.Rounded.Close) {
                    annotationsByPage[currentPage]?.let { list ->
                        if (list.isNotEmpty()) list.removeAt(list.lastIndex)
                    }
                    showMoreSheet = false
                }
                MoreActionRow("Rotate Page 90°", Icons.Rounded.RotateRight) {
                    showMoreSheet = false
                    scope.launch {
                        pdfEngine.rotatePage(File(activeFile!!.path), currentPage, 90, sessionPassword)
                            .onSuccess { reloadNonce++ }
                            .onFailure { errorMessage = it.message }
                    }
                }
                MoreActionRow("Delete Current Page", Icons.Rounded.Delete) {
                    showMoreSheet = false
                    scope.launch {
                        pdfEngine.deletePage(File(activeFile!!.path), currentPage, sessionPassword)
                            .onSuccess { updated ->
                                activeFile = updated
                                if (currentPage > 0) currentPage--
                                reloadNonce++
                            }
                            .onFailure { errorMessage = it.message }
                    }
                }
                MoreActionRow("Extract Text from PDF", Icons.Rounded.TextFields) {
                    showMoreSheet = false
                    scope.launch {
                        pdfEngine.extractTextFromPdf(File(activeFile!!.path), sessionPassword)
                            .onSuccess { extracted ->
                                showExtractedTextDialog = extracted.ifBlank {
                                    "No selectable text found. Use OCR Scan for scanned pages."
                                }
                            }
                            .onFailure { errorMessage = it.message }
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }

    if (showFilePickerSheet) {
        ModalBottomSheet(onDismissRequest = { showFilePickerSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Select PDF to Edit", style = MaterialTheme.typography.titleLarge)
                pdfCandidates.forEach { file ->
                    Surface(
                        onClick = {
                            activeFile = file
                            currentPage = 0
                            sessionPassword = null
                            annotationsByPage.clear()
                            showFilePickerSheet = false
                            reloadNonce++
                        },
                        shape = RoundedCornerShape(12.dp),
                        color = if (activeFile?.path == file.path) MaterialTheme.colorScheme.primaryContainer
                        else MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(file.name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                            Text("${file.pageCount} pg", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }

    showExtractedTextDialog?.let { text ->
        AlertDialog(
            onDismissRequest = { showExtractedTextDialog = null },
            title = { Text("Extracted PDF Text") },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    Text(text, style = MaterialTheme.typography.bodyMedium)
                }
            },
            confirmButton = {
                TextButton(onClick = { showExtractedTextDialog = null }) { Text("Close") }
            }
        )
    }
}

@Composable
private fun EditorToolChip(
    label: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    testTag: String,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        modifier = modifier
            .height(62.dp)
            .testTag(testTag),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun MoreActionRow(
    title: String,
    icon: ImageVector,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(PaddingValues(horizontal = 14.dp, vertical = 12.dp)),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(12.dp))
            Text(title, style = MaterialTheme.typography.bodyLarge)
        }
    }
}
