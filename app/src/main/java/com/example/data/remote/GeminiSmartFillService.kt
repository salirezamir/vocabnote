package com.example.data.remote

import android.util.Log
import com.example.data.settings.AiModelOption
import com.example.data.settings.AppSettings
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

private const val TAG = "GeminiSmartFill"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

data class AiEnrichmentResult(
    val pronunciation: String = "",
    val wordFamily: List<String> = emptyList(),
    val meaning: String = "",
    val synonyms: List<String> = emptyList(),
    val antonyms: List<String> = emptyList(),
    val collocations: List<String> = emptyList(),
    val example: String = ""
)

class GeminiSmartFillService(
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()
) {
    private val vocabResponseSchema: Schema by lazy {
        Schema.obj(
            properties = mapOf(
                "pronunciation" to Schema.string(description = "Standard US or UK IPA phonetic transcription enclosed in slashes, e.g. /ˌɒp.əˈtjuː.nə.ti/"),
                "wordFamily" to Schema.array(
                    items = Schema.string(),
                    description = "Up to 5 standard, dictionary-attested morphological derivations strictly prefixed with ONLY 'noun:', 'verb:', 'adj:', or 'adv:' (e.g. 'noun: celebration', 'verb: celebrate', 'adj: celebratory'). Exclude rare or coined words (never invent words like 'hardwiredly' or 'albatrossine'); return fewer items if few real derivations exist. NEVER repeat the exact same spelling across multiple parts of speech."
                ),
                "meaning" to Schema.string(description = "Concise academic definitions covering major parts of speech, each on a new line prefixed with '(v.)', '(adj.)', '(n.)', or '(adv.)'. Do not end any definition with a trailing colon."),
                "synonyms" to Schema.array(
                    items = Schema.string(),
                    description = "3 to 5 common, everyday synonyms strictly matching the primary part of speech and primary meaning listed. Avoid homograph leaks (e.g. never 'coiled' for 'wound' as an injury) and avoid rare or off-sense words (e.g. never 'ambulant' or 'fickle' for 'mobile')."
                ),
                "antonyms" to Schema.array(
                    items = Schema.string(),
                    description = "2 to 4 accurate antonyms matching the primary part of speech and sense."
                ),
                "collocations" to Schema.array(
                    items = Schema.string(),
                    description = "Exactly 4 natural, idiomatic, complete English collocations using the target word. Never include truncated hyphenated compounds (like 'footed albatross' or 'degree burglary'), singular/plural duplicates (like 'fragrant flower' and 'fragrant flowers'), filler stopwords, or contradictory pairs (like 'unconscious conscious')."
                ),
                "example" to Schema.string(description = "2 natural, complete full-sentence examples containing the target word, separated by a real newline (\\n). Every example sentence MUST clearly illustrate one of the listed meanings, start with a capital letter, and end with terminal punctuation.")
            )
        )
    }

    private fun buildConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = vocabResponseSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryHydrogenModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = buildConfig(ThinkingLevel.LOW)
        )
    }

    private val fallbackFlashLiteModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = buildConfig(ThinkingLevel.MINIMAL)
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        preferFastModel: Boolean,
        block: suspend (GenerativeModel) -> T
    ): T {
        if (preferFastModel) {
            return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackFlashLiteModel) }
        }
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryHydrogenModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackFlashLiteModel) }
    }

    suspend fun enrichWord(
        word: String,
        existingMeaning: String,
        settings: AppSettings,
        detectedPartsOfSpeech: Set<String> = emptySet(),
        primaryPartOfSpeech: String = ""
    ): Result<AiEnrichmentResult> {
        val cleanWord = VocabTextQuality.cleanText(word)
        if (cleanWord.isEmpty()) {
            return Result.failure(IllegalArgumentException("Word cannot be blank"))
        }

        // If user explicitly configured a custom OpenAI-compatible endpoint & key, use it;
        // otherwise use Firebase AI Logic (zero API key required).
        if (settings.customOpenAiEndpoint.isNotBlank() && settings.customOpenAiKey.isNotBlank()) {
            return callCustomOpenAiEndpoint(
                word = cleanWord,
                existingMeaning = existingMeaning,
                detectedPartsOfSpeech = detectedPartsOfSpeech,
                primaryPartOfSpeech = primaryPartOfSpeech,
                settings = settings
            )
        }

        val prompt = buildString {
            append("Provide structured academic English vocabulary notebook data for the word: \"$cleanWord\". ")
            if (primaryPartOfSpeech.isNotBlank()) {
                append("Primary part of speech: $primaryPartOfSpeech. ")
            }
            if (detectedPartsOfSpeech.isNotEmpty()) {
                append("Known parts of speech: ${detectedPartsOfSpeech.joinToString(", ")}. ")
            }
            if (existingMeaning.isNotBlank()) {
                append("Existing dictionary meaning context: \"$existingMeaning\". ")
            }
            append(
                "Strict quality rules: " +
                    "1) Provide IPA pronunciation enclosed in slashes. " +
                    "2) Word family: use ONLY the exact labels 'noun:', 'verb:', 'adj:', 'adv:' (e.g., 'noun: mobility', 'verb: mobilize'). Include ONLY real, standard dictionary words—NEVER invent rare or coined derivations (e.g., never 'hardwiredly' or 'albatrossine'); return fewer items if few real derivations exist, and NEVER repeat \"$cleanWord\" under multiple POS labels. " +
                    "3) Meanings: concise definitions covering common parts of speech, one per line prefixed with '(v.)', '(adj.)', '(n.)', or '(adv.)', with NO trailing colons. " +
                    "4) Synonyms & Antonyms: provide 3-5 common synonyms and 2-4 antonyms strictly matching the primary part of speech and primary meaning listed—avoid homograph leaks (e.g., never 'coiled' for 'wound' as an injury) and avoid rare/off-sense words (e.g., never 'ambulant' or 'fickle' for 'mobile'). " +
                    "5) Collocations: provide exactly 4 natural, idiomatic, complete English collocations (never truncated compounds like 'footed albatross' or 'degree burglary', never singular/plural duplicates like 'fragrant flower'/'fragrant flowers', never contradictory pairs like 'unconscious conscious'). " +
                    "6) Examples: provide 2 complete full-sentence examples containing \"$cleanWord\", separated by a newline (\\n). Every example sentence MUST clearly illustrate one of the listed meanings above."
            )
        }

        return try {
            val jsonString = runWithFallback(
                preferFastModel = settings.aiModel == AiModelOption.FLASH_LITE
            ) { model ->
                val buffer = StringBuilder()
                model.generateContentStream(prompt).collect { chunk ->
                    buffer.append(chunk.text.orEmpty())
                }
                buffer.toString()
            }

            if (jsonString.isBlank()) {
                return Result.failure(IllegalStateException("Gemini returned an empty response."))
            }

            Result.success(parseEnrichmentJson(cleanWord, jsonString))
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "AI Smart-Fill timed out", e)
            Result.failure(Exception("AI Smart-Fill timed out. Please try again."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "AI Smart-Fill failed", e)
            Result.failure(Exception(e.localizedMessage ?: "AI Smart-Fill failed."))
        }
    }

    suspend fun testConnection(settings: AppSettings): Result<String> {
        val result = enrichWord("lucid", "", settings)
        return result.fold(
            onSuccess = { data ->
                val sample = data.collocations.firstOrNull() ?: data.meaning.take(40)
                Result.success("Connected! Sample for \"lucid\": $sample")
            },
            onFailure = { err ->
                Result.failure(err)
            }
        )
    }

    private suspend fun callCustomOpenAiEndpoint(
        word: String,
        existingMeaning: String,
        detectedPartsOfSpeech: Set<String>,
        primaryPartOfSpeech: String,
        settings: AppSettings
    ): Result<AiEnrichmentResult> = withContext(Dispatchers.IO) {
        try {
            val bodyJson = JSONObject().apply {
                put("model", "gpt-4o-mini")
                put("response_format", JSONObject().put("type", "json_object"))
                put(
                    "messages",
                    JSONArray().apply {
                        put(
                            JSONObject().apply {
                                put("role", "system")
                                put(
                                    "content",
                                    "You are an English lexicographer. Reply with JSON keys: pronunciation (string IPA), wordFamily (string[] using strictly 'noun:', 'verb:', 'adj:', 'adv:' labels with only real standard words, never coined words or repeated base spelling), meaning (string with POS badges one per line, no trailing colons), synonyms (string[] 3-5 common synonyms strictly matching the primary POS and meaning, no homograph leaks or archaic words), antonyms (string[]), collocations (string[] exactly 4 natural idiomatic collocations, no truncated compounds, no singular/plural duplicates, no contradictory pairs), example (string with 2 full sentences separated by \\n, each matching one of the listed meanings)."
                                )
                            }
                        )
                        put(
                            JSONObject().apply {
                                put("role", "user")
                                val primaryHint = if (primaryPartOfSpeech.isNotBlank()) " Primary POS: $primaryPartOfSpeech." else ""
                                val posHint = if (detectedPartsOfSpeech.isNotEmpty()) {
                                    " POS: ${detectedPartsOfSpeech.joinToString(", ")}."
                                } else ""
                                put("content", "Word: $word.$primaryHint$posHint Context: $existingMeaning")
                            }
                        )
                    }
                )
            }

            val request = Request.Builder()
                .url(settings.customOpenAiEndpoint.trim())
                .addHeader("Authorization", "Bearer ${settings.customOpenAiKey.trim()}")
                .addHeader("Content-Type", "application/json")
                .post(bodyJson.toString().toRequestBody("application/json".toMediaType()))
                .build()

            httpClient.newCall(request).execute().use { response ->
                val raw = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    return@withContext Result.failure(Exception("Custom AI endpoint HTTP ${response.code}"))
                }
                val root = JSONObject(raw)
                val content = root.getJSONArray("choices")
                    .getJSONObject(0)
                    .getJSONObject("message")
                    .getString("content")
                Result.success(parseEnrichmentJson(word, content))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Custom OpenAI-compatible request failed", e)
            Result.failure(Exception(e.localizedMessage ?: "Custom AI request failed"))
        }
    }

    internal fun parseEnrichmentJson(targetWord: String, jsonString: String): AiEnrichmentResult {
        val json = JSONObject(jsonString)
        val rawWordFamily = json.optJSONArray("wordFamily").toStringList(10)
        val rawCollocations = json.optJSONArray("collocations").toStringList(10)
        val rawSynonyms = json.optJSONArray("synonyms").toStringList(10)
        val rawAntonyms = json.optJSONArray("antonyms").toStringList(10)
        val rawMeaning = json.optString("meaning", "")
        val rawExample = json.optString("example", "")

        val targetLower = VocabTextQuality.cleanText(targetWord).lowercase()
        val cleanAntonyms = rawAntonyms
            .filter { it.lowercase() != targetLower }
            .distinctBy { it.lowercase() }
            .take(5)
        val cleanSynonyms = VocabTextQuality.filterRareDatamuseSynonyms(rawSynonyms, targetWord).take(5)
        val cleanCollocations = VocabTextQuality.sanitizeCollocations(
            collocations = rawCollocations,
            targetWord = targetWord,
            antonyms = cleanAntonyms,
            maxCount = 4
        )

        return AiEnrichmentResult(
            pronunciation = VocabTextQuality.cleanText(VocabTextQuality.unescapeNewlines(json.optString("pronunciation", ""))),
            wordFamily = VocabTextQuality.sanitizeWordFamily(rawWordFamily, targetWord),
            meaning = VocabTextQuality.cleanMultilineMeaning(rawMeaning),
            synonyms = cleanSynonyms,
            antonyms = cleanAntonyms,
            collocations = cleanCollocations,
            example = VocabTextQuality.cleanMultilineExample(rawExample)
        )
    }

    private fun JSONArray?.toStringList(max: Int): List<String> {
        if (this == null) return emptyList()
        return buildList {
            for (i in 0 until length().coerceAtMost(max)) {
                val value = VocabTextQuality.cleanText(VocabTextQuality.unescapeNewlines(optString(i, "")))
                if (value.isNotEmpty()) add(value)
            }
        }
    }
}
