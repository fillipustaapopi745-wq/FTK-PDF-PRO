package com.example.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.WorkspacePremium
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.data.model.WorkspaceFile
import com.example.ui.screens.CreatePdfScreen
import com.example.ui.screens.DrawAnnotateScreen
import com.example.ui.screens.EditPdfScreen
import com.example.ui.screens.FilesScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.OcrScannerScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.TemplatesScreen
import com.example.ui.screens.ToolsScreen
import com.example.ui.screens.VoiceToTextScreen
import com.example.ui.theme.FtkPdfTheme

object AppRoutes {
    const val HOME = "home"
    const val FILES = "files"
    const val TOOLS = "tools"
    const val SUITE = "suite"
    const val SETTINGS = "settings"

    const val EDIT_PDF = "edit_pdf"
    const val DRAW_ANNOTATE = "draw_annotate"
    const val OCR_SCAN = "ocr_scan"
    const val VOICE_TO_TEXT = "voice_to_text"
    const val CREATE_PDF = "create_pdf"

    fun editPdfRoute(path: String? = null): String {
        val encoded = path?.let { Uri.encode(it) } ?: ""
        return "$EDIT_PDF?path=$encoded"
    }

    fun drawAnnotateRoute(path: String? = null): String {
        val encoded = path?.let { Uri.encode(it) } ?: ""
        return "$DRAW_ANNOTATE?path=$encoded"
    }
}

