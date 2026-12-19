package com.example.data.local

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import com.example.data.remote.DictionaryLookupResult
import com.example.data.remote.VocabTextQuality
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import kotlin.coroutines.coroutineContext

private const val TAG = "LongmanSqliteService"

data class LongmanImportProgress(
    val stage: String,
    val progress: Float
)

data class LongmanDbMetadata(
    val fileName: String,
    val entryCount: Int,
    val sizeBytes: Long,
    val indexed: Boolean,
    val phrasalVerbCount: Int = 0,
    val sourceFormat: DatabaseArchiveFormat = DatabaseArchiveFormat.RAW_SQLITE
)

private data class MatchedCoreHit(
    val id: String,
    val matchedPhrasalVerb: String?
)

class LongmanSqliteDictionaryService(private val context: Context) {

    private val appContext = context.applicationContext
    private val dbDir: File get() = File(appContext.filesDir, "dictionaries")
    private val dbFile: File get() = File(dbDir, "ldoce.sqlite")
    private val tempDbFile: File get() = File(dbDir, "ldoce.sqlite.tmp")

    private val dbLock = Any()
    @Volatile
    private var readOnlyDb: SQLiteDatabase? = null
    @Volatile
    private var cachedTableNames: Set<String>? = null

    fun isDatabaseInstalled(): Boolean = dbFile.exists() && dbFile.length() > 1024L

    fun getDatabaseSizeBytes(): Long = if (dbFile.exists()) dbFile.length() else 0L

    fun close() {
        synchronized(dbLock) {
            runCatching { readOnlyDb?.close() }
            readOnlyDb = null
            cachedTableNames = null
        }
    }

