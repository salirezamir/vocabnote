package com.example.data.local

import android.content.Context
import androidx.room.withTransaction
import com.example.data.model.AnkiStudyScheduler
import com.example.data.model.DuplicateWordException
import com.example.data.model.MasteryStatus
import com.example.data.model.Notebook
import com.example.data.model.SampleVocabFactory
import com.example.data.model.SrsState
import com.example.data.model.VocabEntry
import com.example.data.model.VocabRepository
import com.example.data.model.VocabWordUniqueness
import com.example.data.remote.VocabTextQuality
import com.google.firebase.Timestamp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import java.util.Date
import java.util.UUID

class VocabLocalRepository(private val db: VocabLocalDatabase) : VocabRepository {

    constructor(context: Context) : this(VocabLocalDatabase.getInstance(context))

    private val notebookDao = db.notebookDao()
    private val entryDao = db.entryDao()

    override fun observeNotebooks(): Flow<List<Notebook>> =
        notebookDao.observeNotebooks().map { list -> list.map { it.toDomain() } }

    override fun observeEntries(): Flow<List<VocabEntry>> =
        entryDao.observeEntries().map { list -> list.map { it.toDomain() } }

    suspend fun getAllNotebooksOnce(): List<Notebook> =
        notebookDao.getAllNotebooksOnce().map { it.toDomain() }

    suspend fun getAllEntriesOnce(): List<VocabEntry> =
        entryDao.getAllEntriesOnce().map { it.toDomain() }

    suspend fun clearAllLocalData() {
        db.withTransaction {
            entryDao.deleteAllEntries()
            notebookDao.deleteAllNotebooks()
        }
    }

    override suspend fun ensureInitialSeeded(): Result<String?> = runLocalCatching {
        val existing = notebookDao.getAllNotebooksOnce()
        if (existing.isNotEmpty()) {
            return@runLocalCatching existing.first().id
        }
        val now = System.currentTimeMillis()
        val nbId = UUID.randomUUID().toString()
        val samples = SampleVocabFactory.createSampleEntries(LOCAL_USER_ID, nbId)
        db.withTransaction {
            notebookDao.insertNotebook(
                LocalNotebookEntity(
                    id = nbId,
                    name = "Vocabulary Notebook",
                    createdAtMillis = now,
                    updatedAtMillis = now
                )
            )
            val entities = samples.mapIndexed { idx, sample ->
                sample.toLocalEntity(
                    id = UUID.randomUUID().toString(),
                    notebookId = nbId,
                    createdAtMillis = now + idx,
                    updatedAtMillis = now + idx
                )
            }
            entryDao.insertEntries(entities)
        }
        nbId
    }

    override suspend fun createNotebook(name: String): Result<String> = runLocalCatching {
        val cleanName = name.trim().take(80)
        require(cleanName.isNotEmpty()) { "Notebook title cannot be empty." }
        val now = System.currentTimeMillis()
        val id = UUID.randomUUID().toString()
        notebookDao.insertNotebook(
            LocalNotebookEntity(
                id = id,
                name = cleanName,
                createdAtMillis = now,
                updatedAtMillis = now
            )
        )
        id
    }

    override suspend fun renameNotebook(notebookId: String, newName: String): Result<Unit> = runLocalCatching {
        val cleanName = newName.trim().take(80)
        require(notebookId.isNotBlank() && cleanName.isNotEmpty()) { "Notebook title cannot be empty." }
        notebookDao.renameNotebook(notebookId, cleanName, System.currentTimeMillis())
    }

    override suspend fun deleteNotebookAndEntries(notebookId: String): Result<Unit> = runLocalCatching {
        require(notebookId.isNotBlank()) { "Invalid notebook ID" }
        db.withTransaction {
            entryDao.deleteEntriesInNotebook(notebookId)
            notebookDao.deleteNotebookById(notebookId)
        }
    }

