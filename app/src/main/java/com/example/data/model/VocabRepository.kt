package com.example.data.model

import kotlinx.coroutines.flow.Flow

interface VocabRepository {
    fun observeNotebooks(): Flow<List<Notebook>>
    fun observeEntries(): Flow<List<VocabEntry>>
    suspend fun ensureInitialSeeded(): Result<String?>
    suspend fun createNotebook(name: String): Result<String>
    suspend fun renameNotebook(notebookId: String, newName: String): Result<Unit>
    suspend fun deleteNotebookAndEntries(notebookId: String): Result<Unit>
    suspend fun addEntry(notebookId: String, entry: VocabEntry): Result<String>
    suspend fun updateEntry(entry: VocabEntry): Result<Unit>
    suspend fun updateMastery(entryId: String, status: MasteryStatus): Result<Unit>
    suspend fun updateStudyReview(entryId: String, srsState: SrsState): Result<Unit>
    suspend fun deleteEntry(entryId: String): Result<Unit>
    suspend fun clearEntriesInNotebook(notebookId: String): Result<Int>
    suspend fun seedSamplesIntoNotebook(notebookId: String): Result<Int>
    suspend fun importEntriesIntoNotebook(notebookId: String, entries: List<VocabEntry>): Result<Int>
    suspend fun importFullBackup(notebooksWithEntries: List<Pair<String, List<VocabEntry>>>): Result<Pair<Int, Int>>
    suspend fun resetAllToDefaults(): Result<String>
}
