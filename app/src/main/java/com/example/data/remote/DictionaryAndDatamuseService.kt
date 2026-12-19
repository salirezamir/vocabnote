package com.example.data.remote

import android.util.Log
import com.example.data.settings.AppSettings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

private const val TAG = "DictionaryService"

data class DictionaryLookupResult(
    val pronunciation: String = "",
    val audioUrl: String = "",
    val wordFamily: List<String> = emptyList(),
    val meaning: String = "",
    val synonyms: List<String> = emptyList(),
    val antonyms: List<String> = emptyList(),
    val collocations: List<String> = emptyList(),
    val example: String = "",
    val detectedPartsOfSpeech: Set<String> = emptySet(),
    val primaryPartOfSpeech: String = "",
    val hasFullSentenceExample: Boolean = false,
    val hasRawNoisyCollocations: Boolean = false,
    val hasUnverifiedDatamuseSynonyms: Boolean = false,
    val sourcesUsed: List<String> = emptyList(),
    val warningMessage: String? = null
)

object VocabTextQuality {
    val DATAMUSE_STOPWORDS: Set<String> = setOf(
        "such", "mere", "few", "other", "how", "does", "non", "self", "sexual",
        "the", "and", "for", "that", "this", "these", "those", "with", "from",
        "very", "more", "most", "some", "many", "much", "into", "onto", "what",
        "when", "where", "who", "whom", "which", "not", "are", "was", "were",
        "has", "have", "had", "did", "can", "will", "would", "should", "could",
        "may", "might", "must", "its", "our", "your", "their", "his", "her",
        "one", "two", "all", "any", "each", "every", "own", "same", "only",
        "also", "just", "too", "even", "still", "here", "there", "then", "than",
        "about", "over", "under", "between", "through", "during", "before",
        "after", "above", "below", "been", "being", "whose", "else",
        "often", "ever", "never", "once", "both", "either", "neither"
    )

    // Severed second halves of hyphenated compounds frequently returned by Datamuse (e.g. "footed albatross", "degree burglary")
    private val TRUNCATED_COMPOUND_HEADS: Set<String> = setOf(
        "footed", "handed", "headed", "hearted", "legged", "eyed", "eared", "faced",
        "feathered", "minded", "necked", "nosed", "shaped", "sided", "sized", "skinned",
        "sleeved", "spoken", "styled", "tailed", "throated", "tiered", "toned", "tongued",
        "topped", "waisted", "walled", "winged", "worded", "worn", "coated", "colored",
        "coloured", "aged", "based", "born", "built", "driven", "fed", "filled", "fired",
        "grown", "laid", "led", "lined", "lit", "made", "owned", "paid", "plated",
        "powered", "priced", "proof", "rated", "related", "run", "seated", "starred",
        "storied", "stranded", "striped", "backed", "bellied", "billed", "blooded",
        "bodied", "boned", "bound", "brained", "breasted", "bred", "brimmed", "chested",
        "chinned", "clawed", "collared", "crested", "crowned", "finned", "fisted",
        "flanked", "framed", "furred", "haired", "horned", "jawed", "kneed", "lipped",
        "maned", "mouthed", "pawed", "plumed", "ribbed", "scaled", "shouldered",
        "snouted", "spined", "spotted", "toed", "toothed", "tufted", "webbed", "whiskered",
        "degree", "century", "minute", "hour", "dollar", "cent", "pound", "ounce",
        "gram", "kilogram", "inch", "yard", "mile", "meter", "metre", "story", "storey",
        "fold", "star", "seat", "door", "wheel", "lane", "bit", "byte", "class", "grade",
        "tier", "term", "rate", "scale", "hand", "carat", "karat", "watt", "volt",
        "cylinder", "ply", "acre", "gallon", "liter", "litre"
    )

    private val NEGATION_PREFIXES = listOf("un", "in", "im", "il", "ir", "non", "dis", "anti")

    private val STANDARD_EDLY_ADVERBS: Set<String> = setOf(
        "admittedly", "allegedly", "animatedly", "assuredly", "blessedly", "collectedly",
        "composedly", "concernedly", "confusedly", "contentedly", "crookedly", "cursedly",
        "decidedly", "delightedly", "deservedly", "detachedly", "determinedly", "devotedly",
        "disappointedly", "distractedly", "doggedly", "exaggeratedly", "excitedly", "fixedly",
        "guardedly", "heatedly", "hurriedly", "impliedly", "indebtedly", "inspiredly",
        "intendedly", "interestedly", "isolatedly", "jaggedly", "learnedly", "limitedly",
        "markedly", "measuredly", "mixedly", "nakedly", "open-mindedly", "perplexedly",
        "pleasedly", "pointedly", "professedly", "pronouncedly", "raggedly", "relaxedly",
        "repeatedly", "reportedly", "reputedly", "reservedly", "resignedly", "restrainedly",
        "ruggedly", "sacredly", "scatteredly", "secludedly", "shamefacedly", "single-mindedly",
        "spiritedly", "strainedly", "stressedly", "studiedly", "subduedly", "supposedly",
        "taintedly", "tiredly", "unabashedly", "unashamedly", "unconcernedly", "undisguisedly",
        "undoubtedly", "unexpectedly", "unfeignedly", "unfoundedly", "unhurriedly",
        "unreservedly", "veiledly", "wholeheartedly", "wickedly", "wretchedly"
    )

