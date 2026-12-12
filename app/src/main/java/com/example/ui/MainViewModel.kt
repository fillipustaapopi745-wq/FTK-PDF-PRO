package com.example.ui

import android.app.Application
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.ActivityLogEntry
import com.example.data.model.AppSettings
import com.example.data.model.ConvertFormat
import com.example.data.model.DocumentTemplate
import com.example.data.model.FileCategory
import com.example.data.model.FileFilter
import com.example.data.model.InkStroke
import com.example.data.model.PageOrientation
import com.example.data.model.PageSizeOption
import com.example.data.model.PdfEditAnnotation
import com.example.data.model.StorageStats
import com.example.data.model.ThemeMode
import com.example.data.model.WorkspaceFile
import com.example.data.ocr.OcrService
import com.example.data.pdf.PdfEngine
import com.example.data.preferences.SettingsRepository
import com.example.data.voice.SpeechCaptureController
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

data class WorkspaceUiState(
    val files: List<WorkspaceFile> = emptyList(),
    val storageStats: StorageStats = StorageStats(0L, 0L, 10L * 1024 * 1024 * 1024, 0, 0, 0, 0),
    val filter: FileFilter = FileFilter.ALL,
    val searchQuery: String = "",
    val isLoading: Boolean = false,
    val isBusy: Boolean = false,
    val busyMessage: String? = null,
    val errorMessage: String? = null,
    val statusMessage: String? = null,
    val activityLog: List<ActivityLogEntry> = emptyList()
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    val pdfEngine = PdfEngine(application.applicationContext)
    val ocrService = OcrService(application.applicationContext)
    val settingsRepository = SettingsRepository(application.applicationContext)
    val speechController = SpeechCaptureController(application.applicationContext)

    val settings: StateFlow<AppSettings> = settingsRepository.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AppSettings())

    private val _workspaceState = MutableStateFlow(WorkspaceUiState(isLoading = true))
    val workspaceState: StateFlow<WorkspaceUiState> = _workspaceState.asStateFlow()

    val filteredFiles: StateFlow<List<WorkspaceFile>> = combine(_workspaceState) { states ->
        val state = states[0]
        state.files.filter { file ->
            val matchesFilter = when (state.filter) {
                FileFilter.ALL -> true
                FileFilter.PDF -> file.category == FileCategory.PDF
                FileFilter.IMAGES -> file.category == FileCategory.IMAGE
                FileFilter.OTHERS -> file.category == FileCategory.OTHER
            }
            val matchesQuery = state.searchQuery.isBlank() ||
                file.name.contains(state.searchQuery, ignoreCase = true)
            matchesFilter && matchesQuery
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    init {
        viewModelScope.launch {
            pdfEngine.ensureWorkspaceInitialized()
            refreshFiles()
        }
    }

    fun refreshFiles() {
        viewModelScope.launch {
            _workspaceState.update { it.copy(isLoading = true) }
            pdfEngine.listWorkspaceFiles()
                .onSuccess { (items, stats) ->
                    _workspaceState.update {
                        it.copy(
                            files = items,
                            storageStats = stats,
                            isLoading = false
                        )
                    }
                }
                .onFailure { err ->
                    _workspaceState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = err.message ?: "Unable to read workspace files"
                        )
                    }
                }
        }
    }

    fun setFilter(filter: FileFilter) {
        _workspaceState.update { it.copy(filter = filter) }
    }

    fun setSearchQuery(query: String) {
        _workspaceState.update { it.copy(searchQuery = query) }
    }

    fun clearMessages() {
        _workspaceState.update { it.copy(errorMessage = null, statusMessage = null) }
    }

    fun importFile(uri: Uri, onImported: ((WorkspaceFile) -> Unit)? = null) {
        viewModelScope.launch {
            setBusy("Importing file...")
            pdfEngine.importFromUri(uri)
                .onSuccess { imported ->
                    recordLog("Imported File", imported.name)
                    refreshFiles()
                    _workspaceState.update {
                        it.copy(isBusy = false, busyMessage = null, statusMessage = "Imported ${imported.name}")
                    }
                    onImported?.invoke(imported)
                }
                .onFailure { err ->
                    failAction("Import failed", err)
                }
        }
    }

    fun renameFile(file: WorkspaceFile, newName: String) {
        viewModelScope.launch {
            setBusy("Renaming...")
            pdfEngine.renameFile(File(file.path), newName)
                .onSuccess { renamed ->
                    recordLog("Renamed File", "${file.name} -> ${renamed.name}")
                    refreshFiles()
                    _workspaceState.update {
                        it.copy(isBusy = false, busyMessage = null, statusMessage = "Renamed to ${renamed.name}")
                    }
                }
                .onFailure { err -> failAction("Rename failed", err) }
        }
    }

    fun deleteFile(file: WorkspaceFile) {
        viewModelScope.launch {
            setBusy("Deleting...")
            pdfEngine.deleteFile(File(file.path))
                .onSuccess {
                    recordLog("Deleted File", file.name)
                    refreshFiles()
                    _workspaceState.update {
                        it.copy(isBusy = false, busyMessage = null, statusMessage = "Deleted ${file.name}")
                    }
                }
                .onFailure { err -> failAction("Delete failed", err) }
        }
    }

    fun mergePdfs(paths: List<String>, outputName: String, onSuccess: (WorkspaceFile) -> Unit) {
        viewModelScope.launch {
            setBusy("Merging ${paths.size} PDFs...")
            pdfEngine.mergePdfs(paths.map { File(it) }, outputName)
                .onSuccess { merged ->
                    recordLog("Merged PDF", "${merged.name} (${merged.pageCount} pages)")
                    refreshFiles()
                    _workspaceState.update {
                        it.copy(isBusy = false, busyMessage = null, statusMessage = "Created ${merged.name}")
                    }
                    onSuccess(merged)
                }
                .onFailure { err -> failAction("Merge failed", err) }
        }
    }

    fun splitPdf(file: WorkspaceFile, rangeSpec: String, password: String?, onSuccess: (List<WorkspaceFile>) -> Unit) {
        viewModelScope.launch {
            setBusy("Splitting ${file.name}...")
            pdfEngine.splitPdf(File(file.path), rangeSpec, password)
                .onSuccess { parts ->
                    recordLog("Split PDF", "${file.name} into ${parts.size} file(s)")
                    refreshFiles()
                    _workspaceState.update {
                        it.copy(
                            isBusy = false,
                            busyMessage = null,
                            statusMessage = "Split into ${parts.size} PDF file(s)"
                        )
                    }
                    onSuccess(parts)
                }
                .onFailure { err -> failAction("Split failed", err) }
        }
    }

    fun compressPdf(file: WorkspaceFile, qualityPercent: Int, password: String?, onSuccess: (WorkspaceFile, Long) -> Unit) {
        viewModelScope.launch {
            setBusy("Compressing ${file.name}...")
            pdfEngine.compressPdf(File(file.path), qualityPercent, password)
                .onSuccess { (compressed, savedBytes) ->
                    val note = if (savedBytes > 0) {
                        "Saved ${com.example.ui.components.formatFileSize(savedBytes)}"
                    } else {
                        "Already optimized"
                    }
                    recordLog("Compressed PDF", "${compressed.name} ($note)")
                    refreshFiles()
                    _workspaceState.update {
                        it.copy(
                            isBusy = false,
                            busyMessage = null,
                            statusMessage = "Compressed ${compressed.name}: $note"
                        )
                    }
                    onSuccess(compressed, savedBytes)
                }
                .onFailure { err -> failAction("Compression failed", err) }
        }
    }

    fun convertPdf(file: WorkspaceFile, format: ConvertFormat, password: String?, onSuccess: (List<WorkspaceFile>) -> Unit) {
        viewModelScope.launch {
            setBusy("Converting to ${format.label}...")
            pdfEngine.convertPdf(File(file.path), format, password)
                .onSuccess { outputs ->
                    recordLog("Converted PDF", "${file.name} -> ${outputs.size} ${format.extension} file(s)")
                    refreshFiles()
                    _workspaceState.update {
                        it.copy(
                            isBusy = false,
                            busyMessage = null,
                            statusMessage = "Created ${outputs.size} ${format.extension.uppercase()} file(s)"
                        )
                    }
                    onSuccess(outputs)
                }
                .onFailure { err -> failAction("Conversion failed", err) }
        }
    }

    fun protectPdf(file: WorkspaceFile, password: String, onSuccess: (WorkspaceFile) -> Unit) {
        viewModelScope.launch {
            setBusy("Encrypting ${file.name}...")
            pdfEngine.protectPdf(File(file.path), password)
                .onSuccess { protected ->
                    recordLog("Protected PDF", protected.name)
                    refreshFiles()
                    _workspaceState.update {
                        it.copy(isBusy = false, busyMessage = null, statusMessage = "Locked ${protected.name}")
                    }
                    onSuccess(protected)
                }
                .onFailure { err -> failAction("Protection failed", err) }
        }
    }

    fun unlockPdf(file: WorkspaceFile, password: String, onSuccess: (WorkspaceFile) -> Unit) {
        viewModelScope.launch {
            setBusy("Unlocking ${file.name}...")
            pdfEngine.unlockPdf(File(file.path), password)
                .onSuccess { unlocked ->
                    recordLog("Unlocked PDF", unlocked.name)
                    refreshFiles()
                    _workspaceState.update {
                        it.copy(isBusy = false, busyMessage = null, statusMessage = "Unlocked ${unlocked.name}")
                    }
                    onSuccess(unlocked)
                }
                .onFailure { err -> failAction("Unlock failed", err) }
        }
    }

    fun createFromImages(
        imageUris: List<Uri>,
        pageSize: PageSizeOption,
        orientation: PageOrientation,
        compress: Boolean,
        password: String?,
        outputName: String,
        onSuccess: (WorkspaceFile) -> Unit
    ) {
        viewModelScope.launch {
            setBusy("Creating PDF from ${imageUris.size} image(s)...")
            pdfEngine.createPdfFromImages(imageUris, pageSize, orientation, compress, password, outputName)
                .onSuccess { created ->
                    recordLog("Created PDF", "${created.name} from images")
                    refreshFiles()
                    _workspaceState.update {
                        it.copy(isBusy = false, busyMessage = null, statusMessage = "Created ${created.name}")
                    }
                    onSuccess(created)
                }
                .onFailure { err -> failAction("Create PDF failed", err) }
        }
    }

    fun createFromFiles(
        paths: List<String>,
        outputName: String,
        password: String?,
        onSuccess: (WorkspaceFile) -> Unit
    ) {
        viewModelScope.launch {
            setBusy("Combining ${paths.size} file(s)...")
            pdfEngine.createPdfFromFiles(paths.map { File(it) }, outputName, password)
                .onSuccess { created ->
                    recordLog("Created PDF", "${created.name} from files")
                    refreshFiles()
                    _workspaceState.update {
                        it.copy(isBusy = false, busyMessage = null, statusMessage = "Created ${created.name}")
                    }
                    onSuccess(created)
                }
                .onFailure { err -> failAction("Create PDF failed", err) }
        }
    }

    fun createFromBitmaps(
        bitmaps: List<Bitmap>,
        pageSize: PageSizeOption,
        orientation: PageOrientation,
        compress: Boolean,
        password: String?,
        outputName: String,
        onSuccess: (WorkspaceFile) -> Unit
    ) {
        viewModelScope.launch {
            setBusy("Generating PDF...")
            pdfEngine.createPdfFromBitmaps(bitmaps, pageSize, orientation, compress, password, outputName)
                .onSuccess { created ->
                    recordLog("Created Web PDF", created.name)
                    refreshFiles()
                    _workspaceState.update {
                        it.copy(isBusy = false, busyMessage = null, statusMessage = "Created ${created.name}")
                    }
                    onSuccess(created)
                }
                .onFailure { err -> failAction("Web PDF failed", err) }
        }
    }

    fun createFromText(
        title: String,
        body: String,
        outputName: String,
        onSuccess: (WorkspaceFile) -> Unit
    ) {
        viewModelScope.launch {
            setBusy("Generating editable PDF...")
            pdfEngine.createPdfFromText(
                title = title,
                body = body,
                pageSize = settings.value.defaultPageSize,
                compress = settings.value.compressByDefault,
                outputName = outputName
            )
                .onSuccess { created ->
                    recordLog("Saved Editable PDF", created.name)
                    refreshFiles()
                    _workspaceState.update {
                        it.copy(isBusy = false, busyMessage = null, statusMessage = "Saved ${created.name}")
                    }
                    onSuccess(created)
                }
                .onFailure { err -> failAction("Export failed", err) }
        }
    }

    fun createTemplate(template: DocumentTemplate, onSuccess: (WorkspaceFile) -> Unit) {
        viewModelScope.launch {
            setBusy("Creating ${template.title}...")
            pdfEngine.createTemplatePdf(template)
                .onSuccess { created ->
                    recordLog("Created Template", created.name)
                    refreshFiles()
                    _workspaceState.update {
                        it.copy(isBusy = false, busyMessage = null, statusMessage = "Created ${created.name}")
                    }
                    onSuccess(created)
                }
                .onFailure { err -> failAction("Template creation failed", err) }
        }
    }

    fun saveAnnotations(
        file: File,
        annotations: Map<Int, List<PdfEditAnnotation>>,
        strokes: Map<Int, List<InkStroke>>,
        password: String?,
        onSuccess: (WorkspaceFile) -> Unit
    ) {
        viewModelScope.launch {
            setBusy("Saving PDF changes...")
            pdfEngine.saveEditedPdf(file, annotations, strokes, null, password)
                .onSuccess { updated ->
                    recordLog("Saved PDF Edits", updated.name)
                    refreshFiles()
                    _workspaceState.update {
                        it.copy(isBusy = false, busyMessage = null, statusMessage = "Saved ${updated.name}")
                    }
                    onSuccess(updated)
                }
                .onFailure { err -> failAction("Save PDF failed", err) }
        }
    }

    fun createBlankDrawingPdf(
        strokes: Map<Int, List<InkStroke>>,
        onSuccess: (WorkspaceFile) -> Unit
    ) {
        viewModelScope.launch {
            setBusy("Saving annotated PDF...")
            pdfEngine.createTemplatePdf(DocumentTemplate.BLANK_GRID, "Sketch_${System.currentTimeMillis()}.pdf")
                .onSuccess { blank ->
                    pdfEngine.saveEditedPdf(File(blank.path), emptyMap(), strokes, blank.name, null)
                        .onSuccess { saved ->
                            recordLog("Saved Drawing", saved.name)
                            refreshFiles()
                            _workspaceState.update {
                                it.copy(isBusy = false, busyMessage = null, statusMessage = "Saved ${saved.name}")
                            }
                            onSuccess(saved)
                        }
                        .onFailure { err -> failAction("Save drawing failed", err) }
                }
                .onFailure { err -> failAction("Save drawing failed", err) }
        }
    }

    fun buildShareIntent(file: WorkspaceFile): Intent? {
        return pdfEngine.getShareIntent(File(file.path))
            .onFailure { err -> failAction("Share failed", err) }
            .getOrNull()
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { settingsRepository.setThemeMode(mode) }
    }

    fun setDefaultPageSize(size: PageSizeOption) {
        viewModelScope.launch { settingsRepository.setDefaultPageSize(size) }
    }

    fun setCompressByDefault(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setCompressByDefault(enabled) }
    }

    fun setOcrAutoDetect(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setOcrAutoDetect(enabled) }
    }

    fun setOcrExtractEditablePdf(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setOcrExtractEditablePdf(enabled) }
    }

    fun setOcrMultiLanguage(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setOcrMultiLanguage(enabled) }
    }

    fun setVoiceLanguage(code: String) {
        viewModelScope.launch { settingsRepository.setVoiceLanguage(code) }
    }

    fun clearTempCache() {
        viewModelScope.launch {
            pdfEngine.clearTempCache()
                .onSuccess { freed ->
                    _workspaceState.update {
                        it.copy(
                            statusMessage = "Cleared ${com.example.ui.components.formatFileSize(freed)} of cache"
                        )
                    }
                }
                .onFailure { err -> failAction("Cache cleanup failed", err) }
        }
    }

    private fun setBusy(message: String) {
        _workspaceState.update { it.copy(isBusy = true, busyMessage = message, errorMessage = null) }
    }

    private fun failAction(title: String, err: Throwable) {
        val msg = err.message?.takeIf { it.isNotBlank() } ?: "Unexpected error"
        recordLog(title, msg, isError = true)
        _workspaceState.update {
            it.copy(
                isBusy = false,
                busyMessage = null,
                errorMessage = "$title: $msg"
            )
        }
    }

    fun recordLog(title: String, detail: String, isError: Boolean = false) {
        val entry = ActivityLogEntry(
            id = System.nanoTime(),
            title = title,
            detail = detail,
            timestampMs = System.currentTimeMillis(),
            isError = isError
        )
        _workspaceState.update { state ->
            state.copy(activityLog = (listOf(entry) + state.activityLog).take(30))
        }
    }

    override fun onCleared() {
        super.onCleared()
        speechController.release()
    }
}
