package com.example.data.local

import android.content.Context
import com.example.data.firebase.VocabFirestoreRepository
import com.example.data.model.Notebook
import com.example.data.model.SampleVocabFactory
import com.example.data.model.VocabEntry
import com.example.data.model.VocabWordUniqueness
import kotlinx.coroutines.CancellationException

data class LocalCloudMergePlan(
    val entriesForExistingCloudNotebooks: Map<String, List<VocabEntry>>,
    val newCloudNotebooks: List<Pair<String, List<VocabEntry>>>,
    val skippedStarterSamplesOnly: Boolean
) {
    val totalNotebooksTouched: Int
        get() = entriesForExistingCloudNotebooks.count { it.value.isNotEmpty() } + newCloudNotebooks.size

    val totalEntriesToUpload: Int
        get() = entriesForExistingCloudNotebooks.values.sumOf { it.size } +
            newCloudNotebooks.sumOf { it.second.size }

    val hasWork: Boolean
        get() = newCloudNotebooks.isNotEmpty() || entriesForExistingCloudNotebooks.values.any { it.isNotEmpty() }
}

data class LocalCloudMergeSummary(
    val mergedNotebookCount: Int,
    val mergedEntryCount: Int,
    val skippedStarterOnly: Boolean
) {
    fun toUserMessage(): String? = when {
        mergedEntryCount > 0 && mergedNotebookCount > 0 -> {
            val nbLabel = if (mergedNotebookCount == 1) "1 notebook" else "$mergedNotebookCount notebooks"
            val wordLabel = if (mergedEntryCount == 1) "1 word" else "$mergedEntryCount words"
            "Signed in & merged $nbLabel ($wordLabel) into Google Cloud."
        }
        mergedNotebookCount > 0 -> {
            val nbLabel = if (mergedNotebookCount == 1) "1 notebook" else "$mergedNotebookCount notebooks"
            "Signed in & synced $nbLabel into Google Cloud."
        }
        skippedStarterOnly -> "Signed in with Google Cloud sync."
        else -> null
    }
}

object LocalCloudMergePlanner {

    fun buildPlan(
        localNotebooks: List<Notebook>,
        localEntries: List<VocabEntry>,
        cloudNotebooks: List<Notebook>,
        cloudEntries: List<VocabEntry>
    ): LocalCloudMergePlan {
        if (localNotebooks.isEmpty() && localEntries.isEmpty()) {
            return LocalCloudMergePlan(
                entriesForExistingCloudNotebooks = emptyMap(),
                newCloudNotebooks = emptyList(),
                skippedStarterSamplesOnly = false
            )
        }

        // If the cloud account already has notebooks and local storage only holds the
        // untouched starter notebook + 3 default samples, skip uploading duplicate samples.
        if (cloudNotebooks.isNotEmpty() && isUntouchedDefaultStarterSet(localNotebooks, localEntries)) {
            return LocalCloudMergePlan(
                entriesForExistingCloudNotebooks = emptyMap(),
                newCloudNotebooks = emptyList(),
                skippedStarterSamplesOnly = true
            )
        }

        val cloudByNormalizedName = cloudNotebooks.associateBy { normalizeName(it.name) }
        // Global uniqueness set across every notebook in cloud + newly merged local entries
        val globalSeenWords = cloudEntries.mapNotNullTo(mutableSetOf()) { entry ->
            normalizeWord(entry.word).takeIf { it.isNotEmpty() }
        }

        val localEntriesByNbId = localEntries.groupBy { it.notebookId }
        val entriesForExisting = linkedMapOf<String, MutableList<VocabEntry>>()
        val newNotebooks = mutableListOf<Pair<String, List<VocabEntry>>>()

        localNotebooks.forEach { localNb ->
            val nbEntries = localEntriesByNbId[localNb.id].orEmpty().filter { it.word.isNotBlank() }
            val matchingCloudNb = cloudByNormalizedName[normalizeName(localNb.name)]

            if (matchingCloudNb != null) {
                val (deduped, _) = VocabWordUniqueness.filterUniqueAdditions(nbEntries, globalSeenWords)
                if (deduped.isNotEmpty()) {
                    entriesForExisting.getOrPut(matchingCloudNb.id) { mutableListOf() }.addAll(deduped)
                }
            } else {
                // Brand new notebook name not yet in cloud
                val (deduped, _) = VocabWordUniqueness.filterUniqueAdditions(nbEntries, globalSeenWords)
                if (deduped.isNotEmpty() || cloudNotebooks.isEmpty() || !normalizeName(localNb.name).equals("vocabulary notebook")) {
                    newNotebooks.add(localNb.name.trim().ifEmpty { "Imported Notebook" } to deduped)
                }
            }
        }

        // Handle any orphaned local entries whose notebookId wasn't in localNotebooks
        val knownLocalNbIds = localNotebooks.map { it.id }.toSet()
        val orphanedEntries = localEntries.filter { it.notebookId !in knownLocalNbIds && it.word.isNotBlank() }
        if (orphanedEntries.isNotEmpty()) {
            val (deduped, _) = VocabWordUniqueness.filterUniqueAdditions(orphanedEntries, globalSeenWords)
            if (deduped.isNotEmpty()) {
                val fallbackCloudNb = cloudNotebooks.firstOrNull()
                if (fallbackCloudNb != null) {
                    entriesForExisting.getOrPut(fallbackCloudNb.id) { mutableListOf() }.addAll(deduped)
                } else {
                    newNotebooks.add("Offline Notebook" to deduped)
                }
            }
        }

        return LocalCloudMergePlan(
            entriesForExistingCloudNotebooks = entriesForExisting.mapValues { it.value.toList() },
            newCloudNotebooks = newNotebooks,
            skippedStarterSamplesOnly = false
        )
    }