    private val STANDARD_TARGET_INE_DERIVATIONS: Set<String> = setOf(
        "alkaline", "crystalline", "elephantine", "heroine", "labyrinthine", "serpentine"
    )

    private val STANDARD_ISHNESS_WORDS: Set<String> = setOf(
        "childishness", "feverishness", "foolishness", "garishness", "lavishness",
        "peevishness", "selfishness", "sheepishness", "sluggishness", "squeamishness",
        "stylishness"
    )

    private val RARE_OR_ARCHAIC_SYNONYMS: Set<String> = setOf(
        "ambulant", "peripatetic", "fickle", "mercurial"
    )

    private val SENTENCE_ABBREVIATIONS: Set<String> = setOf(
        "mr.", "mrs.", "ms.", "dr.", "prof.", "sr.", "jr.", "st.", "vs.", "etc.",
        "e.g.", "i.e.", "u.s.", "u.k.", "no.", "fig.", "inc.", "ltd.", "co."
    )

    private val WHITESPACE_REGEX = Regex("[\\u00A0\\u2000-\\u200B\\uFEFF\\s]+")
    private val VALID_TOKEN_REGEX = Regex("^[a-zA-Z]+(?:-[a-zA-Z]+)?$")
    private val LITERAL_NEWLINE_REGEX = Regex("""\\r\\n|\\n|\\r""")
    private val WORD_FAMILY_COLON_REGEX = Regex("^\\(?\\s*([a-zA-Z.]+)\\s*\\)?\\s*[:\\-–—]\\s*(.+)$")
    private val WORD_FAMILY_PAREN_REGEX = Regex("^\\(\\s*([a-zA-Z.]+)\\s*\\)\\s+(.+)$")
    private val SENTENCE_BOUNDARY_REGEX = Regex("(?<=[.!?][\"”’']?)\\s+(?=[\"'“‘]?[A-Z])")
    private val TRIPLE_LETTER_REGEX = Regex("(.)\\1\\1")

    fun unescapeNewlines(raw: String): String {
        if (raw.isEmpty()) return ""
        return LITERAL_NEWLINE_REGEX
            .replace(raw, "\n")
            .replace("\r\n", "\n")
            .replace('\r', '\n')
    }

    fun cleanText(raw: String): String {
        return raw
            .replace('\u00A0', ' ')
            .replace(WHITESPACE_REGEX, " ")
            .trim()
    }

    fun cleanDefinition(raw: String): String {
        val singleLine = cleanText(unescapeNewlines(raw))
        return singleLine.trimEnd { it == ':' || it.isWhitespace() }
    }

    fun cleanMultilineMeaning(raw: String): String {
        val lines = unescapeNewlines(raw)
            .split('\n')
            .map { cleanDefinition(it) }
            .filter { it.isNotBlank() }
        return lines.distinctBy { it.lowercase() }.joinToString("\n")
    }

    fun cleanMultilineExample(raw: String): String {
        val lines = unescapeNewlines(raw)
            .split('\n')
            .flatMap { line -> splitMergedSentences(cleanText(line)) }
            .map { cleanText(it) }
            .filter { it.isNotBlank() }
        return lines.distinctBy { it.lowercase() }.joinToString("\n")
    }

    private fun splitMergedSentences(line: String): List<String> {
        if (line.length < 30) return if (line.isBlank()) emptyList() else listOf(line)
        val rawParts = SENTENCE_BOUNDARY_REGEX.split(line)
        if (rawParts.size <= 1) return listOf(line)

        val merged = mutableListOf<String>()
        for (part in rawParts) {
            val trimmed = part.trim()
            if (trimmed.isEmpty()) continue
            val prev = merged.lastOrNull()
            if (prev != null && shouldKeepAttachedToPrevious(prev, trimmed)) {
                merged[merged.lastIndex] = "$prev $trimmed"
            } else {
                merged.add(trimmed)
            }
        }
        return merged
    }

    private fun shouldKeepAttachedToPrevious(prev: String, next: String): Boolean {
        val lastToken = prev.substringAfterLast(' ').trimStart('"', '\'', '“', '‘', '(').lowercase()
        if (lastToken in SENTENCE_ABBREVIATIONS) return true
        if (lastToken.length == 2 && lastToken[0].isLetter() && lastToken[1] == '.') return true
        // Avoid splitting short fragments that aren't standalone sentences
        if (prev.length < 15 || next.length < 12) return true
        return false
    }

    fun isFullSentence(raw: String): Boolean {
        val text = cleanText(raw)
        if (text.length < 15) return false
        val strippedStart = text.trimStart('"', '\'', '“', '‘', '(')
        val strippedEnd = text.trimEnd('"', '\'', '”', '’', ')')
        if (strippedStart.isEmpty() || strippedEnd.isEmpty()) return false
        val startsWithCapital = strippedStart.first().isUpperCase()
        val endsWithPunctuation = strippedEnd.last() in charArrayOf('.', '!', '?')
        return startsWithCapital && endsWithPunctuation
    }

