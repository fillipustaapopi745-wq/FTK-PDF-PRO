package com.example.data.pdf

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.Environment
import android.os.ParcelFileDescriptor
import android.os.StatFs
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import com.example.data.model.ConvertFormat
import com.example.data.model.DocumentTemplate
import com.example.data.model.FileCategory
import com.example.data.model.InkStroke
import com.example.data.model.MarkupKind
import com.example.data.model.PageOrientation
import com.example.data.model.PageSizeOption
import com.example.data.model.PdfEditAnnotation
import com.example.data.model.StorageStats
import com.example.data.model.WorkspaceFile
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.multipdf.PDFMergerUtility
import com.tom_roush.pdfbox.multipdf.Splitter
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.encryption.AccessPermission
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.pdmodel.encryption.StandardProtectionPolicy
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.pdmodel.graphics.image.JPEGFactory
import com.tom_roush.pdfbox.pdmodel.graphics.image.LosslessFactory
import com.tom_roush.pdfbox.pdmodel.graphics.state.PDExtendedGraphicsState
import com.tom_roush.pdfbox.pdmodel.interactive.action.PDActionURI
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAnnotationLink
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDBorderStyleDictionary
import com.tom_roush.pdfbox.text.PDFTextStripper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

class PdfPasswordRequiredException(message: String = "Password required to open protected PDF") :
    Exception(message)

class PdfInvalidPasswordException(message: String = "Incorrect password") : Exception(message)

class PdfEngine(private val context: Context) {

    private val docsDir: File
        get() = File(context.filesDir, "documents").apply {
            if (!exists()) mkdirs()
        }

    private val tempDir: File
        get() = File(context.cacheDir, "pdf_temp").apply {
            if (!exists()) mkdirs()
        }

    suspend fun ensureWorkspaceInitialized() = withContext(Dispatchers.IO) {
        val prefs = context.getSharedPreferences("ftk_workspace_init", Context.MODE_PRIVATE)
        val initialized = prefs.getBoolean("starter_seeded_v1", false)
        if (!initialized && (docsDir.listFiles()?.isEmpty() != false)) {
            runCatching {
                createTemplatePdf(DocumentTemplate.BUSINESS_REPORT, "Project_Report.pdf").getOrThrow()
                createTemplatePdf(DocumentTemplate.STUDY_NOTES, "Study_Notes.pdf").getOrThrow()
                prefs.edit().putBoolean("starter_seeded_v1", true).apply()
            }
        }
    }

    suspend fun listWorkspaceFiles(): Result<Pair<List<WorkspaceFile>, StorageStats>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val files = docsDir.listFiles()
                    ?.filter { it.isFile && !it.name.startsWith(".") }
                    ?.sortedByDescending { it.lastModified() }
                    ?: emptyList()

                var workspaceBytes = 0L
                var pdfCount = 0
                var imageCount = 0
                var otherCount = 0

                val items = files.map { file ->
                    val size = file.length()
                    workspaceBytes += size
                    val ext = file.extension.lowercase()
                    val category = when (ext) {
                        "pdf" -> {
                            pdfCount++
                            FileCategory.PDF
                        }
                        "png", "jpg", "jpeg", "webp" -> {
                            imageCount++
                            FileCategory.IMAGE
                        }
                        else -> {
                            otherCount++
                            FileCategory.OTHER
                        }
                    }
                    var pageCount = 0
                    var encrypted = false
                    if (category == FileCategory.PDF) {
                        val inspect = inspectPdfMetadata(file)
                        pageCount = inspect.first
                        encrypted = inspect.second
                    }
                    WorkspaceFile(
                        name = file.name,
                        path = file.absolutePath,
                        sizeBytes = size,
                        lastModifiedMs = file.lastModified(),
                        category = category,
                        pageCount = pageCount,
                        isEncrypted = encrypted
                    )
                }

                val statFs = runCatching {
                    StatFs(Environment.getDataDirectory().absolutePath)
                }.getOrNull()
                val totalBytes = statFs?.totalBytes ?: 10L * 1024L * 1024L * 1024L
                val freeBytes = statFs?.availableBytes ?: (totalBytes - workspaceBytes)
                val deviceUsedBytes = (totalBytes - freeBytes).coerceAtLeast(workspaceBytes)