    internal fun isUntouchedDefaultStarterSet(
        localNotebooks: List<Notebook>,
        localEntries: List<VocabEntry>
    ): Boolean {
        if (localNotebooks.size != 1) return false
        val onlyNb = localNotebooks.first()
        if (normalizeName(onlyNb.name) != "vocabulary notebook") return false

        val defaultSamples = SampleVocabFactory.createSampleEntries("", onlyNb.id)
        if (localEntries.size > defaultSamples.size) return false
        if (localEntries.isEmpty()) return true

        val defaultByWord = defaultSamples.associateBy { normalizeWord(it.word) }
        return localEntries.all { entry ->
            val sample = defaultByWord[normalizeWord(entry.word)] ?: return@all false
            entry.meaning.trim() == sample.meaning.trim() &&
                entry.example.trim() == sample.example.trim() &&
                entry.masteryStatus == sample.masteryStatus
        }
    }

    private fun normalizeName(raw: String): String =
        raw.trim().lowercase().replace(Regex("\\s+"), " ")

    private fun normalizeWord(raw: String): String =
        VocabWordUniqueness.normalizeKey(raw)
}

class LocalToCloudMergeService(
    private val localRepository: VocabLocalRepository,
    private val cloudRepository: VocabFirestoreRepository
) {
    constructor(context: Context) : this(
        localRepository = VocabLocalRepository(context.applicationContext),
        cloudRepository = VocabFirestoreRepository(context.applicationContext)
    )

    suspend fun mergeLocalDataIntoSignedInCloud(): Result<LocalCloudMergeSummary> {
        return try {
            val localNotebooks = localRepository.getAllNotebooksOnce()
            val localEntries = localRepository.getAllEntriesOnce()
            if (localNotebooks.isEmpty() && localEntries.isEmpty()) {
                return Result.success(
                    LocalCloudMergeSummary(
                        mergedNotebookCount = 0,
                        mergedEntryCount = 0,
                        skippedStarterOnly = false
                    )
                )
            }

            val cloudFetchResult = cloudRepository.fetchAllCloudDataOnce()
            val (cloudNotebooks, cloudEntries) = cloudFetchResult.getOrElse { err ->
                return Result.failure(err)
            }

            val plan = LocalCloudMergePlanner.buildPlan(
                localNotebooks = localNotebooks,
                localEntries = localEntries,
                cloudNotebooks = cloudNotebooks,
                cloudEntries = cloudEntries
            )

            var uploadedNotebooks = 0
            var uploadedEntries = 0

            for ((cloudNbId, entries) in plan.entriesForExistingCloudNotebooks) {
                if (entries.isEmpty()) continue
                val res = cloudRepository.importEntriesIntoNotebook(cloudNbId, entries)
                val count = res.getOrElse { err -> return Result.failure(err) }
                uploadedNotebooks++
                uploadedEntries += count
            }

            if (plan.newCloudNotebooks.isNotEmpty()) {
                val res = cloudRepository.importFullBackup(plan.newCloudNotebooks)
                val (nbCount, entryCount) = res.getOrElse { err -> return Result.failure(err) }
                uploadedNotebooks += nbCount
                uploadedEntries += entryCount
            }

            // Clear local Room staging tables ONLY after all Firestore commits succeed
            localRepository.clearAllLocalData()

            Result.success(
                LocalCloudMergeSummary(
                    mergedNotebookCount = uploadedNotebooks,
                    mergedEntryCount = uploadedEntries,
                    skippedStarterOnly = plan.skippedStarterSamplesOnly
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
