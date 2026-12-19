package com.example.data.firebase

import android.content.Context
import com.example.R
import com.example.data.model.AnkiStudyScheduler
import com.example.data.model.DuplicateWordException
import com.example.data.model.MasteryStatus
import com.example.data.model.Notebook
import com.example.data.model.SampleVocabFactory
import com.example.data.model.SrsState
import com.example.data.model.VocabEntry
import com.example.data.model.VocabRepository
import com.example.data.model.VocabWordUniqueness
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class VocabFirestoreRepository(private val db: FirebaseFirestore) : VocabRepository {

    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private val auth = Firebase.auth

    private fun requireUserId(): String {
        val uid = auth.currentUser?.uid
        if (uid.isNullOrBlank()) {
            throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
        }
        return uid
    }

    private suspend fun fetchAllUserEntries(uid: String): List<VocabEntry> {
        val snapshot = db.collection("users").document(uid).collection("entries").get().await()
        return snapshot.toObjects(
            VocabEntry::class.java,
            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
        )
    }

    private suspend fun fetchNotebookName(uid: String, notebookId: String): String? {
        if (notebookId.isBlank()) return null
        return runCatching {
            db.collection("users").document(uid).collection("notebooks").document(notebookId)
                .get()
                .await()
                .getString("name")
        }.getOrNull()
    }

    override fun observeNotebooks(): Flow<List<Notebook>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/notebooks"
        emitAll(
            db.collection("users").document(uid).collection("notebooks")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        Notebook::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedBy { it.createdAt?.seconds ?: Long.MAX_VALUE }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    override fun observeEntries(): Flow<List<VocabEntry>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/entries"
        emitAll(
            db.collection("users").document(uid).collection("entries")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        VocabEntry::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt?.seconds ?: Long.MAX_VALUE }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun fetchAllCloudDataOnce(): Result<Pair<List<Notebook>, List<VocabEntry>>> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val nbCol = db.collection("users").document(uid).collection("notebooks")
            path = nbCol.path
            val nbSnap = nbCol.get().await()
            val notebooks = nbSnap.toObjects(
                Notebook::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            )
            val entryCol = db.collection("users").document(uid).collection("entries")
            path = entryCol.path
            val entrySnap = entryCol.get().await()
            val entries = entrySnap.toObjects(
                VocabEntry::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            )
            Result.success(notebooks to entries)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path)
            Result.failure(e)
        }
    }

    override suspend fun ensureInitialSeeded(): Result<String?> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/notebooks"
        return try {
            val uid = requireUserId()
            val nbCollection = db.collection("users").document(uid).collection("notebooks")
            path = nbCollection.path
            val existingNotebooks = nbCollection.limit(1).get().await()
            if (!existingNotebooks.isEmpty) {
                return Result.success(existingNotebooks.documents.first().id)
            }

            val batch = db.batch()
            val notebookRef = nbCollection.document()
            val defaultNotebook = Notebook(userId = uid, name = "Vocabulary Notebook")
            batch.set(notebookRef, defaultNotebook.toCreateMap(uid))

            val entriesCollection = db.collection("users").document(uid).collection("entries")
            SampleVocabFactory.createSampleEntries(uid, notebookRef.id).forEach { sample ->
                val entryRef = entriesCollection.document()
                batch.set(entryRef, sample.toCreateMap(uid, notebookRef.id))
            }

            batch.commit().await()
            Result.success(notebookRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    override suspend fun createNotebook(name: String): Result<String> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/notebooks"
        return try {
            val uid = requireUserId()
            val cleanName = name.trim().take(80)
            require(cleanName.isNotEmpty()) { "Notebook title cannot be empty." }
            val docRef = db.collection("users").document(uid).collection("notebooks").document()
            path = docRef.path
            docRef.set(Notebook(userId = uid, name = cleanName).toCreateMap(uid)).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    override suspend fun renameNotebook(notebookId: String, newName: String): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/notebooks/$notebookId"
        return try {
            val uid = requireUserId()
            val cleanName = newName.trim().take(80)
            require(notebookId.isNotBlank() && cleanName.isNotEmpty()) { "Notebook title cannot be empty." }
            val docRef = db.collection("users").document(uid).collection("notebooks").document(notebookId)
            path = docRef.path
            docRef.update(
                mapOf(
                    "name" to cleanName,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    override suspend fun deleteNotebookAndEntries(notebookId: String): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/notebooks/$notebookId"
        return try {
            val uid = requireUserId()
            require(notebookId.isNotBlank()) { "Invalid notebook ID" }
            val entriesSnapshot = db.collection("users").document(uid).collection("entries")
                .whereEqualTo("notebookId", notebookId)
                .get()
                .await()

            val batch = db.batch()
            entriesSnapshot.documents.forEach { doc -> batch.delete(doc.reference) }
            val nbRef = db.collection("users").document(uid).collection("notebooks").document(notebookId)
            path = nbRef.path
            batch.delete(nbRef)
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    override suspend fun addEntry(notebookId: String, entry: VocabEntry): Result<String> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/entries"
        return try {
            val uid = requireUserId()
            require(notebookId.isNotBlank()) { "Notebook ID required" }
            val cleanWord = VocabWordUniqueness.cleanWord(entry.word)
            require(cleanWord.isNotEmpty()) { "Word cannot be empty" }
            val existingEntries = fetchAllUserEntries(uid)
            val duplicate = VocabWordUniqueness.findDuplicate(cleanWord, existingEntries)
            if (duplicate != null) {
                val nbName = fetchNotebookName(uid, duplicate.notebookId)
                throw DuplicateWordException(cleanWord, nbName)
            }
            val docRef = db.collection("users").document(uid).collection("entries").document()
            path = docRef.path
            docRef.set(entry.toCreateMap(uid, notebookId)).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: DuplicateWordException) {
            Result.failure(e)
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    override suspend fun updateEntry(entry: VocabEntry): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/entries/${entry.id}"
        return try {
            val uid = requireUserId()
            require(entry.id.isNotBlank()) { "Entry ID required" }
            val cleanWord = VocabWordUniqueness.cleanWord(entry.word)
            require(cleanWord.isNotEmpty()) { "Word cannot be empty" }
            val existingEntries = fetchAllUserEntries(uid)
            val duplicate = VocabWordUniqueness.findDuplicate(cleanWord, existingEntries, excludeEntryId = entry.id)
            if (duplicate != null) {
                val nbName = fetchNotebookName(uid, duplicate.notebookId)
                throw DuplicateWordException(cleanWord, nbName)
            }
            val docRef = db.collection("users").document(uid).collection("entries").document(entry.id)
            path = docRef.path
            docRef.update(entry.toFullUpdateMap()).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: DuplicateWordException) {
            Result.failure(e)
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    override suspend fun updateMastery(entryId: String, status: MasteryStatus): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/entries/$entryId"
        return try {
            val uid = requireUserId()
            require(entryId.isNotBlank()) { "Entry ID required" }
            val docRef = db.collection("users").document(uid).collection("entries").document(entryId)
            path = docRef.path
            docRef.update(
                mapOf(
                    "masteryStatus" to status.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    override suspend fun updateStudyReview(entryId: String, srsState: SrsState): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/entries/$entryId"
        return try {
            val uid = requireUserId()
            require(entryId.isNotBlank()) { "Entry ID required" }
            val docRef = db.collection("users").document(uid).collection("entries").document(entryId)
            path = docRef.path
            docRef.update(
                mapOf(
                    "masteryStatus" to srsState.masteryStatus.name,
                    "srsIntervalDays" to srsState.intervalDays.coerceIn(0.0, 36500.0),
                    "srsEaseFactor" to srsState.easeFactor.coerceIn(
                        AnkiStudyScheduler.MIN_EASE_FACTOR,
                        AnkiStudyScheduler.MAX_EASE_FACTOR
                    ),
                    "srsRepetitions" to srsState.repetitions.coerceAtLeast(0),
                    "srsLapses" to srsState.lapses.coerceAtLeast(0),
                    "srsDueAtMillis" to srsState.dueAtMillis.coerceAtLeast(0L),
                    "srsLastReviewedAtMillis" to srsState.lastReviewedAtMillis.coerceAtLeast(0L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    override suspend fun deleteEntry(entryId: String): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/entries/$entryId"
        return try {
            val uid = requireUserId()
            require(entryId.isNotBlank()) { "Entry ID required" }
            val docRef = db.collection("users").document(uid).collection("entries").document(entryId)
            path = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    override suspend fun clearEntriesInNotebook(notebookId: String): Result<Int> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/entries"
        return try {
            val uid = requireUserId()
            val snapshot = db.collection("users").document(uid).collection("entries")
                .whereEqualTo("notebookId", notebookId)
                .get()
                .await()
            val batch = db.batch()
            snapshot.documents.forEach { batch.delete(it.reference) }
            batch.commit().await()
            Result.success(snapshot.size())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    override suspend fun seedSamplesIntoNotebook(notebookId: String): Result<Int> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/entries"
        return try {
            val uid = requireUserId()
            val entriesCol = db.collection("users").document(uid).collection("entries")
            val existingEntries = fetchAllUserEntries(uid)
            val (uniqueSamples, _) = VocabWordUniqueness.filterUniqueAdditions(
                candidates = SampleVocabFactory.createSampleEntries(uid, notebookId),
                existingEntries = existingEntries
            )
            if (uniqueSamples.isNotEmpty()) {
                val batch = db.batch()
                uniqueSamples.forEach { sample ->
                    val ref = entriesCol.document()
                    batch.set(ref, sample.toCreateMap(uid, notebookId))
                }
                batch.commit().await()
            }
            Result.success(uniqueSamples.size)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    override suspend fun importEntriesIntoNotebook(notebookId: String, entries: List<VocabEntry>): Result<Int> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/entries"
        return try {
            val uid = requireUserId()
            val entriesCol = db.collection("users").document(uid).collection("entries")
            val existingEntries = fetchAllUserEntries(uid)
            val (uniqueEntries, _) = VocabWordUniqueness.filterUniqueAdditions(entries, existingEntries)
            // Commit in chunks of 400 to stay well under Firestore 500-op batch limit
            uniqueEntries.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { entry ->
                    val ref = entriesCol.document()
                    batch.set(ref, entry.toCreateMap(uid, notebookId))
                }
                batch.commit().await()
            }
            Result.success(uniqueEntries.size)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    override suspend fun importFullBackup(notebooksWithEntries: List<Pair<String, List<VocabEntry>>>): Result<Pair<Int, Int>> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/notebooks"
        return try {
            val uid = requireUserId()
            val nbCol = db.collection("users").document(uid).collection("notebooks")
            val entryCol = db.collection("users").document(uid).collection("entries")
            val seenKeys = fetchAllUserEntries(uid).mapNotNullTo(mutableSetOf()) { existing ->
                VocabWordUniqueness.normalizeKey(existing.word).takeIf { it.isNotEmpty() }
            }
            var nbCount = 0
            var entryCount = 0

            for ((nbName, entries) in notebooksWithEntries) {
                val nbRef = nbCol.document()
                val batch = db.batch()
                batch.set(nbRef, Notebook(userId = uid, name = nbName.ifBlank { "Imported Notebook" }).toCreateMap(uid))
                nbCount++
                val (uniqueEntries, _) = VocabWordUniqueness.filterUniqueAdditions(entries, seenKeys)
                val firstChunk = uniqueEntries.take(350)
                firstChunk.forEach { e ->
                    val eRef = entryCol.document()
                    batch.set(eRef, e.toCreateMap(uid, nbRef.id))
                    entryCount++
                }
                batch.commit().await()

                if (uniqueEntries.size > 350) {
                    uniqueEntries.drop(350).chunked(400).forEach { chunk ->
                        val extraBatch = db.batch()
                        chunk.forEach { e ->
                            val eRef = entryCol.document()
                            extraBatch.set(eRef, e.toCreateMap(uid, nbRef.id))
                            entryCount++
                        }
                        extraBatch.commit().await()
                    }
                }
            }
            Result.success(nbCount to entryCount)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    override suspend fun resetAllToDefaults(): Result<String> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val nbSnap = db.collection("users").document(uid).collection("notebooks").get().await()
            val entrySnap = db.collection("users").document(uid).collection("entries").get().await()

            val allRefs = entrySnap.documents.map { it.reference } + nbSnap.documents.map { it.reference }
            allRefs.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { batch.delete(it) }
                batch.commit().await()
            }

            val seedBatch = db.batch()
            val nbRef = db.collection("users").document(uid).collection("notebooks").document()
            seedBatch.set(nbRef, Notebook(userId = uid, name = "Vocabulary Notebook").toCreateMap(uid))
            val entryCol = db.collection("users").document(uid).collection("entries")
            SampleVocabFactory.createSampleEntries(uid, nbRef.id).forEach { sample ->
                seedBatch.set(entryCol.document(), sample.toCreateMap(uid, nbRef.id))
            }
            seedBatch.commit().await()
            Result.success(nbRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }
}
