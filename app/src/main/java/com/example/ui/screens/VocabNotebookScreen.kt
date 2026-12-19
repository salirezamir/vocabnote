package com.example.ui.screens

import android.content.res.Configuration
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material.icons.outlined.TableChart
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.export.NotebookExportPrintService
import com.example.data.model.MasteryStatus
import com.example.data.model.Notebook
import com.example.data.model.SrsState
import com.example.data.model.TableColumn
import com.example.data.model.VocabEntry
import com.example.data.model.VocabWordUniqueness
import com.example.ui.auth.onGoogleSignInClicked
import com.example.ui.auth.signOutUser
import com.example.ui.components.ColumnVisibilityDialog
import com.example.ui.components.EntryEditorDialog
import com.example.ui.components.FlashcardStudyStudio
import com.example.ui.components.LdoceMicroBadge
import com.example.ui.components.LoadingNotebookSkeleton
import com.example.ui.components.MasteryProgressBar
import com.example.ui.components.MinimalSearchAndFilterHeader
import com.example.ui.components.NotebookNameDialog
import com.example.ui.components.NotebooksSidebarContent
import com.example.ui.components.QuickAddWordBottomSheet
import com.example.ui.components.SettingsDialog
import com.example.ui.components.SyncModeStatusPill
import com.example.ui.components.VocabBottomBar
import com.example.ui.components.VocabLandscapeNavRail
import com.example.ui.components.VocabularyCardList
import com.example.ui.components.VocabularyNotebookTable
import com.example.ui.components.WordDetailBottomSheet
import com.example.ui.components.WorkspaceSyncStatusDialog
import com.example.ui.theme.NewsreaderFontFamily
import com.example.ui.viewmodel.NotebookViewMode
import com.example.ui.viewmodel.VocabNotebookViewModel
import com.example.ui.viewmodel.VocabUiState
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun VocabNotebookScreen(
    viewModel: VocabNotebookViewModel,
    userEmail: String?,
    isOfflineMode: Boolean = false,
    onSignedIn: () -> Unit = {},
    onSignedOut: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val snackbarHostState = remember { SnackbarHostState() }
    val drawerState = rememberDrawerState(DrawerValue.Closed)

    var showSettings by rememberSaveable { mutableStateOf(false) }
    var showQuickAddSheet by rememberSaveable { mutableStateOf(false) }
    var showColumnVisibility by remember { mutableStateOf(false) }
    var showCreateNotebook by remember { mutableStateOf(false) }
    var renamingNotebook by remember { mutableStateOf<Notebook?>(null) }
    var deletingNotebook by remember { mutableStateOf<Notebook?>(null) }
    var editingEntry by remember { mutableStateOf<VocabEntry?>(null) }
    var detailEntryId by rememberSaveable { mutableStateOf<String?>(null) }
    var showSyncStatusDialog by remember { mutableStateOf(false) }
    var showClearConfirm by remember { mutableStateOf(false) }
    var showResetConfirm by remember { mutableStateOf(false) }
    var showRemoveLongmanConfirm by remember { mutableStateOf(false) }
    var showLandscapeSearch by rememberSaveable { mutableStateOf(false) }
    var isSigningInToCloud by remember { mutableStateOf(false) }

    val isLongmanActive = uiState.settings.useLongmanOfflineDb && uiState.longmanImportState.isInstalled
    val detailEntry = remember(detailEntryId, uiState.allEntries) {
        detailEntryId?.let { id -> uiState.allEntries.firstOrNull { it.id == id } }
    }
    val existingWordIndex = remember(uiState.allEntries, uiState.notebooks) {
        VocabWordUniqueness.buildDuplicateIndex(uiState.allEntries, uiState.notebooks)
    }

    val masteryCounts = remember(uiState.notebookScopedEntries) {
        MasteryStatus.entries.associateWith { st ->
            uiState.notebookScopedEntries.count { it.parsedMastery == st }
        }
    }

    // SAF zero-permission launchers for CSV / JSON export & import
    val exportCsvLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/csv")
    ) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(viewModel.buildCurrentNotebookCsv().toByteArray(Charsets.UTF_8))
                }
            }.onSuccess {
                viewModel.postMessage("Exported notebook as CSV.")
            }.onFailure { err ->
                viewModel.postMessage("CSV export failed: ${err.localizedMessage}")
            }
        }
    }

    val exportJsonLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(viewModel.buildFullBackupJson().toByteArray(Charsets.UTF_8))
                }
            }.onSuccess {
                viewModel.postMessage("Exported full JSON backup.")
            }.onFailure { err ->
                viewModel.postMessage("JSON export failed: ${err.localizedMessage}")
            }
        }
    }

    val importFileLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                val fileName = resolveFileName(context, uri)
                val content = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }.orEmpty()
                viewModel.importFromContent(content, fileName)
            }.onFailure { err ->
                viewModel.postMessage("Could not read file: ${err.localizedMessage}")
            }
        }
    }

    val importLongmanDbLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            val fileName = resolveFileName(context, uri).ifBlank { "ldoce_sqlite" }
            viewModel.importLongmanDatabase(uri, fileName)
        }
    }

    LaunchedEffect(uiState.snackbarMessage) {
        val msg = uiState.snackbarMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearSnackbar()
        }
    }

    val triggerPrint = {
        val title = if (uiState.showAllNotebooks) {
            "All Vocabulary Notebooks"
        } else {
            uiState.activeNotebook?.name ?: "Vocabulary Notebook"
        }
        NotebookExportPrintService.printNotebookAsPdf(context, title, uiState.filteredEntries)
    }

    val triggerExportCsv = {
        val safeName = (uiState.activeNotebook?.name ?: "vocabulary_notebook")
            .lowercase().replace(Regex("[^a-z0-9]+"), "_")
        exportCsvLauncher.launch("${safeName}.csv")
    }

    val triggerExportJson = {
        exportJsonLauncher.launch("vocabulary_notebooks_backup.json")
    }

    val triggerImport = {
        importFileLauncher.launch(arrayOf("application/json", "text/csv", "text/comma-separated-values", "text/plain", "*/*"))
    }

    val triggerImportLongmanDb = {
        importLongmanDbLauncher.launch(
            arrayOf(
                "application/octet-stream",
                "application/x-sqlite3",
                "application/vnd.sqlite3",
                "application/x-xz",
                "application/gzip",
                "application/zip",
                "*/*"
            )
        )
    }

    val triggerSignInToCloud = {
        if (!isSigningInToCloud) {
            isSigningInToCloud = true
            onGoogleSignInClicked(
                context = context,
                credentialManager = credentialManager,
                onAuthSuccess = {
                    isSigningInToCloud = false
                    showSettings = false
                    onSignedIn()
                },
                onAuthError = { msg ->
                    isSigningInToCloud = false
                    viewModel.postMessage(msg)
                },
                scope = scope,
                onAuthCancelled = {
                    isSigningInToCloud = false
                }
            )
        }
    }

    val triggerSignOut = {
        signOutUser(credentialManager, scope, onSignOutComplete = onSignedOut)
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // Observe binary IME visibility (not pixel-by-pixel height) so keyboard open/close never recomposes every frame.
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val configuration = LocalConfiguration.current
            val isImeVisible = WindowInsets.isImeVisible
            val isCompactLandscape =
                (configuration.orientation == Configuration.ORIENTATION_LANDSCAPE || maxWidth > 640.dp) &&
                    maxHeight < 560.dp
            val canQuickAdd = uiState.activeNotebook != null
            val isStudyMode = uiState.viewMode == NotebookViewMode.FLASHCARD

            ModalNavigationDrawer(
                drawerState = drawerState,
                drawerContent = {
                    ModalDrawerSheet(
                        drawerContainerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.width(304.dp)
                    ) {
                        NotebooksSidebarContent(
                            notebooks = uiState.notebooks,
                            allEntries = uiState.allEntries,
                            selectedNotebookId = uiState.selectedNotebookId,
                            showAllNotebooks = uiState.showAllNotebooks,
                            userEmail = userEmail,
                            isOfflineMode = isOfflineMode,
                            isSigningIn = isSigningInToCloud,
                            onSelectNotebook = { id ->
                                viewModel.selectNotebook(id)
                                scope.launch { drawerState.close() }
                            },
                            onSelectAllNotebooks = {
                                viewModel.selectAllNotebooks()
                                scope.launch { drawerState.close() }
                            },
                            onCreateNotebookClick = {
                                showCreateNotebook = true
                                scope.launch { drawerState.close() }
                            },
                            onRenameNotebookClick = { nb ->
                                renamingNotebook = nb
                                scope.launch { drawerState.close() }
                            },
                            onDeleteNotebookClick = { nb ->
                                deletingNotebook = nb
                                scope.launch { drawerState.close() }
                            },
                            onOpenSettingsClick = {
                                scope.launch { drawerState.close() }
                                showSettings = true
                            },
                            onSignInToSyncClick = {
                                scope.launch { drawerState.close() }
                                triggerSignInToCloud()
                            },
                            onSignOutClick = {
                                scope.launch { drawerState.close() }
                                triggerSignOut()
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            ) {
                Scaffold(
                    contentWindowInsets = WindowInsets.safeDrawing,
                    snackbarHost = { SnackbarHost(snackbarHostState) },
                    containerColor = MaterialTheme.colorScheme.background,
                    topBar = {
                        if (isCompactLandscape) {
                            CompactLandscapeToolbar(
                                uiState = uiState,
                                isOfflineMode = isOfflineMode,
                                isLongmanActive = isLongmanActive,
                                onOpenDrawer = { scope.launch { drawerState.open() } },
                                onRenameNotebook = { uiState.activeNotebook?.let { renamingNotebook = it } },
                                onSyncStatusClick = { showSyncStatusDialog = true },
                                onShowColumnVisibility = { showColumnVisibility = true }
                            )
                        } else {
                            MinimalPortraitTopBar(
                                uiState = uiState,
                                isOfflineMode = isOfflineMode,
                                isLongmanActive = isLongmanActive,
                                onOpenDrawer = { scope.launch { drawerState.open() } },
                                onRenameNotebook = { uiState.activeNotebook?.let { renamingNotebook = it } },
                                onSyncStatusClick = { showSyncStatusDialog = true },
                                onShowColumnVisibility = { showColumnVisibility = true }
                            )
                        }
                    },
                    bottomBar = {
                        if (!isCompactLandscape) {
                            AnimatedVisibility(
                                visible = !isImeVisible,
                                enter = fadeIn(tween(120, easing = FastOutSlowInEasing)) +
                                    expandVertically(tween(130, easing = FastOutSlowInEasing)),
                                exit = fadeOut(tween(80, easing = FastOutLinearInEasing)) +
                                    shrinkVertically(tween(100, easing = FastOutLinearInEasing))
                            ) {
                                VocabBottomBar(
                                    currentMode = uiState.viewMode,
                                    canQuickAdd = canQuickAdd,
                                    onSelectMode = { viewModel.setViewMode(it) },
                                    onQuickAddClick = { showQuickAddSheet = true }
                                )
                            }
                        }
                    }
                ) { innerPadding ->
                    val contentModifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .consumeWindowInsets(innerPadding)

                    if (isCompactLandscape) {
                        Row(modifier = contentModifier) {
                            VocabLandscapeNavRail(
                                currentMode = uiState.viewMode,
                                canQuickAdd = canQuickAdd,
                                isSearchOpen = showLandscapeSearch,
                                showSearchToggle = !isStudyMode,
                                onSelectMode = { viewModel.setViewMode(it) },
                                onQuickAddClick = { showQuickAddSheet = true },
                                onToggleSearch = { showLandscapeSearch = !showLandscapeSearch }
                            )
                            NotebookWorkspaceBody(
                                uiState = uiState,
                                masteryCounts = masteryCounts,
                                isOfflineMode = isOfflineMode,
                                isLongmanActive = isLongmanActive,
                                isCompactLandscape = true,
                                isImeVisible = isImeVisible,
                                showLandscapeSearch = showLandscapeSearch,
                                onCloseLandscapeSearch = { showLandscapeSearch = false },
                                onOpenQuickAdd = { showQuickAddSheet = true },
                                onSearchChange = { viewModel.updateSearchQuery(it) },
                                onMasteryFilterChange = { viewModel.setMasteryFilter(it) },
                                onViewModeChange = { viewModel.setViewMode(it) },
                                onOpenWordDetail = { detailEntryId = it.id },
                                onToggleRevealCell = { id, col -> viewModel.toggleRevealCell(id, col) },
                                onClearHiddenColumns = { viewModel.clearHiddenColumns() },
                                onUpdateEntry = { viewModel.updateEntry(it) },
                                onAutoFillEntry = { viewModel.autoFillEntry(it, forceAi = false) },
                                onSpeakWord = { viewModel.speakWord(it) },
                                onSpeakExample = { viewModel.speakExample(it) },
                                onCycleMastery = { viewModel.cycleMastery(it) },
                                onRecordStudyReview = { entry, srs -> viewModel.recordStudyReview(entry, srs) },
                                onOpenStudySettings = { showSettings = true },
                                onDeleteEntry = { viewModel.deleteEntry(it) },
                                onLoadSampleWords = { viewModel.loadSampleWordsIntoCurrentNotebook() },
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxSize()
                            )
                        }
                    } else {
                        NotebookWorkspaceBody(
                            uiState = uiState,
                            masteryCounts = masteryCounts,
                            isOfflineMode = isOfflineMode,
                            isLongmanActive = isLongmanActive,
                            isCompactLandscape = false,
                            isImeVisible = isImeVisible,
                            showLandscapeSearch = false,
                            onCloseLandscapeSearch = {},
                            onOpenQuickAdd = { showQuickAddSheet = true },
                            onSearchChange = { viewModel.updateSearchQuery(it) },
                            onMasteryFilterChange = { viewModel.setMasteryFilter(it) },
                            onViewModeChange = { viewModel.setViewMode(it) },
                            onOpenWordDetail = { detailEntryId = it.id },
                            onToggleRevealCell = { id, col -> viewModel.toggleRevealCell(id, col) },
                            onClearHiddenColumns = { viewModel.clearHiddenColumns() },
                            onUpdateEntry = { viewModel.updateEntry(it) },
                            onAutoFillEntry = { viewModel.autoFillEntry(it, forceAi = false) },
                            onSpeakWord = { viewModel.speakWord(it) },
                            onSpeakExample = { viewModel.speakExample(it) },
                            onCycleMastery = { viewModel.cycleMastery(it) },
                            onRecordStudyReview = { entry, srs -> viewModel.recordStudyReview(entry, srs) },
                            onOpenStudySettings = { showSettings = true },
                            onDeleteEntry = { viewModel.deleteEntry(it) },
                            onLoadSampleWords = { viewModel.loadSampleWordsIntoCurrentNotebook() },
                            modifier = contentModifier
                        )
                    }
                }
            }
        }

        // Full-Screen Settings Overlay (crisp fast transition)
        AnimatedVisibility(
            visible = showSettings,
            enter = fadeIn(tween(140, easing = FastOutSlowInEasing)),
            exit = fadeOut(tween(100, easing = FastOutLinearInEasing))
        ) {
            SettingsDialog(
                settings = uiState.settings,
                isOfflineMode = isOfflineMode,
                userEmail = userEmail,
                totalNotebooksCount = uiState.notebooks.size,
                totalAllEntriesCount = uiState.allEntries.size,
                isSigningInToCloud = isSigningInToCloud,
                viewMode = uiState.viewMode,
                masteryFilter = uiState.masteryFilter,
                totalNotebookEntries = uiState.notebookScopedEntries.size,
                masteryCounts = masteryCounts,
                availableVoices = uiState.availableVoices,
                testStatusMessage = uiState.testStatusMessage,
                isTestingConnection = uiState.isTestingConnection,
                longmanImportState = uiState.longmanImportState,
                onUpdateSettings = { viewModel.updateSettings(it) },
                onToggleDarkMode = { viewModel.toggleDarkMode() },
                onViewModeChange = { viewModel.setViewMode(it) },
                onMasteryFilterChange = { viewModel.setMasteryFilter(it) },
                onAutoFillAllVisible = { viewModel.autoFillAllInCurrentNotebook() },
                onPrintPdf = triggerPrint,
                onExportCsv = triggerExportCsv,
                onLoadSampleWords = { viewModel.loadSampleWordsIntoCurrentNotebook() },
                onClearNotebookWords = { showClearConfirm = true },
                onImportLongmanDb = { triggerImportLongmanDb() },
                onTestLongmanDb = { viewModel.testLongmanDatabase() },
                onRemoveLongmanDb = { showRemoveLongmanConfirm = true },
                onTestAiApi = { viewModel.testAiApi() },
                onTestVoice = { viewModel.testVoicePlayback() },
                onTestSupabase = { viewModel.testSupabaseConnection() },
                onSyncSupabase = { viewModel.syncNowToSupabase() },
                onSignInToCloud = { triggerSignInToCloud() },
                onSignOut = {
                    showSettings = false
                    triggerSignOut()
                },
                onExportAllJson = { triggerExportJson() },
                onImportBackup = { triggerImport() },
                onResetToDefaults = { showResetConfirm = true },
                onClearAllKeys = { viewModel.clearAllApiKeys() },
                onNotify = { viewModel.postMessage(it) },
                onDismiss = {
                    viewModel.clearTestStatus()
                    showSettings = false
                }
            )
        }
    }

    // Quick Add Modal Bottom Sheet
    if (showQuickAddSheet) {
        val longmanAutocompleteActive = uiState.settings.useLongmanOfflineDb && uiState.longmanImportState.isInstalled
        QuickAddWordBottomSheet(
            notebookName = uiState.activeNotebook?.name ?: stringResource(R.string.vocab_notebook_title),
            autoLookupEnabled = uiState.settings.autoLookupOnAdd,
            canSubmit = uiState.activeNotebook != null,
            existingWordIndex = existingWordIndex,
            longmanAutocompleteActive = longmanAutocompleteActive,
            suggestions = uiState.longmanSuggestions,
            onWordInputChanged = { query -> viewModel.updateQuickAddSuggestions(query) },
            onToggleAutoLookup = {
                viewModel.updateSettings { it.copy(autoLookupOnAdd = !it.autoLookupOnAdd) }
            },
            onAddWord = { word ->
                viewModel.quickAddWord(word, uiState.settings.autoLookupOnAdd)
            },
            onViewExistingWord = { existing ->
                detailEntryId = existing.id
            },
            onDismiss = {
                viewModel.clearQuickAddSuggestions()
                showQuickAddSheet = false
            }
        )
    }

    // Supporting Dialogs
    if (showCreateNotebook) {
        NotebookNameDialog(
            title = "New Notebook",
            initialName = "",
            confirmLabel = "Create",
            onDismiss = { showCreateNotebook = false },
            onConfirm = { name ->
                viewModel.createNotebook(name)
                showCreateNotebook = false
            }
        )
    }

    renamingNotebook?.let { nb ->
        NotebookNameDialog(
            title = "Rename Notebook",
            initialName = nb.name,
            confirmLabel = "Rename",
            onDismiss = { renamingNotebook = null },
            onConfirm = { newName ->
                viewModel.renameNotebook(nb.id, newName)
                renamingNotebook = null
            }
        )
    }

    deletingNotebook?.let { nb ->
        AlertDialog(
            onDismissRequest = { deletingNotebook = null },
            shape = RoundedCornerShape(22.dp),
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text("Delete \"${nb.name}\"?") },
            text = { Text("This permanently deletes the notebook and all words inside it.") },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteNotebook(nb.id)
                        deletingNotebook = null
                    },
                    shape = RoundedCornerShape(12.dp)
                ) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { deletingNotebook = null }) { Text("Cancel") }
            }
        )
    }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            shape = RoundedCornerShape(22.dp),
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text("Clear all words in this notebook?") },
            text = { Text("You can re-add words or load the 3 sample words at any time.") },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.clearCurrentNotebookEntries()
                        showClearConfirm = false
                    },
                    shape = RoundedCornerShape(12.dp)
                ) { Text("Clear Words") }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) { Text("Cancel") }
            }
        )
    }

    if (showResetConfirm) {
        AlertDialog(
            onDismissRequest = { showResetConfirm = false },
            shape = RoundedCornerShape(22.dp),
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text("Reset all notebooks to defaults?") },
            text = { Text("This replaces all notebooks and entries with the default Vocabulary Notebook and 3 sample words.") },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.resetAllToDefaults()
                        showResetConfirm = false
                        showSettings = false
                    },
                    shape = RoundedCornerShape(12.dp)
                ) { Text("Reset") }
            },
            dismissButton = {
                TextButton(onClick = { showResetConfirm = false }) { Text("Cancel") }
            }
        )
    }

    if (showRemoveLongmanConfirm) {
        AlertDialog(
            onDismissRequest = { showRemoveLongmanConfirm = false },
            shape = RoundedCornerShape(22.dp),
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text("Remove Longman offline database?") },
            text = { Text("This deletes the imported SQLite file from app storage to free up space and switches back to the online Dictionary API. Your notebooks and words will not be affected.") },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.removeLongmanDatabase()
                        showRemoveLongmanConfirm = false
                    },
                    shape = RoundedCornerShape(12.dp)
                ) { Text("Remove") }
            },
            dismissButton = {
                TextButton(onClick = { showRemoveLongmanConfirm = false }) { Text("Cancel") }
            }
        )
    }

    if (showColumnVisibility) {
        ColumnVisibilityDialog(
            hiddenColumns = uiState.hiddenColumns,
            onToggleColumn = { viewModel.toggleColumnVisibility(it) },
            onApplyQuizPreset = { viewModel.applyQuizPresetHideMeanings() },
            onShowAll = { viewModel.clearHiddenColumns() },
            onDismiss = { showColumnVisibility = false }
        )
    }

    detailEntry?.let { entry ->
        WordDetailBottomSheet(
            entry = entry,
            isAutoFilling = entry.id in uiState.autoFillingIds,
            isWordSpeaking = uiState.speakingKey == "${entry.id}_word",
            isExampleSpeaking = uiState.speakingKey == "${entry.id}_example",
            onSetMastery = { status -> viewModel.setMastery(entry, status) },
            onSpeakWord = { viewModel.speakWord(entry) },
            onSpeakExample = { viewModel.speakExample(entry) },
            onAutoFill = { viewModel.autoFillEntry(entry, forceAi = false) },
            onEdit = { editingEntry = entry },
            onDelete = {
                viewModel.deleteEntry(entry.id)
                detailEntryId = null
            },
            onDismiss = { detailEntryId = null }
        )
    }

    if (showSyncStatusDialog) {
        WorkspaceSyncStatusDialog(
            isOfflineMode = isOfflineMode,
            userEmail = userEmail,
            notebooksCount = uiState.notebooks.size,
            wordsCount = uiState.allEntries.size,
            isLongmanActive = isLongmanActive,
            isSigningIn = isSigningInToCloud,
            onSignInToCloud = { triggerSignInToCloud() },
            onOpenSettings = { showSettings = true },
            onDismiss = { showSyncStatusDialog = false }
        )
    }

    editingEntry?.let { entry ->
        val editorDuplicateIndex = remember(uiState.allEntries, uiState.notebooks, entry.id) {
            VocabWordUniqueness.buildDuplicateIndex(
                entries = uiState.allEntries,
                notebooks = uiState.notebooks,
                excludeEntryId = entry.id
            )
        }
        EntryEditorDialog(
            entry = entry,
            isAutoFilling = entry.id in uiState.autoFillingIds,
            existingWordIndex = editorDuplicateIndex,
            onAutoFillWithAi = { target -> viewModel.autoFillEntry(target, forceAi = true) },
            onSave = { updated -> viewModel.updateEntry(updated) },
            onDismiss = { editingEntry = null }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MinimalPortraitTopBar(
    uiState: VocabUiState,
    isOfflineMode: Boolean,
    isLongmanActive: Boolean,
    onOpenDrawer: () -> Unit,
    onRenameNotebook: () -> Unit,
    onSyncStatusClick: () -> Unit,
    onShowColumnVisibility: () -> Unit
) {
    val titleText = if (uiState.showAllNotebooks) {
        "All Notebooks"
    } else {
        uiState.activeNotebook?.name ?: stringResource(R.string.vocab_notebook_title)
    }
    val count = uiState.notebookScopedEntries.size
    val subtitleText = if (count == 1) "1 word" else "$count words"

    TopAppBar(
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.background,
            titleContentColor = MaterialTheme.colorScheme.onBackground
        ),
        navigationIcon = {
            IconButton(
                onClick = onOpenDrawer,
                modifier = Modifier.testTag("open_notebooks_drawer")
            ) {
                Icon(
                    imageVector = Icons.Outlined.Menu,
                    contentDescription = stringResource(R.string.cd_open_notebooks)
                )
            }
        },
        title = {
            Column(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(enabled = !uiState.showAllNotebooks && uiState.activeNotebook != null) {
                        onRenameNotebook()
                    }
                    .padding(horizontal = 4.dp, vertical = 2.dp)
                    .testTag("notebook_title_header")
            ) {
                Text(
                    text = titleText,
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontFamily = NewsreaderFontFamily,
                        fontWeight = FontWeight.Bold
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = subtitleText,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                    if (isLongmanActive) {
                        LdoceMicroBadge()
                    }
                }
            }
        },
        actions = {
            SyncModeStatusPill(
                isOfflineMode = isOfflineMode,
                onClick = onSyncStatusClick
            )
            IconButton(
                onClick = onShowColumnVisibility,
                modifier = Modifier.testTag("hide_columns_button")
            ) {
                Icon(
                    imageVector = Icons.Outlined.VisibilityOff,
                    contentDescription = stringResource(R.string.cd_column_visibility),
                    tint = if (uiState.hiddenColumns.isNotEmpty()) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
            }
        }
    )
}

@Composable
private fun CompactLandscapeToolbar(
    uiState: VocabUiState,
    isOfflineMode: Boolean,
    isLongmanActive: Boolean,
    onOpenDrawer: () -> Unit,
    onRenameNotebook: () -> Unit,
    onSyncStatusClick: () -> Unit,
    onShowColumnVisibility: () -> Unit
) {
    val titleText = if (uiState.showAllNotebooks) {
        "All Notebooks"
    } else {
        uiState.activeNotebook?.name ?: stringResource(R.string.vocab_notebook_title)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            IconButton(
                onClick = onOpenDrawer,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("open_notebooks_drawer")
            ) {
                Icon(
                    imageVector = Icons.Outlined.Menu,
                    contentDescription = stringResource(R.string.cd_open_notebooks),
                    modifier = Modifier.size(20.dp)
                )
            }

            Row(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(enabled = !uiState.showAllNotebooks && uiState.activeNotebook != null) {
                        onRenameNotebook()
                    }
                    .padding(horizontal = 6.dp, vertical = 6.dp)
                    .testTag("notebook_title_header"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = titleText,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontFamily = NewsreaderFontFamily,
                        fontWeight = FontWeight.Bold
                    ),
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "· ${uiState.notebookScopedEntries.size}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (isLongmanActive) {
                    LdoceMicroBadge()
                }
            }

            SyncModeStatusPill(
                isOfflineMode = isOfflineMode,
                compact = true,
                onClick = onSyncStatusClick
            )

            IconButton(
                onClick = onShowColumnVisibility,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("hide_columns_button")
            ) {
                Icon(
                    imageVector = Icons.Outlined.VisibilityOff,
                    contentDescription = stringResource(R.string.cd_column_visibility),
                    tint = if (uiState.hiddenColumns.isNotEmpty()) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.size(20.dp)
                )
            }
        }
        HorizontalDivider(
            thickness = 0.8.dp,
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.75f)
        )
    }
}

