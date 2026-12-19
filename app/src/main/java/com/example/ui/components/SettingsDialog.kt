package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ClearAll
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.CloudSync
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.KeyOff
import androidx.compose.material.icons.outlined.LibraryAdd
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.Print
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.TableChart
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Upload
import androidx.compose.material.icons.outlined.ViewAgenda
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.audio.VoiceOption
import com.example.data.model.AnkiStudyScheduler
import com.example.data.model.MasteryStatus
import com.example.data.remote.SupabaseSyncService
import com.example.data.settings.AiModelOption
import com.example.data.settings.AppSettings
import com.example.data.settings.VoicePriority
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.NewsreaderFontFamily
import com.example.ui.viewmodel.LongmanImportUiState
import com.example.ui.viewmodel.NotebookViewMode
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsDialog(
    settings: AppSettings,
    isOfflineMode: Boolean,
    userEmail: String?,
    totalNotebooksCount: Int,
    totalAllEntriesCount: Int,
    isSigningInToCloud: Boolean,
    viewMode: NotebookViewMode,
    masteryFilter: MasteryStatus?,
    totalNotebookEntries: Int,
    masteryCounts: Map<MasteryStatus, Int>,
    availableVoices: List<VoiceOption>,
    testStatusMessage: String?,
    isTestingConnection: Boolean,
    longmanImportState: LongmanImportUiState,
    onUpdateSettings: ((AppSettings) -> AppSettings) -> Unit,
    onToggleDarkMode: () -> Unit,
    onViewModeChange: (NotebookViewMode) -> Unit,
    onMasteryFilterChange: (MasteryStatus?) -> Unit,
    onAutoFillAllVisible: () -> Unit,
    onPrintPdf: () -> Unit,
    onExportCsv: () -> Unit,
    onLoadSampleWords: () -> Unit,
    onClearNotebookWords: () -> Unit,
    onImportLongmanDb: () -> Unit,
    onTestLongmanDb: () -> Unit,
    onRemoveLongmanDb: () -> Unit,
    onTestAiApi: () -> Unit,
    onTestVoice: () -> Unit,
    onTestSupabase: () -> Unit,
    onSyncSupabase: () -> Unit,
    onSignInToCloud: () -> Unit,
    onSignOut: () -> Unit,
    onExportAllJson: () -> Unit,
    onImportBackup: () -> Unit,
    onResetToDefaults: () -> Unit,
    onClearAllKeys: () -> Unit,
    onNotify: (String) -> Unit,
    onDismiss: () -> Unit
) {
    BackHandler(onBack = onDismiss)

    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    val tabs = listOf(
        stringResource(R.string.tab_general),
        stringResource(R.string.tab_dictionary_ai),
        stringResource(R.string.tab_voice),
        stringResource(R.string.tab_database)
    )

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            Column(modifier = Modifier.fillMaxWidth()) {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background,
                        titleContentColor = MaterialTheme.colorScheme.onBackground
                    ),
                    navigationIcon = {
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.testTag("close_settings_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = stringResource(R.string.cd_navigate_back)
                            )
                        }
                    },
                    title = {
                        Text(
                            text = stringResource(R.string.settings_title),
                            style = MaterialTheme.typography.headlineSmall.copy(
                                fontFamily = NewsreaderFontFamily,
                                fontWeight = FontWeight.SemiBold
                            )
                        )
                    }
                )

                // Airy pill category selector
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    tabs.forEachIndexed { idx, label ->
                        val selected = selectedTab == idx
                        val bg by animateColorAsState(
                            targetValue = if (selected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerLow
                            },
                            label = "settings_pill_bg"
                        )
                        Surface(
                            onClick = { selectedTab = idx },
                            shape = RoundedCornerShape(20.dp),
                            color = bg,
                            modifier = Modifier
                                .height(38.dp)
                                .testTag("settings_tab_$idx")
                        ) {
                            Box(
                                modifier = Modifier.padding(horizontal = 16.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (selected) {
                                        MaterialTheme.colorScheme.onPrimary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))
                HorizontalDivider(
                    thickness = 0.8.dp,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
                )
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 680.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                AnimatedVisibility(visible = !testStatusMessage.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            if (isTestingConnection) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            }
                            Text(
                                text = testStatusMessage.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                }

                when (selectedTab) {
                    0 -> GeneralSettingsTab(
                        darkMode = settings.darkMode,
                        studySessionSize = settings.studySessionSize,
                        studyMasteredPercent = settings.studyMasteredPercent,
                        viewMode = viewMode,
                        masteryFilter = masteryFilter,
                        totalNotebookEntries = totalNotebookEntries,
                        masteryCounts = masteryCounts,
                        onToggleDarkMode = onToggleDarkMode,
                        onUpdateStudySession = { size, masteredPct ->
                            onUpdateSettings {
                                it.copy(
                                    studySessionSize = size.coerceIn(
                                        AnkiStudyScheduler.MIN_SESSION_SIZE,
                                        AnkiStudyScheduler.MAX_SESSION_SIZE
                                    ),
                                    studyMasteredPercent = masteredPct.coerceIn(
                                        AnkiStudyScheduler.MIN_MASTERED_PERCENT,
                                        AnkiStudyScheduler.MAX_MASTERED_PERCENT
                                    )
                                )
                            }
                        },
                        onViewModeChange = onViewModeChange,
                        onMasteryFilterChange = onMasteryFilterChange,
                        onAutoFillAllVisible = {
                            onAutoFillAllVisible()
                            onDismiss()
                        },
                        onPrintPdf = {
                            onPrintPdf()
                            onDismiss()
                        },
                        onExportCsv = onExportCsv,
                        onLoadSampleWords = {
                            onLoadSampleWords()
                            onDismiss()
                        },
                        onClearNotebookWords = {
                            onClearNotebookWords()
                            onDismiss()
                        }
                    )
                    1 -> DictionaryAndAiTab(
                        settings = settings,
                        longmanImportState = longmanImportState,
                        isTesting = isTestingConnection,
                        onUpdate = onUpdateSettings,
                        onImportLongmanDb = onImportLongmanDb,
                        onTestLongmanDb = onTestLongmanDb,
                        onRemoveLongmanDb = onRemoveLongmanDb,
                        onTestAi = onTestAiApi
                    )
                    2 -> VoiceSettingsTab(
                        settings = settings,
                        voices = availableVoices,
                        onUpdate = onUpdateSettings,
                        onTestVoice = onTestVoice
                    )
                    else -> DatabaseAndBackupTab(
                        settings = settings,
                        isOfflineMode = isOfflineMode,
                        userEmail = userEmail,
                        totalNotebooksCount = totalNotebooksCount,
                        totalAllEntriesCount = totalAllEntriesCount,
                        isSigningInToCloud = isSigningInToCloud,
                        isTesting = isTestingConnection,
                        onUpdate = onUpdateSettings,
                        onTestSupabase = onTestSupabase,
                        onSyncSupabase = onSyncSupabase,
                        onSignInToCloud = onSignInToCloud,
                        onSignOut = onSignOut,
                        onExportCsv = onExportCsv,
                        onPrintPdf = {
                            onPrintPdf()
                            onDismiss()
                        },
                        onExportAllJson = onExportAllJson,
                        onImportBackup = onImportBackup,
                        onLoadSampleWords = {
                            onLoadSampleWords()
                            onDismiss()
                        },
                        onResetToDefaults = onResetToDefaults,
                        onClearAllKeys = onClearAllKeys,
                        onNotify = onNotify
                    )
                }

                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }
}

@Composable
private fun GeneralSettingsTab(
    darkMode: Boolean,
    studySessionSize: Int,
    studyMasteredPercent: Int,
    viewMode: NotebookViewMode,
    masteryFilter: MasteryStatus?,
    totalNotebookEntries: Int,
    masteryCounts: Map<MasteryStatus, Int>,
    onToggleDarkMode: () -> Unit,
    onUpdateStudySession: (sessionSize: Int, masteredPercent: Int) -> Unit,
    onViewModeChange: (NotebookViewMode) -> Unit,
    onMasteryFilterChange: (MasteryStatus?) -> Unit,
    onAutoFillAllVisible: () -> Unit,
    onPrintPdf: () -> Unit,
    onExportCsv: () -> Unit,
    onLoadSampleWords: () -> Unit,
    onClearNotebookWords: () -> Unit
) {
    SettingsCardGroup(title = "APPEARANCE") {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .clickable { onToggleDarkMode() }
                .padding(vertical = 4.dp)
                .testTag("settings_dark_mode_row"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            SettingsIconBadge(icon = Icons.Outlined.DarkMode)
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(text = "Dark Mode", style = MaterialTheme.typography.titleSmall)
                Text(
                    text = "Switch between light alabaster and obsidian dark theme",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(
                checked = darkMode,
                onCheckedChange = { onToggleDarkMode() },
                modifier = Modifier.testTag("toggle_dark_mode_button")
            )
        }
    }

    SettingsCardGroup(title = "WORKSPACE") {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = "Display Mode",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                NotebookViewMode.entries.forEach { mode ->
                    val icon = when (mode) {
                        NotebookViewMode.TABLE -> Icons.Outlined.TableChart
                        NotebookViewMode.CARDS -> Icons.Outlined.ViewAgenda
                        NotebookViewMode.FLASHCARD -> Icons.Outlined.School
                    }
                    SettingsChoicePill(
                        label = mode.label,
                        icon = icon,
                        selected = viewMode == mode,
                        onClick = { onViewModeChange(mode) },
                        testTag = "settings_view_mode_${mode.name.lowercase()}"
                    )
                }
            }
        }

        SettingsCardDivider()

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = "Mastery Filter",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SettingsChoicePill(
                    label = "All ($totalNotebookEntries)",
                    icon = null,
                    selected = masteryFilter == null,
                    onClick = { onMasteryFilterChange(null) }
                )
                MasteryStatus.entries.forEach { status ->
                    val count = masteryCounts[status] ?: 0
                    SettingsChoicePill(
                        label = "${status.label} ($count)",
                        icon = null,
                        selected = masteryFilter == status,
                        onClick = { onMasteryFilterChange(if (masteryFilter == status) null else status) }
                    )
                }
            }
        }
    }

    val (targetActiveCount, targetMasteredCount) = remember(studySessionSize, studyMasteredPercent) {
        AnkiStudyScheduler.computeTargetMix(studySessionSize, studyMasteredPercent)
    }

    SettingsCardGroup(title = "STUDY SESSION (ANKI SRS)") {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = "Words per session",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Choose how many words to study in each Anki batch",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = {
                            onUpdateStudySession(
                                (studySessionSize - 1).coerceAtLeast(AnkiStudyScheduler.MIN_SESSION_SIZE),
                                studyMasteredPercent
                            )
                        },
                        enabled = studySessionSize > AnkiStudyScheduler.MIN_SESSION_SIZE,
                        modifier = Modifier.testTag("settings_study_size_dec")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Remove,
                            contentDescription = stringResource(R.string.cd_decrease_study_size),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Text(
                        text = "$studySessionSize",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold
                        ),
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .padding(horizontal = 4.dp)
                            .testTag("settings_study_size_value")
                    )
                    IconButton(
                        onClick = {
                            onUpdateStudySession(
                                (studySessionSize + 1).coerceAtMost(AnkiStudyScheduler.MAX_SESSION_SIZE),
                                studyMasteredPercent
                            )
                        },
                        enabled = studySessionSize < AnkiStudyScheduler.MAX_SESSION_SIZE,
                        modifier = Modifier.testTag("settings_study_size_inc")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = stringResource(R.string.cd_increase_study_size),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(5, 10, 15, 20, 30).forEach { preset ->
                    SettingsChoicePill(
                        label = "$preset words",
                        icon = null,
                        selected = studySessionSize == preset,
                        onClick = { onUpdateStudySession(preset, studyMasteredPercent) },
                        testTag = "settings_study_size_$preset"
                    )
                }
            }
        }

        SettingsCardDivider()

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Mastered review share",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Prioritizes Learning words, backfills with New words, and mixes in Mastered reviews",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(0, 10, 20, 30, 40).forEach { pct ->
                    SettingsChoicePill(
                        label = if (pct == 20) "20% (Smart)" else "$pct%",
                        icon = null,
                        selected = studyMasteredPercent == pct,
                        onClick = { onUpdateStudySession(studySessionSize, pct) },
                        testTag = "settings_study_mastered_$pct"
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(0.7.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.8f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Target per $studySessionSize-word session: ~$targetActiveCount Learning/New · ~$targetMasteredCount Mastered",
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontFamily = JetBrainsMonoFontFamily
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }
        }
    }

    SettingsCardGroup(title = "CURRENT NOTEBOOK") {
        SettingsActionListRow(
            icon = Icons.Outlined.AutoAwesome,
            title = "Auto-Fill All Words",
            subtitle = "Refresh definitions, IPA, word families, and examples",
            onClick = onAutoFillAllVisible,
            testTag = "settings_autofill_all_button"
        )
        SettingsCardDivider()
        SettingsActionListRow(
            icon = Icons.Outlined.Print,
            title = "Print / Save as PDF",
            subtitle = "Classic clean black-and-white study sheet",
            onClick = onPrintPdf,
            testTag = "settings_print_pdf_button"
        )
        SettingsCardDivider()
        SettingsActionListRow(
            icon = Icons.Outlined.Download,
            title = "Export Notebook (CSV)",
            subtitle = "Download current notebook as a spreadsheet file",
            onClick = onExportCsv
        )
        SettingsCardDivider()
        SettingsActionListRow(
            icon = Icons.Outlined.LibraryAdd,
            title = "Add Sample Words",
            subtitle = "Insert 3 richly populated starter vocabulary entries",
            onClick = onLoadSampleWords
        )
        SettingsCardDivider()
        SettingsActionListRow(
            icon = Icons.Outlined.ClearAll,
            title = "Clear All Words",
            subtitle = "Remove all words from the current notebook",
            destructive = true,
            onClick = onClearNotebookWords,
            testTag = "settings_clear_words_button"
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DictionaryAndAiTab(
    settings: AppSettings,
    longmanImportState: LongmanImportUiState,
    isTesting: Boolean,
    onUpdate: ((AppSettings) -> AppSettings) -> Unit,
    onImportLongmanDb: () -> Unit,
    onTestLongmanDb: () -> Unit,
    onRemoveLongmanDb: () -> Unit,
    onTestAi: () -> Unit
) {
    val longmanActive = settings.useLongmanOfflineDb && longmanImportState.isInstalled

    // Offline Longman (LDOCE) SQLite Dictionary Card
    SettingsCardGroup(
        title = "OFFLINE LONGMAN DICTIONARY (SQLITE)",
        containerColor = if (longmanActive) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.24f)
        } else {
            MaterialTheme.colorScheme.surface
        }
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            SettingsIconBadge(
                icon = Icons.AutoMirrored.Outlined.MenuBook,
                accent = longmanActive
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = "Offline Dictionary (LDOCE-Compatible)",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = when {
                        longmanImportState.isImporting -> longmanImportState.stageLabel.ifBlank { "Importing database…" }
                        longmanActive -> "Active local SQLite dictionary · Phrasal verbs & Android TTS audio"
                        longmanImportState.isInstalled -> "Imported & indexed · Toggle on to use locally instead of online APIs"
                        else -> "Bring your own compatible Longman (LDOCE) SQLite file (not included; auto-decompresses XZ, GZIP, or ZIP). Independent reader — not affiliated with Pearson."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = when {
                    longmanImportState.isImporting -> MaterialTheme.colorScheme.secondaryContainer
                    longmanActive -> MaterialTheme.colorScheme.primaryContainer
                    longmanImportState.isInstalled -> MaterialTheme.colorScheme.surfaceContainerHigh
                    else -> MaterialTheme.colorScheme.surfaceContainerLow
                }
            ) {
                Text(
                    text = when {
                        longmanImportState.isImporting -> "${(longmanImportState.progress * 100).toInt()}%"
                        longmanActive -> "Active"
                        longmanImportState.isInstalled -> "Ready"
                        else -> "Off"
                    },
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = if (longmanActive) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        }

        AnimatedVisibility(visible = longmanImportState.isImporting) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                LinearProgressIndicator(
                    progress = { longmanImportState.progress.coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp))
                )
                Text(
                    text = longmanImportState.stageLabel.ifBlank { "Copying & indexing…" },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        AnimatedVisibility(visible = !longmanImportState.errorMessage.isNullOrBlank()) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.65f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = longmanImportState.errorMessage.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }
        }

        if (longmanImportState.isInstalled) {
            val sizeMb = if (settings.longmanDbSizeBytes > 0L) {
                String.format(Locale.US, "%.1f MB", settings.longmanDbSizeBytes / (1024.0 * 1024.0))
            } else {
                "Local SQLite"
            }
            val entriesLabel = if (settings.longmanDbEntryCount > 0) {
                String.format(Locale.US, "%,d entries", settings.longmanDbEntryCount)
            } else {
                "LDOCE"
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                LongmanMetaBadge(text = settings.longmanDbFileName.ifBlank { "ldoce_sqlite" })
                LongmanMetaBadge(text = entriesLabel)
                LongmanMetaBadge(text = sizeMb)
                if (settings.longmanDbIndexed) {
                    LongmanMetaBadge(text = "Indexed", accent = true)
                }
            }

            SettingsCardDivider()

            SettingsSwitchRow(
                title = "Use Longman Offline Dictionary",
                subtitle = "Queries local SQLite first for IPA, meanings, run-on word families, thesaurus, collocations, and autocomplete",
                checked = settings.useLongmanOfflineDb,
                enabled = !longmanImportState.isImporting,
                onCheckedChange = { checked -> onUpdate { it.copy(useLongmanOfflineDb = checked) } },
                testTag = "toggle_longman_offline_db"
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilledTonalButton(
                    onClick = onTestLongmanDb,
                    enabled = !isTesting && !longmanImportState.isImporting,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .testTag("test_longman_button")
                ) {
                    Icon(Icons.Outlined.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Test", style = MaterialTheme.typography.labelLarge)
                }
                OutlinedButton(
                    onClick = onImportLongmanDb,
                    enabled = !longmanImportState.isImporting,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .testTag("replace_longman_button")
                ) {
                    Icon(Icons.Outlined.Upload, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Replace", style = MaterialTheme.typography.labelLarge)
                }
                OutlinedButton(
                    onClick = onRemoveLongmanDb,
                    enabled = !longmanImportState.isImporting,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .height(44.dp)
                        .testTag("remove_longman_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.DeleteOutline,
                        contentDescription = "Remove Longman database",
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        } else {
            Text(
                text = "Auto-builds fast search indexes on import so headword, inflection, and prefix autocomplete queries run instantly offline.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            FilledTonalButton(
                onClick = onImportLongmanDb,
                enabled = !longmanImportState.isImporting,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("import_longman_button")
            ) {
                Icon(Icons.Outlined.Upload, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (longmanImportState.isImporting) "Importing Database…" else "Import Longman SQLite File",
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }
    }

    SettingsCardGroup(title = "ONLINE DICTIONARY SOURCES") {
        AnimatedVisibility(visible = longmanActive) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Online Free Dictionary & Datamuse APIs are bypassed while Longman Offline Dictionary is active.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }
        }
        SettingsSwitchRow(
            title = "Free Dictionary API",
            subtitle = "Primary online lookup for IPA, audio clips, meanings, and examples",
            checked = settings.useFreeDictionaryApi,
            enabled = !longmanActive,
            onCheckedChange = { checked -> onUpdate { it.copy(useFreeDictionaryApi = checked) } }
        )
        SettingsCardDivider()
        SettingsSwitchRow(
            title = "Datamuse Enrichment",
            subtitle = "Online thesaurus lookup for synonyms, antonyms, and collocations",
            checked = settings.useDatamuseApi,
            enabled = !longmanActive,
            onCheckedChange = { checked -> onUpdate { it.copy(useDatamuseApi = checked) } }
        )
        SettingsCardDivider()
        SettingsSwitchRow(
            title = "Auto-Fill on Quick Add",
            subtitle = "Automatically look up new words as soon as you add them",
            checked = settings.autoLookupOnAdd,
            onCheckedChange = { checked -> onUpdate { it.copy(autoLookupOnAdd = checked) } }
        )
    }

    SettingsCardGroup(
        title = "GEMINI AI SMART-FILL",
        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            SettingsIconBadge(icon = Icons.Rounded.AutoAwesome, accent = true)
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Built-in Gemini Enrichment",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = if (longmanActive) {
                        "Powered by Firebase AI Logic. When enabled, fills any missing gaps (like antonyms or words not in Longman) after querying your local database."
                    } else {
                        "Powered by Firebase AI Logic — no API key required. Fills gaps in word families, natural collocations, and full examples."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        SettingsCardDivider()

        SettingsSwitchRow(
            title = if (longmanActive) "Fill missing Longman gaps with AI" else "Auto-fill gaps & noisy results with AI",
            subtitle = if (longmanActive) {
                "Turn off for strictly 100% offline Longman lookups"
            } else {
                "Runs automatically whenever dictionary results are incomplete"
            },
            checked = settings.enableAiSmartFill,
            onCheckedChange = { checked -> onUpdate { it.copy(enableAiSmartFill = checked) } }
        )

        var modelMenuExpanded by remember { mutableStateOf(false) }
        Box(modifier = Modifier.fillMaxWidth()) {
            OutlinedButton(
                onClick = { modelMenuExpanded = true },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            ) {
                Text(
                    text = "Model: ${settings.aiModel.label}",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f)
                )
                Icon(Icons.Rounded.ExpandMore, contentDescription = null)
            }
            DropdownMenu(
                expanded = modelMenuExpanded,
                onDismissRequest = { modelMenuExpanded = false }
            ) {
                AiModelOption.entries.forEach { option ->
                    DropdownMenuItem(
                        text = { Text(option.label) },
                        onClick = {
                            onUpdate { it.copy(aiModel = option) }
                            modelMenuExpanded = false
                        }
                    )
                }
            }
        }

        FilledTonalButton(
            onClick = onTestAi,
            enabled = !isTesting,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .height(44.dp)
                .testTag("test_ai_button")
        ) {
            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text("Test AI Smart-Fill")
        }
    }

    var showAdvanced by rememberSaveable {
        mutableStateOf(
            settings.customDictionaryUrl.isNotBlank() || settings.customOpenAiEndpoint.isNotBlank()
        )
    }
    var showOpenAiKey by remember { mutableStateOf(false) }

    CollapsibleAdvancedGroup(
        title = "Advanced Endpoints",
        subtitle = "Custom dictionary URL or OpenAI-compatible override",
        expanded = showAdvanced,
        onToggle = { showAdvanced = !showAdvanced }
    ) {
        OutlinedTextField(
            value = settings.customDictionaryUrl,
            onValueChange = { url -> onUpdate { it.copy(customDictionaryUrl = url) } },
            label = { Text("Custom Dictionary Endpoint (optional)") },
            placeholder = { Text("https://api.dictionaryapi.dev/api/v2/entries/en/{word}") },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = settings.customOpenAiEndpoint,
            onValueChange = { url -> onUpdate { it.copy(customOpenAiEndpoint = url) } },
            label = { Text("Custom OpenAI Endpoint (optional)") },
            placeholder = { Text("https://api.openai.com/v1/chat/completions") },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = settings.customOpenAiKey,
            onValueChange = { key -> onUpdate { it.copy(customOpenAiKey = key) } },
            label = { Text("Custom Endpoint API Key (stored locally)") },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            visualTransformation = if (showOpenAiKey) VisualTransformation.None else PasswordVisualTransformation(),
            trailingIcon = {
                IconButton(onClick = { showOpenAiKey = !showOpenAiKey }) {
                    Icon(
                        imageVector = if (showOpenAiKey) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                        contentDescription = "Toggle key visibility"
                    )
                }
            },
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun VoiceSettingsTab(
    settings: AppSettings,
    voices: List<VoiceOption>,
    onUpdate: ((AppSettings) -> AppSettings) -> Unit,
    onTestVoice: () -> Unit
) {
    SettingsCardGroup(title = "PLAYBACK PRIORITY") {
        VoicePriority.entries.forEachIndexed { index, priority ->
            if (index > 0) SettingsCardDivider()
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { onUpdate { it.copy(voicePriority = priority) } }
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                RadioButton(
                    selected = settings.voicePriority == priority,
                    onClick = { onUpdate { it.copy(voicePriority = priority) } }
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(text = priority.label, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }

    SettingsCardGroup(title = "VOICE & SPEED") {
        var voiceMenuExpanded by remember { mutableStateOf(false) }
        val selectedVoiceLabel = voices.firstOrNull { it.id == settings.ttsVoiceName }?.displayName
            ?: voices.firstOrNull()?.displayName
            ?: "Default English (US)"

        Text(
            text = "Voice & Accent (Android TTS)",
            style = MaterialTheme.typography.titleSmall
        )
        Box(modifier = Modifier.fillMaxWidth()) {
            OutlinedButton(
                onClick = { voiceMenuExpanded = true },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            ) {
                Text(
                    text = selectedVoiceLabel,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f)
                )
                Icon(Icons.Rounded.ExpandMore, contentDescription = null)
            }
            DropdownMenu(
                expanded = voiceMenuExpanded,
                onDismissRequest = { voiceMenuExpanded = false }
            ) {
                voices.forEach { voice ->
                    DropdownMenuItem(
                        text = { Text(voice.displayName) },
                        onClick = {
                            onUpdate { it.copy(ttsVoiceName = voice.id) }
                            voiceMenuExpanded = false
                        }
                    )
                }
            }
        }

        SettingsCardDivider()

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(text = "Speech Speed", style = MaterialTheme.typography.titleSmall)
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.primaryContainer
            ) {
                Text(
                    text = String.format(Locale.US, "%.2fx", settings.ttsSpeechRate),
                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        }
        Slider(
            value = settings.ttsSpeechRate,
            onValueChange = { rate -> onUpdate { it.copy(ttsSpeechRate = rate) } },
            valueRange = 0.5f..1.5f,
            steps = 9
        )

        FilledTonalButton(
            onClick = onTestVoice,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .height(44.dp)
                .testTag("test_voice_button")
        ) {
            Icon(Icons.Rounded.VolumeUp, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text("Test Voice")
        }
    }

    var showAdvancedTts by rememberSaveable { mutableStateOf(settings.customTtsUrl.isNotBlank()) }
    var showTtsKey by remember { mutableStateOf(false) }

    CollapsibleAdvancedGroup(
        title = "External Cloud TTS",
        subtitle = "Optional custom cloud text-to-speech endpoint",
        expanded = showAdvancedTts,
        onToggle = { showAdvancedTts = !showAdvancedTts }
    ) {
        OutlinedTextField(
            value = settings.customTtsUrl,
            onValueChange = { url -> onUpdate { it.copy(customTtsUrl = url) } },
            label = { Text("Custom TTS API URL (optional)") },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = settings.customTtsKey,
            onValueChange = { key -> onUpdate { it.copy(customTtsKey = key) } },
            label = { Text("Custom TTS API Key (masked)") },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            visualTransformation = if (showTtsKey) VisualTransformation.None else PasswordVisualTransformation(),
            trailingIcon = {
                IconButton(onClick = { showTtsKey = !showTtsKey }) {
                    Icon(
                        imageVector = if (showTtsKey) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                        contentDescription = "Toggle key visibility"
                    )
                }
            },
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun DatabaseAndBackupTab(
    settings: AppSettings,
    isOfflineMode: Boolean,
    userEmail: String?,
    totalNotebooksCount: Int,
    totalAllEntriesCount: Int,
    isSigningInToCloud: Boolean,
    isTesting: Boolean,
    onUpdate: ((AppSettings) -> AppSettings) -> Unit,
    onTestSupabase: () -> Unit,
    onSyncSupabase: () -> Unit,
    onSignInToCloud: () -> Unit,
    onSignOut: () -> Unit,
    onExportCsv: () -> Unit,
    onPrintPdf: () -> Unit,
    onExportAllJson: () -> Unit,
    onImportBackup: () -> Unit,
    onLoadSampleWords: () -> Unit,
    onResetToDefaults: () -> Unit,
    onClearAllKeys: () -> Unit,
    onNotify: (String) -> Unit
) {
    val clipboardManager = LocalClipboardManager.current
    var showSupabaseSection by rememberSaveable { mutableStateOf(settings.enableSupabaseSync) }
    var showSupabaseKey by remember { mutableStateOf(false) }
    var showSqlScript by remember { mutableStateOf(false) }

    SettingsCardGroup(
        title = if (isOfflineMode) "OFFLINE STORAGE & CLOUD ACCOUNT" else "CLOUD SYNC",
        containerColor = if (isOfflineMode) {
            MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.24f)
        } else {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.22f)
        }
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            SettingsIconBadge(
                icon = if (isOfflineMode) Icons.Outlined.PhoneAndroid else Icons.Outlined.CloudDone,
                accent = !isOfflineMode
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = if (isOfflineMode) {
                        "Offline Mode · Stored on This Device"
                    } else {
                        "Google Cloud Sync Active"
                    },
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = if (isOfflineMode) {
                        val nbLabel = if (totalNotebooksCount == 1) "1 local notebook" else "$totalNotebooksCount local notebooks"
                        val wordLabel = if (totalAllEntriesCount == 1) "1 word" else "$totalAllEntriesCount words"
                        "$nbLabel · $wordLabel stored privately in Room SQLite. Online dictionary & AI smart-fill still work when connected."
                    } else {
                        val acct = userEmail?.takeIf { it.isNotBlank() }?.let { "Signed in as $it · " }.orEmpty()
                        "${acct}Notebooks are cached locally and synced automatically across your devices."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (isOfflineMode) {
            FilledTonalButton(
                onClick = onSignInToCloud,
                enabled = !isSigningInToCloud,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("settings_sign_in_google_button")
            ) {
                if (isSigningInToCloud) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.auth_signing_in))
                } else {
                    Icon(
                        imageVector = Icons.Outlined.CloudUpload,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Sign in with Google & Sync")
                }
            }
        } else {
            OutlinedButton(
                onClick = onSignOut,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(46.dp)
                    .testTag("settings_sign_out_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.Logout,
                    contentDescription = null,
                    modifier = Modifier.size(17.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("Sign Out")
            }
        }
    }

    SettingsCardGroup(title = "BACKUP & EXPORT") {
        SettingsActionListRow(
            icon = Icons.Outlined.Download,
            title = "Export Full Backup (JSON)",
            subtitle = "Save all notebooks and entries to a portable backup file",
            onClick = onExportAllJson
        )
        SettingsCardDivider()
        SettingsActionListRow(
            icon = Icons.Outlined.Download,
            title = "Export Current Notebook (CSV)",
            subtitle = "Download the active notebook for Excel or Sheets",
            onClick = onExportCsv
        )
        SettingsCardDivider()
        SettingsActionListRow(
            icon = Icons.Outlined.Upload,
            title = "Import CSV or JSON",
            subtitle = "Restore a backup or bring in vocabulary lists",
            onClick = onImportBackup
        )
        SettingsCardDivider()
        SettingsActionListRow(
            icon = Icons.Outlined.Print,
            title = "Print / PDF View",
            subtitle = "Format the current notebook for printing or PDF export",
            onClick = onPrintPdf
        )
        SettingsCardDivider()
        SettingsActionListRow(
            icon = Icons.Outlined.LibraryAdd,
            title = "Add Sample Words",
            subtitle = "Populate 3 starter entries in the active notebook",
            onClick = onLoadSampleWords
        )
    }

    CollapsibleAdvancedGroup(
        title = "Supabase Mirror (PostgreSQL)",
        subtitle = "Optional secondary database sync to your own Supabase project",
        expanded = showSupabaseSection,
        onToggle = { showSupabaseSection = !showSupabaseSection }
    ) {
        SettingsSwitchRow(
            title = "Enable Supabase Mirror",
            subtitle = "Push notebooks & entries to your Supabase instance",
            checked = settings.enableSupabaseSync,
            onCheckedChange = { checked -> onUpdate { it.copy(enableSupabaseSync = checked) } }
        )

        AnimatedVisibility(visible = settings.enableSupabaseSync) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = settings.supabaseUrl,
                    onValueChange = { url -> onUpdate { it.copy(supabaseUrl = url) } },
                    label = { Text("Supabase Project URL") },
                    placeholder = { Text("https://xxxx.supabase.co") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = settings.supabaseAnonKey,
                    onValueChange = { key -> onUpdate { it.copy(supabaseAnonKey = key) } },
                    label = { Text("Supabase Anon Key") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    visualTransformation = if (showSupabaseKey) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showSupabaseKey = !showSupabaseKey }) {
                            Icon(
                                imageVector = if (showSupabaseKey) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                contentDescription = "Toggle key visibility"
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(
                        onClick = onTestSupabase,
                        enabled = !isTesting,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                    ) {
                        Text("Test")
                    }
                    Button(
                        onClick = onSyncSupabase,
                        enabled = !isTesting,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                    ) {
                        Icon(Icons.Outlined.CloudSync, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Sync Now")
                    }
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showSqlScript = !showSqlScript },
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Supabase SQL Schema Setup Script",
                                style = MaterialTheme.typography.labelLarge
                            )
                            Icon(
                                imageVector = if (showSqlScript) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                contentDescription = null
                            )
                        }
                        AnimatedVisibility(visible = showSqlScript) {
                            Column(modifier = Modifier.padding(top = 10.dp)) {
                                Text(
                                    text = SupabaseSyncService.SQL_SETUP_SCRIPT,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 10.5.sp
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(10.dp))
                                        .padding(10.dp)
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                OutlinedButton(
                                    onClick = {
                                        clipboardManager.setText(AnnotatedString(SupabaseSyncService.SQL_SETUP_SCRIPT))
                                        onNotify("Copied SQL schema to clipboard.")
                                    },
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(15.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Copy SQL Script")
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    SettingsCardGroup(title = "SECURITY & RESET") {
        SettingsActionListRow(
            icon = Icons.Outlined.KeyOff,
            title = "Clear Saved API Keys",
            subtitle = "Remove any custom endpoint keys stored on this device",
            onClick = onClearAllKeys
        )
        SettingsCardDivider()
        SettingsActionListRow(
            icon = Icons.Outlined.RestartAlt,
            title = "Reset All Notebooks to Defaults",
            subtitle = "Replace all notebooks with the starter notebook and 3 sample words",
            destructive = true,
            onClick = onResetToDefaults
        )
    }
}

@Composable
private fun SettingsCardGroup(
    title: String,
    containerColor: Color = MaterialTheme.colorScheme.surface,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 1.1.sp
            ),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 6.dp)
        )
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = containerColor,
            border = BorderStroke(0.7.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.75f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                content = content
            )
        }
    }
}

@Composable
private fun CollapsibleAdvancedGroup(
    title: String,
    subtitle: String,
    expanded: Boolean,
    onToggle: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(0.7.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.75f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggle)
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                SettingsIconBadge(icon = Icons.Outlined.Tune)
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(text = title, style = MaterialTheme.typography.titleSmall)
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Icon(
                    imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    SettingsCardDivider()
                    content()
                }
            }
        }
    }
}

@Composable
private fun SettingsIconBadge(
    icon: ImageVector,
    accent: Boolean = false,
    destructive: Boolean = false
) {
    val bg = when {
        destructive -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f)
        accent -> MaterialTheme.colorScheme.primaryContainer
        else -> MaterialTheme.colorScheme.surfaceContainerLow
    }
    val fg = when {
        destructive -> MaterialTheme.colorScheme.error
        accent -> MaterialTheme.colorScheme.onPrimaryContainer
        else -> MaterialTheme.colorScheme.primary
    }
    Box(
        modifier = Modifier
            .size(38.dp)
            .clip(CircleShape)
            .background(bg),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = fg,
            modifier = Modifier.size(19.dp)
        )
    }
}

@Composable
private fun SettingsActionListRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    destructive: Boolean = false,
    onClick: () -> Unit,
    testTag: String? = null
) {
    val base = Modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(12.dp))
        .clickable(onClick = onClick)
        .padding(vertical = 4.dp)
    Row(
        modifier = if (testTag != null) base.testTag(testTag) else base,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        SettingsIconBadge(icon = icon, destructive = destructive)
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = if (destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
private fun SettingsChoicePill(
    label: String,
    icon: ImageVector?,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String? = null
) {
    val bg by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
        label = "choice_pill_bg"
    )
    val base = Modifier.height(38.dp)
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        color = bg,
        border = if (selected) {
            BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f))
        } else {
            null
        },
        modifier = if (testTag != null) base.testTag(testTag) else base
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (selected) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.size(16.dp)
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
            )
        }
    }
}

@Composable
private fun SettingsCardDivider() {
    HorizontalDivider(
        thickness = 0.7.dp,
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
    )
}

@Composable
private fun LongmanMetaBadge(
    text: String,
    accent: Boolean = false
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (accent) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.75f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
        border = BorderStroke(0.6.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = JetBrainsMonoFontFamily
            ),
            color = if (accent) {
                MaterialTheme.colorScheme.onPrimaryContainer
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String? = null
) {
    val base = Modifier
        .fillMaxWidth()
        .alpha(if (enabled) 1f else 0.5f)
        .clip(RoundedCornerShape(12.dp))
        .clickable(enabled = enabled) { onCheckedChange(!checked) }
        .padding(vertical = 2.dp)
    Row(
        modifier = if (testTag != null) base.testTag(testTag) else base,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(text = title, style = MaterialTheme.typography.titleSmall)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(checked = checked, enabled = enabled, onCheckedChange = onCheckedChange)
    }
}