    suspend fun importDatabaseFromUri(
        uri: Uri,
        fallbackName: String = "ldoce.sqlite",
        onProgress: (LongmanImportProgress) -> Unit
    ): Result<LongmanDbMetadata> = withContext(Dispatchers.IO) {
        val displayName = resolveDisplayName(uri).ifBlank { fallbackName }
        val expectedSize = resolveFileSize(uri)
        try {
            if (!dbDir.exists()) dbDir.mkdirs()
            cleanupSidecarFiles(tempDbFile)
            if (tempDbFile.exists()) tempDbFile.delete()

            // Stage 1: Auto-detect format (XZ / GZIP / ZIP / raw SQLite) & stream into temp file (0%..65%)
            onProgress(LongmanImportProgress("Detecting database format…", 0.02f))
            val input = appContext.contentResolver.openInputStream(uri)
                ?: return@withContext Result.failure(IllegalStateException("Could not open selected file."))

            val ctx = coroutineContext
            val extractionResult = input.use { stream ->
                DatabaseArchiveDecompressor.extractSqliteToFile(
                    rawInput = stream,
                    destFile = tempDbFile,
                    expectedInputBytes = expectedSize,
                    checkCancellation = { ctx.ensureActive() },
                    onProgress = { prog ->
                        val writtenMb = prog.outputBytesWritten / (1024.0 * 1024.0)
                        val fraction = if (prog.expectedInputBytes > 0L) {
                            (prog.inputBytesRead.toDouble() / prog.expectedInputBytes.toDouble())
                                .coerceIn(0.0, 1.0)
                        } else {
                            // Smooth asymptotic fallback when content provider doesn't report size
                            (writtenMb / (writtenMb + 60.0)).coerceIn(0.05, 0.95)
                        }
                        val uiProgress = (0.04f + fraction.toFloat() * 0.61f).coerceIn(0.04f, 0.65f)
                        val stageLabel = if (prog.format.isCompressed) {
                            String.format(
                                Locale.US,
                                "Decompressing %s archive (%.1f MB written)…",
                                prog.format.displayName,
                                writtenMb
                            )
                        } else if (prog.expectedInputBytes > 0L) {
                            val totalMb = prog.expectedInputBytes / (1024.0 * 1024.0)
                            String.format(
                                Locale.US,
                                "Copying database (%.1f / %.1f MB)…",
                                writtenMb,
                                totalMb
                            )
                        } else {
                            String.format(Locale.US, "Copying database (%.1f MB)…", writtenMb)
                        }
                        onProgress(LongmanImportProgress(stage = stageLabel, progress = uiProgress))
                    }
                )
            }

            // Stage 2: Validate required Longman (LDOCE) schema tables (68%)
            onProgress(LongmanImportProgress("Validating Longman dictionary schema…", 0.68f))
            val entryCount: Int
            val phrasalVerbCount: Int
            val writableDb = SQLiteDatabase.openDatabase(
                tempDbFile.absolutePath,
                null,
                SQLiteDatabase.OPEN_READWRITE or SQLiteDatabase.NO_LOCALIZED_COLLATORS
            )
            try {
                val tables = queryTableNames(writableDb)
                val requiredTables = setOf("core", "lookup", "searchinflections")
                val missing = requiredTables - tables
                if (missing.isNotEmpty()) {
                    return@withContext Result.failure(
                        IllegalArgumentException(
                            "Not a compatible Longman (LDOCE) database. Missing table(s): ${missing.joinToString(", ")}."
                        )
                    )
                }

                // Stage 3: Build recommended secondary NOCASE indexes for instant lookups & autocomplete
                val indexStatements = buildList {
                    add("Indexing headwords…" to "CREATE INDEX IF NOT EXISTS idx_lookup_hwd ON lookup(hwd COLLATE NOCASE)")
                    add("Indexing alphabetical sort order…" to "CREATE INDEX IF NOT EXISTS idx_lookup_sortname ON lookup(sortname)")
                    add("Indexing lookup IDs…" to "CREATE INDEX IF NOT EXISTS idx_lookup_id ON lookup(id)")
                    if ("phrasalverbs" in tables) {
                        add("Indexing phrasal verbs…" to "CREATE INDEX IF NOT EXISTS idx_phrasalverbs_pv ON phrasalVerbs(phrasalVerbHwd COLLATE NOCASE)")
                        add("Indexing phrasal verb stems…" to "CREATE INDEX IF NOT EXISTS idx_phrasalverbs_hwd ON phrasalVerbs(hwd COLLATE NOCASE)")
                        add("Indexing phrasal verb IDs…" to "CREATE INDEX IF NOT EXISTS idx_phrasalverbs_id ON phrasalVerbs(id)")
                    }
                    add("Indexing word inflections…" to "CREATE INDEX IF NOT EXISTS idx_inflections_word ON searchinflections(InflectionWords COLLATE NOCASE)")
                    add("Indexing inflection IDs…" to "CREATE INDEX IF NOT EXISTS idx_inflections_id ON searchinflections(id)")
                    if ("pics" in tables) {
                        add("Indexing media references…" to "CREATE INDEX IF NOT EXISTS idx_pics_id ON pics(id)")
                    }
                }

                indexStatements.forEachIndexed { idx, (label, sql) ->
                    coroutineContext.ensureActive()
                    val stepProgress = 0.70f + (idx.toFloat() / (indexStatements.size + 1)) * 0.24f
                    onProgress(LongmanImportProgress(label, stepProgress))
                    writableDb.execSQL(sql)
                }

                onProgress(LongmanImportProgress("Optimizing query planner…", 0.95f))
                writableDb.execSQL("ANALYZE")

                entryCount = writableDb.rawQuery("SELECT COUNT(*) FROM core", null).use { cursor ->
                    if (cursor.moveToFirst()) cursor.getInt(0) else 0
                }
                phrasalVerbCount = if ("phrasalverbs" in tables) {
                    writableDb.rawQuery("SELECT COUNT(*) FROM phrasalVerbs", null).use { cursor ->
                        if (cursor.moveToFirst()) cursor.getInt(0) else 0
                    }
                } else {
                    0
                }
            } finally {
                runCatching { writableDb.close() }
            }

            // Stage 4: Atomically swap into app-private dictionary location
            onProgress(LongmanImportProgress("Finalizing offline dictionary…", 0.98f))
            close()
            synchronized(dbLock) {
                cleanupSidecarFiles(tempDbFile)
                cleanupSidecarFiles(dbFile)
                if (dbFile.exists()) dbFile.delete()
                if (!tempDbFile.renameTo(dbFile)) {
                    tempDbFile.copyTo(dbFile, overwrite = true)
                    tempDbFile.delete()
                }
            }

            onProgress(LongmanImportProgress("Ready", 1.0f))
            Result.success(
                LongmanDbMetadata(
                    fileName = displayName,
                    entryCount = entryCount,
                    sizeBytes = dbFile.length(),
                    indexed = true,
                    phrasalVerbCount = phrasalVerbCount,
                    sourceFormat = extractionResult.format
                )
            )
        } catch (e: CancellationException) {
            tempDbFile.delete()
            cleanupSidecarFiles(tempDbFile)
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Longman DB import failed", e)
            tempDbFile.delete()
            cleanupSidecarFiles(tempDbFile)
            Result.failure(e)
        }
    }