@Composable
private fun NotebookWorkspaceBody(
    uiState: VocabUiState,
    masteryCounts: Map<MasteryStatus, Int>,
    isOfflineMode: Boolean,
    isLongmanActive: Boolean,
    isCompactLandscape: Boolean,
    isImeVisible: Boolean,
    showLandscapeSearch: Boolean,
    onCloseLandscapeSearch: () -> Unit,
    onOpenQuickAdd: () -> Unit,
    onSearchChange: (String) -> Unit,
    onMasteryFilterChange: (MasteryStatus?) -> Unit,
    onViewModeChange: (NotebookViewMode) -> Unit,
    onOpenWordDetail: (VocabEntry) -> Unit,
    onToggleRevealCell: (String, TableColumn) -> Unit,
    onClearHiddenColumns: () -> Unit,
    onUpdateEntry: (VocabEntry) -> Unit,
    onAutoFillEntry: (VocabEntry) -> Unit,
    onSpeakWord: (VocabEntry) -> Unit,
    onSpeakExample: (VocabEntry) -> Unit,
    onCycleMastery: (VocabEntry) -> Unit,
    onRecordStudyReview: (VocabEntry, SrsState) -> Unit,
    onOpenStudySettings: () -> Unit,
    onDeleteEntry: (String) -> Unit,
    onLoadSampleWords: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isStudyMode = uiState.viewMode == NotebookViewMode.FLASHCARD

    BackHandler(enabled = isStudyMode) {
        onViewModeChange(NotebookViewMode.TABLE)
    }

    Column(
        modifier = modifier.padding(
            horizontal = if (isCompactLandscape) 10.dp else 16.dp,
            vertical = if (isCompactLandscape || isImeVisible) 6.dp else 10.dp
        ),
        verticalArrangement = Arrangement.spacedBy(if (isCompactLandscape || isImeVisible) 8.dp else 10.dp)
    ) {
        if (!isStudyMode) {
            if (isCompactLandscape) {
                AnimatedVisibility(
                    visible = showLandscapeSearch,
                    enter = expandVertically(tween(130, easing = FastOutSlowInEasing)) + fadeIn(tween(110)),
                    exit = shrinkVertically(tween(100, easing = FastOutLinearInEasing)) + fadeOut(tween(80))
                ) {
                    MinimalSearchAndFilterHeader(
                        query = uiState.searchQuery,
                        matchCount = if (uiState.searchQuery.isNotBlank()) uiState.filteredEntries.size else null,
                        masteryFilter = uiState.masteryFilter,
                        totalEntries = uiState.notebookScopedEntries.size,
                        masteryCounts = masteryCounts,
                        isImeVisible = isImeVisible,
                        requestSearchFocus = true,
                        showCloseButton = true,
                        onQueryChange = onSearchChange,
                        onMasteryFilterChange = onMasteryFilterChange,
                        onCloseSearch = onCloseLandscapeSearch
                    )
                }
            } else {
                MinimalSearchAndFilterHeader(
                    query = uiState.searchQuery,
                    matchCount = if (uiState.searchQuery.isNotBlank()) uiState.filteredEntries.size else null,
                    masteryFilter = uiState.masteryFilter,
                    totalEntries = uiState.notebookScopedEntries.size,
                    masteryCounts = masteryCounts,
                    isImeVisible = isImeVisible,
                    onQueryChange = onSearchChange,
                    onMasteryFilterChange = onMasteryFilterChange
                )
            }

            AnimatedVisibility(
                visible = !isCompactLandscape && !isImeVisible && uiState.notebookScopedEntries.isNotEmpty()
            ) {
                MasteryProgressBar(
                    total = uiState.notebookScopedEntries.size,
                    masteryCounts = masteryCounts
                )
            }
        }

        // Quiz / Hidden Columns Active Banner (Table & Cards views)
        AnimatedVisibility(visible = !isStudyMode && uiState.hiddenColumns.isNotEmpty()) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.secondaryContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Quiz Mode · ${uiState.hiddenColumns.size} hidden · Tap cell to peek",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = "Show All",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onClearHiddenColumns)
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
        }

        // Main Content Canvas
        when {
            uiState.isLoading -> {
                LoadingNotebookSkeleton(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                )
            }

            uiState.errorMessage != null -> {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = uiState.errorMessage,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }

            uiState.filteredEntries.isEmpty() -> {
                if (isStudyMode) {
                    Row(modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = { onViewModeChange(NotebookViewMode.TABLE) },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.testTag("empty_study_exit_to_table")
                        ) {
                            Icon(Icons.Outlined.TableChart, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Back to Table")
                        }
                    }
                }
                EmptyNotebookState(
                    hasQueryOrFilter = uiState.searchQuery.isNotBlank() || uiState.masteryFilter != null,
                    isOfflineMode = isOfflineMode,
                    isLongmanActive = isLongmanActive,
                    isCompactLandscape = isCompactLandscape,
                    canQuickAdd = uiState.activeNotebook != null,
                    onOpenQuickAdd = onOpenQuickAdd,
                    onResetFilters = {
                        onSearchChange("")
                        onMasteryFilterChange(null)
                    },
                    onLoadSampleWords = onLoadSampleWords,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                )
            }

            else -> {
                AnimatedContent(
                    targetState = uiState.viewMode,
                    transitionSpec = {
                        (fadeIn(
                            animationSpec = tween(
                                durationMillis = 130,
                                delayMillis = 40,
                                easing = FastOutSlowInEasing
                            )
                        ) + scaleIn(
                            initialScale = 0.985f,
                            animationSpec = tween(
                                durationMillis = 130,
                                delayMillis = 40,
                                easing = FastOutSlowInEasing
                            )
                        )).togetherWith(
                            fadeOut(
                                animationSpec = tween(
                                    durationMillis = 70,
                                    easing = FastOutLinearInEasing
                                )
                            )
                        )
                    },
                    label = "workspace_view_mode",
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                ) { mode ->
                    when (mode) {
                        NotebookViewMode.TABLE -> {
                            VocabularyNotebookTable(
                                entries = uiState.filteredEntries,
                                hiddenColumns = uiState.hiddenColumns,
                                revealedCells = uiState.revealedCells,
                                autoFillingIds = uiState.autoFillingIds,
                                speakingKey = uiState.speakingKey,
                                isCompactLandscape = isCompactLandscape,
                                isImeVisible = isImeVisible,
                                onOpenWordDetail = onOpenWordDetail,
                                onToggleRevealCell = onToggleRevealCell,
                                onUpdateEntry = onUpdateEntry,
                                onAutoFillEntry = onAutoFillEntry,
                                onSpeakWord = onSpeakWord,
                                onSpeakExample = onSpeakExample,
                                onCycleMastery = onCycleMastery,
                                onDeleteEntry = onDeleteEntry,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                        NotebookViewMode.CARDS -> {
                            VocabularyCardList(
                                entries = uiState.filteredEntries,
                                hiddenColumns = uiState.hiddenColumns,
                                autoFillingIds = uiState.autoFillingIds,
                                speakingKey = uiState.speakingKey,
                                isCompactLandscape = isCompactLandscape,
                                isImeVisible = isImeVisible,
                                onOpenWordDetail = onOpenWordDetail,
                                onAutoFillEntry = onAutoFillEntry,
                                onSpeakWord = onSpeakWord,
                                onCycleMastery = onCycleMastery,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                        NotebookViewMode.FLASHCARD -> {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center
                            ) {
                                FlashcardStudyStudio(
                                    entries = uiState.filteredEntries,
                                    studySessionSize = uiState.settings.studySessionSize,
                                    studyMasteredPercent = uiState.settings.studyMasteredPercent,
                                    speakingKey = uiState.speakingKey,
                                    isCompactLandscape = isCompactLandscape,
                                    onSpeakWord = onSpeakWord,
                                    onSpeakExample = onSpeakExample,
                                    onRecordStudyReview = onRecordStudyReview,
                                    onOpenStudySettings = onOpenStudySettings,
                                    onExitToViewMode = onViewModeChange,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyNotebookState(
    hasQueryOrFilter: Boolean,
    isOfflineMode: Boolean,
    isLongmanActive: Boolean,
    isCompactLandscape: Boolean,
    canQuickAdd: Boolean,
    onOpenQuickAdd: () -> Unit,
    onResetFilters: () -> Unit,
    onLoadSampleWords: () -> Unit,
    modifier: Modifier = Modifier
) {
    val statusCaption = buildString {
        append(if (isOfflineMode) "Stored locally on this device" else "Synced with Google Cloud")
        if (isLongmanActive) append(" · Longman DB active")
    }

    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center
    ) {
        if (isCompactLandscape) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(0.7.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.8f)),
                modifier = Modifier.widthIn(max = 600.dp)
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(20.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(0.7.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.img_editorial_notebook_1796580638474),
                            contentDescription = stringResource(R.string.auth_banner_desc),
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .width(168.dp)
                                .height(108.dp)
                        )
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = if (hasQueryOrFilter) "No matching words" else "A fresh page",
                            style = MaterialTheme.typography.titleLarge.copy(fontFamily = NewsreaderFontFamily),
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = if (hasQueryOrFilter) {
                                "Clear your search or mastery filter to view all words."
                            } else {
                                "Add your first vocabulary word with automatic dictionary & AI fill, or load sample words."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (hasQueryOrFilter) {
                            OutlinedButton(onClick = onResetFilters, shape = RoundedCornerShape(14.dp)) {
                                Text("Clear Filters")
                            }
                        } else {
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                if (canQuickAdd) {
                                    Button(
                                        onClick = onOpenQuickAdd,
                                        shape = RoundedCornerShape(14.dp)
                                    ) {
                                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Add Word")
                                    }
                                }
                                FilledTonalButton(
                                    onClick = onLoadSampleWords,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.testTag("load_sample_words_button")
                                ) {
                                    Icon(Icons.Outlined.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Samples")
                                }
                            }
                        }
                    }
                }
            }
        } else {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.8f)),
                tonalElevation = 1.dp,
                modifier = Modifier
                    .widthIn(max = 368.dp)
                    .padding(horizontal = 8.dp)
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(0.7.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.img_editorial_notebook_1796580638474),
                            contentDescription = stringResource(R.string.auth_banner_desc),
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(136.dp)
                        )
                    }
                    Text(
                        text = if (hasQueryOrFilter) "No matching words" else "A fresh page",
                        style = MaterialTheme.typography.headlineSmall.copy(fontFamily = NewsreaderFontFamily),
                        color = MaterialTheme.colorScheme.onBackground,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = if (hasQueryOrFilter) {
                            "Try clearing your search or mastery filter to view all vocabulary words."
                        } else {
                            "Tap Add below to enter a word and auto-fill IPA, word family, meanings, collocations, and examples."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    if (hasQueryOrFilter) {
                        OutlinedButton(
                            onClick = onResetFilters,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.height(48.dp)
                        ) {
                            Text("Clear Filters")
                        }
                    } else {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (canQuickAdd) {
                                Button(
                                    onClick = onOpenQuickAdd,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("empty_state_add_word_button")
                                ) {
                                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Add Word")
                                }
                            }
                            FilledTonalButton(
                                onClick = onLoadSampleWords,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("load_sample_words_button")
                            ) {
                                Icon(Icons.Outlined.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Sample Words")
                            }
                        }
                    }
                    if (!hasQueryOrFilter) {
                        HorizontalDivider(
                            thickness = 0.6.dp,
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                            modifier = Modifier.padding(top = 2.dp)
                        )
                        Text(
                            text = statusCaption,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }
    }
}

private fun resolveFileName(context: android.content.Context, uri: Uri): String {
    var name = uri.lastPathSegment ?: "import.json"
    context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
        val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
        if (idx >= 0 && cursor.moveToFirst()) {
            name = cursor.getString(idx) ?: name
        }
    }
    return name
}