    fun hasCleanFullSentenceExample(example: String): Boolean {
        val lines = cleanMultilineExample(example)
            .split('\n')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        return lines.isNotEmpty() && lines.all { isFullSentence(it) }
    }

    fun isValidDatamuseCollocationToken(
        token: String,
        targetWord: String,
        rejectTruncatedCompoundHead: Boolean = false
    ): Boolean {
        val clean = cleanText(token).lowercase()
        if (clean.length < 3) return false
        val target = targetWord.trim().lowercase()
        if (clean == target) return false
        if (clean in DATAMUSE_STOPWORDS) return false
        if (rejectTruncatedCompoundHead && clean in TRUNCATED_COMPOUND_HEADS) return false
        if (areNegationOpposites(clean, target)) return false
        return VALID_TOKEN_REGEX.matches(clean)
    }

    fun isTruncatedCompoundCollocation(phrase: String): Boolean {
        val words = cleanText(phrase).lowercase().split(' ').filter { it.isNotBlank() }
        return words.size == 2 && words[0] in TRUNCATED_COMPOUND_HEADS
    }

    fun isNonsensicalOrContradictoryCollocation(
        phrase: String,
        targetWord: String,
        antonyms: Set<String> = emptySet()
    ): Boolean {
        val words = cleanText(phrase).lowercase().split(' ').filter { it.isNotBlank() }
        if (words.size < 2) return true

        val lowerAntonyms = antonyms.map { cleanText(it).lowercase() }.filter { it.isNotBlank() }.toSet()
        val target = cleanText(targetWord).lowercase()

        for (i in words.indices) {
            for (j in i + 1 until words.size) {
                val a = words[i]
                val b = words[j]
                if (a == b) return true
                if (areNegationOpposites(a, b)) return true
            }
        }

        if (lowerAntonyms.isNotEmpty() && words.any { it == target || singularizeToken(it) == singularizeToken(target) }) {
            if (words.any { it != target && it in lowerAntonyms }) return true
        }
        return false
    }

    fun canonicalCollocationKey(phrase: String): String {
        return cleanText(phrase)
            .lowercase()
            .split(' ')
            .filter { it.isNotBlank() }
            .joinToString(" ") { singularizeToken(it) }
    }

    fun sanitizeCollocations(
        collocations: List<String>,
        targetWord: String,
        antonyms: Collection<String> = emptyList(),
        maxCount: Int = 4
    ): List<String> {
        val target = cleanText(targetWord).lowercase()
        val antSet = antonyms.map { cleanText(it).lowercase() }.filter { it.isNotBlank() }.toSet()
        val seenKeys = linkedSetOf<String>()
        val result = mutableListOf<String>()

        for (raw in collocations) {
            val phrase = cleanText(unescapeNewlines(raw))
            if (phrase.isBlank()) continue
            val words = phrase.lowercase().split(' ').filter { it.isNotBlank() }
            if (words.size < 2) continue
            if (words.any { w -> w != target && w in DATAMUSE_STOPWORDS }) continue
            if (isTruncatedCompoundCollocation(phrase)) continue
            if (isNonsensicalOrContradictoryCollocation(phrase, target, antSet)) continue

            val canonical = canonicalCollocationKey(phrase)
            if (seenKeys.add(canonical)) {
                result.add(phrase)
                if (result.size >= maxCount) break
            }
        }
        return result
    }

    fun containsNoisyCollocation(
        collocations: List<String>,
        targetWord: String,
        antonyms: Collection<String> = emptyList()
    ): Boolean {
        if (collocations.isEmpty()) return true
        val target = cleanText(targetWord).lowercase()
        val antSet = antonyms.map { cleanText(it).lowercase() }.filter { it.isNotBlank() }.toSet()
        val seenCanonical = hashSetOf<String>()

        for (phrase in collocations) {
            val cleaned = cleanText(unescapeNewlines(phrase))
            val words = cleaned.lowercase().split(' ').filter { it.isNotBlank() }
            if (words.size < 2) return true
            if (words.any { w -> w != target && w in DATAMUSE_STOPWORDS }) return true
            if (isTruncatedCompoundCollocation(cleaned)) return true
            if (isNonsensicalOrContradictoryCollocation(cleaned, target, antSet)) return true
            if (!seenCanonical.add(canonicalCollocationKey(cleaned))) return true
        }
        return false
    }

    fun normalizeWordFamilyLabel(rawLabel: String): String? {
        return when (rawLabel.trim().lowercase().trimEnd('.')) {
            "n", "noun" -> "noun"
            "v", "verb", "vb" -> "verb"
            "adj", "adjective" -> "adj"
            "adv", "adverb" -> "adv"
            else -> null
        }
    }

