package com.example.data.export

import android.content.Context
import android.print.PrintAttributes
import android.print.PrintManager
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import com.example.data.model.AnkiStudyScheduler
import com.example.data.model.MasteryStatus
import com.example.data.model.Notebook
import com.example.data.model.VocabEntry
import com.example.data.remote.VocabTextQuality
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object NotebookExportPrintService {

    private val CSV_HEADERS = listOf(
        "Word",
        "Pronunciation",
        "Audio URL",
        "Word Family",
        "Meaning",
        "Synonyms",
        "Antonyms",
        "Collocations",
        "Example",
        "Mastery"
    )

    fun toCsv(entries: List<VocabEntry>): String {
        val sb = StringBuilder()
        sb.appendLine(CSV_HEADERS.joinToString(",") { escapeCsv(it) })
        entries.forEach { e ->
            val cols = listOf(
                VocabTextQuality.cleanText(VocabTextQuality.unescapeNewlines(e.word)),
                VocabTextQuality.cleanText(VocabTextQuality.unescapeNewlines(e.pronunciation)),
                e.audioUrl.trim(),
                e.wordFamily.map { VocabTextQuality.cleanText(VocabTextQuality.unescapeNewlines(it)) }.filter { it.isNotEmpty() }.joinToString("; "),
                VocabTextQuality.cleanMultilineMeaning(e.meaning),
                e.synonyms.map { VocabTextQuality.cleanText(VocabTextQuality.unescapeNewlines(it)) }.filter { it.isNotEmpty() }.joinToString("; "),
                e.antonyms.map { VocabTextQuality.cleanText(VocabTextQuality.unescapeNewlines(it)) }.filter { it.isNotEmpty() }.joinToString("; "),
                e.collocations.map { VocabTextQuality.cleanText(VocabTextQuality.unescapeNewlines(it)) }.filter { it.isNotEmpty() }.joinToString("; "),
                VocabTextQuality.cleanMultilineExample(e.example),
                e.parsedMastery.name
            )
            sb.appendLine(cols.joinToString(",") { escapeCsv(it) })
        }
        return sb.toString()
    }

    fun parseCsv(csvContent: String): List<VocabEntry> {
        val rows = parseCsvRows(csvContent)
        if (rows.isEmpty()) return emptyList()
        val startIdx = if (rows.first().firstOrNull()?.equals("word", ignoreCase = true) == true) 1 else 0
        return rows.drop(startIdx).mapNotNull { row ->
            val word = VocabTextQuality.cleanText(VocabTextQuality.unescapeNewlines(row.getOrNull(0).orEmpty()))
            if (word.isEmpty()) return@mapNotNull null
            VocabEntry(
                word = word,
                pronunciation = VocabTextQuality.cleanText(VocabTextQuality.unescapeNewlines(row.getOrNull(1).orEmpty())),
                audioUrl = row.getOrNull(2)?.trim().orEmpty(),
                wordFamily = splitSemicolonList(row.getOrNull(3)),
                meaning = VocabTextQuality.cleanMultilineMeaning(row.getOrNull(4).orEmpty()),
                synonyms = splitSemicolonList(row.getOrNull(5)),
                antonyms = splitSemicolonList(row.getOrNull(6)),
                collocations = splitSemicolonList(row.getOrNull(7)),
                example = VocabTextQuality.cleanMultilineExample(row.getOrNull(8).orEmpty()),
                masteryStatus = MasteryStatus.fromRaw(row.getOrNull(9)).name
            )
        }
    }

    fun toJsonBackup(notebooks: List<Notebook>, entries: List<VocabEntry>): String {
        val root = JSONObject()
        root.put("format", "vocab_notebook_backup_v1")
        root.put("exportedAt", System.currentTimeMillis())

        val nbArr = JSONArray()
        notebooks.forEach { nb ->
            val nbObj = JSONObject()
            nbObj.put("id", nb.id)
            nbObj.put("name", nb.name)
            val nbEntries = JSONArray()
            entries.filter { it.notebookId == nb.id }.forEach { e ->
                nbEntries.put(entryToJson(e))
            }
            nbObj.put("entries", nbEntries)
            nbArr.put(nbObj)
        }
        root.put("notebooks", nbArr)
        return root.toString(2)
    }

    fun parseJsonBackup(rawJson: String): List<Pair<String, List<VocabEntry>>> {
        val trimmed = rawJson.trim()
        if (trimmed.isEmpty()) return emptyList()
        val result = mutableListOf<Pair<String, List<VocabEntry>>>()

        if (trimmed.startsWith("[")) {
            val arr = JSONArray(trimmed)
            val entries = (0 until arr.length()).mapNotNull { i ->
                arr.optJSONObject(i)?.let { jsonToEntry(it) }
            }
            if (entries.isNotEmpty()) {
                result.add("Imported Notebook" to entries)
            }
            return result
        }

        val root = JSONObject(trimmed)
        val notebooksArr = root.optJSONArray("notebooks")
        if (notebooksArr != null) {
            for (i in 0 until notebooksArr.length()) {
                val nbObj = notebooksArr.optJSONObject(i) ?: continue
                val name = nbObj.optString("name", "Imported Notebook").trim().ifEmpty { "Imported Notebook" }
                val entriesArr = nbObj.optJSONArray("entries")
                val entries = if (entriesArr != null) {
                    (0 until entriesArr.length()).mapNotNull { idx ->
                        entriesArr.optJSONObject(idx)?.let { jsonToEntry(it) }
                    }
                } else {
                    emptyList()
                }
                result.add(name to entries)
            }
        } else if (root.has("entries")) {
            val entriesArr = root.optJSONArray("entries")
            val entries = if (entriesArr != null) {
                (0 until entriesArr.length()).mapNotNull { idx ->
                    entriesArr.optJSONObject(idx)?.let { jsonToEntry(it) }
                }
            } else {
                emptyList()
            }
            result.add(root.optString("name", "Imported Notebook") to entries)
        }
        return result
    }

    fun printNotebookAsPdf(
        context: Context,
        notebookTitle: String,
        entries: List<VocabEntry>,
        exportedAtMillis: Long = System.currentTimeMillis()
    ) {
        val html = buildPrintableHtml(notebookTitle, entries, exportedAtMillis)
        val fileTimestamp = formatFileTimestamp(exportedAtMillis)
        val webView = WebView(context)
        webView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean = false
            override fun onPageFinished(view: WebView?, url: String?) {
                val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager ?: return
                val jobName = "Vocabulary Notebook - ${notebookTitle.ifBlank { "Sheet" }} - $fileTimestamp"
                val adapter = view?.createPrintDocumentAdapter(jobName) ?: return
                val attributes = PrintAttributes.Builder()
                    .setMediaSize(PrintAttributes.MediaSize.ISO_A4.asLandscape())
                    .setMinMargins(PrintAttributes.Margins.NO_MARGINS)
                    .setColorMode(PrintAttributes.COLOR_MODE_MONOCHROME)
                    .build()
                printManager.print(jobName, adapter, attributes)
            }
        }
        webView.loadDataWithBaseURL(null, html, "text/html", "UTF-8", null)
    }

    internal fun buildPrintableHtml(
        title: String,
        entries: List<VocabEntry>,
        exportedAtMillis: Long = System.currentTimeMillis()
    ): String {
        val formattedTimestamp = formatDisplayTimestamp(exportedAtMillis)
        val masteredCount = entries.count { it.parsedMastery == MasteryStatus.MASTERED }
        val learningCount = entries.count { it.parsedMastery == MasteryStatus.LEARNING }
        val newCount = entries.count { it.parsedMastery == MasteryStatus.NEW }
        val rowsHtml = entries.joinToString("\n") { e ->
            val synAnt = buildString {
                if (e.synonyms.isNotEmpty()) append("<strong>Syn:</strong> ${escapeHtml(e.synonyms.joinToString(", "))}")
                if (e.synonyms.isNotEmpty() && e.antonyms.isNotEmpty()) append("<br/>")
                if (e.antonyms.isNotEmpty()) append("<strong>Ant:</strong> ${escapeHtml(e.antonyms.joinToString(", "))}")
            }
            val cleanMeaning = VocabTextQuality.cleanMultilineMeaning(e.meaning)
            val cleanExample = VocabTextQuality.cleanMultilineExample(e.example)
            val boldedExample = highlightWordInHtml(cleanExample, e.word).replace("\n", "<br/>")
            val mastery = e.parsedMastery
            val statusClass = when (mastery) {
                MasteryStatus.MASTERED -> "status-mastered"
                MasteryStatus.LEARNING -> "status-learning"
                MasteryStatus.NEW -> "status-new"
            }
            val statusSymbol = when (mastery) {
                MasteryStatus.MASTERED -> "&#10003;"
                MasteryStatus.LEARNING -> "&#9680;"
                MasteryStatus.NEW -> "&#9675;"
            }
            """
            <tr>
              <td class="word-col">${escapeHtml(e.word)}</td>
              <td class="status-col"><span class="status-badge $statusClass">$statusSymbol ${escapeHtml(mastery.label)}</span></td>
              <td class="ipa-col">${escapeHtml(e.pronunciation)}</td>
              <td>${escapeHtml(e.wordFamily.joinToString(", "))}</td>
              <td>${escapeHtml(cleanMeaning).replace("\n", "<br/>")}</td>
              <td>$synAnt</td>
              <td>${escapeHtml(e.collocations.joinToString(", "))}</td>
              <td>$boldedExample</td>
            </tr>
            """.trimIndent()
        }

        return """
        <!DOCTYPE html>
        <html>
        <head>
          <meta charset="utf-8" />
          <style>
            @page { size: landscape; margin: 12mm; }
            body { font-family: Georgia, "Times New Roman", serif; color: #111; background: #fff; margin: 0; padding: 12px; }
            h1 { font-size: 20px; margin: 0 0 4px 0; border-bottom: 2px solid #111; padding-bottom: 6px; letter-spacing: 0.4px; }
            .subtitle { font-family: sans-serif; font-size: 11px; color: #444; margin-bottom: 12px; display: flex; justify-content: space-between; align-items: baseline; gap: 12px; }
            .export-timestamp { color: #555; font-size: 10.5px; white-space: nowrap; }
            table { width: 100%; border-collapse: collapse; table-layout: fixed; font-family: sans-serif; font-size: 10.5px; }
            th, td { border: 1px solid #222; padding: 6px 7px; vertical-align: top; word-wrap: break-word; }
            th { background: #efefef; font-weight: 700; text-align: left; text-transform: uppercase; font-size: 9.5px; letter-spacing: 0.4px; }
            .word-col { font-family: Georgia, serif; font-weight: 700; font-size: 12px; width: 11%; }
            .status-col { text-align: center; vertical-align: middle; width: 9%; }
            .status-badge { display: inline-block; padding: 2px 6px; border-radius: 10px; font-size: 9px; font-weight: 700; letter-spacing: 0.2px; white-space: nowrap; }
            .status-mastered { background: #111; color: #fff; border: 1px solid #111; }
            .status-learning { background: #e8e8e8; color: #111; border: 1px solid #222; }
            .status-new { background: #fff; color: #333; border: 1px dashed #666; }
            .ipa-col { font-family: monospace; font-size: 10px; width: 10%; }
          </style>
        </head>
        <body>
          <h1>${escapeHtml(title.ifBlank { "Vocabulary Notebook" })}</h1>
          <div class="subtitle">
            <span>${entries.size} vocabulary entries · $masteredCount Mastered · $learningCount Learning · $newCount New</span>
            <span class="export-timestamp">Exported ${escapeHtml(formattedTimestamp)}</span>
          </div>
          <table>
            <thead>
              <tr>
                <th style="width:11%">Word</th>
                <th style="width:9%; text-align:center">Status</th>
                <th style="width:10%">Pronunciation</th>
                <th style="width:13%">Word family</th>
                <th style="width:17%">Meaning</th>
                <th style="width:12%">Synonyms / Antonyms</th>
                <th style="width:11%">Collocations</th>
                <th style="width:17%">Example</th>
              </tr>
            </thead>
            <tbody>
              $rowsHtml
            </tbody>
          </table>
        </body>
        </html>
        """.trimIndent()
    }

    private fun formatDisplayTimestamp(epochMillis: Long): String {
        val formatter = SimpleDateFormat("MMM d, yyyy 'at' h:mm a", Locale.getDefault())
        return formatter.format(Date(epochMillis))
    }

    private fun formatFileTimestamp(epochMillis: Long): String {
        val formatter = SimpleDateFormat("yyyy-MM-dd_HH-mm", Locale.US)
        return formatter.format(Date(epochMillis))
    }

    private fun entryToJson(e: VocabEntry): JSONObject = JSONObject().apply {
        put("word", VocabTextQuality.cleanText(VocabTextQuality.unescapeNewlines(e.word)))
        put("pronunciation", VocabTextQuality.cleanText(VocabTextQuality.unescapeNewlines(e.pronunciation)))
        put("audioUrl", e.audioUrl.trim())
        put("wordFamily", JSONArray(e.wordFamily.map { VocabTextQuality.cleanText(VocabTextQuality.unescapeNewlines(it)) }))
        put("meaning", VocabTextQuality.cleanMultilineMeaning(e.meaning))
        put("synonyms", JSONArray(e.synonyms.map { VocabTextQuality.cleanText(VocabTextQuality.unescapeNewlines(it)) }))
        put("antonyms", JSONArray(e.antonyms.map { VocabTextQuality.cleanText(VocabTextQuality.unescapeNewlines(it)) }))
        put("collocations", JSONArray(e.collocations.map { VocabTextQuality.cleanText(VocabTextQuality.unescapeNewlines(it)) }))
        put("example", VocabTextQuality.cleanMultilineExample(e.example))
        put("masteryStatus", e.parsedMastery.name)
        put("srsIntervalDays", e.srsIntervalDays)
        put("srsEaseFactor", e.srsEaseFactor)
        put("srsRepetitions", e.srsRepetitions)
        put("srsLapses", e.srsLapses)
        put("srsDueAtMillis", e.srsDueAtMillis)
        put("srsLastReviewedAtMillis", e.srsLastReviewedAtMillis)
    }

    private fun jsonToEntry(obj: JSONObject): VocabEntry? {
        val word = VocabTextQuality.cleanText(VocabTextQuality.unescapeNewlines(obj.optString("word", "")))
        if (word.isEmpty()) return null
        val rawEase = obj.optDouble("srsEaseFactor", AnkiStudyScheduler.DEFAULT_EASE_FACTOR)
        val safeEase = if (rawEase.isNaN() || rawEase <= 0.0) {
            AnkiStudyScheduler.DEFAULT_EASE_FACTOR
        } else {
            rawEase.coerceIn(AnkiStudyScheduler.MIN_EASE_FACTOR, AnkiStudyScheduler.MAX_EASE_FACTOR)
        }
        return VocabEntry(
            word = word,
            pronunciation = VocabTextQuality.cleanText(VocabTextQuality.unescapeNewlines(obj.optString("pronunciation", ""))),
            audioUrl = obj.optString("audioUrl", "").trim(),
            wordFamily = jsonArrayToList(obj.optJSONArray("wordFamily")),
            meaning = VocabTextQuality.cleanMultilineMeaning(obj.optString("meaning", "")),
            synonyms = jsonArrayToList(obj.optJSONArray("synonyms")),
            antonyms = jsonArrayToList(obj.optJSONArray("antonyms")),
            collocations = jsonArrayToList(obj.optJSONArray("collocations")),
            example = VocabTextQuality.cleanMultilineExample(obj.optString("example", "")),
            masteryStatus = MasteryStatus.fromRaw(obj.optString("masteryStatus", "NEW")).name,
            srsIntervalDays = obj.optDouble("srsIntervalDays", 0.0).takeUnless { it.isNaN() }?.coerceAtLeast(0.0) ?: 0.0,
            srsEaseFactor = safeEase,
            srsRepetitions = obj.optInt("srsRepetitions", 0).coerceAtLeast(0),
            srsLapses = obj.optInt("srsLapses", 0).coerceAtLeast(0),
            srsDueAtMillis = obj.optLong("srsDueAtMillis", 0L).coerceAtLeast(0L),
            srsLastReviewedAtMillis = obj.optLong("srsLastReviewedAtMillis", 0L).coerceAtLeast(0L)
        )
    }

    private fun jsonArrayToList(arr: JSONArray?): List<String> {
        if (arr == null) return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val item = VocabTextQuality.cleanText(VocabTextQuality.unescapeNewlines(arr.optString(i, "")))
                if (item.isNotEmpty()) add(item)
            }
        }
    }

    private fun splitSemicolonList(raw: String?): List<String> =
        VocabTextQuality.unescapeNewlines(raw.orEmpty())
            .split(";", "|")
            .map { VocabTextQuality.cleanText(it) }
            .filter { it.isNotEmpty() }
            .take(20)

    private fun escapeCsv(value: String): String {
        val needsQuotes = value.contains(',') || value.contains('"') || value.contains('\n') || value.contains('\r')
        return if (needsQuotes) "\"${value.replace("\"", "\"\"")}\"" else value
    }

    private fun parseCsvRows(input: String): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        val currentRow = mutableListOf<String>()
        val field = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < input.length) {
            val c = input[i]
            if (inQuotes) {
                if (c == '"') {
                    if (i + 1 < input.length && input[i + 1] == '"') {
                        field.append('"')
                        i++
                    } else {
                        inQuotes = false
                    }
                } else {
                    field.append(c)
                }
            } else {
                when (c) {
                    '"' -> inQuotes = true
                    ',' -> {
                        currentRow.add(field.toString())
                        field.clear()
                    }
                    '\n' -> {
                        currentRow.add(field.toString())
                        field.clear()
                        if (currentRow.any { it.isNotBlank() }) rows.add(currentRow.toList())
                        currentRow.clear()
                    }
                    '\r' -> Unit
                    else -> field.append(c)
                }
            }
            i++
        }
        if (field.isNotEmpty() || currentRow.isNotEmpty()) {
            currentRow.add(field.toString())
            if (currentRow.any { it.isNotBlank() }) rows.add(currentRow.toList())
        }
        return rows
    }

    private fun escapeHtml(text: String): String = text
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")

    private fun highlightWordInHtml(sentence: String, word: String): String {
        val escapedSentence = escapeHtml(sentence)
        val cleanWord = word.trim()
        if (cleanWord.isEmpty()) return escapedSentence
        val regex = Regex("(?i)\\b${Regex.escape(escapeHtml(cleanWord))}[a-z]*\\b")
        return regex.replace(escapedSentence) { "<strong>${it.value}</strong>" }
    }
}