    suspend fun deleteDatabase(): Boolean = withContext(Dispatchers.IO) {
        close()
        synchronized(dbLock) {
            cleanupSidecarFiles(dbFile)
            cleanupSidecarFiles(tempDbFile)
            if (tempDbFile.exists()) tempDbFile.delete()
            if (dbFile.exists()) dbFile.delete() else true
        }
    }

    suspend fun suggestHeadwords(prefix: String, limit: Int = 12): List<LdoceSuggestion> = withContext(Dispatchers.IO) {
        val clean = VocabTextQuality.cleanText(prefix)
        if (clean.length < 2) return@withContext emptyList()
        val db = openReadOnlyDb() ?: return@withContext emptyList()
        val tables = getCachedTableNames(db)
        val hasPhrasalVerbs = "phrasalverbs" in tables

        val escapedPrefix = clean
            .replace("\\", "\\\\")
            .replace("%", "\\%")
            .replace("_", "\\_")
        val likeArg = "$escapedPrefix%"
        val fetchLimit = (limit * 2).toString()

        // Always INNER JOIN core to filter out orphaned lookup rows
        val sql: String
        val args: Array<String>
        if (hasPhrasalVerbs) {
            sql = """
                SELECT id, display_term, homnum, POS, sortname, is_phrasal_verb
                FROM (
                    SELECT
                        l.id,
                        l.hwd AS display_term,
                        l.homnum,
                        l.POS,
                        l.sortname,
                        0 AS is_phrasal_verb
                    FROM lookup l
                    JOIN core c ON c.id = l.id
                    WHERE l.hwd LIKE ? ESCAPE '\' COLLATE NOCASE
                      AND l.hwd != ''

                    UNION ALL

                    SELECT
                        pv.id,
                        pv.phrasalVerbHwd AS display_term,
                        pv.homnum,
                        'phr v' AS POS,
                        COALESCE(l.sortname, pv.hwd) AS sortname,
                        1 AS is_phrasal_verb
                    FROM phrasalVerbs pv
                    JOIN core c ON c.id = pv.id
                    LEFT JOIN lookup l ON l.id = pv.id AND l.hwd = pv.hwd
                    WHERE pv.phrasalVerbHwd LIKE ? ESCAPE '\' COLLATE NOCASE
                      AND pv.phrasalVerbHwd != ''
                )
                ORDER BY sortname ASC, is_phrasal_verb ASC, display_term ASC
                LIMIT ?
            """.trimIndent()
            args = arrayOf(likeArg, likeArg, fetchLimit)
        } else {
            sql = """
                SELECT DISTINCT l.id, l.hwd AS display_term, l.homnum, l.POS, l.sortname, 0 AS is_phrasal_verb
                FROM lookup l
                JOIN core c ON c.id = l.id
                WHERE l.hwd LIKE ? ESCAPE '\' COLLATE NOCASE
                  AND l.hwd != ''
                ORDER BY l.sortname ASC, CAST(l.homnum AS INTEGER) ASC
                LIMIT ?
            """.trimIndent()
            args = arrayOf(likeArg, fetchLimit)
        }

        val results = mutableListOf<LdoceSuggestion>()
        val seenKeys = hashSetOf<String>()
        runCatching {
            db.rawQuery(sql, args).use { cursor ->
                while (cursor.moveToNext() && results.size < limit) {
                    val id = cursor.getString(0).orEmpty()
                    val term = VocabTextQuality.cleanText(cursor.getString(1).orEmpty())
                    val homnum = cursor.getString(2).orEmpty().trim()
                    val pos = VocabTextQuality.cleanText(cursor.getString(3).orEmpty())
                    val isPhrasalVerb = cursor.getInt(5) == 1
                    if (term.isBlank()) continue
                    val key = "${term.lowercase()}|${LdoceXmlParser.normalizePos(pos)}"
                    if (seenKeys.add(key)) {
                        results.add(
                            LdoceSuggestion(
                                id = id,
                                headword = term,
                                pos = pos,
                                homnum = homnum,
                                isPhrasalVerb = isPhrasalVerb
                            )
                        )
                    }
                }
            }
        }.onFailure { err ->
            Log.w(TAG, "Autocomplete query failed for '$clean': ${err.message}")
        }
        results
    }

