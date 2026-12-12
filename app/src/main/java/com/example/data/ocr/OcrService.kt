package com.example.data.ocr

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.net.Uri
import com.example.data.model.OcrMode
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class OcrExtractionResult(
    val rawText: String,
    val formattedText: String,
    val blockCount: Int,
    val confidenceNote: String
)

class OcrService(private val context: Context) {

    private val recognizer by lazy {
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    }

    suspend fun recognizeFromUri(uri: Uri, mode: OcrMode): Result<OcrExtractionResult> =
        withContext(Dispatchers.IO) {
            runCatching {
                val inputImage = InputImage.fromFilePath(context, uri)
                val visionText = runRecognizer(inputImage)
                formatResult(visionText, mode)
            }
        }

    suspend fun recognizeFromBitmap(bitmap: Bitmap, mode: OcrMode, rotationDegrees: Int = 0): Result<OcrExtractionResult> =
        withContext(Dispatchers.Default) {
            runCatching {
                val inputImage = InputImage.fromBitmap(bitmap, rotationDegrees)
                val visionText = runRecognizer(inputImage)
                formatResult(visionText, mode)
            }
        }

    private suspend fun runRecognizer(image: InputImage): Text =
        suspendCancellableCoroutine { continuation ->
            recognizer.process(image)
                .addOnSuccessListener { result ->
                    if (continuation.isActive) {
                        continuation.resume(result)
                    }
                }
                .addOnFailureListener { error ->
                    if (continuation.isActive) {
                        continuation.resumeWithException(error)
                    }
                }
        }

    private fun formatResult(visionText: Text, mode: OcrMode): OcrExtractionResult {
        val raw = visionText.text.trim()
        if (raw.isBlank()) {
            return OcrExtractionResult(
                rawText = "",
                formattedText = "",
                blockCount = 0,
                confidenceNote = "No readable text detected in this frame"
            )
        }
        val formatted = when (mode) {
            OcrMode.AUTO -> raw
            OcrMode.DOCUMENT -> visionText.textBlocks.joinToString("\n\n") { block ->
                block.lines.joinToString("\n") { it.text }
            }
            OcrMode.ID_CARD -> {
                val lines = visionText.textBlocks.flatMap { it.lines }.map { it.text.trim() }.filter { it.isNotEmpty() }
                buildString {
                    appendLine("Extracted Card Fields:")
                    lines.forEachIndexed { idx, line ->
                        appendLine("${idx + 1}. $line")
                    }
                }.trim()
            }
        }
        return OcrExtractionResult(
            rawText = raw,
            formattedText = formatted,
            blockCount = visionText.textBlocks.size,
            confidenceNote = "Detected ${visionText.textBlocks.size} text block(s)"
        )
    }

    fun generateSampleDocumentBitmap(): Bitmap {
        val bitmap = Bitmap.createBitmap(960, 1280, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.WHITE)

        val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(15, 23, 42)
            textSize = 54f
            isFakeBoldText = true
        }
        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(51, 65, 85)
            textSize = 30f
        }
        val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(203, 213, 225)
            strokeWidth = 3f
        }

        canvas.drawText("INVOICE #2026-084", 80f, 140f, headerPaint)
        canvas.drawLine(80f, 175f, 880f, 175f, linePaint)

        val lines = listOf(
            "Billed To: Apex Logistics Group",
            "Date: December 12, 2026",
            "Due Date: December 26, 2026",
            "",
            "1. Document Digitization Suite     $420.00",
            "2. Enterprise Archival Indexing    $310.00",
            "3. Optical Character Verification  $195.00",
            "",
            "Subtotal:                          $925.00",
            "Tax (8%):                           $74.00",
            "Total Due:                         $999.00"
        )
        var y = 260f
        lines.forEach { text ->
            if (text.isNotEmpty()) {
                canvas.drawText(text, 80f, y, subPaint)
            }
            y += 68f
        }
        return bitmap
    }
}