                items to StorageStats(
                    workspaceUsedBytes = workspaceBytes,
                    deviceUsedBytes = deviceUsedBytes,
                    deviceTotalBytes = totalBytes,
                    fileCount = items.size,
                    pdfCount = pdfCount,
                    imageCount = imageCount,
                    otherCount = otherCount
                )
            }
        }

    private fun inspectPdfMetadata(file: File): Pair<Int, Boolean> {
        if (file.length() == 0L) return 0 to false
        return try {
            ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    renderer.pageCount to false
                }
            }
        } catch (_: SecurityException) {
            0 to true
        } catch (_: Throwable) {
            try {
                PDDocument.load(file, MemoryUsageSetting.setupTempFileOnly()).use { doc ->
                    doc.numberOfPages to doc.isEncrypted
                }
            } catch (_: InvalidPasswordException) {
                0 to true
            } catch (_: Throwable) {
                0 to false
            }
        }
    }

    suspend fun getPdfPageCount(file: File, password: String? = null): Result<Int> =
        withContext(Dispatchers.IO) {
            runCatching {
                if (!file.exists() || file.length() == 0L) {
                    throw IOException("File does not exist or is empty")
                }
                if (password.isNullOrEmpty()) {
                    try {
                        ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                            PdfRenderer(pfd).use { renderer ->
                                return@runCatching renderer.pageCount
                            }
                        }
                    } catch (_: SecurityException) {
                        throw PdfPasswordRequiredException()
                    }
                }
                loadPdDocument(file, password).use { doc ->
                    doc.numberOfPages
                }
            }
        }

    suspend fun renderPdfPage(
        file: File,
        pageIndex: Int,
        targetWidthPx: Int = 1200,
        password: String? = null
    ): Result<Bitmap> = withContext(Dispatchers.IO) {
        var decryptedTemp: File? = null
        try {
            if (!file.exists() || file.length() == 0L) {
                return@withContext Result.failure(IOException("PDF file is missing or empty"))
            }
            val sourceToRender = if (!password.isNullOrEmpty()) {
                val temp = File(tempDir, "dec_${System.nanoTime()}.pdf")
                loadPdDocument(file, password).use { doc ->
                    doc.isAllSecurityToBeRemoved = true
                    doc.save(temp)
                }
                decryptedTemp = temp
                temp
            } else {
                file
            }

            ParcelFileDescriptor.open(sourceToRender, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    if (renderer.pageCount <= 0) {
                        return@withContext Result.failure(IOException("PDF contains no pages"))
                    }
                    val safeIndex = pageIndex.coerceIn(0, renderer.pageCount - 1)
                    renderer.openPage(safeIndex).use { page ->
                        val width = targetWidthPx.coerceIn(480, 2000)
                        val aspect = page.height.toFloat() / max(1, page.width).toFloat()
                        val height = (width * aspect).roundToInt().coerceIn(480, 2800)
                        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                        bitmap.eraseColor(android.graphics.Color.WHITE)
                        page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        Result.success(bitmap)
                    }
                }
            }
        } catch (_: SecurityException) {
            Result.failure(PdfPasswordRequiredException())
        } catch (e: InvalidPasswordException) {
            Result.failure(PdfInvalidPasswordException(e.message ?: "Incorrect password"))
        } catch (e: Throwable) {
            Result.failure(IOException("Unable to render PDF page: ${e.message ?: "Unknown error"}", e))
        } finally {
            decryptedTemp?.delete()
        }
    }

    suspend fun importFromUri(uri: Uri): Result<WorkspaceFile> = withContext(Dispatchers.IO) {
        runCatching {
            val rawName = resolveDisplayName(uri) ?: "Imported_${System.currentTimeMillis()}.pdf"
            val sanitized = sanitizeFileName(rawName)
            val target = uniqueTargetFile(sanitized)

            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(target).use { output ->
                    val buffer = ByteArray(16 * 1024)
                    var total = 0L
                    while (true) {
                        val read = input.read(buffer)
                        if (read == -1) break
                        total += read
                        if (total > 120L * 1024L * 1024L) {
                            throw IOException("File exceeds 120 MB safety limit")
                        }
                        output.write(buffer, 0, read)
                    }
                }
            } ?: throw IOException("Unable to read selected file")

            if (target.length() == 0L) {
                target.delete()
                throw IOException("Selected file is empty")
            }

            if (target.extension.equals("pdf", ignoreCase = true)) {
                val (pages, encrypted) = inspectPdfMetadata(target)
                if (pages == 0 && !encrypted) {
                    val isValidPdf = runCatching {
                        PDDocument.load(target, MemoryUsageSetting.setupTempFileOnly()).use { it.numberOfPages > 0 }
                    }.getOrDefault(false)
                    if (!isValidPdf) {
                        target.delete()
                        throw IOException("The selected file is not a valid or supported PDF")
                    }
                }
            }

            val ext = target.extension.lowercase()
            val cat = when (ext) {
                "pdf" -> FileCategory.PDF
                "png", "jpg", "jpeg", "webp" -> FileCategory.IMAGE
                else -> FileCategory.OTHER
            }
            val meta = if (cat == FileCategory.PDF) inspectPdfMetadata(target) else 0 to false
            WorkspaceFile(
                name = target.name,
                path = target.absolutePath,
                sizeBytes = target.length(),
                lastModifiedMs = target.lastModified(),
                category = cat,
                pageCount = meta.first,
                isEncrypted = meta.second
            )
        }
    }

    suspend fun saveEditedPdf(
        sourceFile: File,
        annotationsByPage: Map<Int, List<PdfEditAnnotation>>,
        inkByPage: Map<Int, List<InkStroke>>,
        outputName: String? = null,
        password: String? = null
    ): Result<WorkspaceFile> = withContext(Dispatchers.IO) {
        runCatching {
            if (!sourceFile.exists()) throw IOException("Source PDF not found")
            val targetName = outputName?.takeIf { it.isNotBlank() }?.let { ensurePdfExt(sanitizeFileName(it)) }
            val destFile = if (targetName != null && targetName != sourceFile.name) {
                uniqueTargetFile(targetName)
            } else {
                sourceFile
            }
            val tempOut = File(tempDir, "edit_${System.nanoTime()}.pdf")

            loadPdDocument(sourceFile, password).use { doc ->
                if (!password.isNullOrEmpty()) {
                    doc.isAllSecurityToBeRemoved = true
                }
                val totalPages = doc.numberOfPages
                for (pageIndex in 0 until totalPages) {
                    val annotations = annotationsByPage[pageIndex].orEmpty()
                    val strokes = inkByPage[pageIndex].orEmpty()
                    if (annotations.isEmpty() && strokes.isEmpty()) continue

                    val page = doc.getPage(pageIndex)
                    val mediaBox = page.cropBox ?: page.mediaBox
                    val pageWidth = mediaBox.width
                    val pageHeight = mediaBox.height
                    val originX = mediaBox.lowerLeftX
                    val originY = mediaBox.lowerLeftY

                    PDPageContentStream(
                        doc,
                        page,
                        PDPageContentStream.AppendMode.APPEND,
                        true,
                        true
                    ).use { cs ->
                        annotations.forEach { ann ->
                            when (ann) {
                                is PdfEditAnnotation.TextOverlay -> {
                                    val px = originX + ann.xNorm.coerceIn(0.02f, 0.94f) * pageWidth
                                    val py = originY + (1f - ann.yNorm.coerceIn(0.03f, 0.96f)) * pageHeight
                                    val r = android.graphics.Color.red(ann.colorArgb)
                                    val g = android.graphics.Color.green(ann.colorArgb)
                                    val b = android.graphics.Color.blue(ann.colorArgb)
                                    cs.beginText()
                                    cs.setFont(PDType1Font.HELVETICA_BOLD, ann.fontSizeSp.coerceIn(8f, 48f))
                                    cs.setNonStrokingColor(r, g, b)
                                    cs.newLineAtOffset(px, py)
                                    val lines = ann.text.split("\n")
                                    lines.forEachIndexed { idx, line ->
                                        if (idx > 0) {
                                            cs.newLineAtOffset(0f, -(ann.fontSizeSp * 1.25f))
                                        }
                                        cs.showText(sanitizeWinAnsi(line))
                                    }
                                    cs.endText()
                                }

                                is PdfEditAnnotation.LinkOverlay -> {
                                    val px = originX + ann.xNorm.coerceIn(0.02f, 0.85f) * pageWidth
                                    val py = originY + (1f - ann.yNorm.coerceIn(0.03f, 0.95f)) * pageHeight
                                    cs.beginText()
                                    cs.setFont(PDType1Font.HELVETICA_BOLD, 12f)
                                    cs.setNonStrokingColor(37, 99, 235)
                                    cs.newLineAtOffset(px, py)
                                    cs.showText(sanitizeWinAnsi(ann.label))
                                    cs.endText()

                                    val linkWidth = (ann.label.length * 7f).coerceIn(60f, pageWidth * 0.6f)
                                    cs.setStrokingColor(37, 99, 235)
                                    cs.setLineWidth(1f)
                                    cs.moveTo(px, py - 2f)
                                    cs.lineTo(px + linkWidth, py - 2f)
                                    cs.stroke()

                                    val link = PDAnnotationLink().apply {
                                        rectangle = PDRectangle(px, py - 4f, linkWidth, 18f)
                                        borderStyle = PDBorderStyleDictionary().apply { width = 0f }
                                        action = PDActionURI().apply { uri = ann.url }
                                    }
                                    page.annotations.add(link)
                                }

                                is PdfEditAnnotation.ImageOverlay -> {
                                    val imgFile = File(ann.imagePath)
                                    if (imgFile.exists()) {
                                        val bmp = decodeSampledBitmap(imgFile, 900)
                                        if (bmp != null) {
                                            val pdImage = LosslessFactory.createFromImage(doc, bmp)
                                            val w = ann.widthNorm.coerceIn(0.08f, 0.8f) * pageWidth
                                            val h = ann.heightNorm.coerceIn(0.08f, 0.8f) * pageHeight
                                            val px = originX + ann.xNorm.coerceIn(0f, 0.92f) * pageWidth
                                            val py = originY + (1f - ann.yNorm.coerceIn(0.05f, 0.98f)) * pageHeight - h
                                            cs.drawImage(pdImage, px, py.coerceAtLeast(originY), w, h)
                                            bmp.recycle()
                                        }
                                    }
                                }

                                is PdfEditAnnotation.MarkupBar -> {
                                    val px = originX + ann.xNorm.coerceIn(0.02f, 0.9f) * pageWidth
                                    val py = originY + (1f - ann.yNorm.coerceIn(0.02f, 0.96f)) * pageHeight
                                    val barW = ann.widthNorm.coerceIn(0.08f, 0.8f) * pageWidth
                                    when (ann.kind) {
                                        MarkupKind.HIGHLIGHT -> {
                                            cs.saveGraphicsState()
                                            val gs = PDExtendedGraphicsState().apply {
                                                nonStrokingAlphaConstant = 0.35f
                                            }
                                            cs.setGraphicsStateParameters(gs)
                                            cs.setNonStrokingColor(250, 204, 21)
                                            cs.addRect(px, py - 6f, barW, 18f)
                                            cs.fill()
                                            cs.restoreGraphicsState()
                                        }
                                        MarkupKind.UNDERLINE -> {
                                            cs.setStrokingColor(37, 99, 235)
                                            cs.setLineWidth(2f)
                                            cs.moveTo(px, py)
                                            cs.lineTo(px + barW, py)
                                            cs.stroke()
                                        }
                                        MarkupKind.STRIKEOUT -> {
                                            cs.setStrokingColor(220, 38, 38)
                                            cs.setLineWidth(2f)
                                            cs.moveTo(px, py + 4f)
                                            cs.lineTo(px + barW, py + 4f)
                                            cs.stroke()
                                        }
                                    }
                                }
                            }
                        }

                        strokes.forEach { stroke ->
                            if (stroke.points.size >= 2) {
                                cs.saveGraphicsState()
                                if (stroke.isHighlighter) {
                                    val gs = PDExtendedGraphicsState().apply {
                                        strokingAlphaConstant = 0.38f
                                    }
                                    cs.setGraphicsStateParameters(gs)
                                }
                                val r = android.graphics.Color.red(stroke.colorArgb)
                                val g = android.graphics.Color.green(stroke.colorArgb)
                                val b = android.graphics.Color.blue(stroke.colorArgb)
                                cs.setStrokingColor(r, g, b)
                                cs.setLineWidth((stroke.strokeWidthRatio * pageWidth).coerceIn(1f, 32f))
                                cs.setLineCapStyle(1)
                                cs.setLineJoinStyle(1)
                                val first = stroke.points.first()
                                cs.moveTo(
                                    originX + first.x * pageWidth,
                                    originY + (1f - first.y) * pageHeight
                                )
                                for (i in 1 until stroke.points.size) {
                                    val pt = stroke.points[i]
                                    cs.lineTo(
                                        originX + pt.x * pageWidth,
                                        originY + (1f - pt.y) * pageHeight
                                    )
                                }
                                cs.stroke()
                                cs.restoreGraphicsState()
                            }
                        }
                    }
                }
                doc.save(tempOut)
            }

            if (!tempOut.exists() || tempOut.length() == 0L) {
                throw IOException("Failed to write updated PDF")
            }
            if (destFile.exists()) destFile.delete()
            if (!tempOut.renameTo(destFile)) {
                tempOut.copyTo(destFile, overwrite = true)
                tempOut.delete()
            }
            toWorkspaceFile(destFile)
        }
    }

    suspend fun rotatePage(file: File, pageIndex: Int, degrees: Int = 90, password: String? = null): Result<WorkspaceFile> =
        withContext(Dispatchers.IO) {
            runCatching {
                val tempOut = File(tempDir, "rot_${System.nanoTime()}.pdf")
                loadPdDocument(file, password).use { doc ->
                    if (!password.isNullOrEmpty()) doc.isAllSecurityToBeRemoved = true
                    if (pageIndex in 0 until doc.numberOfPages) {
                        val page = doc.getPage(pageIndex)
                        page.rotation = (page.rotation + degrees) % 360
                    }
                    doc.save(tempOut)
                }
                tempOut.copyTo(file, overwrite = true)
                tempOut.delete()
                toWorkspaceFile(file)
            }
        }

    suspend fun deletePage(file: File, pageIndex: Int, password: String? = null): Result<WorkspaceFile> =
        withContext(Dispatchers.IO) {
            runCatching {
                val tempOut = File(tempDir, "del_${System.nanoTime()}.pdf")
                loadPdDocument(file, password).use { doc ->
                    if (!password.isNullOrEmpty()) doc.isAllSecurityToBeRemoved = true
                    if (doc.numberOfPages <= 1) {
                        throw IllegalStateException("Cannot delete the only page in a PDF")
                    }
                    if (pageIndex !in 0 until doc.numberOfPages) {
                        throw IndexOutOfBoundsException("Page index out of range")
                    }
                    doc.removePage(pageIndex)
                    doc.save(tempOut)
                }
                tempOut.copyTo(file, overwrite = true)
                tempOut.delete()
                toWorkspaceFile(file)
            }
        }

    suspend fun createPdfFromImages(
        imageUris: List<Uri>,
        pageSize: PageSizeOption,
        orientation: PageOrientation,
        compress: Boolean,
        password: String?,
        outputName: String
    ): Result<WorkspaceFile> = withContext(Dispatchers.IO) {
        runCatching {
            if (imageUris.isEmpty()) throw IllegalArgumentException("Select at least one image")
            val destFile = uniqueTargetFile(ensurePdfExt(sanitizeFileName(outputName)))
            val rect = resolvePageRect(pageSize, orientation)

            PDDocument().use { doc ->
                for (uri in imageUris) {
                    val bitmap = decodeUriBitmap(uri, if (compress) 1200 else 1800)
                        ?: throw IOException("Failed to decode one of the selected images")
                    try {
                        val page = PDPage(rect)
                        doc.addPage(page)
                        val pdImage = if (compress) {
                            JPEGFactory.createFromImage(doc, bitmap, 0.72f)
                        } else {
                            LosslessFactory.createFromImage(doc, bitmap)
                        }
                        val margin = 24f
                        val availW = rect.width - margin * 2
                        val availH = rect.height - margin * 2
                        val scale = min(availW / bitmap.width.toFloat(), availH / bitmap.height.toFloat())
                        val drawW = bitmap.width * scale
                        val drawH = bitmap.height * scale
                        val drawX = (rect.width - drawW) / 2f
                        val drawY = (rect.height - drawH) / 2f

                        PDPageContentStream(doc, page).use { cs ->
                            cs.drawImage(pdImage, drawX, drawY, drawW, drawH)
                        }
                    } finally {
                        bitmap.recycle()
                    }
                }
                applyOptionalPassword(doc, password)
                doc.save(destFile)
            }
            toWorkspaceFile(destFile)
        }
    }

    suspend fun createPdfFromBitmaps(
        bitmaps: List<Bitmap>,
        pageSize: PageSizeOption,
        orientation: PageOrientation,
        compress: Boolean,
        password: String?,
        outputName: String
    ): Result<WorkspaceFile> = withContext(Dispatchers.IO) {
        runCatching {
            if (bitmaps.isEmpty()) throw IllegalArgumentException("No rendered pages available")
            val destFile = uniqueTargetFile(ensurePdfExt(sanitizeFileName(outputName)))
            val rect = resolvePageRect(pageSize, orientation)

            PDDocument().use { doc ->
                for (bitmap in bitmaps) {
                    val page = PDPage(rect)
                    doc.addPage(page)
                    val pdImage = if (compress) {
                        JPEGFactory.createFromImage(doc, bitmap, 0.75f)
                    } else {
                        LosslessFactory.createFromImage(doc, bitmap)
                    }
                    val margin = 18f
                    val availW = rect.width - margin * 2
                    val availH = rect.height - margin * 2
                    val scale = min(availW / max(1, bitmap.width).toFloat(), availH / max(1, bitmap.height).toFloat())
                    val drawW = bitmap.width * scale
                    val drawH = bitmap.height * scale
                    val drawX = (rect.width - drawW) / 2f
                    val drawY = (rect.height - drawH) / 2f
                    PDPageContentStream(doc, page).use { cs ->
                        cs.drawImage(pdImage, drawX, drawY, drawW, drawH)
                    }
                }
                applyOptionalPassword(doc, password)
                doc.save(destFile)
            }
            toWorkspaceFile(destFile)
        }
    }

    suspend fun createPdfFromText(
        title: String,
        body: String,
        pageSize: PageSizeOption = PageSizeOption.A4,
        orientation: PageOrientation = PageOrientation.PORTRAIT,
        compress: Boolean = false,
        password: String? = null,
        outputName: String
    ): Result<WorkspaceFile> = withContext(Dispatchers.IO) {
        runCatching {
            if (title.isBlank() && body.isBlank()) {
                throw IllegalArgumentException("Document content cannot be empty")
            }
            val destFile = uniqueTargetFile(ensurePdfExt(sanitizeFileName(outputName)))
            val rect = resolvePageRect(pageSize, orientation)
            val margin = 48f
            val maxLineWidth = rect.width - margin * 2
            val bodyFont = PDType1Font.HELVETICA
            val titleFont = PDType1Font.HELVETICA_BOLD
            val bodySize = 11.5f
            val lineHeight = 16.5f

            val wrappedLines = wrapTextLines(sanitizeWinAnsi(body), bodyFont, bodySize, maxLineWidth)

            PDDocument().use { doc ->
                var currentPage = PDPage(rect)
                doc.addPage(currentPage)
                var cs = PDPageContentStream(doc, currentPage)
                var cursorY = rect.height - margin

                if (title.isNotBlank()) {
                    val safeTitle = sanitizeWinAnsi(title)
                    cs.beginText()
                    cs.setFont(titleFont, 18f)
                    cs.setNonStrokingColor(15, 23, 42)
                    cs.newLineAtOffset(margin, cursorY)
                    cs.showText(safeTitle)
                    cs.endText()
                    cursorY -= 28f

                    cs.setStrokingColor(203, 213, 225)
                    cs.setLineWidth(1f)
                    cs.moveTo(margin, cursorY + 8f)
                    cs.lineTo(rect.width - margin, cursorY + 8f)
                    cs.stroke()
                    cursorY -= 14f
                }

                cs.setNonStrokingColor(30, 41, 59)
                for (line in wrappedLines) {
                    if (cursorY < margin + 12f) {
                        cs.close()
                        currentPage = PDPage(rect)
                        doc.addPage(currentPage)
                        cs = PDPageContentStream(doc, currentPage)
                        cs.setNonStrokingColor(30, 41, 59)
                        cursorY = rect.height - margin
                    }
                    if (line.isNotEmpty()) {
                        cs.beginText()
                        cs.setFont(bodyFont, bodySize)
                        cs.newLineAtOffset(margin, cursorY)
                        cs.showText(line)
                        cs.endText()
                    }
                    cursorY -= lineHeight
                }
                cs.close()
                applyOptionalPassword(doc, password)
                doc.save(destFile)
            }
            toWorkspaceFile(destFile)
        }
    }

    suspend fun createPdfFromFiles(
        files: List<File>,
        outputName: String,
        password: String? = null
    ): Result<WorkspaceFile> = withContext(Dispatchers.IO) {
        runCatching {
            if (files.isEmpty()) throw IllegalArgumentException("Select at least one file")
            val destFile = uniqueTargetFile(ensurePdfExt(sanitizeFileName(outputName)))
            val merger = PDFMergerUtility()
            val tempConverted = mutableListOf<File>()
            try {
                for (file in files) {
                    if (!file.exists()) continue
                    val ext = file.extension.lowercase()
                    when (ext) {
                        "pdf" -> {
                            PDDocument.load(file, MemoryUsageSetting.setupTempFileOnly()).use { doc ->
                                if (doc.isEncrypted) {
                                    throw PdfPasswordRequiredException("${file.name} is password-protected. Unlock it first.")
                                }
                            }
                            merger.addSource(file)
                        }
                        "png", "jpg", "jpeg", "webp" -> {
                            val tempPdf = File(tempDir, "img_${System.nanoTime()}.pdf")
                            val bmp = decodeSampledBitmap(file, 1600)
                                ?: throw IOException("Could not decode ${file.name}")
                            PDDocument().use { imgDoc ->
                                val rect = PDRectangle.A4
                                val page = PDPage(rect)
                                imgDoc.addPage(page)
                                val pdImg = LosslessFactory.createFromImage(imgDoc, bmp)
                                val margin = 24f
                                val scale = min(
                                    (rect.width - margin * 2) / bmp.width,
                                    (rect.height - margin * 2) / bmp.height
                                )
                                val w = bmp.width * scale
                                val h = bmp.height * scale
                                PDPageContentStream(imgDoc, page).use { cs ->
                                    cs.drawImage(pdImg, (rect.width - w) / 2f, (rect.height - h) / 2f, w, h)
                                }
                                imgDoc.save(tempPdf)
                            }
                            bmp.recycle()
                            tempConverted.add(tempPdf)
                            merger.addSource(tempPdf)
                        }
                        else -> {
                            val text = runCatching { file.readText() }.getOrElse { "" }
                            val tempPdf = File(tempDir, "txt_${System.nanoTime()}.pdf")
                            val created = createPdfFromText(file.nameWithoutExtension, text, outputName = "tmp.pdf")
                            created.getOrNull()?.let { createdWf ->
                                File(createdWf.path).copyTo(tempPdf, overwrite = true)
                                File(createdWf.path).delete()
                                tempConverted.add(tempPdf)
                                merger.addSource(tempPdf)
                            }
                        }
                    }
                }
                val tempMerged = File(tempDir, "merged_${System.nanoTime()}.pdf")
                merger.destinationFileName = tempMerged.absolutePath
                merger.mergeDocuments(MemoryUsageSetting.setupTempFileOnly())
                if (!password.isNullOrEmpty()) {
                    PDDocument.load(tempMerged, MemoryUsageSetting.setupTempFileOnly()).use { doc ->
                        applyOptionalPassword(doc, password)
                        doc.save(destFile)
                    }
                    tempMerged.delete()
                } else {
                    tempMerged.copyTo(destFile, overwrite = true)
                    tempMerged.delete()
                }
            } finally {
                tempConverted.forEach { it.delete() }
            }
            toWorkspaceFile(destFile)
        }
    }

    suspend fun mergePdfs(files: List<File>, outputName: String): Result<WorkspaceFile> =
        withContext(Dispatchers.IO) {
            runCatching {
                if (files.size < 2) throw IllegalArgumentException("Select at least 2 PDF files to merge")
                val destFile = uniqueTargetFile(ensurePdfExt(sanitizeFileName(outputName)))
                val merger = PDFMergerUtility()
                for (file in files) {
                    if (!file.exists()) throw IOException("Missing file: ${file.name}")
                    try {
                        PDDocument.load(file, MemoryUsageSetting.setupTempFileOnly()).use { doc ->
                            if (doc.isEncrypted) {
                                throw PdfPasswordRequiredException("${file.name} is encrypted. Unlock it before merging.")
                            }
                        }
                    } catch (e: InvalidPasswordException) {
                        throw PdfPasswordRequiredException("${file.name} is password-protected. Unlock it first.")
                    }
                    merger.addSource(file)
                }
                merger.destinationFileName = destFile.absolutePath
                merger.mergeDocuments(MemoryUsageSetting.setupTempFileOnly())
                toWorkspaceFile(destFile)
            }
        }

    suspend fun splitPdf(file: File, rangeSpec: String, password: String? = null): Result<List<WorkspaceFile>> =
        withContext(Dispatchers.IO) {
            runCatching {
                if (!file.exists()) throw IOException("Source PDF not found")
                val createdFiles = mutableListOf<WorkspaceFile>()
                loadPdDocument(file, password).use { doc ->
                    if (!password.isNullOrEmpty()) doc.isAllSecurityToBeRemoved = true
                    val total = doc.numberOfPages
                    if (total < 2) {
                        throw IllegalStateException("PDF only has 1 page and cannot be split")
                    }
                    val trimmed = rangeSpec.trim().lowercase()
                    if (trimmed.isEmpty() || trimmed == "all") {
                        val splitter = Splitter()
                        val parts = splitter.split(doc)
                        parts.forEachIndexed { idx, partDoc ->
                            partDoc.use {
                                val out = uniqueTargetFile("${file.nameWithoutExtension}_page_${idx + 1}.pdf")
                                it.save(out)
                                createdFiles.add(toWorkspaceFile(out))
                            }
                        }
                    } else {
                        val pages = parsePageRange(trimmed, total)
                        if (pages.isEmpty()) {
                            throw IllegalArgumentException("Enter valid page numbers between 1 and $total (e.g. 1-3 or 2,4)")
                        }
                        PDDocument().use { extracted ->
                            for (p in pages) {
                                extracted.importPage(doc.getPage(p - 1))
                            }
                            val out = uniqueTargetFile("${file.nameWithoutExtension}_pages_${trimmed.replace(",", "_")}.pdf")
                            extracted.save(out)
                            createdFiles.add(toWorkspaceFile(out))
                        }
                    }
                }
                createdFiles
            }
        }

    suspend fun compressPdf(file: File, qualityPercent: Int, password: String? = null): Result<Pair<WorkspaceFile, Long>> =
        withContext(Dispatchers.IO) {
            runCatching {
                if (!file.exists()) throw IOException("Source PDF not found")
                val originalSize = file.length()
                val quality = (qualityPercent.coerceIn(20, 95)) / 100f
                val targetWidth = when {
                    qualityPercent <= 40 -> 800
                    qualityPercent <= 70 -> 1100
                    else -> 1400
                }
                val destFile = uniqueTargetFile("${file.nameWithoutExtension}_compressed.pdf")
                var decryptedTemp: File? = null
                try {
                    val renderSource = if (!password.isNullOrEmpty()) {
                        val temp = File(tempDir, "comp_dec_${System.nanoTime()}.pdf")
                        loadPdDocument(file, password).use { d ->
                            d.isAllSecurityToBeRemoved = true
                            d.save(temp)
                        }
                        decryptedTemp = temp
                        temp
                    } else {
                        file
                    }

                    ParcelFileDescriptor.open(renderSource, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                        PdfRenderer(pfd).use { renderer ->
                            PDDocument().use { outDoc ->
                                for (i in 0 until renderer.pageCount) {
                                    renderer.openPage(i).use { page ->
                                        val aspect = page.height.toFloat() / max(1, page.width).toFloat()
                                        val w = targetWidth
                                        val h = (w * aspect).roundToInt().coerceAtLeast(100)
                                        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                                        bmp.eraseColor(android.graphics.Color.WHITE)
                                        page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                                        try {
                                            val rect = PDRectangle(page.width.toFloat(), page.height.toFloat())
                                            val outPage = PDPage(rect)
                                            outDoc.addPage(outPage)
                                            val pdImg = JPEGFactory.createFromImage(outDoc, bmp, quality)
                                            PDPageContentStream(outDoc, outPage).use { cs ->
                                                cs.drawImage(pdImg, 0f, 0f, rect.width, rect.height)
                                            }
                                        } finally {
                                            bmp.recycle()
                                        }
                                    }
                                }
                                outDoc.save(destFile)
                            }
                        }
                    }
                } catch (_: SecurityException) {
                    throw PdfPasswordRequiredException()
                } finally {
                    decryptedTemp?.delete()
                }
                val savedBytes = originalSize - destFile.length()
                toWorkspaceFile(destFile) to savedBytes
            }
        }

    suspend fun convertPdf(file: File, format: ConvertFormat, password: String? = null): Result<List<WorkspaceFile>> =
        withContext(Dispatchers.IO) {
            runCatching {
                if (!file.exists()) throw IOException("Source PDF not found")
                val outputs = mutableListOf<WorkspaceFile>()
                when (format) {
                    ConvertFormat.IMAGES_PNG -> {
                        var decryptedTemp: File? = null
                        try {
                            val renderSource = if (!password.isNullOrEmpty()) {
                                val temp = File(tempDir, "conv_dec_${System.nanoTime()}.pdf")
                                loadPdDocument(file, password).use { d ->
                                    d.isAllSecurityToBeRemoved = true
                                    d.save(temp)
                                }
                                decryptedTemp = temp
                                temp
                            } else {
                                file
                            }
                            ParcelFileDescriptor.open(renderSource, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                                PdfRenderer(pfd).use { renderer ->
                                    for (i in 0 until renderer.pageCount) {
                                        renderer.openPage(i).use { page ->
                                            val w = 1240
                                            val h = (w * page.height.toFloat() / max(1, page.width)).roundToInt()
                                            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                                            bmp.eraseColor(android.graphics.Color.WHITE)
                                            page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                                            val outFile = uniqueTargetFile("${file.nameWithoutExtension}_page_${i + 1}.png")
                                            FileOutputStream(outFile).use { fos ->
                                                bmp.compress(Bitmap.CompressFormat.PNG, 95, fos)
                                            }
                                            bmp.recycle()
                                            outputs.add(toWorkspaceFile(outFile))
                                        }
                                    }
                                }
                            }
                        } catch (_: SecurityException) {
                            throw PdfPasswordRequiredException()
                        } finally {
                            decryptedTemp?.delete()
                        }
                    }

                    ConvertFormat.TEXT_TXT -> {
                        val text = extractTextInternal(file, password)
                        val outFile = uniqueTargetFile("${file.nameWithoutExtension}.txt")
                        outFile.writeText(text.ifBlank { "No selectable text found in PDF. Try OCR Scan for scanned pages." })
                        outputs.add(toWorkspaceFile(outFile))
                    }

                    ConvertFormat.WORD_DOCX -> {
                        val text = extractTextInternal(file, password)
                            .ifBlank { "No selectable text found in PDF. Try OCR Scan for scanned pages." }
                        val outFile = uniqueTargetFile("${file.nameWithoutExtension}.docx")
                        writeMinimalDocx(outFile, text)
                        outputs.add(toWorkspaceFile(outFile))
                    }

                    ConvertFormat.EXCEL_CSV -> {
                        val text = extractTextInternal(file, password)
                        val outFile = uniqueTargetFile("${file.nameWithoutExtension}.csv")
                        val csvLines = text.lines()
                            .filter { it.isNotBlank() }
                            .map { line ->
                                val cols = line.trim().split(Regex("\\s{2,}|\\t"))
                                cols.joinToString(",") { cell ->
                                    "\"${cell.replace("\"", "\"\"")}\""
                                }
                            }
                        outFile.writeText(
                            if (csvLines.isEmpty()) "\"No tabular text extracted\""
                            else csvLines.joinToString("\n")
                        )
                        outputs.add(toWorkspaceFile(outFile))
                    }
                }
                outputs
            }
        }

    suspend fun protectPdf(file: File, password: String): Result<WorkspaceFile> =
        withContext(Dispatchers.IO) {
            runCatching {
                if (password.length < 4) {
                    throw IllegalArgumentException("Password must be at least 4 characters")
                }
                if (!file.exists()) throw IOException("Source PDF not found")
                val destFile = uniqueTargetFile("${file.nameWithoutExtension}_protected.pdf")
                PDDocument.load(file, MemoryUsageSetting.setupTempFileOnly()).use { doc ->
                    if (doc.isEncrypted) {
                        throw IllegalStateException("This PDF is already password-protected")
                    }
                    val ap = AccessPermission()
                    val spp = StandardProtectionPolicy(password, password, ap).apply {
                        encryptionKeyLength = 128
                        permissions = ap
                    }
                    doc.protect(spp)
                    doc.save(destFile)
                }
                toWorkspaceFile(destFile)
            }
        }

    suspend fun unlockPdf(file: File, password: String): Result<WorkspaceFile> =
        withContext(Dispatchers.IO) {
            runCatching {
                if (password.isEmpty()) throw IllegalArgumentException("Enter the current PDF password")
                if (!file.exists()) throw IOException("Source PDF not found")
                val destFile = uniqueTargetFile("${file.nameWithoutExtension}_unlocked.pdf")
                loadPdDocument(file, password).use { doc ->
                    doc.isAllSecurityToBeRemoved = true
                    doc.save(destFile)
                }
                toWorkspaceFile(destFile)
            }
        }

    suspend fun extractTextFromPdf(file: File, password: String? = null): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                extractTextInternal(file, password)
            }
        }

    suspend fun createTemplatePdf(template: DocumentTemplate, customFileName: String? = null): Result<WorkspaceFile> =
        withContext(Dispatchers.IO) {
            runCatching {
                val targetName = customFileName ?: template.fileName
                val destFile = uniqueTargetFile(ensurePdfExt(sanitizeFileName(targetName)))
                val rect = PDRectangle.A4
                PDDocument().use { doc ->
                    when (template) {
                        DocumentTemplate.BUSINESS_REPORT -> {
                            val page1 = PDPage(rect)
                            doc.addPage(page1)
                            PDPageContentStream(doc, page1).use { cs ->
                                cs.setNonStrokingColor(37, 99, 235)
                                cs.addRect(0f, rect.height - 200f, rect.width, 200f)
                                cs.fill()

                                cs.beginText()
                                cs.setFont(PDType1Font.HELVETICA_BOLD, 28f)
                                cs.setNonStrokingColor(255, 255, 255)
                                cs.newLineAtOffset(48f, rect.height - 95f)
                                cs.showText("Business Report")
                                cs.endText()

                                cs.beginText()
                                cs.setFont(PDType1Font.HELVETICA, 14f)
                                cs.setNonStrokingColor(226, 232, 240)
                                cs.newLineAtOffset(48f, rect.height - 130f)
                                cs.showText("Executive Summary & Quarterly Innovation Overview")
                                cs.endText()

                                cs.beginText()
                                cs.setFont(PDType1Font.HELVETICA_BOLD, 16f)
                                cs.setNonStrokingColor(15, 23, 42)
                                cs.newLineAtOffset(48f, rect.height - 255f)
                                cs.showText("1. Key Objectives")
                                cs.endText()

                                val paragraphs = listOf(
                                    "Streamline document capture, editing, and verification across mobile teams.",
                                    "Reduce turnaround time for client agreements and operational invoices.",
                                    "Maintain consistent formatting across A4, Letter, and archived PDF outputs."
                                )
                                var y = rect.height - 290f
                                cs.setNonStrokingColor(51, 65, 85)
                                paragraphs.forEach { p ->
                                    cs.beginText()
                                    cs.setFont(PDType1Font.HELVETICA, 12f)
                                    cs.newLineAtOffset(48f, y)
                                    cs.showText("- $p")
                                    cs.endText()
                                    y -= 24f
                                }

                                cs.setNonStrokingColor(241, 245, 249)
                                cs.addRect(48f, 320f, rect.width - 96f, 120f)
                                cs.fill()
                                cs.beginText()
                                cs.setFont(PDType1Font.HELVETICA_BOLD, 13f)
                                cs.setNonStrokingColor(37, 99, 235)
                                cs.newLineAtOffset(66f, 408f)
                                cs.showText("Performance Highlights")
                                cs.endText()
                                cs.beginText()
                                cs.setFont(PDType1Font.HELVETICA, 11.5f)
                                cs.setNonStrokingColor(51, 65, 85)
                                cs.newLineAtOffset(66f, 380f)
                                cs.showText("Document throughput increased 38% with automated OCR indexing.")
                                cs.endText()
                            }

                            val page2 = PDPage(rect)
                            doc.addPage(page2)
                            PDPageContentStream(doc, page2).use { cs ->
                                cs.beginText()
                                cs.setFont(PDType1Font.HELVETICA_BOLD, 18f)
                                cs.setNonStrokingColor(15, 23, 42)
                                cs.newLineAtOffset(48f, rect.height - 64f)
                                cs.showText("2. Action Plan & Milestones")
                                cs.endText()
                                var y = rect.height - 108f
                                listOf(
                                    "Q1: Standardize digital invoice templates and signature workflows.",
                                    "Q2: Deploy offline OCR extraction across field operations.",
                                    "Q3: Consolidate archived files with 128-bit password protection."
                                ).forEach { item ->
                                    cs.beginText()
                                    cs.setFont(PDType1Font.HELVETICA, 12f)
                                    cs.setNonStrokingColor(51, 65, 85)
                                    cs.newLineAtOffset(48f, y)
                                    cs.showText(item)
                                    cs.endText()
                                    y -= 28f
                                }
                            }
                        }

                        DocumentTemplate.INVOICE -> {
                            val page = PDPage(rect)
                            doc.addPage(page)
                            PDPageContentStream(doc, page).use { cs ->
                                cs.beginText()
                                cs.setFont(PDType1Font.HELVETICA_BOLD, 24f)
                                cs.setNonStrokingColor(15, 23, 42)
                                cs.newLineAtOffset(48f, rect.height - 68f)
                                cs.showText("INVOICE")
                                cs.endText()

                                cs.beginText()
                                cs.setFont(PDType1Font.HELVETICA, 11f)
                                cs.setNonStrokingColor(100, 116, 139)
                                cs.newLineAtOffset(48f, rect.height - 92f)
                                cs.showText("Invoice #: INV-2026-0412   |   Status: Pending Review")
                                cs.endText()

                                cs.setStrokingColor(203, 213, 225)
                                cs.moveTo(48f, rect.height - 110f)
                                cs.lineTo(rect.width - 48f, rect.height - 110f)
                                cs.stroke()

                                val rows = listOf(
                                    "Description                          Qty      Amount",
                                    "Document Digitization & OCR          10       $450.00",
                                    "PDF Archival & Encryption             5       $225.00",
                                    "Compliance Verification               2       $180.00"
                                )
                                var y = rect.height - 150f
                                rows.forEachIndexed { idx, row ->
                                    cs.beginText()
                                    cs.setFont(
                                        if (idx == 0) PDType1Font.COURIER_BOLD else PDType1Font.COURIER,
                                        11.5f
                                    )
                                    cs.setNonStrokingColor(15, 23, 42)
                                    cs.newLineAtOffset(48f, y)
                                    cs.showText(row)
                                    cs.endText()
                                    y -= 28f
                                }

                                cs.beginText()
                                cs.setFont(PDType1Font.HELVETICA_BOLD, 14f)
                                cs.setNonStrokingColor(37, 99, 235)
                                cs.newLineAtOffset(rect.width - 190f, y - 30f)
                                cs.showText("Total Due: $855.00")
                                cs.endText()
                            }
                        }

                        DocumentTemplate.STUDY_NOTES -> {
                            val page = PDPage(rect)
                            doc.addPage(page)
                            PDPageContentStream(doc, page).use { cs ->
                                cs.beginText()
                                cs.setFont(PDType1Font.HELVETICA_BOLD, 22f)
                                cs.setNonStrokingColor(15, 23, 42)
                                cs.newLineAtOffset(48f, rect.height - 68f)
                                cs.showText("Study Notes")
                                cs.endText()

                                cs.setStrokingColor(37, 99, 235)
                                cs.setLineWidth(2f)
                                cs.moveTo(48f, rect.height - 76f)
                                cs.lineTo(180f, rect.height - 76f)
                                cs.stroke()

                                val bullets = listOf(
                                    "- Key Points: Summarize core definitions concisely.",
                                    "- Important: Review formulas and edge cases before submission.",
                                    "- Remember: Annotate diagrams directly on this page."
                                )
                                var y = rect.height - 118f
                                cs.setNonStrokingColor(51, 65, 85)
                                bullets.forEach { b ->
                                    cs.beginText()
                                    cs.setFont(PDType1Font.HELVETICA, 13f)
                                    cs.newLineAtOffset(48f, y)
                                    cs.showText(b)
                                    cs.endText()
                                    y -= 30f
                                }

                                cs.setStrokingColor(226, 232, 240)
                                cs.setLineWidth(0.8f)
                                var lineY = y - 20f
                                while (lineY > 64f) {
                                    cs.moveTo(48f, lineY)
                                    cs.lineTo(rect.width - 48f, lineY)
                                    cs.stroke()
                                    lineY -= 28f
                                }
                            }
                        }

                        DocumentTemplate.BLANK_GRID -> {
                            val page = PDPage(rect)
                            doc.addPage(page)
                            PDPageContentStream(doc, page).use { cs ->
                                cs.setStrokingColor(226, 232, 240)
                                cs.setLineWidth(0.6f)
                                val step = 24f
                                var x = 24f
                                while (x <= rect.width - 24f) {
                                    cs.moveTo(x, 24f)
                                    cs.lineTo(x, rect.height - 24f)
                                    x += step
                                }
                                var y = 24f
                                while (y <= rect.height - 24f) {
                                    cs.moveTo(24f, y)
                                    cs.lineTo(rect.width - 24f, y)
                                    y += step
                                }
                                cs.stroke()
                            }
                        }
                    }
                    doc.save(destFile)
                }
                toWorkspaceFile(destFile)
            }
        }

    suspend fun renameFile(file: File, newName: String): Result<WorkspaceFile> =
        withContext(Dispatchers.IO) {
            runCatching {
                val sanitized = sanitizeFileName(newName)
                if (sanitized.isBlank()) throw IllegalArgumentException("Filename cannot be empty")
                val finalName = if (!sanitized.contains(".") && file.extension.isNotEmpty()) {
                    "$sanitized.${file.extension}"
                } else {
                    sanitized
                }
                val target = File(docsDir, finalName)
                if (target.exists() && target.absolutePath != file.absolutePath) {
                    throw IllegalStateException("A file named $finalName already exists")
                }
                if (!file.renameTo(target)) {
                    throw IOException("Could not rename file")
                }
                toWorkspaceFile(target)
            }
        }

    suspend fun deleteFile(file: File): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            if (file.exists() && !file.delete()) {
                throw IOException("Unable to delete ${file.name}")
            }
        }
    }

    suspend fun clearTempCache(): Result<Long> = withContext(Dispatchers.IO) {
        runCatching {
            var freed = 0L
            tempDir.listFiles()?.forEach { f ->
                freed += f.length()
                f.delete()
            }
            freed
        }
    }

    fun getShareIntent(file: File): Result<Intent> = runCatching {
        if (!file.exists()) throw IOException("File does not exist")
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        val mime = when (file.extension.lowercase()) {
            "pdf" -> "application/pdf"
            "png" -> "image/png"
            "jpg", "jpeg" -> "image/jpeg"
            "docx" -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
            "csv" -> "text/csv"
            "txt" -> "text/plain"
            else -> "*/*"
        }
        Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    private fun loadPdDocument(file: File, password: String?): PDDocument {
        return try {
            if (password.isNullOrEmpty()) {
                PDDocument.load(file, MemoryUsageSetting.setupTempFileOnly())
            } else {
                PDDocument.load(file, password, MemoryUsageSetting.setupTempFileOnly())
            }
        } catch (e: InvalidPasswordException) {
            if (password.isNullOrEmpty()) {
                throw PdfPasswordRequiredException()
            } else {
                throw PdfInvalidPasswordException()
            }
        }
    }

    private fun extractTextInternal(file: File, password: String?): String {
        return loadPdDocument(file, password).use { doc ->
            PDFTextStripper().getText(doc).trim()
        }
    }

    private fun applyOptionalPassword(doc: PDDocument, password: String?) {
        if (!password.isNullOrBlank()) {
            if (password.length < 4) {
                throw IllegalArgumentException("Password must be at least 4 characters")
            }
            val ap = AccessPermission()
            val spp = StandardProtectionPolicy(password, password, ap).apply {
                encryptionKeyLength = 128
                permissions = ap
            }
            doc.protect(spp)
        }
    }

    private fun resolvePageRect(size: PageSizeOption, orientation: PageOrientation): PDRectangle {
        return if (orientation == PageOrientation.PORTRAIT) {
            PDRectangle(size.widthPt, size.heightPt)
        } else {
            PDRectangle(size.heightPt, size.widthPt)
        }
    }

    private fun parsePageRange(spec: String, maxPages: Int): List<Int> {
        val result = linkedSetOf<Int>()
        spec.split(",").forEach { token ->
            val part = token.trim()
            if (part.contains("-")) {
                val bounds = part.split("-").mapNotNull { it.trim().toIntOrNull() }
                if (bounds.size == 2) {
                    val start = bounds[0]
                    val end = bounds[1]
                    if (start in 1..end && end <= maxPages) {
                        for (p in start..end) result.add(p)
                    }
                }
            } else {
                val p = part.toIntOrNull()
                if (p != null && p in 1..maxPages) {
                    result.add(p)
                }
            }
        }
        return result.toList()
    }

    private fun writeMinimalDocx(outFile: File, text: String) {
        val escapedParagraphs = text.lines().joinToString("") { line ->
            val escaped = line
                .replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
            "<w:p><w:r><w:t xml:space=\"preserve\">$escaped</w:t></w:r></w:p>"
        }

        val contentTypes = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/>
</Types>"""

        val rels = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="word/document.xml"/>
</Relationships>"""

        val documentXml = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
  <w:body>$escapedParagraphs<w:sectPr/></w:body>
</w:document>"""

        ZipOutputStream(FileOutputStream(outFile)).use { zip ->
            zip.putNextEntry(ZipEntry("[Content_Types].xml"))
            zip.write(contentTypes.toByteArray(Charsets.UTF_8))
            zip.closeEntry()

            zip.putNextEntry(ZipEntry("_rels/.rels"))
            zip.write(rels.toByteArray(Charsets.UTF_8))
            zip.closeEntry()

            zip.putNextEntry(ZipEntry("word/document.xml"))
            zip.write(documentXml.toByteArray(Charsets.UTF_8))
            zip.closeEntry()
        }
    }

    private fun wrapTextLines(
        text: String,
        font: PDType1Font,
        fontSize: Float,
        maxWidth: Float
    ): List<String> {
        val lines = mutableListOf<String>()
        for (paragraph in text.split("\n")) {
            if (paragraph.isBlank()) {
                lines.add("")
                continue
            }
            val words = paragraph.split(Regex("\\s+"))
            var current = StringBuilder()
            for (word in words) {
                val candidate = if (current.isEmpty()) word else "$current $word"
                val width = runCatching { font.getStringWidth(candidate) / 1000f * fontSize }
                    .getOrDefault(candidate.length * fontSize * 0.5f)
                if (width <= maxWidth) {
                    current = StringBuilder(candidate)
                } else {
                    if (current.isNotEmpty()) lines.add(current.toString())
                    current = StringBuilder(word)
                }
            }
            if (current.isNotEmpty()) lines.add(current.toString())
        }
        return lines
    }

    private fun sanitizeWinAnsi(input: String): String {
        val sb = StringBuilder(input.length)
        for (ch in input) {
            when {
                ch == '\t' -> sb.append("    ")
                ch == '\r' -> {}
                ch.code in 32..126 || ch.code in 160..255 -> sb.append(ch)
                ch == '\u2022' -> sb.append('-')
                ch == '\u2013' || ch == '\u2014' -> sb.append('-')
                ch == '\u2018' || ch == '\u2019' -> sb.append('\'')
                ch == '\u201C' || ch == '\u201D' -> sb.append('"')
                else -> sb.append(' ')
            }
        }
        return sb.toString()
    }

    private fun decodeUriBitmap(uri: Uri, maxDim: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, bounds)
        }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (bounds.outWidth / sample > maxDim || bounds.outHeight / sample > maxDim) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        return context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, opts)
        }
    }

    private fun decodeSampledBitmap(file: File, maxDim: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (bounds.outWidth / sample > maxDim || bounds.outHeight / sample > maxDim) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        return BitmapFactory.decodeFile(file.absolutePath, opts)
    }

    suspend fun copyUriToTempImage(uri: Uri): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val out = File(tempDir, "stamp_${System.nanoTime()}.png")
            val bmp = decodeUriBitmap(uri, 1000) ?: throw IOException("Unable to decode selected image")
            FileOutputStream(out).use { fos ->
                bmp.compress(Bitmap.CompressFormat.PNG, 92, fos)
            }
            bmp.recycle()
            out
        }
    }

    private fun resolveDisplayName(uri: Uri): String? {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) return cursor.getString(idx)
                }
            }
        return uri.lastPathSegment
    }

    private fun sanitizeFileName(raw: String): String {
        val cleaned = raw.trim().replace(Regex("[^a-zA-Z0-9._-]"), "_")
        return if (cleaned.isBlank()) "Document_${System.currentTimeMillis()}" else cleaned
    }

    private fun ensurePdfExt(name: String): String {
        return if (name.lowercase().endsWith(".pdf")) name else "$name.pdf"
    }

    private fun uniqueTargetFile(fileName: String): File {
        var candidate = File(docsDir, fileName)
        if (!candidate.exists()) return candidate
        val dot = fileName.lastIndexOf('.')
        val base = if (dot > 0) fileName.substring(0, dot) else fileName
        val ext = if (dot > 0) fileName.substring(dot) else ""
        var counter = 1
        while (candidate.exists()) {
            candidate = File(docsDir, "${base}_$counter$ext")
            counter++
        }
        return candidate
    }

    private fun toWorkspaceFile(file: File): WorkspaceFile {
        val ext = file.extension.lowercase()
        val cat = when (ext) {
            "pdf" -> FileCategory.PDF
            "png", "jpg", "jpeg", "webp" -> FileCategory.IMAGE
            else -> FileCategory.OTHER
        }
        val meta = if (cat == FileCategory.PDF) inspectPdfMetadata(file) else 0 to false
        return WorkspaceFile(
            name = file.name,
            path = file.absolutePath,
            sizeBytes = file.length(),
            lastModifiedMs = file.lastModified(),
            category = cat,
            pageCount = meta.first,
            isEncrypted = meta.second
        )
    }
}
