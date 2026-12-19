package com.example.data.model

import com.example.data.remote.VocabTextQuality
import java.util.Locale

/**
 * Exception indicating that a word already exists somewhere in the user's vocabulary system.
 */
class DuplicateWordException(
    val word: String,
    val existingNotebookName: String? = null
) : IllegalArgumentException(
    if (!existingNotebookName.isNullOrBlank()) {
        "\"$word\" already exists in \"$existingNotebookName\"."
    } else {
        "\"$word\" already exists in your vocabulary."
    }
)

/**
 * Shared global uniqueness helper for vocabulary headwords across all notebooks.
 * Words are compared case-insensitively after trimming edges and collapsing internal whitespace.
 */
object VocabWordUniqueness {

    fun cleanWord(rawWord: String): String =
        VocabTextQuality.cleanText(VocabTextQuality.unescapeNewlines(rawWord)).take(120)

    fun normalizeKey(rawWord: String): String =
        cleanWord(rawWord).lowercase(Locale.ROOT)

    fun findDuplicate(
        candidateWord: String,
        existingEntries: List<VocabEntry>,
        excludeEntryId: String? = null
    ): VocabEntry? {
        val key = normalizeKey(candidateWord)
        if (key.isEmpty()) return null
        return existingEntries.firstOrNull { entry ->
            (excludeEntryId == null || entry.id != excludeEntryId) &&
                normalizeKey(entry.word) == key
        }
    }

    /**
     * Filters [candidates] to only entries whose normalized word key is non-empty and not in
     * [existingKeys]. Accepted keys are added into [existingKeys] so subsequent batches in the
     * same import remain globally unique as well.
     *
     * @return Pair of (uniqueEntriesToInsert, skippedDuplicateCount)
     */
    fun filterUniqueAdditions(
        candidates: List<VocabEntry>,
        existingKeys: MutableSet<String>
    ): Pair<List<VocabEntry>, Int> {
        val accepted = mutableListOf<VocabEntry>()
        var skipped = 0
        for (entry in candidates) {
            val key = normalizeKey(entry.word)
            if (key.isEmpty()) continue
            if (existingKeys.add(key)) {
                accepted.add(entry)
            } else {
                skipped++
            }
        }
        return accepted to skipped
    }

    fun filterUniqueAdditions(
        candidates: List<VocabEntry>,
        existingEntries: List<VocabEntry>
    ): Pair<List<VocabEntry>, Int> {
        val seen = existingEntries.mapNotNullTo(mutableSetOf()) { entry ->
            normalizeKey(entry.word).takeIf { it.isNotEmpty() }
        }
        return filterUniqueAdditions(candidates, seen)
    }

    /**
     * Builds a lookup map from normalized word key -> (existing entry, notebook display name)
     * for instant UI duplicate detection in Quick-Add and Entry Editor dialogs.
     */
    fun buildDuplicateIndex(
        entries: List<VocabEntry>,
        notebooks: List<Notebook>,
        excludeEntryId: String? = null
    ): Map<String, Pair<VocabEntry, String>> {
        val notebookNames = notebooks.associate { it.id to it.name }
        val index = LinkedHashMap<String, Pair<VocabEntry, String>>(entries.size)
        for (entry in entries) {
            if (excludeEntryId != null && entry.id == excludeEntryId) continue
            val key = normalizeKey(entry.word)
            if (key.isNotEmpty() && key !in index) {
                val notebookName = notebookNames[entry.notebookId]?.takeIf { it.isNotBlank() }
                    ?: "your vocabulary"
                index[key] = entry to notebookName
            }
        }
        return index
    }
}