    fun isLikelyCoinedWord(lemma: String, targetWord: String): Boolean {
        val clean = lemma.trim().lowercase()
        val targetLower = targetWord.trim().lowercase()
        if (clean.length < 2 || clean.length > 26) return true
        if (!VALID_TOKEN_REGEX.matches(clean)) return true
        if (TRIPLE_LETTER_REGEX.containsMatchIn(clean)) return true

        // Reject novel -edly adverbs (e.g. "hardwiredly") unless standard English
        if (clean.endsWith("edly") && clean !in STANDARD_EDLY_ADVERBS) return true

        // Reject coined noun + "ine" adjectives (e.g. "albatrossine")
        if (clean.endsWith("ine") && targetLower.length >= 5 &&
            clean == "${targetLower}ine" && clean !in STANDARD_TARGET_INE_DERIVATIONS
        ) {
            return true
        }

        // Reject awkward double-suffixed coinages
        if (clean.endsWith("lyness") || clean.endsWith("nessly") ||
            clean.endsWith("ablely") || clean.endsWith("iblely") ||
            clean.endsWith("fuly") || clean.endsWith("inglyness")
        ) {
            return true
        }
        if (clean.endsWith("ishness") && clean !in STANDARD_ISHNESS_WORDS) return true

        return false
    }

    fun sanitizeWordFamily(items: List<String>, targetWord: String): List<String> {
        val targetLower = cleanText(targetWord).lowercase()
        val seenPairs = linkedSetOf<String>()
        val cleaned = mutableListOf<String>()

        for (raw in items) {
            val item = cleanText(unescapeNewlines(raw))
            if (item.isBlank()) continue
            val parsed = parseNormalizedWordFamilyItem(item) ?: continue
            val (canonicalPos, lemma) = parsed
            if (isLikelyCoinedWord(lemma, targetLower)) continue

            val formatted = "$canonicalPos: $lemma"
            val dedupKey = "$canonicalPos:$lemma"
            if (seenPairs.add(dedupKey)) {
                cleaned.add(formatted)
            }
        }

        // Reject lists that only repeat the exact same base word across different POS tags
        val distinctLemmas = cleaned.map { extractWordFamilyLemma(it) }.filter { it.isNotBlank() }.toSet()
        val hasDistinctMorphology = distinctLemmas.any { it != targetLower }
        if (!hasDistinctMorphology) {
            return emptyList()
        }

        // Prevent duplicate occurrences of the exact target word repeated under multiple POS labels
        var keptTargetOnce = false
        return cleaned.filter { item ->
            val lemma = extractWordFamilyLemma(item)
            if (lemma == targetLower) {
                if (keptTargetOnce) false else {
                    keptTargetOnce = true
                    true
                }
            } else {
                true
            }
        }.take(6)
    }

    fun isWeakOrFakeWordFamily(items: List<String>, targetWord: String): Boolean {
        val sanitized = sanitizeWordFamily(items, targetWord)
        return sanitized.size < 2
    }

    fun filterRareDatamuseSynonyms(synonyms: List<String>, targetWord: String): List<String> {
        val targetLower = cleanText(targetWord).lowercase()
        return synonyms
            .map { cleanText(it) }
            .filter { syn ->
                val lower = syn.lowercase()
                lower.isNotBlank() &&
                    lower != targetLower &&
                    lower !in RARE_OR_ARCHAIC_SYNONYMS &&
                    lower !in DATAMUSE_STOPWORDS
            }
            .distinctBy { it.lowercase() }
    }

    private fun parseNormalizedWordFamilyItem(item: String): Pair<String, String>? {
        val colonMatch = WORD_FAMILY_COLON_REGEX.matchEntire(item)
        val parenMatch = if (colonMatch == null) WORD_FAMILY_PAREN_REGEX.matchEntire(item) else null
        val match = colonMatch ?: parenMatch ?: return null

        val posLabel = normalizeWordFamilyLabel(match.groupValues[1]) ?: return null
        val rawLemma = match.groupValues[2]
            .replace(Regex("\\([^)]*\\)"), "")
            .trim()
            .trimEnd('.', ',', ';', ':')
            .lowercase()

        if (rawLemma.isBlank() || ' ' in rawLemma) return null
        return posLabel to rawLemma
    }

    private fun extractWordFamilyLemma(item: String): String {
        val afterColon = if (':' in item) item.substringAfter(':') else item
        return afterColon
            .replace(Regex("\\([^)]*\\)"), "")
            .trim()
            .lowercase()
    }

    private fun areNegationOpposites(a: String, b: String): Boolean {
        val (shorter, longer) = if (a.length <= b.length) a to b else b to a
        if (shorter.length < 3) return false
        return NEGATION_PREFIXES.any { prefix ->
            longer == "$prefix$shorter" || longer == "$prefix-$shorter"
        }
    }

    private fun singularizeToken(token: String): String {
        if (token.length <= 3) return token
        return when {
            token.endsWith("ies") && token.length > 4 -> token.dropLast(3) + "y"
            token.endsWith("ches") || token.endsWith("shes") ||
                token.endsWith("xes") || token.endsWith("zes") ||
                token.endsWith("sses") -> token.dropLast(2)
            token.endsWith("s") &&
                !token.endsWith("ss") &&
                !token.endsWith("us") &&
                !token.endsWith("is") &&
                !token.endsWith("os") -> token.dropLast(1)
            else -> token
        }
    }
}

private data class FreeDictEntryDto(
    val phonetic: String? = null,
    val phonetics: List<FreeDictPhoneticDto>? = null,
    val meanings: List<FreeDictMeaningDto>? = null
)