    override suspend fun addEntry(notebookId: String, entry: VocabEntry): Result<String> = runLocalCatching {
        require(notebookId.isNotBlank()) { "Notebook ID required" }
        val cleanWord = VocabWordUniqueness.cleanWord(entry.word)
        require(cleanWord.isNotEmpty()) { "Word cannot be empty" }
        val now = System.currentTimeMillis()
        val id = UUID.randomUUID().toString()
        db.withTransaction {
            val existingEntries = entryDao.getAllEntriesOnce().map { it.toDomain() }
            val duplicate = VocabWordUniqueness.findDuplicate(cleanWord, existingEntries)
            if (duplicate != null) {
                val nbName = notebookDao.getAllNotebooksOnce()
                    .firstOrNull { it.id == duplicate.notebookId }
                    ?.name
                throw DuplicateWordException(cleanWord, nbName)
            }
            entryDao.insertEntry(entry.toLocalEntity(id = id, notebookId = notebookId, createdAtMillis = now, updatedAtMillis = now))
        }
        id
    }

    override suspend fun updateEntry(entry: VocabEntry): Result<Unit> = runLocalCatching {
        require(entry.id.isNotBlank()) { "Entry ID required" }
        val cleanWord = VocabWordUniqueness.cleanWord(entry.word)
        require(cleanWord.isNotEmpty()) { "Word cannot be empty" }
        val now = System.currentTimeMillis()
        val cleanPron = VocabTextQuality.cleanText(VocabTextQuality.unescapeNewlines(entry.pronunciation)).take(160)
        val cleanAudio = entry.audioUrl.trim().take(500)
        val cleanFamily = sanitizeList(entry.wordFamily)
        val cleanMeaning = VocabTextQuality.cleanMultilineMeaning(entry.meaning).take(1000)
        val cleanSyn = sanitizeList(entry.synonyms)
        val cleanAnt = sanitizeList(entry.antonyms)
        val cleanCollo = sanitizeList(entry.collocations)
        val cleanEx = VocabTextQuality.cleanMultilineExample(entry.example).take(1000)
        val cleanMastery = MasteryStatus.fromRaw(entry.masteryStatus).name

        db.withTransaction {
            val existingEntries = entryDao.getAllEntriesOnce().map { it.toDomain() }
            val duplicate = VocabWordUniqueness.findDuplicate(cleanWord, existingEntries, excludeEntryId = entry.id)
            if (duplicate != null) {
                val nbName = notebookDao.getAllNotebooksOnce()
                    .firstOrNull { it.id == duplicate.notebookId }
                    ?.name
                throw DuplicateWordException(cleanWord, nbName)
            }
            entryDao.updateEntryFields(
                id = entry.id,
                word = cleanWord,
                pronunciation = cleanPron,
                audioUrl = cleanAudio,
                wordFamilyJson = encodeStringList(cleanFamily),
                meaning = cleanMeaning,
                synonymsJson = encodeStringList(cleanSyn),
                antonymsJson = encodeStringList(cleanAnt),
                collocationsJson = encodeStringList(cleanCollo),
                example = cleanEx,
                masteryStatus = cleanMastery,
                updatedAtMillis = now
            )
        }
    }

    override suspend fun updateMastery(entryId: String, status: MasteryStatus): Result<Unit> = runLocalCatching {
        require(entryId.isNotBlank()) { "Entry ID required" }
        entryDao.updateMastery(entryId, status.name, System.currentTimeMillis())
    }

    override suspend fun updateStudyReview(entryId: String, srsState: SrsState): Result<Unit> = runLocalCatching {
        require(entryId.isNotBlank()) { "Entry ID required" }
        entryDao.updateStudyReview(
            id = entryId,
            status = srsState.masteryStatus.name,
            srsIntervalDays = srsState.intervalDays.coerceIn(0.0, 36500.0),
            srsEaseFactor = srsState.easeFactor.coerceIn(
                AnkiStudyScheduler.MIN_EASE_FACTOR,
                AnkiStudyScheduler.MAX_EASE_FACTOR
            ),
            srsRepetitions = srsState.repetitions.coerceAtLeast(0),
            srsLapses = srsState.lapses.coerceAtLeast(0),
            srsDueAtMillis = srsState.dueAtMillis.coerceAtLeast(0L),
            srsLastReviewedAtMillis = srsState.lastReviewedAtMillis.coerceAtLeast(0L),
            updatedAtMillis = System.currentTimeMillis()
        )
    }

    override suspend fun deleteEntry(entryId: String): Result<Unit> = runLocalCatching {
        require(entryId.isNotBlank()) { "Entry ID required" }
        entryDao.deleteEntryById(entryId)
    }

    override suspend fun clearEntriesInNotebook(notebookId: String): Result<Int> = runLocalCatching {
        entryDao.deleteEntriesInNotebook(notebookId)
    }