    suspend fun lookupWord(rawWord: String): DictionaryLookupResult = withContext(Dispatchers.IO) {
        val word = VocabTextQuality.cleanText(rawWord)
        if (word.isEmpty()) {
            return@withContext DictionaryLookupResult(warningMessage = "Enter a word first.")
        }

        val db = openReadOnlyDb()
            ?: return@withContext DictionaryLookupResult(
                warningMessage = "Longman SQLite database is not imported yet."
            )

        try {
            val tables = getCachedTableNames(db)
            val hasPhrasalVerbs = "phrasalverbs" in tables
            val hasCollocations = "collocations" in tables
            val hasThesaurus = "thesaurus" in tables

            // Handle XML-escaped &amp; rows in searchinflections (e.g. "B & B" -> "B &amp; B")
            val inflectionVariants = LdoceXmlParser.searchInflectionQueryVariants(word)
            val inflectionWhereClause = inflectionVariants.joinToString(" OR ") {
                "s.InflectionWords = ? COLLATE NOCASE"
            }

            // Always INNER JOIN core to filter out the 358 orphaned lookup rows.
            // Rank: 0 = exact headword, 1 = phrasalVerb, 2 = inflection.
            val searchArgs = mutableListOf(word)
            val searchSql = buildString {
                appendLine("WITH matches AS (")
                appendLine("    SELECT l.id, l.hwd, l.homnum, l.POS, l.sortname, NULL AS matched_phrasal_verb, 0 AS match_type")
                appendLine("    FROM lookup l")
                appendLine("    JOIN core c ON c.id = l.id")
                appendLine("    WHERE l.hwd = ? COLLATE NOCASE")

                if (hasPhrasalVerbs) {
                    searchArgs.add(word)
                    appendLine("    UNION ALL")
                    appendLine("    SELECT pv.id, l.hwd, pv.homnum, l.POS, l.sortname, pv.phrasalVerbHwd AS matched_phrasal_verb, 1 AS match_type")
                    appendLine("    FROM phrasalVerbs pv")
                    appendLine("    JOIN core c ON c.id = pv.id")
                    appendLine("    LEFT JOIN lookup l ON l.id = pv.id AND l.hwd = pv.hwd")
                    appendLine("    WHERE pv.phrasalVerbHwd = ? COLLATE NOCASE")
                }

                searchArgs.addAll(inflectionVariants)
                appendLine("    UNION ALL")
                appendLine("    SELECT s.id, l.hwd, l.homnum, l.POS, l.sortname, NULL AS matched_phrasal_verb, 2 AS match_type")
                appendLine("    FROM searchinflections s")
                appendLine("    JOIN core c ON c.id = s.id")
                appendLine("    JOIN lookup l ON l.id = s.id AND l.hwd = s.hwd")
                appendLine("    WHERE ($inflectionWhereClause)")
                appendLine(")")
                appendLine("SELECT")
                appendLine("    id,")
                appendLine("    COALESCE(hwd, '') AS hwd,")
                appendLine("    COALESCE(homnum, '') AS homnum,")
                appendLine("    COALESCE(POS, '') AS POS,")
                appendLine("    COALESCE(sortname, '') AS sortname,")
                appendLine("    MAX(matched_phrasal_verb) AS matched_phrasal_verb,")
                appendLine("    MIN(match_type) AS match_type")
                appendLine("FROM matches")
                appendLine("GROUP BY id")
                appendLine("ORDER BY match_type ASC, sortname ASC, CAST(homnum AS INTEGER) ASC")
                appendLine("LIMIT 4")
            }

            val matchedHits = mutableListOf<MatchedCoreHit>()
            db.rawQuery(searchSql, searchArgs.toTypedArray()).use { cursor ->
                while (cursor.moveToNext()) {
                    val id = cursor.getString(0).orEmpty()
                    val matchedPv = cursor.getString(5)?.takeIf { it.isNotBlank() }
                    val matchType = cursor.getInt(6)
                    if (id.isNotBlank()) {
                        // Only pass matchedPhrasalVerb when the match actually came from phrasalVerbs
                        matchedHits.add(
                            MatchedCoreHit(
                                id = id,
                                matchedPhrasalVerb = if (matchType == 1) matchedPv else null
                            )
                        )
                    }
                }
            }

            if (matchedHits.isEmpty()) {
                return@withContext DictionaryLookupResult(
                    warningMessage = "\"$word\" was not found in the Longman SQLite database."
                )
            }

            val entrySql = buildString {
                append("SELECT c.id, c.HWD, c.HOMNUM, c.CORE, ")
                append(if (hasCollocations) "col.collocations " else "NULL ")
                append("AS collocations_xml, ")
                append(if (hasThesaurus) "t.thesaurus " else "NULL ")
                append("AS thesaurus_xml ")
                append("FROM core c ")
                if (hasCollocations) append("LEFT JOIN collocations col ON col.id = c.id ")
                if (hasThesaurus) append("LEFT JOIN thesaurus t ON t.id = c.id ")
                append("WHERE c.id = ?")
            }

            val rawRows = mutableListOf<LdoceRawEntryRow>()
            for (hit in matchedHits) {
                val siblings = if (hit.matchedPhrasalVerb == null) {
                    querySiblingLookupForms(db, hit.id)
                } else {
                    emptyList()
                }
                db.rawQuery(entrySql, arrayOf(hit.id)).use { cursor ->
                    if (cursor.moveToFirst()) {
                        rawRows.add(
                            LdoceRawEntryRow(
                                id = cursor.getString(0).orEmpty(),
                                headword = cursor.getString(1).orEmpty(),
                                homnum = cursor.getString(2).orEmpty(),
                                coreXml = cursor.getString(3).orEmpty(),
                                collocationsXml = cursor.getString(4),
                                thesaurusXml = cursor.getString(5),
                                siblingLookupForms = siblings,
                                matchedPhrasalVerb = hit.matchedPhrasalVerb
                            )
                        )
                    }
                }
            }

            LdoceXmlParser.assembleLookupResult(word, rawRows)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Longman lookup failed for '$word'", e)
            DictionaryLookupResult(
                warningMessage = "Longman lookup error: ${e.localizedMessage ?: "database read failed"}"
            )
        }
    }