private data class FreeDictPhoneticDto(
    val text: String? = null,
    val audio: String? = null
)

private data class FreeDictMeaningDto(
    val partOfSpeech: String? = null,
    val definitions: List<FreeDictDefinitionDto>? = null,
    val synonyms: List<String>? = null,
    val antonyms: List<String>? = null
)

private data class FreeDictDefinitionDto(
    val definition: String? = null,
    val example: String? = null,
    val synonyms: List<String>? = null,
    val antonyms: List<String>? = null
)

private data class DatamuseWordDto(
    val word: String? = null
)

class DictionaryAndDatamuseService(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .build()
) {
    private val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val dictEntriesAdapter = moshi.adapter<List<FreeDictEntryDto>>(
        Types.newParameterizedType(List::class.java, FreeDictEntryDto::class.java)
    )

    private val datamuseListAdapter = moshi.adapter<List<DatamuseWordDto>>(
        Types.newParameterizedType(List::class.java, DatamuseWordDto::class.java)
    )

    suspend fun lookupWord(
        rawWord: String,
        settings: AppSettings
    ): DictionaryLookupResult = withContext(Dispatchers.IO) {
        val word = VocabTextQuality.cleanText(rawWord)
        if (word.isEmpty()) {
            return@withContext DictionaryLookupResult(warningMessage = "Enter a word first.")
        }

        val encoded = URLEncoder.encode(word.lowercase(), "UTF-8")
        val sources = mutableListOf<String>()
        val warnings = mutableListOf<String>()

        coroutineScope {
            // Stage 1: Fetch Free Dictionary + POS-independent Datamuse synonyms/antonyms in parallel
            val dictDeferred = if (settings.useFreeDictionaryApi || settings.customDictionaryUrl.isNotBlank()) {
                async { fetchFreeDictionary(word, encoded, settings.customDictionaryUrl) }
            } else {
                null
            }
            val synDeferred = if (settings.useDatamuseApi) {
                async { fetchDatamuseWords("https://api.datamuse.com/words?rel_syn=$encoded&max=6") }
            } else {
                null
            }
            val antDeferred = if (settings.useDatamuseApi) {
                async { fetchDatamuseWords("https://api.datamuse.com/words?rel_ant=$encoded&max=6") }
            } else {
                null
            }

            val dictData = dictDeferred?.await()
            val detectedPos = dictData?.partsOfSpeech.orEmpty()
            val primaryPos = dictData?.primaryPartOfSpeech.orEmpty()

            val dmSyns = VocabTextQuality.filterRareDatamuseSynonyms(
                synDeferred?.await().orEmpty(),
                word
            )
            val dmAnts = antDeferred?.await().orEmpty()
                .map { VocabTextQuality.cleanText(it) }
                .filter { it.isNotBlank() && it.lowercase() != word.lowercase() }

            val mergedAntonyms = linkedSetOf<String>().apply {
                dictData?.antonyms?.forEach { add(it) }
                dmAnts.forEach { add(it) }
            }.take(8)

            // Stage 2: POS-aware Datamuse collocations with truncated-compound, duplicate, and antonym filtering
            val (rawCollocations, cleanCollocations) = if (settings.useDatamuseApi) {
                fetchPosAwareDatamuseCollocations(word, encoded, detectedPos, mergedAntonyms)
            } else {
                emptyList<String>() to emptyList()
            }

            if (dictData != null) {
                if (dictData.found) {
                    sources.add(if (settings.customDictionaryUrl.isNotBlank()) "Custom Dictionary" else "Free Dictionary API")
                } else if (dictData.error != null) {
                    warnings.add(dictData.error)
                }
            }

            if (dmSyns.isNotEmpty() || dmAnts.isNotEmpty() || cleanCollocations.isNotEmpty()) {
                sources.add("Datamuse API")
            }

            val dictSyns = dictData?.synonyms.orEmpty()
            // Avoid mixing uncontextualized Datamuse synonyms when dictionary already supplies primary-POS synonyms
            val mergedSynonyms = if (dictSyns.size >= 3) {
                dictSyns.take(6)
            } else {
                linkedSetOf<String>().apply {
                    dictSyns.forEach { add(it) }
                    dmSyns.forEach { add(it) }
                }.take(6)
            }
            val usedUnverifiedDatamuseSyns = dictSyns.size < 3 && dmSyns.isNotEmpty()
            val rawCollocationsNoisy = rawCollocations.isEmpty() ||
                VocabTextQuality.containsNoisyCollocation(rawCollocations, word, mergedAntonyms)

            DictionaryLookupResult(
                pronunciation = dictData?.pronunciation.orEmpty(),
                audioUrl = dictData?.audioUrl.orEmpty(),
                wordFamily = emptyList(), // Never repeat identical word across POS; filled by real morphological AI enrichment
                meaning = dictData?.meaning.orEmpty(),
                synonyms = mergedSynonyms,
                antonyms = mergedAntonyms,
                collocations = cleanCollocations.take(4),
                example = dictData?.example.orEmpty(),
                detectedPartsOfSpeech = detectedPos,
                primaryPartOfSpeech = primaryPos,
                hasFullSentenceExample = dictData?.hasFullSentenceExample ?: false,
                hasRawNoisyCollocations = rawCollocationsNoisy,
                hasUnverifiedDatamuseSynonyms = usedUnverifiedDatamuseSyns,
                sourcesUsed = sources,
                warningMessage = if (sources.isEmpty()) {
                    warnings.firstOrNull() ?: "No dictionary entry found for \"$word\". You can edit cells manually."
                } else {
                    null
                }
            )
        }
    }

    internal data class DictParseResult(
        val found: Boolean = false,
        val pronunciation: String = "",
        val audioUrl: String = "",
        val meaning: String = "",
        val synonyms: List<String> = emptyList(),
        val antonyms: List<String> = emptyList(),
        val example: String = "",
        val partsOfSpeech: Set<String> = emptySet(),
        val primaryPartOfSpeech: String = "",
        val hasFullSentenceExample: Boolean = false,
        val error: String? = null
    )

    private fun fetchFreeDictionary(
        word: String,
        encodedWord: String,
        customEndpoint: String
    ): DictParseResult {
        val url = if (customEndpoint.isNotBlank()) {
            if (customEndpoint.contains("{word}")) {
                customEndpoint.replace("{word}", encodedWord)
            } else {
                "${customEndpoint.trimEnd('/')}/$encodedWord"
            }
        } else {
            "https://api.dictionaryapi.dev/api/v2/entries/en/$encodedWord"
        }

        return try {
            val request = Request.Builder().url(url).get().build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return DictParseResult(
                        found = false,
                        error = if (response.code == 404) {
                            "\"$word\" not found in Free Dictionary API."
                        } else {
                            "Dictionary API returned HTTP ${response.code}."
                        }
                    )
                }
                val body = response.body?.string().orEmpty()
                if (body.isBlank()) return DictParseResult(found = false)
                parseDictionaryJson(word, body)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Dictionary lookup failed for $word: ${e.message}")
            DictParseResult(found = false, error = "Dictionary unreachable: ${e.localizedMessage ?: "network error"}")
        }
    }

    internal fun parseDictionaryJson(word: String, rawJson: String): DictParseResult {
        val entries = runCatching { dictEntriesAdapter.fromJson(rawJson) }.getOrNull().orEmpty()
        if (entries.isEmpty()) return DictParseResult(found = false)

        var topLevelIpa = ""
        var fallbackPhoneticsIpa = ""
        val audioCandidates = linkedSetOf<String>()
        val defsByPos = linkedMapOf<String, LinkedHashSet<String>>()
        // Track synonyms/antonyms scoped to the primary entry & POS to prevent homograph leaks (e.g. wound -> coiled)
        val primaryEntrySynonymsByPos = linkedMapOf<String, LinkedHashSet<String>>()
        val primaryEntryAntonymsByPos = linkedMapOf<String, LinkedHashSet<String>>()
        val fallbackSynonyms = linkedSetOf<String>()
        val fallbackAntonyms = linkedSetOf<String>()
        val fullSentenceExamples = linkedSetOf<String>()
        val fragmentExamples = linkedSetOf<String>()

        val primaryEntryPosSet = linkedSetOf<String>()

        entries.forEachIndexed { entryIndex, entry ->
            // 1. IPA: Check top-level entry.phonetic first; collect phonetics[].text as fallback
            val entryPhonetic = VocabTextQuality.cleanText(entry.phonetic.orEmpty())
            if (topLevelIpa.isBlank() && entryPhonetic.isNotBlank()) {
                topLevelIpa = entryPhonetic
            }

            entry.phonetics.orEmpty().forEach { ph ->
                val phText = VocabTextQuality.cleanText(ph.text.orEmpty())
                if (fallbackPhoneticsIpa.isBlank() && phText.isNotBlank()) {
                    fallbackPhoneticsIpa = phText
                }
                val phAudio = ph.audio.orEmpty().trim()
                if (phAudio.isNotBlank()) {
                    audioCandidates.add(normalizeAudioUrl(phAudio))
                }
            }

            // 2. Meanings across distinct parts of speech (primary entry prioritized; avoid homograph bleed)
            val isPrimaryEntry = entryIndex == 0
            entry.meanings.orEmpty().forEach { meaningObj ->
                val pos = VocabTextQuality.cleanText(meaningObj.partOfSpeech.orEmpty()).lowercase()
                if (isPrimaryEntry && pos.isNotBlank()) {
                    primaryEntryPosSet.add(pos)
                }
                val posBucket = defsByPos.getOrPut(pos) { linkedSetOf() }
                val synTarget = if (isPrimaryEntry) {
                    primaryEntrySynonymsByPos.getOrPut(pos) { linkedSetOf() }
                } else {
                    fallbackSynonyms
                }
                val antTarget = if (isPrimaryEntry) {
                    primaryEntryAntonymsByPos.getOrPut(pos) { linkedSetOf() }
                } else {
                    fallbackAntonyms
                }

                meaningObj.synonyms.orEmpty().forEach { rawSyn ->
                    val syn = VocabTextQuality.cleanText(rawSyn)
                    if (syn.isNotBlank() && syn.lowercase() != word.lowercase()) synTarget.add(syn)
                }
                meaningObj.antonyms.orEmpty().forEach { rawAnt ->
                    val ant = VocabTextQuality.cleanText(rawAnt)
                    if (ant.isNotBlank() && ant.lowercase() != word.lowercase()) antTarget.add(ant)
                }

                meaningObj.definitions.orEmpty().forEach { defObj ->
                    val defText = VocabTextQuality.cleanDefinition(defObj.definition.orEmpty())
                    if (defText.isNotBlank()) {
                        posBucket.add(defText)
                    }

                    // 4. Clean example sentences: unescaped, NBSP-normalized, full sentences prioritized over fragments
                    val exClean = VocabTextQuality.cleanMultilineExample(defObj.example.orEmpty())
                    exClean.split('\n').filter { it.isNotBlank() }.forEach { ex ->
                        if (VocabTextQuality.isFullSentence(ex)) {
                            fullSentenceExamples.add(ex)
                        } else {
                            fragmentExamples.add(ex)
                        }
                    }

                    defObj.synonyms.orEmpty().forEach { rawSyn ->
                        val syn = VocabTextQuality.cleanText(rawSyn)
                        if (syn.isNotBlank() && syn.lowercase() != word.lowercase()) synTarget.add(syn)
                    }
                    defObj.antonyms.orEmpty().forEach { rawAnt ->
                        val ant = VocabTextQuality.cleanText(rawAnt)
                        if (ant.isNotBlank() && ant.lowercase() != word.lowercase()) antTarget.add(ant)
                    }
                }
            }
        }

        val resolvedIpa = topLevelIpa.ifBlank { fallbackPhoneticsIpa }
        val resolvedAudio = selectBestAudioUrl(audioCandidates)

        // Prioritize common verb/adjective senses when multiple distinct parts of speech exist
        val orderedPos = defsByPos.keys
            .filter { defsByPos[it].orEmpty().isNotEmpty() }
            .sortedBy { posDisplayPriority(it) }

        val primaryPos = primaryEntryPosSet
            .filter { defsByPos[it].orEmpty().isNotEmpty() }
            .minByOrNull { posDisplayPriority(it) }
            ?: orderedPos.firstOrNull().orEmpty()

        val meaningLines = mutableListOf<String>()
        val perPosLimit = if (orderedPos.size <= 2) 2 else 1
        orderedPos.forEachIndexed { index, pos ->
            val defs = defsByPos[pos].orEmpty().toList()
            val limit = if (orderedPos.size > 2 && index == 0) 2 else perPosLimit
            val badge = posBadge(pos)
            defs.take(limit).forEach { defText ->
                meaningLines.add(if (badge.isNotBlank()) "$badge $defText" else defText)
            }
        }

        // Scope synonyms & antonyms strictly to primary entry & primary POS first so homographs never leak
        val scopedSynonyms = linkedSetOf<String>().apply {
            primaryEntrySynonymsByPos[primaryPos]?.forEach { add(it) }
            if (isEmpty()) {
                primaryEntrySynonymsByPos.values.forEach { bucket -> bucket.forEach { add(it) } }
            }
            if (isEmpty() && entries.size == 1) {
                fallbackSynonyms.forEach { add(it) }
            }
        }

        val scopedAntonyms = linkedSetOf<String>().apply {
            primaryEntryAntonymsByPos[primaryPos]?.forEach { add(it) }
            if (isEmpty()) {
                primaryEntryAntonymsByPos.values.forEach { bucket -> bucket.forEach { add(it) } }
            }
            if (isEmpty() && entries.size == 1) {
                fallbackAntonyms.forEach { add(it) }
            }
        }

        val hasFullSentence = fullSentenceExamples.isNotEmpty()
        val chosenExamples = if (hasFullSentence) {
            fullSentenceExamples.take(2)
        } else {
            fragmentExamples.take(2)
        }

        val detectedPosSet = defsByPos.keys.filter { it.isNotBlank() }.toSet()

        return DictParseResult(
            found = meaningLines.isNotEmpty() || resolvedIpa.isNotBlank() || resolvedAudio.isNotBlank(),
            pronunciation = resolvedIpa,
            audioUrl = resolvedAudio,
            meaning = VocabTextQuality.cleanMultilineMeaning(meaningLines.joinToString("\n")),
            synonyms = VocabTextQuality.filterRareDatamuseSynonyms(scopedSynonyms.toList(), word).take(6),
            antonyms = scopedAntonyms.take(6),
            example = VocabTextQuality.cleanMultilineExample(chosenExamples.joinToString("\n")),
            partsOfSpeech = detectedPosSet,
            primaryPartOfSpeech = primaryPos,
            hasFullSentenceExample = hasFullSentence
        )
    }

    internal fun selectBestAudioUrl(candidates: Collection<String>): String {
        if (candidates.isEmpty()) return ""
        return candidates.minByOrNull { url ->
            val lower = url.lowercase()
            val isMp3 = lower.endsWith(".mp3") || ".mp3?" in lower
            val isUs = "-us.mp3" in lower || "_us.mp3" in lower || "/us/" in lower || "-en-us" in lower
            val isUk = "-uk.mp3" in lower || "_uk.mp3" in lower || "/uk/" in lower || "-en-gb" in lower || "-gb.mp3" in lower
            when {
                isMp3 && isUs -> 0
                isMp3 && isUk -> 1
                isMp3 -> 2
                else -> 3
            }
        }.orEmpty()
    }

    internal fun buildCollocationsForPos(
        word: String,
        detectedPartsOfSpeech: Set<String>,
        jjbWords: List<String>,
        jjaWords: List<String>,
        rcWords: List<String>,
        antonyms: Collection<String> = emptyList()
    ): List<String> {
        val base = word.trim().lowercase()
        val candidates = mutableListOf<String>()

        if ("noun" in detectedPartsOfSpeech) {
            jjbWords
                .filter { VocabTextQuality.isValidDatamuseCollocationToken(it, base, rejectTruncatedCompoundHead = true) }
                .forEach { adj -> candidates.add("${adj.lowercase()} $base") }
        }

        if ("adjective" in detectedPartsOfSpeech) {
            jjaWords
                .filter { VocabTextQuality.isValidDatamuseCollocationToken(it, base) }
                .forEach { noun -> candidates.add("$base ${noun.lowercase()}") }
        }

        if ("verb" in detectedPartsOfSpeech || detectedPartsOfSpeech.isEmpty()) {
            rcWords
                .filter { VocabTextQuality.isValidDatamuseCollocationToken(it, base) }
                .forEach { follower -> candidates.add("$base ${follower.lowercase()}") }
        }

        return VocabTextQuality.sanitizeCollocations(
            collocations = candidates,
            targetWord = base,
            antonyms = antonyms,
            maxCount = 4
        )
    }

    private suspend fun fetchPosAwareDatamuseCollocations(
        word: String,
        encodedWord: String,
        detectedPartsOfSpeech: Set<String>,
        antonyms: Collection<String>
    ): Pair<List<String>, List<String>> = coroutineScope {
        val hasNoun = "noun" in detectedPartsOfSpeech
        val hasAdj = "adjective" in detectedPartsOfSpeech
        val hasVerb = "verb" in detectedPartsOfSpeech
        val hasNoPos = detectedPartsOfSpeech.isEmpty()

        val jjbDeferred = if (hasNoun) {
            async { fetchDatamuseWords("https://api.datamuse.com/words?rel_jjb=$encodedWord&max=10") }
        } else null

        val jjaDeferred = if (hasAdj) {
            async { fetchDatamuseWords("https://api.datamuse.com/words?rel_jja=$encodedWord&max=10") }
        } else null

        val rcDeferred = if (hasVerb || hasNoPos) {
            async { fetchDatamuseWords("https://api.datamuse.com/words?rc=$encodedWord&max=10") }
        } else null

        val jjb = jjbDeferred?.await().orEmpty()
        val jja = jjaDeferred?.await().orEmpty()
        val rc = rcDeferred?.await().orEmpty()
        val base = word.trim().lowercase()

        val rawCandidates = buildList {
            if (hasNoun) jjb.take(4).forEach { add("${it.lowercase()} $base") }
            if (hasAdj) jja.take(4).forEach { add("$base ${it.lowercase()}") }
            if (hasVerb || hasNoPos) rc.take(4).forEach { add("$base ${it.lowercase()}") }
        }

        val cleaned = buildCollocationsForPos(
            word = word,
            detectedPartsOfSpeech = detectedPartsOfSpeech,
            jjbWords = jjb,
            jjaWords = jja,
            rcWords = rc,
            antonyms = antonyms
        )
        rawCandidates to cleaned
    }

    private fun fetchDatamuseWords(url: String): List<String> {
        return try {
            val request = Request.Builder().url(url).get().build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return emptyList()
                val body = response.body?.string().orEmpty()
                if (body.isBlank()) return emptyList()
                datamuseListAdapter.fromJson(body).orEmpty()
                    .mapNotNull { dto ->
                        VocabTextQuality.cleanText(dto.word.orEmpty()).takeIf { it.isNotBlank() }
                    }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Datamuse request failed ($url): ${e.message}")
            emptyList()
        }
    }

    private fun normalizeAudioUrl(raw: String): String {
        val trimmed = raw.trim()
        return if (trimmed.startsWith("//")) "https:$trimmed" else trimmed
    }

    private fun posDisplayPriority(pos: String): Int = when (pos.lowercase()) {
        "verb" -> 0
        "adjective" -> 1
        "noun" -> 2
        "adverb" -> 3
        "preposition" -> 4
        "conjunction" -> 5
        "interjection" -> 6
        else -> 7
    }

    private fun posBadge(pos: String): String = when (pos.lowercase()) {
        "noun" -> "(n.)"
        "verb" -> "(v.)"
        "adjective" -> "(adj.)"
        "adverb" -> "(adv.)"
        "preposition" -> "(prep.)"
        "conjunction" -> "(conj.)"
        "interjection" -> "(interj.)"
        else -> if (pos.isNotBlank()) "(${pos.take(4)}.)" else ""
    }
}