private data class BottomTab(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

private val BOTTOM_TABS = listOf(
    BottomTab(AppRoutes.HOME, "Home", Icons.Rounded.Home, Icons.Outlined.Home, "nav_home"),
    BottomTab(AppRoutes.FILES, "Files", Icons.Rounded.Folder, Icons.Outlined.Folder, "nav_files"),
    BottomTab(AppRoutes.TOOLS, "Tools", Icons.Rounded.Apps, Icons.Outlined.Apps, "nav_tools"),
    BottomTab(AppRoutes.SUITE, "Suite", Icons.Rounded.WorkspacePremium, Icons.Outlined.WorkspacePremium, "nav_suite"),
    BottomTab(AppRoutes.SETTINGS, "Settings", Icons.Rounded.Settings, Icons.Outlined.Settings, "nav_settings")
)

@Composable
fun FtkPdfApp(
    viewModel: MainViewModel = viewModel()
) {
    val context = LocalContext.current
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val uiState by viewModel.workspaceState.collectAsStateWithLifecycle()
    val filteredFiles by viewModel.filteredFiles.collectAsStateWithLifecycle()

    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination
    val currentRoute = currentDestination?.route

    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(uiState.statusMessage) {
        val msg = uiState.statusMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearMessages()
        }
    }

    val isTopLevelRoute = currentRoute in setOf(
        AppRoutes.HOME,
        AppRoutes.FILES,
        AppRoutes.TOOLS,
        AppRoutes.SUITE,
        AppRoutes.SETTINGS
    )

    fun switchTab(route: String) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    fun shareFile(file: WorkspaceFile) {
        val intent = viewModel.buildShareIntent(file) ?: return
        runCatching {
            context.startActivity(Intent.createChooser(intent, "Share ${file.name}"))
        }
    }

    FtkPdfTheme(themeMode = settings.themeMode) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useRail = maxWidth >= 600.dp

            Scaffold(
                modifier = Modifier.fillMaxSize(),
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                bottomBar = {
                    if (isTopLevelRoute && !useRail) {
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surface,
                            tonalElevation = 2.dp
                        ) {
                            BOTTOM_TABS.forEach { tab ->
                                val selected = currentDestination?.hierarchy?.any { it.route == tab.route } == true
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { switchTab(tab.route) },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = tab.label
                                        )
                                    },
                                    label = {
                                        Text(
                                            text = tab.label,
                                            maxLines = 1
                                        )
                                    },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = MaterialTheme.colorScheme.primary,
                                        selectedTextColor = MaterialTheme.colorScheme.primary,
                                        indicatorColor = MaterialTheme.colorScheme.primaryContainer
                                    ),
                                    modifier = Modifier.testTag(tab.testTag)
                                )
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    if (isTopLevelRoute && useRail) {
                        NavigationRail(
                            containerColor = MaterialTheme.colorScheme.surface,
                            modifier = Modifier.fillMaxHeight()
                        ) {
                            Spacer(Modifier.height(12.dp))
                            BOTTOM_TABS.forEach { tab ->
                                val selected = currentDestination?.hierarchy?.any { it.route == tab.route } == true
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { switchTab(tab.route) },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = tab.label
                                        )
                                    },
                                    label = { Text(tab.label) },
                                    modifier = Modifier.testTag(tab.testTag)
                                )
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        contentAlignment = Alignment.TopCenter
                    ) {
                        NavHost(
                            navController = navController,
                            startDestination = AppRoutes.HOME,
                            modifier = Modifier
                                .fillMaxSize()
                                .widthIn(max = 760.dp)
                        ) {
                            composable(AppRoutes.HOME) {
                                HomeScreen(
                                    uiState = uiState,
                                    onDismissError = viewModel::clearMessages,
                                    onOpenEditPdf = { file ->
                                        navController.navigate(AppRoutes.editPdfRoute(file?.path))
                                    },
                                    onOpenOcrScan = { navController.navigate(AppRoutes.OCR_SCAN) },
                                    onOpenVoiceToText = { navController.navigate(AppRoutes.VOICE_TO_TEXT) },
                                    onOpenDrawAnnotate = { file ->
                                        navController.navigate(AppRoutes.drawAnnotateRoute(file?.path))
                                    },
                                    onOpenCreatePdf = { navController.navigate(AppRoutes.CREATE_PDF) },
                                    onOpenMoreTools = { switchTab(AppRoutes.TOOLS) },
                                    onOpenAllFiles = { switchTab(AppRoutes.FILES) },
                                    onOpenTemplates = { switchTab(AppRoutes.SUITE) },
                                    onShareFile = ::shareFile,
                                    onRenameFile = viewModel::renameFile,
                                    onDeleteFile = viewModel::deleteFile
                                )
                            }

                            composable(AppRoutes.FILES) {
                                FilesScreen(
                                    uiState = uiState,
                                    filteredFiles = filteredFiles,
                                    onFilterChange = viewModel::setFilter,
                                    onSearchQueryChange = viewModel::setSearchQuery,
                                    onDismissError = viewModel::clearMessages,
                                    onImportUri = { uri -> viewModel.importFile(uri) },
                                    onRefresh = viewModel::refreshFiles,
                                    onOpenEditPdf = { file ->
                                        navController.navigate(AppRoutes.editPdfRoute(file.path))
                                    },
                                    onOpenDrawAnnotate = { file ->
                                        navController.navigate(AppRoutes.drawAnnotateRoute(file.path))
                                    },
                                    onShareFile = ::shareFile,
                                    onRenameFile = viewModel::renameFile,
                                    onDeleteFile = viewModel::deleteFile
                                )
                            }

                            composable(AppRoutes.TOOLS) {
                                ToolsScreen(
                                    uiState = uiState,
                                    onDismissError = viewModel::clearMessages,
                                    onImportUri = viewModel::importFile,
                                    onMergePdfs = viewModel::mergePdfs,
                                    onSplitPdf = viewModel::splitPdf,
                                    onCompressPdf = viewModel::compressPdf,
                                    onConvertPdf = viewModel::convertPdf,
                                    onProtectPdf = viewModel::protectPdf,
                                    onUnlockPdf = viewModel::unlockPdf,
                                    onOpenPdf = { file ->
                                        navController.navigate(AppRoutes.editPdfRoute(file.path))
                                    }
                                )
                            }

                            composable(AppRoutes.SUITE) {
                                TemplatesScreen(
                                    onCreateTemplate = { template ->
                                        viewModel.createTemplate(template) { created ->
                                            navController.navigate(AppRoutes.editPdfRoute(created.path))
                                        }
                                    },
                                    onOpenOcrScan = { navController.navigate(AppRoutes.OCR_SCAN) },
                                    onOpenVoiceToText = { navController.navigate(AppRoutes.VOICE_TO_TEXT) },
                                    onOpenCreatePdf = { navController.navigate(AppRoutes.CREATE_PDF) }
                                )
                            }

                            composable(AppRoutes.SETTINGS) {
                                SettingsScreen(
                                    settings = settings,
                                    onThemeModeChange = viewModel::setThemeMode,
                                    onDefaultPageSizeChange = viewModel::setDefaultPageSize,
                                    onCompressDefaultChange = viewModel::setCompressByDefault,
                                    onOcrAutoDetectChange = viewModel::setOcrAutoDetect,
                                    onOcrEditablePdfChange = viewModel::setOcrExtractEditablePdf,
                                    onOcrMultiLangChange = viewModel::setOcrMultiLanguage,
                                    onVoiceLanguageChange = viewModel::setVoiceLanguage,
                                    onClearCache = viewModel::clearTempCache
                                )
                            }

                            composable(
                                route = "${AppRoutes.EDIT_PDF}?path={path}",
                                arguments = listOf(
                                    navArgument("path") {
                                        type = NavType.StringType
                                        defaultValue = ""
                                    }
                                )
                            ) { backStackEntry ->
                                val encoded = backStackEntry.arguments?.getString("path").orEmpty()
                                val decoded = if (encoded.isNotBlank()) Uri.decode(encoded) else null
                                val target = decoded?.let { p -> uiState.files.firstOrNull { it.path == p } }
                                EditPdfScreen(
                                    initialFile = target,
                                    workspaceFiles = uiState.files,
                                    pdfEngine = viewModel.pdfEngine,
                                    onBack = { navController.popBackStack() },
                                    onOpenDraw = { file ->
                                        navController.navigate(AppRoutes.drawAnnotateRoute(file.path))
                                    },
                                    onShareFile = ::shareFile,
                                    onSaved = { updated ->
                                        viewModel.recordLog("Saved PDF Edits", updated.name)
                                        viewModel.refreshFiles()
                                    }
                                )
                            }

                            composable(
                                route = "${AppRoutes.DRAW_ANNOTATE}?path={path}",
                                arguments = listOf(
                                    navArgument("path") {
                                        type = NavType.StringType
                                        defaultValue = ""
                                    }
                                )
                            ) { backStackEntry ->
                                val encoded = backStackEntry.arguments?.getString("path").orEmpty()
                                val decoded = if (encoded.isNotBlank()) Uri.decode(encoded) else null
                                val target = decoded?.let { p -> uiState.files.firstOrNull { it.path == p } }
                                DrawAnnotateScreen(
                                    initialFile = target,
                                    pdfEngine = viewModel.pdfEngine,
                                    onBack = { navController.popBackStack() },
                                    onSaved = { saved ->
                                        viewModel.recordLog("Saved Ink Annotations", saved.name)
                                        viewModel.refreshFiles()
                                    }
                                )
                            }

                            composable(AppRoutes.OCR_SCAN) {
                                OcrScannerScreen(
                                    settings = settings,
                                    ocrService = viewModel.ocrService,
                                    onAutoDetectChange = viewModel::setOcrAutoDetect,
                                    onEditablePdfChange = viewModel::setOcrExtractEditablePdf,
                                    onMultiLangChange = viewModel::setOcrMultiLanguage,
                                    onExportPdf = { title, body, onSuccess ->
                                        viewModel.createFromText(
                                            title = title,
                                            body = body,
                                            outputName = "OCR_Scan_${System.currentTimeMillis() % 10000}.pdf",
                                            onSuccess = onSuccess
                                        )
                                    },
                                    onOpenSettingsTab = { switchTab(AppRoutes.SETTINGS) },
                                    onOpenPdf = { created ->
                                        navController.navigate(AppRoutes.editPdfRoute(created.path))
                                    },
                                    onBack = { navController.popBackStack() }
                                )
                            }

                            composable(AppRoutes.VOICE_TO_TEXT) {
                                VoiceToTextScreen(
                                    controller = viewModel.speechController,
                                    languageCode = settings.voiceLanguageCode,
                                    onLanguageChange = viewModel::setVoiceLanguage,
                                    onExportPdf = { title, body, onSuccess ->
                                        viewModel.createFromText(
                                            title = title,
                                            body = body,
                                            outputName = "Voice_Note_${System.currentTimeMillis() % 10000}.pdf",
                                            onSuccess = onSuccess
                                        )
                                    },
                                    onOpenPdf = { created ->
                                        navController.navigate(AppRoutes.editPdfRoute(created.path))
                                    },
                                    onBack = { navController.popBackStack() }
                                )
                            }

                            composable(AppRoutes.CREATE_PDF) {
                                CreatePdfScreen(
                                    settings = settings,
                                    workspaceFiles = uiState.files,
                                    onImportFileUri = viewModel::importFile,
                                    onCreateFromImages = viewModel::createFromImages,
                                    onCreateFromFiles = viewModel::createFromFiles,
                                    onCreateFromBitmaps = viewModel::createFromBitmaps,
                                    onCreated = { created ->
                                        navController.navigate(AppRoutes.editPdfRoute(created.path)) {
                                            popUpTo(AppRoutes.CREATE_PDF) { inclusive = true }
                                        }
                                    },
                                    onBack = { navController.popBackStack() }
                                )
                            }
                        }
                    }
                }
            }

            if (uiState.isBusy) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.45f)),
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surface,
                        tonalElevation = 6.dp
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 28.dp, vertical = 22.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(32.dp))
                            Text(
                                text = uiState.busyMessage ?: "Processing...",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        }
    }
}
