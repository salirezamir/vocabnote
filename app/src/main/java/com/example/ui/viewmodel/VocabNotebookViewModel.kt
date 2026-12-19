package com.example.ui.viewmodel

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.audio.VoiceOption
import com.example.data.audio.WordAudioPlayer
import com.example.data.export.NotebookExportPrintService
import com.example.data.firebase.VocabFirestoreRepository
import com.example.data.local.LdoceSuggestion
import com.example.data.local.LongmanSqliteDictionaryService
import com.example.data.local.VocabLocalRepository
import com.example.data.model.DuplicateWordException
import com.example.data.model.MasteryStatus
import com.example.data.model.Notebook
import com.example.data.model.SrsState
import com.example.data.model.TableColumn
import com.example.data.model.VocabEntry
import com.example.data.model.VocabRepository
import com.example.data.model.VocabWordUniqueness
import com.example.data.remote.DictionaryAndDatamuseService
import com.example.data.remote.GeminiSmartFillService
import com.example.data.remote.SupabaseSyncService
import com.example.data.remote.VocabTextQuality
import com.example.data.settings.AppSettings
import com.example.data.settings.SettingsRepository
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class NotebookViewMode(val label: String) {
    TABLE("Table"),
    CARDS("Cards"),
    FLASHCARD("Study")
}

sealed interface DataLoadState<out T> {
    data object Loading : DataLoadState<Nothing>
    data class Success<T>(val data: T) : DataLoadState<T>
    data class Error(val message: String) : DataLoadState<Nothing>
}

@Immutable
data class LongmanImportUiState(
    val isInstalled: Boolean = false,
    val isImporting: Boolean = false,
    val progress: Float = 0f,
    val stageLabel: String = "",
    val errorMessage: String? = null
)

@Immutable
data class VocabUiState(
    val isLoading: Boolean = true,
    val isOfflineMode: Boolean = false,
    val errorMessage: String? = null,
    val notebooks: List<Notebook> = emptyList(),
    val allEntries: List<VocabEntry> = emptyList(),
    val selectedNotebookId: String? = null,
    val showAllNotebooks: Boolean = false,
    val searchQuery: String = "",
    val masteryFilter: MasteryStatus? = null,
    val viewMode: NotebookViewMode = NotebookViewMode.TABLE,
    val hiddenColumns: Set<TableColumn> = emptySet(),
    val revealedCells: Set<String> = emptySet(),
    val autoFillingIds: Set<String> = emptySet(),
    val isBusyBatchAction: Boolean = false,
    val speakingKey: String? = null,
    val settings: AppSettings = AppSettings(),
    val availableVoices: List<VoiceOption> = emptyList(),
    val snackbarMessage: String? = null,
    val testStatusMessage: String? = null,
    val isTestingConnection: Boolean = false,
    val longmanImportState: LongmanImportUiState = LongmanImportUiState(),
    val longmanSuggestions: List<LdoceSuggestion> = emptyList()
) {
    val activeNotebook: Notebook? by lazy(LazyThreadSafetyMode.NONE) {
        notebooks.firstOrNull { it.id == selectedNotebookId } ?: notebooks.firstOrNull()
    }

    val notebookScopedEntries: List<VocabEntry> by lazy(LazyThreadSafetyMode.NONE) {
        val activeId = activeNotebook?.id
        if (showAllNotebooks || activeId == null) {
            allEntries
        } else {
            allEntries.filter { it.notebookId == activeId }
        }
    }

    val filteredEntries: List<VocabEntry> by lazy(LazyThreadSafetyMode.NONE) {
        val q = searchQuery.trim()
        if (masteryFilter == null && q.isEmpty()) {
            notebookScopedEntries
        } else {
            notebookScopedEntries.filter { entry ->
                val matchesMastery = masteryFilter == null || entry.parsedMastery == masteryFilter
                val matchesQuery = q.isEmpty() ||
                    entry.word.contains(q, ignoreCase = true) ||
                    entry.pronunciation.contains(q, ignoreCase = true) ||
                    entry.meaning.contains(q, ignoreCase = true) ||
                    entry.example.contains(q, ignoreCase = true) ||
                    entry.wordFamily.any { it.contains(q, ignoreCase = true) } ||
                    entry.synonyms.any { it.contains(q, ignoreCase = true) } ||
                    entry.antonyms.any { it.contains(q, ignoreCase = true) } ||
                    entry.collocations.any { it.contains(q, ignoreCase = true) }
                matchesMastery && matchesQuery
            }
        }
    }
}