    override suspend fun seedSamplesIntoNotebook(notebookId: String): Result<Int> = runLocalCatching {
        val now = System.currentTimeMillis()
        db.withTransaction {
            val existingEntries = entryDao.getAllEntriesOnce().map { it.toDomain() }
            val (uniqueSamples, _) = VocabWordUniqueness.filterUniqueAdditions(
                candidates = SampleVocabFactory.createSampleEntries(LOCAL_USER_ID, notebookId),
                existingEntries = existingEntries
            )
            if (uniqueSamples.isNotEmpty()) {
                val entities = uniqueSamples.mapIndexed { idx, sample ->
                    sample.toLocalEntity(
                        id = UUID.randomUUID().toString(),
                        notebookId = notebookId,
                        createdAtMillis = now + idx,
                        updatedAtMillis = now + idx
                    )
                }
                entryDao.insertEntries(entities)
            }
            uniqueSamples.size
        }
    }

    override suspend fun importEntriesIntoNotebook(notebookId: String, entries: List<VocabEntry>): Result<Int> =
        runLocalCatching {
            val now = System.currentTimeMillis()
            db.withTransaction {
                val existingEntries = entryDao.getAllEntriesOnce().map { it.toDomain() }
                val (uniqueEntries, _) = VocabWordUniqueness.filterUniqueAdditions(entries, existingEntries)
                if (uniqueEntries.isNotEmpty()) {
                    val entities = uniqueEntries.mapIndexed { idx, entry ->
                        entry.toLocalEntity(
                            id = UUID.randomUUID().toString(),
                            notebookId = notebookId,
                            createdAtMillis = now + idx,
                            updatedAtMillis = now + idx
                        )
                    }
                    entryDao.insertEntries(entities)
                }
                uniqueEntries.size
            }
        }

    override suspend fun importFullBackup(
        notebooksWithEntries: List<Pair<String, List<VocabEntry>>>
    ): Result<Pair<Int, Int>> = runLocalCatching {
        var nbCount = 0
        var entryCount = 0
        val baseTime = System.currentTimeMillis()
        db.withTransaction {
            val seenKeys = entryDao.getAllEntriesOnce().mapNotNullTo(mutableSetOf()) { existing ->
                VocabWordUniqueness.normalizeKey(existing.word).takeIf { it.isNotEmpty() }
            }
            notebooksWithEntries.forEachIndexed { nbIdx, (nbName, entries) ->
                val nbId = UUID.randomUUID().toString()
                val nbTime = baseTime + nbIdx * 1000L
                notebookDao.insertNotebook(
                    LocalNotebookEntity(
                        id = nbId,
                        name = nbName.trim().take(80).ifEmpty { "Imported Notebook" },
                        createdAtMillis = nbTime,
                        updatedAtMillis = nbTime
                    )
                )
                nbCount++
                val (uniqueEntries, _) = VocabWordUniqueness.filterUniqueAdditions(entries, seenKeys)
                if (uniqueEntries.isNotEmpty()) {
                    val entities = uniqueEntries.mapIndexed { eIdx, entry ->
                        entry.toLocalEntity(
                            id = UUID.randomUUID().toString(),
                            notebookId = nbId,
                            createdAtMillis = nbTime + eIdx,
                            updatedAtMillis = nbTime + eIdx
                        )
                    }
                    entryDao.insertEntries(entities)
                    entryCount += uniqueEntries.size
                }
            }
        }
        nbCount to entryCount
    }

    override suspend fun resetAllToDefaults(): Result<String> = runLocalCatching {
        val now = System.currentTimeMillis()
        val nbId = UUID.randomUUID().toString()
        val samples = SampleVocabFactory.createSampleEntries(LOCAL_USER_ID, nbId)
        db.withTransaction {
            entryDao.deleteAllEntries()
            notebookDao.deleteAllNotebooks()
            notebookDao.insertNotebook(
                LocalNotebookEntity(
                    id = nbId,
                    name = "Vocabulary Notebook",
                    createdAtMillis = now,
                    updatedAtMillis = now
                )
            )
            val entities = samples.mapIndexed { idx, sample ->
                sample.toLocalEntity(
                    id = UUID.randomUUID().toString(),
                    notebookId = nbId,
                    createdAtMillis = now + idx,
                    updatedAtMillis = now + idx
                )
            }
            entryDao.insertEntries(entities)
        }
        nbId
    }

