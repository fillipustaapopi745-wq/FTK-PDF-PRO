package com.example.ui.screens

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.AutoFixNormal
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Draw
import androidx.compose.material.icons.rounded.Highlight
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.InkStroke
import com.example.data.model.NormalizedPoint
import com.example.data.model.WorkspaceFile
import com.example.data.pdf.PdfEngine
import com.example.data.pdf.PdfInvalidPasswordException
import com.example.data.pdf.PdfPasswordRequiredException
import com.example.ui.components.ErrorBanner
import com.example.ui.components.PasswordPromptDialog
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.hypot

private enum class DrawToolMode {
    PEN,
    HIGHLIGHTER,
    ERASER
}

@Composable
fun DrawAnnotateScreen(
    initialFile: WorkspaceFile?,
    pdfEngine: PdfEngine,
    onBack: () -> Unit,
    onSaved: (WorkspaceFile) -> Unit,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    var activeFile by remember(initialFile) { mutableStateOf(initialFile) }
    var currentPage by remember { mutableIntStateOf(0) }
    var totalPages by remember { mutableIntStateOf(activeFile?.pageCount?.coerceAtLeast(1) ?: 1) }
    var pageBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var isLoadingPage by remember { mutableStateOf(false) }
    var isSaving by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var sessionPassword by remember { mutableStateOf<String?>(null) }
    var showPasswordDialog by remember { mutableStateOf(false) }
    var passwordError by remember { mutableStateOf<String?>(null) }
    var reloadNonce by remember { mutableIntStateOf(0) }

    val strokesByPage = remember { mutableStateMapOf<Int, MutableList<InkStroke>>() }
    val redoByPage = remember { mutableStateMapOf<Int, MutableList<InkStroke>>() }

    var activeTool by remember { mutableStateOf(DrawToolMode.PEN) }
    var selectedColor by remember { mutableStateOf(Color(0xFFEF4444)) }
    val activeDraftPoints = remember { mutableStateListOf<NormalizedPoint>() }

    val paletteColors = remember {
        listOf(
            Color(0xFFEF4444),
            Color(0xFFFACC15),
            Color(0xFF2563EB),
            Color(0xFF10B981),
            Color(0xFF0F172A),
            Color(0xFFFFFFFF)
        )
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
                            else -> errorMessage = err.message ?: "Unable to render PDF"
                        }
                    }
            }
            .onFailure { err ->
                isLoadingPage = false
                if (err is PdfPasswordRequiredException) showPasswordDialog = true
                else errorMessage = err.message ?: "Unable to load PDF"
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
                    .testTag("draw_back")
            ) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Draw & Annotate",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = activeFile?.name ?: "New Annotated Sheet",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        if (!errorMessage.isNullOrBlank()) {
            ErrorBanner(
                message = errorMessage!!,
                onDismiss = { errorMessage = null },
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
            )
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp),
            contentAlignment = Alignment.Center
        ) {
            val bmp = pageBitmap
            val aspect = if (bmp != null && bmp.height > 0) {
                bmp.width.toFloat() / bmp.height.toFloat()
            } else {
                0.707f
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(aspect.coerceIn(0.55f, 1.5f))
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color.White)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp))
            ) {
                if (bmp != null) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = "PDF Page ${currentPage + 1}",
                        contentScale = ContentScale.FillBounds,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val step = 28.dp.toPx()
                        var x = step
                        while (x < size.width) {
                            drawLine(Color(0xFFE2E8F0), Offset(x, 0f), Offset(x, size.height), 1f)
                            x += step
                        }
                        var y = step
                        while (y < size.height) {
                            drawLine(Color(0xFFE2E8F0), Offset(0f, y), Offset(size.width, y), 1f)
                            y += step
                        }
                    }
                }

                val committed = strokesByPage[currentPage].orEmpty()

                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("draw_canvas")
                        .pointerInput(currentPage, activeTool, selectedColor) {
                            detectDragGestures(
                                onDragStart = { offset ->
                                    val nx = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                                    val ny = (offset.y / size.height.toFloat()).coerceIn(0f, 1f)
                                    if (activeTool == DrawToolMode.ERASER) {
                                        eraseAt(strokesByPage, currentPage, nx, ny)
                                    } else {
                                        activeDraftPoints.clear()
                                        activeDraftPoints.add(NormalizedPoint(nx, ny))
                                    }
                                },
                                onDrag = { change, _ ->
                                    change.consume()
                                    val nx = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                                    val ny = (change.position.y / size.height.toFloat()).coerceIn(0f, 1f)
                                    if (activeTool == DrawToolMode.ERASER) {
                                        eraseAt(strokesByPage, currentPage, nx, ny)
                                    } else {
                                        activeDraftPoints.add(NormalizedPoint(nx, ny))
                                    }
                                },
                                onDragEnd = {
                                    if (activeTool != DrawToolMode.ERASER && activeDraftPoints.size >= 2) {
                                        val isHighlighter = activeTool == DrawToolMode.HIGHLIGHTER
                                        val stroke = InkStroke(
                                            id = "stk_${System.nanoTime()}",
                                            points = activeDraftPoints.toList(),
                                            colorArgb = selectedColor.toArgb(),
                                            strokeWidthRatio = if (isHighlighter) 0.022f else 0.0065f,
                                            isHighlighter = isHighlighter
                                        )
                                        strokesByPage.getOrPut(currentPage) { mutableStateListOf() }.add(stroke)
                                        redoByPage[currentPage]?.clear()
                                    }
                                    activeDraftPoints.clear()
                                },
                                onDragCancel = {
                                    activeDraftPoints.clear()
                                }
                            )
                        }
                ) {
                    committed.forEach { stroke ->
                        drawInkStroke(stroke)
                    }
                    if (activeDraftPoints.size >= 2) {
                        val isHighlighter = activeTool == DrawToolMode.HIGHLIGHTER
                        drawInkStroke(
                            InkStroke(
                                id = "draft",
                                points = activeDraftPoints,
                                colorArgb = selectedColor.toArgb(),
                                strokeWidthRatio = if (isHighlighter) 0.022f else 0.0065f,
                                isHighlighter = isHighlighter
                            )
                        )
                    }
                }

                if (isLoadingPage) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.1f)),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator()
                    }
                }
            }
        }

        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
            shape = RoundedCornerShape(18.dp),
            color = Color(0xFF1E293B)
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    paletteColors.forEach { col ->
                        val isSelected = selectedColor == col && activeTool != DrawToolMode.ERASER
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(col)
                                .border(
                                    width = if (isSelected) 3.dp else 1.dp,
                                    color = if (isSelected) Color(0xFF6366F1) else Color(0xFF64748B),
                                    shape = CircleShape
                                )
                                .clickable {
                                    selectedColor = col
                                    if (activeTool == DrawToolMode.ERASER) {
                                        activeTool = DrawToolMode.PEN
                                    }
                                }
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    DrawToolbarIcon(
                        icon = Icons.Rounded.Draw,
                        label = "Pen",
                        selected = activeTool == DrawToolMode.PEN,
                        onClick = { activeTool = DrawToolMode.PEN }
                    )
                    DrawToolbarIcon(
                        icon = Icons.Rounded.Highlight,
                        label = "Highlight",
                        selected = activeTool == DrawToolMode.HIGHLIGHTER,
                        onClick = { activeTool = DrawToolMode.HIGHLIGHTER }
                    )
                    DrawToolbarIcon(
                        icon = Icons.Rounded.AutoFixNormal,
                        label = "Eraser",
                        selected = activeTool == DrawToolMode.ERASER,
                        onClick = { activeTool = DrawToolMode.ERASER }
                    )
                    DrawToolbarIcon(
                        icon = Icons.AutoMirrored.Rounded.Undo,
                        label = "Undo",
                        selected = false,
                        onClick = {
                            val list = strokesByPage[currentPage]
                            if (!list.isNullOrEmpty()) {
                                val removed = list.removeAt(list.lastIndex)
                                redoByPage.getOrPut(currentPage) { mutableStateListOf() }.add(removed)
                            }
                        }
                    )
                    DrawToolbarIcon(
                        icon = Icons.AutoMirrored.Rounded.Redo,
                        label = "Redo",
                        selected = false,
                        onClick = {
                            val redoList = redoByPage[currentPage]
                            if (!redoList.isNullOrEmpty()) {
                                val restored = redoList.removeAt(redoList.lastIndex)
                                strokesByPage.getOrPut(currentPage) { mutableStateListOf() }.add(restored)
                            }
                        }
                    )
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OutlinedButton(
                onClick = {
                    strokesByPage[currentPage]?.clear()
                    redoByPage[currentPage]?.clear()
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("draw_clear_button")
            ) {
                Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Clear")
            }

            Button(
                onClick = {
                    val hasInk = strokesByPage.values.any { it.isNotEmpty() }
                    if (!hasInk) {
                        errorMessage = "Draw on the page before saving."
                        return@Button
                    }
                    isSaving = true
                    scope.launch {
                        val file = activeFile
                        if (file != null) {
                            pdfEngine.saveEditedPdf(
                                sourceFile = File(file.path),
                                annotationsByPage = emptyMap(),
                                inkByPage = strokesByPage.mapValues { it.value.toList() },
                                password = sessionPassword
                            )
                                .onSuccess { updated ->
                                    isSaving = false
                                    strokesByPage.clear()
                                    redoByPage.clear()
                                    activeFile = updated
                                    reloadNonce++
                                    onSaved(updated)
                                }
                                .onFailure { err ->
                                    isSaving = false
                                    errorMessage = err.message ?: "Failed to save drawing"
                                }
                        } else {
                            pdfEngine.createTemplatePdf(
                                com.example.data.model.DocumentTemplate.BLANK_GRID,
                                "Sketch_${System.currentTimeMillis() % 10000}.pdf"
                            ).onSuccess { created ->
                                pdfEngine.saveEditedPdf(
                                    sourceFile = File(created.path),
                                    annotationsByPage = emptyMap(),
                                    inkByPage = strokesByPage.mapValues { it.value.toList() },
                                    password = null
                                ).onSuccess { saved ->
                                    isSaving = false
                                    strokesByPage.clear()
                                    activeFile = saved
                                    reloadNonce++
                                    onSaved(saved)
                                }.onFailure { err ->
                                    isSaving = false
                                    errorMessage = err.message ?: "Failed to save drawing"
                                }
                            }.onFailure { err ->
                                isSaving = false
                                errorMessage = err.message ?: "Failed to create drawing sheet"
                            }
                        }
                    }
                },
                enabled = !isSaving,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("draw_save_button")
            ) {
                if (isSaving) {
                    CircularProgressIndicator(
                        color = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp
                    )
                } else {
                    Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Save")
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp),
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
                style = MaterialTheme.typography.labelLarge
            )
            IconButton(
                onClick = { if (currentPage < totalPages - 1) currentPage++ },
                enabled = currentPage < totalPages - 1,
                modifier = Modifier.minimumInteractiveComponentSize()
            ) {
                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = "Next page")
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
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawInkStroke(stroke: InkStroke) {
    if (stroke.points.size < 2) return
    val path = Path()
    val first = stroke.points.first()
    path.moveTo(first.x * size.width, first.y * size.height)
    for (i in 1 until stroke.points.size) {
        val pt = stroke.points[i]
        path.lineTo(pt.x * size.width, pt.y * size.height)
    }
    val baseColor = Color(stroke.colorArgb)
    drawPath(
        path = path,
        color = if (stroke.isHighlighter) baseColor.copy(alpha = 0.38f) else baseColor,
        style = Stroke(
            width = (stroke.strokeWidthRatio * size.width).coerceAtLeast(3f),
            cap = StrokeCap.Round,
            join = StrokeJoin.Round
        )
    )
}

private fun eraseAt(
    strokesByPage: MutableMap<Int, MutableList<InkStroke>>,
    pageIndex: Int,
    nx: Float,
    ny: Float
) {
    val list = strokesByPage[pageIndex] ?: return
    list.removeAll { stroke ->
        stroke.points.any { pt ->
            hypot(pt.x - nx, pt.y - ny) < 0.045f
        }
    }
}

@Composable
private fun DrawToolbarIcon(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        color = if (selected) Color(0xFF4F46E5) else Color.Transparent,
        modifier = Modifier.minimumInteractiveComponentSize()
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = Color.White,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}