class VocabNotebookViewModel(
    private val repository: VocabRepository,
    val isOfflineMode: Boolean,
    private val settingsRepository: SettingsRepository,
    private val dictionaryService: DictionaryAndDatamuseService,
    private val longmanService: LongmanSqliteDictionaryService,
    private val geminiService: GeminiSmartFillService,
    private val supabaseService: SupabaseSyncService,
    private val audioPlayer: WordAudioPlayer
) : ViewModel() {

    private var longmanImportJob: Job? = null
    private var suggestionJob: Job? = null

    private val notebooksFlow: StateFlow<DataLoadState<List<Notebook>>> = repository.observeNotebooks()
        .map<List<Notebook>, DataLoadState<List<Notebook>>> { DataLoadState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            emit(DataLoadState.Error(rootError.message ?: "Failed to load notebooks"))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), DataLoadState.Loading)

    private val entriesFlow: StateFlow<DataLoadState<List<VocabEntry>>> = repository.observeEntries()
        .map<List<VocabEntry>, DataLoadState<List<VocabEntry>>> { DataLoadState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            emit(DataLoadState.Error(rootError.message ?: "Failed to load vocabulary entries"))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), DataLoadState.Loading)

    private val settingsFlow: StateFlow<AppSettings> = settingsRepository.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), AppSettings())

    private data class LocalControls(
        val selectedNotebookId: String? = null,
        val showAllNotebooks: Boolean = false,
        val searchQuery: String = "",
        val masteryFilter: MasteryStatus? = null,
        val viewMode: NotebookViewMode = NotebookViewMode.TABLE,
        val hiddenColumns: Set<TableColumn> = emptySet(),
        val revealedCells: Set<String> = emptySet(),
        val autoFillingIds: Set<String> = emptySet(),
        val isBusyBatchAction: Boolean = false,
        val snackbarMessage: String? = null,
        val testStatusMessage: String? = null,
        val isTestingConnection: Boolean = false,
        val longmanImportState: LongmanImportUiState = LongmanImportUiState(),
        val longmanSuggestions: List<LdoceSuggestion> = emptyList()
    )

    private val _controls = MutableStateFlow(
        LocalControls(
            longmanImportState = LongmanImportUiState(
                isInstalled = longmanService.isDatabaseInstalled()
            )
        )
    )

    private val dataBundle = combine(notebooksFlow, entriesFlow, settingsFlow) { nbs, entries, settings ->
        Triple(nbs, entries, settings)
    }

    private val audioBundle = combine(audioPlayer.speakingKey, audioPlayer.availableVoices) { speaking, voices ->
        speaking to voices
    }

    val uiState: StateFlow<VocabUiState> = combine(
        dataBundle,
        _controls,
        audioBundle
    ) { (nbState, entryState, settings), controls, (speakingKey, voices) ->
        val isLoading = nbState is DataLoadState.Loading || entryState is DataLoadState.Loading
        val error = (nbState as? DataLoadState.Error)?.message ?: (entryState as? DataLoadState.Error)?.message
        val notebooks = (nbState as? DataLoadState.Success)?.data.orEmpty()
        val entries = (entryState as? DataLoadState.Success)?.data.orEmpty()
        val resolvedSelectedId = controls.selectedNotebookId?.takeIf { id -> notebooks.any { it.id == id } }
            ?: notebooks.firstOrNull()?.id

        VocabUiState(
            isLoading = isLoading,
            isOfflineMode = isOfflineMode,
            errorMessage = error,
            notebooks = notebooks,
            allEntries = entries,
            selectedNotebookId = resolvedSelectedId,
            showAllNotebooks = controls.showAllNotebooks,
            searchQuery = controls.searchQuery,
            masteryFilter = controls.masteryFilter,
            viewMode = controls.viewMode,
            hiddenColumns = controls.hiddenColumns,
            revealedCells = controls.revealedCells,
            autoFillingIds = controls.autoFillingIds,
            isBusyBatchAction = controls.isBusyBatchAction,
            speakingKey = speakingKey,
            settings = settings,
            availableVoices = voices,
            snackbarMessage = controls.snackbarMessage,
            testStatusMessage = controls.testStatusMessage,
            isTestingConnection = controls.isTestingConnection,
            longmanImportState = controls.longmanImportState,
            longmanSuggestions = controls.longmanSuggestions
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = VocabUiState(isOfflineMode = isOfflineMode)
    )

    init {
        viewModelScope.launch {
            val seedResult = repository.ensureInitialSeeded()
            seedResult.onSuccess { seededId ->
                if (!seededId.isNullOrBlank()) {
                    _controls.update { current ->
                        if (current.selectedNotebookId == null) current.copy(selectedNotebookId = seededId) else current
                    }
                }
            }.onFailure { err ->
                postMessage("Could not initialize notebook: ${err.localizedMessage ?: "error"}")
            }
        }
    }

    fun selectNotebook(notebookId: String) {
        _controls.update { it.copy(selectedNotebookId = notebookId, showAllNotebooks = false) }
    }

    fun selectAllNotebooks() {
        _controls.update { it.copy(showAllNotebooks = true) }
    }

    fun updateSearchQuery(query: String) {
        _controls.update { it.copy(searchQuery = query) }
    }

    fun setMasteryFilter(status: MasteryStatus?) {
        _controls.update { it.copy(masteryFilter = status) }
    }

    fun setViewMode(mode: NotebookViewMode) {
        _controls.update { it.copy(viewMode = mode) }
    }

    fun toggleColumnVisibility(column: TableColumn) {
        if (column == TableColumn.WORD) return // Keep headword visible as anchor
        _controls.update { state ->
            val next = if (column in state.hiddenColumns) {
                state.hiddenColumns - column
            } else {
                state.hiddenColumns + column
            }
            state.copy(hiddenColumns = next, revealedCells = emptySet())
        }
    }

    fun toggleRevealCell(entryId: String, column: TableColumn) {
        val key = "$entryId:${column.key}"
        _controls.update { state ->
            val next = if (key in state.revealedCells) state.revealedCells - key else state.revealedCells + key
            state.copy(revealedCells = next)
        }
    }

    fun clearHiddenColumns() {
        _controls.update { it.copy(hiddenColumns = emptySet(), revealedCells = emptySet()) }
    }

    fun applyQuizPresetHideMeanings() {
        _controls.update {
            it.copy(
                hiddenColumns = setOf(TableColumn.MEANING, TableColumn.EXAMPLE, TableColumn.SYNONYMS_ANTONYMS),
                revealedCells = emptySet()
            )
        }
    }

    fun quickAddWord(rawWord: String, triggerAutoLookup: Boolean) {
        val cleaned = VocabWordUniqueness.cleanWord(rawWord)
        if (cleaned.isEmpty()) return
        val state = uiState.value
        val notebookId = state.activeNotebook?.id
        if (notebookId == null) {
            postMessage("Create or select a notebook first.")
            return
        }

        val normalizedWord = cleaned.replaceFirstChar { it.uppercaseChar() }
        val existing = VocabWordUniqueness.findDuplicate(normalizedWord, state.allEntries)
        if (existing != null) {
            val nbName = state.notebooks.firstOrNull { it.id == existing.notebookId }?.name
            postMessage(DuplicateWordException(normalizedWord, nbName).message ?: "\"$normalizedWord\" already exists.")
            return
        }

        val newEntry = VocabEntry(
            notebookId = notebookId,
            word = normalizedWord,
            masteryStatus = MasteryStatus.NEW.name
        )

        viewModelScope.launch {
            val addResult = repository.addEntry(notebookId, newEntry)
            addResult.onSuccess { entryId ->
                if (triggerAutoLookup) {
                    val created = newEntry.copy(id = entryId)
                    autoFillEntry(created, forceAi = false)
                } else {
                    postMessage("Added \"$normalizedWord\" to notebook.")
                }
            }.onFailure { err ->
                postMessage(err.localizedMessage ?: "Failed to add word.")
            }
        }
    }

    fun autoFillEntry(entry: VocabEntry, forceAi: Boolean = false) {
        if (entry.id.isBlank() || entry.word.isBlank()) return
        val settings = uiState.value.settings
        _controls.update { it.copy(autoFillingIds = it.autoFillingIds + entry.id) }

        viewModelScope.launch {
            try {
                val useLongman = settings.useLongmanOfflineDb && longmanService.isDatabaseInstalled()
                val dictResult = if (useLongman) {
                    longmanService.lookupWord(entry.word)
                } else {
                    dictionaryService.lookupWord(entry.word, settings)
                }

                // Smart re-lookup merge: upgrade incomplete or noisy existing fields while preserving valid manual entries
                var pronunciation = dictResult.pronunciation.ifBlank { VocabTextQuality.cleanText(entry.pronunciation) }
                var audioUrl = if (useLongman) {
                    "" // Built-in Android TTS plays pronunciation for Longman offline entries
                } else {
                    dictResult.audioUrl.ifBlank { entry.audioUrl.trim() }
                }

                val existingCleanWordFamily = VocabTextQuality.sanitizeWordFamily(entry.wordFamily, entry.word)
                val freshCleanWordFamily = VocabTextQuality.sanitizeWordFamily(dictResult.wordFamily, entry.word)
                var wordFamily = when {
                    freshCleanWordFamily.isNotEmpty() && (existingCleanWordFamily.isEmpty() || freshCleanWordFamily.size >= existingCleanWordFamily.size) -> freshCleanWordFamily
                    existingCleanWordFamily.isNotEmpty() -> existingCleanWordFamily
                    else -> freshCleanWordFamily
                }

                val existingMeaningClean = VocabTextQuality.cleanMultilineMeaning(entry.meaning)
                val existingMeaningLines = existingMeaningClean.split('\n').count { it.isNotBlank() }
                val freshMeaningClean = VocabTextQuality.cleanMultilineMeaning(dictResult.meaning)
                val freshMeaningLines = freshMeaningClean.split('\n').count { it.isNotBlank() }
                var meaning = when {
                    freshMeaningClean.isNotBlank() && (existingMeaningClean.isBlank() || freshMeaningLines > existingMeaningLines) -> freshMeaningClean
                    existingMeaningClean.isNotBlank() -> existingMeaningClean
                    else -> freshMeaningClean
                }

                var synonyms = if (dictResult.synonyms.isNotEmpty()) {
                    VocabTextQuality.filterRareDatamuseSynonyms(dictResult.synonyms + entry.synonyms, entry.word).take(6)
                } else {
                    VocabTextQuality.filterRareDatamuseSynonyms(entry.synonyms, entry.word).take(6)
                }
                var antonyms = if (dictResult.antonyms.isNotEmpty()) {
                    (dictResult.antonyms + entry.antonyms).distinctBy { it.lowercase() }.take(6)
                } else {
                    entry.antonyms.distinctBy { it.lowercase() }.take(6)
                }

                val existingCollocationsNoisy = VocabTextQuality.containsNoisyCollocation(entry.collocations, entry.word, antonyms)
                val existingCleanCollocations = VocabTextQuality.sanitizeCollocations(entry.collocations, entry.word, antonyms, maxCount = 4)
                val dictCleanCollocations = VocabTextQuality.sanitizeCollocations(dictResult.collocations, entry.word, antonyms, maxCount = 4)
                var collocations = when {
                    dictCleanCollocations.isNotEmpty() && (existingCleanCollocations.isEmpty() || existingCollocationsNoisy) -> dictCleanCollocations
                    existingCleanCollocations.isNotEmpty() && !existingCollocationsNoisy -> existingCleanCollocations
                    else -> dictCleanCollocations
                }

                val existingCleanExample = VocabTextQuality.cleanMultilineExample(entry.example)
                val existingExampleIsFull = VocabTextQuality.hasCleanFullSentenceExample(existingCleanExample)
                val freshCleanExample = VocabTextQuality.cleanMultilineExample(dictResult.example)
                var example = when {
                    dictResult.hasFullSentenceExample && (!existingExampleIsFull || existingCleanExample.isBlank()) -> freshCleanExample
                    existingExampleIsFull -> existingCleanExample
                    freshCleanExample.isNotBlank() -> freshCleanExample
                    else -> existingCleanExample
                }

                val usedSources = dictResult.sourcesUsed.toMutableList()
                var aiWarning: String? = null

                // Quality gate: when AI Smart-Fill is enabled, invoke Gemini AI only for missing gaps or noisy online data
                val needsWordFamily = VocabTextQuality.isWeakOrFakeWordFamily(wordFamily, entry.word)
                val needsPronunciation = pronunciation.isBlank()
                val needsSynonyms = synonyms.isEmpty() || dictResult.hasUnverifiedDatamuseSynonyms
                val needsAntonyms = antonyms.isEmpty()
                val needsCollocations = if (useLongman) {
                    collocations.isEmpty() || VocabTextQuality.containsNoisyCollocation(collocations, entry.word, antonyms)
                } else {
                    collocations.size < 4 ||
                        dictResult.hasRawNoisyCollocations ||
                        VocabTextQuality.containsNoisyCollocation(collocations, entry.word, antonyms)
                }
                val needsExample = !VocabTextQuality.hasCleanFullSentenceExample(example)
                val needsMeaning = meaning.isBlank()

                val hasGapsOrNoise = needsWordFamily || needsPronunciation || needsSynonyms ||
                    needsAntonyms || needsCollocations || needsExample || needsMeaning
                val shouldRunAi = forceAi || (settings.enableAiSmartFill && hasGapsOrNoise)

                if (shouldRunAi) {
                    val aiResult = geminiService.enrichWord(
                        word = entry.word,
                        existingMeaning = meaning,
                        settings = settings,
                        detectedPartsOfSpeech = dictResult.detectedPartsOfSpeech,
                        primaryPartOfSpeech = dictResult.primaryPartOfSpeech
                    )
                    aiResult.onSuccess { ai ->
                        var meaningReplacedByAi = false
                        if ((forceAi || needsPronunciation) && ai.pronunciation.isNotBlank()) {
                            pronunciation = ai.pronunciation
                        }
                        if ((forceAi || needsWordFamily) && ai.wordFamily.isNotEmpty()) {
                            wordFamily = ai.wordFamily
                        }
                        if ((forceAi || needsMeaning) && ai.meaning.isNotBlank()) {
                            meaning = ai.meaning
                            meaningReplacedByAi = true
                        }
                        // Replace uncontextualized Datamuse synonyms or fill missing synonyms with primary-POS AI synonyms
                        if (ai.synonyms.isNotEmpty() && (forceAi || needsSynonyms || dictResult.hasUnverifiedDatamuseSynonyms)) {
                            synonyms = ai.synonyms.take(5)
                        }
                        if ((forceAi || needsAntonyms) && ai.antonyms.isNotEmpty()) {
                            antonyms = ai.antonyms.take(5)
                        }
                        // Replace noisy Datamuse collocations or fill missing Longman collocations with 4 idiomatic AI collocations
                        if (ai.collocations.isNotEmpty() && (forceAi || needsCollocations || dictResult.hasRawNoisyCollocations)) {
                            collocations = VocabTextQuality.sanitizeCollocations(
                                collocations = ai.collocations,
                                targetWord = entry.word,
                                antonyms = antonyms,
                                maxCount = 4
                            )
                        }
                        if ((forceAi || needsExample || meaningReplacedByAi) && ai.example.isNotBlank()) {
                            example = ai.example
                        }
                        usedSources.add("Gemini AI")
                    }.onFailure { err ->
                        aiWarning = err.localizedMessage
                    }
                }

                val updated = entry.copy(
                    pronunciation = VocabTextQuality.cleanText(VocabTextQuality.unescapeNewlines(pronunciation)),
                    audioUrl = audioUrl,
                    wordFamily = VocabTextQuality.sanitizeWordFamily(wordFamily, entry.word),
                    meaning = VocabTextQuality.cleanMultilineMeaning(meaning),
                    synonyms = VocabTextQuality.filterRareDatamuseSynonyms(synonyms, entry.word).take(6),
                    antonyms = antonyms.map { VocabTextQuality.cleanText(it) }.filter { it.isNotBlank() }.distinctBy { it.lowercase() }.take(6),
                    collocations = VocabTextQuality.sanitizeCollocations(collocations, entry.word, antonyms, maxCount = 4),
                    example = VocabTextQuality.cleanMultilineExample(example)
                )

                val saveResult = repository.updateEntry(updated)
                saveResult.onSuccess {
                    val msg = when {
                        usedSources.isNotEmpty() -> "Auto-filled \"${entry.word}\" via ${usedSources.joinToString(" + ")}."
                        aiWarning != null -> "Dictionary lookup returned no match (${aiWarning}). Edit cells manually."
                        else -> dictResult.warningMessage ?: "No external data found for \"${entry.word}\". Edit cells manually."
                    }
                    postMessage(msg)
                }.onFailure { err ->
                    postMessage("Save failed: ${err.localizedMessage ?: "error"}")
                }
            } finally {
                _controls.update { it.copy(autoFillingIds = it.autoFillingIds - entry.id) }
            }
        }
    }

    fun autoFillAllInCurrentNotebook() {
        val entries = uiState.value.filteredEntries
        if (entries.isEmpty()) return
        viewModelScope.launch {
            _controls.update { it.copy(isBusyBatchAction = true) }
            try {
                entries.forEach { entry ->
                    autoFillEntry(entry, forceAi = false)
                }
                postMessage("Refreshing ${entries.size} words...")
            } finally {
                _controls.update { it.copy(isBusyBatchAction = false) }
            }
        }
    }

    fun updateEntry(updated: VocabEntry) {
        val cleanWord = VocabWordUniqueness.cleanWord(updated.word)
        if (cleanWord.isEmpty()) {
            postMessage("Word cannot be empty.")
            return
        }
        val state = uiState.value
        val existing = VocabWordUniqueness.findDuplicate(cleanWord, state.allEntries, excludeEntryId = updated.id)
        if (existing != null) {
            val nbName = state.notebooks.firstOrNull { it.id == existing.notebookId }?.name
            postMessage(DuplicateWordException(cleanWord, nbName).message ?: "\"$cleanWord\" already exists.")
            return
        }

        val sanitized = updated.copy(
            word = cleanWord,
            meaning = VocabTextQuality.cleanMultilineMeaning(updated.meaning),
            example = VocabTextQuality.cleanMultilineExample(updated.example)
        )
        viewModelScope.launch {
            repository.updateEntry(sanitized).onFailure { err ->
                postMessage(err.localizedMessage ?: "Could not save edit.")
            }
        }
    }

    fun cycleMastery(entry: VocabEntry) {
        val next = entry.parsedMastery.next()
        viewModelScope.launch {
            repository.updateMastery(entry.id, next).onFailure { err ->
                postMessage(err.localizedMessage ?: "Failed to update mastery status.")
            }
        }
    }

    fun setMastery(entry: VocabEntry, status: MasteryStatus) {
        viewModelScope.launch {
            repository.updateMastery(entry.id, status).onFailure { err ->
                postMessage(err.localizedMessage ?: "Failed to update mastery status.")
            }
        }
    }

    fun recordStudyReview(entry: VocabEntry, srsState: SrsState) {
        viewModelScope.launch {
            repository.updateStudyReview(entry.id, srsState).onFailure { err ->
                postMessage(err.localizedMessage ?: "Failed to save study review.")
            }
        }
    }

    fun deleteEntry(entryId: String) {
        viewModelScope.launch {
            repository.deleteEntry(entryId).onSuccess {
                postMessage("Word removed.")
            }.onFailure { err ->
                postMessage(err.localizedMessage ?: "Could not delete entry.")
            }
        }
    }

    fun createNotebook(name: String) {
        val clean = name.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch {
            repository.createNotebook(clean).onSuccess { newId ->
                _controls.update { it.copy(selectedNotebookId = newId, showAllNotebooks = false) }
                postMessage("Created notebook \"$clean\".")
            }.onFailure { err ->
                postMessage(err.localizedMessage ?: "Failed to create notebook.")
            }
        }
    }

    fun renameNotebook(notebookId: String, newName: String) {
        val clean = newName.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch {
            repository.renameNotebook(notebookId, clean).onSuccess {
                postMessage("Renamed notebook to \"$clean\".")
            }.onFailure { err ->
                postMessage(err.localizedMessage ?: "Failed to rename notebook.")
            }
        }
    }

    fun deleteNotebook(notebookId: String) {
        val allNotebooks = uiState.value.notebooks
        if (allNotebooks.size <= 1) {
            postMessage("Keep at least one notebook. You can rename or clear it instead.")
            return
        }
        viewModelScope.launch {
            repository.deleteNotebookAndEntries(notebookId).onSuccess {
                val fallback = allNotebooks.firstOrNull { it.id != notebookId }?.id
                _controls.update { it.copy(selectedNotebookId = fallback, showAllNotebooks = false) }
                postMessage("Notebook deleted.")
            }.onFailure { err ->
                postMessage(err.localizedMessage ?: "Failed to delete notebook.")
            }
        }
    }

    fun clearCurrentNotebookEntries() {
        val activeId = uiState.value.activeNotebook?.id ?: return
        viewModelScope.launch {
            repository.clearEntriesInNotebook(activeId).onSuccess { count ->
                postMessage("Cleared $count word(s) from notebook.")
            }.onFailure { err ->
                postMessage(err.localizedMessage ?: "Could not clear notebook.")
            }
        }
    }

    fun loadSampleWordsIntoCurrentNotebook() {
        val activeId = uiState.value.activeNotebook?.id ?: return
        viewModelScope.launch {
            repository.seedSamplesIntoNotebook(activeId).onSuccess { addedCount ->
                val message = when {
                    addedCount >= 3 -> "Added $addedCount sample words (Opportunity, Mobile, Celebration)."
                    addedCount > 0 -> {
                        val skipped = (3 - addedCount).coerceAtLeast(0)
                        "Added $addedCount sample word(s) ($skipped already existed)."
                    }
                    else -> "All sample words already exist in your notebooks."
                }
                postMessage(message)
            }.onFailure { err ->
                postMessage(err.localizedMessage ?: "Could not load sample words.")
            }
        }
    }

    fun speakWord(entry: VocabEntry) {
        audioPlayer.speakWord(
            text = entry.word,
            audioUrl = entry.audioUrl,
            settings = uiState.value.settings,
            itemKey = "word:${entry.id}",
            onError = { postMessage(it) }
        )
    }

    fun speakExample(entry: VocabEntry) {
        if (entry.example.isBlank()) {
            postMessage("No example sentence yet.")
            return
        }
        audioPlayer.speakSentence(
            sentence = entry.example,
            settings = uiState.value.settings,
            itemKey = "example:${entry.id}",
            onError = { postMessage(it) }
        )
    }

    fun testVoicePlayback() {
        audioPlayer.speakSentence(
            sentence = "Opportunity favors the prepared mind.",
            settings = uiState.value.settings,
            itemKey = "settings:test_voice",
            onError = { postMessage(it) }
        )
    }

    fun toggleDarkMode() {
        viewModelScope.launch {
            settingsRepository.updateSettings { it.copy(darkMode = !it.darkMode) }
        }
    }

    fun updateSettings(transform: (AppSettings) -> AppSettings) {
        viewModelScope.launch {
            settingsRepository.updateSettings(transform)
        }
    }

    fun clearAllApiKeys() {
        viewModelScope.launch {
            settingsRepository.clearAllKeys()
            postMessage("Cleared all stored custom API keys.")
        }
    }

    fun testAiApi() {
        val settings = uiState.value.settings
        viewModelScope.launch {
            _controls.update { it.copy(isTestingConnection = true, testStatusMessage = "Testing AI connection...") }
            val result = geminiService.testConnection(settings)
            _controls.update {
                it.copy(
                    isTestingConnection = false,
                    testStatusMessage = result.fold(
                        onSuccess = { msg -> msg },
                        onFailure = { err -> "AI test failed: ${err.localizedMessage ?: "error"}" }
                    )
                )
            }
        }
    }

    fun testSupabaseConnection() {
        val settings = uiState.value.settings
        viewModelScope.launch {
            _controls.update { it.copy(isTestingConnection = true, testStatusMessage = "Testing Supabase connection...") }
            val result = supabaseService.testConnection(settings.supabaseUrl, settings.supabaseAnonKey)
            _controls.update {
                it.copy(
                    isTestingConnection = false,
                    testStatusMessage = result.fold(
                        onSuccess = { msg -> msg },
                        onFailure = { err -> err.localizedMessage ?: "Supabase test failed." }
                    )
                )
            }
        }
    }

    fun syncNowToSupabase() {
        val state = uiState.value
        viewModelScope.launch {
            _controls.update { it.copy(isTestingConnection = true, testStatusMessage = "Syncing to Supabase...") }
            val result = supabaseService.syncToSupabase(
                projectUrl = state.settings.supabaseUrl,
                anonKey = state.settings.supabaseAnonKey,
                notebooks = state.notebooks,
                entries = state.allEntries
            )
            val message = result.fold(
                onSuccess = { it },
                onFailure = { it.localizedMessage ?: "Supabase sync failed." }
            )
            _controls.update { it.copy(isTestingConnection = false, testStatusMessage = message) }
            postMessage(message)
        }
    }

    fun buildCurrentNotebookCsv(): String = NotebookExportPrintService.toCsv(uiState.value.notebookScopedEntries)

    fun buildFullBackupJson(): String = NotebookExportPrintService.toJsonBackup(
        notebooks = uiState.value.notebooks,
        entries = uiState.value.allEntries
    )

    fun importFromContent(rawText: String, fileName: String?) {
        val activeId = uiState.value.activeNotebook?.id
        viewModelScope.launch {
            try {
                val isJson = fileName?.endsWith(".json", ignoreCase = true) == true ||
                    rawText.trimStart().startsWith("{") || rawText.trimStart().startsWith("[")
                if (isJson) {
                    val parsed = NotebookExportPrintService.parseJsonBackup(rawText)
                    if (parsed.isEmpty()) {
                        postMessage("No vocabulary entries found in JSON file.")
                        return@launch
                    }
                    val totalCandidates = parsed.sumOf { (_, list) -> list.count { it.word.isNotBlank() } }
                    repository.importFullBackup(parsed).onSuccess { (nbs, words) ->
                        val skipped = (totalCandidates - words).coerceAtLeast(0)
                        val msg = if (skipped > 0) {
                            "Imported $nbs notebook(s) and $words word(s) ($skipped duplicate(s) skipped)."
                        } else {
                            "Imported $nbs notebook(s) and $words word(s)."
                        }
                        postMessage(msg)
                    }.onFailure { err ->
                        postMessage("Import failed: ${err.localizedMessage ?: "error"}")
                    }
                } else {
                    if (activeId == null) {
                        postMessage("Select a notebook before importing CSV.")
                        return@launch
                    }
                    val entries = NotebookExportPrintService.parseCsv(rawText)
                    if (entries.isEmpty()) {
                        postMessage("No valid rows found in CSV file.")
                        return@launch
                    }
                    val totalCandidates = entries.count { it.word.isNotBlank() }
                    repository.importEntriesIntoNotebook(activeId, entries).onSuccess { count ->
                        val skipped = (totalCandidates - count).coerceAtLeast(0)
                        val msg = when {
                            count == 0 && skipped > 0 -> "All $skipped word(s) in CSV already exist in your notebooks."
                            skipped > 0 -> "Imported $count word(s) from CSV ($skipped duplicate(s) skipped)."
                            else -> "Imported $count word(s) from CSV."
                        }
                        postMessage(msg)
                    }.onFailure { err ->
                        postMessage("CSV import failed: ${err.localizedMessage ?: "error"}")
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                postMessage("Could not parse file: ${e.localizedMessage ?: "invalid format"}")
            }
        }
    }

    fun resetAllToDefaults() {
        viewModelScope.launch {
            _controls.update { it.copy(isBusyBatchAction = true) }
            try {
                repository.resetAllToDefaults().onSuccess { nbId ->
                    _controls.update {
                        it.copy(
                            selectedNotebookId = nbId,
                            showAllNotebooks = false,
                            searchQuery = "",
                            masteryFilter = null,
                            hiddenColumns = emptySet(),
                            revealedCells = emptySet()
                        )
                    }
                    postMessage("Reset to default Vocabulary Notebook with sample words.")
                }.onFailure { err ->
                    postMessage("Reset failed: ${err.localizedMessage ?: "error"}")
                }
            } finally {
                _controls.update { it.copy(isBusyBatchAction = false) }
            }
        }
    }

    fun importLongmanDatabase(uri: Uri, fallbackName: String = "ldoce_sqlite") {
        longmanImportJob?.cancel()
        longmanImportJob = viewModelScope.launch {
            _controls.update {
                it.copy(
                    longmanImportState = LongmanImportUiState(
                        isInstalled = it.longmanImportState.isInstalled,
                        isImporting = true,
                        progress = 0.02f,
                        stageLabel = "Preparing Longman SQLite import…",
                        errorMessage = null
                    )
                )
            }
            val result = longmanService.importDatabaseFromUri(
                uri = uri,
                fallbackName = fallbackName,
                onProgress = { step ->
                    _controls.update { current ->
                        current.copy(
                            longmanImportState = current.longmanImportState.copy(
                                isImporting = true,
                                progress = step.progress,
                                stageLabel = step.stage,
                                errorMessage = null
                            )
                        )
                    }
                }
            )
            result.onSuccess { meta ->
                settingsRepository.updateSettings {
                    it.copy(
                        useLongmanOfflineDb = true,
                        longmanDbFileName = meta.fileName,
                        longmanDbEntryCount = meta.entryCount,
                        longmanDbSizeBytes = meta.sizeBytes,
                        longmanDbIndexed = meta.indexed
                    )
                }
                val formatPrefix = if (meta.sourceFormat.isCompressed) {
                    "Decompressed ${meta.sourceFormat.displayName} & imported Longman DB"
                } else {
                    "Imported Longman DB"
                }
                val pvPart = if (meta.phrasalVerbCount > 0) " · ${meta.phrasalVerbCount} phrasal verbs" else ""
                _controls.update {
                    it.copy(
                        longmanImportState = LongmanImportUiState(
                            isInstalled = true,
                            isImporting = false,
                            progress = 1f,
                            stageLabel = "Ready",
                            errorMessage = null
                        ),
                        testStatusMessage = "$formatPrefix (${meta.entryCount} entries$pvPart) with fast search indexes."
                    )
                }
                postMessage("Longman offline dictionary ready (${meta.entryCount} entries$pvPart).")
            }.onFailure { err ->
                val message = err.localizedMessage ?: "Failed to import Longman SQLite database."
                _controls.update {
                    it.copy(
                        longmanImportState = LongmanImportUiState(
                            isInstalled = longmanService.isDatabaseInstalled(),
                            isImporting = false,
                            progress = 0f,
                            stageLabel = "",
                            errorMessage = message
                        )
                    )
                }
                postMessage(message)
            }
        }
    }

    fun removeLongmanDatabase() {
        longmanImportJob?.cancel()
        suggestionJob?.cancel()
        viewModelScope.launch {
            longmanService.deleteDatabase()
            settingsRepository.updateSettings {
                it.copy(
                    useLongmanOfflineDb = false,
                    longmanDbFileName = "",
                    longmanDbEntryCount = 0,
                    longmanDbSizeBytes = 0L,
                    longmanDbIndexed = false
                )
            }
            _controls.update {
                it.copy(
                    longmanImportState = LongmanImportUiState(isInstalled = false),
                    longmanSuggestions = emptyList(),
                    testStatusMessage = "Removed offline Longman SQLite database."
                )
            }
            postMessage("Removed Longman offline database.")
        }
    }

    fun testLongmanDatabase() {
        viewModelScope.launch {
            _controls.update { it.copy(isTestingConnection = true, testStatusMessage = "Testing Longman offline lookup…") }
            val result = longmanService.testSampleLookup()
            _controls.update {
                it.copy(
                    isTestingConnection = false,
                    testStatusMessage = result.fold(
                        onSuccess = { msg -> msg },
                        onFailure = { err -> "Longman DB check failed: ${err.localizedMessage ?: "error"}" }
                    )
                )
            }
        }
    }

    fun updateQuickAddSuggestions(rawQuery: String) {
        suggestionJob?.cancel()
        val settings = uiState.value.settings
        val trimmed = rawQuery.trim()
        if (!settings.useLongmanOfflineDb || !longmanService.isDatabaseInstalled() || trimmed.length < 2) {
            if (_controls.value.longmanSuggestions.isNotEmpty()) {
                _controls.update { it.copy(longmanSuggestions = emptyList()) }
            }
            return
        }
        suggestionJob = viewModelScope.launch {
            delay(110L)
            val hits = longmanService.suggestHeadwords(trimmed, limit = 8)
            _controls.update { it.copy(longmanSuggestions = hits) }
        }
    }

    fun clearQuickAddSuggestions() {
        suggestionJob?.cancel()
        if (_controls.value.longmanSuggestions.isNotEmpty()) {
            _controls.update { it.copy(longmanSuggestions = emptyList()) }
        }
    }

    fun clearSnackbar() {
        _controls.update { it.copy(snackbarMessage = null) }
    }

    fun clearTestStatus() {
        _controls.update { it.copy(testStatusMessage = null) }
    }

    fun postMessage(message: String) {
        _controls.update { it.copy(snackbarMessage = message) }
    }

    override fun onCleared() {
        longmanImportJob?.cancel()
        suggestionJob?.cancel()
        longmanService.close()
        audioPlayer.shutdown()
        super.onCleared()
    }

    companion object {
        fun provideFactory(
            context: Context,
            isOfflineMode: Boolean = false
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                val appContext = context.applicationContext
                val repo: VocabRepository = if (isOfflineMode) {
                    VocabLocalRepository(appContext)
                } else {
                    VocabFirestoreRepository(appContext)
                }
                return VocabNotebookViewModel(
                    repository = repo,
                    isOfflineMode = isOfflineMode,
                    settingsRepository = SettingsRepository(appContext),
                    dictionaryService = DictionaryAndDatamuseService(),
                    longmanService = LongmanSqliteDictionaryService(appContext),
                    geminiService = GeminiSmartFillService(),
                    supabaseService = SupabaseSyncService(),
                    audioPlayer = WordAudioPlayer(appContext)
                ) as T
            }
        }
    }
}