    private inline fun <T> runLocalCatching(block: () -> T): Result<T> = try {
        Result.success(block())
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    private fun sanitizeList(items: List<String>): List<String> =
        items.map { VocabTextQuality.cleanText(VocabTextQuality.unescapeNewlines(it)) }
            .filter { it.isNotEmpty() }
            .take(20)

    private fun VocabEntry.toLocalEntity(
        id: String,
        notebookId: String,
        createdAtMillis: Long,
        updatedAtMillis: Long
    ): LocalVocabEntryEntity = LocalVocabEntryEntity(
        id = id,
        notebookId = notebookId,
        word = VocabTextQuality.cleanText(VocabTextQuality.unescapeNewlines(word)).take(120).ifEmpty { "Untitled" },
        pronunciation = VocabTextQuality.cleanText(VocabTextQuality.unescapeNewlines(pronunciation)).take(160),
        audioUrl = audioUrl.trim().take(500),
        wordFamilyJson = encodeStringList(sanitizeList(wordFamily)),
        meaning = VocabTextQuality.cleanMultilineMeaning(meaning).take(1000),
        synonymsJson = encodeStringList(sanitizeList(synonyms)),
        antonymsJson = encodeStringList(sanitizeList(antonyms)),
        collocationsJson = encodeStringList(sanitizeList(collocations)),
        example = VocabTextQuality.cleanMultilineExample(example).take(1000),
        masteryStatus = MasteryStatus.fromRaw(masteryStatus).name,
        srsIntervalDays = srsIntervalDays.coerceIn(0.0, 36500.0),
        srsEaseFactor = (if (srsEaseFactor <= 0.0 || srsEaseFactor.isNaN()) AnkiStudyScheduler.DEFAULT_EASE_FACTOR else srsEaseFactor)
            .coerceIn(AnkiStudyScheduler.MIN_EASE_FACTOR, AnkiStudyScheduler.MAX_EASE_FACTOR),
        srsRepetitions = srsRepetitions.coerceAtLeast(0),
        srsLapses = srsLapses.coerceAtLeast(0),
        srsDueAtMillis = srsDueAtMillis.coerceAtLeast(0L),
        srsLastReviewedAtMillis = srsLastReviewedAtMillis.coerceAtLeast(0L),
        createdAtMillis = createdAtMillis,
        updatedAtMillis = updatedAtMillis
    )

    private fun LocalNotebookEntity.toDomain(): Notebook = Notebook(
        id = id,
        userId = LOCAL_USER_ID,
        name = name,
        createdAt = Timestamp(Date(createdAtMillis)),
        updatedAt = Timestamp(Date(updatedAtMillis))
    )

    private fun LocalVocabEntryEntity.toDomain(): VocabEntry = VocabEntry(
        id = id,
        userId = LOCAL_USER_ID,
        notebookId = notebookId,
        word = word,
        pronunciation = pronunciation,
        audioUrl = audioUrl,
        wordFamily = decodeStringList(wordFamilyJson),
        meaning = meaning,
        synonyms = decodeStringList(synonymsJson),
        antonyms = decodeStringList(antonymsJson),
        collocations = decodeStringList(collocationsJson),
        example = example,
        masteryStatus = masteryStatus,
        srsIntervalDays = srsIntervalDays,
        srsEaseFactor = srsEaseFactor,
        srsRepetitions = srsRepetitions,
        srsLapses = srsLapses,
        srsDueAtMillis = srsDueAtMillis,
        srsLastReviewedAtMillis = srsLastReviewedAtMillis,
        createdAt = Timestamp(Date(createdAtMillis)),
        updatedAt = Timestamp(Date(updatedAtMillis))
    )

    companion object {
        const val LOCAL_USER_ID = "offline_local"

        internal fun encodeStringList(list: List<String>): String {
            val array = JSONArray()
            list.forEach { array.put(it) }
            return array.toString()
        }

        internal fun decodeStringList(json: String): List<String> {
            if (json.isBlank()) return emptyList()
            return runCatching {
                val array = JSONArray(json)
                List(array.length()) { idx -> array.optString(idx) }.filter { it.isNotBlank() }
            }.getOrDefault(emptyList())
        }
    }
}