    suspend fun testSampleLookup(): Result<String> = withContext(Dispatchers.IO) {
        if (!isDatabaseInstalled()) {
            return@withContext Result.failure(IllegalStateException("No Longman SQLite database imported."))
        }
        val db = openReadOnlyDb()
            ?: return@withContext Result.failure(IllegalStateException("Could not open Longman SQLite database."))
        val hasPhrasalVerbs = "phrasalverbs" in getCachedTableNames(db)
        val probeWords = listOf("abandon", "ability", "opportunity", "mobile")
        for (word in probeWords) {
            val res = lookupWord(word)
            if (res.meaning.isNotBlank()) {
                val snippet = res.meaning.lineSequence().firstOrNull().orEmpty().take(64)
                val pvSuffix = if (hasPhrasalVerbs) " · Phrasal verbs enabled" else ""
                return@withContext Result.success(
                    "Longman DB verified! \"$word\" ${res.pronunciation} — $snippet$pvSuffix"
                )
            }
        }
        val firstHwd = db.rawQuery("SELECT HWD FROM core WHERE HWD != '' LIMIT 1", null).use { c ->
            if (c.moveToFirst()) c.getString(0).orEmpty() else ""
        }
        if (firstHwd.isBlank()) {
            return@withContext Result.failure(IllegalStateException("Longman database appears empty."))
        }
        val res = lookupWord(firstHwd)
        Result.success("Longman DB verified! Sample \"$firstHwd\": ${res.meaning.lineSequence().firstOrNull().orEmpty().take(72)}")
    }

