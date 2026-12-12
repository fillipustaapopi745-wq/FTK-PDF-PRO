package com.example.ui.screens

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Compress
import androidx.compose.material.icons.rounded.CropLandscape
import androidx.compose.material.icons.rounded.CropPortrait
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import coil.compose.AsyncImage
import com.example.data.model.AppSettings
import com.example.data.model.PageOrientation
import com.example.data.model.PageSizeOption
import com.example.data.model.WorkspaceFile
import com.example.ui.components.ErrorBanner
import com.example.ui.components.formatFileSize

private enum class CreateSourceTab(val label: String) {
    FILES("Files"),
    IMAGES("Images"),
    WEB("Web")
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun CreatePdfScreen(
    settings: AppSettings,
    workspaceFiles: List<WorkspaceFile>,
    onImportFileUri: (Uri, (WorkspaceFile) -> Unit) -> Unit,
    onCreateFromImages: (
        imageUris: List<Uri>,
        pageSize: PageSizeOption,
        orientation: PageOrientation,
        compress: Boolean,
        password: String?,
        outputName: String,
        onSuccess: (WorkspaceFile) -> Unit
    ) -> Unit,
    onCreateFromFiles: (
        paths: List<String>,
        outputName: String,
        password: String?,
        onSuccess: (WorkspaceFile) -> Unit
    ) -> Unit,
    onCreateFromBitmaps: (
        bitmaps: List<Bitmap>,
        pageSize: PageSizeOption,
        orientation: PageOrientation,
        compress: Boolean,
        password: String?,
        outputName: String,
        onSuccess: (WorkspaceFile) -> Unit
    ) -> Unit,
    onCreated: (WorkspaceFile) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    var activeTab by remember { mutableStateOf(CreateSourceTab.IMAGES) }
    val selectedImages = remember { mutableStateListOf<Uri>() }
    val selectedFilePaths = remember { mutableStateListOf<String>() }

    var webUrlInput by remember { mutableStateOf("https://example.com") }
    var loadedWebUrl by remember { mutableStateOf<String?>(null) }
    var webPageLoading by remember { mutableStateOf(false) }
    var webPageReady by remember { mutableStateOf(false) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    var pageSize by remember(settings.defaultPageSize) { mutableStateOf(settings.defaultPageSize) }
    var pageSizeMenuOpen by remember { mutableStateOf(false) }
    var orientation by remember { mutableStateOf(PageOrientation.PORTRAIT) }
    var addPassword by remember { mutableStateOf(false) }
    var password by remember { mutableStateOf("") }
    var compressPdf by remember(settings.compressByDefault) { mutableStateOf(settings.compressByDefault) }
    var outputName by remember { mutableStateOf("Created_${System.currentTimeMillis() % 10000}.pdf") }
    var validationError by remember { mutableStateOf<String?>(null) }

    val multiImagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(20)
    ) { uris ->
        uris.forEach { uri ->
            if (!selectedImages.contains(uri)) selectedImages.add(uri)
        }
    }

    val importFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        uris.forEach { uri ->
            onImportFileUri(uri) { imported ->
                if (!selectedFilePaths.contains(imported.path)) {
                    selectedFilePaths.add(imported.path)
                }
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
                    .testTag("create_pdf_back")
            ) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
            }
            Text(
                text = "Create PDF",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground
            )
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (!validationError.isNullOrBlank()) {
                ErrorBanner(
                    message = validationError!!,
                    onDismiss = { validationError = null }
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CreateSourceTab.entries.forEach { tab ->
                    val selected = activeTab == tab
                    Surface(
                        onClick = { activeTab = tab },
                        modifier = Modifier
                            .weight(1f)
                            .height(42.dp)
                            .testTag("create_tab_${tab.name.lowercase()}"),
                        shape = RoundedCornerShape(12.dp),
                        color = if (selected) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(
                            1.dp,
                            if (selected) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.outlineVariant
                        )
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = tab.label,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (selected) MaterialTheme.colorScheme.onPrimary
                                else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }

            when (activeTab) {
                CreateSourceTab.IMAGES -> {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        val tiles = selectedImages.toList()
                        val rows = (tiles + listOf<Uri?>(null)).chunked(3)
                        rows.forEach { rowItems ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                rowItems.forEach { uri ->
                                    if (uri == null) {
                                        Surface(
                                            onClick = {
                                                multiImagePicker.launch(
                                                    PickVisualMediaRequest(
                                                        ActivityResultContracts.PickVisualMedia.ImageOnly
                                                    )
                                                )
                                            },
                                            modifier = Modifier
                                                .weight(1f)
                                                .aspectRatio(1f)
                                                .testTag("create_add_images_tile"),
                                            shape = RoundedCornerShape(14.dp),
                                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(
                                                    Icons.Rounded.Add,
                                                    contentDescription = "Add images",
                                                    modifier = Modifier.size(30.dp)
                                                )
                                            }
                                        }
                                    } else {
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .aspectRatio(1f)
                                                .clip(RoundedCornerShape(14.dp))
                                        ) {
                                            AsyncImage(
                                                model = uri,
                                                contentDescription = "Selected image",
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.fillMaxSize()
                                            )
                                            Surface(
                                                onClick = { selectedImages.remove(uri) },
                                                shape = CircleShape,
                                                color = Color.Black.copy(alpha = 0.65f),
                                                modifier = Modifier
                                                    .align(Alignment.TopEnd)
                                                    .padding(4.dp)
                                                    .size(22.dp)
                                            ) {
                                                Icon(
                                                    Icons.Rounded.Close,
                                                    contentDescription = "Remove image",
                                                    tint = Color.White,
                                                    modifier = Modifier.padding(3.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                                repeat(3 - rowItems.size) {
                                    Spacer(Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }

                CreateSourceTab.FILES -> {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                importFileLauncher.launch(arrayOf("application/pdf", "image/*", "text/plain"))
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Import Files from Device")
                        }
                        workspaceFiles.forEach { file ->
                            val checked = selectedFilePaths.contains(file.path)
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable {
                                        if (checked) selectedFilePaths.remove(file.path)
                                        else selectedFilePaths.add(file.path)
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
                                        Text(
                                            file.name,
                                            style = MaterialTheme.typography.bodyMedium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            formatFileSize(file.sizeBytes),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                CreateSourceTab.WEB -> {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = webUrlInput,
                                onValueChange = { webUrlInput = it },
                                label = { Text("Web URL") },
                                leadingIcon = { Icon(Icons.Rounded.Public, contentDescription = null) },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            Button(
                                onClick = {
                                    val normalized = webUrlInput.trim().let { raw ->
                                        if (raw.startsWith("http://") || raw.startsWith("https://")) raw
                                        else "https://$raw"
                                    }
                                    webUrlInput = normalized
                                    loadedWebUrl = normalized
                                    webPageReady = false
                                    webPageLoading = true
                                    validationError = null
                                },
                                modifier = Modifier.height(54.dp)
                            ) {
                                Text("Load")
                            }
                        }

                        if (loadedWebUrl != null) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(220.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(Color.White)
                            ) {
                                AndroidView(
                                    factory = { ctx ->
                                        WebView(ctx).apply {
                                            this.settings.javaScriptEnabled = true
                                            this.settings.loadWithOverviewMode = true
                                            this.settings.useWideViewPort = true
                                            webViewClient = object : WebViewClient() {
                                                override fun onPageFinished(view: WebView?, url: String?) {
                                                    webPageLoading = false
                                                    webPageReady = true
                                                }

                                                override fun onReceivedError(
                                                    view: WebView?,
                                                    request: WebResourceRequest?,
                                                    error: WebResourceError?
                                                ) {
                                                    if (request?.isForMainFrame == true) {
                                                        webPageLoading = false
                                                        validationError = "Failed to load webpage: ${error?.description ?: "Network error"}"
                                                    }
                                                }
                                            }
                                            webViewRef = this
                                        }
                                    },
                                    update = { view ->
                                        if (view.url != loadedWebUrl) {
                                            view.loadUrl(loadedWebUrl!!)
                                        }
                                    },
                                    modifier = Modifier.fillMaxSize()
                                )
                                if (webPageLoading) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .background(Color.White.copy(alpha = 0.7f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        CircularProgressIndicator()
                                    }
                                }
                            }
                        }
                    }
                }
            }

            OutlinedTextField(
                value = outputName,
                onValueChange = { outputName = it },
                label = { Text("Output File Name") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Page Size", style = MaterialTheme.typography.titleSmall)
                Box {
                    Surface(
                        onClick = { pageSizeMenuOpen = true },
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(pageSize.label, style = MaterialTheme.typography.labelLarge)
                            Spacer(Modifier.width(12.dp))
                            Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = null)
                        }
                    }
                    DropdownMenu(
                        expanded = pageSizeMenuOpen,
                        onDismissRequest = { pageSizeMenuOpen = false }
                    ) {
                        PageSizeOption.entries.forEach { option ->
                            DropdownMenuItem(
                                text = { Text(option.label) },
                                onClick = {
                                    pageSize = option
                                    pageSizeMenuOpen = false
                                }
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Orientation", style = MaterialTheme.typography.titleSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    PageOrientation.entries.forEach { option ->
                        val selected = orientation == option
                        Surface(
                            onClick = { orientation = option },
                            shape = RoundedCornerShape(12.dp),
                            color = if (selected) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(
                                1.5.dp,
                                if (selected) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.outlineVariant
                            )
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Icon(
                                    imageVector = if (option == PageOrientation.PORTRAIT) {
                                        Icons.Rounded.CropPortrait
                                    } else {
                                        Icons.Rounded.CropLandscape
                                    },
                                    contentDescription = option.label,
                                    tint = if (selected) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = option.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (selected) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(10.dp))
                    Text("Add Password", style = MaterialTheme.typography.titleSmall)
                }
                Switch(checked = addPassword, onCheckedChange = { addPassword = it })
            }

            if (addPassword) {
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("PDF Password (min 4 characters)") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Compress, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(10.dp))
                    Text("Compress PDF", style = MaterialTheme.typography.titleSmall)
                }
                Switch(checked = compressPdf, onCheckedChange = { compressPdf = it })
            }

            Spacer(Modifier.height(4.dp))
        }

        Button(
            onClick = {
                validationError = null
                val pwd = if (addPassword) password else null
                if (addPassword && password.length < 4) {
                    validationError = "Password must be at least 4 characters"
                    return@Button
                }
                if (outputName.isBlank()) {
                    validationError = "Enter an output file name"
                    return@Button
                }

                when (activeTab) {
                    CreateSourceTab.IMAGES -> {
                        if (selectedImages.isEmpty()) {
                            validationError = "Add at least one image first"
                            return@Button
                        }
                        onCreateFromImages(
                            selectedImages.toList(),
                            pageSize,
                            orientation,
                            compressPdf,
                            pwd,
                            outputName,
                            onCreated
                        )
                    }

                    CreateSourceTab.FILES -> {
                        if (selectedFilePaths.isEmpty()) {
                            validationError = "Select at least one file first"
                            return@Button
                        }
                        onCreateFromFiles(
                            selectedFilePaths.toList(),
                            outputName,
                            pwd,
                            onCreated
                        )
                    }

                    CreateSourceTab.WEB -> {
                        val wv = webViewRef
                        if (wv == null || !webPageReady) {
                            validationError = "Load a webpage first and wait for it to finish loading"
                            return@Button
                        }
                        val w = wv.width.coerceAtLeast(800)
                        val h = (wv.contentHeight * wv.scale).toInt().coerceIn(800, 4800)
                        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                        val canvas = Canvas(bmp)
                        wv.draw(canvas)
                        onCreateFromBitmaps(
                            listOf(bmp),
                            pageSize,
                            orientation,
                            compressPdf,
                            pwd,
                            outputName
                        ) { created ->
                            bmp.recycle()
                            onCreated(created)
                        }
                    }
                }
            },
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 12.dp)
                .height(52.dp)
                .testTag("create_pdf_submit_button")
        ) {
            Icon(Icons.Rounded.AutoAwesome, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("Create PDF")
        }
    }
}
