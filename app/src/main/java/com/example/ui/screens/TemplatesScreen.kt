package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.GridOn
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.School
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.model.DocumentTemplate
import com.example.ui.theme.ToolAccents

@Composable
fun TemplatesScreen(
    onCreateTemplate: (DocumentTemplate) -> Unit,
    onOpenOcrScan: () -> Unit,
    onOpenVoiceToText: () -> Unit,
    onOpenCreatePdf: () -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text(
                text = "Pro Suite",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "Generate ready-to-edit PDFs from templates or start smart workflows",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        item {
            Spacer(Modifier.height(4.dp))
            Text(
                text = "Document Templates",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground
            )
        }

        items(DocumentTemplate.entries) { template ->
            val (icon, accent) = when (template) {
                DocumentTemplate.BUSINESS_REPORT -> Icons.Rounded.Description to ToolAccents.OcrCobalt
                DocumentTemplate.INVOICE -> Icons.Rounded.ReceiptLong to ToolAccents.EditRose
                DocumentTemplate.STUDY_NOTES -> Icons.Rounded.School to ToolAccents.DrawViolet
                DocumentTemplate.BLANK_GRID -> Icons.Rounded.GridOn to ToolAccents.MoreTeal
            }
            SuiteActionCard(
                title = template.title,
                subtitle = template.subtitle,
                icon = icon,
                accent = accent,
                testTag = "template_${template.name.lowercase()}",
                onClick = { onCreateTemplate(template) }
            )
        }

        item {
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Quick Workflows",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground
            )
        }

        item {
            SuiteActionCard(
                title = "Scan Document to Editable PDF",
                subtitle = "Run OCR text detection and export a searchable PDF",
                icon = Icons.Rounded.DocumentScanner,
                accent = ToolAccents.OcrCobalt,
                testTag = "workflow_ocr_pdf",
                onClick = onOpenOcrScan
            )
        }

        item {
            SuiteActionCard(
                title = "Voice Note to PDF",
                subtitle = "Dictate hands-free and compile directly into a document",
                icon = Icons.Rounded.GraphicEq,
                accent = ToolAccents.VoiceEmerald,
                testTag = "workflow_voice_pdf",
                onClick = onOpenVoiceToText
            )
        }

        item {
            SuiteActionCard(
                title = "Photo Pack to PDF",
                subtitle = "Combine multiple gallery images into one formatted PDF",
                icon = Icons.Rounded.PhotoLibrary,
                accent = ToolAccents.CreateAmber,
                testTag = "workflow_images_pdf",
                onClick = onOpenCreatePdf
            )
        }
    }
}

@Composable
private fun SuiteActionCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accent: Color,
    testTag: String,
    onClick: () -> Unit
) {
    Card(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag),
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
                    .background(accent.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = accent,
                    modifier = Modifier.size(24.dp)
                )
            }
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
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