    private fun openReadOnlyDb(): SQLiteDatabase? {
        if (!isDatabaseInstalled()) return null
        val existing = readOnlyDb
        if (existing != null && existing.isOpen) return existing
        return synchronized(dbLock) {
            val current = readOnlyDb
            if (current != null && current.isOpen) {
                current
            } else {
                runCatching {
                    SQLiteDatabase.openDatabase(
                        dbFile.absolutePath,
                        null,
                        SQLiteDatabase.OPEN_READONLY or SQLiteDatabase.NO_LOCALIZED_COLLATORS
                    )
                }.onFailure { err ->
                    Log.e(TAG, "Failed to open Longman DB read-only: ${err.message}")
                }.getOrNull().also { opened ->
                    readOnlyDb = opened
                    cachedTableNames = opened?.let { queryTableNames(it) }
                }
            }
        }
    }

    private fun getCachedTableNames(db: SQLiteDatabase): Set<String> {
        cachedTableNames?.let { return it }
        return synchronized(dbLock) {
            cachedTableNames ?: queryTableNames(db).also { cachedTableNames = it }
        }
    }

    private fun queryTableNames(db: SQLiteDatabase): Set<String> {
        val tables = hashSetOf<String>()
        db.rawQuery("SELECT name FROM sqlite_master WHERE type = 'table'", null).use { cursor ->
            while (cursor.moveToNext()) {
                val name = cursor.getString(0).orEmpty().lowercase()
                if (name.isNotBlank()) tables.add(name)
            }
        }
        return tables
    }

    private fun querySiblingLookupForms(db: SQLiteDatabase, coreId: String): List<Pair<String, String>> {
        val forms = mutableListOf<Pair<String, String>>()
        runCatching {
            db.rawQuery(
                "SELECT hwd, POS FROM lookup WHERE id = ? AND hwd != ''",
                arrayOf(coreId)
            ).use { cursor ->
                while (cursor.moveToNext()) {
                    val hwd = cursor.getString(0).orEmpty()
                    val pos = cursor.getString(1).orEmpty()
                    if (hwd.isNotBlank()) forms.add(hwd to pos)
                }
            }
        }
        return forms
    }

    private fun resolveDisplayName(uri: Uri): String {
        return runCatching {
            appContext.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0).orEmpty() else ""
            }.orEmpty()
        }.getOrDefault("")
    }

    private fun resolveFileSize(uri: Uri): Long {
        return runCatching {
            appContext.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { c ->
                if (c.moveToFirst() && !c.isNull(0)) c.getLong(0) else -1L
            } ?: -1L
        }.getOrDefault(-1L)
    }

    private fun cleanupSidecarFiles(baseFile: File) {
        listOf("-journal", "-wal", "-shm").forEach { suffix ->
            val sidecar = File("${baseFile.absolutePath}$suffix")
            if (sidecar.exists()) sidecar.delete()
        }
    }
}
