package com.example.data.model

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb

enum class ThemeMode(val label: String) {
    LIGHT("Light"),
    DARK("Dark"),
    SYSTEM("System")
}

enum class FileCategory {
    PDF,
    IMAGE,
    OTHER
}

enum class FileFilter(val label: String) {
    ALL("All"),
    PDF("PDF"),
    IMAGES("Images"),
    OTHERS("Others")
}

enum class PageSizeOption(val label: String, val widthPt: Float, val heightPt: Float) {
    A4("A4", 595f, 842f),
    LETTER("Letter", 612f, 792f),
    LEGAL("Legal", 612f, 1008f)
}

enum class PageOrientation(val label: String) {
    PORTRAIT("Portrait"),
    LANDSCAPE("Landscape")
}

enum class OcrMode(val label: String) {
    AUTO("Auto"),
    DOCUMENT("Document"),
    ID_CARD("ID Card")
}

enum class ConvertFormat(val label: String, val extension: String, val mimeType: String) {
    IMAGES_PNG("Images (PNG)", "png", "image/png"),
    WORD_DOCX("Word (.docx)", "docx", "application/vnd.openxmlformats-officedocument.wordprocessingml.document"),
    EXCEL_CSV("Excel (.csv)", "csv", "text/csv"),
    TEXT_TXT("Plain Text (.txt)", "txt", "text/plain")
}

enum class DocumentTemplate(val title: String, val subtitle: String, val fileName: String) {
    BUSINESS_REPORT("Business Report", "Structured executive cover and summary layout", "Business_Report.pdf"),
    INVOICE("Invoice Template", "Itemized billing header, table, and totals", "Invoice_Template.pdf"),
    STUDY_NOTES("Study Notes", "Ruled section blocks for key takeaways", "Study_Notes_Template.pdf"),
    BLANK_GRID("Blank Grid Sheet", "Clean engineering grid ready for sketching", "Grid_Sheet.pdf")
}

data class WorkspaceFile(
    val name: String,
    val path: String,
    val sizeBytes: Long,
    val lastModifiedMs: Long,
    val category: FileCategory,
    val pageCount: Int = 0,
    val isEncrypted: Boolean = false
)

data class StorageStats(
    val workspaceUsedBytes: Long,
    val deviceUsedBytes: Long,
    val deviceTotalBytes: Long,
    val fileCount: Int,
    val pdfCount: Int,
    val imageCount: Int,
    val otherCount: Int
) {
    val usedPercent: Float
        get() = if (deviceTotalBytes > 0L) {
            (deviceUsedBytes.toFloat() / deviceTotalBytes.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }
}

data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.LIGHT,
    val defaultPageSize: PageSizeOption = PageSizeOption.A4,
    val compressByDefault: Boolean = false,
    val ocrAutoDetect: Boolean = true,
    val ocrExtractEditablePdf: Boolean = true,
    val ocrMultiLanguage: Boolean = true,
    val voiceLanguageCode: String = "en-US"
)

data class ActivityLogEntry(
    val id: Long,
    val title: String,
    val detail: String,
    val timestampMs: Long,
    val isError: Boolean = false
)

data class NormalizedPoint(
    val x: Float,
    val y: Float
)

data class InkStroke(
    val id: String,
    val points: List<NormalizedPoint>,
    val colorArgb: Int,
    val strokeWidthRatio: Float,
    val isHighlighter: Boolean
)

sealed interface PdfEditAnnotation {
    val id: String
    val pageIndex: Int
    val xNorm: Float
    val yNorm: Float

    data class TextOverlay(
        override val id: String,
        override val pageIndex: Int,
        override val xNorm: Float,
        override val yNorm: Float,
        val text: String,
        val fontSizeSp: Float = 16f,
        val colorArgb: Int = Color(0xFF0F172A).toArgb()
    ) : PdfEditAnnotation

    data class LinkOverlay(
        override val id: String,
        override val pageIndex: Int,
        override val xNorm: Float,
        override val yNorm: Float,
        val label: String,
        val url: String
    ) : PdfEditAnnotation

    data class ImageOverlay(
        override val id: String,
        override val pageIndex: Int,
        override val xNorm: Float,
        override val yNorm: Float,
        val imagePath: String,
        val widthNorm: Float = 0.28f,
        val heightNorm: Float = 0.20f
    ) : PdfEditAnnotation

    data class MarkupBar(
        override val id: String,
        override val pageIndex: Int,
        override val xNorm: Float,
        override val yNorm: Float,
        val widthNorm: Float = 0.34f,
        val kind: MarkupKind
    ) : PdfEditAnnotation
}

enum class MarkupKind {
    HIGHLIGHT,
    UNDERLINE,
    STRIKEOUT
}

data class VoiceLanguageOption(
    val code: String,
    val label: String
)

val SUPPORTED_VOICE_LANGUAGES = listOf(
    VoiceLanguageOption("en-US", "English (US)"),
    VoiceLanguageOption("en-GB", "English (UK)"),
    VoiceLanguageOption("es-ES", "Spanish"),
    VoiceLanguageOption("fr-FR", "French"),
    VoiceLanguageOption("de-DE", "German"),
    VoiceLanguageOption("pt-BR", "Portuguese"),
    VoiceLanguageOption("hi-IN", "Hindi"),
    VoiceLanguageOption("ja-JP", "Japanese")
)
